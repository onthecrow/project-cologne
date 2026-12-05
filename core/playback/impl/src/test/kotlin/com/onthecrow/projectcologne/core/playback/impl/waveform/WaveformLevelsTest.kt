package com.onthecrow.projectcologne.core.playback.impl.waveform

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WaveformLevelsTest {

    /** A square wave of RMS [decibels] under full scale. */
    private fun square(decibels: Double, size: Int = 400): ShortArray {
        val amplitude = (32768 * 10.0.pow(decibels / 20)).roundToInt().toShort()
        return ShortArray(size) { if (it % 2 == 0) amplitude else (-amplitude).toShort() }
    }

    @Test
    fun `a stretch's loudness is its RMS against full scale`() {
        assertEquals(-20f, decibels(square(-20.0), 0, 400), 0.05f)
        assertEquals(-10f, decibels(square(-10.0), 0, 400), 0.05f)
    }

    @Test
    fun `silence and nothing to measure are the quietest`() {
        assertEquals(SILENCE_DB, decibels(ShortArray(400), 0, 400))
        assertEquals(SILENCE_DB, decibels(square(-10.0), 10, 10))
    }

    @Test
    fun `scaled against the loudest, sixty decibels down to flat`() {
        val levels = scale(floatArrayOf(-10f, -40f, -70f, SILENCE_DB))
        assertEquals(1f, levels[0])
        assertEquals(0.5f, levels[1], 0.001f)
        assertEquals(0f, levels[2])
        assertEquals(0f, levels[3])
    }

    @Test
    fun `what isn't read yet stays so`() {
        val levels = scale(floatArrayOf(-20f, -10f, Float.NaN, Float.NaN))
        assertTrue(levels[2].isNaN() && levels[3].isNaN())
        assertEquals(1f, levels[1])
        assertTrue(scale(floatArrayOf(Float.NaN)).single().isNaN())
    }
}
