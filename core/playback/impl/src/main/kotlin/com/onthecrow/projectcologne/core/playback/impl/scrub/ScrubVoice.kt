package com.onthecrow.projectcologne.core.playback.impl.scrub

import com.onthecrow.projectcologne.core.playback.ScrubSoundStyle
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.random.Random

/**
 * What a medium does to music dragged through it by hand: given each sample read at the hand's place and
 * the hand's speed (1: as fast as playing, negative: backwards), the sample heard. Keeps its own state
 * (filters, noise) from one sample to the next; one voice per drag.
 */
internal interface ScrubVoice {
    fun color(sample: Float, rate: Float): Float

    companion object {
        fun of(style: ScrubSoundStyle, sampleRate: Int): ScrubVoice = when (style) {
            ScrubSoundStyle.Vinyl -> VinylVoice(sampleRate)
        }
    }
}

/**
 * A record under the hand: the music louder the faster it is moved up to playing speed, silent when held
 * still; the stylus dulls the top, and the faster the record goes the more it crackles.
 */
internal class VinylVoice(sampleRate: Int, private val random: Random = Random.Default) : ScrubVoice {

    private val lowPass = OnePole(cutoffHz = 5_000f, sampleRate = sampleRate)
    private val dcBlock = DcBlocker(sampleRate)

    override fun color(sample: Float, rate: Float): Float {
        val speed = abs(rate)
        // A record barely moving is barely heard; at playing speed or more, fully.
        val gain = smoothstep(0f, 0.6f, speed)
        var out = sample * gain
        // Dust under the stylus, met the more often the faster the groove passes.
        if (random.nextFloat() < CRACKLE_PER_SAMPLE * min(speed, 3f)) out += (random.nextFloat() - 0.5f) * CRACKLE_LEVEL
        return lowPass.next(dcBlock.next(out))
    }

    private companion object {
        const val CRACKLE_PER_SAMPLE = 0.0006f
        const val CRACKLE_LEVEL = 0.5f
    }
}

/** A one-pole low-pass filter. */
internal class OnePole(cutoffHz: Float, sampleRate: Int) {
    private val a = 1f - exp(-2f * Math.PI.toFloat() * cutoffHz / sampleRate)
    private var state = 0f

    fun next(input: Float): Float {
        state += a * (input - state)
        return state
    }
}

/** Takes away what doesn't move: a sample held still (the hand at rest on a loud spot) is silence, not a click. */
internal class DcBlocker(sampleRate: Int) {
    private val r = 1f - 2f * Math.PI.toFloat() * 20f / sampleRate
    private var lastIn = 0f
    private var lastOut = 0f

    fun next(input: Float): Float {
        lastOut = input - lastIn + r * lastOut
        lastIn = input
        return lastOut
    }
}

internal fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}
