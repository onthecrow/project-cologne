package com.onthecrow.projectcologne.library

import com.onthecrow.projectcologne.core.mvi.State
import com.onthecrow.projectcologne.core.playback.Waveform
import com.onthecrow.projectcologne.library.domain.model.MediaType
import com.onthecrow.projectcologne.library.model.LibraryItem
import com.onthecrow.projectcologne.library.model.NowPlaying

internal data class LibraryState(
    val selectedTab: MediaType = MediaType.Video,
    /** Null until the screen has checked. */
    val permissionGranted: Boolean? = null,
    /** Album images are listed by their tracks only with it. */
    val allFilesAccess: Boolean = true,
    /** The offer of access to all files was turned down for now. */
    val isAllFilesAccessDismissed: Boolean = false,
    /** Null while the first query runs. */
    val videos: List<LibraryItem>? = null,
    val audios: List<LibraryItem>? = null,
    val nowPlaying: NowPlaying? = null,
    /** How loud the audio playing is through its length; null until read. */
    val nowPlayingWaveform: Waveform? = null,
    /** Where the bar's progress is dragged to, while it is. */
    val nowPlayingSeekMs: Long? = null,
) : State {
    val selectedItems: List<LibraryItem>?
        get() = itemsOf(selectedTab)

    fun itemsOf(type: MediaType): List<LibraryItem>? = if (type == MediaType.Video) videos else audios
}
