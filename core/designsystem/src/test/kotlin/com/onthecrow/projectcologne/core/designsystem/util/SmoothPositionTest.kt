package com.onthecrow.projectcologne.core.designsystem.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SmoothPositionTest {

    private val position = SmoothPosition(0f)
    private val ms = 1_000_000L

    /** Frames 60 a second from [fromMs] to [toMs], the positions they show. */
    private fun frames(fromMs: Long, toMs: Long): List<Float> =
        (fromMs until toMs step 16).map { t -> position.onFrame(t * ms); position.shownMs.floatValue }

    @Test
    fun `moves on evenly between reports`() {
        position.report(0, isAdvancing = true, speed = 1f, nanos = 0)
        val shown = frames(0, 250)
        val steps = shown.zipWithNext { a, b -> b - a }
        assertTrue(steps.all { it in 15.9f..16.1f }, "$steps")
    }

    @Test
    fun `never steps back for a report a little behind`() {
        position.report(0, isAdvancing = true, speed = 1f, nanos = 0)
        frames(0, 250)
        // The player says 230 ms where the bar got to 240: the bar slows down rather than goes back.
        position.report(230, isAdvancing = true, speed = 1f, nanos = 250 * ms)
        val shown = frames(250, 1_000)
        assertTrue(shown.zipWithNext().all { (a, b) -> b >= a }, "$shown")
        // The last frame is at 986 ms: the 10 ms of drift is all but gone.
        assertEquals(230f + 736f, shown.last(), absoluteTolerance = 2f)
    }

    @Test
    fun `jumps to a seek`() {
        position.report(0, isAdvancing = true, speed = 1f, nanos = 0)
        frames(0, 250)
        position.report(30_000, isAdvancing = true, speed = 1f, nanos = 250 * ms)
        assertEquals(30_000f, position.shownMs.floatValue)
        position.report(1_000, isAdvancing = true, speed = 1f, nanos = 300 * ms)
        assertEquals(1_000f, position.shownMs.floatValue)
    }

    @Test
    fun `holds still while paused`() {
        position.report(5_000, isAdvancing = false, speed = 1f, nanos = 0)
        frames(0, 500)
        assertEquals(5_000f, position.shownMs.floatValue)
    }
}
