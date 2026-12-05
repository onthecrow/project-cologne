package com.onthecrow.projectcologne.audioplayer.miniplayer

import com.onthecrow.projectcologne.core.mvi.Reducer

internal class MiniPlayerReducer : Reducer<MiniPlayerState, MiniPlayerEvent> {
    override suspend fun reduce(state: MiniPlayerState, event: MiniPlayerEvent): MiniPlayerState = when (event) {
        // Another track: no cover until its own is ready.
        is MiniPlayerEvent.OnNowPlayingChange -> if (event.nowPlaying?.uri != state.nowPlaying?.uri) {
            state.copy(nowPlaying = event.nowPlaying, artwork = null, artworkColor = null)
        } else {
            state.copy(nowPlaying = event.nowPlaying)
        }
        is MiniPlayerEvent.OnWaveformChange -> state.copy(waveform = event.waveform)
        is MiniPlayerEvent.OnArtworkStyleChange -> state.copy(artworkStyle = event.style)
        // Another track's, come late, is left.
        is MiniPlayerEvent.OnArtworkLoad ->
            if (event.uri == state.nowPlaying?.uri) state.copy(artwork = event.artwork, artworkColor = event.color) else state
        is MiniPlayerEvent.OnTrackDirectionChange -> state.copy(trackDirection = event.direction)
        is MiniPlayerEvent.OnSeek -> state.copy(seekPositionMs = event.positionMs)
        // Shown where it was let go until the player reports from there.
        is MiniPlayerEvent.OnSeekFinish -> state.copy(
            seekPositionMs = null,
            nowPlaying = state.nowPlaying?.copy(positionMs = event.positionMs),
        )
        MiniPlayerEvent.OnClick,
        MiniPlayerEvent.OnPlayPauseClick,
        MiniPlayerEvent.OnPreviousClick,
        MiniPlayerEvent.OnNextClick,
        -> state
    }
}
