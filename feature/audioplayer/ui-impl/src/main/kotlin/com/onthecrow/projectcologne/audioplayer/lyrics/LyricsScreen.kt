package com.onthecrow.projectcologne.audioplayer.lyrics

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.audioplayer.toButton
import com.onthecrow.projectcologne.audioplayer.ui.R
import com.onthecrow.projectcologne.core.designsystem.component.PlaybackControlsView
import com.onthecrow.projectcologne.core.designsystem.component.WaveformSeekBar
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.designsystem.util.rememberSmoothPosition
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsError
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.playback.LyricsWord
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
                    // Shown once the tags are read, not the file's name first; cut in the middle if long.
                    // Always two lines tall: nothing moves.
                    Column {
                        Text(
                            text = if (state.isTitleKnown) state.title else "",
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                        )
                        Text(
                            text = if (state.isTitleKnown) state.artist.orEmpty() else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                        )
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
                    // Another text picked starts afresh, scrolled to its own current line.
                    lyrics != null -> key(lyrics.id) {
                        LyricsLines(
                            lyrics = lyrics,
                            positionMs = state.shownPositionMs,
                            isAdvancing = state.isAdvancing,
                            canSeek = lyrics.isSynced && !state.isOtherPlaying,
                            onLineClick = { onEvent(LyricsEvent.OnLineClick(it)) },
                        )
                    }
                    state.isLoading -> CircularProgressIndicator()
                    state.error != null -> LyricsErrorView(state.error, onRetry = { onEvent(LyricsEvent.OnRetryClick) })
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
                    LyricsSourceView(
                        lyrics = lyrics,
                        versionCount = state.variants.size,
                        // The file's own text shown, the service's failed: said here, with a way to try again.
                        error = state.error,
                        onVersionsClick = { onEvent(LyricsEvent.OnVersionsClick) },
                        onRetry = { onEvent(LyricsEvent.OnRetryClick) },
                    )
                }
                WaveformSeekBar(
                    levels = state.waveform?.levels,
                    trackKey = state.uri,
                    positionMs = state.shownPositionMs,
                    durationMs = state.durationMs,
                    enabled = state.isSeekable && !state.isOtherPlaying,
                    isAdvancing = state.isAdvancing,
                    onSeek = { onEvent(LyricsEvent.OnSeek(it)) },
                    onSeekFinish = { onEvent(LyricsEvent.OnSeekFinish(it)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                PlaybackControlsView(
                    isPlaying = state.isPlaying,
                    isShuffled = state.isShuffled,
                    repeatMode = state.repeatMode.toButton(),
                    hasPrevious = !state.isOtherPlaying,
                    hasNext = state.hasNext && !state.isOtherPlaying,
                    onPlayPauseClick = { onEvent(LyricsEvent.OnPlayPauseClick(play = !state.isPlaying)) },
                    onPreviousClick = { onEvent(LyricsEvent.OnPreviousClick) },
                    onNextClick = { onEvent(LyricsEvent.OnNextClick) },
                    onShuffleClick = { onEvent(LyricsEvent.OnShuffleClick) },
                    onRepeatClick = { onEvent(LyricsEvent.OnRepeatClick) },
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
    }
}

/**
 * Where the text shown came from, in what and how closely timed, and the way to all the song's texts to
 * choose another. Under it, when looking online failed, why, and a way to try again.
 */
@Composable
private fun LyricsSourceView(
    lyrics: Lyrics,
    versionCount: Int,
    error: LyricsError?,
    onVersionsClick: () -> Unit,
    onRetry: () -> Unit,
) {
    val style = MaterialTheme.typography.labelSmall
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = listOf(
                stringResource(R.string.audioplayer_lyrics_source, lyrics.source),
                stringResource(LyricsScript.of(lyrics).label),
                stringResource(lyrics.timingLabel()),
            ).joinToString(" · "),
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onVersionsClick) {
            Text(stringResource(R.string.audioplayer_lyrics_versions, versionCount), style = style)
        }
    }
    if (error != null) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(error.message()),
                style = style,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.audioplayer_lyrics_retry), style = style)
            }
        }
    }
}

