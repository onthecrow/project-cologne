package com.onthecrow.projectcologne.core.designsystem.component

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToLong
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A vinyl record, drawn: grooves in tracks of uneven length under a fixed light, and a label showing
 * [artwork] when there is one, else [labelText] round its edge. While [isSpinning] the record turns at
 * 33⅓ rpm, speeding up and slowing down like a turntable; specks of dust and the uneven sheen of the
 * pressing show the whole disc turning, not only the label. While [scrubPositionMs] is given the hand turns
 * it instead: as far as that position moves, at the same 33⅓ rpm. And it can be turned by a finger on it:
 * [onHandTurn] says how far, as the music that much turning plays (clockwise: on), from where the finger
 * took it, and answers how far the music did go: at either end of the track the record goes no further,
 * as against a wall, and turning back moves it at once.
 * [onHandRelease] says it has stopped. Let go with a spin, it coasts on, slowing down, before it
 * stops; a touch catches it. When [playsOnRelease], the music going on after the hand: spun on, it slows
 * only to the playing speed and plays on from there without a break; spun back, it stops first, then
 * plays. [seed] picks the tracks, so
 * each record looks its own; the dust lies somewhere else every time the record is shown. The vinyl
 * is pressed in a deep shade of [color]: a grey one gives black vinyl.
 */
