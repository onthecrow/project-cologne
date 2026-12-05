package com.onthecrow.projectcologne.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.R
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.designsystem.util.rememberSmoothPosition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A track as the sleeve shows it: its [key] tells one track from another. */
@Stable
class SleeveTrack(val key: String, val artwork: ImageBitmap?, val color: Color)

/**
 * The cover in its sleeve, a square, with the [record] half out of it to the right and a tonearm
 * on it: at the record's edge as the track starts, moving in towards the label as it plays. Both cast
 * shadows, the record half as high as the sleeve. The sleeve takes no touches: the record is turned by
 * the part of it that shows.
 *
 * [record] draws the record of a track, filling the modifier it is given, without a shadow of its own
 * (this view casts it): the live one, [isLive], turning and turned by hand; the one in a sleeve flying
 * away, still.
 *
 * Paused ([isRecordOut] off), the record and arm slide back into the sleeve as it moves to the middle,
 * evenly; played again, they come out the same way.
 *
 * Another track ([SleeveTrack.key]): the record and arm slide back into the sleeve as it moves to the
 * middle, the sleeve flies out
 * with its record (to the left for [direction] 1, the next track; to the right for -1, the one before) as
 * the new one flies in from the other side with its own, which then slides out of it.
 */
@Composable
fun RecordSleeveView(
    track: SleeveTrack,
    positionMs: Long,
    durationMs: Long,
    isAdvancing: Boolean,
    record: @Composable (track: SleeveTrack, isLive: Boolean, modifier: Modifier) -> Unit,
    modifier: Modifier = Modifier,
    isRecordOut: Boolean = true,
    direction: Int = 1,
    contentDescription: String? = null,
    /** How far a sleeve flies changing track, in the view's widths: past the screen's edge by default. */
    flyDistance: Float = FLY_DISTANCE,
    /** The sleeves fade as they fly, out and in: for a small one that shouldn't cross what is beside it. */
    fadesInFlight: Boolean = false,
) {
    val latest by rememberUpdatedState(track)
    val latestDirection by rememberUpdatedState(direction)
    val smooth = rememberSmoothPosition(positionMs, isAdvancing)
    val progress = if (durationMs > 0) (smooth.value / durationMs).coerceIn(0f, 1f) else 0f

    // The track whose sleeve is in front; until the record is back in, still the last one.
    var shownKey by remember { mutableStateOf(track.key) }
    // What it looked like last while it was the latest: held while the record goes back in.
    val held = remember { Held(track, progress) }
    val isLatestShown = shownKey == track.key
    if (isLatestShown) {
        held.track = track
        held.progress = progress
    }
    val shown = if (isLatestShown) track else held.track
    val armProgress = if (isLatestShown) progress else held.progress

    // The sleeve flying out, and which way, while the next flies in.
    var leaving by remember { mutableStateOf<SleeveTrack?>(null) }
    var flight by remember { mutableFloatStateOf(1f) }
    var flightDirection by remember { mutableFloatStateOf(1f) }
    // How far out of the sleeve the record is: 0 in, 1 out.
    var recordOut by remember { mutableFloatStateOf(if (isRecordOut) 1f else 0f) }
    val outAtEnd by rememberUpdatedState(if (isRecordOut) 1f else 0f)
    // While the track changes, that motion has the record; a pause meanwhile is seen to at its end.
    var isChanging by remember { mutableStateOf(false) }

    // Paused or played: in or out, evenly.
    LaunchedEffect(isRecordOut, isChanging) {
        if (isChanging) return@LaunchedEffect
        val target = if (isRecordOut) 1f else 0f
        val distance = abs(target - recordOut)
        if (distance == 0f) return@LaunchedEffect
        Animatable(recordOut).animateTo(target, tween((PAUSE_MS * distance).toInt(), easing = LinearEasing)) { recordOut = value }
    }

    // One motion, fast at first and slowing to its end, of which the record going in, the sleeves flying
    // past and the record coming out are parts in turn.
    LaunchedEffect(track.key) {
        if (track.key == shownKey) return@LaunchedEffect
        // Cut short by another track: on from where it was.
        val startOut = recordOut
        isChanging = true
        leaving = null
        flight = 1f
        var swapped = false
        fun swap() {
            if (swapped) return
            swapped = true
            leaving = held.track
            flightDirection = latestDirection.toFloat()
            shownKey = latest.key
        }
        Animatable(0f).animateTo(1f, tween(CHANGE_MS, easing = EaseOutCubic)) {
            when {
                value < RECORD_IN_END -> recordOut = startOut * (1 - value / RECORD_IN_END)
                value < SWAP_END -> {
                    swap()
                    recordOut = 0f
                    flight = (value - RECORD_IN_END) / (SWAP_END - RECORD_IN_END)
                }
                else -> {
                    swap()
                    leaving = null
                    flight = 1f
                    // Paused, it stays in, the sleeve in the middle.
                    recordOut = outAtEnd * (value - SWAP_END) / (1 - SWAP_END)
                }
            }
        }
        swap()
        leaving = null
        recordOut = outAtEnd
        isChanging = false
    }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(PLAN_WIDTH)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
    ) {
        val unit = maxHeight
        val flyBy = maxWidth * flyDistance
        val recordModifier = Modifier
            .offset(unit * (RECORD_CENTER.x - RECORD_RADIUS), unit * (RECORD_CENTER.y - RECORD_RADIUS))
            .size(unit * RECORD_RADIUS * 2)
            .dropShadow(CircleShape, RECORD_SHADOW)
        // The sleeve flying away, its record all the way in.
        leaving?.let { gone ->
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = CENTERED * size.height - flightDirection * flight * flyBy.toPx()
                        if (fadesInFlight) alpha = 1 - flight
                    },
            ) {
                Box(Modifier.fillMaxSize().graphicsLayer { translationX = -(RECORD_CENTER.x - 0.5f) * size.height }) {
                    record(gone, false, recordModifier)
                }
                Sleeve(gone, unit)
            }
        }
        // The sleeve shown, flying in while another flies away.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // To the middle as the record goes in, back as it comes out.
                    val centering = (1 - recordOut) * CENTERED * size.height
                    translationX = centering + if (leaving != null) flightDirection * (1 - flight) * flyBy.toPx() else 0f
                    if (fadesInFlight && leaving != null) alpha = flight
                },
        ) {
            // Its record and arm, out of it as far as [recordOut].
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = -(1 - recordOut) * (RECORD_CENTER.x - 0.5f) * size.height },
            ) {
                record(shown, true, recordModifier)
                Canvas(Modifier.fillMaxSize()) { drawTonearm(armProgress) }
            }
            Sleeve(shown, unit)
        }
    }
}

