package com.onthecrow.projectcologne.core.ffmpeg

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.exoplayer.source.ProgressiveMediaExtractor
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import com.google.common.collect.ImmutableList

/**
 * Reads a local file with libavformat, for the containers Media3 has no extractor for (ASF/WMV, RM, APE,
 * DSF, ...) or reads worse than FFmpeg does (AVI, FLV).
 *
 * It does its own I/O on a file descriptor and ignores the [DataReader] Media3 opens: libavformat seeks
 * back and forth while reading, which Media3's forward-only input can't serve. Subtitle tracks are skipped.
 */
internal class FfmpegProgressiveMediaExtractor(private val context: Context) : ProgressiveMediaExtractor {

    private var demuxer: FfmpegDemuxer? = null
    private var trackOutputs: List<TrackOutput?> = emptyList()
    private var sampleBuffer = ByteArray(INITIAL_SAMPLE_BUFFER_SIZE)
    private val sampleData = ParsableByteArray()

    /**
     * Media3 pauses loading by watching the input position grow, so there has to be one: the bytes of
     * the samples read since the last [init], on top of the position that load started from.
     */
    private var inputPosition = 0L

    /** Opens [uri] if it isn't open yet. Returns false when FFmpeg can't read it; nothing is published then. */
    fun open(uri: Uri, position: Long, output: ExtractorOutput): Boolean {
        inputPosition = position
        if (demuxer != null) return true
        val opened = FfmpegDemuxer.open(context, uri) ?: return false
        val formats = opened.tracks.mapIndexed { index, track -> buildFormat(index, track, opened.formatName) }
        if (formats.all { it == null }) {
            opened.close()
            return false
        }
        demuxer = opened
        trackOutputs = formats.mapIndexed { index, format ->
            format?.let {
                val type = if (opened.tracks[index].isVideo) C.TRACK_TYPE_VIDEO else C.TRACK_TYPE_AUDIO
                output.track(index, type).apply { format(it) }
            }
        }
        output.endTracks()
        output.seekMap(TimeSeekMap(opened.durationUs ?: C.TIME_UNSET, opened.isSeekable && opened.durationUs != null))
        return true
    }

    override fun init(
        dataReader: DataReader,
        uri: Uri,
        responseHeaders: Map<String, List<String>>,
        position: Long,
        length: Long,
        output: ExtractorOutput,
    ) {
        if (!open(uri, position, output)) {
            throw UnrecognizedInputFormatException("FFmpeg can't read the media", uri, ImmutableList.of())
        }
    }

    override fun read(positionHolder: PositionHolder): Int {
        val demuxer = checkNotNull(demuxer)
        if (!demuxer.readPacket()) return Extractor.RESULT_END_OF_INPUT
        val trackOutput = trackOutputs.getOrNull(demuxer.packetTrack) ?: return Extractor.RESULT_CONTINUE
        val size = demuxer.packetSize
        if (sampleBuffer.size < size) sampleBuffer = ByteArray(size * 3 / 2)
        demuxer.copyPacket(sampleBuffer)
        sampleData.reset(sampleBuffer, size)
        trackOutput.sampleData(sampleData, size)
        trackOutput.sampleMetadata(
            demuxer.packetTimeUs,
            if (demuxer.packetIsKeyFrame) C.BUFFER_FLAG_KEY_FRAME else 0,
            size,
            0,
            null,
        )
        inputPosition += size
        return Extractor.RESULT_CONTINUE
    }

    override fun seek(position: Long, seekTimeUs: Long) {
        demuxer?.seek(seekTimeUs)
    }

    override fun getCurrentInputPosition(): Long = if (demuxer != null) inputPosition else C.INDEX_UNSET.toLong()

    override fun disableSeekingOnMp3Streams() = Unit

    override fun release() {
        demuxer?.close()
        demuxer = null
        trackOutputs = emptyList()
    }

    override fun getUnderlyingImplementationName(): String = "FFmpeg libavformat (${demuxer?.formatName})"

