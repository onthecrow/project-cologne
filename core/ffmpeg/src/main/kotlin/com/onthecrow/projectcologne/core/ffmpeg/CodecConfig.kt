package com.onthecrow.projectcologne.core.ffmpeg

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Sample MIME types of the tracks only FFmpeg can decode. The FFmpeg codec name is in [Format.codecs];
 * [Format.initializationData] holds the codec's extradata (may be empty) and the packed [CodecConfig.params].
 */
internal const val MIME_VIDEO_FFMPEG = "video/x-ffmpeg"
internal const val MIME_AUDIO_FFMPEG = "audio/x-ffmpeg"

/** What an FFmpeg decoder needs to open: mirrors the `PARAM_*` indices of cologne_ffmpeg.c. */
internal class CodecConfig(
    val codecName: String,
    val extradata: ByteArray?,
    val params: IntArray,
) {
    companion object {
        const val PARAM_SAMPLE_RATE = 0
        const val PARAM_CHANNELS = 1
        const val PARAM_BITRATE = 2
        const val PARAM_BLOCK_ALIGN = 3
        const val PARAM_BITS_PER_CODED_SAMPLE = 4
        const val PARAM_CODEC_TAG = 5
        const val PARAM_WIDTH = 6
        const val PARAM_HEIGHT = 7
        const val PARAM_FLAGS = 8
        const val PARAM_COUNT = 9

        /** The stream has decode timestamps only (AVI); the decoder puts its frames in order itself. */
        const val FLAG_DTS_ONLY = 1

        private val VIDEO_CODECS = mapOf(
            MimeTypes.VIDEO_H264 to "h264",
            MimeTypes.VIDEO_H265 to "hevc",
            MimeTypes.VIDEO_VP8 to "vp8",
            MimeTypes.VIDEO_VP9 to "vp9",
            MimeTypes.VIDEO_AV1 to "av1",
            MimeTypes.VIDEO_MP4V to "mpeg4",
            MimeTypes.VIDEO_MPEG2 to "mpeg2video",
            MimeTypes.VIDEO_MPEG to "mpeg1video",
            MimeTypes.VIDEO_H263 to "h263",
            MimeTypes.VIDEO_VC1 to "vc1",
            MimeTypes.VIDEO_MJPEG to "mjpeg",
        )

        private val AUDIO_CODECS = mapOf(
            MimeTypes.AUDIO_AAC to "aac",
            MimeTypes.AUDIO_MPEG to "mp3",
            MimeTypes.AUDIO_MPEG_L1 to "mp1",
            MimeTypes.AUDIO_MPEG_L2 to "mp2",
            MimeTypes.AUDIO_AC3 to "ac3",
            MimeTypes.AUDIO_E_AC3 to "eac3",
            MimeTypes.AUDIO_E_AC3_JOC to "eac3",
            MimeTypes.AUDIO_TRUEHD to "truehd",
            MimeTypes.AUDIO_DTS to "dca",
            MimeTypes.AUDIO_DTS_HD to "dca",
            MimeTypes.AUDIO_DTS_EXPRESS to "dca",
            MimeTypes.AUDIO_VORBIS to "vorbis",
            MimeTypes.AUDIO_OPUS to "opus",
            MimeTypes.AUDIO_AMR_NB to "amrnb",
            MimeTypes.AUDIO_AMR_WB to "amrwb",
            MimeTypes.AUDIO_FLAC to "flac",
            MimeTypes.AUDIO_ALAC to "alac",
            MimeTypes.AUDIO_MLAW to "pcm_mulaw",
            MimeTypes.AUDIO_ALAW to "pcm_alaw",
        )

        /** The FFmpeg decoder setup for [format], or null when the format isn't one FFmpeg is used for. */
        fun from(format: Format): CodecConfig? {
            val mimeType = format.sampleMimeType ?: return null
            val initializationData = format.initializationData
            if (mimeType == MIME_VIDEO_FFMPEG || mimeType == MIME_AUDIO_FFMPEG) {
                val codecName = format.codecs ?: return null
                val params = initializationData.getOrNull(1)?.let(::unpackParams) ?: return null
                return CodecConfig(codecName, initializationData.getOrNull(0)?.takeIf { it.isNotEmpty() }, params)
            }
            val codecName = VIDEO_CODECS[mimeType] ?: AUDIO_CODECS[mimeType] ?: return null
            val params = IntArray(PARAM_COUNT)
            params[PARAM_SAMPLE_RATE] = format.sampleRate.orZero()
            params[PARAM_CHANNELS] = format.channelCount.orZero()
            params[PARAM_BITRATE] = format.bitrate.orZero()
            params[PARAM_WIDTH] = format.width.orZero()
            params[PARAM_HEIGHT] = format.height.orZero()
            return CodecConfig(codecName, extradata(mimeType, initializationData), params)
        }

        fun packParams(params: IntArray): ByteArray {
            val buffer = ByteBuffer.allocate(params.size * Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            params.forEach(buffer::putInt)
            return buffer.array()
        }

        private fun unpackParams(bytes: ByteArray): IntArray? {
            if (bytes.size != PARAM_COUNT * Int.SIZE_BYTES) return null
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return IntArray(PARAM_COUNT) { buffer.getInt() }
        }

        /** Media3 keeps codec headers the way MediaCodec wants them; FFmpeg wants them its own way. */
        private fun extradata(mimeType: String, initializationData: List<ByteArray>): ByteArray? {
            if (initializationData.isEmpty()) return null
            return when (mimeType) {
                // Parameter sets with start codes, one per entry: together they are Annex B extradata.
                MimeTypes.VIDEO_H264, MimeTypes.VIDEO_H265 ->
                    initializationData.fold(ByteArray(0)) { all, part -> all + part }
                MimeTypes.AUDIO_VORBIS -> vorbisExtradata(initializationData)
                MimeTypes.AUDIO_ALAC -> alacExtradata(initializationData[0])
                else -> initializationData[0]
            }
        }

        /** The identification and setup headers, each behind a 16-bit length; the comment header is empty. */
        private fun vorbisExtradata(initializationData: List<ByteArray>): ByteArray? {
            if (initializationData.size < 2) return null
            val identification = initializationData[0]
            val setup = initializationData[1]
            return ByteBuffer.allocate(identification.size + setup.size + 6)
                .putShort(identification.size.toShort())
                .put(identification)
                .putShort(0)
                .putShort(setup.size.toShort())
                .put(setup)
                .array()
        }

        /** The magic cookie wrapped back into the `alac` atom FFmpeg reads it from. */
        private fun alacExtradata(cookie: ByteArray): ByteArray =
            ByteBuffer.allocate(cookie.size + 12)
                .putInt(cookie.size + 12)
                .putInt(0x616c6163)
                .putInt(0)
                .put(cookie)
                .array()

        private fun Int.orZero(): Int = if (this == Format.NO_VALUE) 0 else this
    }
}
