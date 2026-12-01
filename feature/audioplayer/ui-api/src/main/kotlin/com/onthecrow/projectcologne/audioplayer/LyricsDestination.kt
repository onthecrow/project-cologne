package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.navigation.Destination
import kotlinx.serialization.Serializable

/** The text of the song at [uri], following along as it plays; a line tapped is played from. */
@Serializable
data class LyricsDestination(val uri: String, val title: String, val artist: String? = null) : Destination
