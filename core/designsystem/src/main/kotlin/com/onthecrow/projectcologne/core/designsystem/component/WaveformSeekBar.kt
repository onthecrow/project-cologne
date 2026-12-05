package com.onthecrow.projectcologne.core.designsystem.component

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.designsystem.util.formatPlaybackTime
import com.onthecrow.projectcologne.core.designsystem.util.rememberSmoothPosition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** How a [WaveformSeekBar] is shown. */
enum class WaveformSeekBarMode {
    /** The player's: tall bars, mirrored round the middle, with the elapsed and total time under them. */
    Full,

    /** Small: the full bars' top half, cut off at its bottom edge, no times. */
    Compact,
}

/**
 * The track's progress as its waveform: rounded bars, one for each stretch of the track, taller the
 * louder the stretch ([levels], loudness in decibels scaled 0 to 1, evenly through the track; drawn with
 * its contrast drawn out, see [WaveformContrast]), what has played in [playedColor] and the rest faded.
 *
 * The bars start as dots, stay so a moment, then grow evenly to their heights once [levels] are known.
 * Another track ([trackKey]): they shrink evenly to dots, rest there a moment (longer if the new track's
 * levels aren't read yet), and grow evenly to the new heights.
 *
 * Dragged across, it seeks: the caller shows the dragged position as [positionMs] through [onSeek] and
 * seeks on [onSeekFinish]. In [WaveformSeekBarMode.Full] a tap seeks too; in [WaveformSeekBarMode.Compact]
 * a tap is left to what it sits in. While [isAdvancing] the progress moves on evenly between the reports
 * of [positionMs].
 */
@Composable
fun WaveformSeekBar(
    levels: FloatArray?,
    trackKey: Any?,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onSeekFinish: (Long) -> Unit,
    modifier: Modifier = Modifier,
    mode: WaveformSeekBarMode = WaveformSeekBarMode.Full,
    isAdvancing: Boolean = false,
    enabled: Boolean = true,
    playedColor: Color = MaterialTheme.colorScheme.primary,
    restColor: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    when (mode) {
        WaveformSeekBarMode.Full -> Column(modifier = modifier) {
            WaveformBars(levels, trackKey, positionMs, durationMs, onSeek, onSeekFinish, mode, isAdvancing, enabled, playedColor, restColor)
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = formatPlaybackTime(positionMs), style = MaterialTheme.typography.labelMedium)
                Text(
                    text = if (durationMs > 0) formatPlaybackTime(durationMs) else "--:--",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        WaveformSeekBarMode.Compact ->
            WaveformBars(levels, trackKey, positionMs, durationMs, onSeek, onSeekFinish, mode, isAdvancing, enabled, playedColor, restColor, modifier)
    }
}

@Composable
private fun WaveformBars(
    levels: FloatArray?,
    trackKey: Any?,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onSeekFinish: (Long) -> Unit,
    mode: WaveformSeekBarMode,
    isAdvancing: Boolean,
    enabled: Boolean,
    playedColor: Color,
    restColor: Color,
    modifier: Modifier = Modifier,
) {
    val look = if (mode == WaveformSeekBarMode.Full) FullLook else CompactLook
    val smoothPosition = rememberSmoothPosition(positionMs, isAdvancing)
    // The levels drawn, and how far the bars are grown to them: 0, dots.
    var shown by remember { mutableStateOf<FloatArray?>(null) }
    var growth by remember { mutableFloatStateOf(0f) }
    val latestLevels by rememberUpdatedState(levels)
    LaunchedEffect(trackKey) {
        val newLevels = snapshotFlow { latestLevels }.filterNotNull()
        // Another track's bars down to dots, evenly, as far as they were up.
        if (shown != null && growth > 0f) {
            Animatable(growth).animateTo(0f, tween((SHRINK_MS * growth).toInt(), easing = LinearEasing)) { growth = value }
        }
        growth = 0f
        // Dots a moment, and until the levels are read.
        delay(DOTS_MS)
        shown = newLevels.first()
        Animatable(0f).animateTo(1f, tween(GROW_MS, easing = LinearEasing)) { growth = value }
        // Read again later for the same track: swapped in as they are.
        newLevels.collect { shown = it }
    }
    val rise = growth
    val duration by rememberUpdatedState(durationMs)
    val seek by rememberUpdatedState(onSeek)
    val seekFinish by rememberUpdatedState(onSeekFinish)
    val canSeek = enabled && durationMs > 0

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(look.touchHeight)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = positionMs.toFloat(),
                    range = 0f..durationMs.coerceAtLeast(1).toFloat(),
                )
                if (canSeek) {
                    setProgress { target ->
                        val at = target.toLong().coerceIn(0, durationMs)
                        seek(at)
                        seekFinish(at)
                        true
                    }
                } else {
                    disabled()
                }
            }
            .then(
                if (!canSeek) {
                    Modifier
                } else {
                    Modifier
                        .pointerInput(mode) {
                            fun at(x: Float): Long = ((x / size.width).coerceIn(0f, 1f) * duration).toLong()
                            var dragged = 0L
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    dragged = at(offset.x)
                                    seek(dragged)
                                },
                                onDragEnd = { seekFinish(dragged) },
                                onDragCancel = { seekFinish(dragged) },
                            ) { change, _ ->
                                change.consume()
                                dragged = at(change.position.x)
                                seek(dragged)
                            }
                        }
                        .then(
                            if (mode == WaveformSeekBarMode.Full) {
                                Modifier.pointerInput(Unit) {
                                    detectTapGestures { offset ->
                                        val at = ((offset.x / size.width).coerceIn(0f, 1f) * duration).toLong()
                                        seek(at)
                                        seekFinish(at)
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                },
            )
            .drawWithCache {
                val barWidth = look.barWidth.toPx()
                val gap = look.gap.toPx()
                val maxHeight = look.barsHeight.toPx()
                val bars = Path()
                val count = ((size.width + gap) / (barWidth + gap)).toInt().coerceAtLeast(1)
                // What is left over, shared out on both sides.
                val start = (size.width - (count * barWidth + (count - 1) * gap)) / 2
                val heights = shown?.let { WaveformContrast.bars(it, count) }
                for (bar in 0 until count) {
                    val level = heights?.get(bar) ?: 0f
                    val height = barWidth + (maxHeight - barWidth) * level * rise
                    val left = start + bar * (barWidth + gap)
                    val top = when (mode) {
                        WaveformSeekBarMode.Full -> (size.height - height) / 2
                        // The full bars' top half: centred on the bottom edge, the rest below it, cut off.
                        WaveformSeekBarMode.Compact -> size.height - height / 2
                    }
                    bars.addRoundRect(RoundRect(left, top, left + barWidth, top + height, CornerRadius(barWidth / 2)))
                }
                onDrawBehind {
                    clipRect {
                        drawPath(bars, restColor)
                        val progress = if (duration > 0) (smoothPosition.value / duration).coerceIn(0f, 1f) else 0f
                        clipRect(right = size.width * progress) { drawPath(bars, playedColor) }
                    }
                }
            },
    )
}

