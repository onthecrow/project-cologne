package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.navigation.Destination
import kotlinx.serialization.Serializable

/** Every text found for the song at [uri], to choose the one the lyrics screen shows. */
@Serializable
data class LyricsVersionsDestination(val uri: String, val title: String, val artist: String? = null) : Destination
