package com.onthecrow.projectcologne.audioplayer.lyrics

import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.audioplayer.LyricsVersionsDestination
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.LyricsLoader
import com.onthecrow.projectcologne.core.playback.LyricsSettings
import com.onthecrow.projectcologne.core.playback.PlaybackController
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

internal class LyricsVersionsViewModel(
    reducer: LyricsVersionsReducer,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
    private val lyricsLoader: LyricsLoader,
    private val lyricsSettings: LyricsSettings,
    destination: LyricsVersionsDestination,
) : BaseViewModel<LyricsVersionsEvent, LyricsVersionsState, LyricsVersionsReducer>(
    LyricsVersionsState(
        uri = destination.uri,
        title = destination.title,
        artist = destination.artist,
        isOnlineLookupEnabled = lyricsSettings.isOnlineLookupEnabled.value,
    ),
    reducer,
) {

    /** Declared before init, which starts it. */
    private var loadJob: Job? = null

    init {
        bindEventHandlers()
        // Mostly kept already: the lyrics screen, which opens this, loaded them.
        load()
        lyricsSettings.chosenLyrics(destination.uri)
            .onEach { onEvent(LyricsVersionsEvent.OnChoiceChange(it)) }
            .launchIn(viewModelScope)
    }

    private fun load() {
        loadJob = viewModelScope.launch {
            onEvent(LyricsVersionsEvent.OnLoadStart)
            onEvent(LyricsVersionsEvent.OnLyricsLoad(loadLyrics(state.value.uri, playbackController, lyricsLoader)))
        }
    }

    private fun bindEventHandlers() {
        eventFlow.onEach { event ->
            when (event) {
                LyricsVersionsEvent.OnBackClick -> navigator.navigateBack()
                is LyricsVersionsEvent.OnVersionClick -> {
                    lyricsSettings.setChosenLyrics(state.value.uri, event.id)
                    navigator.navigateBack()
                }
                LyricsVersionsEvent.OnRetryClick -> if (loadJob?.isActive != true) load()
                LyricsVersionsEvent.OnLoadStart,
                is LyricsVersionsEvent.OnLyricsLoad,
                is LyricsVersionsEvent.OnChoiceChange,
                -> Unit
            }
        }.launchIn(viewModelScope)
    }
}
