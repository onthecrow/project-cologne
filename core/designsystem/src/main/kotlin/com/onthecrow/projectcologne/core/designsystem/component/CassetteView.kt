package com.onthecrow.projectcologne.core.designsystem.component

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.R
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.designsystem.util.rememberSmoothPosition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A compact cassette, drawn: a plastic shell in a shade of [color], a paper label with the cover [artwork]
 * printed on it (cropped to fit) under a strip where [title] is written by hand in blue pen, a little
 * askew and off centre, as people did; the paper a little worn.
 *
 * Its reels wind as the track plays: the tape goes from the left pack to the right one, so through the
 * window the left pack thins and the right one fattens with [positionMs] of [durationMs]. The reels turn
 * as the tape pulls them, the thinner pack the faster, as on a real cassette; a seek winds them there
 * quickly rather than jumping. Specks in the tape packs show them turning.
 */
@Composable
fun CassetteView(
    positionMs: Long,
    durationMs: Long,
    isAdvancing: Boolean,
    modifier: Modifier = Modifier,
    artwork: ImageBitmap? = null,
    title: String = "",
    color: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null,
) {
    val smooth = rememberSmoothPosition(positionMs, isAdvancing)
    val duration by rememberUpdatedState(durationMs)
    // Where the tape is as shown, in ms: the playing position, but wound to quickly rather than jumped to.
    val tapeMs = remember { mutableFloatStateOf(positionMs.toFloat()) }
    // The reels' angles, in degrees, turning as the tape moves.
    val supplyAngle = remember { mutableFloatStateOf(0f) }
    val takeUpAngle = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { nanos ->
                val seconds = (nanos - lastNanos) / 1_000_000_000f
                lastNanos = nanos
                val target = smooth.value
                val from = tapeMs.floatValue
                val to = if (abs(target - from) > WIND_FROM_MS) {
                    from + (target - from) * (1 - exp(-seconds / WIND_SECONDS))
                } else {
                    target
                }
                tapeMs.floatValue = to
                val moved = (to - from) / 1000f
                if (moved != 0f) {
                    val progress = progressOf(to, duration)
                    // The tape pulls each reel round by its length over the pack's radius.
                    val turned = TAPE_SPEED * moved
                    supplyAngle.floatValue = (supplyAngle.floatValue - degrees(turned / packRadius(1 - progress))) % 360f
                    takeUpAngle.floatValue = (takeUpAngle.floatValue - degrees(turned / packRadius(progress))) % 360f
                }
            }
        }
    }

    val shellColor by animateColorAsState(color, tween(COLOR_CHANGE_MS), label = "shell")
    val shell = remember(shellColor) { ShellShades(shellColor) }
    val textMeasurer = rememberTextMeasurer()
    val handwriting = remember { FontFamily(Font(R.font.nothing_you_could_do)) }
    // Written anew each time it is shown: off centre and askew by a little, somewhere else every time.
    val pen = remember(title) { Pen(Random.Default) }
    val wear = remember { paperWear(Random.Default) }
    val tapeSpecks = remember { Specks(Random.Default) }

    Box(
        modifier = modifier
            .aspectRatio(WIDTH / HEIGHT)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
    ) {
        // Shell, label, the panel round the reels and window: still, drawn once.
        Spacer(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val writing = writtenTitle(textMeasurer, this, title, handwriting)
                    onDrawBehind {
                        inPlan {
                            drawShell(shell)
                            drawLabel(artwork, wear, writing, pen, shell)
                            drawPanel(shell)
                        }
                    }
                },
        )
        // The tape through the window and the reels' hubs: drawn every frame they turn.
        Canvas(Modifier.fillMaxSize()) {
            inPlan {
                val progress = progressOf(tapeMs.floatValue, duration)
                drawTape(progress, supplyAngle.floatValue, takeUpAngle.floatValue, tapeSpecks)
                drawHub(SUPPLY_CENTER, supplyAngle.floatValue)
                drawHub(TAKE_UP_CENTER, takeUpAngle.floatValue)
            }
        }
        // The window's glass and scale, the hubs' rings: still, on top.
        Spacer(
            Modifier
                .fillMaxSize()
                .drawWithCache { onDrawBehind { inPlan { drawGlass(shell) } } },
        )
    }
}

/** How far through the track, 0 to 1; the middle while the length is unknown. */
private fun progressOf(tapeMs: Float, durationMs: Long): Float =
    if (durationMs > 0) (tapeMs / durationMs).coerceIn(0f, 1f) else 0.5f

