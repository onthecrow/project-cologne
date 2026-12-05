package com.onthecrow.projectcologne.audiolibrary.di

import com.onthecrow.projectcologne.audiolibrary.AudioLibrary
import com.onthecrow.projectcologne.audiolibrary.AudioLibraryImpl
import com.onthecrow.projectcologne.audiolibrary.AudioLibraryReducer
import com.onthecrow.projectcologne.audiolibrary.AudioLibraryViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val audioLibraryModule = module {
    single { AudioLibraryReducer() }
    viewModelOf(::AudioLibraryViewModel)
    single<AudioLibrary> { AudioLibraryImpl() }
}
