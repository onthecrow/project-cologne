package com.onthecrow.projectcologne.library.domain

import com.onthecrow.projectcologne.library.domain.model.MediaFile
import com.onthecrow.projectcologne.library.domain.model.MediaType

/**
 * Files the library lists above the device's own: the test media bundled into debug builds. Optional:
 * release builds bind none.
 */
interface PinnedMediaSource {
    suspend fun mediaFiles(type: MediaType): List<MediaFile>
}
