package com.onthecrow.projectcologne.audioplayer

import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackDiagnostics
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

internal class AudioPlayerViewModel(
    reducer: AudioPlayerReducer,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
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
                AudioPlayerEvent.OnSeekForwardClick -> seekBy(SEEK_STEP_MS)
                is AudioPlayerEvent.OnSeekFinish -> playbackController.seekTo(event.positionMs)
                is AudioPlayerEvent.OnSeek,
                is AudioPlayerEvent.OnPlaybackChange,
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
