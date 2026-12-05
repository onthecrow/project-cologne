package com.onthecrow.projectcologne.core.playback.impl.waveform

import android.content.Context
import android.net.Uri
import android.util.Log
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegPcmReader
import com.onthecrow.projectcologne.core.playback.MediaRange
import com.onthecrow.projectcologne.core.playback.Waveform
import com.onthecrow.projectcologne.core.playback.WaveformLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Decodes a track once, mono and at a low rate, in [PARTS] stretches from its start to its end, as many at
 * once as there are cores, the next one taken by the first core free. Each stretch's loudness is measured
 * in decibels and the waveform is given out as it grows from the left, every stretch before the last given
 * decoded, scaled by [scale] against what is decoded so far: the levels given before change as louder or
 * quieter stretches come. The decibels are kept in the app's files once whole, never decoded again.
 * Screens asking for one track at once share its decoding.
 */
internal class WaveformLoaderImpl(context: Context) : WaveformLoader {

    private val appContext = context.applicationContext
    /** Versioned: what an older version kept is drawn differently. */
    private val storeDir = File(context.filesDir, "waveforms-v4")

    /** Goes on with no screen left to show it: what is decoded is kept for the next time. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The tracks being decoded: what is known so far, null until the first stretch; done when whole or failed. */
    private val running = mutableMapOf<String, Pair<StateFlow<Waveform?>, StateFlow<Boolean>>>()

    /** The tracks just asked for, scaled: the player and the bar under the list ask for the same one in turn. */
    private val recent = object : LinkedHashMap<String, Waveform>(RECENT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Waveform>?) = size > RECENT
    }

    /** What older versions kept, no longer read: cleared on the first load. */
    @Volatile private var isOldStoreCleared = false

    override fun load(uri: String): Flow<Waveform> = flow {
        if (!isOldStoreCleared) {
            isOldStoreCleared = true
            OLD_STORE_DIRS.forEach { File(appContext.filesDir, it).deleteRecursively() }
        }
        synchronized(recent) { recent[uri] }?.let { return@flow emit(it) }
        val file = File(storeDir, key(uri))
        readStored(file)?.let { stored ->
            val waveform = Waveform(scale(stored))
            synchronized(recent) { recent[uri] = waveform }
            return@flow emit(waveform)
        }
        val (progress, done) = synchronized(running) { running.getOrPut(uri) { start(uri, file) } }
        // As it grows, up to whole, or what there is once the decoding is over.
        emitAll(
            progress.combine(done) { waveform, isDone -> waveform to isDone }
                .transformWhile { (waveform, isDone) ->
                    if (waveform != null) emit(waveform)
                    !isDone && waveform?.isComplete != true
                }
                .distinctUntilChanged(),
        )
    }.flowOn(Dispatchers.IO)

    private fun start(uri: String, file: File): Pair<StateFlow<Waveform?>, StateFlow<Boolean>> {
        val progress = MutableStateFlow<Waveform?>(null)
        val done = MutableStateFlow(false)
        scope.launch {
            try {
                val whole = decode(uri) { progress.value = Waveform(scale(it)) }
                if (whole != null) {
                    store(file, whole)
                    val waveform = Waveform(scale(whole))
                    synchronized(recent) { recent[uri] = waveform }
                    progress.value = waveform
                }
            } catch (error: RuntimeException) {
                Log.w(TAG, "Can't decode $uri", error)
            } finally {
                done.value = true
                synchronized(running) { running.remove(uri) }
            }
        }
        return progress to done
    }

    /**
     * The track's loudness in decibels, [onProgress] with each longer run of it from its start (NaN past it).
     * Its length comes from the header (or its CUE sheet); without one it is decoded through, a chunk at a
     * time, and given whole.
     */
    private suspend fun decode(uri: String, onProgress: (FloatArray) -> Unit): FloatArray? {
        val range = MediaRange.parse(uri)
        val file = Uri.parse(range?.fileUri ?: uri)
        val offsetMs = range?.startMs ?: 0
        val durationMs = ((range?.endMs ?: FfmpegPcmReader.durationMs(appContext, file)) ?: return decodeThrough(file, offsetMs))
            .minus(offsetMs).takeIf { it > 0 }?.coerceAtMost(MAX_LENGTH_MS) ?: return null

        val levels = FloatArray(POINTS) { Float.NaN }
        val decoded = BooleanArray(PARTS)
        var given = 0
        val next = AtomicInteger(0)
        val lock = Any()
        val workers = List(CORES) {
            scope.launch {
                while (true) {
                    val part = next.getAndIncrement()
                    if (part >= PARTS) break
                    val partLevels = try {
                        decodePart(file, offsetMs, durationMs, part)
                    } catch (error: RuntimeException) {
                        Log.w(TAG, "Can't decode part $part of $uri", error)
                        FloatArray(POINTS_PER_PART) { SILENCE_DB }
                    }
                    synchronized(lock) {
                        partLevels.copyInto(levels, part * POINTS_PER_PART)
                        decoded[part] = true
                        // Only from the left: the stretches before it all there.
                        var run = given
                        while (run < PARTS && decoded[run]) run++
                        if (run > given) {
                            given = run
                            onProgress(levels.copyOf())
                        }
                    }
                }
            }
        }
        workers.forEach { it.join() }
        return levels.copyOf()
    }

    /** The loudness of [part]'s points, each from its stretch's samples; silence where there are none, past the end. */
    private fun decodePart(file: Uri, offsetMs: Long, durationMs: Long, part: Int): FloatArray {
        val firstPoint = part * POINTS_PER_PART
        val fromMs = durationMs * firstPoint / POINTS
        val toMs = durationMs * (firstPoint + POINTS_PER_PART) / POINTS
        val samples = FfmpegPcmReader.read(appContext, file, offsetMs + fromMs, frames(toMs - fromMs), SAMPLE_RATE)
            ?: ShortArray(0)
        return FloatArray(POINTS_PER_PART) { index ->
            val point = firstPoint + index
            val from = frames(durationMs * point / POINTS - fromMs).coerceIn(0, samples.size)
            val to = frames(durationMs * (point + 1) / POINTS - fromMs).coerceIn(from, samples.size)
            decibels(samples, from, to)
        }
    }

    /** A length the header doesn't give: decoded to the end, then split into points. */
    private fun decodeThrough(file: Uri, offsetMs: Long): FloatArray? {
        val chunks = mutableListOf<ShortArray>()
        var startMs = 0L
        while (startMs < MAX_LENGTH_MS) {
            val samples = FfmpegPcmReader.read(appContext, file, offsetMs + startMs, frames(CHUNK_MS), SAMPLE_RATE) ?: break
            chunks += samples
            if (samples.size < frames(CHUNK_MS)) break
            startMs += CHUNK_MS
        }
        val all = ShortArray(chunks.sumOf { it.size })
        var at = 0
        chunks.forEach { it.copyInto(all, at); at += it.size }
        if (all.isEmpty()) return null
        return FloatArray(POINTS) { point -> decibels(all, (point.toLong() * all.size / POINTS).toInt(), ((point + 1L) * all.size / POINTS).toInt()) }
    }

    private fun frames(ms: Long): Int = (ms * SAMPLE_RATE / 1000).toInt()

    /** The decibels kept, a byte each from [SILENCE_DB] (0) to full scale (255). */
    private fun readStored(file: File): FloatArray? = try {
        file.takeIf { it.isFile }?.readBytes()
            ?.takeIf { it.size == POINTS }
            ?.let { bytes -> FloatArray(bytes.size) { SILENCE_DB * (1 - (bytes[it].toInt() and 0xFF) / 255f) } }
    } catch (error: IOException) {
        Log.w(TAG, "Can't read ${file.name}", error)
        null
    }

    /** Written aside, then moved in: a half-written file is never read. */
    private fun store(file: File, decibels: FloatArray) {
        try {
            storeDir.mkdirs()
            val part = File(storeDir, "${file.name}.part")
            part.writeBytes(ByteArray(decibels.size) { ((1 - decibels[it] / SILENCE_DB) * 255).roundToInt().coerceIn(0, 255).toByte() })
            if (!part.renameTo(file)) part.delete()
        } catch (error: IOException) {
            Log.w(TAG, "Can't keep ${file.name}", error)
        }
    }

    private fun key(uri: String): String =
        MessageDigest.getInstance("SHA-1").digest(uri.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val TAG = "WaveformLoader"
        const val RECENT = 8
        val OLD_STORE_DIRS = listOf("waveforms-v1", "waveforms-v2", "waveforms-v3")

        /** As many as the widest bar shows, and more. */
        const val POINTS = 600

        /**
         * Stretches decoded on their own: about as many as the bars across a phone, so they grow one after
         * another. Each opens the file again, so not many more.
         */
        const val PARTS = 60
        const val POINTS_PER_PART = POINTS / PARTS

        /** Enough to tell loud from quiet; a minute of it is under half a megabyte. */
        const val SAMPLE_RATE = 4_000

        /** What is read a chunk at a time when the header gives no length. */
        const val CHUNK_MS = 120_000L

        /** Phone cores have one thread each (no SMT): more would only take turns. */
        val CORES = Runtime.getRuntime().availableProcessors()

        /** Longer than any song: a recording of hours is read as far as this. */
        const val MAX_LENGTH_MS = 4 * 60 * 60_000L
    }
}

