package app.motioncues

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Picture
import android.graphics.Rect
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.Executors

/**
 * Optional. Lets each dot adapt to what is behind it, which no ordinary Android app can see.
 * It asks for no window content and no events; the picture is reduced to a small grayscale map in
 * memory and never stored or sent anywhere (the app has no internet permission).
 */
class ContrastService : AccessibilityService() {
    private val worker = Executors.newSingleThreadExecutor()

    override fun onServiceConnected() {
        instance.value = this
        Journal.add("contrast", "state" to "connected")
        Cues.sync(this)
    }

    override fun onDestroy() {
        if (instance.value === this) instance.value = null
        worker.shutdown()
        Journal.add("contrast", "state" to "disconnected")
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    /** Delivers a fresh backdrop on the main thread, or nothing if the screen cannot be read now. */
    fun capture(failed: () -> Unit, deliver: (Backdrop) -> Unit) {
        if (worker.isShutdown) return
        takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val backdrop = result.hardwareBuffer.use { buffer ->
                    val hardware = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return
                    shrink(hardware).also { hardware.recycle() }
                }
                mainExecutor.execute { deliver(backdrop) }
            }

            override fun onFailure(errorCode: Int) = mainExecutor.execute(failed)
        })
    }

    /** The GPU does the scaling, so only a tiny picture has to be read back: this runs twice a second. */
    private fun shrink(full: Bitmap): Backdrop {
        val w = full.width / SCALE; val h = full.height / SCALE
        val picture = Picture()
        picture.beginRecording(w, h).drawBitmap(full, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        picture.endRecording()
        val scaled = Bitmap.createBitmap(picture, w, h, Bitmap.Config.HARDWARE)
        val small = scaled.copy(Bitmap.Config.ARGB_8888, false)
        scaled.recycle()
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        small.recycle()
        val gray = ByteArray(pixels.size) {
            val c = pixels[it]
            ((Color.red(c) * 54 + Color.green(c) * 183 + Color.blue(c) * 19) shr 8).toByte()
        }
        return Backdrop(gray, w, h, full.width / w.toFloat())
    }

    companion object {
        private const val SCALE = 8
        val instance = MutableStateFlow<ContrastService?>(null)
    }
}
