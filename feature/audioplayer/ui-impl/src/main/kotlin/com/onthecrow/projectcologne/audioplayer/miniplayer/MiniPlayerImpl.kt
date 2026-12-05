package com.onthecrow.projectcologne.audioplayer.miniplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.onthecrow.projectcologne.audioplayer.ArtworkModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.projectcologne.audioplayer.MiniPlayer
import org.koin.compose.viewmodel.koinViewModel

/** The player made small, as other screens show it through [MiniPlayer]. */
internal class MiniPlayerImpl : MiniPlayer {
    @Composable
    override fun Content(modifier: Modifier) {
        val viewModel: MiniPlayerViewModel = koinViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        MiniPlayerContent(state, viewModel::onEvent, modifier)
    }
}

@Composable
internal fun MiniPlayerContent(state: MiniPlayerState, onEvent: (MiniPlayerEvent) -> Unit, modifier: Modifier = Modifier) {
    val nowPlaying = state.nowPlaying ?: return
    val seekPositionMs = state.seekPositionMs
    MiniPlayerView(
        artwork = ArtworkModel(
            style = state.artworkStyle,
            uri = nowPlaying.uri,
            title = nowPlaying.title,
            artist = nowPlaying.artist,
            artwork = state.artwork,
            color = state.artworkColor,
            positionMs = seekPositionMs ?: nowPlaying.positionMs,
            durationMs = nowPlaying.durationMs,
            isAdvancing = nowPlaying.isAdvancing && seekPositionMs == null,
            isPlaying = nowPlaying.isPlaying,
            isBuffering = nowPlaying.isBuffering,
            hasFailed = nowPlaying.hasFailed,
            isSeekable = nowPlaying.isSeekable,
            trackDirection = state.trackDirection,
        ),
        // Shown once the tags are read, not the file's name first.
        title = if (nowPlaying.isTitleKnown) nowPlaying.title else "",
        artist = if (nowPlaying.isTitleKnown) nowPlaying.artist.orEmpty() else "",
        isPlaying = nowPlaying.isPlaying,
        hasPrevious = nowPlaying.hasPrevious,
        hasNext = nowPlaying.hasNext,
        onClick = { onEvent(MiniPlayerEvent.OnClick) },
        onPlayPauseClick = { onEvent(MiniPlayerEvent.OnPlayPauseClick) },
        onPreviousClick = { onEvent(MiniPlayerEvent.OnPreviousClick) },
        onNextClick = { onEvent(MiniPlayerEvent.OnNextClick) },
        trackKey = nowPlaying.uri,
        levels = state.waveform?.levels,
        positionMs = seekPositionMs ?: nowPlaying.positionMs,
        durationMs = nowPlaying.durationMs,
        onSeek = { onEvent(MiniPlayerEvent.OnSeek(it)) },
        onSeekFinish = { onEvent(MiniPlayerEvent.OnSeekFinish(it)) },
        isAdvancing = nowPlaying.isAdvancing && seekPositionMs == null,
        isSeekable = nowPlaying.isSeekable,
        modifier = modifier,
    )
}
