package app.motioncues

import android.app.Application
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import android.os.Looper
import android.view.View
import android.view.WindowManager.LayoutParams
import com.google.android.gms.common.internal.safeparcel.SafeParcelableSerializer
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionEvent
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSettings
import java.time.Duration
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 35])
class ServiceTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val sensors get() = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    @Before fun setUp() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        ShadowSettings.setCanDrawOverlays(true)
        Cues.update(app) { CuesState() }
        Journal.clear()
        while (shadowOf(app).nextStartedService != null) Unit
    }

    private fun overlay(service: CuesService) =
        CuesService::class.java.getDeclaredField("overlay").apply { isAccessible = true }.get(service) as DotOverlay?

    private fun dots(view: DotOverlay) =
        DotOverlay::class.java.getDeclaredField("dots").apply { isAccessible = true }.get(view) as DotField

    @Test fun `dots window lets touches through and follows the sensors`() {
        for (type in listOf(Sensor.TYPE_GRAVITY, Sensor.TYPE_LINEAR_ACCELERATION)) shadowOf(sensors).addSensor(ShadowSensor.newInstance(type))
        Cues.update(app) { it.copy(mode = Mode.ON) }
        assertEquals(CuesService::class.java.name, shadowOf(app).nextStartedService.component!!.className)

        val controller = Robolectric.buildService(CuesService::class.java).create().startCommand(0, 1)
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(100, TimeUnit.MILLISECONDS)
        val view = overlay(controller.get())!!
        val p = view.layoutParams as LayoutParams
        assertEquals(LayoutParams.TYPE_APPLICATION_OVERLAY, p.type)
        assertTrue(p.flags and LayoutParams.FLAG_NOT_TOUCHABLE != 0 && p.flags and LayoutParams.FLAG_NOT_FOCUSABLE != 0)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, view.importantForAccessibility)

        // Lying still: weak noise must not cost any frames.
        var t = 1_000_000_000L
        repeat(30) {
            t += 20_000_000L
            send(Sensor.TYPE_GRAVITY, t, 0f, 6.94f, 6.94f)
            send(Sensor.TYPE_LINEAR_ACCELERATION, t, 0.05f, 0f, 0f)
            looper.idleFor(20, TimeUnit.MILLISECONDS)
        }
        assertEquals(0, view.summary.details().toMap()["frames"])

        // One second of a left turn, phone held at 45 degrees.
        repeat(50) {
            t += 20_000_000L
            send(Sensor.TYPE_GRAVITY, t, 0f, 6.94f, 6.94f)
            send(Sensor.TYPE_LINEAR_ACCELERATION, t, -2f, 0f, 0f)
            looper.idleFor(20, TimeUnit.MILLISECONDS)
        }
        assertTrue("moved ${dots(view).offsetX}", dots(view).offsetX > 40)
        assertEquals(0.0, dots(view).offsetY, 0.5)

        controller.get().onStartCommand(Intent("app.motioncues.MARK"), 0, 2)
        controller.destroy()
        assertFalse(view.isAttachedToWindow)

        // The log tells the whole story.
        val log = Journal.read().lines()
        val events = log.filter { it.isNotEmpty() }.map { it.split(' ')[1] }
        assertEquals(listOf("mode", "dots_on", "window", "PROBLEM_MARKED", "motion", "dots_off"), events)
        val motion = log.first { " motion " in it }
        val peak = Regex("lat_max=([0-9.]+)").find(motion)!!.groupValues[1].toFloat()
        assertEquals(motion, 2f, peak, 0.1f)
    }

    private fun send(type: Int, time: Long, vararg v: Float) {
        val event: SensorEvent = SensorEventBuilder.newBuilder().setSensor(sensors.getDefaultSensor(type)!!).setTimestamp(time).setValues(v).build()
        shadowOf(sensors).sendSensorEventToListeners(event)
    }

    private fun ride(transition: Int) {
        val result = ActivityTransitionResult(listOf(ActivityTransitionEvent(DetectedActivity.IN_VEHICLE, transition, 1L)))
        val intent = Intent()
        SafeParcelableSerializer.serializeToIntentExtra(
            result, intent, "com.google.android.location.internal.EXTRA_ACTIVITY_TRANSITION_RESULT",
        )
        assertTrue(ActivityTransitionResult.hasResult(intent))
        VehicleReceiver().onReceive(app, intent)
    }

    @Test fun `automatic starts with the ride and stops with it`() {
        shadowOf(app).grantPermissions(android.Manifest.permission.ACTIVITY_RECOGNITION)
        Cues.update(app) { it.copy(mode = Mode.AUTOMATIC) }
        assertNull(shadowOf(app).nextStartedService)
        ride(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
        assertNotNull(shadowOf(app).nextStartedService)
        ride(ActivityTransition.ACTIVITY_TRANSITION_EXIT)
        assertFalse(Cues.state.value.shouldShow)
        assertTrue(Journal.read().contains("ride what=enter")); assertTrue(Journal.read().contains("ride what=exit"))
        assertNotNull(shadowOf(app).nextStoppedService)
    }

    @Test fun `off ignores rides, and nothing starts without permission`() {
        ride(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
        assertNull(shadowOf(app).nextStartedService)
        ShadowSettings.setCanDrawOverlays(false)
        Cues.update(app) { it.copy(mode = Mode.ON) }
        assertNull(shadowOf(app).nextStartedService)
    }
}
