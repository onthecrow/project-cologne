package com.onthecrow.projectcologne.library

import com.onthecrow.projectcologne.core.mvi.State
import com.onthecrow.projectcologne.library.domain.model.MediaType
import com.onthecrow.projectcologne.library.model.LibraryItem
import com.onthecrow.projectcologne.library.model.NowPlaying

internal data class LibraryState(
    val selectedTab: MediaType = MediaType.Video,
    /** Null until the screen has checked. */
    val permissionGranted: Boolean? = null,
    /** Null while the first query runs. */
    val videos: List<LibraryItem>? = null,
    val audios: List<LibraryItem>? = null,
    val nowPlaying: NowPlaying? = null,
) : State {
    val selectedItems: List<LibraryItem>?
        get() = if (selectedTab == MediaType.Video) videos else audios
}