/**
 * The radius of a pack holding [share] of the tape: what it holds goes as its area, so as the square
 * of its radius over the hub's.
 */
private fun packRadius(share: Float): Float =
    sqrt(HUB_PACK_RADIUS * HUB_PACK_RADIUS + share.coerceIn(0f, 1f) * (FULL_PACK_RADIUS * FULL_PACK_RADIUS - HUB_PACK_RADIUS * HUB_PACK_RADIUS))

private fun degrees(radians: Float) = radians * 180f / PI.toFloat()

/**
 * Draws [block] in the cassette's plan: the coordinates of the reference drawing it is measured from,
 * the shell spanning [SHELL], scaled to the view.
 */
private inline fun DrawScope.inPlan(block: DrawScope.() -> Unit) {
    val unit = size.width / WIDTH
    withTransform({
        scale(unit, unit, pivot = Offset.Zero)
        translate(-SHELL.left, -SHELL.top)
    }) { block() }
}

/**
 * The shell's plastic, from [color], in the shades the reference has: its face, the darker rims and
 * grooves, the lit edges.
 */
private class ShellShades(color: Color) {
    private val hue: Float
    private val saturation: Float

    init {
        val max = maxOf(color.red, color.green, color.blue)
        val min = minOf(color.red, color.green, color.blue)
        val chroma = max - min
        val lightness = (max + min) / 2
        hue = when {
            chroma == 0f -> 0f
            max == color.red -> 60f * (((color.green - color.blue) / chroma).mod(6f))
            max == color.green -> 60f * ((color.blue - color.red) / chroma + 2)
            else -> 60f * ((color.red - color.green) / chroma + 4)
        }
        val fullSaturation = if (chroma == 0f) 0f else chroma / (1 - abs(2 * lightness - 1))
        // A grey cover gives grey plastic; a loud one is toned down to how plastic looks.
        saturation = fullSaturation.coerceIn(0f, 0.5f)
    }

    /** The darkest: outlines, holes. */
    val outline = shade(0.27f)
    val hole = shade(0.19f)
    val holeLit = shade(0.34f)

    /** Rims in shadow, a groove's dark side. */
    val rim = shade(0.33f)

    /** The side of a bevel turned from the light. */
    val shadow = shade(0.31f)
    val groove = shade(0.35f)

    /** The plastic face, and the plate the label sits on, a touch lighter. */
    val body = shade(0.41f)
    val plate = shade(0.44f)

    /** Edges catching the light. */
    val lit = shade(0.57f)

    private fun shade(lightness: Float) = Color.hsl(hue, saturation, lightness)
}

/** Where on the strip the pen wrote: off centre up or down a little, at a slight slant. */
private class Pen(random: Random) {
    val shift = (random.nextFloat() * 2 - 1) * PEN_MAX_SHIFT
    val slant = (random.nextFloat() * 2 - 1) * PEN_MAX_SLANT_DEGREES
    val sideways = (random.nextFloat() * 2 - 1) * PEN_MAX_SIDEWAYS
}

/** [title] in the hand, one line, cut short with an ellipsis where the strip ends. */
private fun writtenTitle(measurer: TextMeasurer, scope: androidx.compose.ui.unit.Density, title: String, font: FontFamily): TextLayoutResult? {
    if (title.isBlank()) return null
    val width = (WRITING_STRIP.width - 2 * WRITING_MARGIN).roundToInt()
    return with(scope) {
        measurer.measure(
            text = title,
            style = TextStyle(fontFamily = font, fontSize = WRITING_SIZE.toSp(), color = PEN_BLUE),
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            maxLines = 1,
            constraints = Constraints(maxWidth = width),
        )
    }
}

/** A rectangle with its top corners cut off at 45° by [chamfer] and its bottom ones rounded by [radius]. */
private fun chamferedPath(rect: Rect, chamfer: Float, radius: Float, dy: Float = 0f) = Path().apply {
    val top = rect.top + dy
    val bottom = rect.bottom + dy
    moveTo(rect.left + chamfer, top)
    lineTo(rect.right - chamfer, top)
    lineTo(rect.right, top + chamfer)
    lineTo(rect.right, bottom - radius)
    quadraticTo(rect.right, bottom, rect.right - radius, bottom)
    lineTo(rect.left + radius, bottom)
    quadraticTo(rect.left, bottom, rect.left, bottom - radius)
    lineTo(rect.left, top + chamfer)
    close()
}

