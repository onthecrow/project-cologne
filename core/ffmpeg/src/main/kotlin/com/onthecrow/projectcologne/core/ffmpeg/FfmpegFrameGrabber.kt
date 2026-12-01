package com.onthecrow.projectcologne.core.ffmpeg

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import java.io.Closeable
import kotlin.math.roundToInt

/**
 * Still frames of a local video through FFmpeg: the key frame at or before a moment, small. Any video the
 * FFmpeg build decodes, whatever MediaCodec can do. Not thread-safe; a frame costs one picture's decoding.
 */
class FfmpegFrameGrabber private constructor(private var handle: Long) : Closeable {

    private val info = LongArray(INFO_COUNT).also { nativeGetInfo(handle, it) }

    /** Rotation clockwise, in degrees, that the picture is shown with. */
    private val rotationDegrees = info[INFO_ROTATION].toInt()

    /** Width over height of the picture as shown: non-square pixels and rotation applied. 0 when unknown. */
    val aspectRatio: Float = run {
        val width = info[INFO_WIDTH].toFloat()
        val height = info[INFO_HEIGHT].toFloat()
        when {
            width <= 0f || height <= 0f -> 0f
            rotationDegrees % 180 != 0 -> height / width
            else -> width / height
        }
    }

    /** Null when unknown. */
    val durationUs: Long? = info[INFO_DURATION].takeIf { it > 0 }

    /**
     * The key frame at or before [timeUs], [height] px tall as shown and as wide as [aspectRatio] makes it.
     * Null when there is no frame there.
     */
    fun grab(timeUs: Long, height: Int): Bitmap? {
        check(handle != 0L) { "Closed" }
        val shownAspect = aspectRatio.takeIf { it > 0f } ?: DEFAULT_ASPECT_RATIO
        val shownWidth = (height * shownAspect).roundToInt().coerceAtLeast(1)
        // Decoded upright, turned afterwards.
        val sideways = rotationDegrees % 180 != 0
        val bitmap = Bitmap.createBitmap(
            if (sideways) height else shownWidth,
            if (sideways) shownWidth else height,
            Bitmap.Config.ARGB_8888,
        )
        if (nativeGrab(handle, timeUs.coerceAtLeast(0), bitmap) < 0) {
            bitmap.recycle()
            return null
        }
        if (rotationDegrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    override fun close() {
        if (handle != 0L) nativeClose(handle)
        handle = 0
    }

    private external fun nativeGetInfo(handle: Long, info: LongArray)
    private external fun nativeGrab(handle: Long, timeUs: Long, bitmap: Bitmap): Long
    private external fun nativeClose(handle: Long)

    companion object {
        private const val INFO_WIDTH = 0
        private const val INFO_HEIGHT = 1
        private const val INFO_ROTATION = 2
        private const val INFO_DURATION = 3
        private const val INFO_COUNT = 4
        private const val DEFAULT_ASPECT_RATIO = 16f / 9f

        @JvmStatic
        private external fun nativeOpen(fd: Int, name: String?): Long

        /**
         * Opens the local video at [uri] (`content://` or `file://`). Null when FFmpeg isn't in the app, the
         * address isn't a local file or there is no video FFmpeg can decode in it. Blocking.
         */
        fun open(context: Context, uri: Uri): FfmpegFrameGrabber? {
            val descriptor = FfmpegDemuxer.openDescriptor(context, uri) ?: return null
            // The native side closes the descriptor, also when it can't open the media.
            val handle = nativeOpen(descriptor.detachFd(), FfmpegDemuxer.displayName(context, uri))
            return if (handle != 0L) FfmpegFrameGrabber(handle) else null
        }
    }
}
