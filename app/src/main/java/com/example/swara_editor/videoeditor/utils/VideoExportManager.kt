package com.example.swara_editor.videoeditor.utils

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.swara_editor.videoeditor.services.VideoExportService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

enum class ExportStatus {
    IDLE,
    PREPARING,
    RENDERING,
    FINALIZING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class ExportStateSnapshot(
    val status: ExportStatus = ExportStatus.IDLE,
    val progressPercentage: Int = 0,
    val statusMessage: String = "",
    val outputUri: Uri? = null,
    val outputFile: File? = null,
    val errorMessage: String? = null
)

@UnstableApi
object VideoExportManager {
    private const val TAG = "VideoExportManager"

    private val _exportState = MutableStateFlow(ExportStateSnapshot())
    val exportState: StateFlow<ExportStateSnapshot> = _exportState.asStateFlow()

    private var activeTransformer: Transformer? = null
    private var progressJob: Job? = null

    val isExporting: Boolean
        get() = _exportState.value.status == ExportStatus.PREPARING ||
                _exportState.value.status == ExportStatus.RENDERING ||
                _exportState.value.status == ExportStatus.FINALIZING

    fun cancelExport(context: Context? = null) {
        if (!isExporting && _exportState.value.status != ExportStatus.PREPARING) return

        _exportState.value = _exportState.value.copy(
            status = ExportStatus.CANCELLED,
            statusMessage = "Video export cancelled."
        )

        progressJob?.cancel()
        progressJob = null

        try {
            activeTransformer?.cancel()
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling transformer", e)
        } finally {
            activeTransformer = null
            _exportState.value.outputFile?.let { file ->
                if (file.exists()) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    fun startExportService(
        context: Context,
        composition: Composition,
        quality: ExportQuality,
        scope: CoroutineScope
    ) {
        if (isExporting) return

        val outputFile = File(context.cacheDir, "Swara_Export_${System.currentTimeMillis()}.mp4")

        _exportState.value = ExportStateSnapshot(
            status = ExportStatus.PREPARING,
            progressPercentage = 0,
            statusMessage = "Preparing export...",
            outputFile = outputFile
        )

        val serviceIntent = Intent(context, VideoExportService::class.java).apply {
            putExtra("outputPath", outputFile.absolutePath)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }

        scope.launch(Dispatchers.Main) {
            executeExportWithFallback(
                context = context,
                composition = composition,
                outputFile = outputFile,
                primaryMime = MimeTypes.VIDEO_H265,
                scope = scope
            )
        }
    }

    private fun executeExportWithFallback(
        context: Context,
        composition: Composition,
        outputFile: File,
        primaryMime: String,
        scope: CoroutineScope
    ) {
        val listener = object : Transformer.Listener {
            override fun onCompleted(comp: Composition, result: ExportResult) {
                progressJob?.cancel()
                progressJob = null

                if (_exportState.value.status == ExportStatus.COMPLETED || _exportState.value.status == ExportStatus.CANCELLED) {
                    return
                }

                val isFileValid = verifyExportedOutputFile(context, outputFile)
                if (!isFileValid) {
                    Log.e(TAG, "Export completed but output file MediaMetadataRetriever verification failed!")
                    activeTransformer = null
                    _exportState.value = ExportStateSnapshot(
                        status = ExportStatus.FAILED,
                        progressPercentage = 0,
                        statusMessage = "Export failed: Rendered output video file is unreadable or corrupted.",
                        errorMessage = "Corrupt output file"
                    )
                    if (outputFile.exists()) {
                        runCatching { outputFile.delete() }
                    }
                    return
                }

                _exportState.value = _exportState.value.copy(
                    status = ExportStatus.FINALIZING,
                    progressPercentage = 99,
                    statusMessage = "Finalizing exported video..."
                )

                scope.launch(Dispatchers.IO) {
                    val mediaUri = publishToMediaStore(context, outputFile)
                    withContext(Dispatchers.Main) {
                        activeTransformer = null
                        _exportState.value = ExportStateSnapshot(
                            status = ExportStatus.COMPLETED,
                            progressPercentage = 100,
                            statusMessage = "Video exported successfully!",
                            outputUri = mediaUri,
                            outputFile = outputFile
                        )
                    }
                }
            }

            override fun onError(comp: Composition, result: ExportResult, exception: ExportException) {
                progressJob?.cancel()
                progressJob = null

                val isCodecFailure = exception.errorCode == ExportException.ERROR_CODE_ENCODER_INIT_FAILED ||
                        exception.errorCode == ExportException.ERROR_CODE_DECODER_INIT_FAILED

                if (isCodecFailure && primaryMime == MimeTypes.VIDEO_H265) {
                    Log.w(TAG, "H.265 encoder failed, retrying with H.264 / AVC fallback...")
                    activeTransformer = null
                    executeExportWithFallback(
                        context = context,
                        composition = composition,
                        outputFile = outputFile,
                        primaryMime = MimeTypes.VIDEO_H264,
                        scope = scope
                    )
                } else {
                    val detailedCause = exception.cause?.localizedMessage ?: exception.localizedMessage ?: "Asset Loader Error"
                    Log.e(TAG, "Export failed fatally: ErrorCode=${exception.errorCode}, Cause=$detailedCause", exception)
                    activeTransformer = null
                    _exportState.value = ExportStateSnapshot(
                        status = ExportStatus.FAILED,
                        progressPercentage = 0,
                        statusMessage = "Export failed (${exception.errorCode}): $detailedCause",
                        errorMessage = detailedCause
                    )
                    if (outputFile.exists()) {
                        runCatching { outputFile.delete() }
                    }
                }
            }
        }

        try {
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(primaryMime)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(listener)
                .build()

            activeTransformer = transformer
            transformer.start(composition, outputFile.absolutePath)

            // Poll progress safely on Main Looper Thread
            progressJob?.cancel()
            progressJob = scope.launch(Dispatchers.Main) {
                val progressHolder = ProgressHolder()
                while (isExporting && activeTransformer != null) {
                    try {
                        val state = activeTransformer?.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            val p = progressHolder.progress.coerceIn(0, 99)
                            _exportState.value = _exportState.value.copy(
                                status = ExportStatus.RENDERING,
                                progressPercentage = p,
                                statusMessage = "Rendering video... $p%"
                            )
                        } else if (state == Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY) {
                            _exportState.value = _exportState.value.copy(
                                status = ExportStatus.PREPARING,
                                statusMessage = "Preparing export..."
                            )
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Progress polling exception", e)
                    }
                    delay(150)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start transformer", e)
            _exportState.value = ExportStateSnapshot(
                status = ExportStatus.FAILED,
                progressPercentage = 0,
                statusMessage = "Failed to start rendering: ${e.localizedMessage}",
                errorMessage = e.localizedMessage
            )
            if (outputFile.exists()) {
                runCatching { outputFile.delete() }
            }
        }
    }

    fun verifyExportedOutputFile(context: Context, outputFile: File, hasAudioTracks: Boolean = false): Boolean {
        if (!outputFile.exists() || outputFile.length() <= 0L) return false
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(outputFile.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != null
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0

            val audioCheck = if (hasAudioTracks) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != null
            } else true

            hasVideo && duration > 0L && width > 0 && height > 0 && audioCheck
        } catch (e: Exception) {
            Log.e(TAG, "Output file MediaMetadataRetriever verification failed", e)
            false
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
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

        return try {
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
            itemUri
        } catch (e: Exception) {
            e.printStackTrace()
            resolver.delete(itemUri, null, null)
            null
        }
    }

    fun resetState() {
        if (!isExporting) {
            _exportState.value = ExportStateSnapshot()
        }
    }
}