/** The shell: its face, lit along the top and darker down the sides and bottom, ribbed below, with screws. */
private fun DrawScope.drawShell(shell: ShellShades) {
    val outline = Path().apply { addRoundRect(RoundRect(SHELL, CornerRadius(SHELL_CORNER))) }
    drawPath(outline, shell.body)
    clipPath(outline) {
        // The rim: lit along the top, in shadow down the sides and along the bottom.
        drawPath(
            outline,
            Brush.verticalGradient(
                0f to shell.lit,
                SHELL_CORNER / 2 / HEIGHT to shell.lit,
                SHELL_CORNER / HEIGHT to shell.rim,
                1f to shell.rim,
                startY = SHELL.top,
                endY = SHELL.bottom,
            ),
            style = Stroke(width = BEVEL * 2),
        )
        drawRibs(shell)
    }
    drawPath(outline, shell.outline, style = Stroke(width = 1.5f))
    for (screw in CORNER_SCREWS) drawScrew(screw, shell)
}

/**
 * The ribbing: grooves every [RIB_PITCH] across the whole lower part, and down the sides beside the label
 * from where it starts. The trapezoid in the middle sits on the ribs, with its own edges.
 */
private fun DrawScope.drawRibs(shell: ShellShades) {
    var y = SIDE_RIBS_TOP
    while (y < SHELL.bottom - BEVEL) {
        val isBelowLabel = y >= LOWER_TOP
        val spans = if (isBelowLabel) {
            listOf(SHELL.left + BEVEL to SHELL.right - BEVEL)
        } else {
            listOf(SHELL.left + BEVEL to PLATE.left - 1f, PLATE.right + 1f to SHELL.right - BEVEL)
        }
        for ((from, to) in spans) {
            drawRect(shell.groove, Offset(from, y), Size(to - from, RIB_GROOVE))
        }
        y += RIB_PITCH
    }
    // The trapezoid: a bevel lit along its top, in shade down its slanted sides.
    val top = TRAPEZOID_TOP
    val sideAt = { at: Float -> TRAPEZOID_LEFT_AT_TOP + TRAPEZOID_SLOPE * (at - top) }
    // Past the shell's bottom, so only its sides and top show a bevel.
    val below = SHELL.bottom + BEVEL * 2
    val trapezoid = Path().apply {
        moveTo(sideAt(below), below)
        lineTo(sideAt(top + TRAPEZOID_CORNER), top + TRAPEZOID_CORNER)
        quadraticTo(sideAt(top), top, sideAt(top) + TRAPEZOID_CORNER, top)
        lineTo(WIDTH_CENTER * 2 - sideAt(top) - TRAPEZOID_CORNER, top)
        quadraticTo(WIDTH_CENTER * 2 - sideAt(top), top, WIDTH_CENTER * 2 - sideAt(top + TRAPEZOID_CORNER), top + TRAPEZOID_CORNER)
        lineTo(WIDTH_CENTER * 2 - sideAt(below), below)
        close()
    }
    clipPath(trapezoid) {
        drawPath(
            trapezoid,
            // Lit across the top and round its corners, in shade down the sides.
            Brush.verticalGradient(
                0f to shell.lit,
                (BEVEL + 1f) / (below - top) to shell.lit,
                (BEVEL + TRAPEZOID_CORNER) / (below - top) to shell.shadow,
                1f to shell.shadow,
                startY = top,
                endY = below,
            ),
            style = Stroke(width = BEVEL * 2),
        )
    }
    drawRect(shell.lit, Offset(sideAt(top) + TRAPEZOID_CORNER, top), Size(WIDTH_CENTER * 2 - 2 * (sideAt(top) + TRAPEZOID_CORNER), BEVEL))
    drawScrew(CENTER_SCREW, shell)
    for ((center, radius) in HOLES) drawHole(center, radius, shell)
}

/** A hole through the shell: a lit rim round it, dark inside, darkest under its upper edge. */
private fun DrawScope.drawHole(center: Offset, radius: Float, shell: ShellShades) {
    drawCircle(shell.lit, radius + 2f, center)
    drawCircle(shell.hole, radius, center)
    clipPath(Path().apply { addOval(Rect(center, radius)) }) {
        drawCircle(shell.holeLit, radius, center + Offset(0f, radius * 0.55f))
    }
}

