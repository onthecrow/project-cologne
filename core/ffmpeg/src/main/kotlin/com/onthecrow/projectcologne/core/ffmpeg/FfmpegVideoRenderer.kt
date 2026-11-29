package com.onthecrow.projectcologne.core.ffmpeg

import android.os.Handler
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.decoder.CryptoConfig
import androidx.media3.decoder.VideoDecoderOutputBuffer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.video.DecoderVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener

/**
 * Software video through FFmpeg, for what MediaCodec has no decoder for. Goes after the MediaCodec
 * renderer. Draws to a `Surface` only; rotation and non-square pixels as [FfmpegVideoDecoder] says.
 */
class FfmpegVideoRenderer(
    allowedJoiningTimeMs: Long,
    eventHandler: Handler?,
    eventListener: VideoRendererEventListener?,
    maxDroppedFramesToNotify: Int,
) : DecoderVideoRenderer(allowedJoiningTimeMs, eventHandler, eventListener, maxDroppedFramesToNotify) {

    private var decoder: FfmpegVideoDecoder? = null
    private var outputMode: Int = C.VIDEO_OUTPUT_MODE_NONE

    override fun getName(): String = "FfmpegVideoRenderer"

    override fun supportsFormat(format: Format): Int {
        if (!MimeTypes.isVideo(format.sampleMimeType)) return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE)
        val config = CodecConfig.from(format)
        if (config == null || !FfmpegLibrary.hasDecoder(config.codecName)) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
        }
        if (format.cryptoType != C.CRYPTO_TYPE_NONE) return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_DRM)
        return RendererCapabilities.create(
            C.FORMAT_HANDLED,
            RendererCapabilities.ADAPTIVE_NOT_SEAMLESS,
            RendererCapabilities.TUNNELING_NOT_SUPPORTED,
        )
    }

    override fun createDecoder(format: Format, cryptoConfig: CryptoConfig?): FfmpegVideoDecoder {
        val config = CodecConfig.from(format) ?: throw FfmpegDecoderException("No FFmpeg codec for ${format.sampleMimeType}")
        val inputBufferSize = if (format.maxInputSize != Format.NO_VALUE) format.maxInputSize else DEFAULT_INPUT_BUFFER_SIZE
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, MAX_THREADS)
        // A new format always gets a new decoder (no reuse), so these stay right for its life.
        return FfmpegVideoDecoder(
            config = config,
            initialInputBufferSize = inputBufferSize,
            threads = threads,
            rotationDegrees = format.rotationDegrees,
            containerPixelRatio = format.pixelWidthHeightRatio,
        ).also {
            it.outputMode = outputMode
            decoder = it
        }
    }

    override fun renderOutputBufferToSurface(outputBuffer: VideoDecoderOutputBuffer, surface: Surface) {
        val decoder = decoder ?: throw FfmpegDecoderException("A frame to draw, but no decoder")
        decoder.renderToSurface(outputBuffer, surface)
        outputBuffer.release()
    }

    override fun setDecoderOutputMode(outputMode: Int) {
        this.outputMode = outputMode
        decoder?.outputMode = outputMode
    }

    override fun releaseDecoder() {
        super.releaseDecoder()
        decoder = null
    }

    private companion object {
        const val DEFAULT_INPUT_BUFFER_SIZE = 512 * 1024

        /** Frame threads: each one delays the output by a frame, and past this the gain is small. */
        const val MAX_THREADS = 6
    }
}
