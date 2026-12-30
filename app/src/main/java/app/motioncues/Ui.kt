package app.motioncues

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The iOS Settings look: grouped cards on a plain background. */
class Palette(dark: Boolean) {
    val page = if (dark) Color.Black else Color(0xFFF2F2F7)
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val text = if (dark) Color.White else Color.Black
    val quiet = if (dark) Color(0xFF98989F) else Color(0xFF6C6C70)
    val line = if (dark) Color(0xFF38383A) else Color(0xFFD1D1D6)
    val accent = if (dark) Color(0xFF0091FF) else Color(0xFF0077E6)
    val switchOff = if (dark) Color(0xFF39393D) else Color(0xFFE1E1E6)
    val switchOn = if (dark) Color(0xFF30D158) else Color(0xFF34C759)
}

@Composable fun palette() = isSystemInDarkTheme().let { remember(it) { Palette(it) } }

val Mode.label get() = when (this) { Mode.ON -> R.string.on; Mode.OFF -> R.string.off; Mode.AUTOMATIC -> R.string.automatic }
val Tint.label get() = when (this) {
    Tint.GRAYSCALE -> R.string.grayscale; Tint.RED -> R.string.red; Tint.ORANGE -> R.string.orange
    Tint.YELLOW -> R.string.yellow; Tint.GREEN -> R.string.green; Tint.BLUE -> R.string.blue; Tint.PURPLE -> R.string.purple
}

@Composable
fun Group(title: Int? = null, footer: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = palette()
    Column(Modifier.padding(horizontal = 16.dp)) {
        if (title != null) Text(
            stringResource(title), Modifier.padding(start = 16.dp, bottom = 8.dp).semantics { heading() },
            color = c.quiet, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
        )
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.card), content = content)
        if (footer != null) Text(
            stringResource(footer), Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            color = c.quiet, fontSize = 13.sp, lineHeight = 17.sp,
        )
        Spacer(Modifier.height(28.dp))
    }
}

@Composable fun Divider() = Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(0.7.dp).background(palette().line))

@Composable
private fun RowBase(modifier: Modifier, label: String, trailing: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp), color = palette().text, fontSize = 17.sp)
        trailing()
    }
}

@Composable
fun ChoiceRow(label: Int, selected: Boolean, onClick: () -> Unit) {
    val c = palette()
    RowBase(Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick), stringResource(label)) {
        if (selected) Tick(c.accent, 17.dp)
    }
}

