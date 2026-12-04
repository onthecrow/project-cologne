package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.mvi.Reducer
import com.onthecrow.projectcologne.core.playback.MediaKind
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
        is LyricsEvent.OnWaveformLoad -> if (event.uri == state.uri) state.copy(waveform = event.waveform) else state
        is LyricsEvent.OnSeek -> state.copy(seekPositionMs = event.positionMs)
        is LyricsEvent.OnSeekFinish -> state.copy(seekPositionMs = null, positionMs = event.positionMs)
        // Shown at once where it was tapped, not a report later.
        is LyricsEvent.OnLineClick -> state.copy(positionMs = event.startMs)
        is LyricsEvent.OnPlaybackChange -> reducePlayback(state, event)
        LyricsEvent.OnBackClick,
        LyricsEvent.OnVersionsClick,
        LyricsEvent.OnRetryClick,
        LyricsEvent.OnPreviousClick,
        LyricsEvent.OnNextClick,
        LyricsEvent.OnShuffleClick,
        LyricsEvent.OnRepeatClick,
        -> state
    }

    private fun reducePlayback(state: LyricsState, event: LyricsEvent.OnPlaybackChange): LyricsState {
        val playback = event.playback
        val media = playback.media
        // A video took the player over, or it was stopped: the text stands still.
        if (media == null || media.kind != MediaKind.Audio) return state.copy(isPlaying = false, isBuffering = false, isOtherPlaying = true)
        // The playlist went on to another song: its text is looked for.
        val shown = if (media.uri == state.uri) {
            state
        } else {
            state.copy(
                uri = media.uri,
                artist = null,
                isLoading = true,
                variants = emptyList(),
                chosenId = null,
                error = null,
                waveform = null,
                seekPositionMs = null,
            )
        }
        val hasFailed = playback.status == PlaybackStatus.Error
        return shown.copy(
            // The file's name until the tags are read: kept back.
            title = if (playback.isTagsRead) media.title else shown.title,
            artist = if (playback.isTagsRead) media.subtitle ?: shown.artist else shown.artist,
            isTitleKnown = playback.isTagsRead,
            isPlaying = playback.playWhenReady && !hasFailed && playback.status != PlaybackStatus.Ended,
            isBuffering = playback.status == PlaybackStatus.Buffering,
            hasFailed = hasFailed,
            isOtherPlaying = false,
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            isSeekable = playback.isSeekable,
            isShuffled = playback.isShuffled,
            repeatMode = playback.repeatMode,
            hasNext = playback.hasNext,
        )
    }
}
