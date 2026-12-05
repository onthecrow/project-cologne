package com.onthecrow.projectcologne.audiolibrary.domain

import com.onthecrow.projectcologne.core.media.MediaFile
import kotlinx.coroutines.flow.Flow

/**
 * The device's audio as tracks, newest first: an album image with a CUE sheet beside it is listed by its
 * tracks (reading the sheets takes access to all files). Emits again when the media library changes.
 */
interface ObserveAudioTracksUseCase {
    operator fun invoke(): Flow<List<MediaFile>>
}
