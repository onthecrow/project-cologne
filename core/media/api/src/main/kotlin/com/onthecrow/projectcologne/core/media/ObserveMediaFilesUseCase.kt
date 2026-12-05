package com.onthecrow.projectcologne.core.media

import kotlinx.coroutines.flow.Flow

/** The device's files of [type], newest first; emits again when the system's media library changes. */
interface ObserveMediaFilesUseCase {
    operator fun invoke(type: MediaType): Flow<List<MediaFile>>
}
