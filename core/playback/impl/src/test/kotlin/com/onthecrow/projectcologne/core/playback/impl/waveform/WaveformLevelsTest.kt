package com.onthecrow.projectcologne.core.playback.impl.waveform

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class WaveformLevelsTest {

    @Test
    fun `levels are decibels under the loudest`() {
        // 20 dB quieter, then the loudest: a third of the 60 dB range down.
        val loudness = FloatArray(1000) { if (it < 500) 0.05f else 0.5f }
        val levels = WaveformLevels.of(loudness, 10)
        assertEquals(10, levels.size)
        levels.take(5).forEach { assertEquals(1 - 20 / WaveformLevels.RANGE_DB, it, 0.001f) }
        levels.drop(5).forEach { assertEquals(1f, it, 0.001f) }
    }

    @Test
    fun `each level is its stretch's average loudness`() {
        // Half silent, half at 0.2: the energy halves, 3 dB down.
        val loudness = FloatArray(20) { if (it % 2 == 0) 0.2f else 0f } + FloatArray(10) { 0.2f }
        val levels = WaveformLevels.of(loudness, 3)
        assertEquals(1 - 3.0103f / WaveformLevels.RANGE_DB, levels[0], 0.001f)
        assertEquals(1f, levels[2], 0.001f)
    }

    @Test
    fun `silence, and what is far under the loudest, is zero`() {
        val loudness = FloatArray(30) { if (it < 10) 0f else if (it < 20) 0.0001f else 0.5f }
        assertContentEquals(floatArrayOf(0f, 0f, 1f), WaveformLevels.of(loudness, 3))
    }

    @Test
    fun `fewer moments than levels are stretched`() {
        val levels = WaveformLevels.of(floatArrayOf(0.05f, 0.5f), 4)
        assertEquals(levels[0], levels[1])
        assertEquals(1f, levels[3], 0.001f)
    }

    @Test
    fun `all silent is flat`() {
        assertContentEquals(FloatArray(5), WaveformLevels.of(FloatArray(50), 5))
        assertContentEquals(FloatArray(5), WaveformLevels.of(FloatArray(0), 5))
    }
}
