package com.onthecrow.projectcologne.core.playback

/**
 * How loud a track is through its length: [levels] from its start to its end, evenly spaced, in decibels
 * scaled to 0 (60 dB under its loudest, or quieter: silence) to 1 (its loudest).
 */
class Waveform(val levels: FloatArray) {
    override fun equals(other: Any?): Boolean = other is Waveform && levels.contentEquals(other.levels)
    override fun hashCode(): Int = levels.contentHashCode()
    override fun toString(): String = "Waveform(${levels.size} levels)"
}

/**
 * Reads a track's [Waveform] from its audio, once: kept in the app's files after that, and in memory for
 * the tracks just asked for.
 */
interface WaveformLoader {
    /** Null when the audio can't be decoded. Blocks no thread: the reading is done in the background. */
    suspend fun load(uri: String): Waveform?
}
