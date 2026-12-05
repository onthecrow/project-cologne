package com.onthecrow.projectcologne.audiolibrary

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The device's audio as a list of tracks, for a screen to show as one of its sections. It asks for its
 * permission itself, and a track tapped plays and opens its player.
 */
interface AudioLibrary {
    /** [contentPadding]: what the list keeps clear of at its ends, a bar floating over its bottom say. */
    @Composable
    fun Content(contentPadding: PaddingValues, modifier: Modifier)
}
