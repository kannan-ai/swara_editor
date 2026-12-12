package com.example.swara_editor.videoeditor.utils

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

@UnstableApi
class VideoExportManager(private val context: Context) {

    private val _exportProgress = MutableStateFlow(0)
    val exportProgress: StateFlow<Int> = _exportProgress.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private var activeTransformer: Transformer? = null

    fun cancelExport() {
        try {
            activeTransformer?.cancel()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            activeTransformer = null
            _isExporting.value = false
            _exportProgress.value = 0
        }
    }

    fun executeExportWithFallback(
        composition: Composition,
        outputPath: String,
        primaryMime: String = MimeTypes.VIDEO_H265,
        scope: CoroutineScope,
        onSuccess: () -> Unit = {},
        onFatalError: (Exception) -> Unit = {}
    ) {
        if (_isExporting.value) {
            return
        }

        _isExporting.value = true
        _exportProgress.value = 0

        val listener = object : Transformer.Listener {
            override fun onCompleted(comp: Composition, result: ExportResult) {
                _exportProgress.value = 100
                _isExporting.value = false
                activeTransformer = null
                onSuccess()
            }

            override fun onError(comp: Composition, result: ExportResult, exception: ExportException) {
                val isCodecFailure = exception.errorCode == ExportException.ERROR_CODE_ENCODER_INIT_FAILED ||
                        exception.errorCode == ExportException.ERROR_CODE_DECODER_INIT_FAILED

                if (isCodecFailure && primaryMime == MimeTypes.VIDEO_H265) {
                    activeTransformer = null
                    _isExporting.value = false
                    // Fallback to standard H.264 / AVC
                    executeExportWithFallback(
                        composition = composition,
                        outputPath = outputPath,
                        primaryMime = MimeTypes.VIDEO_H264,
                        scope = scope,
                        onSuccess = onSuccess,
                        onFatalError = onFatalError
                    )
                } else {
                    _isExporting.value = false
                    activeTransformer = null
                    onFatalError(exception)
                }
            }
        }

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(primaryMime)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(listener)
            .build()

        activeTransformer = transformer

        try {
            transformer.start(composition, outputPath)

            scope.launch(Dispatchers.Default) {
                val progressHolder = ProgressHolder()
                while (_isExporting.value) {
                    try {
                        val state = transformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            _exportProgress.value = progressHolder.progress.coerceIn(0, 100)
                        }
                    } catch (_: Exception) {
                        // Ignore progress query exceptions during export
                    }
                    delay(200)
                }
            }
        } catch (e: Exception) {
            _isExporting.value = false
            activeTransformer = null
            onFatalError(e)
        }
    }

    fun publishToMediaStore(context: Context, exportedFile: File, mimeType: String = "video/mp4"): Uri? {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, exportedFile.name)
            put(MediaStore.Video.Media.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/SwaraEditor")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val itemUri = resolver.insert(collection, contentValues) ?: return null

        try {
            resolver.openOutputStream(itemUri)?.use { outStream ->
                exportedFile.inputStream().use { inStream ->
                    inStream.copyTo(outStream)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(itemUri, contentValues, null, null)
            }
            return itemUri
        } catch (e: Exception) {
            e.printStackTrace()
            // Clean up ghost row on failure
            resolver.delete(itemUri, null, null)
            return null
        }
    }

    fun exportComposition(
        composition: Composition,
        quality: ExportQuality,
        outputPath: String,
        scope: CoroutineScope
    ) {
        executeExportWithFallback(
            composition = composition,
            outputPath = outputPath,
            primaryMime = MimeTypes.VIDEO_H265,
            scope = scope
        )
    }
}
