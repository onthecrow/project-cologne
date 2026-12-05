package com.onthecrow.projectcologne.audiolibrary

import com.onthecrow.projectcologne.audiolibrary.data.CueAlbums
import com.onthecrow.projectcologne.audiolibrary.domain.ObserveAudioTracksUseCase
import com.onthecrow.projectcologne.core.coroutines.DispatchersProvider
import com.onthecrow.projectcologne.core.media.MediaFile
import com.onthecrow.projectcologne.core.media.MediaType
import com.onthecrow.projectcologne.core.media.ObserveMediaFilesUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

internal class ObserveAudioTracksUseCaseImpl(
    private val observeMediaFilesUseCase: ObserveMediaFilesUseCase,
    private val dispatchersProvider: DispatchersProvider,
) : ObserveAudioTracksUseCase {
    // The sheets are read from the disk.
    override fun invoke(): Flow<List<MediaFile>> =
        observeMediaFilesUseCase(MediaType.Audio).map(CueAlbums::expand).flowOn(dispatchersProvider.io)
}
