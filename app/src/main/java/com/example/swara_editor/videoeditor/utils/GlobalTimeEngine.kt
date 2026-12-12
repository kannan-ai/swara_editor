package com.example.swara_editor.videoeditor.utils

import com.example.swara_editor.videoeditor.models.AssetType
import com.example.swara_editor.videoeditor.models.VideoLayer
import com.example.swara_editor.videoeditor.models.VideoProject
import kotlin.math.abs

data class ClipGlobalBounds(
    val layerId: String,
    val clipIndex: Int,
    val globalStartMs: Long,
    val durationMs: Long,
    val globalEndMs: Long
)

object GlobalTimeEngine {

    fun getVisualLayers(project: VideoProject): List<VideoLayer> {
        return project.layers.filter { layer ->
            val asset = project.assets.find { it.id == layer.assetId }
            asset?.type != AssetType.AUDIO
        }
    }

    fun getAudioLayers(project: VideoProject): List<VideoLayer> {
        return project.layers.filter { layer ->
            val asset = project.assets.find { it.id == layer.assetId }
            asset?.type == AssetType.AUDIO
        }
    }

    fun getClipBounds(project: VideoProject): List<ClipGlobalBounds> {
        val boundsList = mutableListOf<ClipGlobalBounds>()
        val visualLayers = getVisualLayers(project)

        visualLayers.forEachIndexed { index, layer ->
            val start = layer.startTimeMs.coerceAtLeast(0L)
            val duration = layer.durationMs.coerceAtLeast(1L)
            val end = start + duration
            boundsList.add(
                ClipGlobalBounds(
                    layerId = layer.id,
                    clipIndex = index,
                    globalStartMs = start,
                    durationMs = duration,
                    globalEndMs = end
                )
            )
        }
        return boundsList
    }

    fun getPlaylistIndexForLayer(layerId: String, project: VideoProject): Int {
        val visualLayers = getVisualLayers(project)
        return visualLayers.indexOfFirst { it.id == layerId }
    }

    fun getLayerForPlaylistIndex(playlistIndex: Int, project: VideoProject): VideoLayer? {
        val visualLayers = getVisualLayers(project)
        return visualLayers.getOrNull(playlistIndex)
    }

    fun localToGlobalTime(
        clipIndex: Int,
        localPosMs: Long,
        boundsList: List<ClipGlobalBounds>
    ): Long {
        if (boundsList.isEmpty()) return localPosMs.coerceAtLeast(0L)
        val bounds = boundsList.getOrNull(clipIndex) ?: boundsList.last()
        return (bounds.globalStartMs + localPosMs.coerceIn(0L, bounds.durationMs)).coerceAtLeast(0L)
    }

    fun localToGlobalTime(
        clipIndex: Int,
        localPosMs: Long,
        project: VideoProject
    ): Long {
        val boundsList = getClipBounds(project)
        return localToGlobalTime(clipIndex, localPosMs, boundsList)
    }

    fun globalToLocalTime(
        globalTimeMs: Long,
        boundsList: List<ClipGlobalBounds>
    ): Pair<Int, Long> {
        if (boundsList.isEmpty()) return Pair(0, globalTimeMs.coerceAtLeast(0L))

        val maxEndMs = boundsList.maxOfOrNull { it.globalEndMs } ?: 1000L
        val clampedGlobal = globalTimeMs.coerceIn(0L, maxEndMs)

        val target = boundsList.find { clampedGlobal >= it.globalStartMs && clampedGlobal < it.globalEndMs }
            ?: boundsList.minByOrNull { abs(clampedGlobal - it.globalStartMs) }
            ?: boundsList.first()

        val localPos = (clampedGlobal - target.globalStartMs).coerceIn(0L, target.durationMs)
        return Pair(target.clipIndex, localPos)
    }

    fun globalToLocalTime(
        globalTimeMs: Long,
        project: VideoProject
    ): Pair<Int, Long> {
        val boundsList = getClipBounds(project)
        return globalToLocalTime(globalTimeMs, boundsList)
    }
}
