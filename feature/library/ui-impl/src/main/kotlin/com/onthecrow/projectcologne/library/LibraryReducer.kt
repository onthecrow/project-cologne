package com.onthecrow.projectcologne.library

import com.onthecrow.projectcologne.core.mvi.Reducer
import com.onthecrow.projectcologne.library.domain.model.MediaType

internal class LibraryReducer : Reducer<LibraryState, LibraryEvent> {
    override suspend fun reduce(state: LibraryState, event: LibraryEvent): LibraryState = when (event) {
        is LibraryEvent.OnTabSelect -> state.copy(selectedTab = event.type)
        is LibraryEvent.OnPermissionCheck -> state.copy(permissionGranted = event.granted, allFilesAccess = event.allFilesAccess)
        LibraryEvent.OnAllFilesAccessDismiss -> state.copy(isAllFilesAccessDismissed = true)
        is LibraryEvent.OnFilesChange -> when (event.type) {
            MediaType.Video -> state.copy(videos = event.items)
            MediaType.Audio -> state.copy(audios = event.items)
        }
        is LibraryEvent.OnNowPlayingChange -> state.copy(nowPlaying = event.nowPlaying)
        is LibraryEvent.OnNowPlayingWaveformChange -> state.copy(nowPlayingWaveform = event.waveform)
        is LibraryEvent.OnNowPlayingSeek -> state.copy(nowPlayingSeekMs = event.positionMs)
        // Shown where it was let go until the player reports from there.
        is LibraryEvent.OnNowPlayingSeekFinish -> state.copy(
            nowPlayingSeekMs = null,
            nowPlaying = state.nowPlaying?.copy(positionMs = event.positionMs),
        )
        is LibraryEvent.OnFileClick,
        is LibraryEvent.OnFilePick,
        is LibraryEvent.OnNowPlayingClick,
        is LibraryEvent.OnNowPlayingToggleClick,
        LibraryEvent.OnOpenFileClick,
        LibraryEvent.OnGrantPermissionClick,
        LibraryEvent.OnAllFilesAccessClick,
        -> state
    }
}
