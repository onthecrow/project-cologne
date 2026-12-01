package com.onthecrow.projectcologne.videoplayer

import com.onthecrow.projectcologne.core.designsystem.component.Filmstrip
import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo
import com.onthecrow.projectcologne.core.playback.PlaybackState

internal sealed interface VideoPlayerEvent : Event {
    // User actions
    data object OnBackClick : VideoPlayerEvent

    /** A tap on the picture: shows or hides the controls. */
    data object OnScreenTap : VideoPlayerEvent

    /** [play] is what the button asks for, the opposite of what the screen showed. */
    data class OnPlayPauseClick(val play: Boolean) : VideoPlayerEvent
    data object OnSeekBackClick : VideoPlayerEvent
    data object OnSeekForwardClick : VideoPlayerEvent

    /** The playhead is being dragged to [positionMs]; the player scrubs along. */
    data class OnSeek(val positionMs: Long) : VideoPlayerEvent

    /** The playhead was let go at [positionMs]. */
    data class OnSeekFinish(val positionMs: Long) : VideoPlayerEvent

    // Internal events
    data class OnPlaybackChange(val playback: PlaybackState) : VideoPlayerEvent

    /** More frames of the seek bar's strip are decoded. */
    data class OnFilmstripChange(val filmstrip: Filmstrip) : VideoPlayerEvent

    /** Nothing was touched for a while. */
    data object OnControlsTimeout : VideoPlayerEvent

    /** The screen went to the background. */
    data object OnStop : VideoPlayerEvent

    /** Debug builds only. */
    data class OnDebugInfoChange(val info: PlaybackDebugInfo) : VideoPlayerEvent
}
