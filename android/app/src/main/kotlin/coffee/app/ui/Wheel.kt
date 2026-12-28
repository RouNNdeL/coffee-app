package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coffee.app.data.Coffee
import coffee.core.TasteGroup
import kotlin.math.*

// the SCA's flavor wheel with what a coffee tastes of lit up (mockup: docs/mockups/wheel, "3")

private const val STEP = 360f / 12
/** Between two circles around the middle, [turn] degrees from the top. */
private fun DrawScope.slice(inner: Float, outer: Float, turn: Float, gap: Float) = Path().apply {
    fun edge(r: Float) = STEP / 2 - (gap / r / 2) * 180 / PI.toFloat()
    val a = turn - 90; edge(outer).let { arcTo(Rect(center, outer), a - it, 2 * it, true) }; edge(inner).let { arcTo(Rect(center, inner), a + it, -2 * it, false) }; close()
}
/** The twelve groups. The ones in [lit] are bright, the others only just there. [held]: the only one that's looked at. */
@Composable private fun Ring(lit: Set<TasteGroup>, modifier: Modifier, inner: Float, outer: Float, held: TasteGroup? = null, names: Boolean = false) = FixedText {
    val look = C; val measurer = rememberTextMeasurer(TasteGroup.ring.size); val style = TextStyle(fontFamily = Letters)
    Canvas(modifier) { val r = size.minDimension / 2
        TasteGroup.ring.forEachIndexed { i, g -> val on = g in lit; val full = look.wheel.getValue(g); val turn = i * STEP; val alpha = if (held == null || held == g) 1f else .45f
            drawPath(slice(r * inner, r * outer, turn, 1.6.dp.toPx()), if (on) full else full.copy(alpha = .27f).compositeOver(look.black), alpha)
            if (names) { val left = turn > 180
                val text = measurer.measure(g.title.replace("/", "/\n"), style.copy(if (on) onSlice(full) else look.mut, (r * .072f).toSp(), if (on) W6 else null, textAlign = if (left) TextAlign.Start else TextAlign.End, lineHeight = 1.05.em))
                withTransform({ rotate(if (left) turn - 270 else turn - 90, center) }) { val x = r * (outer - .048f); drawText(text, topLeft = Offset(if (left) center.x - x else center.x + x - text.size.width, center.y - text.size.height / 2f), alpha = alpha) } }
        }
    }
}
/** Whatever can be read better there. */
internal fun onSlice(c: Color) = if (c.luminance() > .19f) Color(0xFF151516) else Color.White

/** The small one next to the taste words. */
@Composable fun SmallWheel(c: Coffee, open: () -> Unit) = Ring(c.lit, Modifier.tap("Flavor wheel", onClick = open).size(92.dp), .37f, .91f)

/** All of it, and where each note of the coffee belongs. */
@Composable fun WheelPage(c: Coffee, room: Dp, back: () -> Unit) = Column(Modifier.fillMaxSize()) {
    var held by remember { mutableStateOf<TasteGroup?>(null) }
    fun hold(g: TasteGroup?) { held = g.takeIf { it != held } }
    BackBar(back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp + room)) {
        Title("Flavor wheel", below = 12.dp)
        Ring(c.lit, Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = TasteGroup.ring.filter { it in c.lit }.joinToString { it.title } }.pointerInput(Unit) { detectTapGestures { p ->
            val d = p - Offset(size.width / 2f, size.height / 2f); val turn = atan2(d.x, -d.y) * 180 / PI.toFloat()
            hold(if (d.getDistance() in size.width * .12f..size.width * .5f) TasteGroup.ring[((turn + 360 + STEP / 2) / STEP).toInt() % 12] else held)
        } }, .25f, .98f, held, true)
        Column(Modifier.padding(top = 16.dp).fillMaxWidth().background(C.tile, corner(16)).padding(horizontal = 16.dp, vertical = 4.dp)) { c.notes.forEachIndexed { i, (note, g) -> if (i > 0) Rule()
            Row(Modifier.fillMaxWidth().heightIn(50.dp).then(if (g != null) Modifier.tap(selected = held == g) { hold(g) } else Modifier).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).background(g?.let(C.wheel::getValue) ?: C.line, corner(7))); T(note.replaceFirstChar(Char::uppercase), 17, weight = if (g != null && held == g) W6 else W5, modifier = Modifier.weight(1f)); if (g != null) T(g.title, 15, C.label)
            } } }
    }
}
