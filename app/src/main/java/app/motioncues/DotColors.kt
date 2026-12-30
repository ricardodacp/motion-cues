package app.motioncues

import android.graphics.Color
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Apple's palette: the default grayscale plus six colours (light and dark appearance values). */
enum class Tint(val light: Int, val dark: Int) {
    GRAYSCALE(0xFF000000.toInt(), 0xFFFFFFFF.toInt()),
    RED(0xFFFF383C.toInt(), 0xFFFF4245.toInt()),
    ORANGE(0xFFFF8D28.toInt(), 0xFFFF9230.toInt()),
    YELLOW(0xFFFFCC00.toInt(), 0xFFFFD600.toInt()),
    GREEN(0xFF34C759.toInt(), 0xFF30D158.toInt()),
    BLUE(0xFF0088FF.toInt(), 0xFF0091FF.toInt()),
    PURPLE(0xFFCB30E0.toInt(), 0xFFDB34F2.toInt());

    /** Colour of a dot sitting on content of the given gray level (0..255). */
    fun over(backdrop: Int): Int {
        if (this == GRAYSCALE) {
            // Measured in Apple's video: a dot is the inverse of what is behind it (241→10, 210→43, 178→74).
            var v = 255 - backdrop
            if (abs(v - backdrop) < MIN_GRAY_STEP) v = if (backdrop >= 128) backdrop - MIN_GRAY_STEP else backdrop + MIN_GRAY_STEP
            return Color.rgb(v, v, v)
        }
        val bright = backdrop >= 118
        val base = if (bright) light else dark
        val behind = luminance(Color.rgb(backdrop, backdrop, backdrop))
        for (step in 0..10) {
            val c = blend(base, if (bright) Color.BLACK else Color.WHITE, step * 0.07f)
            val l = luminance(c)
            if ((maxOf(l, behind) + 0.05f) / (minOf(l, behind) + 0.05f) >= MIN_CONTRAST) return c
        }
        return blend(base, if (bright) Color.BLACK else Color.WHITE, 0.7f)
    }

    private fun blend(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).roundToInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).roundToInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).roundToInt(),
    )

    companion object {
        private const val MIN_GRAY_STEP = 95
        private const val MIN_CONTRAST = 2.2f

        fun luminance(c: Int): Float {
            fun lin(v: Int) = (v / 255f).let { if (it <= 0.04045f) it / 12.92f else ((it + 0.055f) / 1.055f).pow(2.4f) }
            return 0.2126f * lin(Color.red(c)) + 0.7152f * lin(Color.green(c)) + 0.0722f * lin(Color.blue(c))
        }
    }
}

/** A small grayscale copy of the screen, [scale] times smaller than the real one. */
class Backdrop(private val gray: ByteArray, val width: Int, val height: Int, private val scale: Float) {
    private val ring = IntArray(12)

    fun sameAs(other: Backdrop?) = other != null && width == other.width && gray.contentEquals(other.gray)

    /**
     * Gray level around a dot. Uses the median of a ring just outside it, so neither text nor the
     * dots that were on screen when the picture was taken can flip the result.
     */
    fun around(x: Float, y: Float, radius: Float): Int {
        for (n in ring.indices) {
            val px = ((x + RING_COS[n] * radius) / scale).toInt().coerceIn(0, width - 1)
            val py = ((y + RING_SIN[n] * radius) / scale).toInt().coerceIn(0, height - 1)
            ring[n] = gray[py * width + px].toInt() and 0xFF
        }
        ring.sort()
        return (ring[5] + ring[6]) / 2
    }

    private companion object {
        val RING_COS = FloatArray(12) { cos(it * Math.PI / 6).toFloat() }
        val RING_SIN = FloatArray(12) { sin(it * Math.PI / 6).toFloat() }
    }
}
