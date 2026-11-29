package com.onthecrow.projectcologne.library

import com.onthecrow.projectcologne.library.data.MediaFileRepository
import com.onthecrow.projectcologne.library.domain.ObserveMediaFilesUseCase
import com.onthecrow.projectcologne.library.domain.model.MediaFile
import com.onthecrow.projectcologne.library.domain.model.MediaType
import kotlinx.coroutines.flow.Flow

internal class ObserveMediaFilesUseCaseImpl(
    private val mediaFileRepository: MediaFileRepository,
) : ObserveMediaFilesUseCase {
    override fun invoke(type: MediaType): Flow<List<MediaFile>> = mediaFileRepository.observeMediaFiles(type)
}
