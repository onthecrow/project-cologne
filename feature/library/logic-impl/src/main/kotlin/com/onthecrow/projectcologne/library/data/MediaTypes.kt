package com.onthecrow.projectcologne.library.data

import com.onthecrow.projectcologne.library.domain.model.MediaType

/** Audio extensions whose MIME type the system often doesn't know or reports as `application/...`. */
private val AUDIO_EXTENSIONS = setOf(
    "mp3", "m4a", "m4b", "aac", "flac", "ogg", "oga", "opus", "wav", "wma", "ape", "wv", "tta", "tak",
    "dsf", "dff", "mpc", "mka", "ac3", "eac3", "dts", "amr", "aiff", "aif", "alac", "ra", "mp2", "caf", "au",
)

/**
 * Audio or video, by the MIME type when it says so, else by the extension. Anything else counts as video:
 * the video player plays audio as well, the audio player shows no picture.
 */
internal fun mediaTypeOf(mimeType: String?, fileName: String): MediaType = when {
    mimeType?.startsWith("audio/") == true -> MediaType.Audio
    mimeType?.startsWith("video/") == true -> MediaType.Video
    fileName.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS -> MediaType.Audio
    else -> MediaType.Video
}
