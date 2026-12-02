package com.onthecrow.projectcologne.core.playback.impl.scrub

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScrubTest {

    private val rate = 22_050

    @Test
    fun `the hand follows smoothly, without overshooting`() {
        val hand = HandFollower(rate).apply { place(0.0) }
        val target = rate * 0.5 // Half a second ahead.
        val positions = List(40) { hand.step(target, 256).let { hand.position } }
        assertTrue(positions.zipWithNext().all { (a, b) -> b >= a }, "Moves one way only")
        assertTrue(positions.all { it <= target })
        assertEquals(target, positions.last(), target * 0.01)
    }

    @Test
    fun `the hand moves no faster than a flick`() {
        val hand = HandFollower(rate).apply { place(0.0) }
        hand.step(rate * 3.0, 256)
        assertTrue(hand.position <= 8.0 * 256 + 1e-6)
    }

    @Test
    fun `a tap far away is jumped to`() {
        val hand = HandFollower(rate).apply { place(0.0) }
        hand.step(rate * 60.0, 256)
        assertEquals(rate * 60.0, hand.position)
    }

    @Test
    fun `a record held still is silent, even on a loud spot`() {
        val voice = VinylVoice(rate, Random(1))
        val out = List(rate) { voice.color(0.8f, 0f) }
        assertTrue(out.takeLast(100).all { abs(it) < 0.01f })
    }

    @Test
    fun `a record moved at playing speed sounds`() {
        val voice = VinylVoice(rate, Random(1))
        val out = List(rate) { i -> voice.color(if ((i / 25) % 2 == 0) 0.5f else -0.5f, 1f) }
        assertTrue(out.takeLast(1000).maxOf { abs(it) } > 0.2f)
    }
}
