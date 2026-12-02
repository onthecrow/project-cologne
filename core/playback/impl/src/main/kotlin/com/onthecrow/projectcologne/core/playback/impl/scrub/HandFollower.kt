package com.onthecrow.projectcologne.core.playback.impl.scrub

import kotlin.math.abs
import kotlin.math.exp

/**
 * Where the record is under the hand, in samples: it follows the finger's reports closely but smoothly,
 * as a hand moves a record rather than jumping it, so the music bends instead of clicking. A report far
 * away (a tap further along) is jumped to.
 */
internal class HandFollower(private val sampleRate: Int) {

    var position = 0.0
        private set

    /** Puts the hand down at [target] without a sound. */
    fun place(target: Double) {
        position = target
    }

    /** Moves the record toward [target] over [frames] samples; returns where it was before. */
    fun step(target: Double, frames: Int): Double {
        val from = position
        if (abs(target - position) > JUMP_SECONDS * sampleRate) {
            position = target
            return target
        }
        val follow = 1 - exp(-frames.toDouble() / sampleRate / FOLLOW_SECONDS)
        // No faster than a hand flicks a record, so a long sweep doesn't screech.
        val maxMove = MAX_RATE * frames
        position += ((target - position) * follow).coerceIn(-maxMove, maxMove)
        return from
    }

    private companion object {
        const val FOLLOW_SECONDS = 0.03
        const val MAX_RATE = 8.0
        const val JUMP_SECONDS = 4.0
    }
}
