package com.onthecrow.projectcologne.videoplayer

import android.view.Surface
import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackDiagnostics
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

internal class VideoPlayerViewModel(
    reducer: VideoPlayerReducer,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
    destination: VideoPlayerDestination,
    diagnostics: PlaybackDiagnostics?,
) : BaseViewModel<VideoPlayerEvent, VideoPlayerState, VideoPlayerReducer>(
    VideoPlayerState(title = destination.title),
    reducer,
) {

    private val media = PlaybackMedia(uri = destination.uri, title = destination.title, kind = MediaKind.Video)
    private var controlsTimeout: Job? = null

    init {
        bindEventHandlers()
        // Before the state is observed: until then it describes whatever played before.
        playbackController.play(media)
        playbackController.state
            .onEach { onEvent(VideoPlayerEvent.OnPlaybackChange(it)) }
            .launchIn(viewModelScope)
        diagnostics?.debugInfo
            ?.onEach { onEvent(VideoPlayerEvent.OnDebugInfoChange(it)) }
            ?.launchIn(viewModelScope)
        restartControlsTimeout()
    }

    /**
     * Not an event: the player has to let go of a surface before `surfaceDestroyed` returns, and events
     * are handled after it.
     */
    fun onSurfaceChange(surface: Surface?) {
        playbackController.setVideoSurface(surface)
    }

    private fun bindEventHandlers() {
        eventFlow.onEach { event ->
            when (event) {
                VideoPlayerEvent.OnBackClick -> navigator.navigateBack()
                is VideoPlayerEvent.OnPlayPauseClick ->
                    if (event.play) playbackController.resume() else playbackController.pause()
                VideoPlayerEvent.OnSeekBackClick -> seekBy(-SEEK_STEP_MS)
                VideoPlayerEvent.OnSeekForwardClick -> seekBy(SEEK_STEP_MS)
                is VideoPlayerEvent.OnSeekFinish -> playbackController.seekTo(event.positionMs)
                VideoPlayerEvent.OnStop -> playbackController.pause()
                is VideoPlayerEvent.OnSeek,
                VideoPlayerEvent.OnScreenTap,
                VideoPlayerEvent.OnControlsTimeout,
                is VideoPlayerEvent.OnPlaybackChange,
                is VideoPlayerEvent.OnDebugInfoChange,
                -> Unit
            }
            if (event.isUserAction()) restartControlsTimeout()
        }.launchIn(viewModelScope)
    }

    private fun seekBy(deltaMs: Long) {
        val playback = playbackController.state.value
        val target = playback.positionMs + deltaMs
        playbackController.seekTo(if (playback.durationMs > 0) target.coerceIn(0, playback.durationMs) else target)
    }

    private fun restartControlsTimeout() {
        controlsTimeout?.cancel()
        controlsTimeout = viewModelScope.launch {
            delay(CONTROLS_TIMEOUT_MS)
            onEvent(VideoPlayerEvent.OnControlsTimeout)
        }
    }

    private fun VideoPlayerEvent.isUserAction(): Boolean = when (this) {
        is VideoPlayerEvent.OnPlaybackChange,
        is VideoPlayerEvent.OnDebugInfoChange,
        VideoPlayerEvent.OnControlsTimeout,
        VideoPlayerEvent.OnStop,
        -> false
        else -> true
    }

    override fun onCleared() {
        // Unless something else has started playing since.
        if (playbackController.state.value.media == media) {
            playbackController.setVideoSurface(null)
            playbackController.stop()
        }
    }

    companion object {
        const val SEEK_STEP_MS = 10_000L
        private const val CONTROLS_TIMEOUT_MS = 3_500L
    }
}
