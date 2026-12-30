package app.motioncues

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri

/** Bumped whenever the app comes back to the front, because permissions may have changed meanwhile. */
private val resumes = mutableIntStateOf(0)

abstract class CuesActivity : ComponentActivity() {
    private val permissions = registerForActivityResult(RequestMultiplePermissions()) {
        VehicleDetector.sync(this)
        Cues.sync(this)
        resumes.intValue++
        if (askOverlayNext && !Cues.canDraw(this)) openOverlaySettings()
        askOverlayNext = false
    }
    private var askOverlayNext = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Cues.load(this)
    }

    /** Switches mode and asks, one step at a time, only for what that mode needs. True if nothing was missing. */
    fun select(mode: Mode): Boolean {
        Cues.update(this) { it.copy(mode = mode) }
        if (mode == Mode.OFF) return true
        val needsOverlay = !Cues.canDraw(this)
        if (requestPermissions(vehicle = mode == Mode.AUTOMATIC)) {
            askOverlayNext = needsOverlay
            return false
        }
        if (needsOverlay) openOverlaySettings()
        return !needsOverlay
    }

    /** Returns whether there was anything to ask. */
    fun requestPermissions(vehicle: Boolean): Boolean {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (vehicle) add(Manifest.permission.ACTIVITY_RECOGNITION)
        }.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (wanted.isEmpty()) return false
        permissions.launch(wanted.toTypedArray())
        return true
    }

    fun openOverlaySettings() = startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:$packageName".toUri()))
}

class MainActivity : CuesActivity() {
    private var customizing by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        customizing = savedInstanceState?.getBoolean("customizing") ?: false
        setContent {
            BackHandler(customizing) { showCustomize(false) }
            if (customizing) CustomizeScreen { showCustomize(false) } else MainScreen(this) { showCustomize(true) }
        }
    }

    private fun showCustomize(show: Boolean) {
        customizing = show
        Cues.update(this) { it.copy(preview = show) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("customizing", customizing)
    }

    override fun onResume() {
        super.onResume()
        resumes.intValue++
        VehicleDetector.sync(this)
        Cues.update(this) { it.copy(preview = customizing) }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) Cues.update(this) { it.copy(preview = false) }
    }
}

@Composable
private fun Page(title: Int, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    val c = palette()
    Column(Modifier.fillMaxSize().background(c.page).safeDrawingPadding()) {
        Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(title), Modifier.semantics { heading() },
                color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            )
            if (onBack != null) {
                val back = stringResource(R.string.back)
                Box(
                    Modifier.align(Alignment.CenterStart).padding(start = 16.dp).size(48.dp).clip(CircleShape).background(c.card)
                        .clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.padding(end = 3.dp).size(9.dp, 17.dp)) {
                        val p = Path().apply { moveTo(size.width, 0f); lineTo(0f, size.height / 2); lineTo(size.width, size.height) }
                        drawPath(p, c.text, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 640.dp), content = content)
        }
    }
}

@Composable
fun MainScreen(activity: CuesActivity?, onCustomize: () -> Unit) {
    val context = LocalContext.current
    val state by Cues.state.collectAsState()
    val contrast by ContrastService.instance.collectAsState()
    val resumed = resumes.intValue
    val canDraw = remember(resumed) { Cues.canDraw(context) }
    val canDetect = remember(resumed) { VehicleDetector.isAllowed(context) }
    val allow = stringResource(R.string.allow); val allowed = stringResource(R.string.allowed)

    Page(R.string.app_name, onBack = null) {
        Demo(state.look, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(250.dp))
        Spacer(Modifier.height(24.dp))
        Group(footer = R.string.mode_footer) {
            listOf(Mode.ON, Mode.OFF, Mode.AUTOMATIC).forEachIndexed { n, mode ->
                if (n > 0) Divider()
                ChoiceRow(mode.label, state.mode == mode) { activity?.select(mode) }
            }
        }
        Group(footer = R.string.customize_footer) { LinkRow(R.string.customize, onClick = onCustomize) }
        Group(R.string.setup, R.string.overlay_footer) {
            LinkRow(R.string.overlay_title, if (canDraw) allowed else allow, canDraw) { activity?.openOverlaySettings() }
        }
        Group(footer = R.string.activity_footer) {
            LinkRow(R.string.activity_title, if (canDetect) allowed else allow, canDetect) {
                if (!canDetect) activity?.requestPermissions(vehicle = true)
            }
        }
        Group(footer = R.string.contrast_footer) {
            LinkRow(R.string.contrast_title, stringResource(if (contrast != null) R.string.on else R.string.off), contrast != null) {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        Group(R.string.log, R.string.log_footer) {
            LinkRow(R.string.mark, arrow = false) { CuesService.markProblem(context) }
            Divider()
            LinkRow(R.string.log_share) { context.startActivity(Journal.share(context)) }
            Divider()
            LinkRow(R.string.log_clear, arrow = false) {
                Journal.clear()
                Toast.makeText(context, R.string.log_cleared, Toast.LENGTH_SHORT).show()
            }
        }
        Text(
            stringResource(R.string.passengers_only), Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, bottom = 28.dp),
            color = palette().quiet, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun CustomizeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val look = Cues.state.collectAsState().value.look
    val contrast by ContrastService.instance.collectAsState()
    fun change(new: Look) = Cues.update(context) { it.copy(look = new) }

    Page(R.string.customize, onBack) {
        Group(R.string.pattern, R.string.pattern_footer) {
            ChoiceRow(R.string.regular, look.pattern == Pattern.REGULAR) { change(look.copy(pattern = Pattern.REGULAR)) }
            Divider()
            ChoiceRow(R.string.dynamic, look.pattern == Pattern.DYNAMIC) { change(look.copy(pattern = Pattern.DYNAMIC)) }
        }
        Group(R.string.color, if (contrast != null) R.string.color_footer_adaptive else R.string.color_footer_basic) {
            TintPicker(look.tint) { change(look.copy(tint = it)) }
        }
        Group(R.string.visibility, R.string.visibility_footer) {
            SwitchRow(R.string.larger, look.larger) { change(look.copy(larger = it)) }
            Divider()
            SwitchRow(R.string.more, look.more) { change(look.copy(more = it)) }
        }
    }
}

/** The small panel opened from the Quick Settings tile. */
class ModeDialogActivity : CuesActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val c = palette()
            val state by Cues.state.collectAsState()
            Box(
                Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { finish() },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.padding(32.dp).widthIn(max = 360.dp).clip(RoundedCornerShape(30.dp)).background(c.card)
                        .clickable(interactionSource = null, indication = null) {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.app_name), Modifier.padding(20.dp).semantics { heading() },
                        color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    )
                    listOf(Mode.ON, Mode.AUTOMATIC, Mode.OFF).forEach { mode ->
                        Divider()
                        ChoiceRow(mode.label, state.mode == mode) {
                            if (select(mode)) finish()
                        }
                    }
                }
            }
        }
    }
}
