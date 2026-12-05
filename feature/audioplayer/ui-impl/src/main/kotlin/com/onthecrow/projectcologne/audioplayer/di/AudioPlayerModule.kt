package com.onthecrow.projectcologne.audioplayer.di

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.projectcologne.audioplayer.AudioPlayerDestination
import com.onthecrow.projectcologne.audioplayer.AudioPlayerReducer
import com.onthecrow.projectcologne.audioplayer.AudioPlayerScreen
import com.onthecrow.projectcologne.audioplayer.AudioPlayerViewModel
import com.onthecrow.projectcologne.audioplayer.LyricsDestination
import com.onthecrow.projectcologne.audioplayer.LyricsVersionsDestination
import com.onthecrow.projectcologne.audioplayer.lyrics.LyricsReducer
import com.onthecrow.projectcologne.audioplayer.lyrics.LyricsScreen
import com.onthecrow.projectcologne.audioplayer.lyrics.LyricsViewModel
import com.onthecrow.projectcologne.audioplayer.lyrics.LyricsVersionsReducer
import com.onthecrow.projectcologne.audioplayer.lyrics.LyricsVersionsScreen
import com.onthecrow.projectcologne.audioplayer.lyrics.LyricsVersionsViewModel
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
            appearanceSettings = get(),
            scrubSound = get(),
            waveformLoader = get(),
            lyricsLoader = get(),
            lyricsSettings = get(),
            destination = destination,
            diagnostics = getOrNull(),
        )
    }
    single { LyricsReducer() }
    viewModel { (destination: LyricsDestination) ->
        LyricsViewModel(
            reducer = get(),
            playbackController = get(),
            navigator = get(),
            lyricsLoader = get(),
            lyricsSettings = get(),
            waveformLoader = get(),
            destination = destination,
        )
    }
    single { LyricsVersionsReducer() }
    viewModel { (destination: LyricsVersionsDestination) ->
        LyricsVersionsViewModel(
            reducer = get(),
            playbackController = get(),
            navigator = get(),
            lyricsLoader = get(),
            lyricsSettings = get(),
            destination = destination,
        )
    }
    registerScreen<LyricsVersionsDestination> { destination, modifier ->
        val viewModel: LyricsVersionsViewModel = koinViewModel(parameters = { parametersOf(destination) })
        val state by viewModel.state.collectAsStateWithLifecycle()
        LyricsVersionsScreen(state = state, modifier = modifier, onEvent = viewModel::onEvent)
    }
    registerScreen<LyricsDestination> { destination, modifier ->
        val viewModel: LyricsViewModel = koinViewModel(parameters = { parametersOf(destination) })
        val state by viewModel.state.collectAsStateWithLifecycle()
        LyricsScreen(state = state, modifier = modifier, onEvent = viewModel::onEvent)
    }
    registerScreen<AudioPlayerDestination> { destination, modifier ->
        val viewModel: AudioPlayerViewModel = koinViewModel(parameters = { parametersOf(destination) })
        val state by viewModel.state.collectAsStateWithLifecycle()
        AudioPlayerScreen(state = state, modifier = modifier, onEvent = viewModel::onEvent)
    }
}
