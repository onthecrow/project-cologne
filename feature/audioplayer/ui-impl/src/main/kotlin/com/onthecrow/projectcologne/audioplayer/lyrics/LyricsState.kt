package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.mvi.State
import com.onthecrow.projectcologne.core.playback.Lyrics

internal data class LyricsState(
    val uri: String,
    val title: String,
    val artist: String? = null,
    val isLoading: Boolean = true,
    /** Null while loading or when none was found. */
    val lyrics: Lyrics? = null,
    val isOnlineLookupEnabled: Boolean = true,
    /** The user's intent, so the button doesn't flicker while buffering. */
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasFailed: Boolean = false,
    /** The song is no longer the one playing: the text stands still. */
    val isOtherPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val isSeekable: Boolean = false,
    /** Where the slider's thumb is while it is dragged. */
    val seekPositionMs: Long? = null,
) : State {
    val shownPositionMs: Long get() = seekPositionMs ?: positionMs

    /** The position moves on by itself: playing, not stalled, and the thumb isn't held. */
    val isAdvancing: Boolean get() = isPlaying && !isBuffering && !hasFailed && seekPositionMs == null
}
