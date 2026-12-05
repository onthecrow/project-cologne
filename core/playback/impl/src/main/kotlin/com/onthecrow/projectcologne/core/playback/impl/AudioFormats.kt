package com.onthecrow.projectcologne.core.playback.impl

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import com.onthecrow.projectcologne.core.playback.AudioFormatInfo

/** The audio formats as people know them. */
internal object AudioFormats {

    /** What [format] is: its codec's name, its sample rate and bitrate as far as the stream says. */
    fun infoOf(format: Format): AudioFormatInfo = AudioFormatInfo(
        codec = codecName(format.sampleMimeType, format.codecs),
        sampleRateHz = format.sampleRate.takeIf { it > 0 },
        bitrate = listOf(format.averageBitrate, format.bitrate, format.peakBitrate).firstOrNull { it > 0 },
    )

    /**
     * The codec's common name from the sample MIME type, or from the FFmpeg codec's name in [codecs] for
     * what only FFmpeg reads ("ape" is APE).
     */
    fun codecName(mimeType: String?, codecs: String?): String = when (mimeType) {
        MimeTypes.AUDIO_MPEG -> "MP3"
        MimeTypes.AUDIO_MPEG_L1 -> "MP1"
        MimeTypes.AUDIO_MPEG_L2 -> "MP2"
        MimeTypes.AUDIO_AAC -> "AAC"
        MimeTypes.AUDIO_FLAC -> "FLAC"
        MimeTypes.AUDIO_ALAC -> "ALAC"
        MimeTypes.AUDIO_OPUS -> "Opus"
        MimeTypes.AUDIO_VORBIS -> "Vorbis"
        MimeTypes.AUDIO_RAW -> "PCM"
        MimeTypes.AUDIO_AC3 -> "AC-3"
        MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "E-AC-3"
        MimeTypes.AUDIO_TRUEHD -> "TrueHD"
        MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_EXPRESS -> "DTS"
        MimeTypes.AUDIO_AMR_NB, MimeTypes.AUDIO_AMR_WB -> "AMR"
        MimeTypes.AUDIO_MLAW, MimeTypes.AUDIO_ALAW -> "G.711"
        MIME_AUDIO_FFMPEG -> ffmpegCodecName(codecs)
        else -> mimeType?.substringAfter('/')?.removePrefix("x-")?.uppercase() ?: "?"
    }

    private fun ffmpegCodecName(codec: String?): String = when {
        codec == null -> "?"
        codec.startsWith("dsd_") -> "DSD"
        codec.startsWith("wma") -> "WMA"
        codec.startsWith("pcm_") -> "PCM"
        else -> FFMPEG_NAMES[codec] ?: codec.uppercase()
    }

    /** Must match the core FFmpeg module's sample MIME type for what only FFmpeg decodes. */
    private const val MIME_AUDIO_FFMPEG = "audio/x-ffmpeg"

    private val FFMPEG_NAMES = mapOf(
        "ape" to "APE",
        "wavpack" to "WavPack",
        "tta" to "TTA",
        "tak" to "TAK",
        "mlp" to "MLP",
        "musepack7" to "Musepack",
        "musepack8" to "Musepack",
        "shorten" to "Shorten",
    )
}
