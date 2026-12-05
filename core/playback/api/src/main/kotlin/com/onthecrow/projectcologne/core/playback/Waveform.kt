package com.onthecrow.projectcologne.core.playback

import kotlinx.coroutines.flow.Flow

/**
 * How loud a track is through its length: [levels] from its start to its end, evenly spaced, in decibels
 * scaled against the track itself: 1 its loudest stretch, 0 sixty decibels under it. While it is read, the
 * levels not read yet are NaN, and the ones read are scaled against what is read so far: they change as
 * more comes.
 */
class Waveform(val levels: FloatArray) {
    val isComplete: Boolean get() = levels.none { it.isNaN() }

    override fun equals(other: Any?): Boolean = other is Waveform && levels.contentEquals(other.levels)
    override fun hashCode(): Int = levels.contentHashCode()
    override fun toString(): String = "Waveform(${levels.size} levels)"
}

/**
 * Reads a track's [Waveform] from its audio, once: kept in the app's files after that, and in memory for
 * the tracks just asked for.
 */
interface WaveformLoader {
    /**
     * The waveform as it is read, growing from the track's start, then whole; just whole when read before.
     * Ends with what there is when the audio can't be decoded (nothing, or a part). The reading is done in
     * the background and goes on when nothing collects it any more.
     */
    fun load(uri: String): Flow<Waveform>
}
