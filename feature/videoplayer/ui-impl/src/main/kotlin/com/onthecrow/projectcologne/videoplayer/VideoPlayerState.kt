package com.onthecrow.projectcologne.videoplayer

import com.onthecrow.projectcologne.core.mvi.State
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo

internal data class VideoPlayerState(
    val title: String,
    /** The user's intent, so the button doesn't flicker while buffering. */
    val isPlaying: Boolean = true,
    val isBuffering: Boolean = true,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val isSeekable: Boolean = false,
    /** Where the slider's thumb is while it is dragged. */
    val seekPositionMs: Long? = null,
    /** Width over height of the picture; zero until the first frame's size is known. */
    val aspectRatio: Float = 0f,
    val controlsVisible: Boolean = true,
    val videoDecoder: String? = null,
    val audioDecoder: String? = null,
    val hasFailed: Boolean = false,
    val errorMessage: String? = null,
    /** The player's internals; debug builds only. */
    val debugInfo: PlaybackDebugInfo? = null,
) : State {
    val shownPositionMs: Long get() = seekPositionMs ?: positionMs
}
