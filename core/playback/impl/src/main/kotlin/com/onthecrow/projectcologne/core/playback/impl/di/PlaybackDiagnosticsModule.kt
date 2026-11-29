package com.onthecrow.projectcologne.core.playback.impl.di

import com.onthecrow.projectcologne.core.playback.PlaybackDiagnostics
import com.onthecrow.projectcologne.core.playback.impl.PlaybackDiagnosticsImpl
import org.koin.dsl.module

/**
 * The player's internals for the debug overlay. Debug builds only: include it next to [playbackModule].
 * Created at start, so it sees the events of the first media too.
 */
val playbackDiagnosticsModule = module {
    single<PlaybackDiagnostics>(createdAtStart = true) { PlaybackDiagnosticsImpl(get(), get()) }
}
