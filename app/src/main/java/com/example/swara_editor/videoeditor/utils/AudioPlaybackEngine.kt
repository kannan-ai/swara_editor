package com.example.swara_editor.videoeditor.utils

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.swara_editor.videoeditor.models.AssetType
import com.example.swara_editor.videoeditor.models.VideoProject
import kotlin.math.abs

@OptIn(UnstableApi::class)
class AudioPlaybackEngine(private val context: Context) {

    private val audioPlayers = mutableMapOf<String, ExoPlayer>()

    fun syncAudioPlayback(
        project: VideoProject,
        currentTimeMs: Long,
        isVideoPlaying: Boolean
    ) {
        val audioLayers = project.layers.filter { layer ->
            val asset = project.assets.find { it.id == layer.assetId }
            asset?.type == AssetType.AUDIO
        }

        val activeAudioLayerIds = audioLayers.map { it.id }.toSet()

        // Clean up players for removed audio layers
        val toRemove = audioPlayers.keys.filter { it !in activeAudioLayerIds }
        toRemove.forEach { id ->
            audioPlayers[id]?.apply {
                stop()
                release()
            }
            audioPlayers.remove(id)
        }

        audioLayers.forEach { layer ->
            val asset = project.assets.find { it.id == layer.assetId } ?: return@forEach
            val startMs = layer.startTimeMs
            val durationMs = layer.durationMs.coerceAtLeast(1L)
            val endMs = startMs + durationMs

            val isInsideWindow = currentTimeMs in startMs until endMs

            if (isInsideWindow && isVideoPlaying) {
                val relativeMs = currentTimeMs - startMs
                val remainingMs = endMs - currentTimeMs

                // Calculate volume with Fade In / Fade Out Envelopes
                var fadeFactor = 1.0f
                if (layer.fadeInMs > 0L && relativeMs < layer.fadeInMs) {
                    fadeFactor *= (relativeMs.toFloat() / layer.fadeInMs.toFloat()).coerceIn(0f, 1f)
                }
                if (layer.fadeOutMs > 0L && remainingMs < layer.fadeOutMs) {
                    fadeFactor *= (remainingMs.toFloat() / layer.fadeOutMs.toFloat()).coerceIn(0f, 1f)
                }

                val effectiveVolume = (layer.volume * fadeFactor).coerceIn(0f, 1f)
                val expectedLocalPos = layer.startOffsetMs + relativeMs

                val player = audioPlayers.getOrPut(layer.id) {
                    ExoPlayer.Builder(context).build().apply {
                        val clippingConfig = MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(layer.startOffsetMs)
                            .setEndPositionMs(layer.startOffsetMs + layer.durationMs)
                            .build()
                        val mediaItem = MediaItem.Builder()
                            .setUri(asset.uri)
                            .setClippingConfiguration(clippingConfig)
                            .build()
                        setMediaItem(mediaItem)
                        prepare()
                    }
                }

                player.volume = effectiveVolume
                if (layer.speed > 0f && abs(player.playbackParameters.speed - layer.speed) > 0.05f) {
                    player.setPlaybackSpeed(layer.speed)
                }

                if (!player.isPlaying || abs(player.currentPosition - expectedLocalPos) > 150L) {
                    player.seekTo(expectedLocalPos.coerceIn(0L, layer.durationMs))
                    player.play()
                }
            } else {
                audioPlayers[layer.id]?.let { player ->
                    if (player.isPlaying) {
                        player.pause()
                    }
                }
            }
        }
    }

    fun pauseAllAudio() {
        audioPlayers.values.forEach { player ->
            if (player.isPlaying) {
                player.pause()
            }
        }
    }

    fun release() {
        audioPlayers.values.forEach { player ->
            try {
                player.stop()
                player.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        audioPlayers.clear()
    }
}
