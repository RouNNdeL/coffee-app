package coffee.app.ui.mug

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.*

// Drawing by hand: shapes in the units of the picture, the same ones as in docs/mockups/cute.

/** A picture and the size it was drawn in. */
class Sketch(val w: Float, val h: Float, val draw: Pen.() -> Unit)

/** [t]: seconds, for what moves. It stands still at 0. */
class Pen(val on: DrawScope, val t: Float = 0f) {
    fun fill(d: String, c: Color, alpha: Float = 1f) = on.drawPath(path(d), c, alpha)
    fun line(d: String, c: Color, w: Float = 4f, alpha: Float = 1f) = on.drawPath(path(d), c, alpha, Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    fun dashed(d: String, c: Color, w: Float) = on.drawPath(path(d), c, style = Stroke(w, cap = StrokeCap.Butt, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3.5f))))
    fun dot(x: Float, y: Float, r: Float, c: Color) = on.drawCircle(c, r, Offset(x, y))
    fun oval(x: Float, y: Float, a: Float, b: Float, c: Color, turn: Float = 0f) = put(x, y, turn = turn) { on.drawOval(c, Offset(-a, -b), Size(2 * a, 2 * b)) }
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) = on.drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r))
    /** Draws [f] around [x], [y]. */
    inline fun put(x: Float, y: Float, k: Float = 1f, turn: Float = 0f, f: Pen.() -> Unit) = on.withTransform({ translate(x, y); if (turn != 0f) rotate(turn, Offset.Zero); if (k != 1f) scale(k, k, Offset.Zero) }) { this@Pen.f() }
    /** A picture of 100 wide by its middle, or by its [foot]. */
    inline fun at(x: Float, y: Float, k: Float, turn: Float = 0f, foot: Float = 50f, f: Pen.() -> Unit) = put(x, y, k, turn) { put(-50f, -foot) { f() } }
    inline fun inside(d: String, f: Pen.() -> Unit) = on.clipPath(path(d)) { this@Pen.f() }
    /** Back and forth between 0 and 1, once in [seconds]. */
    fun swing(seconds: Float, late: Float = 0f) = if (t == 0f) 0f else (1 - cos((t + late) / seconds * 2 * PI.toFloat())) / 2
}
private val paths = HashMap<String, Path>()
/** Only ever called while drawing, so by one thread. */
fun path(d: String): Path = paths.getOrPut(d) { PathParser().parsePathString(d).toPath() }

/** As large as it fits, in the middle, standing on the lower edge. */
fun DrawScope.sketch(s: Sketch, t: Float = 0f) { val k = min(size.width / s.w, size.height / s.h)
    withTransform({ translate((size.width - s.w * k) / 2, size.height - s.h * k); scale(k, k, Offset.Zero) }) { s.draw(Pen(this, t)) } }

/** One that stands still, for where a painter is needed. */
class SketchPainter(private val s: Sketch) : Painter() {
    private var faint = 1f; private val see = Paint()
    override val intrinsicSize = Size(s.w, s.h)
    override fun applyAlpha(alpha: Float): Boolean { faint = alpha; return true }
    override fun DrawScope.onDraw() { if (faint >= 1f) sketch(s) else { drawContext.canvas.saveLayer(Rect(Offset.Zero, size), see.apply { alpha = faint }); sketch(s); drawContext.canvas.restore() } }
}
