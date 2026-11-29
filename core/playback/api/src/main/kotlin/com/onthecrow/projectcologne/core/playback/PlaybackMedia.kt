package com.onthecrow.projectcologne.core.playback

enum class MediaKind { Video, Audio }

/** What to play. [uri] is a `content://` or `file://` address. */
data class PlaybackMedia(
    val uri: String,
    val title: String,
    val kind: MediaKind,
    val subtitle: String? = null,
)
