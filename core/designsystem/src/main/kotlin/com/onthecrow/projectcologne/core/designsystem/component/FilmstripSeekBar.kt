package com.onthecrow.projectcologne.core.designsystem.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.designsystem.util.formatPlaybackTime
import com.onthecrow.projectcologne.core.designsystem.util.rememberSmoothPosition
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pictures of a video along its whole length: `images[i]` stands for the `i`-th of `images.size` equal parts.
 * An image that is null isn't decoded yet; its neighbours stand in for it.
 *
 * @param aspectRatio width / height of a frame; tiles have this shape, an image of another one is cropped.
 */
@Immutable
class Filmstrip(
    val images: List<ImageBitmap?>,
    val aspectRatio: Float,
) {
    companion object {
        val Empty = Filmstrip(emptyList(), aspectRatio = 16f / 9f)
    }
}

/**
 * The position of a video over a strip of its frames, the whole video fitted into the width. The track is
 * a frame around the strip, parted by the playhead; above the playhead its moment shows while it is dragged,
 * the elapsed and total time are under the bar.
 *
 * A touch puts the playhead under the finger and it follows the finger from there: every moment goes to
 * [onSeek], the last one to [onSeekFinish]. While the finger is down the bar shows its own position, not
 * [positionMs]. While [isPlaying] the playhead moves on evenly between the reports of [positionMs].
 */
@Composable
fun FilmstripSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (positionMs: Long) -> Unit,
    onSeekFinish: (positionMs: Long) -> Unit,
    modifier: Modifier = Modifier,
    filmstrip: Filmstrip = Filmstrip.Empty,
    isPlaying: Boolean = false,
    enabled: Boolean = true,
    contentColor: Color = LocalContentColor.current,
    colors: FilmstripSeekBarColors = FilmstripSeekBarDefaults.colors(),
) {
    var dragPositionMs by remember { mutableStateOf<Long?>(null) }
    // Read while drawing only: the playhead moves every frame without recomposing the bar.
    val smoothPositionMs = rememberSmoothPosition(positionMs, isAdvancing = isPlaying && dragPositionMs == null)
    // The time under the bar changes once a second, and recomposes only then.
    val smoothSecondMs by remember { derivedStateOf { smoothPositionMs.value.toLong() / 1_000 * 1_000 } }
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium
    val currentDurationMs by rememberUpdatedState(durationMs)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnSeekFinish by rememberUpdatedState(onSeekFinish)
    val isActive = enabled && durationMs > 0
    val shownPositionMs = dragPositionMs ?: if (isPlaying) smoothSecondMs else positionMs

    Column(modifier = modifier) {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(BarHeight)
                // A landscape screen's edges are the back gesture's; the bar runs right to them.
                .systemGestureExclusion()
                .pointerInput(isActive) {
                    if (!isActive) return@pointerInput
                    val insetPx = (Border + FrameInset).toPx()
                    fun positionAt(x: Float): Long {
                        val fraction = ((x - insetPx) / (size.width - 2 * insetPx)).coerceIn(0f, 1f)
                        return (fraction * currentDurationMs).roundToLong()
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        var position = positionAt(down.position.x)
                        dragPositionMs = position
                        currentOnSeek(position)
                        try {
                            horizontalDrag(down.id) { change ->
                                change.consume()
                                val moved = positionAt(change.position.x)
                                if (moved != position) {
                                    position = moved
                                    dragPositionMs = moved
                                    currentOnSeek(moved)
                                }
                            }
                        } finally {
                            // Also when the bar leaves mid-drag: the caller would scrub forever otherwise.
                            dragPositionMs = null
                            currentOnSeekFinish(position)
                        }
                    }
                }
                .drawBehind {
                    drawFilmstripBar(
                        positionMs = dragPositionMs?.toFloat() ?: smoothPositionMs.value,
                        durationMs = durationMs,
                        filmstrip = filmstrip,
                        colors = colors,
                        label = dragPositionMs?.let(::formatPlaybackTime),
                        textMeasurer = textMeasurer,
                        labelStyle = labelStyle.copy(color = contentColor),
                    )
                },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = formatPlaybackTime(shownPositionMs), style = labelStyle, color = contentColor)
            Text(
                text = if (durationMs > 0) formatPlaybackTime(durationMs) else "--:--",
                style = labelStyle,
                color = contentColor,
            )
        }
    }
}

@Immutable
data class FilmstripSeekBarColors(
    /** The frame around the strip. */
    val track: Color,
    val playhead: Color,
    /** Where no frame is decoded yet. */
    val framePlaceholder: Color,
)

