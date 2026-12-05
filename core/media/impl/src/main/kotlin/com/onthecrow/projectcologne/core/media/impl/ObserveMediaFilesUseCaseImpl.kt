package com.onthecrow.projectcologne.core.media.impl

import com.onthecrow.projectcologne.core.media.impl.data.MediaFileRepository
import com.onthecrow.projectcologne.core.media.ObserveMediaFilesUseCase
import com.onthecrow.projectcologne.core.media.MediaFile
import com.onthecrow.projectcologne.core.media.MediaType
import kotlinx.coroutines.flow.Flow

internal class ObserveMediaFilesUseCaseImpl(
    private val mediaFileRepository: MediaFileRepository,
) : ObserveMediaFilesUseCase {
    override fun invoke(type: MediaType): Flow<List<MediaFile>> = mediaFileRepository.observeMediaFiles(type)
}
