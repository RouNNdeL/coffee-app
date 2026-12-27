package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.unit.*

val POPUP = Color(0xFF232327)
/** The app's one kind of popup: over the dimmed page, hanging on the button it came from at [at], below it or, without room there, above. [wide]: as wide as the page's content. */
@Composable fun Hanging(at: Rect, close: () -> Unit, wide: Boolean = false, content: @Composable () -> Unit) {
    BackHandler(onBack = close)
    Layout({
        Box(Modifier.background(Color(0xAA000000)).tap("Close", onClick = close))
        // a tap beside its buttons doesn't close it
        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(POPUP).clickable(null, null, onClick = {}).verticalScroll(rememberScrollState())) { content() }
        listOf(true, false).forEach { up -> Canvas(Modifier.size(18.dp, 9.dp)) { val a = if (up) size.height else 0f; drawPath(Path().apply { moveTo(0f, a); lineTo(size.width / 2, size.height - a); lineTo(size.width, a); this.close() }, POPUP) } }
    }, Modifier.fillMaxSize()) { m, c ->
        val edge = 18.dp.roundToPx(); val gap = 12.dp.roundToPx(); val most = c.maxWidth - 2 * edge; val w = minOf(most, 420.dp.roundToPx())
        val dim = m[0].measure(Constraints.fixed(c.maxWidth, c.maxHeight)); val pop = m[1].measure(Constraints(if (wide) w else 0, if (wide) w else most, 0, c.maxHeight - 2 * gap)); val below = m[2].measure(Constraints()); val above = m[3].measure(Constraints())
        layout(c.maxWidth, c.maxHeight) {
            dim.place(0, 0); val mid = at.center.x.toInt(); val x = (mid - pop.width / 2).coerceIn(edge, maxOf(edge, c.maxWidth - edge - pop.width)); val up = at.bottom + gap + pop.height > c.maxHeight - gap
            val y = if (up) (at.top.toInt() - gap - pop.height).coerceAtLeast(gap) else at.bottom.toInt() + gap
            pop.place(x, y); if (up) above.place(mid - above.width / 2, y + pop.height) else below.place(mid - below.width / 2, y - below.height)
        }
    }
}
/** Where a popup hangs: [on] is for the page, [at] for the button. */
class Hook { private var page: LayoutCoordinates? = null; var rect by mutableStateOf(Rect.Zero); private set
    fun on(m: Modifier = Modifier) = m.onGloballyPositioned { page = it }
    fun at(m: Modifier = Modifier) = m.onGloballyPositioned { c -> page?.takeIf { it.isAttached }?.let { rect = it.localBoundingBoxOf(c) } }
}
/** Asks before something that takes away more than a tap should. The answers are [Answer]s. */
@Composable fun Sure(at: Rect, title: String, about: String, close: () -> Unit, answers: @Composable () -> Unit) = Hanging(at, close, wide = true) { Column(Modifier.padding(14.dp, 20.dp, 14.dp, 10.dp)) {
    T(title, 22, weight = W6, modifier = Modifier.padding(horizontal = 6.dp)); T(about, 16, C.mut, modifier = Modifier.padding(6.dp, 3.dp, 6.dp, 10.dp)); answers()
    Box(Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(52.dp).tap(onClick = close), Alignment.Center) { T("Cancel", 17, weight = W5) }
} }
@Composable fun Answer(text: String, right: String? = null, tap: () -> Unit) = Row(Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(60.dp).background(C.chosen, RoundedCornerShape(15.dp)).tap(onClick = tap).padding(16.dp, 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(text, 17, weight = W6); if (right != null) T(right, 20, weight = W5, font = Mono, lines = 1) }
