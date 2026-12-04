package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.mvi.State
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsError
import com.onthecrow.projectcologne.core.playback.RepeatMode
import com.onthecrow.projectcologne.core.playback.Waveform

internal data class LyricsState(
    /** The song shown: the one opened, then whichever of its playlist plays. */
    val uri: String,
    val title: String,
    val artist: String? = null,
    /** [title] and [artist] are final, from the tags: until then the file's name, not shown, so nothing flickers. */
    val isTitleKnown: Boolean = false,
    val isLoading: Boolean = true,
    /** Every different text found for the song, the best first; empty while loading or when none was found. */
    val variants: List<Lyrics> = emptyList(),
    /** The [Lyrics.id] of the one the user chose, if they did. */
    val chosenId: String? = null,
    /** Why texts online couldn't be had, the last time they were asked for. */
    val error: LyricsError? = null,
    val isOnlineLookupEnabled: Boolean = true,
    /** The user's intent, so the button doesn't flicker while buffering. */
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasFailed: Boolean = false,
    /** The song is no longer the one playing: the text stands still. */
    val isOtherPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val isSeekable: Boolean = false,
    val isShuffled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val hasNext: Boolean = false,
    /** How loud the song is through its length, for the progress; null until read. */
    val waveform: Waveform? = null,
    /** Where the slider's thumb is while it is dragged. */
    val seekPositionMs: Long? = null,
) : State {
    val shownPositionMs: Long get() = seekPositionMs ?: positionMs

    /** The text shown: the chosen one, else the best. Null while loading or when none was found. */
    val lyrics: Lyrics? get() = variants.firstOrNull { it.id == chosenId } ?: variants.firstOrNull()

    /** The position moves on by itself: playing, not stalled, and the thumb isn't held. */
    val isAdvancing: Boolean get() = isPlaying && !isBuffering && !hasFailed && seekPositionMs == null
}
