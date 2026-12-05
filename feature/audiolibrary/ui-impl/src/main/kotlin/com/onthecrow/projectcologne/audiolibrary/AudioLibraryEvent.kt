package com.onthecrow.projectcologne.audiolibrary

import com.onthecrow.projectcologne.core.mvi.Event

internal sealed interface AudioLibraryEvent : Event {
    // User actions
    data class OnTrackClick(val item: AudioItem) : AudioLibraryEvent

    /** Also a one-off UI effect: the screen asks for the permission. */
    data object OnGrantPermissionClick : AudioLibraryEvent

    /** Also a one-off UI effect: the screen opens the system's page of access to all files. */
    data object OnAllFilesAccessClick : AudioLibraryEvent
    data object OnAllFilesAccessDismiss : AudioLibraryEvent

    // Internal events
    /** The screen asked by itself, the first time. */
    data object OnPermissionAsk : AudioLibraryEvent

    /** Whether the app may read the audio, and all files (the CUE sheets); the screen checks on every resume. */
    data class OnPermissionCheck(val granted: Boolean, val allFilesAccess: Boolean = true) : AudioLibraryEvent
    data class OnTracksChange(val tracks: List<AudioItem>) : AudioLibraryEvent
}
