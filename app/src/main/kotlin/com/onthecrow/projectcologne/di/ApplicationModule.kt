package com.onthecrow.projectcologne.di

import com.onthecrow.projectcologne.audioplayer.di.audioPlayerModule
import com.onthecrow.projectcologne.core.coroutines.di.coroutinesModule
import com.onthecrow.projectcologne.core.navigation.Destination
import com.onthecrow.projectcologne.core.navigation.impl.di.StartDestination
import com.onthecrow.projectcologne.core.navigation.impl.di.navigationModule
import com.onthecrow.projectcologne.core.playback.impl.di.playbackModule
import com.onthecrow.projectcologne.audiolibrary.di.audioLibraryLogicModule
import com.onthecrow.projectcologne.audiolibrary.di.audioLibraryModule
import com.onthecrow.projectcologne.core.media.impl.di.mediaModule
import com.onthecrow.projectcologne.home.HomeDestination
import com.onthecrow.projectcologne.home.di.homeModule
import com.onthecrow.projectcologne.videolibrary.di.videoLibraryModule
import com.onthecrow.projectcologne.videoplayer.di.videoPlayerModule
import org.koin.dsl.module

val applicationModule = module {
    single<Destination>(StartDestination) { HomeDestination }
    includes(
        coroutinesModule,
        navigationModule,
        playbackModule,
        mediaModule,
        homeModule,
        videoLibraryModule,
        audioLibraryLogicModule,
        audioLibraryModule,
        videoPlayerModule,
        audioPlayerModule,
    )
    // Debug builds: the players' debug overlay and the bundled samples; release builds: nothing.
    includes(buildTypeModules)
}
