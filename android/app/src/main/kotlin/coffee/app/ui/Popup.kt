package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coffee.app.data.NewApp

/** The app's one kind of popup: in the middle of the dimmed page. [wide]: as wide as the page's content. */
@Composable fun Popup(close: () -> Unit, wide: Boolean = false, content: @Composable () -> Unit) {
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Box(Modifier.matchParentSize().background(C.dimmer).tap("Close", onClick = close))
        // a tap beside its buttons doesn't close it
        Box(Modifier.padding(18.dp, 12.dp).widthIn(max = 420.dp).then(if (wide) Modifier.fillMaxWidth() else Modifier).clip(corner(20)).background(C.popup).semantics { dialog() }.clickable(null, null, onClick = {}).verticalScroll(rememberScrollState())) { content() }
    }
}
/** Asks before something that takes away more than a tap should. The answers are [Answer]s. */
@Composable fun Sure(title: String, about: String, close: () -> Unit, answers: @Composable () -> Unit) = Asks(title, about, close, 10.dp) { answers(); No(close) }
/** With only one [answer] it's next to Cancel. */
@Composable fun Sure(title: String, about: String, close: () -> Unit, answer: String, no: String = "Cancel", tap: () -> Unit) = Asks(title, about, close, 14.dp) { Row(Modifier.padding(top = 8.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    listOf(Triple(no, C.key, close), Triple(answer, C.chosen, tap)).forEach { (t, c, go) -> Box(Modifier.weight(1f).heightIn(60.dp).background(c, corner(15)).tap(onClick = go).padding(8.dp), Alignment.Center) { T(t, 17, weight = W6, align = TextAlign.Center) } }
} }
/** A newer app. While it's loading only Cancel closes it. */
@Composable fun UpdatePopup(u: NewApp, later: () -> Unit, install: () -> Unit) { val title = "Version ${u.release.name}"; val part = u.part
    if (part == null) Sure(title, u.trouble.ifEmpty { u.release.news.joinToString("\n") }, later, if (u.trouble.isEmpty()) "Update" else "Try again", "Later", install)
    else Asks(title, if (u.loading) "Downloading, ${(part * 100).toInt()}%" else "Installing", { }, if (u.loading) 10.dp else 20.dp) {
        Box(Modifier.padding(6.dp, 8.dp).fillMaxWidth().height(8.dp).clip(corner(4)).background(C.key)) { Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(C.ink)) }
        if (u.loading) No(later)
    }
}
@Composable fun No(close: () -> Unit, text: String = "Cancel") = Box(Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(52.dp).tap(onClick = close), Alignment.Center) { T(text, 17, weight = W5) }
@Composable fun Asks(title: String, about: String?, close: () -> Unit, below: Dp, answers: @Composable ColumnScope.() -> Unit) = Popup(close, wide = true) { Column(Modifier.padding(14.dp, 20.dp, 14.dp, below)) {
    T(title, 22, weight = W6, modifier = Modifier.padding(horizontal = 6.dp)); if (about != null) T(about, 16, C.mut, modifier = Modifier.padding(6.dp, 3.dp, 6.dp, 10.dp)); answers()
} }
@Composable fun Answer(text: String, right: String? = null, tap: () -> Unit) = Row(Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(60.dp).background(C.chosen, corner(15)).tap(onClick = tap).padding(16.dp, 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(text, 17, weight = W6); if (right != null) T(right, 20, weight = W5, font = Digits, lines = 1) }
