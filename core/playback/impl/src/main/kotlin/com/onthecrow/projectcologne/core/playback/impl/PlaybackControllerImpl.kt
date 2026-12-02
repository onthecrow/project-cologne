package com.onthecrow.projectcologne.core.playback.impl

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.onthecrow.projectcologne.core.coroutines.ApplicationScopeProvider
import com.onthecrow.projectcologne.core.coroutines.DispatchersProvider
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegLibrary
import com.onthecrow.projectcologne.core.playback.CoverArtLoader
import com.onthecrow.projectcologne.core.playback.CoverArtSettings
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.MediaTagsReader
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackState
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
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
import java.io.ByteArrayOutputStream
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
                if (enabled && state.artwork == null && detailsJob?.isActive != true) state.media?.let(::loadDetails)
            }
            .launchIn(applicationScopeProvider.applicationScope + dispatchersProvider.main)
    }

    /** The binding that keeps [PlaybackService] alive while audio is the current media. */
    private var serviceBinding: ListenableFuture<MediaController>? = null

    override fun play(media: PlaybackMedia, startPositionMs: Long) {
        playerHolder.gate.isOpen = true
        _state.value = PlaybackState(media = media, status = PlaybackStatus.Buffering, playWhenReady = true)
        if (media.kind == MediaKind.Audio) bindService() else unbindService()

        val item = MediaItem.Builder()
            .setUri(media.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(media.title)
                    .setArtist(media.subtitle)
                    .build(),
            )
            .build()
        player.setMediaItem(item, startPositionMs)
        player.prepare()
        player.playWhenReady = true
        startPositionUpdates()
        detailsJob?.cancel()
        if (media.kind == MediaKind.Audio) loadDetails(media)
    }

    /**
     * The title and artist from the tags in place of the file's name, and the cover, for the screens, the
     * notification and the media session, whether or not a screen is open. Playback goes on undisturbed.
     */
    private fun loadDetails(media: PlaybackMedia) {
        detailsJob = applicationScopeProvider.applicationScope.launch(dispatchersProvider.main) {
            tagsReader.read(media.uri)?.let { tags ->
                if (_state.value.media?.uri != media.uri) return@launch
                val title = tags.title ?: media.title
                val artist = tags.artist ?: media.subtitle
                _state.update { it.copy(media = it.media?.copy(title = title, subtitle = artist)) }
                // The player fills in from the file what the item leaves null: empty, not null, clears it.
                updateMetadata { setTitle(title).setArtist(artist).setAlbumTitle(tags.album ?: "") }
            }
            val artwork = coverArtLoader.load(media.uri, ARTWORK_SIZE_PX) ?: return@launch
            val jpeg = withContext(dispatchersProvider.default) {
                ByteArrayOutputStream().also { artwork.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }.toByteArray()
            }
            if (_state.value.media?.uri != media.uri) return@launch
            _state.update { it.copy(artwork = artwork) }
            updateMetadata { setArtworkData(jpeg, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
        }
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
        unbindService()
        _state.value = PlaybackState()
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

    private companion object {

        const val TAG = "PlaybackController"
        const val POSITION_UPDATE_INTERVAL_MS = 250L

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
