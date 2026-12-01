package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.mvi.State
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo

internal data class AudioPlayerState(
    val uri: String,
    val title: String,
    val artist: String? = null,
    /** The user's intent, so the button doesn't flicker while buffering. */
    val isPlaying: Boolean = true,
    val isBuffering: Boolean = true,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val isSeekable: Boolean = false,
    /** Where the slider's thumb is while it is dragged. */
    val seekPositionMs: Long? = null,
    val decoder: String? = null,
    val hasFailed: Boolean = false,
    val errorMessage: String? = null,
    /** The player's internals; debug builds only. */
    val debugInfo: PlaybackDebugInfo? = null,
) : State {
    val shownPositionMs: Long get() = seekPositionMs ?: positionMs

    /** The position moves on by itself: playing, not stalled, and the thumb isn't held. */
    val isAdvancing: Boolean get() = isPlaying && !isBuffering && !hasFailed && seekPositionMs == null
}
