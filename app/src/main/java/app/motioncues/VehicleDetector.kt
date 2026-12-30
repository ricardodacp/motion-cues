package app.motioncues

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity

/** "Automatically in Vehicle": Android wakes the app when it notices a ride starting or ending. */
object VehicleDetector {
    fun isAllowed(context: Context) =
        context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun sync(context: Context) {
        val client = ActivityRecognition.getClient(context)
        if (Cues.state.value.mode == Mode.AUTOMATIC && isAllowed(context)) {
            val transitions = listOf(
                ActivityTransition.ACTIVITY_TRANSITION_ENTER, ActivityTransition.ACTIVITY_TRANSITION_EXIT,
            ).map {
                ActivityTransition.Builder().setActivityType(DetectedActivity.IN_VEHICLE).setActivityTransition(it).build()
            }
            client.requestActivityTransitionUpdates(ActivityTransitionRequest(transitions), pendingIntent(context))
                .addOnSuccessListener { Journal.add("detection", "state" to "registered") }
                .addOnFailureListener { Journal.add("error", "where" to "detection", "error" to it) }
        } else {
            runCatching { client.removeActivityTransitionUpdates(pendingIntent(context)) }
            if (Cues.state.value.inVehicle) Cues.update(context) { it.copy(inVehicle = false) }
        }
    }

    // Mutable because Google Play services writes the result into the intent.
    private fun pendingIntent(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, VehicleReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )
}

class VehicleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Cues.load(context)
        val last = ActivityTransitionResult.extractResult(intent)?.transitionEvents
            ?.lastOrNull { it.activityType == DetectedActivity.IN_VEHICLE } ?: return
        Journal.add(
            "ride", "what" to if (last.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER) "enter" else "exit",
            // How long Android took to tell the app after it had decided.
            "delivered_after_secs" to (SystemClock.elapsedRealtimeNanos() - last.elapsedRealTimeNanos) / 1_000_000_000,
            "mode" to Cues.state.value.mode, *Journal.battery(context),
        )
        Cues.update(context) { it.copy(inVehicle = last.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER) }
    }
}

/** Registrations and services do not survive a restart or an app update. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Cues.load(context)
        Journal.add("restart", "why" to intent.action!!.substringAfterLast('.'), "mode" to Cues.state.value.mode)
        Cues.update(context) {
            it.copy(inVehicle = it.inVehicle && intent.action != Intent.ACTION_BOOT_COMPLETED)
        }
        VehicleDetector.sync(context)
    }
}
