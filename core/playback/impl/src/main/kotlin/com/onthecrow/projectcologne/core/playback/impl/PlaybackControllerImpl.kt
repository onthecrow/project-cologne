package com.onthecrow.projectcologne.core.playback.impl

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.onthecrow.projectcologne.core.coroutines.ApplicationScopeProvider
import com.onthecrow.projectcologne.core.coroutines.DispatchersProvider
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegLibrary
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegPcmReader
import com.onthecrow.projectcologne.core.playback.CoverArtLoader
import com.onthecrow.projectcologne.core.playback.CoverArtSettings
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.MediaRange
import com.onthecrow.projectcologne.core.playback.MediaTagsReader
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackState
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.PlaylistSource
import com.onthecrow.projectcologne.core.playback.RepeatMode
import com.onthecrow.projectcologne.core.playback.VideoSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.plus
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import java.io.ByteArrayOutputStream
import java.io.IOException
import androidx.media3.common.VideoSize as PlayerVideoSize

internal class PlaybackControllerImpl(
    private val context: Context,
    private val playerHolder: PlayerHolder,
    private val applicationScopeProvider: ApplicationScopeProvider,
    private val dispatchersProvider: DispatchersProvider,
    private val tagsReader: MediaTagsReader,
    private val coverArtLoader: CoverArtLoader,
    private val coverArtSettings: CoverArtSettings,
) : PlaybackController {

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val player by lazy { playerHolder.player.also(::attach) }
    private var positionJob: Job? = null
    private var detailsJob: Job? = null

    init {
        // Online lookup turned on: a track playing without a cover may have one now.
        coverArtSettings.isOnlineLookupEnabled
            .onEach { enabled ->
                val state = _state.value
                // Turned on: the cover online may take the place of the file's own, or of none.
                if (enabled && detailsJob?.isActive != true) state.media?.takeIf { it.kind == MediaKind.Audio }?.let(::loadDetails)
            }
            .launchIn(applicationScopeProvider.applicationScope + dispatchersProvider.main)
    }

    /** The binding that keeps [PlaybackService] alive while audio is the current media. */
    private var serviceBinding: ListenableFuture<MediaController>? = null

    /** What is playing, in the order given; the player's items are these, index for index. */
    private var playlist: List<PlaybackMedia> = emptyList()

    /** Kept from one playlist to the next, and set on the player with each. */
    private var isShuffled = false
    private var repeatMode = RepeatMode.Off

    override fun play(playlist: List<PlaybackMedia>, startIndex: Int, startPositionMs: Long, source: PlaylistSource?) {
        require(playlist.isNotEmpty()) { "Nothing to play" }
        val index = startIndex.coerceIn(playlist.indices)
        val media = playlist[index]
        this.playlist = playlist
        playerHolder.gate.isOpen = true
        _state.value = PlaybackState(
            media = media,
            status = PlaybackStatus.Buffering,
            playWhenReady = true,
            isShuffled = isShuffled,
            repeatMode = repeatMode,
            isTagsRead = media.kind != MediaKind.Audio,
            playlistSource = source,
        )
        if (media.kind == MediaKind.Audio) bindService() else unbindService()

        player.shuffleModeEnabled = isShuffled
        player.repeatMode = repeatMode.toPlayer()
        player.setMediaItems(playlist.map(::itemOf), index, startPositionMs)
        player.prepare()
        player.playWhenReady = true
        startPositionUpdates()
        updatePlaylist()
        detailsJob?.cancel()
        if (media.kind == MediaKind.Audio) loadDetails(media)
    }

    /** A track of an album image plays its stretch of the file. */
    private fun itemOf(media: PlaybackMedia): MediaItem = MediaItem.Builder()
        .setMediaId(media.uri)
        .apply {
            val range = MediaRange.parse(media.uri)
            if (range == null) {
                setUri(media.uri)
            } else {
                setUri(range.fileUri)
                setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(range.startMs)
                        .setEndPositionMs(range.endMs ?: C.TIME_END_OF_SOURCE)
                        .build(),
                )
            }
        }
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(media.title)
                .setArtist(media.subtitle)
                .build(),
        )
        .build()

    override fun skipToNext() {
        if (_state.value.media != null && player.hasNextMediaItem()) player.seekToNext()
    }

    override fun skipToPrevious() {
        if (_state.value.media != null) player.seekToPrevious()
    }

    override fun setShuffled(shuffled: Boolean) {
        isShuffled = shuffled
        if (_state.value.media != null) player.shuffleModeEnabled = shuffled
        _state.update { it.copy(isShuffled = shuffled) }
        if (_state.value.media != null) updatePlaylist()
    }

    override fun setRepeatMode(mode: RepeatMode) {
        repeatMode = mode
        if (_state.value.media != null) player.repeatMode = mode.toPlayer()
        _state.update { it.copy(repeatMode = mode) }
        if (_state.value.media != null) updatePlaylist()
    }

    /** Where the playlist stands: the player knows, with its order and its repeat mode. */
    private fun updatePlaylist() {
        _state.update {
            if (it.media == null) {
                it
            } else {
                it.copy(
                    playlistSize = player.mediaItemCount,
                    playlistIndex = player.currentMediaItemIndex,
                    hasNext = player.hasNextMediaItem(),
                    hasPrevious = player.hasPreviousMediaItem(),
                )
            }
        }
    }

    /**
     * The player went on to another track of the playlist, by itself or told to: it is the media now, with
     * none of the last one's details; its own are read.
     */
    private fun onTrackChange() {
        val media = playlist.getOrNull(player.currentMediaItemIndex) ?: return
        updatePlaylist()
        if (_state.value.media?.uri == media.uri) return
        // A file the device's decoders failed on doesn't keep the next one from them.
        playerHolder.gate.isOpen = true
        _state.update {
            it.copy(
                media = media,
                positionMs = 0,
                durationMs = 0,
                bufferedPositionMs = 0,
                errorMessage = null,
                artwork = null,
                isTagsRead = media.kind != MediaKind.Audio,
                audioFormat = null,
            )
        }
        updatePosition()
        detailsJob?.cancel()
        if (media.kind == MediaKind.Audio) loadDetails(media)
    }

    /**
     * The title and artist from the tags in place of the file's name, and the cover, for the screens, the
     * notification and the media session, whether or not a screen is open. Playback goes on undisturbed.
     */
    private fun loadDetails(media: PlaybackMedia) {
        detailsJob = applicationScopeProvider.applicationScope.launch(dispatchersProvider.main) {
            val tags = tagsReader.read(media.uri)
            if (_state.value.media?.uri != media.uri) return@launch
            // Final either way: none to be had is an answer too.
            if (tags == null) _state.update { it.copy(isTagsRead = true) }
            tags?.let { tags ->
                val title = tags.title ?: media.title
                val artist = tags.artist ?: media.subtitle
                _state.update { it.copy(media = it.media?.copy(title = title, subtitle = artist), isTagsRead = true) }
                // The player fills in from the file what the item leaves null: empty, not null, clears it.
                updateMetadata { setTitle(title).setArtist(artist).setAlbumTitle(tags.album ?: "") }
            }
            // The file's own cover at once, the one found online in its place when it comes: one cover for
            // all, the screens and the notification alike.
            coverArtLoader.load(media.uri, ARTWORK_SIZE_PX).collect { artwork ->
                val jpeg = withContext(dispatchersProvider.default) {
                    ByteArrayOutputStream().also { artwork.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }.toByteArray()
                }
                if (_state.value.media?.uri != media.uri) return@collect
                _state.update { it.copy(artwork = artwork) }
                updateMetadata { setArtworkData(jpeg, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
            }
        }
    }

    /**
     * A stream that doesn't say its bitrate (lossless ones, mostly): the average over the file, its size
     * over its length, once the length is known.
     */
    private fun fillAverageBitrate(media: PlaybackMedia) {
        applicationScopeProvider.applicationScope.launch(dispatchersProvider.main) {
            val durationMs = withTimeoutOrNull(BITRATE_WAIT_MS) {
                _state.first { it.media?.uri != media.uri || it.durationMs > 0 }
            }?.takeIf { it.media?.uri == media.uri }?.durationMs ?: return@launch
            // A track of an album image: the image's size over the image's length.
            val (bytes, fileDurationMs) = withContext(dispatchersProvider.io) {
                val fileUri = MediaRange.fileUriOf(media.uri)
                fileSize(fileUri) to if (fileUri == media.uri) durationMs else FfmpegPcmReader.durationMs(context, Uri.parse(fileUri))
            }
            if (bytes == null || fileDurationMs == null || fileDurationMs <= 0) return@launch
            val bitrate = (bytes * 8 * 1000 / fileDurationMs).toInt()
            _state.update { state ->
                val format = state.audioFormat
                if (state.media?.uri != media.uri || format == null || format.bitrate != null) state
                else state.copy(audioFormat = format.copy(bitrate = bitrate))
            }
        }
    }

    private fun fileSize(uri: String): Long? = try {
        context.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { it.length.takeIf { length -> length > 0 } }
    } catch (error: IOException) {
        Log.w(TAG, "No size for $uri", error)
        null
    } catch (error: RuntimeException) {
        // Gone, or no longer allowed.
        Log.w(TAG, "No size for $uri", error)
        null
    }

    /** Same address, new metadata: the player swaps it in without reloading. */
    private fun updateMetadata(change: MediaMetadata.Builder.() -> MediaMetadata.Builder) {
        val item = player.currentMediaItem ?: return
        val metadata = item.mediaMetadata.buildUpon().change().build()
        player.replaceMediaItem(player.currentMediaItemIndex, item.buildUpon().setMediaMetadata(metadata).build())
    }

    override fun resume() {
        if (_state.value.media == null) return
        when (player.playbackState) {
            Player.STATE_ENDED -> player.seekTo(0)
            // After an error: another try from where it stopped.
            Player.STATE_IDLE -> player.prepare()
            else -> Unit
        }
        player.play()
    }

    override fun pause() {
        if (_state.value.media != null) player.pause()
    }

    override fun seekTo(positionMs: Long) {
        if (_state.value.media == null) return
        player.seekTo(positionMs.coerceAtLeast(0))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0)) }
    }

    override fun setScrubbing(enabled: Boolean) {
        if (_state.value.media == null && enabled) return
        player.isScrubbingModeEnabled = enabled
    }

    override fun stop() {
        if (_state.value.media == null) return
        positionJob?.cancel()
        detailsJob?.cancel()
        player.isScrubbingModeEnabled = false
        player.stop()
        player.clearMediaItems()
        playlist = emptyList()
        unbindService()
        _state.value = PlaybackState(isShuffled = isShuffled, repeatMode = repeatMode)
    }

    override fun setVideoSurface(surface: Surface?) {
        // Without a media there is no player to detach from; don't create one for it.
        if (surface == null && _state.value.media == null) return
        player.setVideoSurface(surface)
    }

    private fun attach(player: Player) {
        player.addListener(PlayerListener())
        playerHolder.player.addAnalyticsListener(DecoderListener())
    }

    private fun bindService() {
        if (serviceBinding != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        serviceBinding = MediaController.Builder(context, token).buildAsync()
    }

    private fun unbindService() {
        serviceBinding?.let(MediaController::releaseFuture)
        serviceBinding = null
    }

    private fun startPositionUpdates() {
        positionJob?.cancel()
        positionJob = applicationScopeProvider.applicationScope.launch(dispatchersProvider.main) {
            while (isActive) {
                updatePosition()
                delay(POSITION_UPDATE_INTERVAL_MS)
            }
        }
    }

    private fun updatePosition() {
        _state.update {
            it.copy(
                positionMs = player.currentPosition.coerceAtLeast(0),
                bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0),
                durationMs = player.duration.takeIf { duration -> duration != C.TIME_UNSET } ?: 0,
                isSeekable = player.isCurrentMediaItemSeekable,
            )
        }
    }

    /**
     * A MediaCodec decoder that failed on a format it claimed: play the same file again from the same
     * place with the FFmpeg decoders. Returns false when there is nothing left to fall back to.
     */
    private fun retryWithSoftwareDecoders(error: PlaybackException): Boolean {
        if (error.errorCode !in DECODER_ERRORS || !playerHolder.gate.isOpen || !FfmpegLibrary.isAvailable) return false
        Log.w(TAG, "Hardware decoding failed (${error.errorCodeName}), switching to FFmpeg", error)
        playerHolder.gate.isOpen = false
        player.prepare()
        return true
    }

    private inner class PlayerListener : Player.Listener {

        override fun onPlaybackStateChanged(playbackState: Int) {
            val status = when (playbackState) {
                Player.STATE_BUFFERING -> PlaybackStatus.Buffering
                Player.STATE_READY -> PlaybackStatus.Ready
                Player.STATE_ENDED -> PlaybackStatus.Ended
                // Idle with a media means an error; onPlayerError sets that status.
                else -> return
            }
            _state.update { if (it.media == null) it else it.copy(status = status, errorMessage = null) }
            updatePosition()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            _state.update { it.copy(playWhenReady = playWhenReady) }
        }

        override fun onVideoSizeChanged(videoSize: PlayerVideoSize) {
            if (videoSize.width == 0 || videoSize.height == 0) return
            _state.update {
                it.copy(videoSize = VideoSize(videoSize.width, videoSize.height, videoSize.pixelWidthHeightRatio))
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            // What the audio playing is, for the screens.
            val audio = tracks.groups
                .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
                ?.let { group -> (0 until group.length).firstOrNull(group::isTrackSelected)?.let(group::getTrackFormat) }
            val info = audio?.let(AudioFormats::infoOf)
            _state.update { it.copy(audioFormat = info) }
            if (info != null && info.bitrate == null) _state.value.media?.let(::fillAverageBitrate)

            // A track with no decoder at all is left out silently by the player: say so.
            val unsupported = tracks.groups
                .filter { it.type == C.TRACK_TYPE_VIDEO || it.type == C.TRACK_TYPE_AUDIO }
                .filter { group -> (0 until group.length).none(group::isTrackSupported) }
                .mapNotNull { group -> group.getTrackFormat(0).describeCodec() }
            if (unsupported.isNotEmpty()) {
                Log.w(TAG, "No decoder for: $unsupported")
                _state.update { it.copy(errorMessage = "No decoder for ${unsupported.joinToString()}") }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // Not a track of its own: the playlist set, or a track's details swapped in.
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) onTrackChange()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) = updatePlaylist()

        // Also when changed from the notification or a headset.
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            isShuffled = shuffleModeEnabled
            _state.update { it.copy(isShuffled = shuffleModeEnabled) }
            updatePlaylist()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mode = repeatModeOf(repeatMode)
            this@PlaybackControllerImpl.repeatMode = mode
            _state.update { it.copy(repeatMode = mode) }
            updatePlaylist()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) = updatePosition()

        override fun onPlayerError(error: PlaybackException) {
            if (retryWithSoftwareDecoders(error)) return
            Log.e(TAG, "Playback failed", error)
            _state.update {
                it.copy(
                    status = PlaybackStatus.Error,
                    errorMessage = error.cause?.message ?: error.message ?: error.errorCodeName,
                )
            }
        }
    }

    private inner class DecoderListener : AnalyticsListener {

        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            _state.update { it.copy(videoDecoder = decoderName) }
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            _state.update { it.copy(audioDecoder = decoderName) }
        }
    }

    private fun Format.describeCodec(): String? = codecs ?: sampleMimeType

    private fun RepeatMode.toPlayer(): Int = when (this) {
        RepeatMode.Off -> Player.REPEAT_MODE_OFF
        RepeatMode.All -> Player.REPEAT_MODE_ALL
        RepeatMode.One -> Player.REPEAT_MODE_ONE
    }

    private fun repeatModeOf(mode: Int): RepeatMode = when (mode) {
        Player.REPEAT_MODE_ALL -> RepeatMode.All
        Player.REPEAT_MODE_ONE -> RepeatMode.One
        else -> RepeatMode.Off
    }

    private companion object {

        const val TAG = "PlaybackController"
        const val POSITION_UPDATE_INTERVAL_MS = 250L
        const val BITRATE_WAIT_MS = 10_000L

        /** Enough for the record's label on a tablet; the notification scales it down. */
        const val ARTWORK_SIZE_PX = 768
        const val JPEG_QUALITY = 90

        val DECODER_ERRORS = setOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        )
    }
}
