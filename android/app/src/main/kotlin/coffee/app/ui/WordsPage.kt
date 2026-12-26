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
import coffee.app.data.TasteWord
import kotlinx.coroutines.delay

/** [saved]: the last name that could be used, none yet for a new one. [word]: what's typed. */
private class Word(val id: Long, saved: String?, hint: String) { constructor(w: TasteWord) : this(w.id, w.name, w.hint); var saved by mutableStateOf(saved); var word by mutableStateOf(saved.orEmpty()); var hint by mutableStateOf(hint) }

/** The taste words, in the order they have on a brew. A tap folds one out to change it, and all that's typed counts at once, on the brews that have it too. Below them the archive: words that aren't offered any more. */
@Composable fun WordsPage(words: List<TasteWord>, back: () -> Unit, set: ((List<TasteWord>) -> List<TasteWord>) -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }; val sort = remember { Sorter(words.filter { !it.archived }.map(::Word), gap) }; val rows = sort.list
    val away = remember { words.filter { it.archived }.map(::Word).toMutableStateList() }; var open by remember { mutableStateOf<Word?>(null) }
    // reads the lists only when they're written, so the last ones written are always the newest
    fun save() = set { (rows.map { it to false } + away.map { it to true }).mapNotNull { (r, gone) -> r.saved?.let { TasteWord(r.id, it, r.hint, archived = gone) } }.mapIndexed { i, w -> w.copy(position = i) } }
    /** There's another one of that name, maybe in the archive. */
    fun taken(r: Word) = (rows + away).find { it !== r && it.saved.equals(r.word, true) }
    /** What couldn't be saved is gone: back to the old name, and a new one without a name goes. */
    fun close() { open?.let { r -> if (r.saved == null) rows.remove(r) else r.word = r.saved!! }; open = null }
    BackBar(back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp), Arrangement.spacedBy(8.dp)) {
        Title("Taste words", modifier = Modifier.padding(bottom = 0.dp))
        rows.forEach { r -> key(r) { val on = open === r; val held = sort.held === r
            Column(Modifier.fillMaxWidth().showsAll(on).sorted(sort, r, held).clip(RoundedCornerShape(18.dp)).background(if (held) Color(0xFF38383D) else C.tile)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    Grip(sort, r, r.word, Modifier.width(46.dp).fillMaxHeight(), ::save)
                    Row(Modifier.weight(1f).heightIn(64.dp).tap { if (on) close() else { close(); open = r } }.semantics { stateDescription = if (on) "Open" else "Closed" }.padding(0.dp, 9.dp, 16.dp, 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { T(r.word.ifEmpty { "New word" }, 18, if (r.word.isEmpty()) C.off else C.ink, W6, height = 1.2); if (r.hint.isNotEmpty()) T(r.hint, 15, C.mut, height = 1.25, modifier = Modifier.padding(top = 3.dp)) }
                        Ic(R.drawable.ic_down, 20, C.mut, Modifier.rotate(turned(on)))
                    }
                }
                Unfold(on) { Column(Modifier.fillMaxWidth().padding(46.dp, 0.dp, 16.dp, 6.dp)) { val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { if (r.saved == null) focus.requestFocus() }
                    Field("Word", r.word, most = 24, focus = focus) { r.word = it; if (it.isNotEmpty() && taken(r) == null) { r.saved = it; save() } }
                    if (r.word.isNotEmpty()) taken(r)?.let { T(if (it in away) "This word is in the archive" else "This word is already there", 15, C.rate, modifier = Modifier.padding(top = 6.dp)) }
                    Field("Subtitle", r.hint, most = 40, last = true) { r.hint = it; save() }
                    if (r.saved == null) Spacer(Modifier.height(10.dp))
                    else Row(Modifier.heightIn(52.dp).tap { close(); rows.remove(r); away.add(0, r); save() }.padding(end = 16.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_archive, 22); T("Archive", 17, weight = W6) }
                } }
            }
        } }
        Row(Modifier.fillMaxWidth().heightIn(58.dp).border(1.5.dp, C.edge, RoundedCornerShape(18.dp)).tap { close(); Word((rows + away).maxOfOrNull { it.id }.let { (it ?: 0) + 1 }, null, "").let { rows.add(it); open = it } }, Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Ic(R.drawable.ic_plus, 18); T("New word", 17, weight = W6) }
        if (away.isNotEmpty()) T("Archive", 20, weight = W6, modifier = Modifier.padding(top = 18.dp, bottom = 2.dp).asTitle())
        away.forEach { r -> key(r) { Row(Modifier.fillMaxWidth().heightIn(64.dp).background(C.tile, RoundedCornerShape(18.dp)).padding(18.dp, 9.dp, 9.dp, 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(r.word, 18, C.mut, W6, height = 1.2); if (r.hint.isNotEmpty()) T(r.hint, 15, C.faint, height = 1.25, modifier = Modifier.padding(top = 3.dp)) }
            Small("Bring back", label = "Bring back ${r.word}") { close(); away.remove(r); rows.add(r); save() }
        } } }
    }
}
