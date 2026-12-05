package com.onthecrow.projectcologne.audioplayer.lyrics

import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.audioplayer.LyricsVersionsDestination
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.LyricsLoader
import com.onthecrow.projectcologne.core.playback.LyricsSettings
import com.onthecrow.projectcologne.core.playback.PlaybackController
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** The song the lyrics are opened for; they follow the playlist on from it. */
internal data class LyricsSong(val uri: String, val title: String, val artist: String?)

/** The lyrics shown inside the player: loaded, chosen among, followed along, tapped to seek. */
internal class LyricsViewModel(
    reducer: LyricsReducer,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
    private val lyricsLoader: LyricsLoader,
    private val lyricsSettings: LyricsSettings,
    song: LyricsSong,
) : BaseViewModel<LyricsEvent, LyricsState, LyricsReducer>(
    LyricsState(
        uri = song.uri,
        title = song.title,
        artist = song.artist,
        isOnlineLookupEnabled = lyricsSettings.isOnlineLookupEnabled.value,
    ),
    reducer,
) {

    /** Declared before init, which starts it. */
    private var loadJob: Job? = null

    init {
        bindEventHandlers()
        playbackController.state
            .onEach { onEvent(LyricsEvent.OnPlaybackChange(it)) }
            .launchIn(viewModelScope)
        // Each song shown, the one opened and those after it in its playlist: its text, and which of its
        // texts the user chose.
        viewModelScope.launch {
            state.map { it.uri }.distinctUntilChanged().collectLatest { uri ->
                load()
                lyricsSettings.chosenLyrics(uri).collect { onEvent(LyricsEvent.OnChoiceChange(it)) }
            }
        }
        // Found from the list of versions after it failed here: shown here too.
        lyricsLoader.saved
            .filter { it == state.value.uri && loadJob?.isActive != true && state.value.error != null }
            .onEach { load() }
            .launchIn(viewModelScope)
        lyricsSettings.isOnlineLookupEnabled
            .drop(1)
            .onEach { enabled ->
                onEvent(LyricsEvent.OnOnlineLookupChange(enabled))
                // Turned on with no text found: it may be online.
                if (enabled && loadJob?.isActive != true && state.value.lyrics == null) load()
            }
            .launchIn(viewModelScope)
    }

    private fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            onEvent(LyricsEvent.OnLoadStart)
            onEvent(LyricsEvent.OnLyricsLoad(loadLyrics(state.value.uri, playbackController, lyricsLoader)))
        }
    }

    private fun bindEventHandlers() {
        eventFlow.onEach { event ->
            when (event) {
                is LyricsEvent.OnLineClick -> {
                    playbackController.seekTo(event.startMs)
                    // A line tapped while paused is meant to be heard.
                    playbackController.resume()
                }
                LyricsEvent.OnVersionsClick -> state.value.let { navigator.navigate(LyricsVersionsDestination(it.uri, it.title, it.artist)) }
                LyricsEvent.OnRetryClick -> if (loadJob?.isActive != true) load()
                LyricsEvent.OnLoadStart,
                is LyricsEvent.OnLyricsLoad,
                is LyricsEvent.OnChoiceChange,
                is LyricsEvent.OnOnlineLookupChange,
                is LyricsEvent.OnPlaybackChange,
                -> Unit
            }
        }.launchIn(viewModelScope)
    }

}
