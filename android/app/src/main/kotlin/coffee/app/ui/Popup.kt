package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*

val POPUP = Color(0xFF232327)
/** The app's one kind of popup: in the middle of the dimmed page. [wide]: as wide as the page's content. */
@Composable fun Popup(close: () -> Unit, wide: Boolean = false, content: @Composable () -> Unit) {
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Box(Modifier.matchParentSize().background(Color(0xAA000000)).tap("Close", onClick = close))
        // a tap beside its buttons doesn't close it
        Box(Modifier.padding(18.dp, 12.dp).widthIn(max = 420.dp).then(if (wide) Modifier.fillMaxWidth() else Modifier).clip(RoundedCornerShape(20.dp)).background(POPUP).semantics { dialog() }.clickable(null, null, onClick = {}).verticalScroll(rememberScrollState())) { content() }
    }
}
/** Asks before something that takes away more than a tap should. The answers are [Answer]s. */
@Composable fun Sure(title: String, about: String, close: () -> Unit, answers: @Composable () -> Unit) = Popup(close, wide = true) { Column(Modifier.padding(14.dp, 20.dp, 14.dp, 10.dp)) {
    T(title, 22, weight = W6, modifier = Modifier.padding(horizontal = 6.dp)); T(about, 16, C.mut, modifier = Modifier.padding(6.dp, 3.dp, 6.dp, 10.dp)); answers()
    Box(Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(52.dp).tap(onClick = close), Alignment.Center) { T("Cancel", 17, weight = W5) }
} }
@Composable fun Answer(text: String, right: String? = null, tap: () -> Unit) = Row(Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(60.dp).background(C.chosen, RoundedCornerShape(15.dp)).tap(onClick = tap).padding(16.dp, 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(text, 17, weight = W6); if (right != null) T(right, 20, weight = W5, font = Mono, lines = 1) }
