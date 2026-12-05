package com.onthecrow.projectcologne.core.playback

import android.graphics.Bitmap

enum class PlaybackStatus { Idle, Buffering, Ready, Ended, Error }

/**
 * What the audio playing is, for people: [codec] as it is known ("MP3", "FLAC", "ALAC"), its sample rate
 * and its bitrate, the average over the file when the stream doesn't say. Null for what isn't known.
 */
data class AudioFormatInfo(val codec: String, val sampleRateHz: Int? = null, val bitrate: Int? = null)

/** Where a playlist was started from, for the player to say. */
enum class PlaylistSource {
    /** A list of the library, every file of its kind in it. */
    Library,

    /** A file picked on its own. */
    File,
}

/** What follows the end of a track: the end of the playlist, its start again, or the same track. */
enum class RepeatMode {
    Off, All, One;

    /** The one a repeat button goes on to: off, all, one, off again. */
    fun next(): RepeatMode = entries[(ordinal + 1) % entries.size]
}

/** Size of the displayed picture; [pixelRatio] is the width-to-height ratio of one pixel. */
data class VideoSize(val width: Int, val height: Int, val pixelRatio: Float = 1f) {
    val aspectRatio: Float get() = if (height == 0) 0f else width * pixelRatio / height
}

data class PlaybackState(
    val media: PlaybackMedia? = null,
    val status: PlaybackStatus = PlaybackStatus.Idle,
    /** The user's intent: true while buffering before playback too. */
    val playWhenReady: Boolean = false,
    val positionMs: Long = 0,
    /** Zero while unknown. */
    val durationMs: Long = 0,
    val bufferedPositionMs: Long = 0,
    val isSeekable: Boolean = false,
    val videoSize: VideoSize? = null,
    /** Names of the decoders in use, e.g. `c2.android.avc.decoder` or `ffmpeg (hevc)`; null when the track has none. */
    val videoDecoder: String? = null,
    val audioDecoder: String? = null,
    /** The audio track's format, once the player has it. */
    val audioFormat: AudioFormatInfo? = null,
    val errorMessage: String? = null,
    /**
     * The cover of the audio playing: from the file, its folder or online. Null until found, or when there
     * is none. [media] meanwhile takes on the title and artist from the file's tags.
     */
    val artwork: Bitmap? = null,
    /**
     * The title and artist of [media] are final: read from its tags, or it has none (a video, a file
     * without them). Until then they are the file's name, about to change: not worth showing.
     */
    val isTagsRead: Boolean = false,
    /** The playlist [media] is one of: how many, and where [media] is in it, in the order it was given. */
    val playlistSize: Int = 0,
    /** Where the playlist was started from; null when not said. */
    val playlistSource: PlaylistSource? = null,
    val playlistIndex: Int = 0,
    /** The playlist plays in a random order. Kept from one playlist to the next. */
    val isShuffled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    /** There is a track to skip to, in the order played and with [repeatMode]. */
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
)
