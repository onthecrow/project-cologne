package com.onthecrow.projectcologne.library

import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.playback.Waveform
import com.onthecrow.projectcologne.library.domain.model.MediaType
import com.onthecrow.projectcologne.library.model.LibraryItem
import com.onthecrow.projectcologne.library.model.NowPlaying

internal sealed interface LibraryEvent : Event {
    // User actions
    data class OnTabSelect(val type: MediaType) : LibraryEvent
    data class OnFileClick(val item: LibraryItem) : LibraryEvent
    data class OnNowPlayingClick(val nowPlaying: NowPlaying) : LibraryEvent
    data class OnNowPlayingToggleClick(val nowPlaying: NowPlaying) : LibraryEvent

    /** The bar's progress is dragged to [positionMs]. */
    data class OnNowPlayingSeek(val positionMs: Long) : LibraryEvent

    /** Let go at [positionMs]: the audio goes there. */
    data class OnNowPlayingSeekFinish(val positionMs: Long) : LibraryEvent

    /** Also a one-off UI effect: the screen opens the system file picker. */
    data object OnOpenFileClick : LibraryEvent

    /** Also a one-off UI effect: the screen asks for the media permissions. */
    data object OnGrantPermissionClick : LibraryEvent

    /** Also a one-off UI effect: the screen opens the system's page of access to all files. */
    data object OnAllFilesAccessClick : LibraryEvent
    data object OnAllFilesAccessDismiss : LibraryEvent

    // Internal events
    /** The file picker's answer; null when it was dismissed. */
    data class OnFilePick(val uri: String?) : LibraryEvent

    /**
     * Whether the app may read the media library, and all files (the CUE sheets of album images); the
     * screen checks on every resume.
     */
    data class OnPermissionCheck(val granted: Boolean, val allFilesAccess: Boolean = true) : LibraryEvent
    data class OnFilesChange(val type: MediaType, val items: List<LibraryItem>) : LibraryEvent
    data class OnNowPlayingChange(val nowPlaying: NowPlaying?) : LibraryEvent

    /** Null while the audio playing has none read yet. */
    data class OnNowPlayingWaveformChange(val waveform: Waveform?) : LibraryEvent
}
