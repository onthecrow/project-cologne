package com.onthecrow.projectcologne.audioplayer.miniplayer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.onthecrow.projectcologne.core.playback.ArtworkStyle
import com.onthecrow.projectcologne.core.mvi.Event
import com.onthecrow.projectcologne.core.mvi.State
import com.onthecrow.projectcologne.core.playback.Waveform

internal data class MiniPlayerState(
    /** Null while no audio is playing or paused. */
    val nowPlaying: NowPlaying? = null,
    /** How loud the audio playing is through its length; null until read. */
    val waveform: Waveform? = null,
    /** Where the seek bar is dragged to, while it is. */
    val seekPositionMs: Long? = null,
    /** The artwork as the player shows it: its style, the cover and the colour it is themed by. */
    val artworkStyle: ArtworkStyle = ArtworkStyle.Sleeve,
    val artwork: ImageBitmap? = null,
    val artworkColor: Color? = null,
    /** Which way the last change of track went: 1 on to the next, -1 back. */
    val trackDirection: Int = 1,
) : State

/** The audio that is playing or paused. */
internal data class NowPlaying(
    val uri: String,
    val title: String,
    val artist: String?,
    val isPlaying: Boolean,
    /** [title] and [artist] are final, from the tags: until then the file's name, not shown. */
    val isTitleKnown: Boolean = true,
    val positionMs: Long = 0,
    /** Zero while unknown. */
    val durationMs: Long = 0,
    val isSeekable: Boolean = false,
    /** The position moves on by itself: playing and not stalled. */
    val isAdvancing: Boolean = false,
    val isBuffering: Boolean = false,
    val hasFailed: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
)

internal sealed interface MiniPlayerEvent : Event {
    // User actions
    data object OnClick : MiniPlayerEvent
    data object OnPlayPauseClick : MiniPlayerEvent
    data object OnPreviousClick : MiniPlayerEvent
    data object OnNextClick : MiniPlayerEvent

    /** The seek bar is dragged to [positionMs]. */
    data class OnSeek(val positionMs: Long) : MiniPlayerEvent

    /** Let go at [positionMs]: the audio goes there. */
    data class OnSeekFinish(val positionMs: Long) : MiniPlayerEvent

    // Internal events
    data class OnNowPlayingChange(val nowPlaying: NowPlaying?) : MiniPlayerEvent

    /** Null while the audio playing has none read yet. */
    data class OnWaveformChange(val waveform: Waveform?) : MiniPlayerEvent
    data class OnArtworkStyleChange(val style: ArtworkStyle) : MiniPlayerEvent

    /** [uri]'s cover and its colour, made ready to draw. */
    data class OnArtworkLoad(val uri: String, val artwork: ImageBitmap?, val color: Color?) : MiniPlayerEvent
    data class OnTrackDirectionChange(val direction: Int) : MiniPlayerEvent
}
