package com.onthecrow.projectcologne.library.di

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.projectcologne.core.navigation.registerScreen
import com.onthecrow.projectcologne.library.LibraryDestination
import com.onthecrow.projectcologne.library.LibraryReducer
import com.onthecrow.projectcologne.library.LibraryScreen
import com.onthecrow.projectcologne.library.LibraryViewModel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val libraryModule = module {
    single { LibraryReducer() }
    viewModelOf(::LibraryViewModel)
    registerScreen<LibraryDestination> { _, modifier ->
        val viewModel: LibraryViewModel = koinViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        LibraryScreen(
            state = state,
            modifier = modifier,
            eventFlow = viewModel.eventFlow,
            onEvent = viewModel::onEvent,
        )
    }
}
