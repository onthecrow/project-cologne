package com.onthecrow.projectcologne.audioplayer.di

import com.onthecrow.projectcologne.audioplayer.MiniPlayer
import com.onthecrow.projectcologne.audioplayer.miniplayer.MiniPlayerImpl
import com.onthecrow.projectcologne.audioplayer.miniplayer.MiniPlayerReducer
import com.onthecrow.projectcologne.audioplayer.miniplayer.MiniPlayerViewModel
import org.koin.core.module.dsl.viewModelOf
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.projectcologne.audioplayer.AudioPlayerDestination
import com.onthecrow.projectcologne.audioplayer.AudioPlayerReducer
import com.onthecrow.projectcologne.audioplayer.AudioPlayerScreen
import com.onthecrow.projectcologne.audioplayer.AudioPlayerViewModel
import com.onthecrow.projectcologne.audioplayer.LyricsVersionsDestination
import com.onthecrow.projectcologne.audioplayer.lyrics.LyricsReducer
import com.onthecrow.projectcologne.audioplayer.lyrics.LyricsContent
import com.onthecrow.projectcologne.audioplayer.lyrics.LyricsSong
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
    single { MiniPlayerReducer() }
    viewModelOf(::MiniPlayerViewModel)
    single<MiniPlayer> { MiniPlayerImpl() }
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
    viewModel { (song: LyricsSong) ->
        LyricsViewModel(
            reducer = get(),
            playbackController = get(),
            navigator = get(),
            lyricsLoader = get(),
            lyricsSettings = get(),
            song = song,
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
    registerScreen<AudioPlayerDestination> { destination, modifier ->
        val viewModel: AudioPlayerViewModel = koinViewModel(parameters = { parametersOf(destination) })
        val state by viewModel.state.collectAsStateWithLifecycle()
        AudioPlayerScreen(
            state = state,
            modifier = modifier,
            onEvent = viewModel::onEvent,
            // The lyrics screen inside the player, its own model as on its own screen: made the first time
            // it is shown, kept with the player after; it follows the track playing.
            lyricsContent = { contentModifier, lineModifier, othersAlpha ->
                val lyrics: LyricsViewModel = koinViewModel(
                    key = "embedded-lyrics",
                    parameters = { parametersOf(LyricsSong(destination.uri, destination.title, destination.artist)) },
                )
                val lyricsState by lyrics.state.collectAsStateWithLifecycle()
                LyricsContent(lyricsState, lyrics::onEvent, contentModifier, lineModifier, othersAlpha)
            },
        )
    }
}
