package com.onthecrow.projectcologne.di

import com.onthecrow.projectcologne.audioplayer.di.audioPlayerModule
import com.onthecrow.projectcologne.core.coroutines.di.coroutinesModule
import com.onthecrow.projectcologne.core.navigation.Destination
import com.onthecrow.projectcologne.core.navigation.impl.di.StartDestination
import com.onthecrow.projectcologne.core.navigation.impl.di.navigationModule
import com.onthecrow.projectcologne.core.playback.impl.di.playbackModule
import com.onthecrow.projectcologne.library.LibraryDestination
import com.onthecrow.projectcologne.library.di.libraryLogicModule
import com.onthecrow.projectcologne.library.di.libraryModule
import com.onthecrow.projectcologne.videoplayer.di.videoPlayerModule
import org.koin.dsl.module

val applicationModule = module {
    single<Destination>(StartDestination) { LibraryDestination }
    includes(
        coroutinesModule,
        navigationModule,
        playbackModule,
        libraryLogicModule,
        libraryModule,
        videoPlayerModule,
        audioPlayerModule,
    )
    // Debug builds: the players' debug overlay and the bundled samples; release builds: nothing.
    includes(buildTypeModules)
}
