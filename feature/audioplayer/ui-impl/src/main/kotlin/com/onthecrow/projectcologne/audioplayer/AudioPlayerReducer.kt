package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.mvi.Reducer
import com.onthecrow.projectcologne.core.playback.PlaybackStatus

internal class AudioPlayerReducer : Reducer<AudioPlayerState, AudioPlayerEvent> {
    override suspend fun reduce(state: AudioPlayerState, event: AudioPlayerEvent): AudioPlayerState = when (event) {
        is AudioPlayerEvent.OnPlaybackChange -> reducePlaybackChange(state, event)
        is AudioPlayerEvent.OnPlayPauseClick -> state.copy(isPlaying = event.play)
        is AudioPlayerEvent.OnSeek -> state.copy(seekPositionMs = event.positionMs, isSeekByHand = event.byHand)
        is AudioPlayerEvent.OnSeekFinish -> state.copy(seekPositionMs = null, positionMs = event.positionMs)
        is AudioPlayerEvent.OnDebugInfoChange -> state.copy(debugInfo = event.info)

        is AudioPlayerEvent.OnArtworkStyleChange -> state.copy(artworkStyle = event.style)
        is AudioPlayerEvent.OnArtworkStyleSelect -> state.copy(artworkStyle = event.style)
        is AudioPlayerEvent.OnOnlineCoverLookupChange -> state.copy(isOnlineCoverLookupEnabled = event.enabled)
        is AudioPlayerEvent.OnOnlineCoverLookupToggle -> state.copy(isOnlineCoverLookupEnabled = event.enabled)
        is AudioPlayerEvent.OnWaveformLoad -> state.copy(waveform = event.waveform)
        is AudioPlayerEvent.OnArtworkLoad -> state.copy(artwork = event.artwork, artworkColor = event.color)
        AudioPlayerEvent.OnBackClick,
        AudioPlayerEvent.OnSeekBackClick,
        AudioPlayerEvent.OnLyricsClick,
        AudioPlayerEvent.OnSeekForwardClick,
        -> state
    }

    private fun reducePlaybackChange(state: AudioPlayerState, event: AudioPlayerEvent.OnPlaybackChange): AudioPlayerState {
        val playback = event.playback
        // Something else took the player over, or it was stopped: the screen keeps what it showed.
        val media = playback.media
        if (media?.uri != state.uri) return state.copy(isPlaying = false, isBuffering = false)
        val hasFailed = playback.status == PlaybackStatus.Error
        return state.copy(
            // The player renames it by its tags once it has read them.
            title = media.title,
            artist = media.subtitle ?: state.artist,
            isPlaying = playback.playWhenReady && !hasFailed && playback.status != PlaybackStatus.Ended,
            isBuffering = playback.status == PlaybackStatus.Buffering,
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            isSeekable = playback.isSeekable,
            decoder = playback.audioDecoder,
            hasFailed = hasFailed,
            errorMessage = playback.errorMessage,
        )
    }
}
