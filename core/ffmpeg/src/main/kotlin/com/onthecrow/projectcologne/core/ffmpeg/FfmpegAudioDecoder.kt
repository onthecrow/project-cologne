package com.onthecrow.projectcologne.core.ffmpeg

import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.SimpleDecoder
import androidx.media3.decoder.SimpleDecoderOutputBuffer
import java.nio.ByteBuffer

/** Decodes audio to 16-bit PCM. More than eight channels are mixed down, more than 192 kHz is halved. */
class FfmpegAudioDecoder internal constructor(
    private val config: CodecConfig,
    initialInputBufferSize: Int,
) : SimpleDecoder<DecoderInputBuffer, SimpleDecoderOutputBuffer, FfmpegDecoderException>(
    emptyBuffers(INPUT_BUFFER_COUNT),
    emptyBuffers(OUTPUT_BUFFER_COUNT),
) {

    private var handle: Long = nativeInit(config.codecName, config.extradata, config.params)

    val channelCount: Int get() = nativeGetChannelCount(handle)
    val sampleRate: Int get() = nativeGetSampleRate(handle)

    init {
        if (handle == 0L) {
            // The decode thread of SimpleDecoder is already running.
            super.release()
            throw FfmpegDecoderException("Can't open the ${config.codecName} decoder")
        }
        setInitialInputBufferSize(initialInputBufferSize)
        FfmpegDecoderStats.resetAudio()
    }

    override fun getName(): String = "ffmpeg (${config.codecName})"

    override fun createInputBuffer(): DecoderInputBuffer =
        DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT)

    override fun createOutputBuffer(): SimpleDecoderOutputBuffer = SimpleDecoderOutputBuffer(::releaseOutputBuffer)

    override fun createUnexpectedDecodeException(error: Throwable): FfmpegDecoderException =
        FfmpegDecoderException("Unexpected decode error", error)

    override fun decode(
        inputBuffer: DecoderInputBuffer,
        outputBuffer: SimpleDecoderOutputBuffer,
        reset: Boolean,
    ): FfmpegDecoderException? {
        if (reset) nativeFlush(handle)
        val input: ByteBuffer = checkNotNull(inputBuffer.data)
        val startNanos = System.nanoTime()
        val size = nativeDecode(handle, input, input.limit())
        FfmpegDecoderStats.audioDecodeTimeUs =
            FfmpegDecoderStats.average(FfmpegDecoderStats.audioDecodeTimeUs, System.nanoTime() - startNanos)
        nativeConsumeInputFormat(handle)?.let { FfmpegDecoderStats.audioInputFormat = it }
        when {
            size < 0 -> return FfmpegDecoderException("The ${config.codecName} decoder failed: $size")
            size == 0 -> outputBuffer.shouldBeSkipped = true
            else -> {
                val output = outputBuffer.init(inputBuffer.timeUs, size)
                nativeGetOutput(handle, output)
                output.position(0)
                output.limit(size)
            }
        }
        return null
    }

    override fun release() {
        super.release()
        nativeRelease(handle)
        handle = 0
    }

    private external fun nativeInit(codecName: String, extradata: ByteArray?, params: IntArray): Long
    private external fun nativeDecode(handle: Long, input: ByteBuffer, size: Int): Int
    private external fun nativeConsumeInputFormat(handle: Long): String?
    private external fun nativeGetOutput(handle: Long, output: ByteBuffer)
    private external fun nativeGetChannelCount(handle: Long): Int
    private external fun nativeGetSampleRate(handle: Long): Int
    private external fun nativeFlush(handle: Long)
    private external fun nativeRelease(handle: Long)

    private companion object {
        const val INPUT_BUFFER_COUNT = 16
        const val OUTPUT_BUFFER_COUNT = 16
    }
}
