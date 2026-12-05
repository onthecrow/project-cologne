package com.onthecrow.projectcologne.audioplayer

import android.graphics.Bitmap
import com.onthecrow.projectcologne.core.playback.PlaylistSource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.foundation.layout.width
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.audioplayer.ui.R
import com.onthecrow.projectcologne.core.designsystem.component.RecordSleeveView
import com.onthecrow.projectcologne.core.designsystem.component.pressScale
import com.onthecrow.projectcologne.core.designsystem.component.SleeveTrack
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
    /** The lyrics screen's own part, shown over the player shrunk. */
    lyricsContent: LyricsContentSlot = { _, _, _ -> },
) {
    // An experiment: the cover, blurred past its pixels, behind the whole screen, under the screen's colour.
    Box(modifier = modifier) {
        CoverBackground(state.artwork)
        Scaffold(
            containerColor = Color.Transparent,
            // Not derived from a transparent container: that gives none, and the text falls back to black.
            contentColor = MaterialTheme.colorScheme.onSurface,
            topBar = {
                CenterAlignedTopAppBar(
                    // Where the playlist was started from, in the middle, as players say it.
                    title = {
                        state.playlistSource?.let { source ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stringResource(R.string.audioplayer_playing_from),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = stringResource(
                                        when (source) {
                                            PlaylistSource.Library -> R.string.audioplayer_source_library
                                            PlaylistSource.File -> R.string.audioplayer_source_file
                                        },
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    },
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
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.audioplayer_online_lyrics)) },
                                trailingIcon = { Checkbox(checked = state.isOnlineLyricsLookupEnabled, onCheckedChange = null) },
                                onClick = { onEvent(AudioPlayerEvent.OnOnlineLyricsLookupToggle(!state.isOnlineLyricsLookupEnabled)) },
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
                PlayerLayouts(state, onEvent, lyricsContent)
                // Over the artwork: debug builds only.
                state.debugInfo?.let { info ->
                    PlaybackDebugOverlay(info = info, modifier = Modifier.padding(8.dp))
                }
            }
        }
    }
    // Back from the lyrics: the player as it was, the same way back.
    BackHandler(enabled = state.isLyricsMode) { onEvent(AudioPlayerEvent.OnLyricsModeExit) }
}

/** What the artwork shows, in whichever style: the player's own, and the small player's over other screens. */
internal data class ArtworkModel(
    val style: ArtworkStyle,
    /** The track: its record, sleeve and tape are its own. */
    val uri: String,
    val title: String,
    val artist: String?,
    val artwork: ImageBitmap?,
    /** The colour [artwork] is themed by; null without one. */
    val color: Color?,
    val positionMs: Long,
    val durationMs: Long,
    /** The position moves on by itself. */
    val isAdvancing: Boolean,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val hasFailed: Boolean,
    val isSeekable: Boolean,
    /** Where the record is held by hand, while it is. */
    val handPositionMs: Long? = null,
    /** Which way the last change of track went: 1 on to the next, -1 back. */
    val trackDirection: Int = 1,
)

internal fun AudioPlayerState.toArtworkModel(): ArtworkModel = ArtworkModel(
    style = artworkStyle,
    uri = uri,
    title = title,
    artist = artist,
    artwork = artwork,
    color = artworkColor,
    positionMs = shownPositionMs,
    durationMs = durationMs,
    isAdvancing = isAdvancing,
    isPlaying = isPlaying,
    isBuffering = isBuffering,
    hasFailed = hasFailed,
    isSeekable = isSeekable,
    handPositionMs = seekPositionMs?.takeIf { isSeekByHand },
    trackDirection = trackDirection,
)

/**
 * The artwork in the style chosen: the cover, the record, the cassette or the sleeve, at whatever size.
 * With [onHandTurn] the record turns by hand, the music going to where it is turned to; [onHandRelease]
 * with where it was let go.
 */
