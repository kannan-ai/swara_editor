package com.example.swara_editor.videoeditor.utils

import com.example.swara_editor.videoeditor.models.AssetType
import com.example.swara_editor.videoeditor.models.VideoLayer
import com.example.swara_editor.videoeditor.models.VideoProject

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

    fun getClipBounds(project: VideoProject): List<ClipGlobalBounds> {
        val boundsList = mutableListOf<ClipGlobalBounds>()
        var cumulativeMs = 0L

        val visualLayers = getVisualLayers(project)
        visualLayers.forEachIndexed { index, layer ->
            val start = cumulativeMs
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
            cumulativeMs = end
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

        val clampedGlobal = globalTimeMs.coerceIn(0L, boundsList.last().globalEndMs)
        val target = boundsList.find { clampedGlobal in it.globalStartMs until it.globalEndMs }
            ?: boundsList.last()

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