/** How loud [samples] from [from] to [to] are: their RMS in decibels against full scale, [SILENCE_DB] at the quietest. */
internal fun decibels(samples: ShortArray, from: Int, to: Int): Float {
    if (to <= from) return SILENCE_DB
    var sum = 0.0
    for (i in from until to) {
        val sample = samples[i] / 32768.0
        sum += sample * sample
    }
    val rms = sqrt(sum / (to - from))
    if (rms <= 0) return SILENCE_DB
    return (20 * log10(rms)).toFloat().coerceIn(SILENCE_DB, 0f)
}

/**
 * The loudness [decibels] (NaN: not read yet, kept so) scaled 0 to 1 against the track so far: 1 its loudest
 * stretch, 0 [RANGE_DB] under it and quieter. In decibels, as hearing goes; how it is drawn is left to the
 * drawing.
 */
internal fun scale(decibels: FloatArray): FloatArray {
    var top = Float.NEGATIVE_INFINITY
    for (value in decibels) if (!value.isNaN() && value > top) top = value
    if (top <= SILENCE_DB) return FloatArray(decibels.size) { if (decibels[it].isNaN()) Float.NaN else 0f }
    return FloatArray(decibels.size) { i ->
        val value = decibels[i]
        if (value.isNaN()) Float.NaN else ((value - (top - RANGE_DB)) / RANGE_DB).coerceIn(0f, 1f)
    }
}

/** How far under the loudest stretch the levels reach. */
internal const val RANGE_DB = 60f

/** The quietest a stretch is measured: digital silence, and anything near it. */
internal const val SILENCE_DB = -90f
