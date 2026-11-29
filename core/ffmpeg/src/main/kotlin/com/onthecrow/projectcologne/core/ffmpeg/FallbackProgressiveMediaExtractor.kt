package com.onthecrow.projectcologne.core.ffmpeg

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.BundledExtractorsAdapter
import androidx.media3.exoplayer.source.ProgressiveMediaExtractor
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import java.io.EOFException

/**
 * Media3's extractors first, libavformat for what they don't recognise or fail to read. The order is reversed for the
 * containers in [FFMPEG_FIRST_EXTENSIONS], where Media3 has an extractor but a limited one.
 *
 * Pass [Factory] to `ProgressiveMediaSource.Factory`.
 */
class FallbackProgressiveMediaExtractor private constructor(
    private val context: Context,
    extractorsFactory: ExtractorsFactory,
    private val listener: Listener?,
) : ProgressiveMediaExtractor {

    /** Told which extractor took a media; called on the loading thread. */
    fun interface Listener {
        /** [name] is e.g. `Media3 MatroskaExtractor` or `FFmpeg libavformat (asf)`. */
        fun onExtractorSelected(uri: Uri, name: String)
    }

    class Factory(
        context: Context,
        private val extractorsFactory: ExtractorsFactory = DefaultExtractorsFactory(),
        private val listener: Listener? = null,
    ) : ProgressiveMediaExtractor.Factory {
        private val context = context.applicationContext

        override fun createProgressiveMediaExtractor(playerId: PlayerId): ProgressiveMediaExtractor =
            FallbackProgressiveMediaExtractor(context, extractorsFactory, listener)
    }

    private val bundled = BundledExtractorsAdapter(extractorsFactory)
    private val ffmpeg = FfmpegProgressiveMediaExtractor(context)

    /** The extractor that recognised the media; null until the first [init]. */
    private var chosen: ProgressiveMediaExtractor? = null

    /** The output of the first [init] while Media3's extractor reads, held back until its tracks are known. */
    private var output: HoldingOutput? = null

    override fun init(
        dataReader: DataReader,
        uri: Uri,
        responseHeaders: Map<String, List<String>>,
        position: Long,
        length: Long,
        output: ExtractorOutput,
    ) {
        chosen?.let {
            it.init(dataReader, uri, responseHeaders, position, length, output)
            return
        }
        if (prefersFfmpeg(uri) && ffmpeg.open(uri, position, output)) {
            select(ffmpeg, uri)
            return
        }
        val holdingOutput = HoldingOutput(output, uri)
        this.output = holdingOutput
        try {
            bundled.init(dataReader, uri, responseHeaders, position, length, holdingOutput)
            select(bundled, uri)
        } catch (error: UnrecognizedInputFormatException) {
            this.output = null
            if (!ffmpeg.open(uri, position, output)) throw error
            select(ffmpeg, uri)
        }
    }

    private fun select(extractor: ProgressiveMediaExtractor, uri: Uri) {
        chosen = extractor
        val name = extractor.underlyingImplementationName ?: "?"
        listener?.onExtractorSelected(uri, if (extractor === bundled) "Media3 $name" else name)
    }

    /**
     * Media3's extractor can recognise a container and still fail on what is inside, e.g. WAV with ADPCM, or
     * skip a track whose codec it doesn't know, e.g. FFV1 in Matroska or ProRes in MP4. Until its tracks
     * have reached the player, libavformat takes over the same file.
     */
    override fun read(positionHolder: PositionHolder): Int {
        val extractor = checkNotNull(chosen)
        val output = output
        if (extractor !== bundled || output == null) return extractor.read(positionHolder)
        val result = try {
            bundled.read(positionHolder)
        } catch (error: ParserException) {
            if (!output.canBeTakenOver || !output.takeOver()) throw error
            Log.w(TAG, "Media3 can't read ${output.uri}, FFmpeg takes over: ${error.message}")
            Extractor.RESULT_CONTINUE
        }
        if (output.isTakenOver) {
            this.output = null
            select(ffmpeg, output.uri)
            return Extractor.RESULT_CONTINUE
        }
        if (!output.canBeTakenOver) this.output = null
        return result
    }

    override fun seek(position: Long, seekTimeUs: Long) {
        chosen?.seek(position, seekTimeUs)
    }

    override fun getCurrentInputPosition(): Long = (chosen ?: bundled).currentInputPosition

    override fun disableSeekingOnMp3Streams() = bundled.disableSeekingOnMp3Streams()

    override fun release() {
        bundled.release()
        ffmpeg.release()
        chosen = null
        output = null
    }

    override fun getUnderlyingImplementationName(): String? = chosen?.underlyingImplementationName

    private fun prefersFfmpeg(uri: Uri): Boolean {
        val extension = FfmpegDemuxer.displayName(context, uri)?.substringAfterLast('.', "")?.lowercase()
        return extension in FFMPEG_FIRST_EXTENSIONS
    }

    /**
     * Holds back what Media3's extractor publishes until it ends its tracks, so that FFmpeg can still take
     * the file over: then, if libavformat sees more video and audio tracks than it published, or before
     * then, if it fails. Passes everything through once released.
     */
    private inner class HoldingOutput(private val delegate: ExtractorOutput, val uri: Uri) : ExtractorOutput {
        private val tracks = mutableListOf<HeldTrack>()
        private var seekMap: SeekMap? = null

        /** Nothing has reached [delegate] yet. */
        var isHolding = true
            private set

        /** FFmpeg publishes to [delegate] instead; what Media3's extractor publishes is dropped. */
        var isTakenOver = false
            private set

        /** A format has reached [delegate]. */
        private var hasPassedFormat = false

        /**
         * Nothing has reached [delegate], or, without a format, track 0 alone: libavformat publishes its first
         * track under that id, and the player reuses it. (WAV ends its one track before it reads the header.)
         */
        val canBeTakenOver: Boolean
            get() = isHolding || !isTakenOver && !hasPassedFormat && tracks.all { it.id == 0 }

        override fun track(id: Int, type: Int): TrackOutput {
            val track = HeldTrack(id, type)
            tracks += track
            if (!isHolding && !isTakenOver) track.release()
            return track
        }

        override fun endTracks() {
            if (!isHolding) {
                if (!isTakenOver) delegate.endTracks()
                return
            }
            if (!hasMissingTracks() || !takeOver()) release(tracksEnded = true)
        }

        override fun seekMap(seekMap: SeekMap) {
            if (isHolding) this.seekMap = seekMap else if (!isTakenOver) delegate.seekMap(seekMap)
        }

        /** Hands [delegate] to FFmpeg. Returns false when FFmpeg can't read the file. */
        fun takeOver(): Boolean {
            check(canBeTakenOver)
            if (!ffmpeg.open(uri, bundled.currentInputPosition.coerceAtLeast(0), delegate)) return false
            isHolding = false
            isTakenOver = true
            return true
        }

        private fun release(tracksEnded: Boolean) {
            isHolding = false
            tracks.forEach(HeldTrack::release)
            if (tracksEnded) delegate.endTracks()
            seekMap?.let(delegate::seekMap)
            seekMap = null
        }

        /** Media3's container extractors skip the tracks of codecs they don't know, without a word. */
        private fun hasMissingTracks(): Boolean {
            if (bundled.underlyingImplementationName !in TRACK_SKIPPING_EXTRACTORS) return false
            val published = tracks.count { it.type == C.TRACK_TYPE_VIDEO || it.type == C.TRACK_TYPE_AUDIO }
            val available = FfmpegDemuxer.countTracks(context, uri) ?: return false
            if (available <= published) return false
            Log.w(TAG, "Media3 publishes $published of $available tracks of $uri, FFmpeg takes over")
            return true
        }

        private inner class HeldTrack(val id: Int, val type: Int) : TrackOutput {
            private var target: TrackOutput? = null
            private var format: Format? = null
            private val scratch by lazy { ByteArray(SCRATCH_SIZE) }

            fun release() {
                val output = delegate.track(id, type)
                format?.let {
                    output.format(it)
                    hasPassedFormat = true
                }
                target = output
            }

            /** Samples before the tracks end are rare; they let everything through. */
            private fun targetForSample(): TrackOutput? {
                if (isHolding) this@HoldingOutput.release(tracksEnded = false)
                return target
            }

            override fun format(format: Format) {
                val target = target
                if (target != null) {
                    target.format(format)
                    hasPassedFormat = true
                } else {
                    this.format = format
                }
            }

            override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int =
                targetForSample()?.sampleData(input, length, allowEndOfInput, sampleDataPart)
                    ?: input.read(scratch, 0, minOf(length, scratch.size)).let {
                        if (it == C.RESULT_END_OF_INPUT && !allowEndOfInput) throw EOFException() else it
                    }

            override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
                targetForSample()?.sampleData(data, length, sampleDataPart) ?: data.skipBytes(length)
            }

            override fun sampleMetadata(
                timeUs: Long,
                flags: Int,
                size: Int,
                offset: Int,
                cryptoData: TrackOutput.CryptoData?,
            ) {
                targetForSample()?.sampleMetadata(timeUs, flags, size, offset, cryptoData)
            }
        }
    }

    private companion object {
        const val TAG = "FallbackExtractor"

        const val SCRATCH_SIZE = 64 * 1024

        /**
         * Media3 reads these, but seeks in FLV only with a keyframe index, knows few codecs in AVI, and reads
         * MPEG-2 program streams only: an MPEG-1 system stream (VCD, most `.mpg`) it takes for MP3.
         */
        val FFMPEG_FIRST_EXTENSIONS = setOf("avi", "divx", "flv", "mpg", "mpeg", "vob")

        /** Container extractors that drop a track they have no MIME type for; see [HoldingOutput]. */
        val TRACK_SKIPPING_EXTRACTORS = setOf("MatroskaExtractor", "Mp4Extractor", "FragmentedMp4Extractor")
    }
}
