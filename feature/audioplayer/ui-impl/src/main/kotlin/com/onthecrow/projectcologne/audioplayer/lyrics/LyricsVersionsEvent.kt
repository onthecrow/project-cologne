package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.playback.LyricsResult

internal sealed interface LyricsVersionsEvent : Event {
    // User actions
    data object OnBackClick : LyricsVersionsEvent

    /** The text with [id] is to be shown. */
    data class OnVersionClick(val id: String) : LyricsVersionsEvent
    data object OnRetryClick : LyricsVersionsEvent

    // Internal events
    data object OnLoadStart : LyricsVersionsEvent
    data class OnLyricsLoad(val result: LyricsResult) : LyricsVersionsEvent
    data class OnChoiceChange(val id: String?) : LyricsVersionsEvent
}
