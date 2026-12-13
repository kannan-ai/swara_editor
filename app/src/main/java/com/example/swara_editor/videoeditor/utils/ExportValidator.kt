package com.example.swara_editor.videoeditor.utils

import android.content.Context
import android.os.StatFs
import android.util.Log
import com.example.swara_editor.videoeditor.models.VideoProject
import com.example.swara_editor.videoeditor.models.getCalculatedTotalDurationMs
import java.util.Locale

data class ValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val totalVisualClips: Int = 0,
    val totalAudioClips: Int = 0,
    val requiredFreeBytes: Long = 0L,
    val availableBytes: Long = 0L
)

object ExportValidator {
    private const val TAG = "ExportValidator"
    private const val BASE_MIN_FREE_DISK_BYTES = 50_000_000L // 50MB absolute minimum

    fun validateProjectForExport(
        context: Context,
        project: VideoProject,
        quality: ExportQuality = ExportQuality.FHD_1080P
    ): ValidationResult {
        if (project.layers.isEmpty()) {
            return ValidationResult(
                isValid = false,
                errorMessage = "Cannot export an empty project. Add media clips first."
            )
        }

        val projectDurationMs = project.getCalculatedTotalDurationMs()
        val estimatedFileBytes = quality.estimateSizeBytes(projectDurationMs)
        val requiredFreeBytes = (estimatedFileBytes * 1.5f).toLong().coerceAtLeast(BASE_MIN_FREE_DISK_BYTES)

        var availableBytes = 0L
        try {
            val stat = StatFs(context.cacheDir.absolutePath)
            availableBytes = stat.availableBlocksLong * stat.blockSizeLong
            if (availableBytes < requiredFreeBytes) {
                val reqMB = requiredFreeBytes / (1024f * 1024f)
                val availMB = availableBytes / (1024f * 1024f)
                val msg = String.format(
                    Locale.US,
                    "Insufficient storage space for %s export. Required: %.1f MB, Available: %.1f MB.",
                    quality.label,
                    reqMB,
                    availMB
                )
                return ValidationResult(
                    isValid = false,
                    errorMessage = msg,
                    requiredFreeBytes = requiredFreeBytes,
                    availableBytes = availableBytes
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Storage check exception", e)
        }

        val visualLayers = GlobalTimeEngine.getVisualLayers(project)
        if (visualLayers.isEmpty()) {
            return ValidationResult(
                isValid = false,
                errorMessage = "No video or image layers found in the project timeline."
            )
        }

        var invalidVisualCount = 0
        visualLayers.forEach { layer ->
            val asset = project.assets.find { it.id == layer.assetId }
            if (asset == null || !MediaProcessor.isUriAccessible(context, asset.uri)) {
                invalidVisualCount++
                Log.w(TAG, "Inaccessible visual asset URI for layer ${layer.id}: ${asset?.uri}")
            }
        }

        if (invalidVisualCount == visualLayers.size) {
            return ValidationResult(
                isValid = false,
                errorMessage = "All video/image source files are missing or inaccessible. Re-import your media."
            )
        }

        val audioLayers = GlobalTimeEngine.getAudioLayers(project)
        var validAudioCount = 0
        audioLayers.forEach { layer ->
            val asset = project.assets.find { it.id == layer.assetId }
            if (asset != null && MediaProcessor.isUriAccessible(context, asset.uri)) {
                validAudioCount++
            }
        }

        val validVisualCount = visualLayers.size - invalidVisualCount

        return ValidationResult(
            isValid = true,
            totalVisualClips = validVisualCount,
            totalAudioClips = validAudioCount,
            requiredFreeBytes = requiredFreeBytes,
            availableBytes = availableBytes
        )
    }
}
