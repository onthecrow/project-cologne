package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo
import com.onthecrow.projectcologne.core.playback.PlaybackState

internal sealed interface AudioPlayerEvent : Event {
    // User actions
    data object OnBackClick : AudioPlayerEvent

    /** [play] is what the button asks for, the opposite of what the screen showed. */
    data class OnPlayPauseClick(val play: Boolean) : AudioPlayerEvent
    data object OnSeekBackClick : AudioPlayerEvent
    data object OnSeekForwardClick : AudioPlayerEvent

    /** The slider's thumb is being dragged to [positionMs]. */
    data class OnSeek(val positionMs: Long) : AudioPlayerEvent

    /** The thumb was let go at [positionMs]. */
    data class OnSeekFinish(val positionMs: Long) : AudioPlayerEvent

    // Internal events
    data class OnPlaybackChange(val playback: PlaybackState) : AudioPlayerEvent

    /** Debug builds only. */
    data class OnDebugInfoChange(val info: PlaybackDebugInfo) : AudioPlayerEvent
}
