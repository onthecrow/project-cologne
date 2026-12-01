package com.onthecrow.projectcologne.core.playback

import android.graphics.Bitmap

enum class PlaybackStatus { Idle, Buffering, Ready, Ended, Error }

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
    val errorMessage: String? = null,
    /**
     * The cover of the audio playing: from the file, its folder or online. Null until found, or when there
     * is none. [media] meanwhile takes on the title and artist from the file's tags.
     */
    val artwork: Bitmap? = null,
)