/** A screw: a steel head with a cross, sunk in a lit ring, its shadow under it. */
private fun DrawScope.drawScrew(center: Offset, shell: ShellShades) {
    drawCircle(shell.lit, SCREW_RING_RADIUS, center)
    drawCircle(shell.body, SCREW_RING_RADIUS - 2f, center)
    drawCircle(Color.Black.copy(alpha = 0.35f), SCREW_HEAD_RADIUS + 1.5f, center + Offset(1f, 1.5f))
    drawCircle(shell.outline, SCREW_HEAD_RADIUS + 1f, center)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFE6E3DF), Color(0xFF9C9792), Color(0xFF6F6B66)), center = center - Offset(4f, 5f), radius = SCREW_HEAD_RADIUS * 1.6f),
        SCREW_HEAD_RADIUS,
        center,
    )
    val arm = SCREW_HEAD_RADIUS * 0.55f
    for (vertical in listOf(false, true)) {
        val delta = if (vertical) Offset(0f, arm) else Offset(arm, 0f)
        drawLine(Color.White.copy(alpha = 0.35f), center - delta + Offset(0.6f, 0.8f), center + delta + Offset(0.6f, 0.8f), strokeWidth = 3f)
        drawLine(SCREW_CROSS, center - delta, center + delta, strokeWidth = 3f)
    }
}

/**
 * The label on its plate: the plate a step proud of the shell, outlined dark, its lower edge lit; the
 * paper on it with the writing strip, and the cover printed below it.
 */
private fun DrawScope.drawLabel(artwork: ImageBitmap?, wear: ImageBitmap, writing: TextLayoutResult?, pen: Pen, shell: ShellShades) {
    // The plate: an outer bevel, in shade at the top and sides and lit along the bottom, then an inner
    // one round the paper, lighter on the left, where the light falls on it.
    val plate = chamferedPath(PLATE, PLATE_CHAMFER, PLATE_CORNER)
    drawPath(plate, shell.body)
    clipPath(plate) {
        drawRect(shell.plate, Offset(PLATE.left + BEVEL, PLATE.top + PLATE_CHAMFER), Size(BEVEL, PLATE.height - PLATE_CHAMFER - BEVEL))
        drawPath(
            plate,
            Brush.verticalGradient(
                0f to shell.shadow,
                (PLATE.height - BEVEL - PLATE_CORNER) / PLATE.height to shell.shadow,
                (PLATE.height - BEVEL) / PLATE.height to shell.lit,
                1f to shell.lit,
                startY = PLATE.top,
                endY = PLATE.bottom,
            ),
            style = Stroke(width = BEVEL * 2),
        )
    }

    val label = chamferedPath(LABEL, LABEL_CHAMFER, LABEL_CORNER)
    clipPath(label) {
        drawRect(PAPER, LABEL.topLeft, LABEL.size)
        // The cover printed on the label below the writing strip, cropped to fill it.
        if (artwork != null) drawCropped(artwork, PICTURE)
        for (y in WRITING_LINES) {
            drawLine(Color.White.copy(alpha = 0.5f), Offset(WRITING_STRIP.left, y - 1f), Offset(WRITING_STRIP.right, y - 1f), strokeWidth = 1f)
            drawLine(LINE_INK, Offset(WRITING_STRIP.left, y), Offset(WRITING_STRIP.right, y), strokeWidth = 1.5f)
        }
        // Old paper: worn, specked, creased.
        drawImage(wear, dstOffset = IntOffset(LABEL.left.roundToInt(), LABEL.top.roundToInt()), dstSize = IntSize(LABEL.width.roundToInt(), LABEL.height.roundToInt()))
        // The paper's edge, a touch shaded where it meets the plate.
        drawPath(label, Color.Black.copy(alpha = 0.12f), style = Stroke(width = 3f))
    }
    drawPath(label, LABEL_EDGE, style = Stroke(width = 1f))
    if (writing != null) {
        val center = Offset(WRITING_STRIP.center.x + pen.sideways, WRITING_CENTER_Y + pen.shift)
        clipRect(WRITING_STRIP.left, WRITING_STRIP.top, WRITING_STRIP.right, WRITING_STRIP.bottom) {
            rotate(pen.slant, pivot = center) { drawCentered(writing, center) }
        }
    }
}

private fun DrawScope.drawCentered(text: TextLayoutResult, center: Offset) {
    drawText(text, topLeft = Offset(center.x - text.size.width / 2f, center.y - text.size.height / 2f))
}

