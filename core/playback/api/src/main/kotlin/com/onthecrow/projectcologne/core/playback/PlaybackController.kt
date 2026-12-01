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

    /**
     * While on, the user drags through the media: [seekTo] shows the frame of each moment as soon as it can,
     * skipping moments the decoder can't keep up with, and playback holds still. Off resumes as before.
     */
    fun setScrubbing(enabled: Boolean)

    /** Stops playback and forgets the media. */
    fun stop()

    /** The surface video is drawn to; null detaches it. */
    fun setVideoSurface(surface: Surface?)
}