@Composable
fun VinylRecordView(
    isSpinning: Boolean,
    modifier: Modifier = Modifier,
    artwork: ImageBitmap? = null,
    labelText: String = "",
    seed: Int = 0,
    scrubPositionMs: Long? = null,
    onHandTurn: ((offsetMs: Long) -> Long)? = null,
    onHandRelease: (() -> Unit)? = null,
    playsOnRelease: Boolean = false,
    color: Color = MaterialTheme.colorScheme.primary,
    holeColor: Color = MaterialTheme.colorScheme.surface,
    contentDescription: String? = null,
    /** How high it stands, for its shadow; 0 for none, when what holds it casts one of its own. */
    elevation: Dp = 16.dp,
) {
    val speed = remember { Animatable(0f) }
    val angle = remember { mutableFloatStateOf(0f) }
    // Dragged through by hand: the record turns as far as the music moves, either way, and stops dead
    // when the hand takes it; let go, it speeds up again.
    val isScrubbing = scrubPositionMs != null
    val scrubAnchor = remember { mutableStateOf<Pair<Long, Float>?>(null) }
    SideEffect {
        if (scrubPositionMs != null) {
            val anchor = scrubAnchor.value ?: (scrubPositionMs to angle.floatValue).also { scrubAnchor.value = it }
            angle.floatValue = (anchor.second + (scrubPositionMs - anchor.first) / 1000f * DEGREES_PER_SECOND) % 360f
        } else {
            scrubAnchor.value = null
        }
    }
    LaunchedEffect(isScrubbing) {
        if (isScrubbing) speed.snapTo(0f)
    }
    LaunchedEffect(isSpinning) {
        speed.animateTo(
            targetValue = if (isSpinning) 1f else 0f,
            animationSpec = if (isSpinning) tween(SPIN_UP_MS, easing = FastOutSlowInEasing) else tween(SPIN_DOWN_MS, easing = LinearOutSlowInEasing),
        )
    }
    LaunchedEffect(Unit) {
        while (true) {
            snapshotFlow { speed.value > 0f }.first { it }
            var lastNanos = withFrameNanos { it }
            while (speed.value > 0f && scrubAnchor.value == null) {
                withFrameNanos { nanos ->
                    val seconds = (nanos - lastNanos) / 1_000_000_000f
                    angle.floatValue = (angle.floatValue + seconds * DEGREES_PER_SECOND * speed.value) % 360f
                    lastNanos = nanos
                }
            }
        }
    }
    val pressing = remember(seed) { Pressing(seed) }
    // The newest callbacks, without restarting a turn under way when they change.
    val turn by rememberUpdatedState(onHandTurn)
    val release by rememberUpdatedState(onHandRelease)
    val playsOn by rememberUpdatedState(playsOnRelease)
    val scope = rememberCoroutineScope()
    // One hand on the record, from the touch that takes it until it stops: let go with a spin, it coasts on,
    // slowing down, and turns the music as it goes; caught while coasting, the same hand goes on.
    val hand = remember {
        object : HandListener {
            var degrees = 0f
            var hasTurned = false
            var coasting: Job? = null

            /** Reports the turn; false when the track's end held the record back, which then stays at it. */
            fun report(): Boolean {
                val wanted = (degrees / DEGREES_PER_SECOND * 1000).roundToLong()
                val taken = turn?.invoke(wanted) ?: return true
                if (taken == wanted) return true
                degrees = taken / 1000f * DEGREES_PER_SECOND
                return false
            }

            override fun onDown() {
                val caught = coasting?.isActive == true
                coasting?.cancel()
                if (!caught) {
                    degrees = 0f
                    hasTurned = false
                }
            }

            override fun onTurn(degrees: Float) {
                this.degrees += degrees
                hasTurned = true
                report()
            }

            override fun onUp(degreesPerSecond: Float) {
                if (!hasTurned) return
                // Spun on with the music to play after: it needn't stop, only come down to the playing speed.
                val joinsPlaying = playsOn && degreesPerSecond > 0f
                coasting = scope.launch {
                    // How fast it turns when the music takes over, as a share of the playing speed.
                    var handOverSpeed = 0f
                    when {
                        joinsPlaying && degreesPerSecond > DEGREES_PER_SECOND -> {
                            var heldBack = false
                            coast(degreesPerSecond, downTo = DEGREES_PER_SECOND) { heldBack = true }
                            handOverSpeed = if (heldBack) 0f else 1f
                        }
                        // Slower than playing already: the music takes it as it is and speeds it up.
                        joinsPlaying -> handOverSpeed = degreesPerSecond / DEGREES_PER_SECOND
                        abs(degreesPerSecond) > MIN_COAST_DEGREES_PER_SECOND -> coast(degreesPerSecond, downTo = STOP_DEGREES_PER_SECOND) {}
                    }
                    hasTurned = false
                    // The turntable goes on at the speed the hand left it, not from a standstill.
                    speed.snapTo(handOverSpeed)
                    release?.invoke()
                }
            }

            /** Slows down from [degreesPerSecond] until under [downTo]; an end of the track stops it there ([onHeldBack]). */
            suspend fun coast(degreesPerSecond: Float, downTo: Float, onHeldBack: () -> Unit) {
                AnimationState(degrees, degreesPerSecond).animateDecay(exponentialDecay(COAST_FRICTION, absVelocityThreshold = downTo)) {
                    degrees = value
                    if (!report()) {
                        onHeldBack()
                        cancelAnimation()
                    }
                }
            }
        }
    }
    val vinylColor by animateColorAsState(color, tween(COLOR_CHANGE_MS), label = "vinyl")
    val vinyl = remember(vinylColor) { VinylShades(vinylColor) }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .then(if (elevation > 0.dp) Modifier.shadow(elevation = elevation, shape = CircleShape) else Modifier)
            .then(if (onHandTurn != null) Modifier.handTurns(hand) else Modifier)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        // The record turns as a layer, drawn once; the light on it stays put, on top.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle.floatValue },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) { drawDisc(pressing, vinyl) }
            val labelPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
            Canvas(Modifier.fraction(LABEL_END)) { drawLabel(artwork, labelText, labelPaint, holeColor) }
        }
        Canvas(Modifier.fillMaxSize()) { drawSheen(pressing) }
    }
}

/**
 * A finger on the record turns it: the angle it goes round the centre, unwound, reported as music time
 * from where it was put down, as long as it moves. Too near the spindle the angle means nothing, so moves
 * there don't count.
 */
