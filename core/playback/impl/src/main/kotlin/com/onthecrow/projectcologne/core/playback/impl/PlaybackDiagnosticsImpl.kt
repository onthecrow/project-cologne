package com.onthecrow.projectcologne.core.playback.impl

import android.media.MediaCodecList
import android.os.Build
import android.os.Debug
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import com.onthecrow.projectcologne.core.coroutines.DispatchersProvider
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegDecoderStats
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegLibrary
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo.Row
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo.Section
import com.onthecrow.projectcologne.core.playback.PlaybackDiagnostics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.util.Locale

/**
 * Reads the player on the main thread a few times a second and puts it into words. The events that the
 * player doesn't keep (the AudioTrack's setup, underruns, errors) are collected by [EventLog] from the
 * moment this object exists, so create it early: the debug module does at start.
 */
internal class PlaybackDiagnosticsImpl(
    private val playerHolder: PlayerHolder,
    dispatchersProvider: DispatchersProvider,
) : PlaybackDiagnostics {

    private val events = EventLog()
    private val hardwareDecoders = mutableMapOf<String, Boolean?>()

    init {
        playerHolder.addAnalyticsListener(events)
    }

    override val debugInfo: Flow<PlaybackDebugInfo> = flow {
        val fps = RateMeter()
        while (true) {
            emit(snapshot(fps))
            delay(REFRESH_INTERVAL_MS)
        }
    }.flowOn(dispatchersProvider.main)

    private fun snapshot(fps: RateMeter): PlaybackDebugInfo {
        if (!playerHolder.isPlayerCreated) {
            return PlaybackDebugInfo(listOf(Section("Player", listOf(Row("State", "not created yet")))))
        }
        val player = playerHolder.player
        return PlaybackDebugInfo(
            listOfNotNull(
                sourceSection(player),
                playbackSection(player),
                videoSection(player, fps),
                audioSection(player),
                tracksSection(player),
                errorsSection(player),
                memorySection(),
            ),
        )
    }

    private fun sourceSection(player: ExoPlayer): Section {
        val uri = player.currentMediaItem?.localConfiguration?.uri
        val extractor = playerHolder.selectedExtractor?.takeIf { it.uri == uri?.toString() }
        val gateOpen = playerHolder.gate.isOpen
        return Section(
            "Source",
            listOf(
                Row("File", uri?.lastPathSegment ?: "—"),
                Row("Scheme", uri?.scheme ?: "—"),
                Row("Container", extractor?.name ?: "not opened yet"),
                Row("Duration", if (player.duration == C.TIME_UNSET) "unknown" else formatTime(player.duration)),
                Row("Seekable", player.isCurrentMediaItemSeekable.toString()),
                Row(
                    "MediaCodec",
                    if (gateOpen) "tried first" else "off for this file: FFmpeg after a MediaCodec error",
                    isWarning = !gateOpen,
                ),
                Row(
                    "FFmpeg",
                    FfmpegLibrary.version?.let { "$it, loaded" } ?: "not in the app: run ffmpeg/build.sh",
                    isWarning = !FfmpegLibrary.isAvailable,
                ),
            ),
        )
    }

    private fun playbackSection(player: ExoPlayer): Section {
        val bufferedAheadMs = player.totalBufferedDuration
        return Section(
            "Playback",
            listOfNotNull(
                Row("State", "${stateName(player.playbackState)}, playWhenReady=${player.playWhenReady}"),
                Row("Position", "${formatTime(player.currentPosition)} / ${formatTime(player.duration)}"),
                Row("Buffered", "${formatTime(bufferedAheadMs)} ahead", isWarning = player.isPlaying && bufferedAheadMs < 500),
                Row("Speed", "${player.playbackParameters.speed}×"),
                events.startupMs?.let { Row("First frame", "$it ms after start") },
            ),
        )
    }

    private fun videoSection(player: ExoPlayer, fps: RateMeter): Section? {
        val format = player.videoFormat ?: return null
        val decoder = events.videoDecoder
        val isFfmpeg = decoder?.startsWith("ffmpeg") == true
        val counters = player.videoDecoderCounters?.also(DecoderCounters::ensureUpdated)
        val rows = mutableListOf(
            Row("Codec", describeCodec(format)),
            Row("Size", describeVideoSize(format)),
            Row("Frame rate", if (format.frameRate > 0) String.format(Locale.ROOT, "%.3f fps", format.frameRate) else "unknown"),
            Row("Bitrate", formatBitrate(format)),
            Row("Color", format.colorInfo?.toLogString() ?: "not signalled"),
            Row("Decoder", decoder?.let { "$it (${decoderKind(it)})" } ?: "none yet", isWarning = decoder == null),
        )
        if (format.rotationDegrees != 0) {
            rows += Row(
                "Rotation",
                "${format.rotationDegrees}° clockwise, " + if (isFfmpeg) "by the compositor (buffer transform)" else "by MediaCodec",
            )
        }
        if (isFfmpeg) {
            val pixelFormat = FfmpegDecoderStats.videoPixelFormat ?: "?"
            rows += Row("FFmpeg frames", "$pixelFormat → RGBA (swscale, CPU), ${FfmpegDecoderStats.videoThreads} threads")
            rows += Row(
                "FFmpeg time",
                "decode ${formatMicros(FfmpegDecoderStats.videoDecodeTimeUs)}, draw ${formatMicros(FfmpegDecoderStats.videoDrawTimeUs)} per frame",
                isWarning = format.frameRate > 0 &&
                    FfmpegDecoderStats.videoDrawTimeUs + FfmpegDecoderStats.videoDecodeTimeUs / FfmpegDecoderStats.videoThreads.coerceAtLeast(1) >
                    1_000_000 / format.frameRate,
            )
        }
        val outputSize = player.videoSize
        rows += Row(
            "Displayed",
            when {
                outputSize.width == 0 -> "no frame yet"
                outputSize.pixelWidthHeightRatio != 1f ->
                    String.format(Locale.ROOT, "%d×%d, PAR %.3f", outputSize.width, outputSize.height, outputSize.pixelWidthHeightRatio)
                else -> "${outputSize.width}×${outputSize.height}"
            },
        )
        if (counters != null) {
            val renderedFps = fps.update(counters.renderedOutputBufferCount)
            rows += Row(
                "Frames",
                "rendered ${counters.renderedOutputBufferCount} (${String.format(Locale.ROOT, "%.1f", renderedFps)} fps), " +
                    "skipped ${counters.skippedOutputBufferCount}",
            )
            rows += Row(
                "Dropped",
                "${counters.droppedBufferCount} (max ${counters.maxConsecutiveDroppedBufferCount} in a row, " +
                    "${counters.droppedToKeyframeCount} skips to a key frame)",
                isWarning = counters.droppedBufferCount > 0,
            )
            if (counters.videoFrameProcessingOffsetCount > 0) {
                val offsetUs = counters.totalVideoFrameProcessingOffsetUs / counters.videoFrameProcessingOffsetCount
                rows += Row("Frame timing", "${formatMicros(offsetUs)} early on average", isWarning = offsetUs < 0)
            }
            rows += Row("Decoder inits", counters.decoderInitCount.toString())
        }
        return Section("Video", rows)
    }

    private fun audioSection(player: ExoPlayer): Section? {
        val format = player.audioFormat ?: return null
        val decoder = events.audioDecoder
        val counters = player.audioDecoderCounters?.also(DecoderCounters::ensureUpdated)
        val rows = mutableListOf(
            Row("Codec", describeCodec(format)),
            Row("Format", describeAudioFormat(format)),
            Row("Bitrate", formatBitrate(format)),
            when {
                decoder != null -> Row("Decoder", "$decoder (${decoderKind(decoder)})")
                // PCM goes to AudioTrack as it is.
                format.sampleMimeType == MimeTypes.AUDIO_RAW -> Row("Decoder", "none needed, PCM")
                else -> Row("Decoder", "none yet", isWarning = true)
            },
        )
        if (decoder?.startsWith("ffmpeg") == true) {
            rows += Row(
                "FFmpeg",
                "${FfmpegDecoderStats.audioInputFormat ?: "?"} → s16, " +
                    "${formatMicros(FfmpegDecoderStats.audioDecodeTimeUs)} per packet",
            )
        }
        rows += Row("AudioTrack", events.audioTrackConfig?.let(::describeAudioTrack) ?: "not set up yet")
        rows += Row("Underruns", events.underruns.toString(), isWarning = events.underruns > 0)
        if (counters != null) {
            rows += Row("Buffers", "decoded ${counters.renderedOutputBufferCount}, skipped ${counters.skippedOutputBufferCount}")
        }
        rows += Row("Session", player.audioSessionId.toString())
        return Section("Audio", rows)
    }

    private fun tracksSection(player: ExoPlayer): Section? {
        val rows = player.currentTracks.groups.flatMap { group ->
            val type = when (group.type) {
                C.TRACK_TYPE_VIDEO -> "V"
                C.TRACK_TYPE_AUDIO -> "A"
                C.TRACK_TYPE_TEXT -> "T"
                else -> "?"
            }
            (0 until group.length).map { index ->
                val format = group.getTrackFormat(index)
                val support = group.getTrackSupport(index)
                val mark = if (group.isTrackSelected(index)) "▶" else " "
                val details = listOfNotNull(
                    describeCodec(format),
                    format.language?.takeUnless { it == C.LANGUAGE_UNDETERMINED },
                    if (format.width > 0) "${format.width}×${format.height}" else null,
                    if (format.channelCount > 0) "${format.channelCount} ch" else null,
                ).joinToString(", ")
                Row(
                    "$mark$type${format.id ?: index}",
                    if (support == C.FORMAT_HANDLED) details else "$details — ${formatSupportName(support)}",
                    isWarning = support != C.FORMAT_HANDLED,
                )
            }
        }
        return if (rows.isEmpty()) null else Section("Tracks", rows)
    }

    private fun errorsSection(player: ExoPlayer): Section? {
        val rows = listOfNotNull(
            player.playerError?.let { Row("Player", describeError(it), isWarning = true) },
            events.lastError?.let { Row("Last", it, isWarning = true) },
            if (events.codecErrors > 0) Row("Codec errors", events.codecErrors.toString(), isWarning = true) else null,
        )
        return if (rows.isEmpty()) null else Section("Errors", rows)
    }

    private fun memorySection(): Section {
        val runtime = Runtime.getRuntime()
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / MB
        return Section(
            "Memory",
            listOf(
                Row("Java heap", "$usedMb / ${runtime.maxMemory() / MB} MB"),
                Row("Native heap", "${Debug.getNativeHeapAllocatedSize() / MB} MB"),
            ),
        )
    }

    private fun decoderKind(name: String): String {
        if (name.startsWith("ffmpeg")) return "FFmpeg, software"
        return when (isHardware(name)) {
            true -> "MediaCodec, hardware"
            false -> "MediaCodec, software"
            null -> "MediaCodec"
        }
    }

    private fun isHardware(name: String): Boolean? = hardwareDecoders.getOrPut(name) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull { it.name == name }?.isHardwareAccelerated
        } else {
            !(name.startsWith("OMX.google.") || name.startsWith("c2.android."))
        }
    }

    /** What the player doesn't keep itself; main thread, like every AnalyticsListener call. */
    private class EventLog : AnalyticsListener {
        var videoDecoder: String? = null
        var audioDecoder: String? = null
        var audioTrackConfig: AudioSink.AudioTrackConfig? = null
        var underruns = 0
        var codecErrors = 0
        var lastError: String? = null
        var startupMs: Long? = null
        private var mediaStartMs = 0L

        override fun onMediaItemTransition(eventTime: AnalyticsListener.EventTime, mediaItem: MediaItem?, reason: Int) {
            videoDecoder = null
            audioDecoder = null
            underruns = 0
            codecErrors = 0
            lastError = null
            startupMs = null
            mediaStartMs = SystemClock.elapsedRealtime()
        }

        override fun onRenderedFirstFrame(eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) {
            if (startupMs == null && mediaStartMs > 0) startupMs = SystemClock.elapsedRealtime() - mediaStartMs
        }

        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            videoDecoder = decoderName
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            audioDecoder = decoderName
        }

        override fun onAudioTrackInitialized(eventTime: AnalyticsListener.EventTime, audioTrackConfig: AudioSink.AudioTrackConfig) {
            this.audioTrackConfig = audioTrackConfig
        }

        override fun onAudioUnderrun(
            eventTime: AnalyticsListener.EventTime,
            bufferSize: Int,
            bufferSizeMs: Long,
            elapsedSinceLastFeedMs: Long,
        ) {
            underruns++
        }

        override fun onVideoCodecError(eventTime: AnalyticsListener.EventTime, videoCodecError: Exception) {
            codecErrors++
            lastError = "video codec: ${videoCodecError.message ?: videoCodecError.javaClass.simpleName}"
        }

        override fun onAudioCodecError(eventTime: AnalyticsListener.EventTime, audioCodecError: Exception) {
            codecErrors++
            lastError = "audio codec: ${audioCodecError.message ?: audioCodecError.javaClass.simpleName}"
        }

        override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
            lastError = "audio sink: ${audioSinkError.message ?: audioSinkError.javaClass.simpleName}"
        }

        override fun onPlayerError(eventTime: AnalyticsListener.EventTime, error: PlaybackException) {
            // Kept after a fallback to FFmpeg, when the player itself has no error any more.
            lastError = describeError(error)
        }
    }

    /** Frames per second between two snapshots. */
    private class RateMeter {
        private var lastCount = -1
        private var lastTimeMs = 0L
        private var rate = 0.0

        fun update(count: Int): Double {
            val now = SystemClock.elapsedRealtime()
            if (lastCount in 0..count && now > lastTimeMs) rate = (count - lastCount) * 1000.0 / (now - lastTimeMs)
            lastCount = count
            lastTimeMs = now
            return rate
        }
    }

    private companion object {
        const val REFRESH_INTERVAL_MS = 500L
        const val MB = 1024 * 1024

        fun describeError(error: PlaybackException): String =
            "${error.errorCodeName}: ${error.cause?.message ?: error.message}"

        fun describeCodec(format: Format): String {
            val mimeType = format.sampleMimeType ?: "?"
            val codecs = format.codecs
            return if (codecs.isNullOrEmpty()) mimeType else "$mimeType ($codecs)"
        }

        fun describeVideoSize(format: Format): String = buildString {
            append("${format.width}×${format.height}")
            if (format.pixelWidthHeightRatio != 1f) append(String.format(Locale.ROOT, ", PAR %.3f", format.pixelWidthHeightRatio))
            if (format.rotationDegrees != 0) append(", rotated ${format.rotationDegrees}°")
        }

        fun describeAudioFormat(format: Format): String = listOfNotNull(
            if (format.sampleRate != Format.NO_VALUE) "${format.sampleRate} Hz" else null,
            if (format.channelCount != Format.NO_VALUE) "${format.channelCount} ch" else null,
            if (format.pcmEncoding != Format.NO_VALUE) Util.getEncodingString(format.pcmEncoding) else null,
            format.language?.takeUnless { it == C.LANGUAGE_UNDETERMINED },
        ).joinToString(", ").ifEmpty { "unknown" }

        fun describeAudioTrack(config: AudioSink.AudioTrackConfig): String {
            val channels = Integer.bitCount(config.channelConfig)
            val buffer = if (Util.isEncodingLinearPcm(config.encoding) && channels > 0) {
                val frameSize = Util.getPcmFrameSize(config.encoding, channels)
                "${config.bufferSize.toLong() * 1000 / (frameSize.toLong() * config.sampleRate)} ms buffer"
            } else {
                "${config.bufferSize / 1024} KB buffer"
            }
            return listOfNotNull(
                Util.getEncodingString(config.encoding),
                "${config.sampleRate} Hz",
                "$channels ch",
                buffer,
                if (config.offload) "offload" else null,
                if (config.tunneling) "tunneling" else null,
            ).joinToString(", ")
        }

        fun formatBitrate(format: Format): String {
            val bitrate = listOf(format.averageBitrate, format.bitrate, format.peakBitrate).firstOrNull { it > 0 }
                ?: return "unknown"
            return if (bitrate >= 1_000_000) {
                String.format(Locale.ROOT, "%.2f Mbps", bitrate / 1_000_000.0)
            } else {
                "${bitrate / 1000} kbps"
            }
        }

        fun formatMicros(micros: Long): String = String.format(Locale.ROOT, "%.2f ms", micros / 1000.0)

        fun formatTime(millis: Long): String {
            if (millis == C.TIME_UNSET) return "?"
            val total = millis.coerceAtLeast(0)
            return String.format(Locale.ROOT, "%d:%02d.%03d", total / 60_000, total / 1000 % 60, total % 1000)
        }

        fun stateName(state: Int): String = when (state) {
            Player.STATE_IDLE -> "IDLE"
            Player.STATE_BUFFERING -> "BUFFERING"
            Player.STATE_READY -> "READY"
            Player.STATE_ENDED -> "ENDED"
            else -> state.toString()
        }

        fun formatSupportName(support: Int): String = when (support) {
            C.FORMAT_HANDLED -> "handled"
            C.FORMAT_EXCEEDS_CAPABILITIES -> "exceeds capabilities"
            C.FORMAT_UNSUPPORTED_DRM -> "DRM unsupported"
            C.FORMAT_UNSUPPORTED_SUBTYPE -> "no decoder"
            C.FORMAT_UNSUPPORTED_TYPE -> "no renderer"
            else -> support.toString()
        }
    }
}
