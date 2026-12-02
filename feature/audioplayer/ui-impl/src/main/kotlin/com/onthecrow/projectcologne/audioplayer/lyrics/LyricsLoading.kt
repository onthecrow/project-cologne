package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.playback.LyricsLoader
import com.onthecrow.projectcologne.core.playback.LyricsResult
import com.onthecrow.projectcologne.core.playback.PlaybackController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The texts of the song at [uri]. Its length tells versions of a song apart online, and the player knows
 * it a moment after it starts: waited for that long at most.
 */
internal suspend fun loadLyrics(uri: String, playbackController: PlaybackController, loader: LyricsLoader): LyricsResult {
    val durationMs = withTimeoutOrNull(DURATION_WAIT_MS) {
        playbackController.state.first { it.media?.uri != uri || it.durationMs > 0 }
    }?.takeIf { it.media?.uri == uri }?.durationMs
    return loader.load(uri, durationMs)
}

private const val DURATION_WAIT_MS = 3_000L
