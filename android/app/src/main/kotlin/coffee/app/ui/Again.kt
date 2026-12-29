package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import coffee.app.data.CoffeeView
import coffee.core.*

private val HEART = PathParser().parsePathString("M12 20.5C5 15.3 2.5 11.7 2.5 8.2A4.9 4.9 0 0 1 12 6.2A4.9 4.9 0 0 1 21.5 8.2C21.5 11.7 19 15.3 12 20.5z").toPath()
/** Whether a coffee would be bought again: full, half or empty like the circles of the brews, and dashed while nobody said. */
@Composable fun Heart(a: Again?, size: Dp, modifier: Modifier = Modifier, color: Color = C.ink) = Canvas(modifier.size(size)) { scale(this.size.width / 24, androidx.compose.ui.geometry.Offset.Zero) {
    if (a == Again.Yes) drawPath(HEART, color); if (a == Again.Maybe) clipRect(top = 12f, bottom = 24f, right = 24f) { drawPath(HEART, color) }
    drawPath(HEART, color, style = Stroke(1.9f, join = StrokeJoin.Round, cap = StrokeCap.Round, pathEffect = if (a == null) PathEffect.dashPathEffect(floatArrayOf(2.6f, 3.4f)) else null))
} }
private fun Again?.said() = when (this) { null -> "not said"; Again.Yes -> "yes"; Again.Maybe -> "maybe"; Again.No -> "no" }

/** In the corner of the coffee's card. */
@Composable fun HeartButton(a: Again?, modifier: Modifier = Modifier, tap: () -> Unit) = Box(modifier.padding(top = 8.dp, end = 10.dp).size(52.dp).tap("Buy it again: ${a.said()}", onClick = tap), Alignment.Center) { Heart(a, 27.dp) }

/** Asks whether [v] would be bought again. [ranOut]: because there's nothing left of it. The latest brews say whether it had a fair chance. The answer it has takes itself back. */
@OptIn(ExperimentalLayoutApi::class) @Composable fun AgainPopup(v: CoffeeView, ranOut: Boolean, close: () -> Unit, say: (Again?) -> Unit) = Asks(if (ranOut) "Would you buy it again?" else "Buy it again?", if (ranOut) "${v.coffee.name} is finished" else null, close, 10.dp) {
    val rated = v.brews.mapNotNull { it.rating }
    // one line: what doesn't fit is older
    if (rated.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(6.dp, if (ranOut) 0.dp else 10.dp, 6.dp, 8.dp), Arrangement.spacedBy(7.dp), maxLines = 1) { rated.take(20).forEach { Circle(it, 20) } }
    Row(Modifier.padding(top = 8.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Again.entries.forEach { a -> val on = v.again == a
        Column(Modifier.weight(1f).heightIn(74.dp).background(if (on) C.button else C.key, corner(15)).tap(selected = on) { say(if (on) null else a) }.padding(8.dp), Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { val ink = if (on) C.dark else C.ink; Heart(a, 24.dp, color = ink); T(a.name, 17, ink, W5) } } }
    No(close, if (ranOut) "Not now" else "Cancel")
}
