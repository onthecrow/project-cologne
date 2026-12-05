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
import com.onthecrow.projectcologne.core.playback.LyricsLoader
import com.onthecrow.projectcologne.core.playback.LyricsSettings
import com.onthecrow.projectcologne.audioplayer.lyrics.loadLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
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
    private val lyricsLoader: LyricsLoader,
    private val lyricsSettings: LyricsSettings,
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
        lyricsSettings.isOnlineLookupEnabled
            .onEach { onEvent(AudioPlayerEvent.OnOnlineLyricsLookupChange(it)) }
            .launchIn(viewModelScope)
        appearanceSettings.artworkStyle
            .onEach { style ->
                onEvent(AudioPlayerEvent.OnArtworkStyleChange(style))
                // So the first drag sounds at once.
                if (style.scrubSound != null) scrubSound.prepare(state.value.uri, playbackController.state.value.positionMs)
            }
            .launchIn(viewModelScope)
        // The player finds the cover; the screen themes the record by it.
        playbackController.state
            .map { playback -> playback.media?.uri to playback.artwork }
            .distinctUntilChanged()
            .onEach { (uri, artwork) ->
                if (uri == null || artwork == null) return@onEach
                val color = withContext(Dispatchers.Default) { artwork.seedColor() }
                onEvent(AudioPlayerEvent.OnArtworkLoad(uri, artwork.asImageBitmap(), color))
            }
            .launchIn(viewModelScope)
        // Each track shown, the one opened and those after it: its waveform, read from the file the first
        // time and kept after that, and its audio ready to scratch.
        viewModelScope.launch {
            state.map { it.uri }.distinctUntilChanged().collectLatest { uri ->
                if (state.value.artworkStyle.scrubSound != null) scrubSound.prepare(uri, 0)
                launch { waveformLoader.load(uri).collect { onEvent(AudioPlayerEvent.OnWaveformLoad(uri, it)) } }
                // Its text, for the line over the title: kept offline once found, as on the lyrics screen.
                launch { onEvent(AudioPlayerEvent.OnLyricsLoad(uri, loadLyrics(uri, playbackController, lyricsLoader).variants)) }
                lyricsSettings.chosenLyrics(uri).collect { onEvent(AudioPlayerEvent.OnLyricsChoiceChange(uri, it)) }
            }
        }
        playbackController.state
            .onEach { onEvent(AudioPlayerEvent.OnPlaybackChange(it, trackDirection())) }
            .launchIn(viewModelScope)
        diagnostics?.debugInfo
            ?.onEach { onEvent(AudioPlayerEvent.OnDebugInfoChange(it)) }
            ?.launchIn(viewModelScope)
    }

    private fun bindEventHandlers() {
        eventFlow.onEach { event ->
            when (event) {
                // Back from the lyrics first, as the system's back does; then out of the player.
                AudioPlayerEvent.OnBackClick ->
                    if (state.value.isLyricsMode) onEvent(AudioPlayerEvent.OnLyricsModeExit) else navigator.navigateBack()
                is AudioPlayerEvent.OnPlayPauseClick ->
                    if (event.play) playbackController.resume() else playbackController.pause()
                AudioPlayerEvent.OnPreviousClick -> {
                    skippedBackAt = System.currentTimeMillis()
                    playbackController.skipToPrevious()
                }
                AudioPlayerEvent.OnNextClick -> {
                    skippedBackAt = 0
                    playbackController.skipToNext()
                }
                AudioPlayerEvent.OnShuffleClick -> playbackController.setShuffled(!state.value.isShuffled)
                AudioPlayerEvent.OnRepeatClick -> playbackController.setRepeatMode(state.value.repeatMode.next())
                // Not yet: the buttons are there, what they do comes later.
                AudioPlayerEvent.OnShareClick, AudioPlayerEvent.OnQueueClick -> Unit
                AudioPlayerEvent.OnLyricsModeEnter, AudioPlayerEvent.OnLyricsModeExit -> Unit
                is AudioPlayerEvent.OnSeek -> scratch(event.positionMs, event.byHand)
                is AudioPlayerEvent.OnSeekFinish -> {
                    playbackController.seekTo(event.positionMs)
                    letGo()
                }
                is AudioPlayerEvent.OnArtworkStyleSelect -> appearanceSettings.setArtworkStyle(event.style)
                is AudioPlayerEvent.OnOnlineCoverLookupToggle -> coverArtSettings.setOnlineLookupEnabled(event.enabled)
                is AudioPlayerEvent.OnOnlineLyricsLookupToggle -> lyricsSettings.setOnlineLookupEnabled(event.enabled)
                is AudioPlayerEvent.OnPlaybackChange,
                is AudioPlayerEvent.OnArtworkLoad,
                is AudioPlayerEvent.OnWaveformLoad,
                is AudioPlayerEvent.OnLyricsLoad,
                is AudioPlayerEvent.OnLyricsChoiceChange,
                is AudioPlayerEvent.OnOnlineCoverLookupChange,
                is AudioPlayerEvent.OnOnlineLyricsLookupChange,
                is AudioPlayerEvent.OnArtworkStyleChange,
                is AudioPlayerEvent.OnDebugInfoChange,
                -> Unit
            }
        }.launchIn(viewModelScope)
    }

    /** When "previous" was last tapped. */
    private var skippedBackAt = 0L

    /**
     * Which way a change of track goes: back, just after "previous" was tapped; else on, as the next
     * tapped or the track over. "Previous" late in a track only starts it over, so it counts for a moment.
     */
    private fun trackDirection(): Int = if (System.currentTimeMillis() - skippedBackAt < SKIP_BACK_WINDOW_MS) -1 else 1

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

    private companion object {
        const val SKIP_BACK_WINDOW_MS = 1_500L
    }
}
