package com.onthecrow.projectcologne.audioplayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The audio playing, as the player made small, for any screen to show: nothing while no audio is playing
 * or paused. A tap opens the player; its buttons and seek bar drive the playback.
 */
interface MiniPlayer {
    @Composable
    fun Content(modifier: Modifier)
}
