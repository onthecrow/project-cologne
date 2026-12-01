package com.onthecrow.projectcologne.audioplayer.lyrics

import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.audioplayer.AudioPlayerViewModel
import com.onthecrow.projectcologne.audioplayer.LyricsDestination
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.LyricsLoader
import com.onthecrow.projectcologne.core.playback.LyricsSettings
import com.onthecrow.projectcologne.core.playback.PlaybackController
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class LyricsViewModel(
    reducer: LyricsReducer,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
    private val lyricsLoader: LyricsLoader,
    private val lyricsSettings: LyricsSettings,
    destination: LyricsDestination,
) : BaseViewModel<LyricsEvent, LyricsState, LyricsReducer>(
    LyricsState(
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
        playbackController.state
            .onEach { onEvent(LyricsEvent.OnPlaybackChange(it)) }
            .launchIn(viewModelScope)
        load()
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
        loadJob = viewModelScope.launch {
            onEvent(LyricsEvent.OnLoadStart)
            val uri = state.value.uri
            // The length tells versions of a song apart online; the player knows it a moment after it starts.
            val durationMs = withTimeoutOrNull(DURATION_WAIT_MS) {
                playbackController.state.first { it.media?.uri != uri || it.durationMs > 0 }
            }?.takeIf { it.media?.uri == uri }?.durationMs
            onEvent(LyricsEvent.OnLyricsLoad(lyricsLoader.load(uri, durationMs)))
        }
    }

    private fun bindEventHandlers() {
        eventFlow.onEach { event ->
            when (event) {
                LyricsEvent.OnBackClick -> navigator.navigateBack()
                is LyricsEvent.OnLineClick -> {
                    playbackController.seekTo(event.startMs)
                    // A line tapped while paused is meant to be heard.
                    playbackController.resume()
                }
                is LyricsEvent.OnPlayPauseClick -> if (event.play) playbackController.resume() else playbackController.pause()
                LyricsEvent.OnSeekBackClick -> seekBy(-AudioPlayerViewModel.SEEK_STEP_MS)
                LyricsEvent.OnSeekForwardClick -> seekBy(AudioPlayerViewModel.SEEK_STEP_MS)
                is LyricsEvent.OnSeekFinish -> playbackController.seekTo(event.positionMs)
                is LyricsEvent.OnOnlineLookupToggle -> lyricsSettings.setOnlineLookupEnabled(event.enabled)
                is LyricsEvent.OnSeek,
                LyricsEvent.OnLoadStart,
                is LyricsEvent.OnLyricsLoad,
                is LyricsEvent.OnOnlineLookupChange,
                is LyricsEvent.OnPlaybackChange,
                -> Unit
            }
        }.launchIn(viewModelScope)
    }

    private fun seekBy(deltaMs: Long) {
        val playback = playbackController.state.value
        if (playback.media?.uri != state.value.uri) return
        val target = playback.positionMs + deltaMs
        playbackController.seekTo(if (playback.durationMs > 0) target.coerceIn(0, playback.durationMs) else target)
    }

    private companion object {
        const val DURATION_WAIT_MS = 3_000L
    }
}
