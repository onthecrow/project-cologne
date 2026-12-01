package com.onthecrow.projectcologne.videoplayer

import android.view.Surface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.core.designsystem.component.Filmstrip
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackDiagnostics
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.VideoFrameGrabber
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

internal class VideoPlayerViewModel(
    reducer: VideoPlayerReducer,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
    private val frameGrabber: VideoFrameGrabber,
    destination: VideoPlayerDestination,
    diagnostics: PlaybackDiagnostics?,
) : BaseViewModel<VideoPlayerEvent, VideoPlayerState, VideoPlayerReducer>(
    VideoPlayerState(title = destination.title),
    reducer,
) {

    private val media = PlaybackMedia(uri = destination.uri, title = destination.title, kind = MediaKind.Video)
    private var controlsTimeout: Job? = null

    /** Whether the player is in scrubbing mode: from the first [VideoPlayerEvent.OnSeek] of a drag to its end. */
    private var isScrubbing = false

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
        loadFilmstrip()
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
                is VideoPlayerEvent.OnSeek -> {
                    if (!isScrubbing) {
                        isScrubbing = true
                        playbackController.setScrubbing(true)
                    }
                    playbackController.seekTo(event.positionMs)
                }
                is VideoPlayerEvent.OnSeekFinish -> {
                    playbackController.seekTo(event.positionMs)
                    stopScrubbing()
                }
                VideoPlayerEvent.OnStop -> {
                    stopScrubbing()
                    // Not a video opened over this screen, which starts before this one stops.
                    if (playbackController.state.value.media == media) playbackController.pause()
                }
                VideoPlayerEvent.OnScreenTap,
                VideoPlayerEvent.OnControlsTimeout,
                is VideoPlayerEvent.OnPlaybackChange,
                is VideoPlayerEvent.OnDebugInfoChange,
                is VideoPlayerEvent.OnFilmstripChange,
                -> Unit
            }
            if (event.isUserAction()) restartControlsTimeout()
        }.launchIn(viewModelScope)
    }

    private fun stopScrubbing() {
        if (!isScrubbing) return
        isScrubbing = false
        playbackController.setScrubbing(false)
    }

    /**
     * Decodes the frames of the seek bar's strip, coarse to fine: the middle first, then the middles of the
     * halves, and so on, so the strip looks whole early and sharpens as it goes.
     */
    private fun loadFilmstrip() = viewModelScope.launch {
        // After the player has the media: it starts sooner without the competition, and knows the duration.
        val playback = playbackController.state.first { it.durationMs > 0 || it.status == PlaybackStatus.Error }
        val frames = frameGrabber.open(media.uri) ?: return@launch
        try {
            val durationMs = playback.durationMs.takeIf { it > 0 } ?: frames.durationMs ?: return@launch
            val aspectRatio = frames.aspectRatio.takeIf { it > 0f } ?: playback.videoSize?.aspectRatio ?: DEFAULT_ASPECT_RATIO
            val count = (durationMs / MIN_FILMSTRIP_SPACING_MS).toInt().coerceIn(1, FILMSTRIP_FRAMES)
            val images = arrayOfNulls<ImageBitmap>(count)
            for (index in coarseToFine(count)) {
                val timeMs = (index + 0.5) * durationMs / count
                val bitmap = frames.frameAt(timeMs.toLong(), FILMSTRIP_FRAME_HEIGHT_PX) ?: continue
                images[index] = bitmap.asImageBitmap()
                onEvent(VideoPlayerEvent.OnFilmstripChange(Filmstrip(images.toList(), aspectRatio)))
            }
        } finally {
            frames.close()
        }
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
        is VideoPlayerEvent.OnFilmstripChange,
        VideoPlayerEvent.OnControlsTimeout,
        VideoPlayerEvent.OnStop,
        -> false
        else -> true
    }

    override fun onCleared() {
        stopScrubbing()
        // Unless something else has started playing since.
        if (playbackController.state.value.media == media) {
            playbackController.setVideoSurface(null)
            playbackController.stop()
        }
    }

    companion object {
        const val SEEK_STEP_MS = 10_000L
        private const val CONTROLS_TIMEOUT_MS = 3_500L

        /** Frames of the strip at most: a landscape phone shows about a dozen tiles. */
        private const val FILMSTRIP_FRAMES = 20

        /** Closer than this, frames would mostly repeat the same key frame. */
        private const val MIN_FILMSTRIP_SPACING_MS = 1_000L

        /** A tile is 44 dp tall: sharp up to about 3.3x screens. */
        private const val FILMSTRIP_FRAME_HEIGHT_PX = 144
        private const val DEFAULT_ASPECT_RATIO = 16f / 9f

        /** `0 until count` in the order that halves the largest gap first. */
        internal fun coarseToFine(count: Int): List<Int> {
            val order = ArrayList<Int>(count)
            val ranges = ArrayDeque<IntRange>().apply { add(0 until count) }
            while (ranges.isNotEmpty()) {
                val range = ranges.removeFirst()
                if (range.isEmpty()) continue
                val middle = (range.first + range.last) / 2
                order += middle
                ranges += range.first until middle
                ranges += middle + 1..range.last
            }
            return order
        }
    }
}
