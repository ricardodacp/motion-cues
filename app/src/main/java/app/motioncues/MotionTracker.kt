package app.motioncues

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlin.math.sqrt

/** Turns the phone's sensors into "pushed sideways" and "pushed forward" as the passenger feels them. */
class MotionTracker(context: Context, private val onMotion: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val gravity = floatArrayOf(0f, 0f, 9.81f)
    private var haveGravity = false
    private val lateralFilter = LowPass(CUTOFF_HZ)
    private val forwardFilter = LowPass(CUTOFF_HZ)
    private var lastNanos = 0L
    private var turnRate = 0f
    private val rawOnly: Boolean
        get() = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) == null ||
            sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) == null

    /** Collects numbers for the log; replaced after each line is written. */
    var summary = MotionSummary()

    /** One of Surface.ROTATION_*; set by the overlay. */
    var rotation = Surface.ROTATION_0

    val lateral get() = lateralFilter.value
    val forward get() = forwardFilter.value

    fun start() {
        stop()
        val types = if (rawOnly) intArrayOf(Sensor.TYPE_ACCELEROMETER)
        else intArrayOf(Sensor.TYPE_GRAVITY, Sensor.TYPE_LINEAR_ACCELERATION)
        for (type in types + Sensor.TYPE_GYROSCOPE) {
            sensors.getDefaultSensor(type)?.let { sensors.registerListener(this, it, SAMPLE_MICROS) }
        }
    }

    fun stop() {
        sensors.unregisterListener(this)
        lateralFilter.reset(); forwardFilter.reset()
        lastNanos = 0L; turnRate = 0f; haveGravity = false
    }

    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_GRAVITY -> { e.values.copyInto(gravity, 0, 0, 3); haveGravity = true }
            Sensor.TYPE_GYROSCOPE ->
                turnRate = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
            Sensor.TYPE_LINEAR_ACCELERATION -> if (haveGravity) accept(e.values, e.timestamp)
            Sensor.TYPE_ACCELEROMETER -> {
                // No fused sensors on this phone: treat the slow part of the reading as gravity.
                val dt = if (lastNanos == 0L) 0f else (e.timestamp - lastNanos) * 1e-9f
                val k = if (!haveGravity) 1f else (dt / 4f).coerceIn(0f, 1f)
                for (n in 0..2) gravity[n] += (e.values[n] - gravity[n]) * k
                haveGravity = true
                accept(FloatArray(3) { e.values[it] - gravity[it] }, e.timestamp)
            }
        }
    }

    private fun accept(linear: FloatArray, nanos: Long) {
        val dt = if (lastNanos == 0L) 0.02f else ((nanos - lastNanos) * 1e-9f).coerceIn(0.001f, 0.1f)
        lastNanos = nanos
        val (lat, fwd) = toPassengerFrame(linear, gravity, rotation)
        // Cars turn slowly; a fast rotation is the hand moving the phone, so trust the reading less.
        val trust = 1 - DotField.smoothstep(1f, 2.5f, turnRate)
        lateralFilter.add(lat * trust, dt)
        forwardFilter.add(fwd * trust, dt)
        summary.sample(lateral, forward, dt, handling = trust < 0.5f)
        onMotion()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val CUTOFF_HZ = 1.5f
        private const val SAMPLE_MICROS = 33_000 // plenty for a 1.5 Hz filter

        /**
         * Horizontal acceleration split into (towards screen right, away from the viewer), whatever
         * the tilt: lying flat, "forward" is the top of the phone; held upright, it is into the screen.
         */
        fun toPassengerFrame(linear: FloatArray, gravity: FloatArray, rotation: Int): Pair<Float, Float> {
            val a = toScreenAxes(linear, rotation)
            val g = toScreenAxes(gravity, rotation)
            val gLen = sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2])
            if (gLen < 1f) return 0f to 0f
            val ux = g[0] / gLen; val uy = g[1] / gLen; val uz = g[2] / gLen
            // Horizontal part of the axis halfway between "up the screen" and "into the screen".
            val dot = uy - uz
            var fx = -dot * ux; var fy = 1 - dot * uy; var fz = -1 - dot * uz
            val fLen = sqrt(fx * fx + fy * fy + fz * fz)
            if (fLen < 0.2f) return 0f to 0f
            fx /= fLen; fy /= fLen; fz /= fLen
            // right = forward x up
            val rx = fy * uz - fz * uy; val ry = fz * ux - fx * uz; val rz = fx * uy - fy * ux
            return (a[0] * rx + a[1] * ry + a[2] * rz) to (a[0] * fx + a[1] * fy + a[2] * fz)
        }

        /** Sensor axes are fixed to the device; this turns them with the screen. */
        private fun toScreenAxes(v: FloatArray, rotation: Int) = when (rotation) {
            Surface.ROTATION_90 -> floatArrayOf(-v[1], v[0], v[2])
            Surface.ROTATION_180 -> floatArrayOf(-v[0], -v[1], v[2])
            Surface.ROTATION_270 -> floatArrayOf(v[1], -v[0], v[2])
            else -> v
        }
    }
}
