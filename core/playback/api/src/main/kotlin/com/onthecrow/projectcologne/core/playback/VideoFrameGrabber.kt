package com.onthecrow.projectcologne.core.playback

import android.graphics.Bitmap

/** Still frames of videos, for a filmstrip: any video the app plays, whatever decodes it. */
interface VideoFrameGrabber {
    /** Opens the video at [uri] (`content://` or `file://`); null when no frames can be had from it. */
    suspend fun open(uri: String): VideoFrames?
}

/** The frames of one video. Calls run one at a time on a background thread; [close] when done. */
interface VideoFrames : AutoCloseable {
    /** Width over height of the picture as shown; 0 when unknown. */
    val aspectRatio: Float

    /** Null when unknown. */
    val durationMs: Long?

    /** The key frame at or before [positionMs], [heightPx] tall; null when there is none. */
    suspend fun frameAt(positionMs: Long, heightPx: Int): Bitmap?

    /** Frees the decoder; calls after this return null. */
    override fun close()
}
