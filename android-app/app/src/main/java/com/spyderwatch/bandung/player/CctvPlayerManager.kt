package com.spyderwatch.bandung.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import com.spyderwatch.bandung.data.model.CctvCamera
import com.spyderwatch.bandung.data.network.PelindungHttpClient

/**
 * Direct Media3 ExoPlayer HLS Manager.
 * Connects straight to Pelindung Bandung (:3443) via PelindungHttpClient (custom headers + SSL)
 * with automatic fallback across normalized URL candidates before reporting unavailability.
 */
@OptIn(UnstableApi::class)
class CctvPlayerManager(
    context: Context,
    private val onBufferingChanged: (Boolean) -> Unit,
    private val onStreamPlaying: (CctvCamera, String) -> Unit,
    private val onStreamUnavailable: (CctvCamera, String) -> Unit
) {
    private val dataSourceFactory = OkHttpDataSource.Factory(PelindungHttpClient.client)
    private val hlsFactory = HlsMediaSource.Factory(dataSourceFactory)
        .setAllowChunklessPreparation(true)

    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(1500, 8000, 1000, 1500)
                .build()
        )
        .build()

    private var activeCamera: CctvCamera? = null
    private var candidateUrls: List<String> = emptyList()
    private var candidateIndex: Int = 0

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> onBufferingChanged(true)
                Player.STATE_READY -> {
                    onBufferingChanged(false)
                    val cam = activeCamera ?: return
                    val currentUrl = candidateUrls.getOrNull(candidateIndex) ?: cam.url
                    onStreamPlaying(cam, currentUrl)
                }
                Player.STATE_ENDED -> onBufferingChanged(false)
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val cam = activeCamera ?: return
            if (candidateIndex + 1 < candidateUrls.size) {
                candidateIndex += 1
                prepareCurrentCandidate()
            } else {
                onBufferingChanged(false)
                onStreamUnavailable(
                    cam,
                    "Layanan stream tidak tersedia saat ini (${error.errorCodeName})"
                )
            }
        }
    }

    init {
        player.volume = 0f // Muted by default for CCTV monitoring
        player.addListener(listener)
    }

    fun playCamera(camera: CctvCamera) {
        activeCamera = camera
        candidateUrls = (listOf(camera.url) + camera.fallbackUrls).distinct().filter { it.isNotBlank() }
        candidateIndex = 0
        if (candidateUrls.isEmpty()) {
            onStreamUnavailable(camera, "URL stream kosong")
            return
        }
        onBufferingChanged(true)
        prepareCurrentCandidate()
    }

    fun retry() {
        val cam = activeCamera ?: return
        playCamera(cam)
    }

    fun setMuted(muted: Boolean) {
        player.volume = if (muted) 0f else 1f
    }

    fun pause() {
        player.pause()
    }

    fun resume() {
        if (activeCamera != null) {
            player.play()
        }
    }

    private fun prepareCurrentCandidate() {
        val targetUrl = candidateUrls.getOrNull(candidateIndex) ?: return
        val mediaItem = MediaItem.Builder()
            .setUri(targetUrl)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        val mediaSource = hlsFactory.createMediaSource(mediaItem)
        player.setMediaSource(mediaSource)
        player.prepare()
        player.playWhenReady = true
    }

    fun release() {
        player.removeListener(listener)
        player.release()
    }
}
