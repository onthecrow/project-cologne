package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.navigation.Destination
import kotlinx.serialization.Serializable

/**
 * Plays the file at [uri] (`content://` or `file://`), or shows it when it is playing already. Playback
 * goes on after the screen is left.
 */
@Serializable
data class AudioPlayerDestination(val uri: String, val title: String, val artist: String? = null) : Destination
