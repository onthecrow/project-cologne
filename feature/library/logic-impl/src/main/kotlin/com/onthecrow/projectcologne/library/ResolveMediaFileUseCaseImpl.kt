package com.onthecrow.projectcologne.library

import com.onthecrow.projectcologne.library.data.MediaFileRepository
import com.onthecrow.projectcologne.library.domain.ResolveMediaFileUseCase
import com.onthecrow.projectcologne.library.domain.model.MediaFile

internal class ResolveMediaFileUseCaseImpl(
    private val mediaFileRepository: MediaFileRepository,
) : ResolveMediaFileUseCase {
    override suspend fun invoke(uri: String, mimeType: String?): MediaFile =
        mediaFileRepository.resolveMediaFile(uri, mimeType)
}
