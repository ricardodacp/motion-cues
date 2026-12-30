package app.motioncues

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh

enum class Pattern { REGULAR, DYNAMIC }

/**
 * The dots: an endless staggered lattice that slides with the passenger's inertia, seen through a
 * mask that only lets dots near the left and right edges be visible.
 *
 * Every constant marked "measured" comes from tracking the dots frame by frame in Apple's own
 * Vehicle Motion Cues video (iPhone 15 Pro, 393 pt wide); 1 pt is treated as 1 dp.
 */
class DotField {
    /** Distance the lattice has slid, in dp. Never springs back: it stays where the motion left it. */
    var offsetX = 0.0; private set
    var offsetY = 0.0; private set

    /** How strongly the mask is opened by sideways (signed) and lengthwise motion, 0..1. */
    private var sideways = 0f
    private var lengthwise = 0f
    var speed = 0f; private set

    /** False once everything has settled, so the overlay can stop drawing frames. */
    val isAnimating get() = speed > 0f || abs(sideways) > 0.003f || lengthwise > 0.003f

    /**
     * @param lateral acceleration towards the right of the screen, m/s²
     * @param forward acceleration in the direction the passenger faces, m/s²
     */
    fun step(dt: Float, lateral: Float, forward: Float) {
        val magnitude = hypot(lateral, forward)
        val excess = (magnitude - DEAD_ZONE).coerceAtLeast(0f)
        speed = MAX_SPEED * tanh(excess * GAIN / MAX_SPEED)
        // Inertia: turn left and the dots drift right, accelerate and they fall back, brake and they rise.
        val vx = if (speed > 0f) -lateral / magnitude * speed else 0f
        val vy = if (speed > 0f) forward / magnitude * speed else 0f
        offsetX += vx * dt
        offsetY += vy * dt

        val opening = (speed / FULL_MASK_SPEED).coerceAtMost(1f)
        val total = (abs(vx) + abs(vy)).coerceAtLeast(1e-4f)
        sideways = ease(sideways, opening * vx / total, dt)
        lengthwise = ease(lengthwise, opening * abs(vy) / total, dt)
    }

    private fun ease(from: Float, to: Float, dt: Float): Float {
        val tau = if (abs(to) > abs(from)) ATTACK else RELEASE
        return from + (to - from) * (1 - exp(-dt / tau))
    }

    /** Calls [draw] with centre and diameter (dp) of each visible dot on a [w] x [h] dp screen. */
    fun forEachDot(
        w: Float, h: Float, pattern: Pattern, larger: Boolean, more: Boolean,
        draw: (x: Float, y: Float, diameter: Float) -> Unit,
    ) {
        val columns = ((w - 2 * EDGE_MARGIN) / COLUMN_PITCH).roundToInt().coerceAtLeast(1)
        val px = (w - 2 * EDGE_MARGIN) / columns
        val py = ROW_PITCH / if (more) MORE_FACTOR else 1f
        val diameter = DIAMETER * if (larger) LARGER_FACTOR else 1f
        val y0 = h / 2 - ROW_SHIFT
        when (pattern) {
            Pattern.REGULAR ->
                lattice(w, h, px, py, offsetX, offsetY, EDGE_MARGIN, y0, diameter, -1, draw)
            // Three depths, scattered and sliding at different speeds: livelier, same overall direction.
            Pattern.DYNAMIC -> for (k in DEPTHS.indices) {
                val depth = DEPTHS[k]
                lattice(
                    w, h, px * 1.5f, py * 2f, offsetX * depth, offsetY * depth,
                    EDGE_MARGIN + k * px / 2, y0 + k * py * 2 / 3, diameter * (0.4f + 0.6f * depth), k, draw,
                )
            }
        }
    }

