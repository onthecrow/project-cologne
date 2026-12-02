package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.mvi.Reducer

internal class LyricsVersionsReducer : Reducer<LyricsVersionsState, LyricsVersionsEvent> {
    override suspend fun reduce(state: LyricsVersionsState, event: LyricsVersionsEvent): LyricsVersionsState = when (event) {
        LyricsVersionsEvent.OnLoadStart -> state.copy(isLoading = true)
        // Nothing found on a second look (offline, say) keeps what was found before.
        is LyricsVersionsEvent.OnLyricsLoad -> state.copy(
            isLoading = false,
            variants = event.result.variants.ifEmpty { state.variants },
            error = event.result.error,
        )
        // Marked at once, before the screen closes.
        is LyricsVersionsEvent.OnVersionClick -> state.copy(chosenId = event.id)
        is LyricsVersionsEvent.OnChoiceChange -> state.copy(chosenId = event.id)
        LyricsVersionsEvent.OnBackClick,
        LyricsVersionsEvent.OnRetryClick,
        -> state
    }
}
