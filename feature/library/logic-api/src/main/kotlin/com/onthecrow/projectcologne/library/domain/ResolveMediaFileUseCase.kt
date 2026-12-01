package com.onthecrow.projectcologne.library.domain

import com.onthecrow.projectcologne.library.domain.model.MediaFile

/**
 * Describes a file that didn't come from the library: picked in the system file picker or sent by another
 * app. Its type is a guess from the MIME type and the extension; an unknown file counts as video, since
 * the video player plays audio too.
 */
interface ResolveMediaFileUseCase {
    /** [mimeType] is what the sender said the file is; the provider's type wins unless it is a generic one. */
    suspend operator fun invoke(uri: String, mimeType: String? = null): MediaFile
}
