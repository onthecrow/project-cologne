package com.onthecrow.projectcologne.core.playback.impl.di

import com.onthecrow.projectcologne.core.playback.CoverArtLoader
import com.onthecrow.projectcologne.core.playback.CoverArtSettings
import com.onthecrow.projectcologne.core.playback.MediaTagsReader
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.VideoFrameGrabber
import com.onthecrow.projectcologne.core.playback.impl.cover.CoverArtLoaderImpl
import com.onthecrow.projectcologne.core.playback.impl.cover.CoverArtPreferences
import com.onthecrow.projectcologne.core.playback.impl.cover.MediaTagsReaderImpl
import com.onthecrow.projectcologne.core.playback.impl.cover.OnlineCoverArt
import com.onthecrow.projectcologne.core.playback.impl.FfmpegVideoFrameGrabber
import com.onthecrow.projectcologne.core.playback.impl.PlaybackControllerImpl
import com.onthecrow.projectcologne.core.playback.impl.PlayerHolder
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val playbackModule = module {
    single { PlayerHolder(androidContext()) }
    single<PlaybackController> { PlaybackControllerImpl(androidContext(), get(), get(), get(), get(), get(), get()) }
    single<VideoFrameGrabber> { FfmpegVideoFrameGrabber(androidContext()) }
    single<CoverArtSettings> { CoverArtPreferences(androidContext()) }
    single { OnlineCoverArt(androidContext()) }
    single { MediaTagsReaderImpl(androidContext()) }
    single<MediaTagsReader> { get<MediaTagsReaderImpl>() }
    single<CoverArtLoader> { CoverArtLoaderImpl(androidContext(), get(), get(), get()) }
}
