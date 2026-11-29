package com.onthecrow.projectcologne.core.ffmpeg

import android.view.Surface
import androidx.media3.common.C
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.SimpleDecoder
import androidx.media3.decoder.VideoDecoderOutputBuffer
import androidx.media3.common.Format
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Decodes video; the frames stay on the native side, one per output buffer, and are drawn straight to
 * a [Surface]. The few frames still inside the decoder at the end of the stream are not shown.
 *
 * [rotationDegrees] (clockwise) is applied by the compositor. The size an output buffer reports is the
 * displayed one, rotated and with non-square pixels stretched out: the renderer passes it on as the
 * video size, which has no pixel aspect ratio of its own. MediaCodec's renderer reports it the same way.
 */
class FfmpegVideoDecoder internal constructor(
    private val config: CodecConfig,
    initialInputBufferSize: Int,
    threads: Int,
    private val rotationDegrees: Int,
    /** From the container; [Format.NO_VALUE] or 1 when it doesn't say, then the codec's own is used. */
    private val containerPixelRatio: Float,
) : SimpleDecoder<DecoderInputBuffer, VideoDecoderOutputBuffer, FfmpegDecoderException>(
    emptyBuffers(INPUT_BUFFER_COUNT),
    emptyBuffers(OUTPUT_BUFFER_COUNT),
) {

    private var handle: Long = nativeInit(config.codecName, config.extradata, config.params, threads, OUTPUT_BUFFER_COUNT)

    /** Native frame slots handed out so far; a buffer's slot is `decoderPrivate - 1`. */
    private var assignedSlots = 0
    private val frameInfo = IntArray(5)
    private var lastPixelFormat = -1
    private val frameTime = LongArray(1)

    @Volatile
    internal var outputMode: Int = C.VIDEO_OUTPUT_MODE_NONE

    init {
        if (handle == 0L) {
            // The decode thread of SimpleDecoder is already running.
            super.release()
            throw FfmpegDecoderException("Can't open the ${config.codecName} decoder")
        }
        setInitialInputBufferSize(initialInputBufferSize)
        FfmpegDecoderStats.resetVideo(threads)
    }

    override fun getName(): String = "ffmpeg (${config.codecName})"

    override fun createInputBuffer(): DecoderInputBuffer =
        DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT)

    // Runs from the base class constructor, before this class's fields exist: slots are assigned in decode().
    override fun createOutputBuffer(): VideoDecoderOutputBuffer = VideoDecoderOutputBuffer(::releaseOutputBuffer)

    override fun createUnexpectedDecodeException(error: Throwable): FfmpegDecoderException =
        FfmpegDecoderException("Unexpected decode error", error)

    override fun decode(
        inputBuffer: DecoderInputBuffer,
        outputBuffer: VideoDecoderOutputBuffer,
        reset: Boolean,
    ): FfmpegDecoderException? {
        if (reset) nativeFlush(handle)
        if (outputBuffer.decoderPrivate == 0L) outputBuffer.decoderPrivate = (++assignedSlots).toLong()
        val slot = (outputBuffer.decoderPrivate - 1).toInt()
        val input: ByteBuffer = checkNotNull(inputBuffer.data)

        val startNanos = System.nanoTime()
        val result = nativeDecode(handle, input, input.limit(), inputBuffer.timeUs, slot, frameInfo, frameTime)
        FfmpegDecoderStats.videoDecodeTimeUs =
            FfmpegDecoderStats.average(FfmpegDecoderStats.videoDecodeTimeUs, System.nanoTime() - startNanos)
        when {
            result < 0 -> return FfmpegDecoderException("The ${config.codecName} decoder failed: $result")
            result == NO_FRAME -> outputBuffer.shouldBeSkipped = true
            else -> {
                // Frames come out in presentation order, so with B-frames this isn't the input's time.
                val timeUs = frameTime[0]
                outputBuffer.init(timeUs, outputMode, null)
                val (displayWidth, displayHeight) = displaySize(frameInfo[0], frameInfo[1], frameInfo[2], frameInfo[3])
                outputBuffer.initForPrivateFrame(displayWidth, displayHeight)
                outputBuffer.format = inputBuffer.format
                if (frameInfo[4] != lastPixelFormat) {
                    lastPixelFormat = frameInfo[4]
                    FfmpegDecoderStats.videoPixelFormat = nativePixelFormatName(lastPixelFormat)
                }
                outputBuffer.shouldBeSkipped = !isAtLeastOutputStartTimeUs(timeUs)
            }
        }
        return null
    }

    /** Width and height on screen: non-square pixels stretched out, then turned by [rotationDegrees]. */
    private fun displaySize(width: Int, height: Int, aspectNum: Int, aspectDen: Int): Pair<Int, Int> {
        val pixelRatio = if (containerPixelRatio > 0f && containerPixelRatio != 1f) {
            containerPixelRatio
        } else {
            aspectNum.toFloat() / aspectDen
        }
        // Stretched, never squeezed: the picture keeps all its pixels.
        val stretchedWidth = if (pixelRatio > 1f) (width * pixelRatio).roundToInt() else width
        val stretchedHeight = if (pixelRatio < 1f) (height / pixelRatio).roundToInt() else height
        return if (rotationDegrees == 90 || rotationDegrees == 270) {
            stretchedHeight to stretchedWidth
        } else {
            stretchedWidth to stretchedHeight
        }
    }

    /** Draws the frame of [outputBuffer]; runs on the renderer's thread. */
    internal fun renderToSurface(outputBuffer: VideoDecoderOutputBuffer, surface: Surface) {
        val startNanos = System.nanoTime()
        val result = nativeRender(handle, (outputBuffer.decoderPrivate - 1).toInt(), surface, windowTransform)
        FfmpegDecoderStats.videoDrawTimeUs =
            FfmpegDecoderStats.average(FfmpegDecoderStats.videoDrawTimeUs, System.nanoTime() - startNanos)
        if (result < 0) throw FfmpegDecoderException("Can't draw the frame: $result")
    }

    override fun release() {
        super.release()
        nativeRelease(handle)
        handle = 0
    }

    private external fun nativeInit(
        codecName: String,
        extradata: ByteArray?,
        params: IntArray,
        threads: Int,
        slotCount: Int,
    ): Long

    private external fun nativeDecode(
        handle: Long,
        input: ByteBuffer,
        size: Int,
        timeUs: Long,
        slot: Int,
        info: IntArray,
        time: LongArray,
    ): Int

    private external fun nativePixelFormatName(format: Int): String
    private external fun nativeRender(handle: Long, slot: Int, surface: Surface, transform: Int): Int
    private external fun nativeFlush(handle: Long)
    private external fun nativeRelease(handle: Long)

    /** `ANATIVEWINDOW_TRANSFORM_ROTATE_*` of <android/native_window.h>; both turn clockwise. */
    private val windowTransform = when (rotationDegrees) {
        90 -> 0x04
        180 -> 0x03
        270 -> 0x07
        else -> 0
    }

    private companion object {
        const val INPUT_BUFFER_COUNT = 4
        const val OUTPUT_BUFFER_COUNT = 4
        const val NO_FRAME = 1
    }
}
