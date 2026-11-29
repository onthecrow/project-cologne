package com.onthecrow.projectcologne.library.di

import com.onthecrow.projectcologne.library.ObserveMediaFilesUseCaseImpl
import com.onthecrow.projectcologne.library.ResolveMediaFileUseCaseImpl
import com.onthecrow.projectcologne.library.data.DocumentDataSource
import com.onthecrow.projectcologne.library.data.MediaFileRepository
import com.onthecrow.projectcologne.library.data.MediaFileRepositoryImpl
import com.onthecrow.projectcologne.library.data.MediaStoreDataSource
import com.onthecrow.projectcologne.library.domain.ObserveMediaFilesUseCase
import com.onthecrow.projectcologne.library.domain.ResolveMediaFileUseCase
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val libraryLogicModule = module {
    single { MediaStoreDataSource(androidContext().contentResolver) }
    single { DocumentDataSource(androidContext().contentResolver) }
    single<MediaFileRepository> { MediaFileRepositoryImpl(get(), get(), getOrNull(), get()) }
    single<ObserveMediaFilesUseCase> { ObserveMediaFilesUseCaseImpl(get()) }
    single<ResolveMediaFileUseCase> { ResolveMediaFileUseCaseImpl(get()) }
}
