package com.onthecrow.projectcologne.audioplayer.miniplayer

import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.audioplayer.AudioPlayerDestination
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.navigation.Navigator
import androidx.compose.ui.graphics.asImageBitmap
import com.onthecrow.projectcologne.core.designsystem.util.seedColor
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlayerAppearanceSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackState
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.WaveformLoader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

internal class MiniPlayerViewModel(
    reducer: MiniPlayerReducer,
    private val playbackController: PlaybackController,
    private val waveformLoader: WaveformLoader,
    private val navigator: Navigator,
    private val appearanceSettings: PlayerAppearanceSettings,
) : BaseViewModel<MiniPlayerEvent, MiniPlayerState, MiniPlayerReducer>(MiniPlayerState(), reducer) {

    init {
        bindEventHandlers()
        observePlayback()
    }

    private fun bindEventHandlers() {
        eventFlow.onEach { event ->
            when (event) {
                MiniPlayerEvent.OnClick -> state.value.nowPlaying?.let { nowPlaying ->
                    navigator.navigate(AudioPlayerDestination(nowPlaying.uri, nowPlaying.title, nowPlaying.artist))
                }
                MiniPlayerEvent.OnPlayPauseClick ->
                    if (state.value.nowPlaying?.isPlaying == true) playbackController.pause() else playbackController.resume()
                // The sleeves fly the way the track went, as in the player.
                MiniPlayerEvent.OnPreviousClick -> {
                    onEvent(MiniPlayerEvent.OnTrackDirectionChange(-1))
                    playbackController.skipToPrevious()
                }
                MiniPlayerEvent.OnNextClick -> {
                    onEvent(MiniPlayerEvent.OnTrackDirectionChange(1))
                    playbackController.skipToNext()
                }
                is MiniPlayerEvent.OnSeekFinish -> playbackController.seekTo(event.positionMs)
                else -> Unit
            }
        }.launchIn(viewModelScope)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observePlayback() {
        appearanceSettings.artworkStyle
            .onEach { onEvent(MiniPlayerEvent.OnArtworkStyleChange(it)) }
            .launchIn(viewModelScope)
        // The cover the player found, themed as the player themes it.
        playbackController.state
            .map { playback -> playback.media?.uri to playback.artwork }
            .distinctUntilChanged()
            .onEach { (uri, artwork) ->
                if (uri == null || artwork == null) return@onEach
                val color = withContext(Dispatchers.Default) { artwork.seedColor() }
                onEvent(MiniPlayerEvent.OnArtworkLoad(uri, artwork.asImageBitmap(), color))
            }
            .launchIn(viewModelScope)
        playbackController.state
            .map { it.toNowPlaying() }
            .distinctUntilChanged()
            .onEach { onEvent(MiniPlayerEvent.OnNowPlayingChange(it)) }
            .launchIn(viewModelScope)
        // The waveform of whatever audio plays: none while another one's is read.
        playbackController.state
            .map { playback -> playback.media?.takeIf { it.kind == MediaKind.Audio }?.uri }
            .distinctUntilChanged()
            .flatMapLatest { uri ->
                flow {
                    emit(null)
                    if (uri != null) emitAll(waveformLoader.load(uri))
                }
            }
            .onEach { onEvent(MiniPlayerEvent.OnWaveformChange(it)) }
            .launchIn(viewModelScope)
    }
}

internal fun PlaybackState.toNowPlaying(): NowPlaying? {
    val media = media?.takeIf { it.kind == MediaKind.Audio } ?: return null
    return NowPlaying(
        uri = media.uri,
        title = media.title,
        artist = media.subtitle,
        isPlaying = playWhenReady,
        isTitleKnown = isTagsRead,
        positionMs = positionMs,
        durationMs = durationMs,
        isSeekable = isSeekable,
        isAdvancing = playWhenReady && status == PlaybackStatus.Ready,
        isBuffering = status == PlaybackStatus.Buffering,
        hasFailed = status == PlaybackStatus.Error,
        // The player always has a previous: the start of the track.
        hasPrevious = true,
        hasNext = hasNext,
    )
}
