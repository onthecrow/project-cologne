package com.onthecrow.projectcologne.audioplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.audioplayer.ui.R
import com.onthecrow.projectcologne.core.designsystem.component.PlaybackControlsView
import com.onthecrow.projectcologne.core.designsystem.component.PlaybackSeekBarView
import com.onthecrow.projectcologne.core.designsystem.component.VinylRecordView
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.playback.debug.PlaybackDebugOverlay
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioPlayerScreen(
    state: AudioPlayerState,
    modifier: Modifier = Modifier,
    onEvent: (AudioPlayerEvent) -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = { onEvent(AudioPlayerEvent.OnBackClick) }) {
                        Icon(
                            painter = painterResource(DesignR.drawable.ic_arrow_back),
                            contentDescription = stringResource(DesignR.string.designsystem_back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onEvent(AudioPlayerEvent.OnLyricsClick) }) {
                        Icon(
                            painter = painterResource(DesignR.drawable.ic_lyrics),
                            contentDescription = stringResource(R.string.audioplayer_lyrics),
                        )
                    }
                    var isMenuOpen by remember { mutableStateOf(false) }
                    IconButton(onClick = { isMenuOpen = true }) {
                        Icon(
                            painter = painterResource(DesignR.drawable.ic_more_vert),
                            contentDescription = stringResource(R.string.audioplayer_more),
                        )
                    }
                    DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.audioplayer_online_covers)) },
                            trailingIcon = { Checkbox(checked = state.isOnlineCoverLookupEnabled, onCheckedChange = null) },
                            onClick = { onEvent(AudioPlayerEvent.OnOnlineCoverLookupToggle(!state.isOnlineCoverLookupEnabled)) },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                VinylRecordView(
                    isSpinning = state.isAdvancing,
                    artwork = state.artwork,
                    labelText = listOfNotNull(state.artist, state.title).joinToString(" • "),
                    seed = state.uri.hashCode(),
                    color = state.artworkColor ?: MaterialTheme.colorScheme.primary,
                    holeColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(max = 360.dp),
                )
                Spacer(Modifier.height(32.dp))
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                state.artist?.let { artist ->
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(24.dp))
                PlaybackSeekBarView(
                    positionMs = state.shownPositionMs,
                    durationMs = state.durationMs,
                    enabled = state.isSeekable,
                    isAdvancing = state.isAdvancing,
                    onSeek = { onEvent(AudioPlayerEvent.OnSeek(it)) },
                    onSeekFinish = { onEvent(AudioPlayerEvent.OnSeekFinish(state.shownPositionMs)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                PlaybackControlsView(
                    isPlaying = state.isPlaying,
                    isBuffering = state.isBuffering && !state.hasFailed,
                    seekStepSeconds = (AudioPlayerViewModel.SEEK_STEP_MS / 1000).toInt(),
                    onPlayPauseClick = { onEvent(AudioPlayerEvent.OnPlayPauseClick(play = !state.isPlaying)) },
                    onSeekBackClick = { onEvent(AudioPlayerEvent.OnSeekBackClick) },
                    onSeekForwardClick = { onEvent(AudioPlayerEvent.OnSeekForwardClick) },
                    contentColor = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(16.dp))
                val status = when {
                    state.hasFailed -> listOfNotNull(stringResource(R.string.audioplayer_error), state.errorMessage).joinToString("\n")
                    state.errorMessage != null -> state.errorMessage
                    state.decoder != null -> stringResource(R.string.audioplayer_decoder, state.decoder)
                    else -> ""
                }
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.hasFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            // Over the artwork: debug builds only.
            state.debugInfo?.let { info ->
                PlaybackDebugOverlay(info = info, modifier = Modifier.padding(8.dp))
            }
        }
    }
}

@Preview
@Composable
private fun AudioPlayerScreenPreview() {
    CologneTheme {
        AudioPlayerScreen(
            state = AudioPlayerState(
                uri = "content://audio/1",
                title = "Track 01.ape",
                artist = "Artist",
                isBuffering = false,
                positionMs = 42_000,
                durationMs = 215_000,
                isSeekable = true,
                decoder = "ffmpeg (ape)",
            ),
        )
    }
}
