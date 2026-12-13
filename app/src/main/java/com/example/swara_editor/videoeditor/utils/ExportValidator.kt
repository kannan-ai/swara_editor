package com.example.swara_editor.videoeditor.utils

import android.content.Context
import android.os.StatFs
import android.util.Log
import com.example.swara_editor.videoeditor.models.VideoProject

data class ValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val totalVisualClips: Int = 0,
    val totalAudioClips: Int = 0
)

object ExportValidator {
    private const val TAG = "ExportValidator"
    private const val MIN_FREE_DISK_SPACE_BYTES = 50_000_000L // 50MB min free space

    fun validateProjectForExport(context: Context, project: VideoProject): ValidationResult {
        if (project.layers.isEmpty()) {
            return ValidationResult(
                isValid = false,
                errorMessage = "Cannot export an empty project. Add media clips first."
            )
        }

        try {
            val stat = StatFs(context.cacheDir.absolutePath)
            val availableBytes = stat.availableBlocksLong * stat.blockSizeLong
            if (availableBytes < MIN_FREE_DISK_SPACE_BYTES) {
                return ValidationResult(
                    isValid = false,
                    errorMessage = "Insufficient storage space. At least 50MB free space required."
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Storage check warning", e)
        }

        val visualLayers = GlobalTimeEngine.getVisualLayers(project)
        if (visualLayers.isEmpty()) {
            return ValidationResult(
                isValid = false,
                errorMessage = "No accessible video or image layers found in the project timeline."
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
            totalAudioClips = validAudioCount
        )
    }
}
