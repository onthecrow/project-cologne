package com.onthecrow.projectcologne.videoplayer

import com.onthecrow.projectcologne.core.navigation.Destination
import kotlinx.serialization.Serializable

/** Plays the file at [uri] (`content://` or `file://`) full screen; playback ends with the screen. */
@Serializable
data class VideoPlayerDestination(val uri: String, val title: String) : Destination