/** [image] filling [area], cut to its proportions from the middle. */
private fun DrawScope.drawCropped(image: ImageBitmap, area: Rect) {
    val imageRatio = image.width.toFloat() / image.height
    val areaRatio = area.width / area.height
    val srcSize = if (imageRatio > areaRatio) {
        IntSize((image.height * areaRatio).roundToInt(), image.height)
    } else {
        IntSize(image.width, (image.width / areaRatio).roundToInt())
    }
    val srcOffset = IntOffset((image.width - srcSize.width) / 2, (image.height - srcSize.height) / 2)
    drawImage(
        image,
        srcOffset = srcOffset,
        srcSize = srcSize,
        dstOffset = IntOffset(area.left.roundToInt(), area.top.roundToInt()),
        dstSize = IntSize(area.width.roundToInt(), area.height.roundToInt()),
        // Printed on paper: a little of it shows through.
        alpha = 0.92f,
    )
}

/**
 * The plastic round the reels and the window, filling the label's cut-out: a pill with a bevel round its
 * edge and a step inside it, lit along the top and in shade below; holes in it for the reels and the
 * window, each reel as far from the pill's edge all round.
 */
private fun DrawScope.drawPanel(shell: ShellShades) {
    val pill = RoundRect(PANEL, CornerRadius(PANEL.height / 2))
    val outline = Path().apply { addRoundRect(pill) }
    drawPath(outline, shell.plate)
    // The step inside the bevel: catching the light along the top half, in shade along the bottom.
    val step = PANEL.deflate(BEVEL + PANEL_STEP / 2)
    drawPath(
        Path().apply { addRoundRect(RoundRect(step, CornerRadius(step.height / 2))) },
        Brush.verticalGradient(
            0f to shell.lit,
            0.3f to shell.lit,
            0.45f to shell.shadow,
            1f to shell.shadow,
            startY = step.top,
            endY = step.bottom,
        ),
        style = Stroke(width = PANEL_STEP),
    )
    drawPath(outline, LABEL_EDGE, style = Stroke(width = 1f))
    // Round each reel: a lit rim, then the dark of the shell's inside.
    for (center in listOf(SUPPLY_CENTER, TAKE_UP_CENTER)) {
        drawCircle(shell.lit, HUB_LIT_RADIUS, center)
        drawCircle(shell.shadow, HUB_DARK_RADIUS, center)
    }
    // Inside the window: the clear plastic behind the tape.
    drawRoundRect(
        Brush.verticalGradient(listOf(WINDOW_BACK_TOP, WINDOW_BACK_BOTTOM), WINDOW.top, WINDOW.bottom),
        WINDOW.topLeft,
        WINDOW.size,
        CornerRadius(WINDOW_CORNER),
    )
}

/** The two tape packs, seen through the window: the left holding what is left to play, the right what has played. */
private fun DrawScope.drawTape(progress: Float, supplyAngle: Float, takeUpAngle: Float, specks: Specks) {
    clipPath(Path().apply { addRoundRect(RoundRect(WINDOW, CornerRadius(WINDOW_CORNER))) }) {
        drawPack(SUPPLY_CENTER, packRadius(1 - progress), supplyAngle, specks)
        drawPack(TAKE_UP_CENTER, packRadius(progress), takeUpAngle, specks)
    }
}

private fun DrawScope.drawPack(center: Offset, radius: Float, angle: Float, specks: Specks) {
    // Dark by the hub, warmer brown out to its edge, as on the reference.
    drawCircle(
        Brush.radialGradient(
            0f to TAPE_INNER,
            (HUB_PACK_RADIUS / radius).coerceIn(0f, 0.99f) to TAPE_INNER,
            1f to TAPE_OUTER,
            center = center,
            radius = radius,
        ),
        radius,
        center,
    )
    // The windings: fine rings, a little uneven, as the tape lies.
    var r = HUB_PACK_RADIUS + 2f
    var i = 0
    while (r < radius - 1f) {
        val alpha = if (i % 3 == 0) 0.10f else 0.05f
        drawCircle(if (i % 2 == 0) Color.Black.copy(alpha = alpha) else Color.White.copy(alpha = alpha * 0.6f), r, center, style = Stroke(width = 1.2f))
        r += 3.4f
        i++
    }
    // Unevenness in the pack that turns with it: the tape's edges catching the light here and not there.
    rotate(angle, pivot = center) {
        drawCircle(Brush.sweepGradient(*specks.tone, center = center), radius, center)
        for ((at, distance, length) in specks.marks) {
            val markRadius = HUB_PACK_RADIUS + (radius - HUB_PACK_RADIUS) * distance
            drawArc(
                Color.Black.copy(alpha = 0.22f),
                startAngle = at,
                sweepAngle = length,
                useCenter = false,
                topLeft = center - Offset(markRadius, markRadius),
                size = Size(markRadius * 2, markRadius * 2),
                style = Stroke(width = 1.5f),
            )
        }
    }
    drawCircle(Color.Black.copy(alpha = 0.3f), radius, center, style = Stroke(width = 1.5f))
}

