package com.onthecrow.projectcologne.videoplayer.di

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.projectcologne.core.navigation.registerScreen
import com.onthecrow.projectcologne.videoplayer.VideoPlayerDestination
import com.onthecrow.projectcologne.videoplayer.VideoPlayerReducer
import com.onthecrow.projectcologne.videoplayer.VideoPlayerScreen
import com.onthecrow.projectcologne.videoplayer.VideoPlayerViewModel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

val videoPlayerModule = module {
    single { VideoPlayerReducer() }
    viewModel { (destination: VideoPlayerDestination) ->
        VideoPlayerViewModel(
            reducer = get(),
            playbackController = get(),
            navigator = get(),
            frameGrabber = get(),
            destination = destination,
            diagnostics = getOrNull(),
        )
    }
    registerScreen<VideoPlayerDestination> { destination, modifier ->
        val viewModel: VideoPlayerViewModel = koinViewModel(parameters = { parametersOf(destination) })
        val state by viewModel.state.collectAsStateWithLifecycle()
        VideoPlayerScreen(
            state = state,
            modifier = modifier,
            onSurfaceChange = viewModel::onSurfaceChange,
            onEvent = viewModel::onEvent,
        )
    }
}