/** What a finger does to the record, in degrees, clockwise. */
private interface HandListener {
    /** A finger is on the record. */
    fun onDown()

    /** It turned the record by [degrees] more. */
    fun onTurn(degrees: Float)

    /** It let go, the record turning at [degreesPerSecond] by then. */
    fun onUp(degreesPerSecond: Float)
}

/**
 * A finger on the record turns it: the angle it goes round the centre, unwound, as long as it moves. Too
 * near the spindle the angle means nothing, so moves there don't count. A turn under [TURN_SLOP_DEGREES]
 * is a touch, not a turn.
 */
private fun Modifier.handTurns(listener: HandListener) = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) / 2f
        if ((down.position - center).getDistance() > radius) return@awaitEachGesture
        listener.onDown()
        // Recent (time, turned) points, for the speed at letting go.
        val recent = ArrayDeque<Pair<Long, Float>>()
        var last = angleOf(down.position, center)
        var turned = 0f
        var reported = 0f
        var turning = false
        recent.addLast(down.uptimeMillis to 0f)
        var upTime = down.uptimeMillis
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            upTime = change.uptimeMillis
            if (!change.pressed) break
            if ((change.position - center).getDistance() <= radius * NO_TURN_FRACTION) continue
            val angle = angleOf(change.position, center)
            // Unwound: across the 180° line the turn goes on, it doesn't jump back.
            turned += ((angle - last + 540f) % 360f) - 180f
            last = angle
            recent.addLast(change.uptimeMillis to turned)
            while (recent.size > 2 && change.uptimeMillis - recent.first().first > SPEED_WINDOW_MS) recent.removeFirst()
            if (!turning && abs(turned) >= TURN_SLOP_DEGREES) turning = true
            if (turning) {
                change.consume()
                listener.onTurn(turned - reported)
                reported = turned
            }
        }
        listener.onUp(if (turning) releaseSpeed(recent, upTime) else 0f)
    }
}

/**
 * Degrees a second over the last moments of a turn, from [recent] (time, turned) points; zero when the
 * finger had stopped before it let go [upTime].
 */
private fun releaseSpeed(recent: ArrayDeque<Pair<Long, Float>>, upTime: Long): Float {
    if (recent.size < 2) return 0f
    val (lastTime, lastTurned) = recent.last()
    if (upTime - lastTime > STOPPED_MS) return 0f
    val (firstTime, firstTurned) = recent.first()
    val elapsed = lastTime - firstTime
    return if (elapsed > 0) (lastTurned - firstTurned) / elapsed * 1000f else 0f
}

/** Clockwise from 3 o'clock, as the record turns. */
private fun angleOf(point: Offset, center: Offset): Float =
    Math.toDegrees(atan2((point.y - center.y).toDouble(), (point.x - center.x).toDouble())).toFloat()

