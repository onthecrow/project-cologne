package com.onthecrow.projectcologne.audioplayer.di

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.projectcologne.audioplayer.AudioPlayerDestination
import com.onthecrow.projectcologne.audioplayer.AudioPlayerReducer
import com.onthecrow.projectcologne.audioplayer.AudioPlayerScreen
import com.onthecrow.projectcologne.audioplayer.AudioPlayerViewModel
import com.onthecrow.projectcologne.core.navigation.registerScreen
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

val audioPlayerModule = module {
    single { AudioPlayerReducer() }
    viewModel { (destination: AudioPlayerDestination) ->
        AudioPlayerViewModel(
            reducer = get(),
            playbackController = get(),
            navigator = get(),
            coverArtSettings = get(),
            destination = destination,
            diagnostics = getOrNull(),
        )
    }
    registerScreen<AudioPlayerDestination> { destination, modifier ->
        val viewModel: AudioPlayerViewModel = koinViewModel(parameters = { parametersOf(destination) })
        val state by viewModel.state.collectAsStateWithLifecycle()
        AudioPlayerScreen(state = state, modifier = modifier, onEvent = viewModel::onEvent)
    }
}
