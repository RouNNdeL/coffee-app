package coffee.app.ui

import android.graphics.*
import android.graphics.Paint.Align
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.core.content.res.ResourcesCompat
import coffee.app.R
import coffee.core.*
import kotlin.math.*

/** Sizes that depend on the screen's height. Everything is in dp. */
fun dialScale(h: Float) = ((h - 300) / 420).coerceIn(.68f, 1f)
const val RIM = 1.05f
/** The first ring starts this far outside the rim, the next one this far below it, and turns this much more, because it's smaller. */
private const val EDGE = 7; private const val BETWEEN = 112; private const val INNER = 1.18
/** Radius of the second ring, and how far it turns per grind setting. */
fun innerRing(w: Float, q: Float) = w * RIM + EDGE - BETWEEN * q
const val GRIND_STEP = GRIND_DEGREES * INNER * PI / 180
fun GrindScale.degrees() = when (this) { GrindScale.C3Esp -> 13.0; GrindScale.KUltra -> 11.0; else -> 12.0 }

/** Draws the rings in dp, as in the mockup's dial(). */
class DialPainter(private val medium: Typeface, private val bold: Typeface, look: DialColors) {
    private val face = look.face.toArgb(); private val core = look.core.toArgb(); private val fade = look.fade.toArgb(); private val rim = look.rim.toArgb(); private val rest = look.rest.toArgb(); private val major = look.major.toArgb(); private val minor = look.minor.toArgb(); private val number = look.number.toArgb(); private val now = look.now.toArgb(); private val tones = Tone.entries.associateWith { look.tones.getValue(it).toArgb() }
    /** Halfway to what it lies on. */
    private fun dimmed(c: Int): Int { fun at(s: Int): Int { return ((c shr s and 255) + (fade shr s and 255)) / 2 shl s }; return 0xFF shl 24 or at(16) or at(8) or at(0) }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val oval = RectF()

