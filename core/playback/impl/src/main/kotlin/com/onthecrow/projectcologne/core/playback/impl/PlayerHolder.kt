package com.onthecrow.projectcologne.core.playback.impl

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.onthecrow.projectcologne.core.ffmpeg.FallbackProgressiveMediaExtractor

/**
 * Owns the app's one ExoPlayer; [PlaybackControllerImpl] drives it and [PlaybackService] publishes it
 * as a media session. Created on first use, on the main thread, and lives as long as the process.
 */
internal class PlayerHolder(private val context: Context) {

    /** Which extractor took a media: the container as the player sees it. */
    data class SelectedExtractor(val uri: String, val name: String)

    val gate = HardwareCodecGate()

    /** The extractor of the last media that started loading; written on the loading thread. */
    @Volatile
    var selectedExtractor: SelectedExtractor? = null
        private set

    private val pendingAnalyticsListeners = mutableListOf<AnalyticsListener>()
    /** Whether [player] exists; reading [player] creates it. */
    var isPlayerCreated = false
        private set

    val player: ExoPlayer by lazy {
        val mediaSourceFactory = ClippingMediaSourceFactory(
            ProgressiveMediaSource.Factory(
                DefaultDataSource.Factory(context),
                FallbackProgressiveMediaExtractor.Factory(context, listener = ::onExtractorSelected),
            ),
        )
        ExoPlayer.Builder(context, CologneRenderersFactory(context, gate))
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also { player ->
                pendingAnalyticsListeners.forEach(player::addAnalyticsListener)
                pendingAnalyticsListeners.clear()
                isPlayerCreated = true
            }
    }

    /** Adds [listener] to the player, now or once it exists, without creating it. Main thread only. */
    fun addAnalyticsListener(listener: AnalyticsListener) {
        if (isPlayerCreated) player.addAnalyticsListener(listener) else pendingAnalyticsListeners += listener
    }

    private fun onExtractorSelected(uri: Uri, name: String) {
        selectedExtractor = SelectedExtractor(uri.toString(), name)
    }
}
