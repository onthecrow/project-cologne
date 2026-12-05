package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.playback.AudioFormatInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class AudioFormatDescriptionTest {

    @Test
    fun `codec, rate and bitrate with dots between`() {
        assertEquals("MP3 · 44.1 kHz · 320 kbps", describe(AudioFormatInfo("MP3", 44_100, 320_000)))
        assertEquals("FLAC · 96 kHz · 2117 kbps", describe(AudioFormatInfo("FLAC", 96_000, 2_116_800)))
    }

    @Test
    fun `what isn't known is left out`() {
        assertEquals("ALAC · 48 kHz", describe(AudioFormatInfo("ALAC", 48_000)))
        assertEquals("Opus", describe(AudioFormatInfo("Opus")))
    }
}
