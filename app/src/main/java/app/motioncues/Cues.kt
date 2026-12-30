package app.motioncues

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Mode { ON, OFF, AUTOMATIC }

data class Look(
    val pattern: Pattern = Pattern.REGULAR,
    val tint: Tint = Tint.GRAYSCALE,
    val larger: Boolean = false,
    val more: Boolean = false,
)

data class CuesState(
    val mode: Mode = Mode.OFF,
    val look: Look = Look(),
    val inVehicle: Boolean = false,
    /** True while the appearance screen is open: the dots show so changes can be seen live. */
    val preview: Boolean = false,
) {
    val shouldShow get() = preview || mode == Mode.ON || (mode == Mode.AUTOMATIC && inVehicle)
}

/** The app's single source of truth, saved in SharedPreferences. */
object Cues {
    private val _state = MutableStateFlow(CuesState())
    val state: StateFlow<CuesState> = _state.asStateFlow()
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(context)
        _state.value = CuesState(
            mode = p.enum("mode", Mode.OFF),
            look = Look(
                p.enum("pattern", Pattern.REGULAR), p.enum("tint", Tint.GRAYSCALE),
                p.getBoolean("larger", false), p.getBoolean("more", false),
            ),
            inVehicle = p.getBoolean("inVehicle", false),
        )
    }

    /** Changes the state, saves it, and starts or stops the overlay to match. */
    fun update(context: Context, change: (CuesState) -> CuesState) {
        load(context)
        val old = _state.value
        val new = change(old)
        _state.value = new
        prefs(context).edit()
            .putString("mode", new.mode.name)
            .putString("pattern", new.look.pattern.name)
            .putString("tint", new.look.tint.name)
            .putBoolean("larger", new.look.larger)
            .putBoolean("more", new.look.more)
            .putBoolean("inVehicle", new.inVehicle)
            .apply()
        if (old.mode != new.mode) Journal.add("mode", "to" to new.mode, "can_draw" to canDraw(context), "can_detect" to VehicleDetector.isAllowed(context))
        if (old.look != new.look) Journal.add(
            "look", "pattern" to new.look.pattern, "tint" to new.look.tint, "larger" to new.look.larger, "more" to new.look.more,
        )
        if (old.mode != new.mode) VehicleDetector.sync(context)
        sync(context)
    }

    fun sync(context: Context) {
        load(context)
        val show = _state.value.shouldShow && canDraw(context)
        runCatching { if (show) CuesService.start(context) else CuesService.stop(context) }
            .onFailure { Journal.add("error", "where" to "switch_overlay", "wanted" to show, "error" to it) }
    }

    fun canDraw(context: Context) = Settings.canDrawOverlays(context)

    private fun prefs(context: Context) = context.getSharedPreferences("cues", Context.MODE_PRIVATE)

    private inline fun <reified T : Enum<T>> android.content.SharedPreferences.enum(key: String, default: T): T =
        enumValues<T>().firstOrNull { it.name == getString(key, null) } ?: default
}
