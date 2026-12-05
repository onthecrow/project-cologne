package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.mvi.Reducer
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackStatus

internal class AudioPlayerReducer : Reducer<AudioPlayerState, AudioPlayerEvent> {
    override suspend fun reduce(state: AudioPlayerState, event: AudioPlayerEvent): AudioPlayerState = when (event) {
        is AudioPlayerEvent.OnPlaybackChange -> reducePlaybackChange(state, event)
        is AudioPlayerEvent.OnPlayPauseClick -> state.copy(isPlaying = event.play)
        is AudioPlayerEvent.OnSeek -> state.copy(seekPositionMs = event.positionMs, isSeekByHand = event.byHand)
        is AudioPlayerEvent.OnSeekFinish -> state.copy(seekPositionMs = null, positionMs = event.positionMs)
        is AudioPlayerEvent.OnDebugInfoChange -> state.copy(debugInfo = event.info)

        is AudioPlayerEvent.OnArtworkStyleChange -> state.copy(artworkStyle = event.style)
        is AudioPlayerEvent.OnArtworkStyleSelect -> state.copy(artworkStyle = event.style)
        is AudioPlayerEvent.OnOnlineCoverLookupChange -> state.copy(isOnlineCoverLookupEnabled = event.enabled)
        is AudioPlayerEvent.OnOnlineCoverLookupToggle -> state.copy(isOnlineCoverLookupEnabled = event.enabled)
        is AudioPlayerEvent.OnOnlineLyricsLookupChange -> state.copy(isOnlineLyricsLookupEnabled = event.enabled)
        is AudioPlayerEvent.OnOnlineLyricsLookupToggle -> state.copy(isOnlineLyricsLookupEnabled = event.enabled)
        is AudioPlayerEvent.OnLyricsLoad -> if (event.uri == state.uri) state.copy(lyricsVariants = event.variants) else state
        is AudioPlayerEvent.OnLyricsChoiceChange -> if (event.uri == state.uri) state.copy(chosenLyricsId = event.id) else state
        is AudioPlayerEvent.OnWaveformLoad -> if (event.uri == state.uri) state.copy(waveform = event.waveform) else state
        is AudioPlayerEvent.OnArtworkLoad ->
            if (event.uri == state.uri) state.copy(artwork = event.artwork, artworkColor = event.color) else state
        AudioPlayerEvent.OnLyricsModeEnter -> state.copy(isLyricsMode = true)
        AudioPlayerEvent.OnLyricsModeExit -> state.copy(isLyricsMode = false)
        AudioPlayerEvent.OnBackClick,
        AudioPlayerEvent.OnPreviousClick,
        AudioPlayerEvent.OnNextClick,
        AudioPlayerEvent.OnShuffleClick,
        AudioPlayerEvent.OnRepeatClick,
        AudioPlayerEvent.OnShareClick,
        AudioPlayerEvent.OnQueueClick,
        -> state
    }

    private fun reducePlaybackChange(state: AudioPlayerState, event: AudioPlayerEvent.OnPlaybackChange): AudioPlayerState {
        val playback = event.playback
        // A video took the player over, or it was stopped: the screen keeps what it showed.
        val media = playback.media
        if (media == null || media.kind != MediaKind.Audio) return state.copy(isPlaying = false, isBuffering = false)
        // The playlist went on to another track: it is shown, with none of the last one's details.
        val shown = if (media.uri == state.uri) {
            state
        } else {
            state.copy(
                uri = media.uri,
                artist = null,
                artwork = null,
                artworkColor = null,
                waveform = null,
                lyricsVariants = emptyList(),
                chosenLyricsId = null,
                seekPositionMs = null,
                isSeekByHand = false,
                trackDirection = event.direction,
            )
        }
        val hasFailed = playback.status == PlaybackStatus.Error
        return shown.copy(
            // The player renames it by its tags once it has read them.
            // The file's name until the tags are read: kept back.
            title = if (playback.isTagsRead) media.title else shown.title,
            artist = if (playback.isTagsRead) media.subtitle ?: shown.artist else shown.artist,
            isTitleKnown = playback.isTagsRead,
            isPlaying = playback.playWhenReady && !hasFailed && playback.status != PlaybackStatus.Ended,
            isBuffering = playback.status == PlaybackStatus.Buffering,
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            isSeekable = playback.isSeekable,
            isShuffled = playback.isShuffled,
            repeatMode = playback.repeatMode,
            hasNext = playback.hasNext,
            hasPrevious = playback.hasPrevious,
            playlistSource = playback.playlistSource,
            audioFormat = playback.audioFormat,
            hasFailed = hasFailed,
            errorMessage = playback.errorMessage,
        )
    }
}
