package com.onthecrow.projectcologne.audioplayer

import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.designsystem.util.seedColor
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.CoverArtSettings
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackDiagnostics
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext

internal class AudioPlayerViewModel(
    reducer: AudioPlayerReducer,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
    private val coverArtSettings: CoverArtSettings,
    destination: AudioPlayerDestination,
    diagnostics: PlaybackDiagnostics?,
) : BaseViewModel<AudioPlayerEvent, AudioPlayerState, AudioPlayerReducer>(
    AudioPlayerState(uri = destination.uri, title = destination.title, artist = destination.artist),
    reducer,
) {

    init {
        bindEventHandlers()
        // Opened from the bar of what is playing: show it, don't start it over. One that failed gets another try.
        val current = playbackController.state.value
        if (current.media?.uri != destination.uri || current.status == PlaybackStatus.Error) {
            playbackController.play(
                PlaybackMedia(
                    uri = destination.uri,
                    title = destination.title,
                    kind = MediaKind.Audio,
                    subtitle = destination.artist,
                ),
            )
        }
        coverArtSettings.isOnlineLookupEnabled
            .onEach { onEvent(AudioPlayerEvent.OnOnlineCoverLookupChange(it)) }
            .launchIn(viewModelScope)
        // The player finds the cover; the screen themes the record by it.
        playbackController.state
            .map { playback -> playback.artwork?.takeIf { playback.media?.uri == destination.uri } }
            .distinctUntilChanged()
            .filterNotNull()
            .onEach { artwork ->
                val color = withContext(Dispatchers.Default) { artwork.seedColor() }
                onEvent(AudioPlayerEvent.OnArtworkLoad(artwork.asImageBitmap(), color))
            }
            .launchIn(viewModelScope)
        playbackController.state
            .onEach { onEvent(AudioPlayerEvent.OnPlaybackChange(it)) }
            .launchIn(viewModelScope)
        diagnostics?.debugInfo
            ?.onEach { onEvent(AudioPlayerEvent.OnDebugInfoChange(it)) }
            ?.launchIn(viewModelScope)
    }

    private fun bindEventHandlers() {
        eventFlow.onEach { event ->
            when (event) {
                AudioPlayerEvent.OnBackClick -> navigator.navigateBack()
                is AudioPlayerEvent.OnPlayPauseClick ->
                    if (event.play) playbackController.resume() else playbackController.pause()
                AudioPlayerEvent.OnSeekBackClick -> seekBy(-SEEK_STEP_MS)
                AudioPlayerEvent.OnLyricsClick -> state.value.let { navigator.navigate(LyricsDestination(it.uri, it.title, it.artist)) }
                AudioPlayerEvent.OnSeekForwardClick -> seekBy(SEEK_STEP_MS)
                is AudioPlayerEvent.OnSeekFinish -> playbackController.seekTo(event.positionMs)
                is AudioPlayerEvent.OnOnlineCoverLookupToggle -> coverArtSettings.setOnlineLookupEnabled(event.enabled)
                is AudioPlayerEvent.OnSeek,
                is AudioPlayerEvent.OnPlaybackChange,
                is AudioPlayerEvent.OnArtworkLoad,
                is AudioPlayerEvent.OnOnlineCoverLookupChange,
                is AudioPlayerEvent.OnDebugInfoChange,
                -> Unit
            }
        }.launchIn(viewModelScope)
    }

    private fun seekBy(deltaMs: Long) {
        val playback = playbackController.state.value
        val target = playback.positionMs + deltaMs
        playbackController.seekTo(if (playback.durationMs > 0) target.coerceIn(0, playback.durationMs) else target)
    }

    companion object {
        const val SEEK_STEP_MS = 10_000L
    }
}
