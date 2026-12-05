package com.onthecrow.projectcologne.audiolibrary

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.audiolibrary.domain.ObserveAudioTracksUseCase
import com.onthecrow.projectcologne.audioplayer.AudioPlayerDestination
import com.onthecrow.projectcologne.core.designsystem.util.formatFileSize
import com.onthecrow.projectcologne.core.designsystem.util.formatPlaybackTime
import com.onthecrow.projectcologne.core.media.MediaFile
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.PlaylistSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

internal class AudioLibraryViewModel(
    reducer: AudioLibraryReducer,
    private val observeAudioTracksUseCase: ObserveAudioTracksUseCase,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
) : BaseViewModel<AudioLibraryEvent, AudioLibraryState, AudioLibraryReducer>(AudioLibraryState(), reducer) {

    init {
        eventFlow.filterIsInstance<AudioLibraryEvent.OnTrackClick>()
            .onEach { openTrack(it.item) }
            .launchIn(viewModelScope)
        observeTracks()
    }

    /** Queries start with the permission and restart when it comes back after being taken away. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeTracks() {
        eventFlow.filterIsInstance<AudioLibraryEvent.OnPermissionCheck>()
            // Access to all files given or taken away lists album images differently: queried again.
            .map { it.granted to it.allFilesAccess }
            .distinctUntilChanged()
            .flatMapLatest { (granted, _) ->
                if (!granted) {
                    emptyFlow()
                } else {
                    observeAudioTracksUseCase()
                        .map<_, AudioLibraryEvent> { files -> AudioLibraryEvent.OnTracksChange(files.map { it.toItem() }) }
                        .catch { error ->
                            Log.e(TAG, "Can't read the audio library", error)
                            emit(AudioLibraryEvent.OnTracksChange(emptyList()))
                        }
                }
            }
            .onEach(::onEvent)
            .launchIn(viewModelScope)
    }

    /** Plays [item] in the playlist of the whole list, and opens its player; the track playing is only opened. */
    private fun openTrack(item: AudioItem) {
        val playback = playbackController.state.value
        if (playback.media?.uri != item.uri || playback.status == PlaybackStatus.Error) {
            val tracks = state.value.tracks?.takeIf { list -> list.any { it.uri == item.uri } } ?: listOf(item)
            playbackController.play(
                tracks.map { it.toMedia() },
                tracks.indexOfFirst { it.uri == item.uri },
                source = PlaylistSource.Library,
            )
        }
        navigator.navigate(AudioPlayerDestination(item.uri, item.name, item.artist))
    }

    private companion object {
        const val TAG = "AudioLibraryViewModel"
    }
}

internal fun MediaFile.toItem(): AudioItem = AudioItem(
    uri = uri,
    name = name,
    details = listOfNotNull(artist, durationMs?.let(::formatPlaybackTime), sizeBytes?.let(::formatFileSize)).joinToString(" · "),
    artist = artist,
)

private fun AudioItem.toMedia(): PlaybackMedia = PlaybackMedia(uri = uri, title = name, kind = MediaKind.Audio, subtitle = artist)
