package com.onthecrow.projectcologne.core.media.impl.data

import com.onthecrow.projectcologne.core.media.MediaFile
import com.onthecrow.projectcologne.core.media.MediaType
import kotlinx.coroutines.flow.Flow

internal interface MediaFileRepository {
    fun observeMediaFiles(type: MediaType): Flow<List<MediaFile>>
    suspend fun resolveMediaFile(uri: String, mimeType: String? = null): MediaFile
}
