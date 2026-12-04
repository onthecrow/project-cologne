package com.onthecrow.projectcologne.videoplayer

import com.onthecrow.projectcologne.core.designsystem.component.Filmstrip
import com.onthecrow.projectcologne.core.mvi.State
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo
import com.onthecrow.projectcologne.core.playback.RepeatMode

internal data class VideoPlayerState(
    val title: String,
    /** The video shown, once the player has it: the one opened, then whichever of its playlist plays. */
    val uri: String? = null,
    /** The user's intent, so the button doesn't flicker while buffering. */
    val isPlaying: Boolean = true,
    val isBuffering: Boolean = true,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val isSeekable: Boolean = false,
    val isShuffled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    /** Where the playhead is while it is dragged. */
    val seekPositionMs: Long? = null,
    /** Frames along the video for the seek bar; filled in as they are decoded. */
    val filmstrip: Filmstrip = Filmstrip.Empty,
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

    /** The position moves on by itself: playing, not stalled, and the playhead isn't held. */
    val isAdvancing: Boolean get() = isPlaying && !isBuffering && !hasFailed && seekPositionMs == null

    /** The playhead is dragged: the picture shows the moment under it. */
    val isScrubbing: Boolean get() = seekPositionMs != null
}
