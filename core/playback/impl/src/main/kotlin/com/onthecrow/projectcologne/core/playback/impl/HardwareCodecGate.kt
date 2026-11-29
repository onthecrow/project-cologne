package com.onthecrow.projectcologne.core.playback.impl

import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * Lets the MediaCodec renderers see the device's decoders, or none at all. With none they report every
 * format as unsupported and track selection moves on to the FFmpeg renderers.
 *
 * Closed after a MediaCodec decoder fails on a file it claimed to support (10-bit H.264 is the usual
 * case), opened again for the next file.
 *
 * Dolby Digital always goes to FFmpeg: device decoders differ in the dynamic range mode they apply.
 * Samsung's play it in RF mode, some 11 dB louder than everything else, others in line mode.
 */
internal class HardwareCodecGate : MediaCodecSelector {

    @Volatile
    var isOpen: Boolean = true

    override fun getDecoderInfos(
        mimeType: String,
        requiresSecureDecoder: Boolean,
        requiresTunnelingDecoder: Boolean,
    ): List<MediaCodecInfo> =
        if (isOpen && mimeType !in FFMPEG_ONLY_MIME_TYPES) {
            MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        } else {
            emptyList()
        }

    private companion object {
        val FFMPEG_ONLY_MIME_TYPES = setOf(MimeTypes.AUDIO_AC3, MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC)
    }
}
