package coffee.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.core.*

/** Colours, taken over from docs/mockups/coffee-screens.html. */
object C {
    val black = Color.Black; val ink = Color(0xFFF4F3F1); val dark = Color(0xFF111111)
    val mut = Color(0xFFAAA8A6); val soft = Color(0xFFC2BFC0); val faint = Color(0xFF98969B); val off = Color(0xFF77757B); val dim = Color(0xFF908E92); val ghost = Color(0xFF29292B)
    val tile = Color(0xFF1F1F22); val card = Color(0xFF1D1D20); val raised = Color(0xFF29292C); val press = Color(0xFF373739); val line = Color(0xFF38383B); val chosen = Color(0xFF4A494F)
    val bag = Color(0xFF8A5733); val ice = Color(0xFFA9CDF0); val iceBag = Color(0xFF2F5276); val iceLid = Color(0xFF6F9CC8)
    val brew = Color(0xFFCF6A34); val bad = Color(0xFF8F8D92); val rate = Color(0xFFE0B03A); val warn = Color(0xFFE3B341); val gone = Color(0xFFFF9C90); val goneTile = Color(0xFF2B1715); val good = Color(0xFF6FBF73)
    /** Quiet words on a tile. */ val label = Color(0xFFA3A1A5); val arrow = Color(0xFFA3A19E)
    /** A box inside a tile, a button in it, and the lines there. */ val inner = Color(0xFF2A2A2E); val key = Color(0xFF3D3D43); val hair = Color(0xFF3A3A40); val seam = Color(0xFF2F2F34)
    val edge = Color(0xFF55535A); val rim = Color(0xFF6C6B73)
    /** The strip at the bottom. */ val strip = Color(0xFF323238); val stripKey = Color(0xFF4A4A51); val stripText = Color(0xFFB5B2B5)
}
val Geist = FontFamily(Font(R.font.geist_regular), Font(R.font.geist_medium, FontWeight.Medium), Font(R.font.geist_semibold, FontWeight.SemiBold))
val Mono = FontFamily(Font(R.font.mono_regular), Font(R.font.mono_medium, FontWeight.Medium), Font(R.font.mono_semibold, FontWeight.SemiBold))
val W5 = FontWeight.Medium; val W6 = FontWeight.SemiBold

@Composable fun T(
    text: AnnotatedString, size: Number = 17, color: Color = C.ink, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier, font: FontFamily = Geist,
    align: TextAlign = TextAlign.Unspecified, height: Double = 1.25, spacing: Double = if (font === Mono) -.04 else 0.0, lines: Int = Int.MAX_VALUE,
) = BasicText(text, modifier, TextStyle(color = color, fontSize = size.toFloat().sp, fontWeight = weight, fontFamily = font, textAlign = align, lineHeight = height.em, letterSpacing = spacing.em), maxLines = lines, overflow = TextOverflow.Ellipsis)
@Composable fun T(
    text: String, size: Number = 17, color: Color = C.ink, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier, font: FontFamily = Geist,
    align: TextAlign = TextAlign.Unspecified, height: Double = 1.25, spacing: Double = if (font === Mono) -.04 else 0.0, lines: Int = Int.MAX_VALUE,
) = T(AnnotatedString(text), size, color, weight, modifier, font, align, height, spacing, lines)

/** "of *245* g": the starred part in the bright, even-width font. */
fun stars(s: String, bright: SpanStyle = SpanStyle(C.ink, fontFamily = Mono, fontWeight = W5)) = buildAnnotatedString {
    s.split('*').forEachIndexed { i, p -> if (i % 2 == 1) withStyle(bright) { append(p) } else append(p) }
}
/** A number with its small unit. */
fun unit(value: String, unit: String, small: TextUnit = .62.em, color: Color = C.mut, font: FontFamily = Geist) = buildAnnotatedString {
    append(value); if (unit.isNotEmpty()) withStyle(SpanStyle(color, small, fontFamily = font, letterSpacing = 0.sp)) { append(if (unit.startsWith("%")) unit else " $unit") }
}

