package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.audioplayer.miniplayer.MiniPlayerArtworkSize
import com.onthecrow.projectcologne.audioplayer.miniplayer.MiniPlayerLayout
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onthecrow.projectcologne.audioplayer.lyrics.CurrentLyric
import com.onthecrow.projectcologne.audioplayer.lyrics.FillingText
import com.onthecrow.projectcologne.audioplayer.lyrics.currentLyric
import com.onthecrow.projectcologne.audioplayer.ui.R
import com.onthecrow.projectcologne.core.designsystem.component.PlaybackControlsView
import com.onthecrow.projectcologne.core.designsystem.component.TransportControlsView
import com.onthecrow.projectcologne.core.designsystem.component.WaveformSeekBar
import com.onthecrow.projectcologne.core.designsystem.component.WaveformSeekBarMode
import com.onthecrow.projectcologne.core.designsystem.util.rememberSmoothPosition
import com.onthecrow.projectcologne.core.playback.LyricsLine
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import androidx.compose.ui.geometry.lerp as lerpRect
import androidx.compose.ui.text.lerp as lerpStyle
import androidx.compose.ui.unit.lerp as lerpDp
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

/**
 * The lyrics screen's own part, filling [modifier]; each line laid with what [lineModifier] gives it by
 * its index; what isn't a line (the footer, the empty and error states) as see-through as [othersAlpha].
 */
internal typealias LyricsContentSlot = @Composable (
    modifier: Modifier,
    lineModifier: @Composable (index: Int, line: LyricsLine) -> Modifier,
    othersAlpha: () -> Float,
) -> Unit

/**
 * The player, and the lyrics over it with the player shrunk under them. Going from one to the other the
 * parts both have, the title, the line being sung and the previous, play and next buttons, are the same
 * views all the way: moved, resized and restyled from where one layout has them to where the other does
 * (each layout only keeps their places). Into the lyrics, what only the player has fades out first,
 * then the parts move as what only the lyrics have fades in; out of them, the other way round.
 */
@Composable
internal fun PlayerLayouts(state: AudioPlayerState, onEvent: (AudioPlayerEvent) -> Unit, lyricsContent: LyricsContentSlot) {
    // In turn: what only the player has shown (1) or not; the parts between (0 the player, 1 the lyrics);
    // what only the lyrics have shown (1) or not.
    val fullOwn = remember { Animatable(if (state.isLyricsMode) 0f else 1f) }
    val morph = remember { Animatable(if (state.isLyricsMode) 1f else 0f) }
    val lyricsOwn = remember { Animatable(if (state.isLyricsMode) 1f else 0f) }
    LaunchedEffect(state.isLyricsMode) {
        if (state.isLyricsMode) {
            fullOwn.animateTo(0f, tween(FADE_MS))
            coroutineScope {
                launch { morph.animateTo(1f, tween(MORPH_MS)) }
                launch { lyricsOwn.animateTo(1f, tween(MORPH_MS)) }
            }
        } else {
            coroutineScope {
                launch { lyricsOwn.animateTo(0f, tween(MORPH_MS)) }
                launch { morph.animateTo(0f, tween(MORPH_MS)) }
            }
            fullOwn.animateTo(1f, tween(FADE_MS))
        }
    }
    val anchors = remember { MorphAnchors() }
    val fraction = morph.value

    // The line being sung, a little ahead so the next arrives as it is sung: over the title, and in the
    // lyrics the same one, moving between them.
    val position = rememberSmoothPosition(state.shownPositionMs, state.isAdvancing)
    val lyrics by rememberUpdatedState(state.lyrics)
    val current by remember { derivedStateOf { currentLyric(lyrics, position.value.toLong() + LYRIC_LEAD_MS) } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { anchors.origin = it.positionInRoot() },
    ) {
        if (!state.isLyricsMode || fraction < 1f) FullLayout(state, onEvent, fullOwn.value, anchors)
        if (state.isLyricsMode || fraction > 0f) {
            LyricsLayout(state, onEvent, fraction, { lyricsOwn.value }, current?.key, anchors, lyricsContent)
        }
        // In the lyrics, the line is theirs once it is there.
        if (fraction < 1f) {
            MorphedLyric(current, position, fraction, anchors, onClick = { onEvent(AudioPlayerEvent.OnLyricsModeEnter) })
        }
        MorphedTitle(state, fraction, anchors)
        MorphedTransport(state, onEvent, fraction, anchors)
    }
}

