package com.onthecrow.projectcologne.library

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.audioplayer.AudioPlayerDestination
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.PlaylistSource
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.WaveformLoader
import com.onthecrow.projectcologne.library.domain.ObserveMediaFilesUseCase
import com.onthecrow.projectcologne.library.domain.ResolveMediaFileUseCase
import com.onthecrow.projectcologne.library.domain.model.MediaType
import com.onthecrow.projectcologne.library.mapper.toItem
import com.onthecrow.projectcologne.library.mapper.toMedia
import com.onthecrow.projectcologne.library.mapper.toNowPlaying
import com.onthecrow.projectcologne.library.model.LibraryItem
import com.onthecrow.projectcologne.videoplayer.VideoPlayerDestination
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

internal class LibraryViewModel(
    reducer: LibraryReducer,
    private val observeMediaFilesUseCase: ObserveMediaFilesUseCase,
    private val resolveMediaFileUseCase: ResolveMediaFileUseCase,
    private val playbackController: PlaybackController,
    private val waveformLoader: WaveformLoader,
    private val navigator: Navigator,
) : BaseViewModel<LibraryEvent, LibraryState, LibraryReducer>(LibraryState(), reducer) {

    init {
        bindEventHandlers()
        observeMediaFiles()
        observeNowPlaying()
    }

    private fun bindEventHandlers() {
        eventFlow.onEach { event ->
            when (event) {
                // The playlist is the list it was opened from.
                is LibraryEvent.OnFileClick -> openItem(event.item, state.value.itemsOf(event.item.type).orEmpty())
                is LibraryEvent.OnFilePick -> event.uri?.let(::openPickedFile)
                is LibraryEvent.OnNowPlayingClick -> navigator.navigate(
                    AudioPlayerDestination(event.nowPlaying.uri, event.nowPlaying.title, event.nowPlaying.artist),
                )
                is LibraryEvent.OnNowPlayingToggleClick ->
                    if (event.nowPlaying.isPlaying) playbackController.pause() else playbackController.resume()
                is LibraryEvent.OnNowPlayingSeekFinish -> playbackController.seekTo(event.positionMs)
                else -> Unit
            }
        }.launchIn(viewModelScope)
    }

    /** Queries start with the permission and restart when it comes back after being taken away. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeMediaFiles() {
        eventFlow.filterIsInstance<LibraryEvent.OnPermissionCheck>()
            // Access to all files given or taken away lists album images differently: queried again.
            .map { it.granted to it.allFilesAccess }
            .distinctUntilChanged()
            .flatMapLatest { (granted, _) ->
                if (granted) merge(observeItems(MediaType.Video), observeItems(MediaType.Audio)) else emptyFlow()
            }
            .onEach(::onEvent)
            .launchIn(viewModelScope)
    }

    private fun observeItems(type: MediaType): Flow<LibraryEvent> =
        observeMediaFilesUseCase(type)
            .map<_, LibraryEvent> { files -> LibraryEvent.OnFilesChange(type, files.map { it.toItem() }) }
            .catch { error ->
                Log.e(TAG, "Can't read the $type library", error)
                emit(LibraryEvent.OnFilesChange(type, emptyList()))
            }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeNowPlaying() {
        playbackController.state
            .map { it.toNowPlaying() }
            .distinctUntilChanged()
            .onEach { onEvent(LibraryEvent.OnNowPlayingChange(it)) }
            .launchIn(viewModelScope)
        // The waveform of whatever audio plays: none while another one's is read.
        playbackController.state
            .map { playback -> playback.media?.takeIf { it.kind == MediaKind.Audio }?.uri }
            .distinctUntilChanged()
            .flatMapLatest { uri ->
                flow {
                    emit(null)
                    if (uri != null) emitAll(waveformLoader.load(uri))
                }
            }
            .onEach { onEvent(LibraryEvent.OnNowPlayingWaveformChange(it)) }
            .launchIn(viewModelScope)
    }

    /**
     * Plays [item] in the playlist of [playlist] (just it, if it isn't there), and opens its player. The
     * track playing already is only opened.
     */
    private fun openItem(item: LibraryItem, playlist: List<LibraryItem> = emptyList()) {
        val playback = playbackController.state.value
        if (playback.media?.uri != item.uri || playback.status == PlaybackStatus.Error) {
            val fromList = playlist.takeIf { list -> list.any { it.uri == item.uri } }
            val items = fromList ?: listOf(item)
            playbackController.play(
                items.map { it.toMedia() },
                items.indexOfFirst { it.uri == item.uri },
                source = if (fromList != null) PlaylistSource.Library else PlaylistSource.File,
            )
        }
        navigator.navigate(
            when (item.type) {
                MediaType.Video -> VideoPlayerDestination(item.uri, item.name)
                MediaType.Audio -> AudioPlayerDestination(item.uri, item.name, item.artist)
            },
        )
    }

    private fun openPickedFile(uri: String) {
        viewModelScope.launch {
            openItem(resolveMediaFileUseCase(uri).toItem())
        }
    }

    private companion object {
        const val TAG = "LibraryViewModel"
    }
}
