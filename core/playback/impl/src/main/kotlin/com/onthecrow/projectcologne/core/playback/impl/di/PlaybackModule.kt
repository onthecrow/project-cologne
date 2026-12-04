package com.onthecrow.projectcologne.core.playback.impl.di

import com.onthecrow.projectcologne.core.playback.CoverArtLoader
import com.onthecrow.projectcologne.core.playback.CoverArtSettings
import com.onthecrow.projectcologne.core.playback.LyricsLoader
import com.onthecrow.projectcologne.core.playback.LyricsSettings
import com.onthecrow.projectcologne.core.playback.MediaTagsReader
import com.onthecrow.projectcologne.core.playback.PlayerAppearanceSettings
import com.onthecrow.projectcologne.core.playback.ScrubSound
import com.onthecrow.projectcologne.core.playback.impl.scrub.PlayerAppearancePreferences
import com.onthecrow.projectcologne.core.playback.impl.scrub.ScrubSoundImpl
import com.onthecrow.projectcologne.core.playback.impl.lyrics.LrcFileSource
import com.onthecrow.projectcologne.core.playback.impl.lyrics.LrclibSource
import com.onthecrow.projectcologne.core.playback.impl.lyrics.LyricsLoaderImpl
import com.onthecrow.projectcologne.core.playback.impl.lyrics.LyricsPreferences
import com.onthecrow.projectcologne.core.playback.impl.lyrics.TagLyricsSource
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.VideoFrameGrabber
import com.onthecrow.projectcologne.core.playback.WaveformLoader
import com.onthecrow.projectcologne.core.playback.impl.waveform.WaveformLoaderImpl
import com.onthecrow.projectcologne.core.playback.impl.cover.CoverArtLoaderImpl
import com.onthecrow.projectcologne.core.playback.impl.cover.CoverArtPreferences
import com.onthecrow.projectcologne.core.playback.impl.cover.MediaTagsReaderImpl
import com.onthecrow.projectcologne.core.playback.impl.cover.OnlineCoverArt
import com.onthecrow.projectcologne.core.playback.impl.net.HttpClient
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
    single {
        val context = androidContext()
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        HttpClient(HttpClient.userAgent(version))
    }
    single { OnlineCoverArt(androidContext(), get()) }
    single { MediaTagsReaderImpl(androidContext()) }
    single<MediaTagsReader> { get<MediaTagsReaderImpl>() }
    single<LyricsSettings> { LyricsPreferences(androidContext()) }
    single<LyricsLoader> {
        // In order of preference: the user's own files first, then online.
        LyricsLoaderImpl(androidContext(), get(), get(), listOf(LrcFileSource(androidContext()), TagLyricsSource(androidContext()), LrclibSource(get())))
    }
    single<PlayerAppearanceSettings> { PlayerAppearancePreferences(androidContext()) }
    single<ScrubSound> { ScrubSoundImpl(androidContext()) }
    single<WaveformLoader> { WaveformLoaderImpl(androidContext()) }
    single<CoverArtLoader> { CoverArtLoaderImpl(androidContext(), get(), get(), get()) }
}
