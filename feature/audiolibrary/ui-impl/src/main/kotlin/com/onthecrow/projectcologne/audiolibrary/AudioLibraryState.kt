package com.onthecrow.projectcologne.audiolibrary

import com.onthecrow.projectcologne.core.mvi.State

internal data class AudioLibraryState(
    /** Null until the screen has checked. */
    val permissionGranted: Boolean? = null,
    /** Asked once by itself, the first time it is shown without it; then only on a tap. */
    val isPermissionAsked: Boolean = false,
    /** Album images are listed by their tracks only with it. */
    val allFilesAccess: Boolean = true,
    /** The offer of access to all files was turned down for now. */
    val isAllFilesAccessDismissed: Boolean = false,
    /** Null while the first query runs. */
    val tracks: List<AudioItem>? = null,
) : State

/** A row of the list. [details] is the line under the name: artist, duration, size, whichever are known. */
internal data class AudioItem(
    val uri: String,
    val name: String,
    val details: String,
    val artist: String?,
)
