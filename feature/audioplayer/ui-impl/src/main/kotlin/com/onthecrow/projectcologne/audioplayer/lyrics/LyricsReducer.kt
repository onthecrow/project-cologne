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
        // Shown at once where it was tapped, not a report later.
        is LyricsEvent.OnLineClick -> state.copy(positionMs = event.startMs)
        is LyricsEvent.OnPlaybackChange -> reducePlayback(state, event)
        LyricsEvent.OnVersionsClick,
        LyricsEvent.OnRetryClick,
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
            )
        }
        val hasFailed = playback.status == PlaybackStatus.Error
        return shown.copy(
            title = media.title,
            artist = media.subtitle ?: shown.artist,
            isPlaying = playback.playWhenReady && !hasFailed && playback.status != PlaybackStatus.Ended,
            isBuffering = playback.status == PlaybackStatus.Buffering,
            hasFailed = hasFailed,
            isOtherPlaying = false,
            positionMs = playback.positionMs,
        )
    }
}
