package com.onthecrow.projectcologne.core.playback.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowColumn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo

private val Background = Color(0xCC000000)
private val LabelColor = Color(0xFF9AA4B2)
private val ValueColor = Color(0xFFE8EAED)
private val TitleColor = Color(0xFF7FD3FF)
private val WarningColor = Color(0xFFFFB74D)
private val TextStyleMono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, lineHeight = 12.sp)

/**
 * The player's internals over the picture. Only the "DEBUG" header takes taps: it folds the overlay and
 * back, and the fold survives rotation. The rest lets touches through to the controls underneath, and
 * the sections flow into more columns when the height runs out (landscape). Keeps its own dark colours,
 * since it draws on any background.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackDebugOverlay(
    info: PlaybackDebugInfo,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val warnings = info.sections.sumOf { section -> section.rows.count { it.isWarning } }
    Column(modifier = modifier) {
        Text(
            text = (if (expanded) "DEBUG ▾" else "DEBUG ▸") + if (warnings > 0) "  ⚠ $warnings" else "",
            style = TextStyleMono.copy(fontWeight = FontWeight.Bold),
            color = if (warnings > 0) WarningColor else TitleColor,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Background)
                .clickable { expanded = !expanded }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
        if (expanded) {
            FlowColumn(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Background)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                info.sections.forEach { section ->
                    Column(modifier = Modifier.widthIn(max = 264.dp)) { SectionView(section) }
                }
            }
        }
    }
}

@Composable
private fun SectionView(section: PlaybackDebugInfo.Section) {
    Text(
        text = section.title.uppercase(),
        style = TextStyleMono.copy(fontWeight = FontWeight.Bold),
        color = TitleColor,
        modifier = Modifier.padding(top = 4.dp),
    )
    section.rows.forEach { row ->
        Row {
            Text(
                text = row.label,
                style = TextStyleMono,
                color = if (row.isWarning) WarningColor else LabelColor,
                modifier = Modifier.width(80.dp),
            )
            Text(
                text = row.value,
                style = TextStyleMono,
                color = if (row.isWarning) WarningColor else ValueColor,
            )
        }
    }
}

@Preview
@Composable
private fun PlaybackDebugOverlayPreview() {
    PlaybackDebugOverlay(
        info = PlaybackDebugInfo(
            listOf(
                PlaybackDebugInfo.Section(
                    "Source",
                    listOf(
                        PlaybackDebugInfo.Row("Container", "FFmpeg libavformat (asf)"),
                        PlaybackDebugInfo.Row("MediaCodec", "off for this file", isWarning = true),
                    ),
                ),
                PlaybackDebugInfo.Section(
                    "Video",
                    listOf(
                        PlaybackDebugInfo.Row("Codec", "video/x-ffmpeg (wmv2)"),
                        PlaybackDebugInfo.Row("Decoder", "ffmpeg (wmv2) (FFmpeg, software)"),
                        PlaybackDebugInfo.Row("Dropped", "3 (max 2 in a row)", isWarning = true),
                    ),
                ),
            ),
        ),
    )
}
