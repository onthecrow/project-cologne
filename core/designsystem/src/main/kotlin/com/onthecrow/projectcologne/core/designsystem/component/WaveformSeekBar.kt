package com.onthecrow.projectcologne.core.designsystem.component

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
 * The bars start as dots and stay so a moment; then each grows evenly to its height as soon as its levels
 * are known: [levels] may come a part at a time, NaN where not read yet, and the bars grow as they come.
 * The bars already shown are drawn against those that come: they move to their new heights as evenly.
 * Another track ([trackKey]): they shrink evenly to dots, rest there a moment, and grow again so.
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
    // The bars' heights, each moving from where it was ([shownFrom], 0 when it first came) since [shownAt],
    // and the frame time to move by; as many bars as fit.
    var shown by remember { mutableStateOf<FloatArray?>(null) }
    var shownFrom by remember { mutableStateOf<FloatArray?>(null) }
    var shownAt by remember { mutableStateOf<LongArray?>(null) }
    var frameNanos by remember { mutableLongStateOf(0L) }
    var barCount by remember { mutableIntStateOf(0) }
    // How far the bars stand while another track's take their place: 0, dots.
    var standing by remember { mutableFloatStateOf(1f) }
    val latestLevels by rememberUpdatedState(levels)
    LaunchedEffect(trackKey) {
        // Another track's bars down to dots, evenly.
        if (shown != null && standing > 0f) {
            Animatable(standing).animateTo(0f, tween((SHRINK_MS * standing).toInt(), easing = LinearEasing)) { standing = value }
        }
        shown = null
        shownFrom = null
        shownAt = null
        standing = 1f
        // Dots a moment.
        delay(DOTS_MS)
        snapshotFlow { latestLevels?.let { levels -> barCount.takeIf { it > 0 }?.let { WaveformContrast.bars(levels, it) } } }
            .filterNotNull()
            .collect { newLevels ->
            val now = withFrameNanos { it }
            val levelsBefore = shown?.takeIf { it.size == newLevels.size }
            val fromBefore = shownFrom
            val atBefore = shownAt
            val from = FloatArray(newLevels.size)
            val at = LongArray(newLevels.size)
            for (i in newLevels.indices) {
                val was = if (levelsBefore != null && fromBefore != null && atBefore != null) {
                    levelAt(levelsBefore[i], fromBefore[i], atBefore[i], now)
                } else {
                    Float.NaN
                }
                when {
                    newLevels[i].isNaN() -> at[i] = NOT_YET
                    // Not shown yet: grows from a dot.
                    was.isNaN() -> at[i] = now
                    // Where it is: left to go on as it goes.
                    newLevels[i] == levelsBefore!![i] -> {
                        from[i] = fromBefore!![i]
                        at[i] = atBefore!![i]
                    }
                    // Moved: from where it stands now.
                    else -> {
                        from[i] = was
                        at[i] = now
                    }
                }
            }
            shownFrom = from
            shownAt = at
            shown = newLevels
        }
    }
    // Frames while a bar is moving.
    LaunchedEffect(shownAt) {
        val last = shownAt?.filter { it != NOT_YET }?.maxOrNull() ?: return@LaunchedEffect
        do {
            val now = withFrameNanos { it }
            frameNanos = now
        } while (now - last < GROW_NS)
    }
    val fall = standing
    val duration by rememberUpdatedState(durationMs)
    val seek by rememberUpdatedState(onSeek)
    val seekFinish by rememberUpdatedState(onSeekFinish)
    val canSeek = enabled && durationMs > 0
    val density = LocalDensity.current

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(look.touchHeight)
            .onSizeChanged { size ->
                with(density) {
                    val gap = look.gap.toPx()
                    barCount = ((size.width + gap) / (look.barWidth.toPx() + gap)).toInt().coerceAtLeast(1)
                }
            }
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
                val levelsNow = shown
                val levelsFrom = shownFrom
                val levelsAt = shownAt
                for (bar in 0 until count) {
                    var level = 0f
                    // NaN while any of its stretch isn't read: a dot till then.
                    if (levelsNow != null && levelsFrom != null && levelsAt != null && levelsNow.size == count) {
                        level = levelAt(levelsNow[bar], levelsFrom[bar], levelsAt[bar], frameNanos).takeIf { !it.isNaN() } ?: 0f
                    }
                    val height = barWidth + (maxHeight - barWidth) * level * fall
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

/** How high a level moving from [from] to [level] since [at] stands at [now]; NaN when it isn't read. */
private fun levelAt(level: Float, from: Float, at: Long, now: Long): Float {
    if (level.isNaN() || at == NOT_YET) return Float.NaN
    val moved = ((now - at).toFloat() / GROW_NS).coerceIn(0f, 1f)
    return from + (level - from) * moved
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
private const val GROW_NS = 300_000_000L

/** A level not read yet. */
private const val NOT_YET = Long.MAX_VALUE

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
