package com.onthecrow.projectcologne.core.designsystem.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * The playback position for every frame of the screen, in ms, from [positionMs] the player reports only now
 * and then. While [isAdvancing] it moves on at [speed] between reports, evenly. A report a little off from
 * where the position got to is caught up with gently, never by going back; one far off (a seek) is jumped to.
 * Read the value in a draw phase where possible: then only drawing runs every frame.
 */
@Composable
fun rememberSmoothPosition(positionMs: Long, isAdvancing: Boolean, speed: Float = 1f): State<Float> {
    val position = remember { SmoothPosition(positionMs.toFloat()) }
    LaunchedEffect(positionMs, isAdvancing, speed) {
        position.report(positionMs, isAdvancing, speed, System.nanoTime())
    }
    LaunchedEffect(isAdvancing) {
        if (!isAdvancing) return@LaunchedEffect
        while (true) withFrameNanos(position::onFrame)
    }
    return position.shownMs
}

internal class SmoothPosition(initialMs: Float) {

    val shownMs = mutableFloatStateOf(initialMs)

    private var isAdvancing = false
    private var speed = 1f
    private var reportedMs = initialMs
    private var reportedNanos = 0L

    /** How far the shown position was ahead of the report when it came (negative: behind); fades out. */
    private var correctionMs = 0f

    fun report(positionMs: Long, isAdvancing: Boolean, speed: Float, nanos: Long) {
        val reported = positionMs.toFloat()
        val error = shownMs.floatValue - reported
        val follows = isAdvancing && this.isAdvancing && abs(error) < SNAP_MS
        this.isAdvancing = isAdvancing
        this.speed = speed
        reportedMs = reported
        reportedNanos = nanos
        correctionMs = if (follows) error else 0f
        if (!follows) shownMs.floatValue = reported
    }

    fun onFrame(frameNanos: Long) {
        if (!isAdvancing) return
        // A frame's time is its vsync, which may be a moment before the report came.
        val elapsedMs = max(0f, (frameNanos - reportedNanos) / NANOS_PER_MS)
        val next = reportedMs + elapsedMs * speed + correctionMs * exp(-elapsedMs / CORRECTION_MS)
        // Evenly forwards: a position a bit ahead waits for the player rather than stepping back.
        shownMs.floatValue = max(shownMs.floatValue, next)
    }

    private companion object {
        /** Further off than this the report is a jump, not drift. */
        const val SNAP_MS = 750f

        /** How long drift takes to fade to a third. */
        const val CORRECTION_MS = 400f
        const val NANOS_PER_MS = 1_000_000f
    }
}