@Composable
internal fun ArtworkView(
    model: ArtworkModel,
    modifier: Modifier,
    sleeveModifier: Modifier,
    /** Small, beside other things: changing track, the sleeves fly only a little, fading. */
    isSmall: Boolean = false,
    onHandTurn: ((Long) -> Unit)? = null,
    onHandRelease: ((Long) -> Unit)? = null,
) {
    // A new style needs a view here.
    when (model.style) {
        ArtworkStyle.Cover -> CoverArtView(artwork = model.artwork, modifier = modifier)
        ArtworkStyle.Vinyl -> HandTurnedRecord(model, onHandTurn, onHandRelease, modifier)
        ArtworkStyle.Cassette -> CassetteView(
            positionMs = model.positionMs,
            durationMs = model.durationMs,
            isAdvancing = model.isAdvancing,
            artwork = model.artwork,
            // Written on it as people did: who and what, else the file's name.
            title = listOfNotNull(model.artist, model.title).joinToString(" — "),
            color = model.color ?: MaterialTheme.colorScheme.primary,
            modifier = modifier,
        )
        ArtworkStyle.Sleeve -> {
            val color = model.color ?: MaterialTheme.colorScheme.primary
            RecordSleeveView(
                track = remember(model.uri, model.artwork, color) { SleeveTrack(model.uri, model.artwork, color) },
                positionMs = model.positionMs,
                durationMs = model.durationMs,
                isAdvancing = model.isAdvancing,
                direction = model.trackDirection,
                // Paused, the record goes back into its sleeve.
                isRecordOut = model.isPlaying && !model.hasFailed,
                record = { track, isLive, recordModifier ->
                    if (isLive) {
                        HandTurnedRecord(
                            model, onHandTurn, onHandRelease, recordModifier,
                            artwork = track.artwork, color = track.color, elevation = 0.dp,
                        )
                    } else {
                        // In a sleeve flying away: still.
                        VinylRecordView(
                            isSpinning = false,
                            artwork = track.artwork,
                            seed = track.key.hashCode(),
                            color = track.color,
                            holeColor = MaterialTheme.colorScheme.surface,
                            elevation = 0.dp,
                            modifier = recordModifier,
                        )
                    }
                },
                flyDistance = if (isSmall) SMALL_SLEEVE_FLY else 1.5f,
                fadesInFlight = isSmall,
                // Wider than the others: the record sticks out of the sleeve.
                modifier = sleeveModifier,
            )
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

/** How far a small sleeve flies changing track, in its widths: near, not across the title beside it. */
private const val SMALL_SLEEVE_FLY = 0.4f
private val BACKGROUND_BLUR = 10.dp
private const val BACKGROUND_TINT = 0.9f
private const val BACKGROUND_FADE_MS = 600

/** An icon button that shrinks when pressed and comes back, as the player's other buttons. */
@Composable
internal fun PressedIconButton(icon: Int, description: Int, onClick: () -> Unit) {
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
    model: ArtworkModel,
    onHandTurn: ((Long) -> Unit)?,
    onHandRelease: ((Long) -> Unit)?,
    modifier: Modifier,
    artwork: ImageBitmap? = model.artwork,
    color: Color = model.color ?: MaterialTheme.colorScheme.primary,
    elevation: Dp = 16.dp,
) {
    // Where the music was when a finger took the record.
    var handTurnStart by remember { mutableStateOf<Long?>(null) }
    VinylRecordView(
        isSpinning = isRecordSpinning(model),
        artwork = artwork,
        labelText = listOfNotNull(model.artist, model.title).joinToString(" • "),
        seed = model.uri.hashCode(),
        // Turned by hand, the record goes with the hand; the slider leaves it playing.
        scrubPositionMs = model.handPositionMs,
        // An easter egg: the record turns by hand, as far as the finger goes, and the music with it.
        onHandTurn = if (onHandTurn != null && model.isSeekable) {
            { offsetMs ->
                val from = handTurnStart ?: model.positionMs.also { handTurnStart = it }
                val wanted = from + offsetMs
                val to = if (model.durationMs > 0) wanted.coerceIn(0, model.durationMs) else wanted.coerceAtLeast(0)
                onHandTurn(to)
                to - from
            }
        } else {
            null
        },
        onHandRelease = {
            handTurnStart = null
            onHandRelease?.invoke(model.positionMs)
        },
        playsOnRelease = model.isPlaying && !model.hasFailed,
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
private fun isRecordSpinning(model: ArtworkModel): Boolean {
    val isStalled by produceState(initialValue = false, model.isBuffering) {
        if (model.isBuffering) {
            delay(VISIBLE_STALL_MS)
            value = true
        } else {
            value = false
        }
    }
    return model.isPlaying && !model.hasFailed && model.handPositionMs == null && !isStalled
}

/** A stall shorter than this the record turns through. */
private const val VISIBLE_STALL_MS = 500L
