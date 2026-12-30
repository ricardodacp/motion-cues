package app.motioncues

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * A plain-text diary of what the app did, to check weeks later that it behaved. One line per event:
 * `time event key=value ...`. It stays on the phone until the user shares it, and holds no places,
 * screen contents or names of other apps. Two files of [MAX_BYTES] at most; the oldest half is dropped.
 */
object Journal {
    private const val MAX_BYTES = 1_000_000L
    private var folder: File? = null
    private val time = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    fun open(context: Context) {
        // Also readable over USB: /sdcard/Android/data/app.motioncues/files/log
        folder = File(context.getExternalFilesDir(null) ?: context.filesDir, "log")
    }

    @Synchronized
    fun add(event: String, vararg details: Pair<String, Any?>) {
        val dir = folder ?: return
        val now = Instant.now().truncatedTo(ChronoUnit.SECONDS).atZone(ZoneId.systemDefault())
        val line = buildString {
            append(time.format(now)).append(' ').append(event)
            for ((key, value) in details) append(' ').append(key).append('=').append(show(value))
            append('\n')
        }
        // A full disk must never take the dots down.
        runCatching {
            dir.mkdirs()
            val current = File(dir, "current.txt")
            if (current.length() > MAX_BYTES) {
                val previous = File(dir, "previous.txt")
                previous.delete()
                current.renameTo(previous)
            }
            current.appendText(line)
        }.onFailure { Log.w("MotionCues", "Could not write the log", it) }
    }

    private fun show(value: Any?) = when (value) {
        is Float -> String.format(Locale.ROOT, "%.2f", value)
        is Throwable -> "\"" + value.toString().replace('\n', ' ') + "\""
        is String -> if (value.any { it.isWhitespace() }) "\"" + value.replace('\n', ' ') + "\"" else value
        else -> value.toString()
    }

    @Synchronized
    fun read() = listOf("previous.txt", "current.txt").joinToString("") { name ->
        folder?.let { File(it, name) }?.takeIf { it.exists() }?.readText().orEmpty()
    }

    @Synchronized
    fun clear() { folder?.listFiles()?.forEach { it.delete() } }

    /** An intent that hands the whole log to an app the user picks. */
    fun share(context: Context): Intent {
        val file = File(File(context.cacheDir, "share").apply { mkdirs() }, "motion-cues-log.txt")
        file.writeText(read())
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        return Intent.createChooser(send, null)
    }

    /** Battery state, added to the lines where it helps to compare before and after a ride. */
    fun battery(context: Context): Array<Pair<String, Any?>> {
        val battery = context.getSystemService(BatteryManager::class.java)
        return arrayOf(
            "battery" to battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY),
            "charging" to battery.isCharging,
        )
    }
}

/**
 * What the sensors and dots did over about a minute, squeezed into one line. Enough to tell whether the
 * dots reacted too much, too little or not at all, without storing the ride itself.
 */
class MotionSummary {
    private var samples = 0; private var seconds = 0f
    private var lateralMax = 0f; private var forwardMax = 0f; private var squares = 0.0
    private val bands = IntArray(EDGES.size + 1)
    private var frames = 0; private var moving = 0f; private var atLimit = 0f
    private var handled = 0
    var capturesOk = 0; var capturesFailed = 0

    val isEmpty get() = samples == 0

    /** [handling] is true when the phone itself was being turned, so the reading was held back. */
    fun sample(lateral: Float, forward: Float, dt: Float, handling: Boolean) {
        samples++; seconds += dt
        lateralMax = maxOf(lateralMax, abs(lateral)); forwardMax = maxOf(forwardMax, abs(forward))
        val size = hypot(lateral, forward)
        squares += size * size
        bands[EDGES.count { size >= it }]++
        if (handling) handled++
    }

    fun frame(dt: Float, speed: Float) {
        frames++
        if (speed > 0f) moving += dt
        if (speed > DotField.MAX_SPEED * 0.9f) atLimit += dt
    }

    fun details(): Array<Pair<String, Any?>> {
        val n = samples.coerceAtLeast(1)
        return arrayOf(
            "secs" to seconds, "hz" to if (seconds > 0) samples / seconds else 0f,
            "lat_max" to lateralMax, "fwd_max" to forwardMax, "rms" to sqrt(squares / n).toFloat(),
            // Share of time (%) with acceleration below 0.15, 0.5, 1, 2, 3 and above 3 m/s².
            "bands" to bands.joinToString("/") { (it * 100f / n).toInt().toString() },
            "handling_pct" to handled * 100 / n,
            "frames" to frames, "moving_secs" to moving, "limit_secs" to atLimit,
            "shots" to capturesOk, "shots_failed" to capturesFailed,
        )
    }

    private companion object { val EDGES = floatArrayOf(DotField.DEAD_ZONE, 0.5f, 1f, 2f, 3f) }
}

class CuesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Journal.open(this)
        val version = packageManager.getPackageInfo(packageName, 0)
        Journal.add(
            "process_start", "version" to version.versionName, "code" to version.longVersionCode,
            "model" to Build.MODEL, "android" to Build.VERSION.SDK_INT,
        )
        logPastExits()
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            Journal.add("crash", "thread" to thread.name, "error" to error, "at" to error.stackTrace.take(6).joinToString(" < "))
            system?.uncaughtException(thread, error)
        }
    }

    /** Android remembers why it ended the app: the only way to know about being killed. */
    private fun logPastExits() {
        val prefs = getSharedPreferences("journal", MODE_PRIVATE)
        val seen = prefs.getLong("exits", 0)
        val exits = runCatching {
            getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 20)
        }.getOrDefault(emptyList()).filter { it.timestamp > seen }.sortedBy { it.timestamp }
        for (e in exits) Journal.add(
            "previous_exit", "when" to Instant.ofEpochMilli(e.timestamp).truncatedTo(ChronoUnit.SECONDS),
            "reason" to e.reason, "importance" to e.importance, "what" to (e.description ?: "-"),
        )
        exits.lastOrNull()?.let { prefs.edit().putLong("exits", it.timestamp).apply() }
    }
}