    /**
     * A video track goes out under a standard MIME type when MediaCodec can take its packets as they are,
     * so hardware gets the first try; otherwise under an FFmpeg-only type. Audio always goes to FFmpeg:
     * decoding it costs next to nothing, and MediaCodec's MP3 decoder rejected the frames of an AVI that
     * FFmpeg and other players decode. Null for a track without a decoder.
     */
    private fun buildFormat(index: Int, track: FfmpegDemuxer.Track, formatName: String): Format? {
        if (!FfmpegLibrary.hasDecoder(track.codec)) return null
        // AVI has decode timestamps only: MediaCodec would show B-frames out of order.
        val isDtsOnly = track.isVideo && formatName.split(',').contains("avi")
        val standardMimeType = if (isDtsOnly || !track.isVideo) null else standardVideoMimeType(track)

        val builder = Format.Builder()
            .setId(index)
            .setLanguage(track.language)
            .setSelectionFlags(if (track.isDefault) C.SELECTION_FLAG_DEFAULT else 0)
            .setAverageBitrate(if (track.bitrate > 0) track.bitrate else Format.NO_VALUE)
        if (track.isVideo) {
            builder.setWidth(track.width)
                .setHeight(track.height)
                .setRotationDegrees(track.rotationDegrees)
                .setPixelWidthHeightRatio(track.pixelWidthHeightRatio)
                .setFrameRate(if (track.frameRate > 0) track.frameRate else Format.NO_VALUE.toFloat())
        } else {
            builder.setSampleRate(if (track.sampleRate > 0) track.sampleRate else Format.NO_VALUE)
                .setChannelCount(if (track.channelCount > 0) track.channelCount else Format.NO_VALUE)
        }

        if (standardMimeType != null) {
            // MediaCodec takes H.264 parameter sets one per buffer (csd-0 the SPS, csd-1 the PPS); HEVC
            // and the rest take the codec's data whole.
            val initializationData = when (standardMimeType) {
                MimeTypes.VIDEO_H264 -> track.extradata?.let(::splitNalUnits).orEmpty()
                else -> listOfNotNull(track.extradata)
            }
            builder.setSampleMimeType(standardMimeType)
                .setInitializationData(initializationData)
        } else {
            val params = IntArray(CodecConfig.PARAM_COUNT)
            params[CodecConfig.PARAM_SAMPLE_RATE] = track.sampleRate
            params[CodecConfig.PARAM_CHANNELS] = track.channelCount
            params[CodecConfig.PARAM_BITRATE] = track.bitrate
            params[CodecConfig.PARAM_BLOCK_ALIGN] = track.blockAlign
            params[CodecConfig.PARAM_BITS_PER_CODED_SAMPLE] = track.bitsPerCodedSample
            params[CodecConfig.PARAM_CODEC_TAG] = track.codecTag
            params[CodecConfig.PARAM_WIDTH] = track.width
            params[CodecConfig.PARAM_HEIGHT] = track.height
            params[CodecConfig.PARAM_FLAGS] = if (isDtsOnly) CodecConfig.FLAG_DTS_ONLY else 0
            builder.setSampleMimeType(if (track.isVideo) MIME_VIDEO_FFMPEG else MIME_AUDIO_FFMPEG)
                .setCodecs(track.codec)
                .setInitializationData(listOf(track.extradata ?: ByteArray(0), CodecConfig.packParams(params)))
        }
        return builder.build()
    }

    private fun standardVideoMimeType(track: FfmpegDemuxer.Track): String? = when (track.codec) {
        // Start codes either from the Annex B conversion or from the container itself (MPEG-TS, raw streams).
        "h264" -> MimeTypes.VIDEO_H264.takeIf { track.isAnnexB || track.extradata.startsWithStartCode() }
        "hevc" -> MimeTypes.VIDEO_H265.takeIf { track.isAnnexB || track.extradata.startsWithStartCode() }
        "mpeg4" -> MimeTypes.VIDEO_MP4V.takeIf { track.extradata != null }
        "mpeg2video" -> MimeTypes.VIDEO_MPEG2
        "vp8" -> MimeTypes.VIDEO_VP8
        "vp9" -> MimeTypes.VIDEO_VP9
        else -> null
    }

    /** Splits Annex B data into its NAL units, each behind a four-byte start code. */
    private fun splitNalUnits(annexB: ByteArray): List<ByteArray> {
        // Offsets of the first byte after each `00 00 01`.
        val starts = (0..annexB.size - 3).filter { i ->
            annexB[i] == 0.toByte() && annexB[i + 1] == 0.toByte() && annexB[i + 2] == 1.toByte()
        }.map { it + 3 }
        return starts.mapIndexedNotNull { index, start ->
            var end = if (index + 1 < starts.size) starts[index + 1] - 3 else annexB.size
            // The zeros before the next start code belong to it, not to this unit.
            while (end > start && annexB[end - 1] == 0.toByte()) end--
            if (end > start) NAL_START_CODE + annexB.copyOfRange(start, end) else null
        }
    }

    private fun ByteArray?.startsWithStartCode(): Boolean =
        this != null && size >= 4 && this[0] == 0.toByte() && this[1] == 0.toByte() &&
            (this[2] == 1.toByte() || (this[2] == 0.toByte() && this[3] == 1.toByte()))

    /**
     * Seeks by time: libavformat finds the place itself, so every seek point is "the start of the file"
     * as far as Media3's byte positions go.
     */
    private class TimeSeekMap(private val durationUs: Long, private val seekable: Boolean) : SeekMap {
        override fun isSeekable(): Boolean = seekable
        override fun getDurationUs(): Long = durationUs
        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints =
            SeekMap.SeekPoints(if (seekable) SeekPoint(timeUs, 0) else SeekPoint.START)
    }

    private companion object {
        const val INITIAL_SAMPLE_BUFFER_SIZE = 256 * 1024
        val NAL_START_CODE = byteArrayOf(0, 0, 0, 1)
    }
}