object FilmstripSeekBarDefaults {

    /** The height of a frame on the strip: decode frames about this tall. */
    val FrameHeight: Dp = 44.dp

    @Composable
    fun colors(
        track: Color = MaterialTheme.colorScheme.primary,
        playhead: Color = MaterialTheme.colorScheme.primary,
        framePlaceholder: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ): FilmstripSeekBarColors = FilmstripSeekBarColors(track = track, playhead = playhead, framePlaceholder = framePlaceholder)
}

private fun DrawScope.drawFilmstripBar(
    positionMs: Float,
    durationMs: Long,
    filmstrip: Filmstrip,
    colors: FilmstripSeekBarColors,
    label: String?,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
) {
    val trackTop = TrackTop.toPx()
    val trackBottom = trackTop + TrackHeight.toPx()
    val inset = (Border + FrameInset).toPx()
    val framesLeft = inset
    val framesRight = size.width - inset
    val framesTop = trackTop + Border.toPx()
    val framesBottom = trackBottom - Border.toPx()
    val fraction = if (durationMs > 0) (positionMs / durationMs).coerceIn(0f, 1f) else 0f
    val playheadX = framesLeft + fraction * (framesRight - framesLeft)
    val gap = PlayheadHalfGap.toPx()
    val strip = StripLayout(filmstrip, framesLeft, framesRight, framesTop, framesBottom, colors.framePlaceholder)

    // The track parted by the playhead, as in the trim bar: frames on both sides, a gap around the playhead.
    drawTrackPiece(strip, 0f, playheadX - gap, trackTop, trackBottom, colors.track, roundLeft = true, roundRight = false)
    drawTrackPiece(strip, playheadX + gap, size.width, trackTop, trackBottom, colors.track, roundLeft = false, roundRight = true)

    val playheadWidth = PlayheadWidth.toPx()
    val overhang = PlayheadOverhang.toPx()
    drawRoundRect(
        color = colors.playhead,
        topLeft = Offset(playheadX - playheadWidth / 2f, trackTop - overhang),
        size = Size(playheadWidth, trackBottom - trackTop + 2 * overhang),
        cornerRadius = CornerRadius(playheadWidth / 2f),
    )

    if (label != null) {
        val layout = textMeasurer.measure(label, labelStyle)
        val x = (playheadX - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
        drawText(layout, topLeft = Offset(x, (LabelHeight.toPx() - layout.size.height) / 2f))
    }
}

/** Where the frames go: the whole video from [left] to [right]. */
private class StripLayout(
    val filmstrip: Filmstrip,
    val left: Float,
    val right: Float,
    val top: Float,
    val bottom: Float,
    val placeholder: Color,
)

/**
 * A piece of the track from [left] to [right] with the frames under it. A rounded end is an end of the
 * bar; an end at the playhead is narrow, with small corners.
 */
private fun DrawScope.drawTrackPiece(
    strip: StripLayout,
    left: Float,
    right: Float,
    top: Float,
    bottom: Float,
    color: Color,
    roundLeft: Boolean,
    roundRight: Boolean,
) {
    if (right - left < 1f) return
    val outer = CornerRadius(TrackCorner.toPx())
    val inner = CornerRadius(TrackInnerCorner.toPx())
    drawPath(roundRect(left, top, right, bottom, if (roundLeft) outer else inner, if (roundRight) outer else inner), color)

    val border = Border.toPx()
    val framesLeft = if (roundLeft) strip.left else left + border
    val framesRight = if (roundRight) strip.right else right - border
    if (framesRight <= framesLeft) return
    val frameOuter = CornerRadius((TrackCorner - Border - FrameInset).toPx())
    val frameInner = CornerRadius(FrameInnerCorner.toPx())
    val window = roundRect(
        framesLeft,
        strip.top,
        framesRight,
        strip.bottom,
        if (roundLeft) frameOuter else frameInner,
        if (roundRight) frameOuter else frameInner,
    )
    clipPath(window) {
        clipRect(framesLeft, strip.top, framesRight, strip.bottom) { drawFrames(strip) }
    }
}

/**
 * Tiles the strip with frames of its aspect ratio, from its left edge; each tile shows the frame of the moment
 * under its middle, or the nearest decoded one.
 */
private fun DrawScope.drawFrames(strip: StripLayout) = with(strip) {
    drawRect(placeholder, Offset(left, top), Size(right - left, bottom - top))
    val images = filmstrip.images
    if (images.isEmpty()) return@with
    val width = right - left
    val tileWidth = ((bottom - top) * filmstrip.aspectRatio).coerceAtLeast(1f)
    val tiles = ceil(width / tileWidth).toInt()
    val dstTop = top.roundToInt()
    val dstHeight = bottom.roundToInt() - dstTop
    for (tile in 0 until tiles) {
        val middle = ((tile + 0.5f) * tileWidth / width).coerceIn(0f, 1f)
        val image = nearestImage(images, (middle * images.size).toInt().coerceIn(0, images.lastIndex)) ?: continue
        // Both edges from the same formula, so neighbouring tiles neither overlap nor leave a gap.
        val dstLeft = (left + tile * tileWidth).roundToInt()
        val dstRight = (left + (tile + 1) * tileWidth).roundToInt()
        drawImageCropped(image, IntOffset(dstLeft, dstTop), IntSize(dstRight - dstLeft, dstHeight))
    }
}

/** The image at [index], else the closest decoded one; null while there is none. */
private fun nearestImage(images: List<ImageBitmap?>, index: Int): ImageBitmap? {
    images[index]?.let { return it }
    for (distance in 1..images.size) {
        images.getOrNull(index - distance)?.let { return it }
        images.getOrNull(index + distance)?.let { return it }
        if (index - distance < 0 && index + distance > images.lastIndex) break
    }
    return null
}

/** Draws the middle of [image] that has the shape of the destination. */
private fun DrawScope.drawImageCropped(image: ImageBitmap, dstOffset: IntOffset, dstSize: IntSize) {
    if (dstSize.width <= 0 || dstSize.height <= 0) return
    val dstAspect = dstSize.width.toFloat() / dstSize.height
    val srcSize = if (image.width.toFloat() / image.height > dstAspect) {
        IntSize((image.height * dstAspect).roundToInt().coerceIn(1, image.width), image.height)
    } else {
        IntSize(image.width, (image.width / dstAspect).roundToInt().coerceIn(1, image.height))
    }
    val srcOffset = IntOffset((image.width - srcSize.width) / 2, (image.height - srcSize.height) / 2)
    drawImage(image, srcOffset, srcSize, dstOffset, dstSize)
}

private fun roundRect(left: Float, top: Float, right: Float, bottom: Float, leftCorner: CornerRadius, rightCorner: CornerRadius): Path {
    // Corners no larger than the piece: a sliver next to the playhead stays a sliver.
    val maxRadius = min((right - left) / 2f, (bottom - top) / 2f)
    fun CornerRadius.clamped() = CornerRadius(min(x, maxRadius), min(y, maxRadius))
    return Path().apply {
        addRoundRect(
            RoundRect(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                topLeftCornerRadius = leftCorner.clamped(),
                topRightCornerRadius = rightCorner.clamped(),
                bottomRightCornerRadius = rightCorner.clamped(),
                bottomLeftCornerRadius = leftCorner.clamped(),
            ),
        )
    }
}

private val LabelHeight = 20.dp
private val LabelGap = 2.dp
private val Border = 4.dp
/** Between the track's ends and the frames, past the border: the rounded ends. */
private val FrameInset = 8.dp
private val TrackHeight = FilmstripSeekBarDefaults.FrameHeight + Border * 2
private val TrackCorner = 16.dp
private val TrackInnerCorner = 6.dp
private val FrameInnerCorner = 2.dp
private val PlayheadWidth = 4.dp

/** From the middle of the playhead to the track on either side. */
private val PlayheadHalfGap = PlayheadWidth / 2 + 6.dp
private val PlayheadOverhang = 6.dp
private val TrackTop = LabelHeight + LabelGap + PlayheadOverhang
private val BarHeight = TrackTop + TrackHeight + PlayheadOverhang

@Preview(widthDp = 400, showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun FilmstripSeekBarPreview() {
    val filmstrip = remember {
        val paint = Paint()
        val count = 16
        Filmstrip(
            images = List(count) { i ->
                if (i % 5 == 3) return@List null
                ImageBitmap(16, 9).also { image ->
                    paint.color = Color.hsv(360f * i / count, 0.45f, 0.85f)
                    Canvas(image).drawRect(0f, 0f, 16f, 9f, paint)
                }
            },
            aspectRatio = 16f / 9f,
        )
    }
    CologneTheme {
        FilmstripSeekBar(
            positionMs = 65_000,
            durationMs = 240_000,
            onSeek = {},
            onSeekFinish = {},
            filmstrip = filmstrip,
            contentColor = Color.White,
            modifier = Modifier.padding(16.dp),
        )
    }
}
