package coffee.app.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import coffee.app.R

/** A list that's sorted by dragging: what's held goes with the finger, and changes places with a neighbour once it's halfway over it. [gap]: between two rows, in pixels. */
class Sorter<X : Any>(l: List<X>, private val gap: Int = 0) {
    val list = l.toMutableStateList()
    var held by mutableStateOf<X?>(null); private set
    var shift by mutableFloatStateOf(0f); private set
    internal val heights = mutableMapOf<X, Int>()
    /** It was changed somewhere else. What's held stays in the hand. */
    fun sync(l: List<X>) { if (held == null && list.toList() != l) { list.clear(); list.addAll(l) } }
    fun take(x: X) { held = x; shift = 0f }
    fun drop() { held = null }
    fun move(by: Float) { val x = held ?: return; shift += by; val n = list.indexOf(x); val up = list.getOrNull(n - 1)?.let { heights[it] }; val down = list.getOrNull(n + 1)?.let { heights[it] }
        if (up != null && shift < -(up + gap) / 2) { list.removeAt(n); list.add(n - 1, x); shift += up + gap } else if (down != null && shift > (down + gap) / 2) { list.removeAt(n); list.add(n + 1, x); shift -= down + gap }
    }
}
/** A row of it. */
fun <X : Any> Modifier.sorted(s: Sorter<X>, x: X, held: Boolean) = onSizeChanged { s.heights[x] = it.height }.zIndex(if (held) 1f else 0f).graphicsLayer { translationY = if (s.held == x) s.shift else 0f }
/** The handle. [done]: the list is as it should be now. */
@Composable fun <X : Any> Grip(s: Sorter<X>, x: X, name: String, modifier: Modifier, done: () -> Unit) { val end by rememberUpdatedState(done)
    Box(modifier.semantics { contentDescription = "Move $name" }.pointerInput(s, x) { detectDragGestures({ s.take(x) }, { s.drop(); end() }, { s.drop(); end() }) { c, d -> c.consume(); s.move(d.y) } }, Alignment.Center) { Ic(R.drawable.ic_grip, 20, C.off) }
}
