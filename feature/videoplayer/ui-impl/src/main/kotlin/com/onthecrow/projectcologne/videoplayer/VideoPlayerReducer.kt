package com.onthecrow.projectcologne.videoplayer

import com.onthecrow.projectcologne.core.designsystem.component.Filmstrip
import com.onthecrow.projectcologne.core.mvi.Reducer
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackStatus

internal class VideoPlayerReducer : Reducer<VideoPlayerState, VideoPlayerEvent> {
    override suspend fun reduce(state: VideoPlayerState, event: VideoPlayerEvent): VideoPlayerState = when (event) {
        is VideoPlayerEvent.OnPlaybackChange -> reducePlaybackChange(state, event)
        VideoPlayerEvent.OnScreenTap -> state.copy(controlsVisible = !state.controlsVisible)
        is VideoPlayerEvent.OnPlayPauseClick -> state.copy(isPlaying = event.play, controlsVisible = true)
        is VideoPlayerEvent.OnSeek -> state.copy(seekPositionMs = event.positionMs, controlsVisible = true)
        is VideoPlayerEvent.OnSeekFinish -> state.copy(seekPositionMs = null, positionMs = event.positionMs)
        // Not while paused or while the thumb is held: the controls are what the user is looking at.
        VideoPlayerEvent.OnControlsTimeout ->
            if (state.isPlaying && state.seekPositionMs == null && !state.hasFailed) state.copy(controlsVisible = false) else state
        VideoPlayerEvent.OnPreviousClick,
        VideoPlayerEvent.OnNextClick,
        VideoPlayerEvent.OnShuffleClick,
        VideoPlayerEvent.OnRepeatClick,
        -> state.copy(controlsVisible = true)
        is VideoPlayerEvent.OnDebugInfoChange -> state.copy(debugInfo = event.info)
        is VideoPlayerEvent.OnFilmstripChange -> if (event.uri == state.uri) state.copy(filmstrip = event.filmstrip) else state
        VideoPlayerEvent.OnBackClick,
        VideoPlayerEvent.OnStop,
        -> state
    }

    private fun reducePlaybackChange(state: VideoPlayerState, event: VideoPlayerEvent.OnPlaybackChange): VideoPlayerState {
        val playback = event.playback
        // The player was stopped, or plays audio now: keep the last picture of the state until the screen closes.
        val media = playback.media
        if (media == null || media.kind != MediaKind.Video) return state
        // The playlist went on to another video: none of the last one's strip.
        val shown = if (media.uri == state.uri) {
            state
        } else {
            state.copy(uri = media.uri, filmstrip = Filmstrip.Empty, seekPositionMs = null)
        }
        val hasFailed = playback.status == PlaybackStatus.Error
        val hasEnded = playback.status == PlaybackStatus.Ended
        return shown.copy(
            title = media.title,
            isPlaying = playback.playWhenReady && !hasFailed && !hasEnded,
            isBuffering = playback.status == PlaybackStatus.Buffering,
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            isSeekable = playback.isSeekable,
            isShuffled = playback.isShuffled,
            repeatMode = playback.repeatMode,
            hasNext = playback.hasNext,
            hasPrevious = playback.hasPrevious,
            aspectRatio = playback.videoSize?.aspectRatio ?: state.aspectRatio,
            videoDecoder = playback.videoDecoder,
            audioDecoder = playback.audioDecoder,
            hasFailed = hasFailed,
            errorMessage = playback.errorMessage,
            controlsVisible = state.controlsVisible || hasFailed || hasEnded,
        )
    }
}
