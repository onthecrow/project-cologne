package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.mvi.State
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsError

internal data class LyricsVersionsState(
    val uri: String,
    val title: String,
    val artist: String? = null,
    val isLoading: Boolean = true,
    /** Every text found for the song, the best first. */
    val variants: List<Lyrics> = emptyList(),
    /** The [Lyrics.id] of the one the user chose, if they did. */
    val chosenId: String? = null,
    /** Why texts online couldn't be had, the last time they were asked for. */
    val error: LyricsError? = null,
    val isOnlineLookupEnabled: Boolean = true,
) : State {
    /** The one the lyrics screen shows: the chosen one, else the best. */
    val shownId: String? get() = variants.firstOrNull { it.id == chosenId }?.id ?: variants.firstOrNull()?.id
}
