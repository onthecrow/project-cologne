package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.PlaybackState

internal sealed interface LyricsEvent : Event {
    // User actions
    data object OnBackClick : LyricsEvent

    /** A timed line was tapped: play from [startMs]. */
    data class OnLineClick(val startMs: Long) : LyricsEvent

    /** [play] is what the button asks for, the opposite of what the screen showed. */
    data class OnPlayPauseClick(val play: Boolean) : LyricsEvent
    data object OnSeekBackClick : LyricsEvent
    data object OnSeekForwardClick : LyricsEvent
    data class OnSeek(val positionMs: Long) : LyricsEvent
    data class OnSeekFinish(val positionMs: Long) : LyricsEvent
    data class OnOnlineLookupToggle(val enabled: Boolean) : LyricsEvent

    // Internal events
    data object OnLoadStart : LyricsEvent
    data class OnLyricsLoad(val lyrics: Lyrics?) : LyricsEvent
    data class OnOnlineLookupChange(val enabled: Boolean) : LyricsEvent
    data class OnPlaybackChange(val playback: PlaybackState) : LyricsEvent
}
