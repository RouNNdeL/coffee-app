package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import coffee.app.R
import coffee.app.data.Settings
import kotlinx.coroutines.delay

/** [saved]: the last name that could be used, none yet for a new one. [word]: what's typed. */
private class Word(saved: String?, hint: String) { var saved by mutableStateOf(saved); var word by mutableStateOf(saved.orEmpty()); var hint by mutableStateOf(hint) }

/** The taste words, in the order they have on a brew. A tap folds one out to change it, and all that's typed counts at once. Brews keep the words they have. */
@OptIn(ExperimentalFoundationApi::class)
@Composable fun WordsPage(s: Settings, back: () -> Unit, set: ((Settings) -> Settings) -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
    val before = remember { s.hints }; val rows = remember { s.words.map { Word(it, s.hints[it].orEmpty()) }.toMutableStateList() }
    var open by remember { mutableStateOf<Word?>(null) }; var held by remember { mutableStateOf<Word?>(null) }; var shift by remember { mutableFloatStateOf(0f) }; val heights = remember { mutableMapOf<Word, Int>() }; val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    // reads the list only when it's written, so the last one written is always the newest
    fun save() = set { x -> val l = rows.toList().mapNotNull { r -> r.saved?.let { it to r.hint } }; x.copy(words = l.map { it.first }, hints = before - l.map { it.first }.toSet() + l.filter { it.second.isNotEmpty() }) }
    fun taken(r: Word) = rows.any { it !== r && it.saved.equals(r.word, true) }
    /** What couldn't be saved is gone: back to the old name, and a new one without a name goes. */
    fun close() { open?.let { r -> if (r.saved == null) rows.remove(r) else r.word = r.saved!! }; open = null }
    fun move(x: Word, by: Float) { shift += by; val n = rows.indexOf(x); val up = rows.getOrNull(n - 1)?.let { heights[it] }; val down = rows.getOrNull(n + 1)?.let { heights[it] }
        if (up != null && shift < -(up + gap) / 2) { rows.removeAt(n); rows.add(n - 1, x); shift += up + gap } else if (down != null && shift > (down + gap) / 2) { rows.removeAt(n); rows.add(n + 1, x); shift -= down + gap } }
    BackBar(back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp), Arrangement.spacedBy(8.dp)) {
        Title("Taste words", modifier = Modifier.padding(bottom = 0.dp))
        rows.forEach { r -> key(r) { val on = open === r; val into = remember { BringIntoViewRequester() }; val moves = LocalMotion.current
            LaunchedEffect(on) { if (on) { if (moves) delay(FOLD + 30L); into.bringIntoView() } }
            Column(Modifier.fillMaxWidth().bringIntoViewRequester(into).onSizeChanged { heights[r] = it.height }.zIndex(if (held === r) 1f else 0f).graphicsLayer { translationY = if (held === r) shift else 0f }.clip(RoundedCornerShape(18.dp)).background(if (held === r) Color(0xFF38383D) else C.tile)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(46.dp).fillMaxHeight().semantics { contentDescription = "Move ${r.word}" }.pointerInput(r) { detectDragGestures({ held = r; shift = 0f }, { held = null; save() }, { held = null; save() }) { c, d -> c.consume(); move(r, d.y) } }, Alignment.Center) { Ic(R.drawable.ic_grip, 20, C.off) }
                    Row(Modifier.weight(1f).heightIn(64.dp).tap { if (on) close() else { close(); open = r } }.semantics { stateDescription = if (on) "Open" else "Closed" }.padding(0.dp, 9.dp, 16.dp, 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { T(r.word.ifEmpty { "New word" }, 18, if (r.word.isEmpty()) C.off else C.ink, W6, height = 1.2); if (r.hint.isNotEmpty()) T(r.hint, 15, C.mut, height = 1.25, modifier = Modifier.padding(top = 3.dp)) }
                        Ic(R.drawable.ic_down, 20, C.mut, Modifier.rotate(turned(on)))
                    }
                }
                Unfold(on) { Column(Modifier.fillMaxWidth().padding(46.dp, 0.dp, 16.dp, 6.dp)) { val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { if (r.saved == null) focus.requestFocus() }
                    Field("Word", r.word, most = 24, focus = focus) { r.word = it; if (it.isNotEmpty() && !taken(r)) { r.saved = it; save() } }
                    if (r.word.isNotEmpty() && taken(r)) T("This word is already there", 15, C.rate, modifier = Modifier.padding(top = 6.dp))
                    Field("Subtitle", r.hint, most = 40, last = true) { r.hint = it; save() }
                    Row(Modifier.heightIn(52.dp).tap { open = null; rows.remove(r); save() }.padding(end = 16.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_bin, 22, C.gone); T("Remove", 17, C.gone, W6) }
                } }
            }
        } }
        Row(Modifier.fillMaxWidth().heightIn(58.dp).border(1.5.dp, Color(0xFF55535A), RoundedCornerShape(18.dp)).tap { close(); Word(null, "").let { rows.add(it); open = it } }, Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Ic(R.drawable.ic_plus, 18); T("New word", 17, weight = W6) }
    }
}
