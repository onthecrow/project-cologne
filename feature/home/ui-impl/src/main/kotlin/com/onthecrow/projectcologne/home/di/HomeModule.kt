package com.onthecrow.projectcologne.home.di

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.projectcologne.core.navigation.registerScreen
import com.onthecrow.projectcologne.home.HomeDestination
import com.onthecrow.projectcologne.home.HomeReducer
import com.onthecrow.projectcologne.home.HomeScreen
import com.onthecrow.projectcologne.home.HomeViewModel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val homeModule = module {
    single { HomeReducer() }
    viewModelOf(::HomeViewModel)
    registerScreen<HomeDestination> { _, modifier ->
        val viewModel: HomeViewModel = koinViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        HomeScreen(
            state = state,
            modifier = modifier,
            eventFlow = viewModel.eventFlow,
            onEvent = viewModel::onEvent,
        )
    }
}
