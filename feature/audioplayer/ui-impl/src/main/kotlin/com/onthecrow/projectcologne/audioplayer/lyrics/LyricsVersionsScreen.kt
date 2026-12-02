package com.onthecrow.projectcologne.audioplayer.lyrics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.audioplayer.ui.R
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsError
import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.playback.LyricsWord
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

/**
 * Every text found for a song, the best first, each by its language, how closely it is timed, a couple of
 * its lines, and the recording it was timed to; the one shown marked. One tapped is shown instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsVersionsScreen(
    state: LyricsVersionsState,
    modifier: Modifier = Modifier,
    onEvent: (LyricsVersionsEvent) -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.audioplayer_lyrics_versions_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = listOfNotNull(state.title, state.artist).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { onEvent(LyricsVersionsEvent.OnBackClick) }) {
                        Icon(
                            painter = painterResource(DesignR.drawable.ic_arrow_back),
                            contentDescription = stringResource(DesignR.string.designsystem_back),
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
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.variants.isNotEmpty() -> VersionsList(state, onEvent)
                state.isLoading -> CircularProgressIndicator()
                state.error != null -> LyricsErrorView(state.error, onRetry = { onEvent(LyricsVersionsEvent.OnRetryClick) })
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
    }
}

@Composable
private fun VersionsList(state: LyricsVersionsState, onEvent: (LyricsVersionsEvent) -> Unit) {
    val shownId = state.shownId
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), modifier = Modifier.fillMaxSize()) {
        // The file's own texts are listed, but looking online failed: said on top, with a way to try again.
        state.error?.let { error ->
            item(key = "error") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
                ) {
                    Text(
                        text = stringResource(error.message()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onEvent(LyricsVersionsEvent.OnRetryClick) }) {
                        Text(stringResource(R.string.audioplayer_lyrics_retry))
                    }
                }
            }
        }
        items(state.variants, key = { it.id }) { variant ->
            VersionItem(
                variant = variant,
                all = state.variants,
                isShown = variant.id == shownId,
                onClick = { onEvent(LyricsVersionsEvent.OnVersionClick(variant.id)) },
            )
            HorizontalDivider(modifier = Modifier.padding(start = 64.dp))
        }
    }
}

@Composable
private fun VersionItem(
    variant: Lyrics,
    all: List<Lyrics>,
    isShown: Boolean,
    onClick: () -> Unit,
) {
    val script = remember(variant) { LyricsScript.of(variant) }
    val samples = remember(variant, all) { sampleLines(variant, all) }
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 4.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
    ) {
        RadioButton(selected = isShown, onClick = null, modifier = Modifier.padding(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(script.label), style = MaterialTheme.typography.titleMedium)
                SyncBadge(variant)
            }
            if (samples.isNotEmpty()) {
                Text(
                    text = samples.joinToString("\n"),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = samples.size,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = listOfNotNull(variant.source, variant.album, variant.durationMs?.let(::formatDuration)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Word sync, line sync or none, in colours that tell them apart at a glance. */
@Composable
private fun SyncBadge(lyrics: Lyrics) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when {
        lyrics.isWordSynced -> colors.primaryContainer to colors.onPrimaryContainer
        lyrics.isSynced -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.surfaceContainerHighest to colors.onSurfaceVariant
    }
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = stringResource(lyrics.timingLabel()),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Preview
@Composable
private fun LyricsVersionsScreenPreview() {
    CologneTheme {
        LyricsVersionsScreen(
            state = LyricsVersionsState(
                uri = "content://audio/1",
                title = "Deutschland",
                artist = "Rammstein",
                isLoading = false,
                variants = listOf(
                    Lyrics(
                        lines = listOf(
                            LyricsLine(63_840, "Du (du hast)", 66_000, listOf(LyricsWord(63_840, "Du "), LyricsWord(64_800, "(du hast)"))),
                            LyricsLine(66_380, "Hast viel geweint"),
                        ),
                        source = "LRCLIB",
                        id = "LRCLIB:1",
                        album = "Rammstein",
                        durationMs = 322_000,
                    ),
                    Lyrics(
                        lines = listOf(LyricsLine(63_000, "You (you have)"), LyricsLine(66_000, "Have cried a lot")),
                        source = "LRCLIB",
                        id = "LRCLIB:2",
                        album = "Rammstein",
                        durationMs = 322_000,
                    ),
                ),
                error = LyricsError.NoConnection,
            ),
        )
    }
}