/** Plain, not state: written as it is drawn, read only when the track changes. */
private class Held(var track: SleeveTrack, var progress: Float)

/**
 * The cover, a square, lifted off what is behind and hiding it: what of the record is in it
 * neither shows nor takes touches.
 */
@Composable
private fun Sleeve(track: SleeveTrack, unit: Dp) {
    val shape = RectangleShape
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(unit)
            .dropShadow(shape, SLEEVE_SHADOW)
            .clip(shape)
            // Opaque, a lighter shade of the colour into the colour: nothing behind shows through.
            .background(Brush.linearGradient(listOf(lerp(track.color, Color.White, 0.3f), track.color)))
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    ) {
        val artwork = track.artwork
        if (artwork != null) {
            Image(bitmap = artwork, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_music_note),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                modifier = Modifier.size(unit * 0.3f),
            )
        }
    }
}

/**
 * The tonearm, in the whole view's plan: from its pivot under the sleeve to the stylus on the record,
 * at the outer groove at [progress] 0, by the label at 1. A light grey tube, bent before its headshell
 * as arms are, a collar, the headshell with its finger lift, and its shadow on the record.
 */
private fun DrawScope.drawTonearm(progress: Float) {
    val unit = size.height
    val angle = ARM_START_ANGLE + (ARM_END_ANGLE - ARM_START_ANGLE) * progress
    withTransform({
        translate(ARM_PIVOT.x * unit, ARM_PIVOT.y * unit)
        rotate(angle * 180f / PI.toFloat(), Offset.Zero)
        scale(unit, unit, Offset.Zero)
    }) {
        // In the arm's own frame: the pivot at the origin, the stylus at (ARM_LENGTH, 0).
        val tube = Path().apply {
            moveTo(0f, 0f)
            lineTo(ArmShape.bendStart.x, ArmShape.bendStart.y)
            quadraticTo(ArmShape.bendControl.x, ArmShape.bendControl.y, ArmShape.headshellBack.x, ArmShape.headshellBack.y)
        }
        // Its shadow first, below and to the right, as the light comes from above.
        val shadow = Offset(ARM_SHADOW.x, ARM_SHADOW.y).rotatedBy(-angle)
        withTransform({ translate(shadow.x, shadow.y) }) {
            drawPath(tube, Color.Black.copy(alpha = 0.28f), style = Stroke(width = TUBE_WIDTH * 1.3f, cap = StrokeCap.Round))
            headshell { offset, size, _ -> drawRoundRect(Color.Black.copy(alpha = 0.28f), offset, size, CornerRadius(0.004f)) }
        }
        drawPath(tube, TUBE_SHADE, style = Stroke(width = TUBE_WIDTH, cap = StrokeCap.Round))
        drawPath(tube, TUBE_LIGHT, style = Stroke(width = TUBE_WIDTH * 0.6f, cap = StrokeCap.Round))
        drawPath(tube, TUBE_SHINE, style = Stroke(width = TUBE_WIDTH * 0.18f, cap = StrokeCap.Round))
        headshell { offset, size, part ->
            when (part) {
                HeadshellPart.Collar -> {
                    drawRoundRect(TUBE_SHADE, offset, size, CornerRadius(0.003f))
                    drawRect(TUBE_SHINE, offset + Offset(0f, size.height * 0.2f), Size(size.width, size.height * 0.2f))
                }
                HeadshellPart.Shell -> {
                    drawRoundRect(SHELL_SHADE, offset, size, CornerRadius(0.004f))
                    drawRoundRect(SHELL_LIGHT, offset, Size(size.width, size.height * 0.72f), CornerRadius(0.004f))
                }
                HeadshellPart.Window -> drawRect(SHELL_WINDOW, offset, size)
                HeadshellPart.Lift -> drawRect(LIFT, offset, size)
            }
        }
    }
}

