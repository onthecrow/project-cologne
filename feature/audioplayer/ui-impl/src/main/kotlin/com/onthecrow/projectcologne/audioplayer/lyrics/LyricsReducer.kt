package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.mvi.Reducer
import com.onthecrow.projectcologne.core.playback.PlaybackStatus

internal class LyricsReducer : Reducer<LyricsState, LyricsEvent> {
    override suspend fun reduce(state: LyricsState, event: LyricsEvent): LyricsState = when (event) {
        LyricsEvent.OnLoadStart -> state.copy(isLoading = true)
        // Nothing found on a second look (offline, say) keeps what was found before.
        is LyricsEvent.OnLyricsLoad -> state.copy(
            isLoading = false,
            variants = event.result.variants.ifEmpty { state.variants },
            error = event.result.error,
        )
        is LyricsEvent.OnChoiceChange -> state.copy(chosenId = event.id)
        is LyricsEvent.OnOnlineLookupChange -> state.copy(isOnlineLookupEnabled = event.enabled)
        is LyricsEvent.OnOnlineLookupToggle -> state.copy(isOnlineLookupEnabled = event.enabled)
        is LyricsEvent.OnPlayPauseClick -> state.copy(isPlaying = event.play)
        is LyricsEvent.OnWaveformLoad -> state.copy(waveform = event.waveform)
        is LyricsEvent.OnSeek -> state.copy(seekPositionMs = event.positionMs)
        is LyricsEvent.OnSeekFinish -> state.copy(seekPositionMs = null, positionMs = event.positionMs)
        // Shown at once where it was tapped, not a report later.
        is LyricsEvent.OnLineClick -> state.copy(positionMs = event.startMs)
        is LyricsEvent.OnPlaybackChange -> reducePlayback(state, event)
        LyricsEvent.OnBackClick,
        LyricsEvent.OnVersionsClick,
        LyricsEvent.OnRetryClick,
        LyricsEvent.OnSeekBackClick,
        LyricsEvent.OnSeekForwardClick,
        -> state
    }

    private fun reducePlayback(state: LyricsState, event: LyricsEvent.OnPlaybackChange): LyricsState {
        val playback = event.playback
        val media = playback.media
        if (media?.uri != state.uri) return state.copy(isPlaying = false, isBuffering = false, isOtherPlaying = true)
        val hasFailed = playback.status == PlaybackStatus.Error
        return state.copy(
            title = media.title,
            artist = media.subtitle ?: state.artist,
            isPlaying = playback.playWhenReady && !hasFailed && playback.status != PlaybackStatus.Ended,
            isBuffering = playback.status == PlaybackStatus.Buffering,
            hasFailed = hasFailed,
            isOtherPlaying = false,
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            isSeekable = playback.isSeekable,
        )
    }
}
