package com.onthecrow.projectcologne.core.media

enum class MediaType { Video, Audio }

/** A playable file. [uri] is a `content://` or `file://` address. */
data class MediaFile(
    val uri: String,
    val name: String,
    val type: MediaType,
    /** Null when the system couldn't read it, which is usual for formats the device doesn't play itself. */
    val durationMs: Long? = null,
    val sizeBytes: Long? = null,
    val artist: String? = null,
    /** Where it is in the file system, when the system says: what lies beside it is looked for there. */
    val path: String? = null,
)
