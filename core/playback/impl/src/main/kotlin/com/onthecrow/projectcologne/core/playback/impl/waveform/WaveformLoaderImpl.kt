package com.onthecrow.projectcologne.core.playback.impl.waveform

import android.content.Context
import android.net.Uri
import android.util.Log
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegPcmReader
import com.onthecrow.projectcologne.core.playback.Waveform
import com.onthecrow.projectcologne.core.playback.WaveformLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Decodes the whole track once, mono and at a low rate, a couple of minutes at a time, and keeps how loud
 * each moment is: [WaveformLevels.POINTS] levels in the app's files, so it is never decoded again. Two
 * screens asking for one track at once decode it once.
 */
internal class WaveformLoaderImpl(context: Context) : WaveformLoader {

    private val appContext = context.applicationContext
    /** Versioned: what an older version kept is drawn differently. */
    private val storeDir = File(context.filesDir, "waveforms-v2")
    private val locks = ConcurrentHashMap<String, Mutex>()

    /** The tracks just asked for: the player and the bar under the list ask for the same one in turn. */
    private val recent = object : LinkedHashMap<String, Waveform>(RECENT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Waveform>?) = size > RECENT
    }

    /** What older versions kept, no longer read: cleared on the first load. */
    @Volatile private var isOldStoreCleared = false

    override suspend fun load(uri: String): Waveform? = withContext(Dispatchers.IO) {
        if (!isOldStoreCleared) {
            isOldStoreCleared = true
            OLD_STORE_DIRS.forEach { File(appContext.filesDir, it).deleteRecursively() }
        }
        remembered(uri)?.let { return@withContext it }
        locks.getOrPut(uri) { Mutex() }.withLock {
            remembered(uri)?.let { return@withLock it }
            val file = File(storeDir, key(uri))
            val waveform = readStored(file) ?: decode(uri)?.also { store(file, it) }
            waveform?.also { synchronized(recent) { recent[uri] = it } }
        }
    }

    private fun remembered(uri: String): Waveform? = synchronized(recent) { recent[uri] }

    private suspend fun decode(uri: String): Waveform? {
        val parsed = Uri.parse(uri)
        val loudness = FloatList()
        var startMs = 0L
        try {
            while (startMs < MAX_LENGTH_MS) {
                coroutineContext.ensureActive()
                val samples = FfmpegPcmReader.read(appContext, parsed, startMs, CHUNK_FRAMES, SAMPLE_RATE) ?: break
                var from = 0
                while (from < samples.size) {
                    val to = minOf(from + WINDOW_FRAMES, samples.size)
                    var sum = 0.0
                    for (i in from until to) {
                        val sample = samples[i] / 32768.0
                        sum += sample * sample
                    }
                    loudness.add(sqrt(sum / (to - from)).toFloat())
                    from = to
                }
                // The end of the audio.
                if (samples.size < CHUNK_FRAMES) break
                startMs += CHUNK_MS
            }
        } catch (error: RuntimeException) {
            Log.w(TAG, "Can't decode $uri", error)
            return null
        }
        if (loudness.size == 0) return null
        return Waveform(WaveformLevels.of(loudness.toArray(), WaveformLevels.POINTS))
    }

    private fun readStored(file: File): Waveform? = try {
        file.takeIf { it.isFile }?.readBytes()
            ?.takeIf { it.size == WaveformLevels.POINTS }
            ?.let { bytes -> Waveform(FloatArray(bytes.size) { (bytes[it].toInt() and 0xFF) / 255f }) }
    } catch (error: IOException) {
        Log.w(TAG, "Can't read ${file.name}", error)
        null
    }

    /** Written aside, then moved in: a half-written file is never read. */
    private fun store(file: File, waveform: Waveform) {
        try {
            storeDir.mkdirs()
            val part = File(storeDir, "${file.name}.part")
            part.writeBytes(ByteArray(waveform.levels.size) { (waveform.levels[it] * 255).toInt().coerceIn(0, 255).toByte() })
            if (!part.renameTo(file)) part.delete()
        } catch (error: IOException) {
            Log.w(TAG, "Can't keep ${file.name}", error)
        }
    }

    private fun key(uri: String): String =
        MessageDigest.getInstance("SHA-1").digest(uri.toByteArray()).joinToString("") { "%02x".format(it) }

    /** A growing list of floats, without boxing them. */
    private class FloatList {
        private var values = FloatArray(1024)
        var size = 0
            private set

        fun add(value: Float) {
            if (size == values.size) values = values.copyOf(size * 2)
            values[size++] = value
        }

        fun toArray(): FloatArray = values.copyOf(size)
    }

    private companion object {
        const val TAG = "WaveformLoader"
        const val RECENT = 8
        val OLD_STORE_DIRS = listOf("waveforms-v1")

        /** Enough to tell loud from quiet; a minute of it is under half a megabyte. */
        const val SAMPLE_RATE = 4_000
        const val CHUNK_MS = 120_000L
        const val CHUNK_FRAMES = (CHUNK_MS * SAMPLE_RATE / 1000).toInt()

        /** How loud, every 50 ms. */
        const val WINDOW_FRAMES = SAMPLE_RATE / 20

        /** Longer than any song: a recording of hours is read as far as this. */
        const val MAX_LENGTH_MS = 4 * 60 * 60_000L
    }
}

/** From how loud each moment is to the levels kept. */
internal object WaveformLevels {
    /** As many as the widest bar shows, and more. */
    const val POINTS = 600

    /** How far under the track's loudest the levels reach: quieter is 0, silence. */
    const val RANGE_DB = 60f

    /**
     * [points] levels from [loudness] (RMS, linear), evenly through it: each how loud its stretch is on
     * average, in decibels, from [RANGE_DB] under the track's loudest stretch (0) to it (1). In decibels,
     * as hearing goes: a quiet part is still told from silence, and how it is drawn is left to the drawing.
     */
    fun of(loudness: FloatArray, points: Int): FloatArray {
        if (loudness.isEmpty()) return FloatArray(points)
        val decibels = FloatArray(points) { point ->
            val from = (point.toLong() * loudness.size / points).toInt().coerceAtMost(loudness.size - 1)
            val to = maxOf(from + 1, ((point + 1).toLong() * loudness.size / points).toInt()).coerceAtMost(loudness.size)
            var energy = 0.0
            for (i in from until to) energy += loudness[i].toDouble() * loudness[i]
            val rms = sqrt(energy / (to - from))
            if (rms > 0) (20 * log10(rms)).toFloat() else Float.NEGATIVE_INFINITY
        }
        val top = decibels.max()
        if (top == Float.NEGATIVE_INFINITY) return FloatArray(points)
        return FloatArray(points) { ((decibels[it] - (top - RANGE_DB)) / RANGE_DB).coerceIn(0f, 1f) }
    }
}
