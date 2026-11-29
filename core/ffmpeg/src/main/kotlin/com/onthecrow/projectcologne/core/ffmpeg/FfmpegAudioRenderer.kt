package com.onthecrow.projectcologne.core.ffmpeg

import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Util
import androidx.media3.decoder.CryptoConfig
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DecoderAudioRenderer

/** Software audio through FFmpeg, for what MediaCodec has no decoder for. Goes after the MediaCodec renderer. */
class FfmpegAudioRenderer(
    eventHandler: Handler?,
    eventListener: AudioRendererEventListener?,
    audioSink: AudioSink,
) : DecoderAudioRenderer<FfmpegAudioDecoder>(eventHandler, eventListener, audioSink) {

    override fun getName(): String = "FfmpegAudioRenderer"

    override fun supportsFormatInternal(format: Format): Int {
        if (!MimeTypes.isAudio(format.sampleMimeType)) return C.FORMAT_UNSUPPORTED_TYPE
        val config = CodecConfig.from(format) ?: return C.FORMAT_UNSUPPORTED_SUBTYPE
        if (!FfmpegLibrary.hasDecoder(config.codecName)) return C.FORMAT_UNSUPPORTED_SUBTYPE
        if (format.cryptoType != C.CRYPTO_TYPE_NONE) return C.FORMAT_UNSUPPORTED_DRM
        return C.FORMAT_HANDLED
    }

    override fun createDecoder(format: Format, cryptoConfig: CryptoConfig?): FfmpegAudioDecoder {
        val config = CodecConfig.from(format) ?: throw FfmpegDecoderException("No FFmpeg codec for ${format.sampleMimeType}")
        val inputBufferSize = if (format.maxInputSize != Format.NO_VALUE) format.maxInputSize else DEFAULT_INPUT_BUFFER_SIZE
        return FfmpegAudioDecoder(config, inputBufferSize)
    }

    override fun getOutputFormat(decoder: FfmpegAudioDecoder): Format =
        Util.getPcmFormat(C.ENCODING_PCM_16BIT, decoder.channelCount, decoder.sampleRate)

    private companion object {
        const val DEFAULT_INPUT_BUFFER_SIZE = 32 * 1024
    }
}
