package app.motioncues

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit

/** Draws the real screens and dots to build/renders, to look at without a phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w393dp-h852dp-xhdpi")
class RenderTest {
    private fun save(name: String, w: Int, h: Int, draw: (Canvas) -> Unit) {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        File("build/renders").mkdirs()
        File("build/renders/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // The demo animates forever; without this the test looper would never run out of frames to wait for.
    @Before fun pauseFrames() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    }

    private fun <T : ComponentActivity> screen(name: String, type: Class<T>, after: (T) -> Unit = {}) {
        val activity = Robolectric.buildActivity(type).setup().get()
        after(activity)
        shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS)
        val root: View = activity.window.decorView
        assertTrue(root.width > 0)
        save(name, root.width, root.height) { root.draw(it) }
    }

    private fun openCustomize(a: MainActivity) =
        MainActivity::class.java.getDeclaredMethod("showCustomize", Boolean::class.java).apply { isAccessible = true }.invoke(a, true)

    @Test fun main() = screen("main", MainActivity::class.java)
    @Test @Config(qualifiers = "+night") fun mainDark() = screen("main-dark", MainActivity::class.java)
    @Test @Config(qualifiers = "+pt-rPT") fun mainPortuguese() = screen("main-pt", MainActivity::class.java)
    @Test fun mainBlue() = screen("main-blue", MainActivity::class.java) { a ->
        Cues.update(a) { it.copy(look = Look(tint = Tint.BLUE, larger = true)) }
    }
    @Test fun customize() = screen("customize", MainActivity::class.java) { openCustomize(it as MainActivity) }
    @Test @Config(qualifiers = "+night") fun customizeDark() = screen("customize-dark", MainActivity::class.java) { openCustomize(it as MainActivity) }
    @Test fun dialog() = screen("dialog", ModeDialogActivity::class.java)

    @Test fun dots() {
        val painter = DotPainter(2f)
        val white = Backdrop(ByteArray(200 * 430) { 241.toByte() }, 200, 430, 4f)
        val moves = mapOf("rest" to (0f to 0f), "left" to (-1.6f to 0f), "right" to (1.6f to 0f), "accelerate" to (0f to 2.2f), "brake" to (0f to -2.2f))
        val looks = mapOf(
            "regular" to Look(), "dynamic" to Look(pattern = Pattern.DYNAMIC),
            "larger" to Look(larger = true, tint = Tint.PURPLE), "more" to Look(more = true, tint = Tint.BLUE),
            "all" to Look(Pattern.DYNAMIC, Tint.ORANGE, larger = true, more = true),
        )
        for ((lookName, look) in looks) for ((move, a) in moves) {
            val field = DotField()
            repeat(50) { field.step(1 / 60f, a.first, a.second) }
            save("dots-$lookName-$move", 786, 1704) {
                it.drawColor(0xFFF1F1F1.toInt())
                painter.draw(it, field, 786f, 1704f, look, white, false)
            }
        }
    }
}
