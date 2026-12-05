package com.onthecrow.projectcologne.core.playback.impl

import androidx.media3.common.MimeTypes
import kotlin.test.Test
import kotlin.test.assertEquals

class AudioFormatsTest {

    @Test
    fun `codecs by the names people know`() {
        assertEquals("MP3", AudioFormats.codecName(MimeTypes.AUDIO_MPEG, null))
        assertEquals("FLAC", AudioFormats.codecName(MimeTypes.AUDIO_FLAC, null))
        assertEquals("ALAC", AudioFormats.codecName(MimeTypes.AUDIO_ALAC, null))
        assertEquals("AAC", AudioFormats.codecName(MimeTypes.AUDIO_AAC, "mp4a.40.2"))
    }

    @Test
    fun `what only FFmpeg reads, by its codec`() {
        assertEquals("APE", AudioFormats.codecName("audio/x-ffmpeg", "ape"))
        assertEquals("WavPack", AudioFormats.codecName("audio/x-ffmpeg", "wavpack"))
        assertEquals("DSD", AudioFormats.codecName("audio/x-ffmpeg", "dsd_lsbf"))
        assertEquals("ATRAC3", AudioFormats.codecName("audio/x-ffmpeg", "atrac3"))
    }
}
