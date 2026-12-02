package com.onthecrow.projectcologne.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.R
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme

/** Seek back, play or pause, seek forward. [isBuffering] puts a spinner around the middle button. */
@Composable
fun PlaybackControlsView(
    isPlaying: Boolean,
    isBuffering: Boolean,
    seekStepSeconds: Int,
    onPlayPauseClick: () -> Unit,
    onSeekBackClick: () -> Unit,
    onSeekForwardClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentColor: Color = LocalContentColor.current,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SeekButton(
            seconds = seekStepSeconds,
            forward = false,
            contentDescription = pluralStringResource(R.plurals.designsystem_seek_back, seekStepSeconds, seekStepSeconds),
            contentColor = contentColor,
            onClick = onSeekBackClick,
        )
        // As big with the spinner as without: buffering mustn't move anything around.
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
            FilledIconButton(onClick = onPlayPauseClick, modifier = Modifier.size(72.dp)) {
                Icon(
                    painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = stringResource(if (isPlaying) R.string.designsystem_pause else R.string.designsystem_play),
                    modifier = Modifier.size(36.dp),
                )
            }
            if (isBuffering) {
                CircularProgressIndicator(modifier = Modifier.size(84.dp), color = contentColor, strokeWidth = 3.dp)
            }
        }
        SeekButton(
            seconds = seekStepSeconds,
            forward = true,
            contentDescription = pluralStringResource(R.plurals.designsystem_seek_forward, seekStepSeconds, seekStepSeconds),
            contentColor = contentColor,
            onClick = onSeekForwardClick,
        )
    }
}

@Composable
private fun SeekButton(
    seconds: Int,
    forward: Boolean,
    contentDescription: String,
    contentColor: Color,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(56.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_replay),
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier
                    .size(44.dp)
                    // The same arrow, mirrored, is "forward".
                    .graphicsLayer { scaleX = if (forward) -1f else 1f },
            )
            Text(
                text = seconds.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                modifier = Modifier.graphicsLayer { translationY = 2.dp.toPx() },
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PlaybackControlsViewPreview() {
    CologneTheme {
        PlaybackControlsView(
            isPlaying = true,
            isBuffering = true,
            seekStepSeconds = 10,
            onPlayPauseClick = {},
            onSeekBackClick = {},
            onSeekForwardClick = {},
        )
    }
}
