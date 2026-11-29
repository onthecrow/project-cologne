package com.onthecrow.projectcologne.core.ffmpeg

import android.util.Log

/** The native FFmpeg build. Absent when ffmpeg/build.sh wasn't run for the device's ABI. */
object FfmpegLibrary {

    private const val TAG = "FfmpegLibrary"

    /** Whether the libraries are in the app and loaded. */
    val isAvailable: Boolean by lazy {
        try {
            // Dependencies first: before API 23-era linkers were fixed this order mattered, and it still
            // gives a clear error for the one that is missing.
            listOf("avutil", "swresample", "swscale", "avcodec", "avformat", "cologne_ffmpeg")
                .forEach(System::loadLibrary)
            Log.i(TAG, "FFmpeg ${nativeVersion()}")
            true
        } catch (error: UnsatisfiedLinkError) {
            Log.w(TAG, "FFmpeg isn't available: ${error.message}")
            false
        }
    }

    /** FFmpeg's version, e.g. `9.1`; null when it isn't available. */
    val version: String? by lazy { if (isAvailable) nativeVersion() else null }

    /** Whether the build has a decoder for the FFmpeg codec name, e.g. `wmv3`. */
    fun hasDecoder(codecName: String): Boolean = isAvailable && nativeHasDecoder(codecName)

    private external fun nativeHasDecoder(codecName: String): Boolean
    private external fun nativeVersion(): String
}