/** Something to tap: it dims while pressed. */
@Composable fun Modifier.tap(label: String? = null, enabled: Boolean = true, selected: Boolean? = null, onClick: () -> Unit): Modifier {
    val s = remember { MutableInteractionSource() }; val down by s.collectIsPressedAsState()
    return graphicsLayer { alpha = if (down) .65f else 1f }.clickable(s, null, enabled, role = Role.Button, onClick = onClick)
        .semantics { if (label != null) contentDescription = label; if (selected != null) this.selected = selected }
}
@Composable fun Ic(@DrawableRes id: Int, size: Number = 24, color: Color = C.ink, modifier: Modifier = Modifier, h: Number = size) =
    Image(painterResource(id), null, modifier.size(size.toFloat().dp, h.toFloat().dp), colorFilter = ColorFilter.tint(color))

/** The main buttons. Loud is the bright one, quiet only an outline. */
@Composable fun Big(text: String, modifier: Modifier = Modifier, loud: Boolean = true, enabled: Boolean = true, size: Number = 19, height: Dp = 58.dp, icon: Int? = null, tint: Color = C.ink, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.alpha(if (enabled) 1f else .4f).height(height).then(if (loud) Modifier.background(C.ink, shape) else Modifier.border(2.dp, C.ink.copy(alpha = .55f), shape)).tap(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp), Alignment.Center) {
        val say = @Composable { T(text, size, if (loud) C.dark else C.ink, W6, align = TextAlign.Center, height = 1.15) }
        if (icon == null) say() else Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { Ic(icon, 24, tint); say() }
    }
}
/** The smaller grey button. */
@Composable fun Small(text: String, modifier: Modifier = Modifier, chosen: Boolean = false, enabled: Boolean = true, color: Color = C.press, size: Number = 16, height: Dp = 46.dp, label: String? = null, /** One of several, or on and off. */ selected: Boolean? = null, onClick: () -> Unit) =
    Box(modifier.heightIn(height).background(if (chosen || selected == true) C.ink else color, RoundedCornerShape(12.dp)).tap(label, enabled, selected, onClick).padding(horizontal = 12.dp, vertical = 4.dp), Alignment.Center) {
        T(text, size, if (chosen || selected == true) C.dark else if (enabled) C.ink else C.off, W5, align = TextAlign.Center)
    }

/** A thin line between two things. */
@Composable fun Rule(color: Color = C.line) = Box(Modifier.fillMaxWidth().height(1.dp).background(color))
/** The small light that says how something is. */
@Composable fun Lamp(color: Color, modifier: Modifier = Modifier) = Box(modifier.size(9.dp).background(color, androidx.compose.foundation.shape.CircleShape))
/** For who lets the page be read out: from title to title. */
fun Modifier.asTitle() = semantics { heading() }

/** A coffee bag, filled as far as there is coffee in it. */
@Composable fun Pouch(fill: Float, modifier: Modifier, color: Color = C.bag, back: Color = Color(0xFF232326), top: Color = Color(0xFF3A3A3E), edge: Color = C.rim) {
    Canvas(modifier) {
        val k = minOf(size.width / 150f, size.height / 160f)
        withTransform({ translate((size.width - 150 * k) / 2, (size.height - 160 * k) / 2); scale(k, k, androidx.compose.ui.geometry.Offset.Zero) }) {
            drawPath(BagShape, back)
            clipPath(BagShape) { drawRect(color, androidx.compose.ui.geometry.Offset(0f, 150 - 118 * fill.coerceIn(0f, 1f)), androidx.compose.ui.geometry.Size(150f, 170f)) }
            drawRect(top, androidx.compose.ui.geometry.Offset(16f, 6f), androidx.compose.ui.geometry.Size(118f, 20f))
            drawRect(edge, androidx.compose.ui.geometry.Offset(16f, 26f), androidx.compose.ui.geometry.Size(118f, 6f))
        }
    }
}
private val BagShape = androidx.compose.ui.graphics.vector.PathParser().parsePathString("M16 32H134L143 146a8 8 0 0 1-8 8H15a8 8 0 0 1-8-8z").toPath()