    private inline fun lattice(
        w: Float, h: Float, px: Float, py: Float, ox: Double, oy: Double,
        x0: Float, y0: Float, diameter: Float, layer: Int, draw: (Float, Float, Float) -> Unit,
    ) {
        val pad = diameter + if (layer >= 0) px else 0f
        for (half in 0..1) {
            val ax = x0 + half * px / 2 + ox
            val ay = y0 + half * py / 2 + oy
            for (i in ceil((-pad - ax) / px).toInt()..floor((w + pad - ax) / px).toInt()) {
                for (j in ceil((-pad - ay) / py).toInt()..floor((h + pad - ay) / py).toInt()) {
                    var x = (ax + i.toDouble() * px).toFloat()
                    var y = (ay + j.toDouble() * py).toFloat()
                    if (layer >= 0) {
                        x += scatter(i, j, layer * 4 + half * 2) * px * SCATTER
                        y += scatter(i, j, layer * 4 + half * 2 + 1) * py * SCATTER
                    }
                    val d = diameter * mask(x, w)
                    if (d > 0.6f && y > -d && y < h + d) draw(x, y, d)
                }
            }
        }
    }

    /** Stable pseudo-random value in -1..1 for a lattice cell. */
    private fun scatter(i: Int, j: Int, salt: Int): Float {
        var n = i * 374761393 + j * 668265263 + salt * 1274126177
        n = (n xor (n ushr 13)) * 1274126177
        return ((n xor (n ushr 16)) and 0xFFFF) / 32767.5f - 1f
    }

    /** Relative size (0..1) of a dot at [x]. */
    fun mask(x: Float, w: Float) = maxOf(side(x, sideways), side(w - x, -sideways))

    /** @param flow positive when the dots are entering the screen through this edge */
    private fun side(d: Float, flow: Float): Float {
        val s = abs(flow)
        val into = flow > 0
        // Measured: [fully visible until, gone at] distances from the edge.
        val inner0 = 40f + 15f * lengthwise + s * (if (into) 30f else -30f)
        val inner1 = 66f + 70f * lengthwise + s * (if (into) 79f else -4f)
        // Measured: while turning, dots grow and shrink right at the edge instead of being cut by it.
        val outer0 = -20f + s * (if (into) 16f else 14f)
        val outer1 = -6f + s * (if (into) 32f else 20f)
        return smoothstep(outer0, outer1, d) * (1 - smoothstep(inner0, inner1, d))
    }

    companion object {
        const val DIAMETER = 11.4f      // measured
        const val EDGE_MARGIN = 24f     // measured
        const val COLUMN_PITCH = 86.3f  // measured
        const val ROW_PITCH = 234.6f    // measured
        const val ROW_SHIFT = 36.5f     // measured: the middle row rests slightly above centre
        const val ATTACK = 0.09f        // measured, seconds
        const val RELEASE = 0.22f       // measured, seconds
        const val FULL_MASK_SPEED = 30f // measured, dp/s

        // Apple's video peaks at ~110 dp/s when turning and ~205 dp/s when accelerating, but does not
        // say for how many m/s². These two map ordinary driving (1-3 m/s²) onto that range.
        const val GAIN = 85f
        const val MAX_SPEED = 240f
        const val DEAD_ZONE = 0.15f

        // Apple publishes no figures for these; chosen by eye.
        const val LARGER_FACTOR = 1.5f
        const val MORE_FACTOR = 2f
        const val SCATTER = 0.3f
        val DEPTHS = floatArrayOf(1f, 0.65f, 1.4f)

        fun smoothstep(a: Float, b: Float, x: Float): Float {
            val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }
    }
}

/** Two cascaded one-pole low-pass filters: keeps turns and braking, drops road and engine buzz. */
class LowPass(cutoffHz: Float) {
    private val tau = 1f / (2 * PI.toFloat() * cutoffHz)
    private var a = 0f
    var value = 0f; private set

    fun add(x: Float, dt: Float): Float {
        val k = 1 - exp(-dt / tau)
        a += (x - a) * k
        value += (a - value) * k
        return value
    }

    fun reset() { a = 0f; value = 0f }
}
