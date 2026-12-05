package com.onthecrow.projectcologne.core.media.impl.di

import com.onthecrow.projectcologne.core.media.impl.ObserveMediaFilesUseCaseImpl
import com.onthecrow.projectcologne.core.media.impl.ResolveMediaFileUseCaseImpl
import com.onthecrow.projectcologne.core.media.impl.data.DocumentDataSource
import com.onthecrow.projectcologne.core.media.impl.data.MediaFileRepository
import com.onthecrow.projectcologne.core.media.impl.data.MediaFileRepositoryImpl
import com.onthecrow.projectcologne.core.media.impl.data.MediaStoreDataSource
import com.onthecrow.projectcologne.core.media.ObserveMediaFilesUseCase
import com.onthecrow.projectcologne.core.media.ResolveMediaFileUseCase
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val mediaModule = module {
    single { MediaStoreDataSource(androidContext().contentResolver) }
    single { DocumentDataSource(androidContext().contentResolver) }
    single<MediaFileRepository> { MediaFileRepositoryImpl(get(), get(), getOrNull(), get()) }
    single<ObserveMediaFilesUseCase> { ObserveMediaFilesUseCaseImpl(get()) }
    single<ResolveMediaFileUseCase> { ResolveMediaFileUseCaseImpl(get()) }
}