/** A reel's hub: white, with six teeth round its spindle hole, turned to [angle], in its orange ring. */
private fun DrawScope.drawHub(center: Offset, angle: Float) {
    // The ring: deeper orange above, lighter below, as lit from above.
    drawCircle(Brush.verticalGradient(0f to HUB_ORANGE_DEEP, 0.5f to HUB_ORANGE_DEEP, 0.5001f to HUB_ORANGE_LIGHT, 1f to HUB_ORANGE_LIGHT, startY = center.y - HUB_RING_RADIUS, endY = center.y + HUB_RING_RADIUS), HUB_RING_RADIUS, center)
    drawCircle(Color.Black.copy(alpha = 0.25f), HUB_RING_RADIUS, center, style = Stroke(width = 1.5f))
    drawCircle(Brush.radialGradient(listOf(Color.White, HUB_WHITE), center = center, radius = HUB_RADIUS), HUB_RADIUS, center)
    withTransform({ rotate(angle, pivot = center) }) {
        for (tooth in 0 until HUB_TEETH) {
            rotate(tooth * 360f / HUB_TEETH, pivot = center) {
                drawRect(HUB_ORANGE_LIGHT, topLeft = Offset(center.x - HUB_TOOTH_WIDTH / 2, center.y - HUB_RADIUS - 1f), size = Size(HUB_TOOTH_WIDTH, HUB_TOOTH_DEPTH + 1f))
            }
        }
    }
}

/** The scale across the window, one long mark in the middle, and the window's frame in the shell's plastic. */
private fun DrawScope.drawGlass(shell: ShellShades) {
    for (tick in -TICKS_EACH_SIDE..TICKS_EACH_SIDE) {
        val x = WINDOW.center.x + tick * TICK_PITCH
        val half = if (tick == 0) LONG_TICK / 2 else SHORT_TICK / 2
        drawLine(TICK, Offset(x, TICKS_CENTER_Y - half), Offset(x, TICKS_CENTER_Y + half), strokeWidth = 3f)
    }
    drawRoundRect(
        Brush.linearGradient(
            0f to Color.White.copy(alpha = 0f),
            0.35f to Color.White.copy(alpha = 0.1f),
            0.5f to Color.White.copy(alpha = 0f),
            start = WINDOW.topLeft,
            end = WINDOW.bottomRight,
        ),
        WINDOW.topLeft,
        WINDOW.size,
        CornerRadius(WINDOW_CORNER),
    )
    // The frame: in shade along the top and sides, lit along the bottom.
    clipPath(Path().apply { addRoundRect(RoundRect(WINDOW, CornerRadius(WINDOW_CORNER))) }) {
        drawRoundRect(
            Brush.verticalGradient(
                0f to shell.shadow,
                (WINDOW.height - WINDOW_FRAME - WINDOW_CORNER) / WINDOW.height to shell.shadow,
                (WINDOW.height - WINDOW_FRAME) / WINDOW.height to shell.lit,
                1f to shell.lit,
                startY = WINDOW.top,
                endY = WINDOW.bottom,
            ),
            WINDOW.topLeft,
            WINDOW.size,
            CornerRadius(WINDOW_CORNER),
            style = Stroke(width = WINDOW_FRAME * 2),
        )
    }
}

/** Unevenness of the tape packs, which shows them turning: a tone round them, and a few marks. */
private class Specks(random: Random) {
    val tone: Array<Pair<Float, Color>> = Array(TONE_STOPS + 1) { index ->
        val alpha = if (index == TONE_STOPS) 0f else random.nextFloat() * 0.12f
        val shade = if (random.nextBoolean()) Color.White else Color.Black
        index.toFloat() / TONE_STOPS to shade.copy(alpha = alpha)
    }.also { stops -> stops[TONE_STOPS] = 1f to stops[0].second }

