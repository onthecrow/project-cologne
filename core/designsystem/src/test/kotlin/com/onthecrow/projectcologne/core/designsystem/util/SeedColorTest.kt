package com.onthecrow.projectcologne.core.designsystem.util

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SeedColorTest {

    private fun picture(vararg parts: Pair<Int, Int>): IntArray = parts.flatMap { (color, count) -> List(count) { color } }.toIntArray()

    @Test
    fun `a red picture is red`() {
        val seed = seedColor(picture(0xFFD02020.toInt() to 100))
        assertEquals(Color(0xFFD02020), seed)
    }

    @Test
    fun `a grey picture gives its average grey`() {
        val seed = seedColor(picture(0xFF202020.toInt() to 50, 0xFF606060.toInt() to 50))
        assertEquals(0x40 / 255f, seed.red, 0.01f)
        assertEquals(seed.red, seed.blue, 0.001f)
    }

    @Test
    fun `a speck of vivid colour on grey doesn't colour it`() {
        val seed = seedColor(picture(0xFF808080.toInt() to 990, 0xFFFF0000.toInt() to 10))
        assertEquals(seed.red, seed.green, 0.02f)
    }

    @Test
    fun `the hue covering most wins over a smaller more vivid one`() {
        val seed = seedColor(picture(0xFF3050A0.toInt() to 700, 0xFFFF2000.toInt() to 150, 0xFF101010.toInt() to 150))
        assertTrue(seed.blue > seed.red, "Blue expected, got $seed")
    }

    @Test
    fun `see-through pixels don't count`() {
        val seed = seedColor(picture(0x00FF0000 to 900, 0xFF20A040.toInt() to 100))
        assertTrue(seed.green > seed.red, "Green expected, got $seed")
    }
}
