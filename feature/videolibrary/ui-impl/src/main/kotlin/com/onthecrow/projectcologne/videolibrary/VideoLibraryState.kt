package com.onthecrow.projectcologne.videolibrary

import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.mvi.State

internal data class VideoLibraryState(
    /** Null until the screen has checked. */
    val permissionGranted: Boolean? = null,
    /** Asked once by itself, the first time it is shown without it; then only on a tap. */
    val isPermissionAsked: Boolean = false,
    /** Null while the first query runs. */
    val videos: List<VideoItem>? = null,
) : State

/** A row of the list. [details] is the line under the name: duration and size, whichever are known. */
internal data class VideoItem(val uri: String, val name: String, val details: String)

internal sealed interface VideoLibraryEvent : Event {
    // User actions
    data class OnVideoClick(val item: VideoItem) : VideoLibraryEvent

    /** Also a one-off UI effect: the screen asks for the permission. */
    data object OnGrantPermissionClick : VideoLibraryEvent

    // Internal events
    /** The screen asked by itself, the first time. */
    data object OnPermissionAsk : VideoLibraryEvent

    /** Whether the app may read the videos; the screen checks on every resume. */
    data class OnPermissionCheck(val granted: Boolean) : VideoLibraryEvent
    data class OnVideosChange(val videos: List<VideoItem>) : VideoLibraryEvent
}