/** Nothing to show because looking online failed: why, and a way to try again. */
@Composable
internal fun LyricsErrorView(error: LyricsError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.padding(32.dp)) {
        Text(
            text = stringResource(error.message()),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        OutlinedButton(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.audioplayer_lyrics_retry))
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
    // Read while drawing too: a line filling word by word redraws every frame, nothing else does.
    val position = rememberSmoothPosition(positionMs, isAdvancing)
    val currentIndex by remember(lyrics) {
        derivedStateOf { if (lyrics.isSynced) lyrics.lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= position.value } else -1 }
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
        // The current line sits under the top padding: a third of the way down. Untimed text just reads from the top.
        LazyColumn(
            state = listState,
            contentPadding = if (lyrics.isSynced) {
                PaddingValues(top = maxHeight / 3, bottom = maxHeight * 2 / 3, start = 16.dp, end = 16.dp)
            } else {
                PaddingValues(vertical = 16.dp, horizontal = 16.dp)
            },
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(lyrics.lines) { index, line ->
                LyricsLineView(
                    line = line,
                    // A line's last word lasts until the line ends, else until the next begins.
                    endMs = line.endMs ?: lyrics.lines.getOrNull(index + 1)?.startMs,
                    position = position,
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

/**
 * A line as the song gets to it. With timed words the line being sung fills in with colour word by word,
 * evenly through each; with timed lines only it lights up whole; untimed it is just text.
 */
@Composable
private fun LyricsLineView(
    line: LyricsLine,
    endMs: Long?,
    position: State<Float>,
    isCurrent: Boolean,
    isPast: Boolean,
    isSynced: Boolean,
    onClick: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val upcoming = colors.onSurfaceVariant.copy(alpha = 0.4f)
    val words = line.words
    val fills = isCurrent && words != null
    val color by animateColorAsState(
        targetValue = when {
            !isSynced -> colors.onSurface
            // The part not sung yet looks like the lines to come.
            fills -> upcoming
            isCurrent -> colors.onSurface
            isPast -> colors.onSurfaceVariant.copy(alpha = 0.55f)
            else -> upcoming
        },
        animationSpec = tween(LINE_FADE_MS),
        label = "line",
    )
    // An empty timed line is a pause in the singing.
    val text = line.text.ifEmpty { if (isSynced) "♪" else "" }
    val style = if (isSynced) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium
    val weight = if (isSynced) FontWeight.Bold else FontWeight.Normal
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = if (isSynced) 8.dp else 2.dp),
    ) {
        if (fills && words != null) {
            FillingText(text, words, endMs, position, style, weight, baseColor = color, fillColor = colors.onSurface)
        } else {
            Text(text = text, style = style, fontWeight = weight, color = color, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * [text] in [baseColor], covered in [fillColor] as far as the song has got: up to the word being sung, and
 * through it evenly from its start to the next word's (the last word's: to [endMs]). Over wrapped lines
 * too. Only drawing reads the position.
 */
@Composable
internal fun FillingText(
    text: String,
    words: List<LyricsWord>,
    endMs: Long?,
    position: State<Float>,
    style: TextStyle,
    weight: FontWeight?,
    baseColor: Color,
    fillColor: Color,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    /** Both layers alike: the fill lies on the text whatever size it ends up. */
    autoSize: TextAutoSize? = null,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // Where each word is in the text, its trailing space left out.
    val ranges = remember(words) {
        var offset = 0
        words.map { word -> (offset until offset + word.text.trimEnd().length).also { offset += word.text.length } }
    }
    Box {
        Text(
            text = text,
            style = style,
            fontWeight = weight,
            color = baseColor,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            autoSize = autoSize,
            onTextLayout = { layout = it },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = text,
            style = style,
            fontWeight = weight,
            color = fillColor,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            autoSize = autoSize,
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    val area = layout?.let { filledArea(it, words, ranges, endMs, position.value) } ?: return@drawWithContent
                    clipPath(area) { this@drawWithContent.drawContent() }
                },
        )
    }
}

/** The part of [layout] sung by [positionMs]: the wrapped lines before the word being sung, and that word as far as it has got. */
private fun filledArea(layout: TextLayoutResult, words: List<LyricsWord>, ranges: List<IntRange>, endMs: Long?, positionMs: Float): Path? {
    val index = words.indexOfLast { it.startMs <= positionMs }
    if (index < 0) return null
    val word = words[index]
    val wordEndMs = words.getOrNull(index + 1)?.startMs ?: endMs ?: (word.startMs + LAST_WORD_MS)
    val progress = if (wordEndMs > word.startMs) ((positionMs - word.startMs) / (wordEndMs - word.startMs)).coerceIn(0f, 1f) else 1f
    val range = ranges[index]
    val textEnd = layout.layoutInput.text.length
    if (range.isEmpty() || range.first >= textEnd) return null
    val row = layout.getLineForOffset(range.first)
    val left = layout.getBoundingBox(range.first).left
    val lastChar = range.last.coerceAtMost(textEnd - 1)
    // A word broken over two rows fills to the end of its first.
    val right = if (layout.getLineForOffset(lastChar) == row) layout.getBoundingBox(lastChar).right else layout.getLineRight(row)
    val width = layout.size.width.toFloat()
    return Path().apply {
        for (above in 0 until row) addRect(Rect(0f, layout.getLineTop(above), width, layout.getLineBottom(above)))
        addRect(Rect(0f, layout.getLineTop(row), left + (right - left) * progress, layout.getLineBottom(row)))
    }
}

private const val USER_SCROLL_HOLD_MS = 3_000L
private const val LINE_FADE_MS = 250

/** How long the last word of a line fills when nothing says where the line ends. */
private const val LAST_WORD_MS = 600L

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
                variants = listOf(
                    Lyrics(
                    lines = listOf(
                        LyricsLine(63_840, "Du (du hast, du hast, du hast, du hast)"),
                        LyricsLine(66_380, "Hast viel geweint"),
                        LyricsLine(70_150, "Im Geist getrennt"),
                        LyricsLine(74_230, "Im Herz vereint"),
                    ),
                    source = "LRCLIB",
                    ),
                ),
                positionMs = 67_000,
                durationMs = 322_000,
                isSeekable = true,
            ),
        )
    }
}