    /** Angle, distance from the hub out (0 to 1), length in degrees. */
    val marks: List<Triple<Float, Float, Float>> = List(MARKS) {
        Triple(random.nextFloat() * 360f, random.nextFloat(), 6f + random.nextFloat() * 30f)
    }
}

/**
 * The look of old paper, laid over the label: grain, darker and lighter blotches, fine scratches and
 * creases, and edges gone a little grey. Somewhere else every time.
 */
private fun paperWear(random: Random): ImageBitmap {
    val width = 600
    val height = 256
    val pixels = IntArray(width * height)
    for (i in pixels.indices) {
        val roll = random.nextFloat()
        pixels[i] = when {
            roll < 0.07f -> argb((random.nextFloat() * 34).toInt(), 60, 45, 25)
            roll < 0.11f -> argb((random.nextFloat() * 46).toInt(), 255, 252, 240)
            else -> 0
        }
    }
    val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    repeat(7) {
        val x = random.nextFloat() * width
        val y = random.nextFloat() * height
        val radius = 30f + random.nextFloat() * 90f
        val dark = random.nextBoolean()
        val tint = if (dark) argb(26, 90, 70, 40) else argb(34, 255, 250, 235)
        paint.shader = RadialGradient(x, y, radius, tint, 0, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, radius, paint)
    }
    paint.shader = null
    paint.strokeWidth = 1.2f
    repeat(9) {
        val x = random.nextFloat() * width
        val y = random.nextFloat() * height
        val angle = random.nextFloat() * PI.toFloat()
        val length = 20f + random.nextFloat() * 120f
        paint.color = argb(40 + random.nextInt(40), 255, 255, 250)
        canvas.drawLine(x, y, x + cos(angle) * length, y + sin(angle) * length, paint)
    }
    // A fold or two, across.
    repeat(2) {
        val x = width * (0.2f + random.nextFloat() * 0.6f)
        paint.color = argb(22, 80, 60, 40)
        paint.strokeWidth = 2f
        canvas.drawLine(x, 0f, x + (random.nextFloat() - 0.5f) * 40f, height.toFloat(), paint)
    }
    // Edges handled grey.
    paint.strokeWidth = 0f
    paint.shader = RadialGradient(width / 2f, height / 2f, width * 0.62f, intArrayOf(0, 0, argb(46, 70, 55, 35)), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    return bitmap.asImageBitmap()
}

private fun argb(alpha: Int, red: Int, green: Int, blue: Int) = (alpha shl 24) or (red shl 16) or (green shl 8) or blue

// The plan: the pixels of the 1000×625 reference drawing the cassette is measured from.

/** The shell and its corner. */
private val SHELL = Rect(45f, 28f, 955f, 596f)
private const val SHELL_CORNER = 32f

/** How wide every bevel is, round the shell, the plate, the panel and the trapezoid below: all alike. */
private const val BEVEL = 5f

private const val WIDTH = 910f
private const val HEIGHT = 568f
private const val WIDTH_CENTER = 500f

/** Screws: in the corners, and one in the middle below. */
private val CORNER_SCREWS = listOf(Offset(79f, 62f), Offset(920f, 62f), Offset(79f, 561f), Offset(920f, 561f))
private val CENTER_SCREW = Offset(500f, 488.5f)
private const val SCREW_HEAD_RADIUS = 11.5f
private const val SCREW_RING_RADIUS = 17f
private val SCREW_CROSS = Color(0xFF55524B)

/** The plate the label sits on, its top corners cut: two bevels wide round the label. */
private val PLATE = Rect(83.5f, 66.5f, 916.5f, 433.5f)
private const val PLATE_CHAMFER = 34f
private const val PLATE_CORNER = 10f

/** The label, its top corners cut as the plate's. */
private val LABEL = Rect(93.5f, 76.5f, 906.5f, 423.5f)
private const val LABEL_CHAMFER = 31f
private const val LABEL_CORNER = 10f

/** The strip at the top of the label to write on, its two lines, and the cover below it. */
private val WRITING_STRIP = Rect(108f, 77f, 894f, 184f)
private val WRITING_LINES = listOf(115.5f, 147.5f)
private const val WRITING_CENTER_Y = 131f
private val PICTURE = Rect(94f, 184f, 906f, 423f)
private const val WRITING_SIZE = 44f
private const val WRITING_MARGIN = 26f

/** The pen's wander: up or down off the strip's middle, sideways, and slant in degrees. */
private const val PEN_MAX_SHIFT = 8f
private const val PEN_MAX_SIDEWAYS = 18f
private const val PEN_MAX_SLANT_DEGREES = 3f

/**
 * The pill round the reels and window, filling the label's cut-out: centred on the shell, each reel's
 * lit rim [HUB_LIT_RADIUS] 16 from its edge all round; the step inside its bevel.
 */
private val PANEL = Rect(236f, 179f, 763.5f, 332f)
private const val PANEL_STEP = 3f

/** The window and its frame. */
private val WINDOW = Rect(396f, 203f, 604f, 303f)
private const val WINDOW_CORNER = 6f
private const val WINDOW_FRAME = 3.5f

/** The scale across the window: marks every [TICK_PITCH], the middle one long, all centred on [TICKS_CENTER_Y]. */
private const val TICKS_EACH_SIDE = 3
private const val TICK_PITCH = 25f
private const val TICKS_CENTER_Y = 251.5f
private const val SHORT_TICK = 27f
private const val LONG_TICK = 48f

/** The reels: their centres, the lit rim and dark round each, the orange ring, the white hub and its teeth. */
private val SUPPLY_CENTER = Offset(312.5f, 255f)
private val TAKE_UP_CENTER = Offset(687f, 255f)
private const val HUB_LIT_RADIUS = 60.5f
private const val HUB_DARK_RADIUS = 57f
private const val HUB_RING_RADIUS = 49f
private const val HUB_RADIUS = 40.5f
private const val HUB_TEETH = 6
private const val HUB_TOOTH_WIDTH = 11f
private const val HUB_TOOTH_DEPTH = 10f

/** The tape packs: from just round the hub to as full as one gets, the other then empty. */
private const val HUB_PACK_RADIUS = 49f
private const val FULL_PACK_RADIUS = 224f

/** The tape's speed, as plan units a second: a near-empty reel turns about two thirds of a turn a second. */
private const val TAPE_SPEED = 0.65f * 2 * PI.toFloat() * HUB_PACK_RADIUS

/** A seek further than this is wound to over about this long, not jumped. */
private const val WIND_FROM_MS = 400f
private const val WIND_SECONDS = 0.18f

/** The ribbing: grooves this far apart and this wide, down the sides from the first, across all below the label. */
private const val RIB_PITCH = 8f
private const val RIB_GROOVE = 4f
private const val SIDE_RIBS_TOP = 369f
private const val LOWER_TOP = 435f

/** The trapezoid below: where its top is, its left side there and how it slants out going down, its lit top. */
private const val TRAPEZOID_TOP = 448f
private const val TRAPEZOID_LEFT_AT_TOP = 238.5f
private const val TRAPEZOID_SLOPE = -0.213f
private const val TRAPEZOID_CORNER = 10f

/** Holes through the shell below: the two small ones higher, the two big ones lower. */
private val HOLES = listOf(
    Offset(380f, 533.5f) to 12.5f,
    Offset(621f, 533.5f) to 12.5f,
    Offset(284f, 562f) to 15.5f,
    Offset(716f, 562f) to 15.5f,
)

private const val TONE_STOPS = 28
private const val MARKS = 14
private const val COLOR_CHANGE_MS = 600

private val PAPER = Color(0xFFEFEFE0)
private val LINE_INK = Color(0xFF211F22)
private val LABEL_EDGE = Color(0xFF6B86B1)
private val PEN_BLUE = Color(0xE01E3C96)
private val HUB_WHITE = Color(0xFFEDEAE2)
private val HUB_ORANGE_DEEP = Color(0xFFE09C2F)
private val HUB_ORANGE_LIGHT = Color(0xFFEAB05A)
private val TAPE_INNER = Color(0xFF4D443F)
private val TAPE_OUTER = Color(0xFF94573F)
private val TICK = Color(0xFFDDDBC2)
private val WINDOW_BACK_TOP = Color(0xFF858482)
private val WINDOW_BACK_BOTTOM = Color(0xFF9D9B9E)

@Preview
@Composable
private fun CassetteViewPreview() {
    CologneTheme {
        CassetteView(
            positionMs = 60_000,
            durationMs = 240_000,
            isAdvancing = false,
            title = "Rammstein — Deutschland",
            modifier = Modifier.size(360.dp, 225.dp),
        )
    }
}