/** Where each moving part stands in each layout, in the root's coordinates; null until laid out. */
@Stable
private class MorphAnchors {
    var origin by mutableStateOf(Offset.Zero)
    var fullLyric by mutableStateOf<Rect?>(null)
    var fullTitle by mutableStateOf<Rect?>(null)
    var miniTitle by mutableStateOf<Rect?>(null)
    var fullTransport by mutableStateOf<Rect?>(null)
    var miniTransport by mutableStateOf<Rect?>(null)

    /** The lines of the lyrics shown, by [lyricKey]. */
    val lyricLines = mutableStateMapOf<String, Rect>()
}

private fun Modifier.anchor(report: (Rect) -> Unit): Modifier = onGloballyPositioned { report(it.boundsInRoot()) }

/** The key a line of the lyrics goes by: as [CurrentLyric.key] has it, the line over the title and in the lyrics alike. */
private fun lyricKey(index: Int, line: LyricsLine): String = if (line.text.isBlank()) "break:$index" else "line:$index"

/**
 * The player: the artwork in the middle of what the rest leaves, then places kept for the lyric line and
 * the title, the seek bar, the controls (their middle three a place too) and the bottom row, each as tall
 * whatever it holds, so the artwork never moves. Into the lyrics, the artwork shrinks away and the rest
 * fades.
 */
