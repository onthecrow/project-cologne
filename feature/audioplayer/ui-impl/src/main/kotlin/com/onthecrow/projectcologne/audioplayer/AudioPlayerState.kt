package com.onthecrow.projectcologne.audioplayer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.onthecrow.projectcologne.core.mvi.State
import com.onthecrow.projectcologne.core.playback.ArtworkStyle
import com.onthecrow.projectcologne.core.playback.AudioFormatInfo
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo
import com.onthecrow.projectcologne.core.playback.PlaylistSource
import com.onthecrow.projectcologne.core.playback.RepeatMode
import com.onthecrow.projectcologne.core.playback.Waveform

internal data class AudioPlayerState(
    /** The track shown: the one opened, then whichever of its playlist plays. */
    val uri: String,
    val title: String,
    val artist: String? = null,
    /** [title] and [artist] are final, from the tags: until then the file's name, not shown, so nothing flickers. */
    val isTitleKnown: Boolean = false,
    /** The cover art embedded in the file; null until loaded or when there is none. */
    val artwork: ImageBitmap? = null,
    /** The colour [artwork] is themed by; null without one. */
    val artworkColor: Color? = null,
    /** Whether a track with no cover of its own may have one looked up online. */
    val isOnlineCoverLookupEnabled: Boolean = true,
    /** Whether a track with no text of its own may have one looked up online. */
    val isOnlineLyricsLookupEnabled: Boolean = true,
    val artworkStyle: ArtworkStyle = ArtworkStyle.Sleeve,
    /** The lyrics fill the screen, the player shrunk under them; back returns. */
    val isLyricsMode: Boolean = false,
    /** The user's intent, so the button doesn't flicker while buffering. */
    val isPlaying: Boolean = true,
    val isBuffering: Boolean = true,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val isSeekable: Boolean = false,
    val isShuffled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    /** Where the playlist was started from, said over it. */
    val playlistSource: PlaylistSource? = null,
    /** Which way the last change of track went: 1 on to the next, -1 back to the one before. */
    val trackDirection: Int = 1,
    /** The track's texts, the best first, and the one the user chose among them; for the line over the title. */
    val lyricsVariants: List<Lyrics> = emptyList(),
    val chosenLyricsId: String? = null,
    /** How loud the track is through its length, for the progress; null until read. */
    val waveform: Waveform? = null,
    /** Where the slider's thumb is while it is dragged. */
    val seekPositionMs: Long? = null,
    /** The seek is the record turned by hand, which holds the music; else the slider, the music playing on. */
    val isSeekByHand: Boolean = false,
    /** What the track is: codec, sample rate, bitrate; null until the player knows. */
    val audioFormat: AudioFormatInfo? = null,
    val hasFailed: Boolean = false,
    val errorMessage: String? = null,
    /** The player's internals; debug builds only. */
    val debugInfo: PlaybackDebugInfo? = null,
) : State {
    val shownPositionMs: Long get() = seekPositionMs ?: positionMs

    /** The text the line over the title follows: the chosen one, else the best. */
    val lyrics: Lyrics? get() = lyricsVariants.firstOrNull { it.id == chosenLyricsId } ?: lyricsVariants.firstOrNull()

    /** The position moves on by itself: playing, not stalled, and the thumb isn't held. */
    val isAdvancing: Boolean get() = isPlaying && !isBuffering && !hasFailed && seekPositionMs == null
}
