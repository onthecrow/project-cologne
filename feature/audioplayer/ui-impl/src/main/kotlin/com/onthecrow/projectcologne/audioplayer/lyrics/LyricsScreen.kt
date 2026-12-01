package com.onthecrow.projectcologne.audioplayer.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.audioplayer.AudioPlayerViewModel
import com.onthecrow.projectcologne.audioplayer.ui.R
import com.onthecrow.projectcologne.core.designsystem.component.PlaybackControlsView
import com.onthecrow.projectcologne.core.designsystem.component.PlaybackSeekBarView
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.designsystem.util.rememberSmoothPosition
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsScreen(
    state: LyricsState,
    modifier: Modifier = Modifier,
    onEvent: (LyricsEvent) -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        state.artist?.let { artist ->
                            Text(
                                artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { onEvent(LyricsEvent.OnBackClick) }) {
                        Icon(
                            painter = painterResource(DesignR.drawable.ic_arrow_back),
                            contentDescription = stringResource(DesignR.string.designsystem_back),
                        )
                    }
                },
                actions = {
                    var isMenuOpen by remember { mutableStateOf(false) }
                    IconButton(onClick = { isMenuOpen = true }) {
                        Icon(
                            painter = painterResource(DesignR.drawable.ic_more_vert),
                            contentDescription = stringResource(R.string.audioplayer_more),
                        )
                    }
                    DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.audioplayer_online_lyrics)) },
                            trailingIcon = { Checkbox(checked = state.isOnlineLookupEnabled, onCheckedChange = null) },
                            onClick = { onEvent(LyricsEvent.OnOnlineLookupToggle(!state.isOnlineLookupEnabled)) },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val lyrics = state.lyrics
                when {
                    lyrics != null -> LyricsLines(
                        lyrics = lyrics,
                        positionMs = state.shownPositionMs,
                        isAdvancing = state.isAdvancing,
                        canSeek = lyrics.isSynced && !state.isOtherPlaying,
                        onLineClick = { onEvent(LyricsEvent.OnLineClick(it)) },
                    )
                    state.isLoading -> CircularProgressIndicator()
                    else -> Text(
                        text = stringResource(
                            if (state.isOnlineLookupEnabled) R.string.audioplayer_lyrics_not_found else R.string.audioplayer_lyrics_not_found_offline,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(32.dp),
                    )
                }
            }
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                state.lyrics?.let { lyrics ->
                    Text(
                        text = stringResource(R.string.audioplayer_lyrics_source, lyrics.source),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                PlaybackSeekBarView(
                    positionMs = state.shownPositionMs,
                    durationMs = state.durationMs,
                    enabled = state.isSeekable && !state.isOtherPlaying,
                    isAdvancing = state.isAdvancing,
                    onSeek = { onEvent(LyricsEvent.OnSeek(it)) },
                    onSeekFinish = { onEvent(LyricsEvent.OnSeekFinish(state.shownPositionMs)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                PlaybackControlsView(
                    isPlaying = state.isPlaying,
                    isBuffering = state.isBuffering && !state.hasFailed,
                    seekStepSeconds = (AudioPlayerViewModel.SEEK_STEP_MS / 1000).toInt(),
                    onPlayPauseClick = { onEvent(LyricsEvent.OnPlayPauseClick(play = !state.isPlaying)) },
                    onSeekBackClick = { onEvent(LyricsEvent.OnSeekBackClick) },
                    onSeekForwardClick = { onEvent(LyricsEvent.OnSeekForwardClick) },
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 8.dp),
                )
            }
        }
    }
}

/**
 * The lines, the one being sung bright and kept a third of the way down. Scrolled by hand, the list stays
 * where it was put for a few seconds before it follows the song again.
 */
@Composable
private fun LyricsLines(
    lyrics: Lyrics,
    positionMs: Long,
    isAdvancing: Boolean,
    canSeek: Boolean,
    onLineClick: (Long) -> Unit,
) {
    val position by rememberSmoothPosition(positionMs, isAdvancing)
    val currentIndex by remember(lyrics) {
        derivedStateOf { if (lyrics.isSynced) lyrics.lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= position } else -1 }
    }
    val listState = rememberLazyListState()
    var userScrollUntil by remember { mutableLongStateOf(0L) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            userScrollUntil = when (interaction) {
                is DragInteraction.Start -> Long.MAX_VALUE
                is DragInteraction.Stop, is DragInteraction.Cancel -> System.currentTimeMillis() + USER_SCROLL_HOLD_MS
                else -> userScrollUntil
            }
        }
    }
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0 && System.currentTimeMillis() >= userScrollUntil) listState.animateScrollToItem(currentIndex)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The current line sits under the top padding: a third of the way down.
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = maxHeight / 3, bottom = maxHeight * 2 / 3, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(lyrics.lines) { index, line ->
                LyricsLineView(
                    line = line,
                    isCurrent = index == currentIndex,
                    isPast = currentIndex >= 0 && index < currentIndex,
                    isSynced = lyrics.isSynced,
                    onClick = if (canSeek && line.startMs != null) {
                        {
                            userScrollUntil = 0
                            onLineClick(line.startMs!!)
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun LyricsLineView(line: LyricsLine, isCurrent: Boolean, isPast: Boolean, isSynced: Boolean, onClick: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val color by animateColorAsState(
        targetValue = when {
            !isSynced -> colors.onSurface
            isCurrent -> colors.onSurface
            isPast -> colors.onSurfaceVariant.copy(alpha = 0.55f)
            else -> colors.onSurfaceVariant.copy(alpha = 0.4f)
        },
        animationSpec = tween(LINE_FADE_MS),
        label = "line",
    )
    Text(
        // An empty timed line is a pause in the singing.
        text = line.text.ifEmpty { if (isSynced) "♪" else "" },
        style = if (isSynced) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
        fontWeight = if (isSynced) FontWeight.Bold else FontWeight.Normal,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = if (isSynced) 8.dp else 2.dp),
    )
}

private const val USER_SCROLL_HOLD_MS = 3_000L
private const val LINE_FADE_MS = 250

@Preview
@Composable
private fun LyricsScreenPreview() {
    CologneTheme {
        LyricsScreen(
            state = LyricsState(
                uri = "content://audio/1",
                title = "Deutschland",
                artist = "Rammstein",
                isLoading = false,
                lyrics = Lyrics(
                    lines = listOf(
                        LyricsLine(63_840, "Du (du hast, du hast, du hast, du hast)"),
                        LyricsLine(66_380, "Hast viel geweint"),
                        LyricsLine(70_150, "Im Geist getrennt"),
                        LyricsLine(74_230, "Im Herz vereint"),
                    ),
                    source = "LRCLIB",
                ),
                positionMs = 67_000,
                durationMs = 322_000,
                isSeekable = true,
            ),
        )
    }
}
