package com.onthecrow.projectcologne.core.ffmpeg

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import java.io.Closeable
import java.io.File
import java.io.IOException

/** A libavformat demuxer over a local file. Not thread-safe. */
internal class FfmpegDemuxer private constructor(private var handle: Long) : Closeable {

    /** A video or audio stream of the file; mirrors the `TRACK_*` indices of cologne_ffmpeg.c. */
    class Track(
        val isVideo: Boolean,
        /** FFmpeg's codec name, e.g. `wmv3`. */
        val codec: String,
        /** For an [isAnnexB] track, the parameter sets with start codes. */
        val extradata: ByteArray?,
        val language: String?,
        val width: Int,
        val height: Int,
        val rotationDegrees: Int,
        val pixelWidthHeightRatio: Float,
        val frameRate: Float,
        val sampleRate: Int,
        val channelCount: Int,
        val bitrate: Int,
        val blockAlign: Int,
        val bitsPerCodedSample: Int,
        val codecTag: Int,
        val isDefault: Boolean,
        /** H.264/HEVC whose packets were converted from length prefixes to start codes. */
        val isAnnexB: Boolean,
    )

    /** FFmpeg's name of the container, e.g. `avi` or `mov,mp4,m4a,3gp,3g2,mj2`. */
    val formatName: String = nativeGetFormatName(handle)

    /** Null when unknown. */
    val durationUs: Long? = nativeGetDurationUs(handle).takeIf { it > 0 }
    val isSeekable: Boolean = nativeIsSeekable(handle)
    val tracks: List<Track> = List(nativeGetTrackCount(handle), ::readTrack)

    /** Size of the packet [readPacket] has just read. */
    var packetSize: Int = 0
        private set
    var packetTrack: Int = 0
        private set
    var packetTimeUs: Long = 0
        private set
    var packetIsKeyFrame: Boolean = false
        private set

    private val packetInfo = LongArray(4)

    /** Reads the next packet into the `packet*` properties. Returns false at the end of the media. */
    fun readPacket(): Boolean {
        val result = nativeReadPacket(handle, packetInfo)
        if (result == END_OF_MEDIA) return false
        if (result < 0) throw IOException("FFmpeg can't read the media: $result")
        packetTrack = packetInfo[0].toInt()
        packetSize = packetInfo[1].toInt()
        packetTimeUs = packetInfo[2]
        packetIsKeyFrame = packetInfo[3] != 0L
        return true
    }

    /** Copies the packet of the last [readPacket] to the start of [target], at least [packetSize] long. */
    fun copyPacket(target: ByteArray) = nativeGetPacketData(handle, target)

    /** Moves to the key frame at or before [timeUs]. Returns false when the media can't seek there. */
    fun seek(timeUs: Long): Boolean = nativeSeek(handle, timeUs) >= 0

    override fun close() {
        if (handle != 0L) nativeClose(handle)
        handle = 0
    }

    private fun readTrack(index: Int): Track {
        val info = checkNotNull(nativeGetTrackInfo(handle, index))
        return Track(
            isVideo = info[TRACK_TYPE] == TRACK_TYPE_VIDEO,
            codec = nativeGetTrackCodec(handle, index).orEmpty(),
            extradata = nativeGetTrackExtradata(handle, index),
            language = nativeGetTrackLanguage(handle, index),
            width = info[TRACK_WIDTH],
            height = info[TRACK_HEIGHT],
            rotationDegrees = info[TRACK_ROTATION],
            pixelWidthHeightRatio = info[TRACK_ASPECT_NUM].toFloat() / info[TRACK_ASPECT_DEN],
            frameRate = info[TRACK_FRAME_RATE_MILLI] / 1000f,
            sampleRate = info[TRACK_SAMPLE_RATE],
            channelCount = info[TRACK_CHANNELS],
            bitrate = info[TRACK_BITRATE],
            blockAlign = info[TRACK_BLOCK_ALIGN],
            bitsPerCodedSample = info[TRACK_BITS_PER_CODED_SAMPLE],
            codecTag = info[TRACK_CODEC_TAG],
            isDefault = info[TRACK_IS_DEFAULT] != 0,
            isAnnexB = info[TRACK_ANNEX_B] != 0,
        )
    }

