package com.onthecrow.projectcologne.core.designsystem.component

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WaveformContrastTest {

    @Test
    fun `a nearly even track is spread from low to high`() {
        // Within 2 dB of 60: drawn as it is, all alike.
        val levels = FloatArray(600) { 0.95f + 0.033f * ((it / 10) % 7) / 6f }
        val bars = WaveformContrast.bars(levels, 60)
        assertTrue(bars.min() < 0.3f, "Some low: ${bars.min()}")
        assertTrue(bars.max() > 0.9f, "Some high: ${bars.max()}")
    }

    @Test
    fun `louder is higher, all else alike`() {
        // A quiet part, then a loud one, each even through.
        val levels = FloatArray(100) { if (it < 50) 0.7f else 0.9f }
        val bars = WaveformContrast.bars(levels, 10)
        assertTrue(bars.take(5).all { it < bars[9] })
        assertTrue(bars.take(5).average() < bars.drop(5).average())
        // Deep in each part, where its neighbours are alike, the part's own height.
        assertTrue(bars[0] < bars[9])
    }

    @Test
    fun `a pause lies flat, the music round it doesn't`() {
        val levels = FloatArray(100) { if (it in 40 until 60) 0.1f else 0.9f }
        val bars = WaveformContrast.bars(levels, 10)
        assertEquals(0f, bars[4])
        assertEquals(0f, bars[5])
        assertTrue(bars.filterIndexed { index, _ -> index !in 4..5 }.all { it > 0.05f })
    }

    @Test
    fun `a beat stands out in an even part`() {
        val levels = FloatArray(100) { 0.8f }.also { for (i in 50 until 60) it[i] = 0.85f }
        val bars = WaveformContrast.bars(levels, 10)
        assertEquals(bars.max(), bars[5])
    }

    @Test
    fun `silence and nothing`() {
        assertContentEquals(FloatArray(4), WaveformContrast.bars(FloatArray(40), 4))
        assertContentEquals(FloatArray(3), WaveformContrast.bars(FloatArray(0), 3))
        assertContentEquals(floatArrayOf(1f), WaveformContrast.bars(floatArrayOf(0.5f), 1))
    }

    @Test
    fun `bars not read yet stay so, the read ones drawn against each other`() {
        val levels = FloatArray(100) { if (it >= 50) Float.NaN else if (it < 20) 0.7f else 0.9f }
        val bars = WaveformContrast.bars(levels, 10)
        assertTrue(bars.drop(5).all { it.isNaN() })
        assertTrue(bars.take(5).none { it.isNaN() })
        assertTrue(bars[0] < bars[4])
        assertTrue(WaveformContrast.bars(FloatArray(10) { Float.NaN }, 5).all { it.isNaN() })
    }
}
