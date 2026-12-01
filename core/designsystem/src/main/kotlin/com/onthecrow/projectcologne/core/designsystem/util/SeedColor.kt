package com.onthecrow.projectcologne.core.designsystem.util

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The colour a picture is themed by, the way the system themes by the wallpaper: not the average, which
 * goes muddy, but the hue that is both vivid and covers much of the picture. A picture with next to no
 * colour gives its average grey. Blocking: a few ms for a cover, which is scaled down first.
 */
fun Bitmap.seedColor(): Color {
    val scale = min(1f, SAMPLE_SIZE.toFloat() / max(width, height))
    val sample = if (scale < 1f) {
        Bitmap.createScaledBitmap(this, max(1, (width * scale).roundToInt()), max(1, (height * scale).roundToInt()), true)
    } else {
        this
    }
    val pixels = IntArray(sample.width * sample.height)
    if (sample.config == Bitmap.Config.HARDWARE) {
        sample.copy(Bitmap.Config.ARGB_8888, false).also { it.getPixels(pixels, 0, it.width, 0, 0, it.width, it.height) }.recycle()
    } else {
        sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
    }
    if (sample !== this) sample.recycle()
    return seedColor(pixels)
}

/** [pixels] as ARGB. */
internal fun seedColor(pixels: IntArray): Color {
    // Per hue: how much of the picture, how vivid, and the sum of the colours to average.
    val weight = FloatArray(HUE_BINS)
    val red = FloatArray(HUE_BINS)
    val green = FloatArray(HUE_BINS)
    val blue = FloatArray(HUE_BINS)
    var greyRed = 0f
    var greyGreen = 0f
    var greyBlue = 0f
    var opaque = 0
    for (pixel in pixels) {
        if (pixel ushr 24 < 128) continue
        val r = (pixel shr 16 and 0xFF) / 255f
        val g = (pixel shr 8 and 0xFF) / 255f
        val b = (pixel and 0xFF) / 255f
        opaque++
        greyRed += r
        greyGreen += g
        greyBlue += b
        val high = max(r, max(g, b))
        val low = min(r, min(g, b))
        val chroma = high - low
        // Near grey, or too dark or light to tell the hue: no say in it.
        if (chroma < MIN_CHROMA || high < MIN_VALUE) continue
        val hue = when (high) {
            r -> ((g - b) / chroma).mod(6f)
            g -> (b - r) / chroma + 2
            else -> (r - g) / chroma + 4
        } / 6f
        val bin = (hue * HUE_BINS).toInt().coerceIn(0, HUE_BINS - 1)
        // Vivid colours count for more, as in the system's scoring, but a speck of red doesn't beat a sky.
        val vote = sqrt(chroma)
        weight[bin] += vote
        red[bin] += r * vote
        green[bin] += g * vote
        blue[bin] += b * vote
    }
    if (opaque == 0) return Color.Black

    // A hue spreads over its neighbours: score each by itself and the bins next to it.
    var best = -1
    var bestScore = 0f
    for (bin in 0 until HUE_BINS) {
        val score = weight[bin] + 0.5f * (weight[(bin + 1) % HUE_BINS] + weight[(bin + HUE_BINS - 1) % HUE_BINS])
        if (score > bestScore) {
            bestScore = score
            best = bin
        }
    }
    // Colour covering too little of the picture doesn't make it a colourful one.
    if (best < 0 || bestScore < opaque * MIN_COLOURED_SHARE) {
        return Color(greyRed / opaque, greyGreen / opaque, greyBlue / opaque)
    }
    var sumWeight = 0f
    var sumRed = 0f
    var sumGreen = 0f
    var sumBlue = 0f
    for (offset in -1..1) {
        val bin = (best + offset + HUE_BINS) % HUE_BINS
        sumWeight += weight[bin]
        sumRed += red[bin]
        sumGreen += green[bin]
        sumBlue += blue[bin]
    }
    return Color(sumRed / sumWeight, sumGreen / sumWeight, sumBlue / sumWeight)
}

/** The system scales the wallpaper to about this before it picks the colours. */
private const val SAMPLE_SIZE = 112
private const val HUE_BINS = 36
private const val MIN_CHROMA = 0.12f
private const val MIN_VALUE = 0.15f
private const val MIN_COLOURED_SHARE = 0.04f