@Composable
fun SwitchRow(label: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    val c = palette()
    RowBase(Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange), stringResource(label)) {
        val x by animateDpAsState(if (on) 24.dp else 2.dp, label = "knob")
        Box(Modifier.size(62.dp, 28.dp).clip(CircleShape).background(if (on) c.switchOn else c.switchOff)) {
            Box(Modifier.offset(x, 2.dp).size(36.dp, 24.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
fun LinkRow(label: Int, value: String? = null, done: Boolean = false, arrow: Boolean = true, onClick: () -> Unit) {
    val c = palette()
    RowBase(Modifier.clickable(role = Role.Button, onClick = onClick), stringResource(label)) {
        if (value != null) Text(value, color = if (done) c.quiet else c.accent, fontSize = 17.sp)
        if (arrow) Canvas(Modifier.padding(start = 10.dp).size(7.dp, 13.dp)) {
            val p = Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height / 2); lineTo(0f, size.height) }
            drawPath(p, c.quiet, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun Tick(color: Color, size: androidx.compose.ui.unit.Dp) = Canvas(Modifier.size(size)) {
    val p = Path().apply {
        moveTo(this@Canvas.size.width * .12f, this@Canvas.size.height * .55f)
        lineTo(this@Canvas.size.width * .38f, this@Canvas.size.height * .85f)
        lineTo(this@Canvas.size.width * .88f, this@Canvas.size.height * .12f)
    }
    drawPath(p, color, style = Stroke(this.size.width * .13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
fun TintPicker(selected: Tint, onSelect: (Tint) -> Unit) {
    val dark = isSystemInDarkTheme(); val c = palette()
    Column(Modifier.padding(horizontal = 12.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) {
            for (tint in Tint.entries) {
                val name = stringResource(tint.label)
                Box(
                    Modifier.weight(1f).aspectRatio(1f).padding(3.5.dp).clip(CircleShape)
                        .background(Color(if (dark) tint.dark else tint.light))
                        .selectable(tint == selected, role = Role.RadioButton) { onSelect(tint) }
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) {
                    if (tint == selected) Tick(if (tint == Tint.GRAYSCALE && dark) Color.Black else Color.White, 20.dp)
                }
            }
        }
        Text(stringResource(selected.label), Modifier.padding(top = 10.dp), color = c.quiet, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** What the dots do in each manoeuvre, played in the same order as Apple's own demonstration. */
private enum class Manoeuvre(val label: Int, val lateral: Float, val forward: Float) {
    LEFT(R.string.left_turn, -1.6f, 0f), RIGHT(R.string.right_turn, 1.6f, 0f),
    ACCELERATE(R.string.acceleration, 0f, 2.2f), BRAKE(R.string.braking, 0f, -2.2f),
}

@Composable
fun Demo(look: Look, modifier: Modifier = Modifier) {
    val field = remember { DotField() }
    val density = LocalDensity.current.density
    val painter = remember(density) { DotPainter(density * 0.6f) } // the panel is a small screen
    var clock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val lateral = LowPass(1.5f); val forward = LowPass(1.5f)
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            val dt = ((now - last) * 1e-9f).coerceAtMost(0.05f); last = now
            val m = Manoeuvre.entries[(clock / LENGTH).toInt() % Manoeuvre.entries.size]
            val active = clock % LENGTH in 0.5f..2.3f
            field.step(dt, lateral.add(if (active) m.lateral else 0f, dt), forward.add(if (active) m.forward else 0f, dt))
            clock += dt
        }
    }
    val current by remember { derivedStateOf { Manoeuvre.entries[(clock / LENGTH).toInt() % Manoeuvre.entries.size] } }
    Box(modifier.clip(RoundedCornerShape(26.dp)).background(DemoBackground)) {
        Canvas(Modifier.fillMaxSize()) {
            clock // redraw every frame
            drawIntoCanvas {
                painter.draw(it.nativeCanvas, field, size.width, size.height, look, null, darkTheme = true, outline = false)
            }
            rotate(when (current) { Manoeuvre.LEFT -> -14f; Manoeuvre.RIGHT -> 14f; else -> 0f }) { drawCar(current) }
        }
        Text(
            stringResource(current.label), Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
            color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Neutral and dark in both themes, so that every dot colour stands out on it. */
val DemoBackground = Color(0xFF2C2C2E)

private const val LENGTH = 3.2f

/** A car seen from above, with brake lights. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCar(m: Manoeuvre) {
    val w = 44.dp.toPx(); val h = 84.dp.toPx()
    val x = center.x - w / 2; val y = center.y - h / 2 - 12.dp.toPx()
    val white = Color.White
    drawRoundRect(white, Offset(x - w * .1f, y + h * .27f), Size(w * 1.2f, h * .06f), CornerRadius(w * .06f))
    drawRoundRect(white, Offset(x, y), Size(w, h), CornerRadius(w * .32f))
    drawRoundRect(DemoBackground, Offset(x + w * .16f, y + h * .24f), Size(w * .68f, h * .17f), CornerRadius(w * .12f))
    drawRoundRect(DemoBackground, Offset(x + w * .18f, y + h * .72f), Size(w * .64f, h * .13f), CornerRadius(w * .12f))
    if (m == Manoeuvre.BRAKE) for (side in 0..1) drawRoundRect(
        Color(0xFFFF383C), Offset(x + w * (if (side == 0) .1f else .66f), y + h * .95f), Size(w * .24f, h * .05f), CornerRadius(w * .04f),
    )
}
