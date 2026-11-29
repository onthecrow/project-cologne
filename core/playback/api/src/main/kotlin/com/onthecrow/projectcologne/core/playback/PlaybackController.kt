package com.onthecrow.projectcologne.core.playback

import android.view.Surface
import kotlinx.coroutines.flow.StateFlow

/**
 * The one player of the app. Audio keeps playing in the background (a media session and a notification),
 * video belongs to its screen. Call from the main thread.
 */
interface PlaybackController {
    val state: StateFlow<PlaybackState>

    /** Starts [media] from [startPositionMs], replacing whatever was playing. */
    fun play(media: PlaybackMedia, startPositionMs: Long = 0)
    fun resume()
    fun pause()
    fun seekTo(positionMs: Long)

    /** Stops playback and forgets the media. */
    fun stop()

    /** The surface video is drawn to; null detaches it. */
    fun setVideoSurface(surface: Surface?)
}
