package com.onthecrow.projectcologne.library.data

import com.onthecrow.projectcologne.library.domain.model.MediaFile
import com.onthecrow.projectcologne.library.domain.model.MediaType
import kotlinx.coroutines.flow.Flow

internal interface MediaFileRepository {
    fun observeMediaFiles(type: MediaType): Flow<List<MediaFile>>
    suspend fun resolveMediaFile(uri: String, mimeType: String? = null): MediaFile
}
