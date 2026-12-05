package com.onthecrow.projectcologne.audioplayer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.playback.ArtworkStyle
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo
import com.onthecrow.projectcologne.core.playback.PlaybackState
import com.onthecrow.projectcologne.core.playback.Waveform

internal sealed interface AudioPlayerEvent : Event {
    // User actions
    data object OnBackClick : AudioPlayerEvent

    /** [play] is what the button asks for, the opposite of what the screen showed. */
    data class OnPlayPauseClick(val play: Boolean) : AudioPlayerEvent
    data object OnPreviousClick : AudioPlayerEvent
    data object OnNextClick : AudioPlayerEvent
    data object OnShuffleClick : AudioPlayerEvent
    data object OnRepeatClick : AudioPlayerEvent
    /** The line over the title tapped: the lyrics take the screen, the player shrinks under them. */
    data object OnLyricsModeEnter : AudioPlayerEvent

    /** Back from there: the player as it was. */
    data object OnLyricsModeExit : AudioPlayerEvent

    /** Nothing yet. */
    data object OnShareClick : AudioPlayerEvent

    /** The playlist playing; nothing yet. */
    data object OnQueueClick : AudioPlayerEvent

    data class OnArtworkStyleSelect(val style: ArtworkStyle) : AudioPlayerEvent

    data class OnOnlineCoverLookupToggle(val enabled: Boolean) : AudioPlayerEvent

    data class OnOnlineLyricsLookupToggle(val enabled: Boolean) : AudioPlayerEvent

    /** The slider's thumb is being dragged to [positionMs]. */
    /** [byHand]: the record itself turned by hand, not the slider: it scratches. */
    data class OnSeek(val positionMs: Long, val byHand: Boolean = false) : AudioPlayerEvent

    /** The thumb was let go at [positionMs]. */
    data class OnSeekFinish(val positionMs: Long) : AudioPlayerEvent

    // Internal events
    data class OnArtworkStyleChange(val style: ArtworkStyle) : AudioPlayerEvent

    data class OnOnlineCoverLookupChange(val enabled: Boolean) : AudioPlayerEvent

    data class OnOnlineLyricsLookupChange(val enabled: Boolean) : AudioPlayerEvent

    /** The cover of the track at [uri]: shown if it is still the one shown. */
    data class OnArtworkLoad(val uri: String, val artwork: ImageBitmap, val color: Color) : AudioPlayerEvent

    data class OnWaveformLoad(val uri: String, val waveform: Waveform) : AudioPlayerEvent

    /** The texts found for the track at [uri]. */
    data class OnLyricsLoad(val uri: String, val variants: List<Lyrics>) : AudioPlayerEvent

    /** Which of its texts the user chose for the track at [uri]. */
    data class OnLyricsChoiceChange(val uri: String, val id: String?) : AudioPlayerEvent

    /** [direction]: should the track change, which way, as [AudioPlayerState.trackDirection]. */
    data class OnPlaybackChange(val playback: PlaybackState, val direction: Int = 1) : AudioPlayerEvent

    /** Debug builds only. */
    data class OnDebugInfoChange(val info: PlaybackDebugInfo) : AudioPlayerEvent
}
