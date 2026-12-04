package com.onthecrow.projectcologne.audioplayer

import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.viewModelScope
import com.onthecrow.projectcologne.core.mvi.BaseViewModel
import com.onthecrow.projectcologne.core.designsystem.util.seedColor
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.core.playback.CoverArtSettings
import com.onthecrow.projectcologne.core.playback.PlayerAppearanceSettings
import com.onthecrow.projectcologne.core.playback.ScrubSound
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackController
import com.onthecrow.projectcologne.core.playback.PlaybackDiagnostics
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.WaveformLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class AudioPlayerViewModel(
    reducer: AudioPlayerReducer,
    private val playbackController: PlaybackController,
    private val navigator: Navigator,
    private val coverArtSettings: CoverArtSettings,
    private val appearanceSettings: PlayerAppearanceSettings,
    private val scrubSound: ScrubSound,
    private val waveformLoader: WaveformLoader,
    destination: AudioPlayerDestination,
    diagnostics: PlaybackDiagnostics?,
) : BaseViewModel<AudioPlayerEvent, AudioPlayerState, AudioPlayerReducer>(
    AudioPlayerState(uri = destination.uri, title = destination.title, artist = destination.artist),
    reducer,
) {

    init {
        bindEventHandlers()
        // Opened from the bar of what is playing: show it, don't start it over. One that failed gets another try.
        val current = playbackController.state.value
        if (current.media?.uri != destination.uri || current.status == PlaybackStatus.Error) {
            playbackController.play(
                PlaybackMedia(
                    uri = destination.uri,
                    title = destination.title,
                    kind = MediaKind.Audio,
                    subtitle = destination.artist,
                ),
            )
        }
        coverArtSettings.isOnlineLookupEnabled
            .onEach { onEvent(AudioPlayerEvent.OnOnlineCoverLookupChange(it)) }
            .launchIn(viewModelScope)
        appearanceSettings.artworkStyle
            .onEach { style ->
                onEvent(AudioPlayerEvent.OnArtworkStyleChange(style))
                // So the first drag sounds at once.
                if (style.scrubSound != null) scrubSound.prepare(destination.uri, playbackController.state.value.positionMs)
            }
            .launchIn(viewModelScope)
        // The player finds the cover; the screen themes the record by it.
        playbackController.state
            .map { playback -> playback.artwork?.takeIf { playback.media?.uri == destination.uri } }
            .distinctUntilChanged()
            .filterNotNull()
            .onEach { artwork ->
                val color = withContext(Dispatchers.Default) { artwork.seedColor() }
                onEvent(AudioPlayerEvent.OnArtworkLoad(artwork.asImageBitmap(), color))
            }
            .launchIn(viewModelScope)
        // Read from the file the first time, kept after that.
        viewModelScope.launch {
            waveformLoader.load(destination.uri)?.let { onEvent(AudioPlayerEvent.OnWaveformLoad(it)) }
        }
        playbackController.state
            .onEach { onEvent(AudioPlayerEvent.OnPlaybackChange(it)) }
            .launchIn(viewModelScope)
        diagnostics?.debugInfo
            ?.onEach { onEvent(AudioPlayerEvent.OnDebugInfoChange(it)) }
            ?.launchIn(viewModelScope)
    }

    private fun bindEventHandlers() {
        eventFlow.onEach { event ->
            when (event) {
                AudioPlayerEvent.OnBackClick -> navigator.navigateBack()
                is AudioPlayerEvent.OnPlayPauseClick ->
                    if (event.play) playbackController.resume() else playbackController.pause()
                AudioPlayerEvent.OnSeekBackClick -> seekBy(-SEEK_STEP_MS)
                AudioPlayerEvent.OnLyricsClick -> state.value.let { navigator.navigate(LyricsDestination(it.uri, it.title, it.artist)) }
                AudioPlayerEvent.OnSeekForwardClick -> seekBy(SEEK_STEP_MS)
                is AudioPlayerEvent.OnSeek -> scratch(event.positionMs, event.byHand)
                is AudioPlayerEvent.OnSeekFinish -> {
                    playbackController.seekTo(event.positionMs)
                    letGo()
                }
                is AudioPlayerEvent.OnArtworkStyleSelect -> appearanceSettings.setArtworkStyle(event.style)
                is AudioPlayerEvent.OnOnlineCoverLookupToggle -> coverArtSettings.setOnlineLookupEnabled(event.enabled)
                is AudioPlayerEvent.OnPlaybackChange,
                is AudioPlayerEvent.OnArtworkLoad,
                is AudioPlayerEvent.OnWaveformLoad,
                is AudioPlayerEvent.OnOnlineCoverLookupChange,
                is AudioPlayerEvent.OnArtworkStyleChange,
                is AudioPlayerEvent.OnDebugInfoChange,
                -> Unit
            }
        }.launchIn(viewModelScope)
    }

    /** Whether a drag sounds: the hand is on the record, which holds the music still. */
    private var isScratching = false

    /**
     * The record turned by hand to [positionMs]. With a style that sounds, the hand takes the record: the
     * music holds still, and the turning plays it at the hand's pace instead. The slider just seeks.
     */
    private fun scratch(positionMs: Long, byHand: Boolean) {
        if (!byHand) return
        if (isScratching) {
            scrubSound.moveTo(positionMs)
            return
        }
        val sound = state.value.artworkStyle.scrubSound ?: return
        if (playbackController.state.value.media?.uri != state.value.uri) return
        isScratching = true
        playbackController.setScrubbing(true)
        scrubSound.start(sound, positionMs)
    }

    private fun letGo() {
        if (!isScratching) return
        isScratching = false
        scrubSound.stop()
        playbackController.setScrubbing(false)
    }

    override fun onCleared() {
        letGo()
    }

    private fun seekBy(deltaMs: Long) {
        val playback = playbackController.state.value
        val target = playback.positionMs + deltaMs
        playbackController.seekTo(if (playback.durationMs > 0) target.coerceIn(0, playback.durationMs) else target)
    }

    companion object {
        const val SEEK_STEP_MS = 10_000L
    }
}
