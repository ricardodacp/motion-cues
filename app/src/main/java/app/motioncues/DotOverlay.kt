package app.motioncues

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import kotlin.math.hypot

/**
 * The full-screen, touch-through window with the dots. With an accessibility service as [context] it is
 * a trusted window: fully opaque dots, also above the status bar. Otherwise it is an ordinary
 * overlay, which Android caps at 80 % opacity so that touches still reach the app underneath.
 */
@SuppressLint("ViewConstructor")
class DotOverlay(context: Context, private val trusted: Boolean) : View(context), Choreographer.FrameCallback {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val dots = DotField()
    private val painter = DotPainter(resources.displayMetrics.density)
    private val tracker = MotionTracker(context) { wake() }
    private var lastFrame = 0L
    private var running = false
    private val location = IntArray(2)

    val summary get() = tracker.summary

    /** Hands over the numbers gathered so far and starts afresh. */
    fun takeSummary() = tracker.summary.also { tracker.summary = MotionSummary() }

    var look = Look()
        set(value) { field = value; invalidate() }

    var backdrop: Backdrop? = null
        set(value) { field = value; invalidate() }

    fun show() {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val params = LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT,
            if (trusted) LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            title = "MotionCues"
            if (!trusted && Build.VERSION.SDK_INT >= 31) {
                alpha = context.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch
            }
        }
        windows.addView(this, params)
    }

    fun hide() {
        setListening(false)
        runCatching { windows.removeViewImmediate(this) }
    }

    /** Off while the screen is off, to spare the battery. */
    fun setListening(on: Boolean) {
        if (on) tracker.start() else {
            tracker.stop()
            Choreographer.getInstance().removeFrameCallback(this)
            running = false
        }
    }

    private fun wake() {
        // Nothing to draw for readings too weak to move the dots.
        if (running || hypot(tracker.lateral, tracker.forward) <= DotField.DEAD_ZONE) return
        running = true
        lastFrame = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(nanos: Long) {
        val dt = if (lastFrame == 0L) 1 / 60f else ((nanos - lastFrame) * 1e-9f).coerceIn(0f, 0.05f)
        lastFrame = nanos
        display?.let { tracker.rotation = it.rotation }
        dots.step(dt, tracker.lateral, tracker.forward)
        tracker.summary.frame(dt, dots.speed)
        if (dots.isAnimating) {
            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        } else {
            running = false
        }
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(location)
        val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        canvas.translate(-location[0].toFloat(), -location[1].toFloat())
        painter.draw(canvas, dots, width.toFloat(), height.toFloat(), look, backdrop, dark)
    }
}
