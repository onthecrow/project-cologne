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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.audioplayer.ui.R
import com.onthecrow.projectcologne.core.designsystem.component.PlaybackControlsView
import com.onthecrow.projectcologne.core.designsystem.component.WaveformSeekBar
import com.onthecrow.projectcologne.core.designsystem.component.CassetteView
import com.onthecrow.projectcologne.core.designsystem.component.VinylRecordView
import com.onthecrow.projectcologne.core.playback.ArtworkStyle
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
                        ArtworkStyle.entries.forEach { style ->
                            DropdownMenuItem(
                                text = { Text(stringResource(style.label)) },
                                leadingIcon = { RadioButton(selected = state.artworkStyle == style, onClick = null) },
                                onClick = {
                                    isMenuOpen = false
                                    onEvent(AudioPlayerEvent.OnArtworkStyleSelect(style))
                                },
                            )
                        }
                        HorizontalDivider()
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
                val artworkModifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = 360.dp)
                // Where the music was when a finger took the record.
                var handTurnStart by remember { mutableStateOf<Long?>(null) }
                // A new style needs a view here.
                when (state.artworkStyle) {
                    ArtworkStyle.Cover -> CoverArtView(artwork = state.artwork, modifier = artworkModifier)
                    ArtworkStyle.Vinyl -> VinylRecordView(
                        isSpinning = isRecordSpinning(state),
                        artwork = state.artwork,
                        labelText = listOfNotNull(state.artist, state.title).joinToString(" • "),
                        seed = state.uri.hashCode(),
                        // Turned by hand, the record goes with the hand; the slider leaves it playing.
                        scrubPositionMs = state.seekPositionMs?.takeIf { state.isSeekByHand },
                        // An easter egg: the record turns by hand, as far as the finger goes, and the music with it.
                        onHandTurn = if (state.isSeekable) {
                            { offsetMs ->
                                val from = handTurnStart ?: state.shownPositionMs.also { handTurnStart = it }
                                val wanted = from + offsetMs
                                val to = if (state.durationMs > 0) wanted.coerceIn(0, state.durationMs) else wanted.coerceAtLeast(0)
                                onEvent(AudioPlayerEvent.OnSeek(to, byHand = true))
                                to - from
                            }
                        } else {
                            null
                        },
                        onHandRelease = {
                            handTurnStart = null
                            onEvent(AudioPlayerEvent.OnSeekFinish(state.shownPositionMs))
                        },
                        playsOnRelease = state.isPlaying && !state.hasFailed,
                        color = state.artworkColor ?: MaterialTheme.colorScheme.primary,
                        holeColor = MaterialTheme.colorScheme.surface,
                        modifier = artworkModifier,
                    )
                    ArtworkStyle.Cassette -> CassetteView(
                        positionMs = state.shownPositionMs,
                        durationMs = state.durationMs,
                        isAdvancing = state.isAdvancing,
                        artwork = state.artwork,
                        // Written on it as people did: who and what, else the file's name.
                        title = listOfNotNull(state.artist, state.title).joinToString(" — "),
                        color = state.artworkColor ?: MaterialTheme.colorScheme.primary,
                        modifier = artworkModifier,
                    )
                }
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
                WaveformSeekBar(
                    levels = state.waveform?.levels,
                    positionMs = state.shownPositionMs,
                    durationMs = state.durationMs,
                    enabled = state.isSeekable,
                    isAdvancing = state.isAdvancing,
                    onSeek = { onEvent(AudioPlayerEvent.OnSeek(it)) },
                    onSeekFinish = { onEvent(AudioPlayerEvent.OnSeekFinish(it)) },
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

/** The cover as it is, or a note when there is none. */
@Composable
private fun CoverArtView(artwork: ImageBitmap?, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (artwork != null) {
            Image(bitmap = artwork, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(
                painter = painterResource(DesignR.drawable.ic_music_note),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(96.dp),
            )
        }
    }
}

/** What the style is called in the menu. */
private val ArtworkStyle.label: Int
    get() = when (this) {
        ArtworkStyle.Cover -> R.string.audioplayer_style_cover
        ArtworkStyle.Vinyl -> R.string.audioplayer_style_vinyl
        ArtworkStyle.Cassette -> R.string.audioplayer_style_cassette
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

/**
 * Whether the record turns: as the music advances, but over a stall too short to see. A seek, the record's
 * own by hand among them, stalls the player a moment; slowing the record down and up for that is a hitch.
 */
@Composable
private fun isRecordSpinning(state: AudioPlayerState): Boolean {
    val isStalled by produceState(initialValue = false, state.isBuffering) {
        if (state.isBuffering) {
            delay(VISIBLE_STALL_MS)
            value = true
        } else {
            value = false
        }
    }
    val isHeldByHand = state.seekPositionMs != null && state.isSeekByHand
    return state.isPlaying && !state.hasFailed && !isHeldByHand && !isStalled
}

/** A stall shorter than this the record turns through. */
private const val VISIBLE_STALL_MS = 500L
