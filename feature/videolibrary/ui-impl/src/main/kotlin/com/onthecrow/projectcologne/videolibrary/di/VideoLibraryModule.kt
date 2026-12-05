package com.onthecrow.projectcologne.videolibrary.di

import com.onthecrow.projectcologne.videolibrary.VideoLibrary
import com.onthecrow.projectcologne.videolibrary.VideoLibraryImpl
import com.onthecrow.projectcologne.videolibrary.VideoLibraryReducer
import com.onthecrow.projectcologne.videolibrary.VideoLibraryViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val videoLibraryModule = module {
    single { VideoLibraryReducer() }
    viewModelOf(::VideoLibraryViewModel)
    single<VideoLibrary> { VideoLibraryImpl() }
}
