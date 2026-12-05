package com.onthecrow.projectcologne.core.ffmpeg

import android.content.Context
import android.net.Uri

/** A stretch of a local file's audio as plain samples, for effects of the app's own, through FFmpeg. */
object FfmpegPcmReader {

    /**
     * 16-bit frames at [sampleRate] from [startMs] on, at most [maxFrames]; fewer at the end of the audio.
     * [channels] 1 is mono, 2 stereo, a frame's samples interleaved (left, right). Null when FFmpeg isn't
     * in the app or there is no audio it can decode. Blocking.
     */
    fun read(context: Context, uri: Uri, startMs: Long, maxFrames: Int, sampleRate: Int, channels: Int = 1): ShortArray? {
        require(channels == 1 || channels == 2) { "Mono or stereo only" }
        val descriptor = FfmpegDemuxer.openDescriptor(context, uri) ?: return null
        val samples = ShortArray(maxFrames * channels)
        // The native side closes the descriptor.
        val frames = nativeRead(descriptor.detachFd(), FfmpegDemuxer.displayName(context, uri), startMs * 1_000, samples, sampleRate, channels)
        return if (frames > 0) samples.copyOf(frames * channels) else null
    }

    /** How long the audio of a local file is, from its header; null when FFmpeg can't tell. Blocking. */
    fun durationMs(context: Context, uri: Uri): Long? =
        FfmpegDemuxer.open(context, uri)?.use { demuxer -> demuxer.durationUs?.let { it / 1_000 } }

    @JvmStatic
    private external fun nativeRead(fd: Int, name: String?, startUs: Long, output: ShortArray, sampleRate: Int, channels: Int): Int
}