/** A rating: full is great, half is OK, empty and grey is bad, dashed isn't rated yet. The same circle everywhere. */
@Composable fun Circle(r: Rating?, size: Number, modifier: Modifier = Modifier, /** One colour for all, on a coloured card. */ color: Color? = null) = Canvas(modifier.size(size.toFloat().dp).semantics { contentDescription = r?.name ?: "Not rated" }) { circle(r, center.x, center.y, this.size.minDimension, color = color) }

fun androidx.compose.ui.graphics.drawscope.DrawScope.circle(r: Rating?, x: Float, y: Float, d: Float, alpha: Float = 1f, line: Float = d * 3 / 31, color: Color? = null) {
    val c = color ?: when (r) { Rating.Bad -> C.bad; null -> C.rate; else -> C.brew }; val at = androidx.compose.ui.geometry.Offset(x, y); val q = d / 2 - line / 2
    if (r == Rating.Great) return drawCircle(c, d / 2, at, alpha)
    if (r == Rating.OK) drawArc(c, 0f, 180f, true, at - androidx.compose.ui.geometry.Offset(q, q), androidx.compose.ui.geometry.Size(2 * q, 2 * q), alpha)
    drawCircle(c, q, at, alpha, androidx.compose.ui.graphics.drawscope.Stroke(line, pathEffect = if (r == null) PathEffect.dashPathEffect(floatArrayOf(d * .18f, d * .137f)) else null))
}

val Brewer.icon get() = when (this) { Brewer.V60 -> R.drawable.ic_brewer_v60; Brewer.Deep27 -> R.drawable.ic_brewer_deep27; Brewer.Aeropress -> R.drawable.ic_brewer_aeropress; Brewer.FrenchPress -> R.drawable.ic_brewer_french_press; Brewer.Moka -> R.drawable.ic_brewer_moka }
val Grinder.icon get() = when (this) { Grinder.Ode2 -> R.drawable.ic_grinder_ode2; Grinder.C3Esp -> R.drawable.ic_grinder_c3esp; Grinder.C40 -> R.drawable.ic_grinder_c40; Grinder.KUltra -> R.drawable.ic_grinder_kultra; Grinder.Encore -> R.drawable.ic_grinder_encore; Grinder.K6 -> R.drawable.ic_grinder_k6 }

/** A profile drawn as its pours: how high the water goes, and when. */
@Composable fun ProfilePicture(p: Profile, w: Number, h: Number, color: Color = C.ink, modifier: Modifier = Modifier) = Canvas(modifier.size(w.toFloat().dp, h.toFloat().dp)) {
    val k = minOf(size.width / 61f, size.height / 48f); val line = Path().apply {
        moveTo(3f, 43f)
        if (p.free) { lineTo(44f, 7f); lineTo(58f, 7f) } else {
            val e = p.ends(); val top = p.pours.maxOf { it.times }; var l = 43f
            p.pours.forEachIndexed { i, x ->
                val a = (3 + 55 * (e.getOrNull(i - 1) ?: 0.0) / e.last()).toFloat(); val b = (3 + 55 * e[i] / e.last()).toFloat(); val y = (43 - 36 * x.times / top).toFloat()
                lineTo(a, l); lineTo(minOf(b, a + (b - a) * .45f), y); lineTo(b, y); l = y
            }
        }
    }
    withTransform({ translate((size.width - 61 * k) / 2, (size.height - 48 * k) / 2); scale(k, k, androidx.compose.ui.geometry.Offset.Zero) }) {
        drawPath(Path().apply { addPath(line); lineTo(58f, 43f); close() }, color, .2f)
        drawPath(line, color, style = androidx.compose.ui.graphics.drawscope.Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
