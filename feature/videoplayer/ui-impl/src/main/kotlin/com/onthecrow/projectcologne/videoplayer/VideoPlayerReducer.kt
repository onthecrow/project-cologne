package com.onthecrow.projectcologne.videoplayer

import com.onthecrow.projectcologne.core.mvi.Reducer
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
        VideoPlayerEvent.OnSeekBackClick,
        VideoPlayerEvent.OnSeekForwardClick,
        -> state.copy(controlsVisible = true)
        is VideoPlayerEvent.OnDebugInfoChange -> state.copy(debugInfo = event.info)
        is VideoPlayerEvent.OnFilmstripChange -> state.copy(filmstrip = event.filmstrip)
        VideoPlayerEvent.OnBackClick,
        VideoPlayerEvent.OnStop,
        -> state
    }

    private fun reducePlaybackChange(state: VideoPlayerState, event: VideoPlayerEvent.OnPlaybackChange): VideoPlayerState {
        val playback = event.playback
        // The player was stopped: keep the last picture of the state until the screen closes.
        if (playback.media == null) return state
        val hasFailed = playback.status == PlaybackStatus.Error
        val hasEnded = playback.status == PlaybackStatus.Ended
        return state.copy(
            isPlaying = playback.playWhenReady && !hasFailed && !hasEnded,
            isBuffering = playback.status == PlaybackStatus.Buffering,
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            isSeekable = playback.isSeekable,
            aspectRatio = playback.videoSize?.aspectRatio ?: state.aspectRatio,
            videoDecoder = playback.videoDecoder,
            audioDecoder = playback.audioDecoder,
            hasFailed = hasFailed,
            errorMessage = playback.errorMessage,
            controlsVisible = state.controlsVisible || hasFailed || hasEnded,
        )
    }
}
