package com.example.swara_editor.videoeditor.utils

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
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
                player.volume = effectiveVolume

                if (layer.speed > 0f && abs(player.playbackParameters.speed - layer.speed) > 0.05f) {
                    player.setPlaybackSpeed(layer.speed)
                }

                // Correct clipped-window relative position: position 0 in player corresponds to startOffsetMs
                val expectedClippedPos = relativeMs.coerceIn(0L, durationMs)

                // Only perform seeking/playing when player has completed preparation (STATE_READY)
                val isReady = player.playbackState == Player.STATE_READY
                val isBuffering = player.playbackState == Player.STATE_BUFFERING

                if (isReady) {
                    if (!player.isPlaying) {
                        player.seekTo(expectedClippedPos)
                        player.play()
                    } else {
                        // Continuous playback: DO NOT call seekTo() for micro-drift!
                        // Only perform seeking during playback if gross drift exceeds 1500ms (1.5 seconds)
                        val grossDrift = abs(player.currentPosition - expectedClippedPos)
                        if (grossDrift > 1500L) {
                            player.seekTo(expectedClippedPos)
                        }
                    }
                } else if (!isBuffering && player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
            } else {
                if (player.isPlaying) {
                    player.pause()
                }
            }
        }
    }

    fun seekAudioTo(project: VideoProject, globalTimeMs: Long) {
        val audioLayers = project.layers.filter { layer ->
            val asset = project.assets.find { it.id == layer.assetId }
            asset?.type == AssetType.AUDIO
        }

        audioLayers.forEach { layer ->
            val startMs = layer.startTimeMs
            val durationMs = layer.durationMs.coerceAtLeast(1L)
            val endMs = startMs + durationMs

            val player = audioPlayers[layer.id]
            if (player != null) {
                if (globalTimeMs in startMs until endMs) {
                    val relativeMs = globalTimeMs - startMs
                    val expectedClippedPos = relativeMs.coerceIn(0L, durationMs)
                    player.seekTo(expectedClippedPos)
                } else {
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
