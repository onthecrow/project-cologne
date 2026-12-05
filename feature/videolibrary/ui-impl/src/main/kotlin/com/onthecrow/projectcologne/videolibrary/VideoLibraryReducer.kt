package com.onthecrow.projectcologne.videolibrary

import com.onthecrow.projectcologne.core.mvi.Reducer

internal class VideoLibraryReducer : Reducer<VideoLibraryState, VideoLibraryEvent> {
    override suspend fun reduce(state: VideoLibraryState, event: VideoLibraryEvent): VideoLibraryState = when (event) {
        is VideoLibraryEvent.OnPermissionCheck -> state.copy(permissionGranted = event.granted)
        VideoLibraryEvent.OnPermissionAsk -> state.copy(isPermissionAsked = true)
        is VideoLibraryEvent.OnVideosChange -> state.copy(videos = event.videos)
        is VideoLibraryEvent.OnVideoClick,
        VideoLibraryEvent.OnGrantPermissionClick,
        -> state
    }
}
