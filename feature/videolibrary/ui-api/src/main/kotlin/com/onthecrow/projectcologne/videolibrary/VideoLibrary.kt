package com.onthecrow.projectcologne.videolibrary

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The device's videos as a list, for a screen to show as one of its sections. It asks for its permission
 * itself, and a video tapped plays in its player.
 */
interface VideoLibrary {
    /** [contentPadding]: what the list keeps clear of at its ends, a bar floating over its bottom say. */
    @Composable
    fun Content(contentPadding: PaddingValues, modifier: Modifier)
}
