package com.onthecrow.projectcologne.core.media


/**
 * Files the library lists above the device's own: the test media bundled into debug builds. Optional:
 * release builds bind none.
 */
interface PinnedMediaSource {
    suspend fun mediaFiles(type: MediaType): List<MediaFile>
}
