package com.onthecrow.projectcologne.library.model

import com.onthecrow.projectcologne.library.domain.model.MediaType

/** A row of the list. [details] is the line under the name: artist, duration, size, whichever are known. */
internal data class LibraryItem(
    val uri: String,
    val name: String,
    val details: String,
    val type: MediaType,
    val artist: String?,
)

/** The audio that is playing or paused, for the bar at the bottom of the list. */
internal data class NowPlaying(
    val uri: String,
    val title: String,
    val artist: String?,
    val isPlaying: Boolean,
)
