package com.onthecrow.projectcologne.core.playback.impl

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Process
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegFrameGrabber
import com.onthecrow.projectcologne.core.playback.VideoFrameGrabber
import com.onthecrow.projectcologne.core.playback.VideoFrames
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * Frames through FFmpeg, which has a software decoder for every video the player plays: no MediaCodec
 * instance is taken from the player, and formats MediaCodec doesn't know work the same. One background
 * thread, below the player's, decodes for all the videos.
 */
internal class FfmpegVideoFrameGrabber(private val context: Context) : VideoFrameGrabber {

    private val dispatcher: CoroutineDispatcher = Executors.newSingleThreadExecutor { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "VideoFrameGrabber")
    }.asCoroutineDispatcher()

    override suspend fun open(uri: String): VideoFrames? = withContext(dispatcher) {
        FfmpegFrameGrabber.open(context, Uri.parse(uri))?.let(::Frames)
    }

    private inner class Frames(private val grabber: FfmpegFrameGrabber) : VideoFrames {

        /** Read and written on [dispatcher] only. */
        private var isClosed = false

        override val aspectRatio: Float = grabber.aspectRatio
        override val durationMs: Long? = grabber.durationUs?.let { it / 1_000 }

        override suspend fun frameAt(positionMs: Long, heightPx: Int): Bitmap? = withContext(dispatcher) {
            if (isClosed) null else grabber.grab(positionMs * 1_000, heightPx)
        }

        override fun close() {
            // After a frame being decoded, not in the middle of it.
            dispatcher.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                if (!isClosed) grabber.close()
                isClosed = true
            }
        }
    }
}
