package com.onthecrow.projectcologne.di

import com.onthecrow.projectcologne.core.playback.impl.di.playbackDiagnosticsModule
import com.onthecrow.projectcologne.library.domain.PinnedMediaSource
import com.onthecrow.projectcologne.samples.BundledSamplesSource
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

/** Debug builds: the players' debug overlay, and the samples of `samples/generate.sh` at the top of the library. */
val buildTypeModules: List<Module> = listOf(
    playbackDiagnosticsModule,
    module {
        single<PinnedMediaSource> { BundledSamplesSource(androidContext()) }
    },
)
