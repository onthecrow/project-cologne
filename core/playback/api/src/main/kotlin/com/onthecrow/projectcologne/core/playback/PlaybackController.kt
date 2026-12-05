package com.onthecrow.projectcologne.core.playback

import android.view.Surface
import kotlinx.coroutines.flow.StateFlow

/**
 * The one player of the app. Audio keeps playing in the background (a media session and a notification),
 * video belongs to its screen. Call from the main thread.
 */
interface PlaybackController {
    val state: StateFlow<PlaybackState>

    /** Starts [media] from [startPositionMs], replacing whatever was playing: a playlist of one. */
    fun play(media: PlaybackMedia, startPositionMs: Long = 0) = play(listOf(media), 0, startPositionMs, source = null)

    /**
     * Starts the playlist [playlist] at [startIndex], from [startPositionMs], replacing whatever was playing.
     * One track follows another through it, in its order or shuffled, and [repeatMode] says what follows
     * the end. All of one [MediaKind]. [source]: where it was started from, for the player to say.
     */
    fun play(playlist: List<PlaybackMedia>, startIndex: Int, startPositionMs: Long = 0, source: PlaylistSource? = null)

    /** The next track of the playlist, if there is one. */
    fun skipToNext()

    /** The track before, early in a track; else back to this one's start. */
    fun skipToPrevious()

    fun setShuffled(shuffled: Boolean)
    fun setRepeatMode(mode: RepeatMode)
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
