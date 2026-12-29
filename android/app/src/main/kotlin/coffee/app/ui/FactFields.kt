package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import coffee.core.*
import kotlinx.coroutines.launch


/** Everything that can be known about a coffee besides its name. What has a list is picked, metres and points are numbers. */
@Composable fun FactFields(get: (Info) -> String, set: (Info, String) -> Unit, decaf: Boolean, isDecaf: () -> Unit, pick: (Info) -> Unit) {
    Field("Taste", get(Info.Taste)) { set(Info.Taste, it) }; Picked(Info.MainTaste.title, get(Info.MainTaste), Modifier.fillMaxWidth()) { pick(Info.MainTaste) }
    // the details can take a few lines
    Picked(Info.Process.title, get(Info.Process), Modifier.fillMaxWidth()) { pick(Info.Process) }; Field(Info.ProcessDetails.title, get(Info.ProcessDetails)) { set(Info.ProcessDetails, it) }
    Pairs(Info.BEANS - Info.Process - Info.ProcessDetails + Info.Decaf, { it in Info.WIDE }) { i, m -> when (i) {
        Info.Decaf -> Check("Decaf", decaf, m, isDecaf)
        Info.Country, Info.Region, Info.Variety, Info.Roaster, Info.RoastedFor -> Picked(i.title, get(i), m) { pick(i) }
        Info.Altitude -> Metres(get(i), m) { set(i, it) }
        Info.Score -> Field(i.title, get(i), m, keep = { x -> x.replace(',', '.').filter { it.isDigit() || it == '.' }.take(5) }) { set(i, it) }
        else -> Field(i.title, get(i), m) { set(i, it) }
    } }
}
/** One number, or two for a range. */
@Composable private fun Metres(value: String, modifier: Modifier, set: (String) -> Unit) = Column(modifier.padding(top = 9.dp)) {
    var own by remember { mutableStateOf<String?>(null) }; val v = own ?: value; val a = v.substringBefore('-'); val z = v.substringAfter('-', ""); val style = TextStyle(C.ink, 18.sp, W6, fontFamily = Letters, lineHeight = 21.6.sp)
    @Composable fun one(t: String, name: String, hint: String, put: (String) -> Unit) = BasicTextField(t, { x -> put(x.filter(Char::isDigit).take(4)) }, Modifier.width(IntrinsicSize.Min).semantics { contentDescription = name }, textStyle = style, cursorBrush = SolidColor(C.ink), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)) { inner -> Box(Modifier.heightIn(23.dp).widthIn(30.dp)) { if (t.isEmpty()) BasicText(hint, style = style.copy(C.off)); inner() } }
    fun change(x: String, y: String) { val n = if (y.isEmpty()) x else "$x-$y"; if (n != v) { own = n; set(n) } }
    T("Altitude", 14, C.mut)
    Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 9.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { one(a, "Altitude", "Add") { change(it, z) }; if (a.length >= 3) { T("–", 18, if (z.isEmpty()) C.off else C.ink, W6); one(z, "Altitude up to", "to") { change(a, it) }; T("m", 16, C.mut) } }
    Rule()
}