private enum class HeadshellPart { Collar, Shell, Window, Lift }

/** The headshell's parts, each a rectangle in the headshell's frame, drawn by [draw] in turn. */
private inline fun DrawScope.headshell(draw: DrawScope.(Offset, Size, HeadshellPart) -> Unit) {
    withTransform({
        translate(ArmShape.headshellBack.x, ArmShape.headshellBack.y)
        rotate(HEADSHELL_OFFSET_DEGREES, Offset.Zero)
    }) {
        // Along +x to the stylus.
        draw(Offset(-0.012f, -COLLAR_WIDTH / 2), Size(0.016f, COLLAR_WIDTH), HeadshellPart.Collar)
        draw(Offset(0.002f, -SHELL_WIDTH / 2), Size(HEADSHELL_LENGTH, SHELL_WIDTH), HeadshellPart.Shell)
        draw(Offset(HEADSHELL_LENGTH * 0.62f, -0.007f), Size(0.011f, 0.011f), HeadshellPart.Window)
        draw(Offset(HEADSHELL_LENGTH * 0.78f, SHELL_WIDTH / 2), Size(0.004f, 0.05f), HeadshellPart.Lift)
    }
}

private fun Offset.rotatedBy(radians: Float) = Offset(x * cos(radians) - y * sin(radians), x * sin(radians) + y * cos(radians))

// The plan: the sleeve 1 tall and wide from (0, 0); the view as wide as [PLAN_WIDTH].


/** How far right the sleeve moves to be in the middle, alone, the record in it. */
private val CENTERED: Float get() = (PLAN_WIDTH - 1) / 2
/**
 * Shadows drawn, not the platform's: those are lost on a dark screen. Each a little smaller than what
 * casts it and thrown down, as by a light above: no dark ring round the edge, a shadow below. The
 * sleeve's falls far and soft; the record's, half as high, half as far and as soft.
 */
