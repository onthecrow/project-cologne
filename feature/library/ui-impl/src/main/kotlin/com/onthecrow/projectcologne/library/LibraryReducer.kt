package com.onthecrow.projectcologne.library

import com.onthecrow.projectcologne.core.mvi.Reducer
import com.onthecrow.projectcologne.library.domain.model.MediaType

internal class LibraryReducer : Reducer<LibraryState, LibraryEvent> {
    override suspend fun reduce(state: LibraryState, event: LibraryEvent): LibraryState = when (event) {
        is LibraryEvent.OnTabSelect -> state.copy(selectedTab = event.type)
        is LibraryEvent.OnPermissionCheck -> state.copy(permissionGranted = event.granted)
        is LibraryEvent.OnFilesChange -> when (event.type) {
            MediaType.Video -> state.copy(videos = event.items)
            MediaType.Audio -> state.copy(audios = event.items)
        }
        is LibraryEvent.OnNowPlayingChange -> state.copy(nowPlaying = event.nowPlaying)
        is LibraryEvent.OnFileClick,
        is LibraryEvent.OnFilePick,
        is LibraryEvent.OnNowPlayingClick,
        is LibraryEvent.OnNowPlayingToggleClick,
        LibraryEvent.OnOpenFileClick,
        LibraryEvent.OnGrantPermissionClick,
        -> state
    }
}