    private external fun nativeGetFormatName(handle: Long): String
    private external fun nativeGetDurationUs(handle: Long): Long
    private external fun nativeIsSeekable(handle: Long): Boolean
    private external fun nativeGetTrackCount(handle: Long): Int
    private external fun nativeGetTrackInfo(handle: Long, track: Int): IntArray?
    private external fun nativeGetTrackCodec(handle: Long, track: Int): String?
    private external fun nativeGetTrackLanguage(handle: Long, track: Int): String?
    private external fun nativeGetTrackExtradata(handle: Long, track: Int): ByteArray?
    private external fun nativeReadPacket(handle: Long, info: LongArray): Int
    private external fun nativeGetPacketData(handle: Long, output: ByteArray)
    private external fun nativeSeek(handle: Long, timeUs: Long): Int
    private external fun nativeClose(handle: Long)

    companion object {
        private const val TAG = "FfmpegDemuxer"
        private const val END_OF_MEDIA = 1

        private const val TRACK_TYPE = 0
        private const val TRACK_WIDTH = 1
        private const val TRACK_HEIGHT = 2
        private const val TRACK_ROTATION = 3
        private const val TRACK_ASPECT_NUM = 4
        private const val TRACK_ASPECT_DEN = 5
        private const val TRACK_FRAME_RATE_MILLI = 6
        private const val TRACK_SAMPLE_RATE = 7
        private const val TRACK_CHANNELS = 8
        private const val TRACK_BITRATE = 9
        private const val TRACK_BLOCK_ALIGN = 10
        private const val TRACK_BITS_PER_CODED_SAMPLE = 11
        private const val TRACK_CODEC_TAG = 12
        private const val TRACK_IS_DEFAULT = 13
        private const val TRACK_ANNEX_B = 14
        private const val TRACK_TYPE_VIDEO = 1

        @JvmStatic
        private external fun nativeOpen(fd: Int, name: String?): Long

        @JvmStatic
        private external fun nativeCountTracks(fd: Int, name: String?): Int

        /**
         * Opens the local media at [uri] (`content://` or `file://`). Returns null when FFmpeg isn't in
         * the app, the address isn't a local file or FFmpeg doesn't know the format.
         */
        fun open(context: Context, uri: Uri): FfmpegDemuxer? {
            val descriptor = openDescriptor(context, uri) ?: return null
            // The native side closes the descriptor, also when it can't open the media.
            val handle = nativeOpen(descriptor.detachFd(), displayName(context, uri))
            return if (handle != 0L) FfmpegDemuxer(handle) else null
        }

        /**
         * How many video and audio tracks of the media at [uri] FFmpeg could play, read from the container's
         * header only. Null when that can't be told.
         */
        fun countTracks(context: Context, uri: Uri): Int? {
            val descriptor = openDescriptor(context, uri) ?: return null
            return nativeCountTracks(descriptor.detachFd(), displayName(context, uri)).takeIf { it >= 0 }
        }

        internal fun openDescriptor(context: Context, address: Uri): ParcelFileDescriptor? {
            if (!FfmpegLibrary.isAvailable) return null
            val uri = fileOf(address)
            return try {
                when (uri.scheme) {
                    "content" -> context.contentResolver.openFileDescriptor(uri, "r")
                    "file", null -> uri.path?.let { ParcelFileDescriptor.open(File(it), ParcelFileDescriptor.MODE_READ_ONLY) }
                    else -> null
                }
            } catch (error: IOException) {
                Log.w(TAG, "Can't open $uri", error)
                null
            } catch (error: SecurityException) {
                Log.w(TAG, "No access to $uri", error)
                null
            }
        }

        /** The file of [uri] without a fragment: the app's own marks (a track's range in it), not the file's. */
        private fun fileOf(uri: Uri): Uri = if (uri.fragment == null) uri else uri.buildUpon().fragment(null).build()

        /** The file name with its extension: a content address usually has none. */
        fun displayName(context: Context, address: Uri): String? {
            val uri = fileOf(address)
            if (uri.scheme != "content") return uri.lastPathSegment
            return try {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            } catch (error: RuntimeException) {
                // A provider may throw anything; the name is only a hint.
                Log.w(TAG, "No display name for $uri", error)
                null
            } ?: uri.lastPathSegment
        }
    }
}