/** As big as [fraction] of the parent's smaller side, centred. */
private fun Modifier.fraction(fraction: Float) = layout { measurable, constraints ->
    val side = (min(constraints.maxWidth, constraints.maxHeight) * fraction).roundToInt()
    val placeable = measurable.measure(constraints.copy(minWidth = side, maxWidth = side, minHeight = side, maxHeight = side))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/**
 * What tells one record from another: where its tracks end and how bright each groove catches the light,
 * the same every time for one [seed]; and where the dust lies, different every time the record is made.
 * Radii are fractions of the record's radius.
 */
private class Pressing(seed: Int) {
    private val random = Random(seed)

    /** The bands between the tracks, outside in. Tracks run from 3 to 9 % of the radius wide. */
    val trackGaps: List<Float> = buildList {
        var edge = GROOVES_END
        while (true) {
            edge -= 0.03f + random.nextFloat() * 0.07f
            if (edge - GROOVES_START < 0.03f) break
            add(edge)
        }
    }

    /** Per groove, how strongly it catches the light: a few strongly, most faintly. */
    val grooveShine: FloatArray = FloatArray(GROOVE_COUNT) { random.nextFloat().let { it * it * it } }

    /** Specks of dust and fine scratches: radius, angle in degrees, length in degrees (0: a speck). */
    val dust: List<Triple<Float, Float, Float>> = List(DUST_COUNT) {
        Triple(
            LEAD_OUT_START + Random.nextFloat() * (LEAD_IN_END - LEAD_OUT_START),
            Random.nextFloat() * 360f,
            if (Random.nextFloat() < 0.35f) 4f + Random.nextFloat() * 14f else 0f,
        )
    }

    /** The pressing's uneven tone round the disc, which shows it turning: alpha of white per angle. */
    val tone: Array<Pair<Float, Color>> = run {
        val phases = FloatArray(3) { random.nextFloat() * 2 * PI.toFloat() }
        Array(TONE_STOP_COUNT + 1) { index ->
            val turn = index / TONE_STOP_COUNT.toFloat() * 2 * PI.toFloat()
            val wave = 0.5f + 0.25f * sin(turn + phases[0]) + 0.15f * sin(2 * turn + phases[1]) + 0.1f * sin(3 * turn + phases[2])
            index / TONE_STOP_COUNT.toFloat() to Color.White.copy(alpha = 0.055f * wave.coerceIn(0f, 1f))
        }.also { it[TONE_STOP_COUNT] = 1f to it[0].second }
    }
}

private fun DrawScope.drawDisc(pressing: Pressing, vinyl: VinylShades) {
    val radius = size.minDimension / 2
    drawCircle(vinyl.rim, radius)
    drawCircle(vinyl.base, radius * EDGE)

    // The grooved part, between a smooth lead-in at the edge and a smooth lead-out by the label.
    drawRing(vinyl.grooveBed, radius * GROOVES_START, radius * GROOVES_END)
    val step = (GROOVES_END - GROOVES_START) * radius / GROOVE_COUNT
    val grooveStroke = Stroke(width = step * 0.45f)
    for (index in 0 until GROOVE_COUNT) {
        drawCircle(vinyl.groove, radius * GROOVES_START + step * (index + 0.5f), style = grooveStroke)
    }
    // Between the tracks the groove runs on fast: a narrow band, smoother and darker.
    val gapWidth = radius * 0.012f
    for (gap in pressing.trackGaps) {
        drawCircle(vinyl.gap, radius * gap, style = Stroke(gapWidth))
        drawCircle(GapEdgeColor, radius * gap + gapWidth / 2, style = Stroke(1.dp.toPx() * 0.6f))
    }
    drawRing(vinyl.leadOut, radius * LABEL_END, radius * GROOVES_START)

    drawRing(Brush.sweepGradient(*pressing.tone, center = center), radius * LABEL_END, radius * EDGE)
    for ((at, angle, length) in pressing.dust) {
        val dustRadius = radius * at
        if (length == 0f) {
            val position = Offset(center.x + dustRadius * cos(angle.toRadians()), center.y + dustRadius * sin(angle.toRadians()))
            drawCircle(DustColor, max(0.35.dp.toPx(), 0.6f), position)
        } else {
            drawArc(
                color = ScratchColor,
                startAngle = angle,
                sweepAngle = length,
                useCenter = false,
                topLeft = Offset(center.x - dustRadius, center.y - dustRadius),
                size = Size(dustRadius * 2, dustRadius * 2),
                style = Stroke(max(0.25.dp.toPx(), 0.6f)),
            )
        }
    }
}

/**
 * Light off two opposite sides: sharp and bright on the smooth vinyl, soft on the grooves, where it
 * breaks up into streaks along the grooves that catch it.
 */
private fun DrawScope.drawSheen(pressing: Pressing) {
    val radius = size.minDimension / 2
    val sharp = Brush.sweepGradient(*sheenStops(core = 0.010f, coreAlpha = 0.6f, glow = 0.035f, glowAlpha = 0.14f), center = center)
    drawRing(sharp, radius * GROOVES_END, radius * EDGE)
    drawRing(sharp, radius * LABEL_END, radius * GROOVES_START)

    drawRing(
        Brush.sweepGradient(*sheenStops(core = 0.035f, coreAlpha = 0.14f, glow = 0.09f, glowAlpha = 0.05f), center = center),
        radius * GROOVES_START,
        radius * GROOVES_END,
    )
    val step = (GROOVES_END - GROOVES_START) * radius / GROOVE_COUNT
    val streakStroke = Stroke(width = step * 0.5f)
    val streak = Brush.sweepGradient(*sheenStops(core = 0.02f, coreAlpha = 1f, glow = 0.06f, glowAlpha = 0.25f), center = center)
    for (index in 0 until GROOVE_COUNT) {
        val shine = pressing.grooveShine[index]
        if (shine < 0.05f) continue
        drawCircle(streak, radius * GROOVES_START + step * index, alpha = 0.9f * shine, style = streakStroke)
    }
}

/**
 * The shades of vinyl pressed in [color]: its hue, somewhat less vivid, dark. The lightness of each is
 * that of black vinyl's under a lamp, so any colour reads as vinyl and white streaks show on it.
 */
private class VinylShades(color: Color) {
    private val hue: Float
    private val saturation: Float

    init {
        val r = color.red
        val g = color.green
        val b = color.blue
        val high = max(r, max(g, b))
        val low = min(r, min(g, b))
        val chroma = high - low
        val lightness = (high + low) / 2
        hue = when {
            chroma == 0f -> 0f
            high == r -> 60f * ((g - b) / chroma).mod(6f)
            high == g -> 60f * ((b - r) / chroma + 2)
            else -> 60f * ((r - g) / chroma + 4)
        }
        saturation = if (chroma == 0f) 0f else (chroma / (1 - abs(2 * lightness - 1))).coerceIn(0f, 1f) * 0.8f
    }

    private fun shade(lightness: Float) = Color.hsl(hue, saturation, lightness)

    /** The edge, rounded off: catching a little light, lighter than the face, not a dark outline. */
    val rim = shade(0.22f)
    val base = shade(0.15f)
    val grooveBed = shade(0.19f)
    val groove = shade(0.08f)
    val gap = shade(0.05f)
    val leadOut = shade(0.11f)
}

private fun DrawScope.drawRing(color: Color, inner: Float, outer: Float) =
    drawCircle(color, (inner + outer) / 2, style = Stroke(outer - inner))

private fun DrawScope.drawRing(brush: Brush, inner: Float, outer: Float) =
    drawCircle(brush, (inner + outer) / 2, style = Stroke(outer - inner))

private fun Float.toRadians() = this / 180f * PI.toFloat()

private fun DrawScope.drawLabel(artwork: ImageBitmap?, text: String, paint: Paint, holeColor: Color) {
    val radius = size.minDimension / 2
    if (artwork != null) {
        val circle = Path().apply { addOval(Rect(Offset.Zero, size)) }
        clipPath(circle) {
            // Centre-cropped to a square.
            val side = min(artwork.width, artwork.height)
            drawImage(
                image = artwork,
                srcOffset = IntOffset((artwork.width - side) / 2, (artwork.height - side) / 2),
                srcSize = IntSize(side, side),
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                filterQuality = FilterQuality.Medium,
            )
        }
        drawCircle(Color.Black.copy(alpha = 0.35f), radius - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
    } else {
        drawCircle(LabelColor, radius)
        drawCircle(LabelInk, radius * 0.4f, style = Stroke(radius * 0.035f))
        if (text.isNotBlank()) drawCurvedText(text.uppercase(), radius, paint)
    }
    drawCircle(holeColor, radius * HOLE_FRACTION)
}

/** [text] clockwise round the label, centred at the top, tops of the letters outwards. */
private fun DrawScope.drawCurvedText(text: String, radius: Float, paint: Paint) {
    val baseline = radius * 0.62f
    val circumference = 2 * PI.toFloat() * baseline
    paint.color = LabelInk.toArgb()
    paint.typeface = Typeface.DEFAULT
    paint.letterSpacing = 0.12f
    paint.textSize = radius * 0.13f
    val width = paint.measureText(text)
    val maxWidth = circumference * 0.92f
    if (width > maxWidth) paint.textSize *= maxWidth / width
    val textWidth = paint.measureText(text)
    // A circle from the bottom round to the bottom again: the middle of the path is the top of the label.
    val path = android.graphics.Path().apply {
        addArc(RectF(center.x - baseline, center.y - baseline, center.x + baseline, center.y + baseline), 90f, 359.9f)
    }
    drawIntoCanvas { it.nativeCanvas.drawTextOnPath(text, path, (circumference - textWidth) / 2, 0f, paint) }
}

/** White streaks off two opposite sides, lower left and upper right; 0 is 3 o'clock, clockwise. */
private fun sheenStops(core: Float, coreAlpha: Float, glow: Float, glowAlpha: Float): Array<Pair<Float, Color>> =
    Array(SHEEN_STOP_COUNT + 1) { index ->
        val fraction = index / SHEEN_STOP_COUNT.toFloat()
        var alpha = 0f
        for (highlight in floatArrayOf(0.375f, 0.875f)) {
            val distance = abs(fraction - highlight).let { min(it, 1 - it) }
            alpha += coreAlpha * gaussian(distance, core) + glowAlpha * gaussian(distance, glow)
        }
        fraction to Color.White.copy(alpha = alpha.coerceAtMost(1f))
    }

private fun gaussian(x: Float, width: Float) = exp(-(x * x) / (2 * width * width))

private const val SHEEN_STOP_COUNT = 180
private const val TONE_STOP_COUNT = 36
private const val GROOVE_COUNT = 150
private const val DUST_COUNT = 26

// Radii, as fractions of the record's.
private const val EDGE = 0.985f
private const val LEAD_IN_END = 0.975f
private const val GROOVES_END = 0.935f
private const val GROOVES_START = 0.5f
private const val LEAD_OUT_START = 0.43f
private const val LABEL_END = 0.4f
private const val HOLE_FRACTION = 0.07f

/** 33⅓ rpm. */
private const val DEGREES_PER_SECOND = 200f
private const val SPIN_UP_MS = 700
private const val SPIN_DOWN_MS = 1_100

/** The last moments of a turn its speed at letting go is taken over. */
private const val SPEED_WINDOW_MS = 100L

/** A finger still for this long before it lets go had stopped the record. */
private const val STOPPED_MS = 80L

/** Slower than this when let go, the record stops where it is. */
private const val MIN_COAST_DEGREES_PER_SECOND = 30f

/**
 * A coasting record this slow has stopped as far as the eye goes: the music starts then, not after the
 * long imperceptible tail of the slowing down.
 */
private const val STOP_DEGREES_PER_SECOND = 15f

/** How quickly a record let go with a spin slows down; lower coasts further, like a heavier platter. */
private const val COAST_FRICTION = 0.6f

/** How far a finger turns before it counts as turning, not a tap. */
private const val TURN_SLOP_DEGREES = 3f

/** Inside this part of the radius, by the spindle, a finger's angle is too unsteady to turn by. */
private const val NO_TURN_FRACTION = 0.12f
private const val COLOR_CHANGE_MS = 600

private val GapEdgeColor = Color(0x22FFFFFF)
private val DustColor = Color(0x59FFFFFF)
private val ScratchColor = Color(0x40FFFFFF)
private val LabelColor = Color(0xFF050505)
private val LabelInk = Color(0xFFF2F2F2)

@Preview
@Composable
private fun VinylRecordViewPreview() {
    CologneTheme {
        VinylRecordView(isSpinning = false, labelText = "Artist name • Album name", modifier = Modifier.size(320.dp))
    }
}
