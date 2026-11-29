package com.onthecrow.projectcologne.core.mvi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn

/**
 * MVI base shared with NomadRates and Wallper: every event goes through [reducer] via `runningFold`,
 * side effects collect [eventFlow] in the subclass.
 *
 * As in Wallper, the event buffer is unbounded (a seek bar emits bursts that must not be dropped) and
 * the initial state is a constructor argument, so it can be built from injected arguments.
 */
abstract class BaseViewModel<E : Event, S : State, R : Reducer<S, E>>(
    initialState: S,
    private val reducer: R,
) : ViewModel() {

    private val _event: MutableSharedFlow<E> = MutableSharedFlow(extraBufferCapacity = Channel.UNLIMITED)
    val eventFlow = _event.asSharedFlow()

    val state: StateFlow<S> = _event.runningFold(initialState, reducer::reduce)
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialState)

    fun onEvent(event: E) {
        _event.tryEmit(event)
    }
}