@Composable
private fun FullLayout(state: AudioPlayerState, onEvent: (AudioPlayerEvent) -> Unit, shown: Float, anchors: MorphAnchors) {
    val fading = shown
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = fading
                    scaleX = lerp(SHRUNK_SCALE, 1f, fading)
                    scaleY = scaleX
                },
        ) {
            PlayerArtwork(state, onEvent, Modifier.widthIn(max = 360.dp), sleeveModifier = Modifier.widthIn(max = 480.dp))
        }
        Spacer(Modifier.height(32.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(lineHeight(MaterialTheme.typography.bodyLarge) * 2)
                .anchor { anchors.fullLyric = it },
        )
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(lineHeight(MaterialTheme.typography.titleLarge) + lineHeight(MaterialTheme.typography.bodyLarge) + TITLE_GAP)
                .anchor { anchors.fullTitle = it },
        )
        Spacer(Modifier.height(16.dp))
        WaveformSeekBar(
            levels = state.waveform?.levels,
            trackKey = state.uri,
            positionMs = state.shownPositionMs,
            durationMs = state.durationMs,
            enabled = state.isSeekable,
            isAdvancing = state.isAdvancing,
            onSeek = { onEvent(AudioPlayerEvent.OnSeek(it)) },
            onSeekFinish = { onEvent(AudioPlayerEvent.OnSeekFinish(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .alpha(fading),
        )
        PlaybackControlsView(
            isPlaying = state.isPlaying,
            isShuffled = state.isShuffled,
            repeatMode = state.repeatMode.toButton(),
            hasPrevious = true,
            hasNext = state.hasNext,
            onPlayPauseClick = { onEvent(AudioPlayerEvent.OnPlayPauseClick(play = !state.isPlaying)) },
            onPreviousClick = { onEvent(AudioPlayerEvent.OnPreviousClick) },
            onNextClick = { onEvent(AudioPlayerEvent.OnNextClick) },
            onShuffleClick = { onEvent(AudioPlayerEvent.OnShuffleClick) },
            onRepeatClick = { onEvent(AudioPlayerEvent.OnRepeatClick) },
            sideButtonsAlpha = fading,
            // Only their place: the ones shown move over everything.
            transportModifier = Modifier
                .alpha(0f)
                .anchor { anchors.fullTransport = it },
            modifier = Modifier.height(CONTROLS_HEIGHT),
        )
        Spacer(Modifier.height(16.dp))
        BottomRow(state, onEvent, Modifier.alpha(fading))
    }
}

/**
 * The lyrics screen as it is, over the player shrunk: its artwork small on the left, places kept for the
 * title beside it and the transport on the right, and the seek bar under them as wide as they are,
 * clear of the navigation and fading into the screen at its foot. The artwork and the seek bar come with
 * the parts that move; the lyrics, but for the line being sung, fade in after.
 */
@Composable
private fun LyricsLayout(
    state: AudioPlayerState,
    onEvent: (AudioPlayerEvent) -> Unit,
    fraction: Float,
    shown: () -> Float,
    currentKey: String?,
    anchors: MorphAnchors,
    lyricsContent: LyricsContentSlot,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        lyricsContent(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // Apart from the controls under them.
                .padding(bottom = 16.dp),
            { index, line ->
                val key = lyricKey(index, line)
                // Two tracks' lyrics cross-fade: each line forgets only its own place.
                val reported = remember { arrayOfNulls<Rect>(1) }
                DisposableEffect(key) {
                    onDispose { if (anchors.lyricLines[key] == reported[0]) anchors.lyricLines.remove(key) }
                }
                val isCurrent = key == currentKey
                Modifier
                    .anchor {
                        reported[0] = it
                        anchors.lyricLines[key] = it
                    }
                    // The line being sung is the one moving here until it has; the rest fade in after.
                    .graphicsLayer { alpha = if (isCurrent) (if (fraction >= 1f) 1f else 0f) else shown() }
            },
            shown,
        )
        // The small player's own layout, its parts this screen's: the artwork in its style, places kept
        // for the title and the transport (the ones shown move over everything), the seek bar fading out.
        MiniPlayerLayout(
            artwork = {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.graphicsLayer {
                        alpha = shown()
                        scaleX = lerp(SHRUNK_SCALE, 1f, shown())
                        scaleY = scaleX
                    },
                ) {
                    PlayerArtwork(
                        state,
                        onEvent,
                        Modifier.height(MiniPlayerArtworkSize),
                        sleeveModifier = Modifier.height(MiniPlayerArtworkSize),
                        isSmall = true,
                    )
                }
            },
            title = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(lineHeight(MaterialTheme.typography.titleSmall) + lineHeight(MaterialTheme.typography.bodySmall))
                        .anchor { anchors.miniTitle = it },
                )
            },
            transport = {
                // Only their place, as small as they get.
                TransportControlsView(
                    isPlaying = state.isPlaying,
                    hasPrevious = true,
                    hasNext = state.hasNext,
                    onPlayPauseClick = {},
                    onPreviousClick = {},
                    onNextClick = {},
                    compact = true,
                    modifier = Modifier
                        .alpha(0f)
                        .anchor { anchors.miniTransport = it },
                )
            },
            seekBar = { place ->
                WaveformSeekBar(
                    levels = state.waveform?.levels,
                    trackKey = state.uri,
                    positionMs = state.shownPositionMs,
                    durationMs = state.durationMs,
                    enabled = state.isSeekable,
                    isAdvancing = state.isAdvancing,
                    onSeek = { onEvent(AudioPlayerEvent.OnSeek(it)) },
                    onSeekFinish = { onEvent(AudioPlayerEvent.OnSeekFinish(it)) },
                    mode = WaveformSeekBarMode.Compact,
                    modifier = place
                        .padding(bottom = MINI_BAR_BOTTOM_GAP)
                        .graphicsLayer {
                            alpha = shown()
                            translationY = (1 - shown()) * size.height
                        }
                        .fadingFoot(),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The artwork of the track shown, its record turned by hand seeking. */
@Composable
private fun PlayerArtwork(
    state: AudioPlayerState,
    onEvent: (AudioPlayerEvent) -> Unit,
    modifier: Modifier,
    sleeveModifier: Modifier,
    isSmall: Boolean = false,
) {
    ArtworkView(
        model = state.toArtworkModel(),
        modifier = modifier,
        sleeveModifier = sleeveModifier,
        isSmall = isSmall,
        onHandTurn = { onEvent(AudioPlayerEvent.OnSeek(it, byHand = true)) },
        onHandRelease = { onEvent(AudioPlayerEvent.OnSeekFinish(it)) },
    )
}

/**
 * Its foot fading out to nothing, so whatever is behind shows there as it is: no edge, and no colour of
 * its own laid over the screen's.
 */
private fun Modifier.fadingFoot(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Black,
                1f - FOOT_FADE_SHARE to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/** What the track is, or what went wrong, and the share and playlist buttons. */
@Composable
private fun BottomRow(state: AudioPlayerState, onEvent: (AudioPlayerEvent) -> Unit, modifier: Modifier) {
    val error = when {
        state.hasFailed -> listOfNotNull(stringResource(R.string.audioplayer_error), state.errorMessage).joinToString(" ")
        else -> state.errorMessage
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(BOTTOM_ROW_HEIGHT),
    ) {
        // What the track is, at the bottom on the left: "FLAC · 44.1 kHz · 1024 kbps"; what went wrong in
        // its place, one line, when something did.
        val colors = MaterialTheme.colorScheme
        val format = state.audioFormat
        Text(
            text = when {
                error != null -> AnnotatedString(error.replace('\n', ' '))
                format != null -> buildAnnotatedString {
                    // The codec stands out; the rest, quieter.
                    withStyle(SpanStyle(color = colors.onSurface)) { append(format.codec) }
                    val rest = describe(format.copy(codec = "")).removePrefix(" · ")
                    if (rest.isNotEmpty()) {
                        withStyle(SpanStyle(color = colors.onSurfaceVariant.copy(alpha = 0.7f), fontWeight = FontWeight.Normal)) {
                            append(" · ")
                            append(rest)
                        }
                    }
                }
                else -> AnnotatedString("")
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (state.hasFailed) colors.error else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        PressedIconButton(
            icon = DesignR.drawable.ic_share,
            description = R.string.audioplayer_share,
            onClick = { onEvent(AudioPlayerEvent.OnShareClick) },
        )
        PressedIconButton(
            icon = DesignR.drawable.ic_queue,
            description = R.string.audioplayer_queue,
            onClick = { onEvent(AudioPlayerEvent.OnQueueClick) },
        )
    }
}

/** A box at the rectangle [fraction] of the way from [from] to [to]; where it is known, if only one is. */
@Composable
private fun MorphBox(
    from: Rect?,
    to: Rect?,
    fraction: Float,
    origin: Offset,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val start = from ?: to ?: return
    val bounds = lerpRect(start, to ?: start, fraction)
    val density = LocalDensity.current
    Box(
        // Placed first: what [modifier] adds, a tap say, is where the box is.
        modifier = Modifier
            .offset { IntOffset((bounds.left - origin.x).roundToInt(), (bounds.top - origin.y).roundToInt()) }
            .size(with(density) { bounds.width.toDp() }, with(density) { bounds.height.toDp() })
            .then(modifier),
        content = content,
    )
}

/**
 * The title and the artist: centred under the artwork, large; small on the left beside it, in the
 * lyrics. One view, its size, place and alignment going over with [fraction].
 */
@Composable
private fun MorphedTitle(state: AudioPlayerState, fraction: Float, anchors: MorphAnchors) {
    MorphBox(anchors.fullTitle, anchors.miniTitle, fraction, anchors.origin) {
        val typography = MaterialTheme.typography
        // Centred, along the top; to the left, through the middle.
        val bias = lerp(0f, -1f, fraction)
        // Shown once the tags are read, not the file's name first. Another track's, in the lyrics, fades
        // in as the last one's fades out; in the player, it is simply there.
        val shown = TitleShown(state.uri, if (state.isTitleKnown) state.title else "", if (state.isTitleKnown) state.artist.orEmpty() else "")
        AnimatedContent(
            targetState = shown,
            contentKey = { it.uri },
            transitionSpec = {
                if (fraction == 1f) fadeIn(tween(TRACK_FADE_MS)).togetherWith(fadeOut(tween(TRACK_FADE_MS)))
                else EnterTransition.None.togetherWith(ExitTransition.None)
            },
            contentAlignment = BiasAlignment(bias, lerp(-1f, 0f, fraction)),
            label = "title",
            modifier = Modifier.fillMaxSize(),
        ) { title ->
            Box(Modifier.fillMaxSize()) {
                Column(
                    horizontalAlignment = BiasAlignment.Horizontal(bias),
                    modifier = Modifier.align(BiasAlignment(bias, lerp(-1f, 0f, fraction))),
                ) {
                    // One line each, cut in the middle if long, so the start and the end both show.
                    Text(
                        text = title.title,
                        style = lerpStyle(typography.titleLarge, typography.titleSmall, fraction),
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                    Text(
                        text = title.artist,
                        style = lerpStyle(typography.bodyLarge, typography.bodySmall, fraction),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.padding(top = lerpDp(TITLE_GAP, 0.dp, fraction)),
                    )
                }
            }
        }
    }
}

/** A track's title and artist as shown, empty until its tags are read. */
private data class TitleShown(val uri: String, val title: String, val artist: String)

/** Previous, play and next: the player's, shrinking into the small ones' place as they go over. */
@Composable
private fun MorphedTransport(state: AudioPlayerState, onEvent: (AudioPlayerEvent) -> Unit, fraction: Float, anchors: MorphAnchors) {
    val full = anchors.fullTransport
    val mini = anchors.miniTransport
    val compact = full == null
    val start = full ?: mini ?: return
    val end = mini ?: start
    // At its own size, moved and scaled: the same buttons all the way.
    val center = start.center + (end.center - start.center) * fraction
    val scale = lerp(1f, end.width / start.width, fraction)
    val density = LocalDensity.current
    TransportControlsView(
        isPlaying = state.isPlaying,
        hasPrevious = true,
        hasNext = state.hasNext,
        onPlayPauseClick = { onEvent(AudioPlayerEvent.OnPlayPauseClick(play = !state.isPlaying)) },
        onPreviousClick = { onEvent(AudioPlayerEvent.OnPreviousClick) },
        onNextClick = { onEvent(AudioPlayerEvent.OnNextClick) },
        compact = compact,
        modifier = Modifier
            .offset {
                IntOffset(
                    (center.x - start.width / 2 - anchors.origin.x).roundToInt(),
                    (center.y - start.height / 2 - anchors.origin.y).roundToInt(),
                )
            }
            .size(with(density) { start.width.toDp() }, with(density) { start.height.toDp() })
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    )
}

/**
 * The line being sung: over the title, small and centred, a new one rising from below as the last goes up;
 * going into the lyrics, the same line growing into its place among them, as large and as coloured as
 * they show it, filling in word by word all the while. Tapped over the title, it opens the lyrics.
 */
@Composable
private fun MorphedLyric(
    current: CurrentLyric?,
    position: State<Float>,
    fraction: Float,
    anchors: MorphAnchors,
    onClick: () -> Unit,
) {
    val target = current?.let { anchors.lyricLines[it.key] }
    MorphBox(
        anchors.fullLyric,
        target,
        fraction,
        anchors.origin,
        // A line with no place among the lyrics (a break they don't show) just fades.
        modifier = Modifier
            .alpha(if (target == null) 1 - fraction else 1f)
            .testTag(LYRIC_LINE_TAG)
            .clickable(
                enabled = current != null && fraction == 0f,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        AnimatedContent(
            targetState = current,
            transitionSpec = {
                (slideInVertically(tween(LYRIC_MS)) { it } + fadeIn(tween(LYRIC_MS)))
                    .togetherWith(slideOutVertically(tween(LYRIC_MS)) { -it } + fadeOut(tween(LYRIC_MS)))
                    // Not cut at its edges: the line going out fades as it rises past them.
                    .using(SizeTransform(clip = false))
            },
            contentKey = { it?.key },
            label = "lyric",
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
        ) { line ->
            if (line != null) LyricText(line, position, fraction)
        }
    }
}

/**
 * A line of the lyrics [fraction] of the way from over the title to its place among the lyrics: centred
 * over the title, at the start among the lyrics, and in between the one going over into the other. A line
 * on one row is laid in a box as wide as it, in the middle, and the box grows to the full width as it
 * moves to the start: it reads the same all the way. One wrapping over two rows is centred, then at the
 * start, from halfway.
 */
@Composable
private fun LyricText(line: CurrentLyric, position: State<Float>, fraction: Float) {
    val colors = MaterialTheme.colorScheme
    // As the lyrics show it, bold, coloured as they colour the line being sung, the lines to come faded;
    // only smaller over the title, growing to their size.
    val lyricsStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
    val small = MaterialTheme.typography.bodyLarge
    val style = lerpStyle(lyricsStyle.copy(fontSize = small.fontSize, lineHeight = small.lineHeight), lyricsStyle, fraction)
    val unsung = colors.onSurfaceVariant.copy(alpha = UPCOMING_ALPHA)
    val sung = if (line.isUpcoming) unsung else colors.onSurface
    val isOverTitle = fraction < 0.5f
    val autoSize = if (fraction == 0f) LyricAutoSize else null
    val maxLines = if (isOverTitle) 2 else Int.MAX_VALUE
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxSize()
            // Padded as a line of the lyrics is, among them.
            .padding(horizontal = lerpDp(0.dp, 8.dp, fraction), vertical = lerpDp(0.dp, 8.dp, fraction)),
    ) {
        val full = constraints.maxWidth
        val oneRow = remember(line.text, style, full) {
            measurer.measure(line.text, style, maxLines = 1, softWrap = false).size.width
        }
        val fits = oneRow <= full
        val width = if (fits) lerp(oneRow.toFloat(), full.toFloat(), fraction) else full.toFloat()
        val left = if (fits) lerp((full - oneRow) / 2f, 0f, fraction) else 0f
        val textAlign = if (fits || !isOverTitle) TextAlign.Start else TextAlign.Center
        val density = LocalDensity.current
        Box(
            modifier = Modifier
                .offset { IntOffset(left.roundToInt(), 0) }
                .width(with(density) { width.toDp() }),
        ) {
            val words = line.words
            if (words != null) {
                FillingText(
                    text = line.text,
                    words = words,
                    endMs = line.endMs,
                    position = position,
                    style = style,
                    weight = null,
                    baseColor = unsung,
                    fillColor = sung,
                    textAlign = textAlign,
                    maxLines = maxLines,
                    autoSize = autoSize,
                )
            } else {
                Text(
                    text = line.text,
                    style = style,
                    color = sung,
                    textAlign = textAlign,
                    maxLines = maxLines,
                    autoSize = autoSize,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun lineHeight(style: TextStyle): Dp = with(LocalDensity.current) { style.lineHeight.toDp() }

private fun lerp(start: Float, stop: Float, fraction: Float) = start + (stop - start) * fraction

/** What only the player has fading; the parts moving, what only the lyrics have fading with them. */
private const val FADE_MS = 200
private const val MORPH_MS = 400

/** How small the artwork goes as it leaves, and starts as it comes. */
private const val SHRUNK_SCALE = 0.6f

private val TITLE_GAP = 4.dp

/** Clear of the navigation, for a thumb to take the seek bar without catching it. */
private val MINI_BAR_BOTTOM_GAP = 16.dp

/** How much of the small seek bar's height fades at its foot. */
private const val FOOT_FADE_SHARE = 0.3f

private const val LYRIC_MS = 300

/** The line over the title, by which the baseline profile generator opens the lyrics. */
private const val LYRIC_LINE_TAG = "lyric_line"

/** Another track's title fading in over the last one's, in the lyrics. */
private const val TRACK_FADE_MS = 300

/** The line changes this early, half its motion: the next line arrives as it is sung. */
private const val LYRIC_LEAD_MS = 150L

/** Up to two lines over the title; longer, smaller, down to a size still read at a glance. */
private val LyricAutoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 16.sp, stepSize = 0.5.sp)

/** The lines to come, and the words yet to be sung, as faded as the lyrics show them. */
private const val UPCOMING_ALPHA = 0.4f

private val CONTROLS_HEIGHT = 72.dp
private val BOTTOM_ROW_HEIGHT = 48.dp
