package com.onthecrow.projectcologne.audioplayer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.playback.ArtworkStyle
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo
import com.onthecrow.projectcologne.core.playback.PlaybackState
import com.onthecrow.projectcologne.core.playback.Waveform

internal sealed interface AudioPlayerEvent : Event {
    // User actions
    data object OnBackClick : AudioPlayerEvent

    /** [play] is what the button asks for, the opposite of what the screen showed. */
    data class OnPlayPauseClick(val play: Boolean) : AudioPlayerEvent
    data object OnSeekBackClick : AudioPlayerEvent
    data object OnLyricsClick : AudioPlayerEvent
    data object OnSeekForwardClick : AudioPlayerEvent

    data class OnArtworkStyleSelect(val style: ArtworkStyle) : AudioPlayerEvent

    data class OnOnlineCoverLookupToggle(val enabled: Boolean) : AudioPlayerEvent

    /** The slider's thumb is being dragged to [positionMs]. */
    /** [byHand]: the record itself turned by hand, not the slider: it scratches. */
    data class OnSeek(val positionMs: Long, val byHand: Boolean = false) : AudioPlayerEvent

    /** The thumb was let go at [positionMs]. */
    data class OnSeekFinish(val positionMs: Long) : AudioPlayerEvent

    // Internal events
    data class OnArtworkStyleChange(val style: ArtworkStyle) : AudioPlayerEvent

    data class OnOnlineCoverLookupChange(val enabled: Boolean) : AudioPlayerEvent

    data class OnArtworkLoad(val artwork: ImageBitmap, val color: Color) : AudioPlayerEvent

    data class OnWaveformLoad(val waveform: Waveform) : AudioPlayerEvent

    data class OnPlaybackChange(val playback: PlaybackState) : AudioPlayerEvent

    /** Debug builds only. */
    data class OnDebugInfoChange(val info: PlaybackDebugInfo) : AudioPlayerEvent
}
