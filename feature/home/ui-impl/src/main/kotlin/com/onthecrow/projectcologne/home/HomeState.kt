package com.onthecrow.projectcologne.home

import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.mvi.Reducer
import com.onthecrow.projectcologne.core.mvi.State

internal data class HomeState(
    /** The section the bottom bar has selected. */
    val tab: HomeTab = HomeTab.Video,
) : State

internal sealed interface HomeEvent : Event {
    // User actions
    data class OnTabSelect(val tab: HomeTab) : HomeEvent

    /** Also a one-off UI effect: the screen opens the system file picker. */
    data object OnOpenFileClick : HomeEvent

    // Internal events
    /** The file picker's answer; null when it was dismissed. */
    data class OnFilePick(val uri: String?) : HomeEvent
}

internal class HomeReducer : Reducer<HomeState, HomeEvent> {
    override suspend fun reduce(state: HomeState, event: HomeEvent): HomeState = when (event) {
        is HomeEvent.OnTabSelect -> state.copy(tab = event.tab)
        HomeEvent.OnOpenFileClick,
        is HomeEvent.OnFilePick,
        -> state
    }
}