/** Picks one fact on a page of its own. A roaster is one of those from before, or a new one. */
@Composable fun PickFact(i: Info, value: String, country: String, had: List<String>, set: (String) -> Unit, /** Not if nobody picked it. */ clear: Boolean = true, back: () -> Unit) = if (i == Info.Roaster) PickName("roaster", value, had, set, back = back) else PickListed(i, value, country, had, set, clear, back)
/** The whole list on one page, what the library already has comes first. Regions go from A to Z, everything else is in boxes. */
@Composable private fun PickListed(i: Info, value: String, country: String, had: List<String>, set: (String) -> Unit, clear: Boolean, back: () -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
    BackHandler(onBack = back); val many = i == Info.Variety; val chosen = if (many) value.split(", ").filter { it.isNotEmpty() } else listOf(value).filter { it.isNotEmpty() }
    val all = remember(i, country) { Facts.options(i, country).orEmpty() }; val first = remember(i) { (chosen + had.filter { i == Info.Region || it in all }).distinct() }; var find by remember { mutableStateOf("") }; val p = plain(find.trim())
    fun tap(x: String) { if (many) set((if (x in chosen) chosen - x else chosen + x).joinToString()).also { find = "" } else { set(x); back() } }
    BackBar(back, if (chosen.isEmpty() || !clear) null else "Clear") { set("") }
    val az = i == Info.Region && p.isEmpty(); val letters = remember(all) { all.groupBy { plain(it).first().uppercaseChar() } }; val scroll = rememberScrollState(); val at = remember(all) { mutableMapOf<Char, Int>() }; val scope = rememberCoroutineScope()
    Column(Modifier.padding(horizontal = 18.dp)) { Title(i.title)
        if (all.size > 12 || i == Info.Region) Search(find) { find = it } }
    Row(Modifier.weight(1f)) {
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(start = 18.dp, end = if (az && all.size > RAIL) 4.dp else 18.dp, bottom = 24.dp)) {
            if (az) {
                val top = (first + (chosen - first.toSet())); if (top.isNotEmpty()) Rows(top, chosen, ::tap)
                letters.forEach { (l, names) -> Row(Modifier.fillMaxWidth().onGloballyPositioned { at[l] = it.positionInParent().y.toInt() }.padding(bottom = 12.dp)) { T("$l", 18, C.off, W6, Modifier.width(30.dp).padding(top = 16.dp)); Column(Modifier.weight(1f)) { names.forEachIndexed { k, x -> if (k > 0) Rule(); PickRow(x, "", x in chosen, 54) { tap(x) } } } } }
            } else {
                fun fits(x: String): Boolean { return Facts.finds(i, x, find) }
                var none = true
                if (i == Info.Region) { val l = (first + chosen + all).distinct().filter(::fits).sortedBy { !plain(it).startsWith(p) }; none = l.isEmpty()
                    // one that's missing can be added
                    val own = if (p.length > 2 && l.none { plain(it) == p }) Facts.fix(i, find, country)?.takeIf { it !in l } else null; if (own != null) none = false; if (!none) Rows(l + listOfNotNull(own), chosen, ::tap)
                } else { val groups = Facts.groups(i); val big = groups.size > 1
                    if (p.isEmpty() && big && first.isNotEmpty()) Boxed("Used before", (first + chosen).distinct(), i, chosen, ::tap)
                    groups.forEach { (name, l) -> val x = l.filter(::fits); if (x.isNotEmpty()) { none = false; Boxed(name, x, i, chosen, ::tap) } }
                    // written differently: "geisha" finds Gesha
                    if (none) Facts.fix(i, find, country)?.let { x -> none = false; Boxed("", x.split(", "), i, chosen, ::tap) }
                }
                if (none) Nothing()
            }
        }
        if (az && all.size > RAIL) Rail(letters.keys.toList()) { l -> scope.launch { scroll.scrollTo(at[l] ?: 0) } }
    }
    if (many) Big("Done", Modifier.fillMaxWidth().padding(18.dp, 10.dp, 18.dp, 18.dp), onClick = back)
}
/** Instead of the list, when nothing on it fits. */
@Composable fun Nothing() = T("Not on the list", 17, C.mut, modifier = Modifier.padding(vertical = 18.dp))
/** Above a long list: only what fits is left of it while something is typed. */
@Composable fun Search(typed: String, set: (String) -> Unit) = BasicTextField(typed, { set(it.take(40)) }, Modifier.fillMaxWidth().padding(bottom = 14.dp).semantics { contentDescription = "Search" }, textStyle = TextStyle(C.ink, 18.sp, W5, fontFamily = Letters), cursorBrush = SolidColor(C.ink), singleLine = true, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done)) { inner ->
    Box(Modifier.fillMaxWidth().height(52.dp).background(C.tile, corner(14)).padding(horizontal = 16.dp), Alignment.CenterStart) { if (typed.isEmpty()) T("Search", 18, C.off, W5); inner() } }
