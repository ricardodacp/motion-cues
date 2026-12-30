package app.motioncues

import android.graphics.Color
import android.view.Surface
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EngineTest {
    private val w = 393f; private val h = 852f   // iPhone 15 Pro, as in Apple's video

    private fun DotField.run(seconds: Float, lateral: Float = 0f, forward: Float = 0f) =
        repeat((seconds * 60).toInt()) { step(1 / 60f, lateral, forward) }

    private fun DotField.dots(look: Look = Look()) = buildList {
        forEachDot(w, h, look.pattern, look.larger, look.more) { x, y, d -> add(Triple(x, y, d)) }
    }

    @Test fun `at rest shows three dots down each edge, where Apple puts them`() {
        val dots = DotField().dots().sortedWith(compareBy({ it.second }, { it.first }))
        assertEquals(8, dots.size) // the fourth row sits right at the bottom, see below
        val expectedY = listOf(155f, 389.5f, 624f)
        for ((row, y) in expectedY.withIndex()) {
            assertEquals(24f, dots[row * 2].first, 1f); assertEquals(369f, dots[row * 2 + 1].first, 1f)
            assertEquals(y, dots[row * 2].second, 1f)
            assertEquals(11.4f, dots[row * 2].third, 0.1f)
        }
    }

    @Test fun `dots follow inertia`() {
        assertTrue(DotField().apply { run(1f, lateral = -2f) }.offsetX > 50)   // left turn: to the right
        assertTrue(DotField().apply { run(1f, lateral = 2f) }.offsetX < -50)   // right turn: to the left
        assertTrue(DotField().apply { run(1f, forward = 2f) }.offsetY > 50)    // accelerating: down
        assertTrue(DotField().apply { run(1f, forward = -2f) }.offsetY < -50)  // braking: up
    }

    @Test fun `mask matches the sizes measured in the video`() {
        val rest = DotField()
        assertEquals(1f, rest.mask(24f, w), 0.02f); assertEquals(0f, rest.mask(67f, w), 0.02f)
        val accelerating = DotField().apply { run(1f, forward = 2f) }
        assertEquals(1f, accelerating.mask(24f, w), 0.05f)
        assertEquals(0.94f, accelerating.mask(67f, w), 0.05f)
        assertEquals(0.24f, accelerating.mask(110f, w), 0.06f)
        val left = DotField().apply { run(1f, lateral = -2f) }
        assertEquals(0.64f, left.mask(96f, w), 0.12f)       // wide band where dots enter
        assertEquals(0.17f, left.mask(127f, w), 0.1f)
        assertTrue(left.mask(w - 50f, w) < 0.35f)           // narrow band where they leave
    }

    @Test fun `settles and stops drawing, without sliding back`() {
        val f = DotField().apply { run(1f, lateral = -2f) }
        val x = f.offsetX
        f.run(3f)
        assertFalse(f.isAnimating); assertEquals(x, f.offsetX, 0.001)
        f.run(1f, lateral = 0.1f)  // sensor noise
        assertFalse(f.isAnimating)
    }

    @Test fun `larger and more`() {
        val base = DotField().dots()
        assertTrue(DotField().dots(Look(larger = true)).maxOf { it.third } > base.maxOf { it.third } * 1.4f)
        assertTrue(DotField().dots(Look(more = true)).size >= base.size * 1.7)
    }

    @Test fun `dynamic keeps the direction but not the order`() {
        val f = DotField().apply { run(1f, forward = 2f) }
        assertTrue(f.dots(Look(pattern = Pattern.DYNAMIC)).map { it.third }.distinct().size > 6)
        // never empties an edge
        repeat(40) {
            f.run(0.2f, forward = 2f)
            val d = f.dots(Look(pattern = Pattern.DYNAMIC))
            assertTrue(d.any { it.first < 130 && it.third > 4 }); assertTrue(d.any { it.first > w - 130 && it.third > 4 })
        }
    }

    @Test fun `passenger frame works at any tilt`() {
        for (deg in 0..90 step 15) {
            val t = Math.toRadians(deg.toDouble())
            val up = floatArrayOf(0f, (9.81 * sin(t)).toFloat(), (9.81 * cos(t)).toFloat())
            val ahead = floatArrayOf(0f, (2 * cos(t)).toFloat(), (-2 * sin(t)).toFloat())
            val (lat, fwd) = MotionTracker.toPassengerFrame(ahead, up, Surface.ROTATION_0)
            assertEquals("tilt $deg", 0f, lat, 0.01f); assertEquals("tilt $deg", 2f, fwd, 0.01f)
            assertEquals(1f, MotionTracker.toPassengerFrame(floatArrayOf(1f, 0f, 0f), up, Surface.ROTATION_0).first, 0.01f)
            // bumps in the road are ignored
            val (bl, bf) = MotionTracker.toPassengerFrame(FloatArray(3) { up[it] / 3 }, up, Surface.ROTATION_0)
            assertEquals(0f, bl, 0.01f); assertEquals(0f, bf, 0.01f)
        }
    }

    @Test fun `landscape turns with the screen`() {
        // Held upright, top of the phone to the left: the device's +x axis points up, screen right is -y.
        val r = MotionTracker.toPassengerFrame(floatArrayOf(0f, -1f, 0f), floatArrayOf(9.81f, 0f, 0f), Surface.ROTATION_90)
        assertEquals(1f, r.first, 0.01f)
        val l = MotionTracker.toPassengerFrame(floatArrayOf(0f, 1f, 0f), floatArrayOf(-9.81f, 0f, 0f), Surface.ROTATION_270)
        assertEquals(1f, l.first, 0.01f)
    }

    @Test fun `grayscale inverts like Apple's`() {
        for ((behind, dot) in listOf(241 to 10, 210 to 43, 253 to 0, 178 to 74)) {
            assertEquals(dot.toFloat(), Color.red(Tint.GRAYSCALE.over(behind)).toFloat(), 10f)
        }
        for (g in 0..255) assertTrue(abs(Color.red(Tint.GRAYSCALE.over(g)) - g) >= 90)
    }

    @Test fun `every colour stands out on every gray`() {
        for (t in Tint.entries.drop(1)) for (g in 0..255 step 5) {
            val a = Tint.luminance(t.over(g)); val b = Tint.luminance(Color.rgb(g, g, g))
            assertTrue("$t on $g", (maxOf(a, b) + .05f) / (minOf(a, b) + .05f) >= 2f)
        }
    }

    @Test fun `every colour stands out in the illustration`() {
        val behind = Tint.luminance(DemoBackground.toArgb())
        for (t in Tint.entries) assertTrue("$t", (Tint.luminance(t.dark) + .05f) / (behind + .05f) >= 3f)
    }

    @Test fun `backdrop ignores text and old dots`() {
        val g = ByteArray(100 * 100) { 240.toByte() }
        for (y in 45..55) for (x in 30..48) g[y * 100 + x] = 0  // a dot caught in the picture
        assertEquals(240, Backdrop(g, 100, 100, 4f).around(200f, 200f, 60f))
    }
}
