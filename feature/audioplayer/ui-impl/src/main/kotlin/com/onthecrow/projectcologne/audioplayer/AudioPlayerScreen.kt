package com.onthecrow.projectcologne.audioplayer

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import android.graphics.Bitmap
import com.onthecrow.projectcologne.core.designsystem.util.rememberSmoothPosition
import com.onthecrow.projectcologne.audioplayer.lyrics.FillingText
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.audioplayer.lyrics.currentLyric
import androidx.compose.foundation.clickable
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.audioplayer.ui.R
import com.onthecrow.projectcologne.core.designsystem.component.PlaybackControlsView
import com.onthecrow.projectcologne.core.designsystem.component.RecordSleeveView
import com.onthecrow.projectcologne.core.designsystem.component.pressScale
import com.onthecrow.projectcologne.core.designsystem.component.SleeveTrack
import com.onthecrow.projectcologne.core.designsystem.component.WaveformSeekBar
import com.onthecrow.projectcologne.core.designsystem.component.CassetteView
import com.onthecrow.projectcologne.core.designsystem.component.VinylRecordView
import com.onthecrow.projectcologne.core.playback.ArtworkStyle
import com.onthecrow.projectcologne.core.playback.AudioFormatInfo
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
    // An experiment: the cover, blurred past its pixels, behind the whole screen, under the screen's colour.
    Box(modifier = modifier) {
        CoverBackground(state.artwork)
        Scaffold(
            containerColor = Color.Transparent,
            // Not derived from a transparent container: that gives none, and the text falls back to black.
            contentColor = MaterialTheme.colorScheme.onSurface,
            topBar = {
                TopAppBar(
                    title = {},
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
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
                        .padding(start = 24.dp, end = 24.dp, top = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val artworkModifier = Modifier.widthIn(max = 360.dp)
                    // The artwork in the middle of the room the rest leaves.
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        // A new style needs a view here.
                        when (state.artworkStyle) {
                            ArtworkStyle.Cover -> CoverArtView(artwork = state.artwork, modifier = artworkModifier)
                            ArtworkStyle.Vinyl -> HandTurnedRecord(state, onEvent, artworkModifier)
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
                            ArtworkStyle.Sleeve -> {
                                val color = state.artworkColor ?: MaterialTheme.colorScheme.primary
                                RecordSleeveView(
                                    track = remember(state.uri, state.artwork, color) { SleeveTrack(state.uri, state.artwork, color) },
                                    positionMs = state.shownPositionMs,
                                    durationMs = state.durationMs,
                                    isAdvancing = state.isAdvancing,
                                    direction = state.trackDirection,
                                    // Paused, the record goes back into its sleeve.
                                    isRecordOut = state.isPlaying && !state.hasFailed,
                                    record = { track, isLive, modifier ->
                                        if (isLive) {
                                            HandTurnedRecord(state, onEvent, modifier, artwork = track.artwork, color = track.color, elevation = 0.dp)
                                        } else {
                                            // In a sleeve flying away: still.
                                            VinylRecordView(
                                                isSpinning = false,
                                                artwork = track.artwork,
                                                seed = track.key.hashCode(),
                                                color = track.color,
                                                holeColor = MaterialTheme.colorScheme.surface,
                                                elevation = 0.dp,
                                                modifier = modifier,
                                            )
                                        }
                                    },
                                    // Wider than the others: the record sticks out of the sleeve.
                                    modifier = Modifier.widthIn(max = 480.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(32.dp))
                    CurrentLyricView(
                        lyrics = state.lyrics,
                        positionMs = state.shownPositionMs,
                        isAdvancing = state.isAdvancing,
                        onClick = { onEvent(AudioPlayerEvent.OnLyricsClick) },
                    )
                    Spacer(Modifier.height(8.dp))
                    // Every block under the artwork as tall whatever it holds, so the artwork, centred in
                    // what is left, never moves: the lyric line, the title, the seek bar, the controls, the
                    // bottom row.
                    // Shown once the tags are read, not the file's name first; one line each, cut in the
                    // middle if long, so the start and the end both show. Two lines tall, artist or not.
                    val density = LocalDensity.current
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(
                                with(density) {
                                    MaterialTheme.typography.titleLarge.lineHeight.toDp() + MaterialTheme.typography.bodyLarge.lineHeight.toDp()
                                } + 4.dp,
                            ),
                    ) {
                        Text(
                            text = if (state.isTitleKnown) state.title else "",
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                        )
                        Text(
                            text = if (state.isTitleKnown) state.artist.orEmpty() else "",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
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
                        modifier = Modifier.fillMaxWidth(),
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
                        modifier = Modifier.height(CONTROLS_HEIGHT),
                    )
                    Spacer(Modifier.height(16.dp))
                    val error = when {
                        state.hasFailed -> listOfNotNull(stringResource(R.string.audioplayer_error), state.errorMessage).joinToString("\n")
                        else -> state.errorMessage
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(BOTTOM_ROW_HEIGHT),
                    ) {
                        // What the track is, at the bottom on the left: "FLAC · 44.1 kHz · 1024 kbps"; what
                        // went wrong in its place, one line, when something did.
                        Text(
                            text = error?.replace('\n', ' ') ?: state.audioFormat?.let(::describe).orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.hasFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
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
                // Over the artwork: debug builds only.
                state.debugInfo?.let { info ->
                    PlaybackDebugOverlay(info = info, modifier = Modifier.padding(8.dp))
                }
            }
        }
    }
}

/**
 * [artwork] filling the screen, cropped to it, blurred so its low resolution doesn't show, under the
 * screen's colour, mostly: a tint of the cover. Changes cross-fade. The screen's colour alone without one.
 * Blurred twice over: drawn from a few dozen pixels, smoothed up, then blurred where the system can (12+).
 */
@Composable
private fun CoverBackground(artwork: ImageBitmap?) {
    val background = MaterialTheme.colorScheme.surface
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
    ) {
        Crossfade(targetState = artwork, animationSpec = tween(BACKGROUND_FADE_MS), label = "background") { cover ->
            if (cover != null) {
                val small = remember(cover) { cover.shrunk(BACKGROUND_PIXELS) }
                Image(
                    bitmap = small,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(BACKGROUND_BLUR, BlurredEdgeTreatment.Rectangle),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(background.copy(alpha = BACKGROUND_TINT)),
        )
    }
}

/** This, at most [pixels] on its longer side; as it is if it can't be scaled. */
private fun ImageBitmap.shrunk(pixels: Int): ImageBitmap = runCatching {
    val bitmap = asAndroidBitmap()
    val scale = pixels.toFloat() / maxOf(bitmap.width, bitmap.height)
    if (scale >= 1f) return this
    Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * scale).roundToInt().coerceAtLeast(1),
        (bitmap.height * scale).roundToInt().coerceAtLeast(1),
        true,
    ).asImageBitmap()
}.getOrDefault(this)

private const val BACKGROUND_PIXELS = 160
private val BACKGROUND_BLUR = 10.dp
private const val BACKGROUND_TINT = 0.9f
private const val BACKGROUND_FADE_MS = 600

/**
 * The line of the song being sung, one at a time over the title: the next rises from below as the last
 * goes up and out. Before the singing the first line, after it the last; "♪" in a break. With timed words
 * it fills in word by word as they are sung, as on the lyrics screen. Only for a timed text; a tap opens
 * the lyrics.
 */
@Composable
private fun CurrentLyricView(lyrics: Lyrics?, positionMs: Long, isAdvancing: Boolean, onClick: () -> Unit) {
    // Smooth between the player's reports, for the words to fill evenly and the lines to change on time.
    val position = rememberSmoothPosition(positionMs, isAdvancing)
    val latestLyrics by rememberUpdatedState(lyrics)
    // The line as the music has got, a little ahead: the next one is in its place as it is sung, not
    // after. Read every frame, but only a new line changes anything.
    val current by remember { derivedStateOf { currentLyric(latestLyrics, position.value.toLong() + LYRIC_LEAD_MS) } }
    // Always two lines tall, empty without a timed text: nothing under it moves as one comes or goes.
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
        modifier = Modifier
            .fillMaxWidth()
            // Two lines tall whatever the line: the title under it stays put.
            .height(with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() } * 2)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) { line ->
        val words = line?.words
        if (line != null && words != null) {
            FillingText(
                text = line.text,
                words = words,
                endMs = line.endMs,
                position = position,
                style = MaterialTheme.typography.bodyLarge,
                weight = null,
                baseColor = MaterialTheme.colorScheme.primary.copy(alpha = UNSUNG_ALPHA),
                fillColor = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                autoSize = LyricAutoSize,
            )
        } else {
            Text(
                text = line?.text.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                autoSize = LyricAutoSize,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private const val LYRIC_MS = 300

private val CONTROLS_HEIGHT = 72.dp
private val BOTTOM_ROW_HEIGHT = 48.dp

/** The line changes this early, half its motion: the next line arrives as it is sung. */
private const val LYRIC_LEAD_MS = 150L

/** Up to two lines; longer, smaller, down to a size still read at a glance. */
private val LyricAutoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 16.sp, stepSize = 0.5.sp)

/** The words of the line yet to be sung, faded. */
private const val UNSUNG_ALPHA = 0.45f

/** An icon button that shrinks when pressed and comes back, as the player's other buttons. */
@Composable
private fun PressedIconButton(icon: Int, description: Int, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    IconButton(onClick = onClick, interactionSource = interactions, modifier = Modifier.pressScale(interactions)) {
        Icon(painter = painterResource(icon), contentDescription = stringResource(description))
    }
}

/** The codec, the sample rate in kHz and the bitrate in kbps, as many as are known, a dot between. */
internal fun describe(format: AudioFormatInfo): String = listOfNotNull(
    format.codec,
    format.sampleRateHz?.let { hz ->
        val khz = hz / 1000.0
        // 44.1, 48, 88.2, 96: a decimal only where there is one.
        (if (hz % 1000 == 0) "${hz / 1000}" else String.format(Locale.ROOT, "%.1f", khz)) + " kHz"
    },
    format.bitrate?.let { bitrate -> "${(bitrate + 500) / 1000} kbps" },
).joinToString(" · ")

/**
 * The record with the cover on its label, turning as the music plays, and turned by hand: the music goes
 * as far as the finger, and sounds so. [artwork] and [color], the label's, are the track's unless given.
 */
@Composable
private fun HandTurnedRecord(
    state: AudioPlayerState,
    onEvent: (AudioPlayerEvent) -> Unit,
    modifier: Modifier,
    artwork: ImageBitmap? = state.artwork,
    color: Color = state.artworkColor ?: MaterialTheme.colorScheme.primary,
    elevation: Dp = 16.dp,
) {
    // Where the music was when a finger took the record.
    var handTurnStart by remember { mutableStateOf<Long?>(null) }
    VinylRecordView(
        isSpinning = isRecordSpinning(state),
        artwork = artwork,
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
        color = color,
        holeColor = MaterialTheme.colorScheme.surface,
        elevation = elevation,
        modifier = modifier,
    )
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
        ArtworkStyle.Sleeve -> R.string.audioplayer_style_sleeve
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
                audioFormat = AudioFormatInfo("APE", 44_100, 980_000),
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