private val SLEEVE_SHADOW = Shadow(radius = 24.dp, spread = (-8).dp, color = Color.Black, offset = DpOffset(0.dp, 16.dp), alpha = 0.65f)
private val RECORD_SHADOW = Shadow(radius = 12.dp, spread = (-4).dp, color = Color.Black, offset = DpOffset(0.dp, 8.dp), alpha = 0.65f)

/** The record's centre and radius; out of the sleeve, a third of it shows. In, it is hidden whole. */
private val RECORD_CENTER = Offset(0.912f, 0.5f)
private const val RECORD_RADIUS = 0.411f

/** As wide as the sleeve and the record out of it: from the sleeve's left edge to the record's right, so they sit in the middle. */
private val PLAN_WIDTH = RECORD_CENTER.x + RECORD_RADIUS

/** Where the stylus is at the start and at the end: by the outer edge, below the middle, and by the label. */
private val STYLUS_START = RECORD_CENTER + Offset(cos(0.44f), sin(0.44f)) * (RECORD_RADIUS * 0.93f)
private val STYLUS_END = RECORD_CENTER + Offset(cos(-0.09f), sin(-0.09f)) * (RECORD_RADIUS * 0.47f)

/** The pivot, under the sleeve, as far from both: on the line halfway between, down and to the left. */
private val ARM_PIVOT: Offset = run {
    val middle = (STYLUS_START + STYLUS_END) / 2f
    val along = STYLUS_START - STYLUS_END
    val across = Offset(-along.y, along.x) / hypot(along.x, along.y)
    middle + across * 0.55f
}
private val ARM_LENGTH = (STYLUS_START - ARM_PIVOT).getDistance()
private val ARM_START_ANGLE = (STYLUS_START - ARM_PIVOT).let { atan2(it.y, it.x) }
private val ARM_END_ANGLE = (STYLUS_END - ARM_PIVOT).let { atan2(it.y, it.x) }

/** The headshell turned from the arm's line, as arms bend so the stylus sits along the groove. */
private const val HEADSHELL_OFFSET_DEGREES = -32f
private const val HEADSHELL_LENGTH = 0.062f
private const val SHELL_WIDTH = 0.04f
private const val COLLAR_WIDTH = 0.03f
private const val TUBE_WIDTH = 0.022f
private val ARM_SHADOW = Offset(0.012f, 0.02f)

/** The arm's shape in its frame: a straight tube, a bend, then the headshell with the stylus at its tip. */
private object ArmShape {
    private val offset = HEADSHELL_OFFSET_DEGREES * PI.toFloat() / 180f
    private val headshellAxis = Offset(cos(offset), sin(offset))
    private val tip = Offset(ARM_LENGTH, 0f)
    val headshellBack = tip - headshellAxis * (HEADSHELL_LENGTH + 0.002f)
    val bendControl = headshellBack - headshellAxis * 0.07f
    val bendStart = bendControl * (1 - 0.06f / bendControl.getDistance())
}

/** Quick: tracks are skipped through faster than a slower one would keep up with. */
private const val CHANGE_MS = 550

/** The record all the way in or out on pause and play. */
private const val PAUSE_MS = 300

/** Where along the change, eased, the record is in and the sleeves fly, and where the new record starts out. */
private const val RECORD_IN_END = 0.24f
private const val SWAP_END = 0.62f

/** How far a sleeve flies, past the screen's edge. */
private const val FLY_DISTANCE = 1.5f

private val TUBE_SHADE = Color(0xFFA9AEB4)
private val TUBE_LIGHT = Color(0xFFDDE0E3)
private val TUBE_SHINE = Color(0xFFF8F9FA)
private val SHELL_SHADE = Color(0xFFB9BEC3)
private val SHELL_LIGHT = Color(0xFFECEEF0)
private val SHELL_WINDOW = Color(0xFF34373B)
private val LIFT = Color(0xFFC7CBD0)

@Preview(showBackground = true, widthDp = 400)
@Composable
private fun RecordSleeveViewPreview() {
    CologneTheme {
        RecordSleeveView(
            track = SleeveTrack("1", null, MaterialTheme.colorScheme.primary),
            positionMs = 60_000,
            durationMs = 240_000,
            isAdvancing = false,
            record = { _, _, modifier -> Box(modifier.background(Color.Black, CircleShape)) },
        )
    }
}
