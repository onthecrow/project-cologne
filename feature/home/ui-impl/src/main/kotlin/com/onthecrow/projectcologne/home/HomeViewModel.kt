package com.onthecrow.projectcologne.home

import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.audioplayer.AudioPlayerDestination
import com.onthecrow.projectcologne.core.media.MediaType
import com.onthecrow.projectcologne.core.media.ResolveMediaFileUseCase
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.PlaylistSource
import com.onthecrow.projectcologne.videoplayer.VideoPlayerDestination
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

internal class HomeViewModel(
    reducer: HomeReducer,
    private val resolveMediaFileUseCase: ResolveMediaFileUseCase,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
) : BaseViewModel<HomeEvent, HomeState, HomeReducer>(HomeState(), reducer) {

    init {
        eventFlow.filterIsInstance<HomeEvent.OnFilePick>()
            .mapNotNull { it.uri }
            .onEach(::openPickedFile)
            .launchIn(viewModelScope)
    }

    /** A file picked in the system picker: played on its own, in its player. */
    private fun openPickedFile(uri: String) {
        viewModelScope.launch {
            val file = resolveMediaFileUseCase(uri)
            val playback = playbackController.state.value
            // The one playing is only opened.
            if (playback.media?.uri != file.uri || playback.status == PlaybackStatus.Error) {
                val kind = if (file.type == MediaType.Video) MediaKind.Video else MediaKind.Audio
                playbackController.play(
                    listOf(PlaybackMedia(uri = file.uri, title = file.name, kind = kind, subtitle = file.artist)),
                    startIndex = 0,
                    source = PlaylistSource.File,
                )
            }
            navigator.navigate(
                when (file.type) {
                    MediaType.Video -> VideoPlayerDestination(file.uri, file.name)
                    MediaType.Audio -> AudioPlayerDestination(file.uri, file.name, file.artist)
                },
            )
        }
    }
}
