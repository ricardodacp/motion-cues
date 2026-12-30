package app.motioncues

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Keeps the dots on screen while they are wanted. Exists only while the dots are showing. */
class CuesService : Service() {
    private val scope = MainScope()
    private var overlay: DotOverlay? = null
    private var cpuAtLastLine = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val on = intent.action == Intent.ACTION_SCREEN_ON
            overlay?.setListening(on)
            if (!on) logSummary()
            Journal.add("screen", "on" to on)
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, notification(), type) else startForeground(1, notification())
        Cues.load(this)
        cpuAtLastLine = Process.getElapsedCpuTime()
        Cues.state.value.let {
            Journal.add("dots_on", "mode" to it.mode, "in_vehicle" to it.inVehicle, "preview" to it.preview, *Journal.battery(this))
        }

        registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) })

        // Move to the trusted window as soon as the accessibility service is available, and back if it goes.
        scope.launch {
            ContrastService.instance.collectLatest { contrast ->
                logSummary() // the numbers belong to the window about to go
                overlay?.hide()
                val view = DotOverlay(contrast ?: this@CuesService, trusted = contrast != null)
                overlay = view
                view.look = Cues.state.value.look
                val shown = runCatching { view.show() }
                Journal.add("window", "trusted" to (contrast != null), "error" to (shown.exceptionOrNull() ?: "none"))
                if (shown.isFailure) {
                    // Permission was withdrawn between the check and now.
                    if (contrast == null) stopSelf()
                    return@collectLatest
                }
                val power = getSystemService(PowerManager::class.java)
                view.setListening(power.isInteractive)
                var pause = CAPTURE_EVERY_MS
                while (contrast != null) {
                    if (power.isInteractive) contrast.capture(failed = { view.summary.capturesFailed++ }) {
                        view.summary.capturesOk++
                        // Look less often, and draw nothing, while the screen stays the same.
                        pause = if (it.sameAs(view.backdrop)) CAPTURE_IDLE_MS else CAPTURE_EVERY_MS
                        if (pause == CAPTURE_EVERY_MS) view.backdrop = it
                    }
                    delay(pause)
                }
            }
        }
        scope.launch { Cues.state.collectLatest { overlay?.look = it.look } }
        scope.launch { while (true) { delay(SUMMARY_EVERY_MS); logSummary() } }
    }

    /** One line a minute while the dots are up and the screen is on. */
    private fun logSummary() {
        val summary = overlay?.takeSummary() ?: return
        val cpu = Process.getElapsedCpuTime()
        if (!summary.isEmpty) Journal.add("motion", *summary.details(), "cpu_ms" to cpu - cpuAtLastLine, *Journal.battery(this))
        cpuAtLastLine = cpu
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_MARK) markProblem(this)
        else if (intent?.action == ACTION_TURN_OFF) Cues.update(this) { it.copy(mode = Mode.OFF, preview = false) }
        else if (!Cues.state.value.shouldShow) stopSelf()
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        logSummary()
        Journal.add("dots_off", *Journal.battery(this))
        overlay?.hide()
        unregisterReceiver(screenReceiver)
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("cues", getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) },
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val off = PendingIntent.getService(
            this, 1, Intent(this, CuesService::class.java).setAction(ACTION_TURN_OFF), PendingIntent.FLAG_IMMUTABLE,
        )
        val mark = PendingIntent.getService(
            this, 3, Intent(this, CuesService::class.java).setAction(ACTION_MARK), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, "cues")
            .setSmallIcon(R.drawable.ic_cues)
            .setContentTitle(getString(R.string.notification_title))
            .setContentIntent(open)
            .addAction(0, getString(R.string.turn_off), off)
            .addAction(0, getString(R.string.mark), mark)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val ACTION_TURN_OFF = "app.motioncues.TURN_OFF"
        private const val ACTION_MARK = "app.motioncues.MARK"
        private const val SUMMARY_EVERY_MS = 60_000L
        private const val CAPTURE_EVERY_MS = 500L
        private const val CAPTURE_IDLE_MS = 1000L

        /** Leaves a timestamp in the log to look around later. */
        fun markProblem(context: Context) {
            Cues.load(context)
            Cues.state.value.let {
                Journal.add("PROBLEM_MARKED", "mode" to it.mode, "in_vehicle" to it.inVehicle, *Journal.battery(context))
            }
            Toast.makeText(context, R.string.marked, Toast.LENGTH_SHORT).show()
        }

        fun start(context: Context) { context.startForegroundService(Intent(context, CuesService::class.java)) }
        fun stop(context: Context) { context.stopService(Intent(context, CuesService::class.java)) }
    }
}
