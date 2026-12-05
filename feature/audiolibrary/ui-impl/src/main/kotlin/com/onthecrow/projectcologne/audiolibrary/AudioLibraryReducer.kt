package com.onthecrow.projectcologne.audiolibrary

import com.onthecrow.projectcologne.core.mvi.Reducer

internal class AudioLibraryReducer : Reducer<AudioLibraryState, AudioLibraryEvent> {
    override suspend fun reduce(state: AudioLibraryState, event: AudioLibraryEvent): AudioLibraryState = when (event) {
        is AudioLibraryEvent.OnPermissionCheck -> state.copy(permissionGranted = event.granted, allFilesAccess = event.allFilesAccess)
        AudioLibraryEvent.OnPermissionAsk -> state.copy(isPermissionAsked = true)
        AudioLibraryEvent.OnAllFilesAccessDismiss -> state.copy(isAllFilesAccessDismissed = true)
        is AudioLibraryEvent.OnTracksChange -> state.copy(tracks = event.tracks)
        is AudioLibraryEvent.OnTrackClick,
        AudioLibraryEvent.OnGrantPermissionClick,
        AudioLibraryEvent.OnAllFilesAccessClick,
        -> state
    }
}
