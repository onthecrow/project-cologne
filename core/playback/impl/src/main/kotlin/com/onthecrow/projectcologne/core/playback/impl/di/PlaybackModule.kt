package com.onthecrow.projectcologne.core.playback.impl.di

import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.VideoFrameGrabber
import com.onthecrow.projectcologne.core.playback.impl.FfmpegVideoFrameGrabber
import com.onthecrow.projectcologne.core.playback.impl.PlaybackControllerImpl
import com.onthecrow.projectcologne.core.playback.impl.PlayerHolder
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val playbackModule = module {
    single { PlayerHolder(androidContext()) }
    single<PlaybackController> { PlaybackControllerImpl(androidContext(), get(), get(), get()) }
    single<VideoFrameGrabber> { FfmpegVideoFrameGrabber(androidContext()) }
}