    /** [bottom]: where the screen ends, everything below the rings belongs to the dial. [first]: what the outer ring shows right now, a little behind the number. [start]: the grind map, where the setting under the pointer lights up. */
    fun draw(c: Canvas, w: Float, top: Float, q: Float, bottom: Float, rings: List<Ring>, first: Double, start: Boolean = false) {
        val r0 = w * RIM; val cx = w / 2; val cy = top + r0; val up = -PI / 2
        // Only the upper half of a ring is ever seen. From its middle down the sides go straight, or its lower end would show on a tall, narrow screen.
        fun dome(r: Float) { val t = Path(); t.moveTo(cx - r, max(cy, bottom) + 9); t.lineTo(cx - r, cy); t.arcTo(RectF(cx - r, cy - r, cx + r, cy + r), 180f, 180f); t.lineTo(cx + r, max(cy, bottom) + 9); c.drawPath(t, p) }
        fill(face); dome(r0 + 12); line(rim, 1.5f); dome(r0 + 12)
        if (core != face && rings.isNotEmpty()) { val n = rings.lastIndex; fill(core); dome(r0 + EDGE - n * BETWEEN * q - 102 * q * (if (n > 0) .84f else 1f) - if (start) 34 else 0) }
        rings.forEachIndexed { ix, o ->
            val v = if (ix == 0) first else o.value; val r = r0 + EDGE - ix * BETWEEN * q; val z = q * if (ix > 0) .84f else 1f
            val lim = asin(min(.985f, (w / 2 + 45) / (r - 90 * z)).toDouble()); val k = o.per * PI / 180 * if (ix > 0) INNER else 1.0
            fun an(x: Double) = (x - v) * k + up
            if (ix > 0) { line(rim, 1.5f); dome(r + 6) }
            fun band(from: Double, to: Double, color: Int) {
                val a = max(an(from), up - lim); val b = min(an(to), up + lim); if (b <= a) return
                line(color, 28 * z); val e = r - 14 * z; oval.set(cx - e, cy - e, cx + e, cy + e)
                c.drawArc(oval, Math.toDegrees(a).toFloat(), Math.toDegrees(b - a).toFloat(), false, p)
            }
            if (o.next > 0) band(v, o.next, o.keep?.let { dimmed(tones.getValue(it)) } ?: rest)
            var from = 0.0
            for ((to, tone) in o.bands) { val e = min(to, v); if (e > from) band(from, e, tones.getValue(tone)); from = max(from, to) }
            fun tick(x: Double, len: Float, color: Int, width: Float) {
                val a = an(x); val co = cos(a).toFloat(); val si = sin(a).toFloat(); val e = r - 36 * z
                line(color, width); p.strokeCap = Paint.Cap.ROUND; c.drawLine(cx + co * e, cy + si * e, cx + co * (e - len * z), cy + si * (e - len * z), p); p.strokeCap = Paint.Cap.BUTT
            }
            fun text(x: Double, color: Int, size: Float, face: Typeface, s: String) {
                val a = an(x); if (abs(a - up) > lim) return; val e = r - 81 * z
                fill(color); p.typeface = face; p.textSize = size; p.textAlign = Align.CENTER
                c.save(); c.translate(cx + cos(a).toFloat() * e, cy + sin(a).toFloat() * e); c.rotate(Math.toDegrees(a - up).toFloat()); c.drawText(s, 0f, -(p.ascent() + p.descent()) / 2, p); c.restore()
            }
            fun name(x: Double) = o.grind?.text(x.roundToInt()) ?: if (o.time) clock(x) else "${abs(x).roundToInt()}"
            val named = o.names.keys
            for (n in max(ceil(o.min / o.tick), ceil((v - lim / k) / o.tick)).toInt()..min(floor(o.max / o.tick), floor((v + lim / k) / o.tick)).toInt()) {
                val x = n * o.tick; val major = abs(x / o.label - (x / o.label).roundToInt()) < 1e-6
                if (o.marks.none { abs(x - it) < 1e-6 }) tick(x, if (major) 22f else 12f, if (major) this.major else minor, if (major) 2.5f else 1.5f)
                if (major && named.none { abs(x - it) * k < if (ix > 0) .17 else .12 }) {
                    if (start && abs(x - v) < .5) text(x, now, 25 * max(.85f, z), bold, name(x)) else text(x, number, 18 * max(.85f, z), medium, name(x))
                }
            }
            for (m in o.marks) if (abs(an(m) - up) < lim) {
                tick(m, 25f, if (o.grind == null && m != o.next) number else now, 5f)
                o.names[m]?.let { text(m, now, 22 * max(.82f, z), bold, it) }
            }
            if (ix > 0) { fill(now); c.drawRect(cx - 1.5f, cy - r - 5, cx + 1.5f, cy - r + 34 * z, p) }
        }
    }
    fun pointer(c: Canvas, w: Float, top: Float) { fill(now); val t = Path(); t.moveTo(w / 2 - 9, top - 24); t.lineTo(w / 2 + 9, top - 24); t.lineTo(w / 2, top - 7); t.close(); c.drawPath(t, p) }
    private fun fill(color: Int) { p.style = Paint.Style.FILL; p.color = color }
    private fun line(color: Int, width: Float) { p.style = Paint.Style.STROKE; p.color = color; p.strokeWidth = width }
}
@Composable fun rememberDial(): DialPainter { val c = LocalContext.current; val look = C.dial; val type = LocalLook.current.type; return remember(look) { DialPainter(ResourcesCompat.getFont(c, type.digitsMedium)!!, ResourcesCompat.getFont(c, type.digitsBold)!!, look) } }

/** Draw in dp on Android's own canvas. */
fun DrawScope.inDp(f: (Canvas) -> Unit) { val c = drawContext.canvas.nativeCanvas; c.save(); c.scale(density, density); f(c); c.restore() }

/** The number is always the newest reading; the dial follows it softly, so small jumps between readings don't show. [reach]: never further behind than this, or a cup put on a fine dial would make it spin. */
@Composable fun soften(goal: Double, key: Any, reach: Double = Double.MAX_VALUE): State<Double> {
    val shown = remember(key) { mutableDoubleStateOf(goal) }; val speed = remember(key) { doubleArrayOf(0.0) }; val now by rememberUpdatedState(goal)
    LaunchedEffect(key, goal) {
        var last = withFrameNanos { it }
        while (true) {
            if (abs(shown.doubleValue - now) > reach) { shown.doubleValue = now + sign(shown.doubleValue - now) * reach; speed[0] = 0.0 }
            val x = shown.doubleValue - now; if (abs(x) < .01 && abs(speed[0]) < .05) { shown.doubleValue = now; speed[0] = 0.0; break }
            val t = withFrameNanos { it }; val dt = min(.2, (t - last) / 1e9); last = t
            val e = exp(-SOFT * dt); val m = (speed[0] + SOFT * x) * dt; speed[0] = (speed[0] - SOFT * m) * e; shown.doubleValue = now + (x + m) * e
        }
    }
    return shown
}
private const val SOFT = 11.0

