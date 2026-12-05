package com.onthecrow.projectcologne.core.playback.impl.scrub

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Process
import android.util.Log
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegPcmReader
import com.onthecrow.projectcologne.core.playback.MediaRange
import com.onthecrow.projectcologne.core.playback.ScrubSound
import com.onthecrow.projectcologne.core.playback.ScrubSoundStyle
import java.util.concurrent.Executors
import kotlin.math.floor

/**
 * Plays the track's own audio at the hand's place and speed. The audio around where the hand is gets
 * decoded ahead, mono at [SAMPLE_RATE], a few minutes of it; a voice for the medium colours it; a thread
 * of its own feeds it to an [AudioTrack] in short blocks, so the sound follows the finger closely.
 */
internal class ScrubSoundImpl(private val context: Context) : ScrubSound {

    /** The decoded audio: [samples] from [startMs] of [uri]. */
    private class Window(val uri: String, val startMs: Long, val samples: ShortArray) {
        val endMs: Long get() = startMs + samples.size * 1000L / SAMPLE_RATE
    }

    private val decoder = Executors.newSingleThreadExecutor { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "ScrubSoundDecoder")
    }

    @Volatile private var window: Window? = null
    @Volatile private var preparing: Pair<String, Long>? = null
    private var uri: String? = null

    /** Where the finger is, in ms; read by the render thread. */
    @Volatile private var targetMs = 0.0
    @Volatile private var renderer: Renderer? = null

    override fun prepare(uri: String, aroundMs: Long) {
        this.uri = uri
        val current = window
        if (current != null && current.uri == uri && aroundMs in (current.startMs + MARGIN_MS)..(current.endMs - MARGIN_MS)) return
        val pending = preparing
        if (pending != null && pending.first == uri && aroundMs in pending.second until pending.second + WINDOW_MS - MARGIN_MS) return
        val startMs = (aroundMs - WINDOW_BEFORE_MS).coerceAtLeast(0)
        preparing = uri to startMs
        decoder.execute {
            val samples = try {
                // A track of an album image: its stretch of the image.
                val range = MediaRange.parse(uri)
                FfmpegPcmReader.read(
                    context,
                    Uri.parse(range?.fileUri ?: uri),
                    (range?.startMs ?: 0) + startMs,
                    (WINDOW_MS * SAMPLE_RATE / 1000).toInt(),
                    SAMPLE_RATE,
                )
            } catch (error: RuntimeException) {
                Log.w(TAG, "Can't decode $uri", error)
                null
            }
            if (this.uri == uri && samples != null) window = Window(uri, startMs, samples)
            if (preparing == uri to startMs) preparing = null
        }
    }

    override fun start(style: ScrubSoundStyle, positionMs: Long) {
        uri?.let { prepare(it, positionMs) }
        targetMs = positionMs.toDouble()
        renderer?.finish()
        renderer = Renderer(ScrubVoice.of(style, SAMPLE_RATE), positionMs.toDouble()).also { it.start() }
    }

    override fun moveTo(positionMs: Long) {
        targetMs = positionMs.toDouble()
        // A long drag leaves the decoded audio: get the next stretch ready.
        val current = window
        if (current != null && positionMs !in (current.startMs + MARGIN_MS)..(current.endMs - MARGIN_MS)) uri?.let { prepare(it, positionMs) }
    }

    override fun stop() {
        renderer?.finish()
        renderer = null
    }

    /** One drag's sound, on a thread of its own. */
    private inner class Renderer(private val voice: ScrubVoice, startMs: Double) : Thread("ScrubSound") {

        @Volatile private var finishing = false
        private val hand = HandFollower(SAMPLE_RATE).apply { place(startMs * SAMPLE_RATE / 1000) }

        fun finish() {
            finishing = true
        }

        override fun run() {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val track = createTrack() ?: return
            val block = ShortArray(BLOCK_FRAMES)
            var level = 0f
            try {
                track.play()
                while (true) {
                    val target = targetMs * SAMPLE_RATE / 1000
                    val from = hand.step(target, BLOCK_FRAMES)
                    val to = hand.position
                    val rate = ((to - from) / BLOCK_FRAMES).toFloat()
                    val current = window
                    for (i in 0 until BLOCK_FRAMES) {
                        // Let go: fade out over a block or two, no click.
                        level = if (finishing) (level - FADE_STEP).coerceAtLeast(0f) else (level + FADE_STEP).coerceAtMost(1f)
                        val at = from + (to - from) * i / BLOCK_FRAMES
                        val colored = voice.color(sampleAt(current, at), rate) * level
                        block[i] = (colored * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                    track.write(block, 0, BLOCK_FRAMES)
                    if (finishing && level == 0f) break
                }
            } catch (error: IllegalStateException) {
                Log.w(TAG, "Audio output failed", error)
            } finally {
                track.release()
            }
        }

        /** The audio at [position] samples into the track, between samples by straight line; silence outside what is decoded. */
        private fun sampleAt(window: Window?, position: Double): Float {
            if (window == null) return 0f
            val local = position - window.startMs.toDouble() * SAMPLE_RATE / 1000
            val index = floor(local).toInt()
            if (index < 0 || index + 1 >= window.samples.size) return 0f
            val fraction = (local - index).toFloat()
            val a = window.samples[index] / 32768f
            val b = window.samples[index + 1] / 32768f
            return a + (b - a) * fraction
        }
    }

    private fun createTrack(): AudioTrack? = try {
        val minBuffer = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
            )
            .setBufferSizeInBytes(maxOf(minBuffer, BLOCK_FRAMES * 2 * 3))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()
    } catch (error: RuntimeException) {
        Log.w(TAG, "No audio output", error)
        null
    }

    private companion object {
        const val TAG = "ScrubSound"

        /** Plenty for a scratch, which is dull anyway; a few minutes of it is a few MB. */
        const val SAMPLE_RATE = 22_050
        const val BLOCK_FRAMES = 256
        const val FADE_STEP = 1f / 512

        /** What is decoded around the hand: a minute behind it, two ahead. */
        const val WINDOW_BEFORE_MS = 60_000L
        const val WINDOW_MS = 180_000L

        /** Closer than this to the end of what is decoded, the next stretch is decoded. */
        const val MARGIN_MS = 10_000L
    }
}
