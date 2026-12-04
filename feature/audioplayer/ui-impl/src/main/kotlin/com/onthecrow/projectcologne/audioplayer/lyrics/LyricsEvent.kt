package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.playback.LyricsResult
import com.onthecrow.projectcologne.core.playback.PlaybackState
import com.onthecrow.projectcologne.core.playback.Waveform

internal sealed interface LyricsEvent : Event {
    // User actions
    data object OnBackClick : LyricsEvent

    /** A timed line was tapped: play from [startMs]. */
    data class OnLineClick(val startMs: Long) : LyricsEvent

    /** [play] is what the button asks for, the opposite of what the screen showed. */
    data class OnPlayPauseClick(val play: Boolean) : LyricsEvent
    data object OnPreviousClick : LyricsEvent
    data object OnNextClick : LyricsEvent
    data object OnShuffleClick : LyricsEvent
    data object OnRepeatClick : LyricsEvent
    data class OnSeek(val positionMs: Long) : LyricsEvent
    data class OnSeekFinish(val positionMs: Long) : LyricsEvent
    data class OnOnlineLookupToggle(val enabled: Boolean) : LyricsEvent

    /** The list of all the song's texts is asked for. */
    data object OnVersionsClick : LyricsEvent

    /** Looking online again, after it failed. */
    data object OnRetryClick : LyricsEvent

    // Internal events
    data object OnLoadStart : LyricsEvent
    data class OnLyricsLoad(val result: LyricsResult) : LyricsEvent

    /** The user's choice among the song's texts, as kept; null when they made none. */
    data class OnChoiceChange(val id: String?) : LyricsEvent
    data class OnOnlineLookupChange(val enabled: Boolean) : LyricsEvent
    data class OnWaveformLoad(val uri: String, val waveform: Waveform) : LyricsEvent
    data class OnPlaybackChange(val playback: PlaybackState) : LyricsEvent
}
