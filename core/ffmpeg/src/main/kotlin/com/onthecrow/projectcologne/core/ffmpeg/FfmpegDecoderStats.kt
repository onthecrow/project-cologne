package com.onthecrow.projectcologne.core.ffmpeg

/**
 * What the FFmpeg decoders are doing right now, for the debug overlay. Written by the decoder threads,
 * read by anyone; reset when a decoder is created. The app has one player, so one video and one audio
 * decoder at most.
 */
object FfmpegDecoderStats {

    /** Format of the decoded frames, e.g. `yuv420p10le`; null until the first frame. */
    @Volatile
    var videoPixelFormat: String? = null
        internal set

    @Volatile
    var videoThreads: Int = 0
        internal set

    /** Moving averages, in microseconds: one packet through the decoder, one frame converted and posted. */
    @Volatile
    var videoDecodeTimeUs: Long = 0
        internal set

    @Volatile
    var videoDrawTimeUs: Long = 0
        internal set

    /** The decoder's own output before resampling to 16-bit PCM, e.g. `fltp, 48000 Hz, 5.1(side)`. */
    @Volatile
    var audioInputFormat: String? = null
        internal set

    @Volatile
    var audioDecodeTimeUs: Long = 0
        internal set

    internal fun resetVideo(threads: Int) {
        videoPixelFormat = null
        videoThreads = threads
        videoDecodeTimeUs = 0
        videoDrawTimeUs = 0
    }

    internal fun resetAudio() {
        audioInputFormat = null
        audioDecodeTimeUs = 0
    }

    /** Exponential moving average over about the last 16 samples. */
    internal fun average(previous: Long, sampleNanos: Long): Long {
        val sampleUs = sampleNanos / 1000
        return if (previous == 0L) sampleUs else previous + (sampleUs - previous) / 16
    }
}
