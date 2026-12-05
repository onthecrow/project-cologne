package com.onthecrow.projectcologne.audiolibrary.di

import com.onthecrow.projectcologne.audiolibrary.ObserveAudioTracksUseCaseImpl
import com.onthecrow.projectcologne.audiolibrary.domain.ObserveAudioTracksUseCase
import org.koin.dsl.module

val audioLibraryLogicModule = module {
    single<ObserveAudioTracksUseCase> { ObserveAudioTracksUseCaseImpl(get(), get()) }
}
