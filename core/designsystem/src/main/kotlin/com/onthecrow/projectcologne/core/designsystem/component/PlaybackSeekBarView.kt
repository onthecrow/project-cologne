package com.onthecrow.projectcologne.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.designsystem.util.formatPlaybackTime
import com.onthecrow.projectcologne.core.designsystem.util.rememberSmoothPosition

/**
 * The position slider with the elapsed and total time under it. While the thumb is dragged the caller
 * shows the dragged position as [positionMs] and seeks on [onSeekFinish]. While [isAdvancing] the thumb
 * moves on evenly between the reports of [positionMs]; the caller turns it off while the thumb is dragged.
 */
@Composable
fun PlaybackSeekBarView(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier,
    isAdvancing: Boolean = false,
    enabled: Boolean = true,
    contentColor: Color = LocalContentColor.current,
) {
    val smoothPositionMs by rememberSmoothPosition(positionMs, isAdvancing)
    Column(modifier = modifier) {
        Slider(
            value = smoothPositionMs.coerceIn(0f, durationMs.coerceAtLeast(0).toFloat()),
            onValueChange = { onSeek(it.toLong()) },
            onValueChangeFinished = onSeekFinish,
            valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
            enabled = enabled && durationMs > 0,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = formatPlaybackTime(positionMs), style = MaterialTheme.typography.labelMedium, color = contentColor)
            Text(
                text = if (durationMs > 0) formatPlaybackTime(durationMs) else "--:--",
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PlaybackSeekBarViewPreview() {
    CologneTheme {
        PlaybackSeekBarView(positionMs = 65_000, durationMs = 3_725_000, onSeek = {}, onSeekFinish = {})
    }
}
