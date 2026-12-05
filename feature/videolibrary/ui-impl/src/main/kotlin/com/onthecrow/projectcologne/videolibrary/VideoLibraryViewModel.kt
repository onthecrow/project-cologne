package com.onthecrow.projectcologne.videolibrary

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.core.designsystem.util.formatFileSize
import com.onthecrow.projectcologne.core.designsystem.util.formatPlaybackTime
import com.onthecrow.projectcologne.core.media.MediaFile
import com.onthecrow.projectcologne.core.media.MediaType
import com.onthecrow.projectcologne.core.media.ObserveMediaFilesUseCase
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.PlaylistSource
import com.onthecrow.projectcologne.videoplayer.VideoPlayerDestination
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

internal class VideoLibraryViewModel(
    reducer: VideoLibraryReducer,
    private val observeMediaFilesUseCase: ObserveMediaFilesUseCase,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
) : BaseViewModel<VideoLibraryEvent, VideoLibraryState, VideoLibraryReducer>(VideoLibraryState(), reducer) {

    init {
        eventFlow.filterIsInstance<VideoLibraryEvent.OnVideoClick>()
            .onEach { openVideo(it.item) }
            .launchIn(viewModelScope)
        observeVideos()
    }

    /** Queries start with the permission and restart when it comes back after being taken away. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeVideos() {
        eventFlow.filterIsInstance<VideoLibraryEvent.OnPermissionCheck>()
            .map { it.granted }
            .distinctUntilChanged()
            .flatMapLatest { granted ->
                if (!granted) {
                    emptyFlow()
                } else {
                    observeMediaFilesUseCase(MediaType.Video)
                        .map<_, VideoLibraryEvent> { files -> VideoLibraryEvent.OnVideosChange(files.map { it.toItem() }) }
                        .catch { error ->
                            Log.e(TAG, "Can't read the video library", error)
                            emit(VideoLibraryEvent.OnVideosChange(emptyList()))
                        }
                }
            }
            .onEach(::onEvent)
            .launchIn(viewModelScope)
    }

    /** Plays [item] in the playlist of the whole list, and opens its player; the video playing is only opened. */
    private fun openVideo(item: VideoItem) {
        val playback = playbackController.state.value
        if (playback.media?.uri != item.uri || playback.status == PlaybackStatus.Error) {
            val videos = state.value.videos?.takeIf { list -> list.any { it.uri == item.uri } } ?: listOf(item)
            playbackController.play(
                videos.map { PlaybackMedia(uri = it.uri, title = it.name, kind = MediaKind.Video) },
                videos.indexOfFirst { it.uri == item.uri },
                source = PlaylistSource.Library,
            )
        }
        navigator.navigate(VideoPlayerDestination(item.uri, item.name))
    }

    private companion object {
        const val TAG = "VideoLibraryViewModel"
    }
}

internal fun MediaFile.toItem(): VideoItem = VideoItem(
    uri = uri,
    name = name,
    details = listOfNotNull(durationMs?.let(::formatPlaybackTime), sizeBytes?.let(::formatFileSize)).joinToString(" · "),
)
