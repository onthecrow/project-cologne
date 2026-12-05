package com.onthecrow.projectcologne.library.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.component.WaveformSeekBar
import com.onthecrow.projectcologne.core.designsystem.component.WaveformSeekBarMode
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.library.model.NowPlaying
import kotlin.math.abs
import kotlin.math.sin
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

/**
 * The audio that plays in the background: a tap opens its player. Along its bottom the progress, as the
 * track's waveform ([levels]), dragged across to seek; [seekPositionMs] is where it is while it is.
 */
@Composable
internal fun NowPlayingBarView(
    nowPlaying: NowPlaying,
    onClick: (NowPlaying) -> Unit,
    onToggleClick: (NowPlaying) -> Unit,
    onSeek: (Long) -> Unit,
    onSeekFinish: (Long) -> Unit,
    modifier: Modifier = Modifier,
    levels: FloatArray? = null,
    seekPositionMs: Long? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier
                .clickable { onClick(nowPlaying) }
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painter = painterResource(DesignR.drawable.ic_music_note), contentDescription = null)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    // Shown once the tags are read, not the file's name first; cut in the middle if
                    // long. Always two lines tall: nothing moves.
                    Text(
                        text = if (nowPlaying.isTitleKnown) nowPlaying.title else "",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                    Text(
                        text = if (nowPlaying.isTitleKnown) nowPlaying.artist.orEmpty() else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                }
                IconButton(onClick = { onToggleClick(nowPlaying) }) {
                    Icon(
                        painter = painterResource(if (nowPlaying.isPlaying) DesignR.drawable.ic_pause else DesignR.drawable.ic_play),
                        contentDescription = stringResource(
                            if (nowPlaying.isPlaying) DesignR.string.designsystem_pause else DesignR.string.designsystem_play,
                        ),
                    )
                }
            }
            WaveformSeekBar(
                levels = levels,
                trackKey = nowPlaying.uri,
                positionMs = seekPositionMs ?: nowPlaying.positionMs,
                durationMs = nowPlaying.durationMs,
                onSeek = onSeek,
                onSeekFinish = onSeekFinish,
                mode = WaveformSeekBarMode.Compact,
                isAdvancing = nowPlaying.isAdvancing && seekPositionMs == null,
                enabled = nowPlaying.isSeekable,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

@Preview
@Composable
private fun NowPlayingBarViewPreview() {
    CologneTheme {
        NowPlayingBarView(
            nowPlaying = NowPlaying("uri", "Track 01.flac", "Artist", isPlaying = true, positionMs = 100_000, durationMs = 240_000),
            onClick = {},
            onToggleClick = {},
            onSeek = {},
            onSeekFinish = {},
            levels = FloatArray(600) { 0.3f + 0.7f * abs(sin(it / 9f)) },
        )
    }
}