/** A mode's sizes: its bars, the gaps between them, how tall they reach, and the height that takes touches. */
private class Look(val barWidth: Dp, val gap: Dp, val barsHeight: Dp, val touchHeight: Dp)

/**
 * Measured from the design: a bar every 5.77 dp, twice as wide as the gap after it, alike in both modes;
 * the tallest 59.3 dp; the compact one shows the same bars' top half.
 */
private val BarWidth = 3.85.dp
private val Gap = 1.92.dp

/** No room round the bars: the times right under them. */
private val FullLook = Look(barWidth = BarWidth, gap = Gap, barsHeight = 59.3.dp, touchHeight = 59.3.dp)

/** The full one's top half, standing on the bottom edge, with a little room above to put a finger on. */
private val CompactLook = Look(barWidth = BarWidth, gap = Gap, barsHeight = 59.3.dp, touchHeight = 32.dp)

/** All even: down to dots, dots a while, up again. */
private const val SHRINK_MS = 250
private const val DOTS_MS = 250L
private const val GROW_MS = 300

@Preview(showBackground = true)
@Composable
private fun WaveformSeekBarPreview() {
    val levels = FloatArray(600) { (0.35f + 0.45f * abs(sin(it * PI.toFloat() / 37f)) + 0.2f * abs(sin(it * 0.7f))).coerceAtMost(1f) }
    CologneTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            WaveformSeekBar(levels = levels, trackKey = 1, positionMs = 152_000, durationMs = 289_000, onSeek = {}, onSeekFinish = {})
            Spacer(Modifier.height(32.dp))
            WaveformSeekBar(
                levels = levels,
                trackKey = 1,
                positionMs = 200_000,
                durationMs = 289_000,
                onSeek = {},
                onSeekFinish = {},
                mode = WaveformSeekBarMode.Compact,
            )
        }
    }
}
