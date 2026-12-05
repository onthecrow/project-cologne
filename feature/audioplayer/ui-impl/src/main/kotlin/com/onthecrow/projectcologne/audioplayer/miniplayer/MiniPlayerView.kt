package com.onthecrow.projectcologne.audioplayer.miniplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.audioplayer.ArtworkModel
import com.onthecrow.projectcologne.audioplayer.ArtworkView
import com.onthecrow.projectcologne.core.playback.ArtworkStyle
import com.onthecrow.projectcologne.core.designsystem.component.FloatingSurface
import com.onthecrow.projectcologne.core.designsystem.component.TransportControlsView
import com.onthecrow.projectcologne.core.designsystem.component.WaveformSeekBar
import com.onthecrow.projectcologne.core.designsystem.component.WaveformSeekBarMode
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import kotlin.math.abs
import kotlin.math.sin

/**
 * Where the parts of the player made small stand: [artwork] on the left, [title] beside it taking what is
 * left, [transport] on the right, and [seekBar] under them across, given its place as a modifier. The one
 * layout of it: the small player over other screens ([MiniPlayerView]) and the lyrics screen's foot both
 * fill it, each with its own parts.
 */
@Composable
internal fun MiniPlayerLayout(
    artwork: @Composable () -> Unit,
    title: @Composable BoxScope.() -> Unit,
    transport: @Composable () -> Unit,
    seekBar: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 12.dp),
        ) {
            artwork()
            Spacer(Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart, content = title)
            transport()
        }
        seekBar(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp),
        )
    }
}

/** How big the cover of the small player is: as tall as its line. */
internal val MiniPlayerArtworkSize: Dp = 56.dp

/**
 * The player made small, over other screens: [MiniPlayerLayout] on a floating card with rounded corners,
 * its seek bar cut off at the card's bottom edge, no fade. A tap anywhere else opens the player.
 */
@Composable
internal fun MiniPlayerView(
    /** As the player shows it, in its style, small. */
    artwork: ArtworkModel,
    title: String,
    artist: String,
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    /** Whose waveform [levels] is: another one's bars shrink away and the new ones grow. */
    trackKey: Any?,
    levels: FloatArray?,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onSeekFinish: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isAdvancing: Boolean = false,
    isSeekable: Boolean = true,
) {
    FloatingSurface(shape = RoundedCornerShape(CORNER), modifier = modifier.fillMaxWidth()) {
        MiniPlayerLayout(
            artwork = {
                ArtworkView(
                    model = artwork,
                    modifier = Modifier.height(MiniPlayerArtworkSize),
                    sleeveModifier = Modifier.height(MiniPlayerArtworkSize),
                    isSmall = true,
                )
            },
            title = { MiniTitle(title, artist) },
            transport = {
                TransportControlsView(
                    isPlaying = isPlaying,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    onPlayPauseClick = onPlayPauseClick,
                    onPreviousClick = onPreviousClick,
                    onNextClick = onNextClick,
                    compact = true,
                )
            },
            seekBar = { place ->
                WaveformSeekBar(
                    levels = levels,
                    trackKey = trackKey,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onSeek = onSeek,
                    onSeekFinish = onSeekFinish,
                    mode = WaveformSeekBarMode.Compact,
                    isAdvancing = isAdvancing,
                    enabled = isSeekable,
                    modifier = place,
                )
            },
            modifier = Modifier.clickable(onClick = onClick),
        )
    }
}

/** One line each, cut in the middle if long, so the start and the end both show. */
@Composable
private fun MiniTitle(title: String, artist: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
        Text(
            text = artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
    }
}

private val CORNER = 24.dp

@Preview
@Composable
private fun MiniPlayerViewPreview() {
    CologneTheme {
        MiniPlayerView(
            artwork = ArtworkModel(
                style = ArtworkStyle.Sleeve, uri = "1", title = "Tier", artist = "Rammstein", artwork = null, color = null,
                positionMs = 30_000, durationMs = 240_000, isAdvancing = false, isPlaying = false, isBuffering = false,
                hasFailed = false, isSeekable = true,
            ),
            title = "Tier",
            artist = "Rammstein",
            isPlaying = false,
            hasPrevious = true,
            hasNext = true,
            onClick = {},
            onPlayPauseClick = {},
            onPreviousClick = {},
            onNextClick = {},
            trackKey = 1,
            levels = FloatArray(600) { 0.3f + 0.7f * abs(sin(it / 9f)) },
            positionMs = 30_000,
            durationMs = 240_000,
            onSeek = {},
            onSeekFinish = {},
            modifier = Modifier.padding(12.dp),
        )
    }
}
