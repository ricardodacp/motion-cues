package app.motioncues

import android.graphics.Canvas
import android.graphics.Paint

/** Draws a [DotField]. Shared by the overlay and the demo inside the app. */
class DotPainter(private val density: Float) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    /**
     * @param backdrop what is behind the dots, or null when unknown. Unknown means the colour is
     *   picked for [darkTheme] and a thin outline of the opposite shade keeps dots visible on anything.
     */
    fun draw(
        canvas: Canvas, field: DotField, widthPx: Float, heightPx: Float, look: Look,
        backdrop: Backdrop?, darkTheme: Boolean, outline: Boolean = true,
    ) {
        field.forEachDot(widthPx / density, heightPx / density, look.pattern, look.larger, look.more) { x, y, d ->
            val cx = x * density; val cy = y * density; val r = d / 2 * density
            if (backdrop != null) {
                fill.color = look.tint.over(backdrop.around(cx, cy, r + 5 * density))
            } else {
                fill.color = if (darkTheme) look.tint.dark else look.tint.light
                if (outline) {
                    halo.strokeWidth = (r * 0.22f).coerceAtMost(1.5f * density)
                    halo.color = if (darkTheme) 0x99000000.toInt() else 0x99FFFFFF.toInt()
                    canvas.drawCircle(cx, cy, r + halo.strokeWidth / 2, halo)
                }
            }
            canvas.drawCircle(cx, cy, r, fill)
        }
    }
}
