package com.onthecrow.projectcologne.core.media.impl

import com.onthecrow.projectcologne.core.media.impl.data.MediaFileRepository
import com.onthecrow.projectcologne.core.media.ResolveMediaFileUseCase
import com.onthecrow.projectcologne.core.media.MediaFile

internal class ResolveMediaFileUseCaseImpl(
    private val mediaFileRepository: MediaFileRepository,
) : ResolveMediaFileUseCase {
    override suspend fun invoke(uri: String, mimeType: String?): MediaFile =
        mediaFileRepository.resolveMediaFile(uri, mimeType)
}