/** A shop or a roaster, [what] says which: one of those there [had] been, or a new one. [page]: whose website was read, a shop needn't be that one. */
@Composable fun PickName(what: String, value: String, had: List<String>, set: (String) -> Unit, page: String = "", back: () -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
    BackHandler(onBack = back); val all = (listOf(value).filter { it.isNotEmpty() } + had).distinct() - page; fun pick(x: String) { set(x); back() }
    BackBar(back, if (value.isEmpty()) null else "Clear") { set(""); back() }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) { Title(what.replaceFirstChar(Char::uppercase), below = 4.dp)
        WordInput("New $what", 60) { x -> pick((all + page).firstOrNull { plain(it) == plain(x) } ?: x) }; Spacer(Modifier.height(22.dp))
        @Composable fun part(name: String, l: List<String>) { if (l.isNotEmpty()) { T(name, 21, weight = W6, modifier = Modifier.padding(bottom = 10.dp).asTitle()); Rows(l, listOf(value), ::pick) } }
        part("From the website", listOf(page).filter { it.isNotEmpty() }); part("Your ${what}s", all)
    }
}
/** Fewer than this are seen without jumping. */
private const val RAIL = 20
@Composable private fun Rows(l: List<String>, chosen: List<String>, tap: (String) -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 22.dp).background(C.tile, corner(18)).padding(horizontal = 15.dp, vertical = 3.dp)) { l.forEachIndexed { k, x -> if (k > 0) Rule(); PickRow(x, "", x in chosen, 54) { tap(x) } } }
@Composable private fun Boxed(name: String, l: List<String>, i: Info, chosen: List<String>, tap: (String) -> Unit) {
    if (name.isNotEmpty()) T(name, 21, weight = W6, modifier = Modifier.padding(bottom = 10.dp).semantics { heading() })
    val wide = l.any { it.length > 16 && i != Info.Country } || l.size < 4 && i != Info.Country && i != Info.Variety
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp).background(C.tile, corner(18)).padding(horizontal = 15.dp, vertical = 4.dp)) {
        l.chunked(if (wide) 1 else 2).forEachIndexed { k, two -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(16.dp)) { two.forEach { x -> Column(Modifier.weight(1f).fillMaxHeight()) { if (k > 0) Rule(); PickRow(x, if (i == Info.Country) Facts.flag(x) else "", x in chosen, 52, if (i == Info.MainTaste) C.tastes[TasteGroup.of(x)] else null) { tap(x) } } }; if (two.size == 1 && !wide) Spacer(Modifier.weight(1f)) } }
    }
}
@Composable private fun PickRow(x: String, flag: String, on: Boolean, high: Int, /** Of its card. */ color: Color? = null, tap: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(high.dp).tap(onClick = tap).semantics { selected = on }.padding(vertical = 6.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
    if (flag.isNotEmpty()) FixedText { T(flag, 23, modifier = Modifier.clearAndSetSemantics { }) }
    if (color != null) Box(Modifier.padding(end = 4.dp).size(26.dp).background(color, corner(8)))
    T(x, 17, weight = if (on) W6 else W5, modifier = Modifier.weight(1f), height = 1.15); if (on) Box(Modifier.size(20.dp).ticked(true))
}
/** Slide or tap to jump to a letter. */
@Composable private fun Rail(letters: List<Char>, go: (Char) -> Unit) { val to by rememberUpdatedState(go)
    FixedText { Column(Modifier.width(40.dp).fillMaxHeight().padding(vertical = 8.dp).semantics { contentDescription = "Letters" }.pointerInput(letters) { awaitEachGesture { var c: PointerInputChange? = awaitFirstDown(); while (c != null && c.pressed) { to(letters[(c.position.y / size.height * letters.size).toInt().coerceIn(letters.indices)]); c.consume(); val id = c.id; c = awaitPointerEvent().changes.firstOrNull { it.id == id } } } }) {
        letters.forEach { Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { T("$it", 13, C.mut, W5) } } } }
}