private val SEQ = listOf(Step.Beans, Step.Concentrate, Step.Heat, Step.Ground, Step.Pour)
fun Step.place() = when (this) { Step.Purge -> 0; Step.Distilled -> 1; else -> SEQ.indexOf(this) }
private val SHOWN = listOf(Step.Beans, Step.Distilled, Step.Heat, Step.Ground, Step.Pour)
val STEP_ICONS = listOf(R.drawable.ic_step_bean, R.drawable.ic_step_water, R.drawable.ic_step_heat, R.drawable.ic_step_ground, R.drawable.ic_step_pour)

/** The five steps on the outside of the dial: the current one named above the pointer, done ones coloured on the left, later ones grey on the right. */
@Composable fun StepRing(step: Step, w: Float, top: Float, modifier: Modifier) = StepRing(step.place(), step.title, STEP_ICONS, C.steps, w, top, modifier, SHOWN.map { pictures.step(if (it.place() == step.place()) step else it) })
@Composable fun StepRing(n: Int, name: String, ids: List<Int>, colors: List<androidx.compose.ui.graphics.Color>, w: Float, top: Float, modifier: Modifier, /** Instead of the icons, where there is one. */ drawn: List<androidx.compose.ui.graphics.painter.Painter?> = emptyList()) {
    val context = LocalContext.current; val icons = ids.map { painterResource(it) }; val look = C; val type = LocalLook.current.type
    val paint = remember(look) { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(context, type.bold); color = look.ink.toArgb(); textAlign = Align.CENTER } }
    val turn = remember { Animatable(0f) }; val was = remember { intArrayOf(n) }
    LaunchedEffect(name) { val from = if (n == was[0]) 0f else if (n > was[0]) 14f else -14f; was[0] = n; if (from != 0f) { turn.snapTo(from); turn.animateTo(0f, tween(450, easing = CubicBezierEasing(.25f, .8f, .35f, 1f))) } }
    // a layer of its own: the dial moves with every reading, this only with the step
    Canvas(modifier.graphicsLayer { }.semantics { contentDescription = "Step ${n + 1} of ${ids.size}: $name" }) {
        val den = density; val sm = w < 400; val fs = if (sm) 24f else 27f; val small = if (sm) 19f else 22f; val r0 = w * RIM; val cx = w / 2; val cy = top + r0; val r = r0 + if (top < 80) 35 else 40
        paint.textSize = fs; val half = (paint.measureText(name) + fs + 9) / 2; val first = half + if (sm) 21 else 27
        fun room(c: Int) = if (c > 1) min(if (sm) 38f else 42f, (w / 2 - (if (sm) 13 else 16) - first) / (c - 1)) else 0f
        fun icon(x: Float, z: Float, j: Int) = withTransform({
            rotate(Math.toDegrees((x / r).toDouble()).toFloat(), androidx.compose.ui.geometry.Offset(cx * den, cy * den)); translate((cx - z / 2) * den, (cy - r - z / 2 - fs * .34f) * den)
        }) { val box = androidx.compose.ui.geometry.Size(z * density, z * density); val p = drawn.getOrNull(j)
            if (p != null) with(p) { draw(box, if (j <= n) 1f else FAINT) } else with(icons[j]) { draw(box, colorFilter = ColorFilter.tint(if (j <= n) colors[j] else look.off)) } }
        rotate(turn.value, androidx.compose.ui.geometry.Offset(cx * density, cy * density)) {
            icon(-half + fs / 2, fs, n)
            inDp { c -> val arc = Path(); arc.addArc(RectF(cx - r, cy - r, cx + r, cy + r), 180f, 180f); c.drawTextOnPath(name, arc, (fs + 9) / 2, 0f, paint) }
            ids.indices.forEach { i -> if (i != n) icon((first + (abs(i - n) - 1) * room(if (i < n) n else ids.lastIndex - n)) * if (i < n) -1 else 1, small, i) }
        }
    }
}
