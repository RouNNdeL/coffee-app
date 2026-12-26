package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import coffee.app.data.Library
import coffee.core.*

private val FACTS = listOf(Info.Country, Info.Region, Info.Farm, Info.Process, Info.Variety, Info.Altitude, Info.Harvest, Info.Score, Info.Roaster, Info.RoastedFor)
val Info.label get() = when (this) { Info.Farm -> "Farm or station"; Info.RoastedFor -> "Roasted for"; Info.Score -> "Q score"; else -> name }

/** Everything that can be known about a coffee besides its name. What has a list is picked, metres and points are numbers. */
@Composable fun FactFields(get: (Info) -> String, set: (Info, String) -> Unit, pick: (Info) -> Unit) {
    Field("Taste", get(Info.Taste)) { set(Info.Taste, it) }
    Pairs(FACTS) { i, m -> when (i) {
        Info.Country, Info.Region, Info.Process, Info.Variety, Info.RoastedFor -> Picked(i.label, get(i), m) { pick(i) }
        Info.Altitude -> Metres(get(i), m) { set(i, it) }
        Info.Score -> Field(i.label, get(i), m, keep = { x -> x.replace(',', '.').filter { it.isDigit() || it == '.' }.take(5) }) { set(i, it) }
        else -> Field(i.label, get(i), m) { set(i, it) }
    } }
}
@Composable private fun Picked(label: String, value: String, modifier: Modifier, tap: () -> Unit) = Column(modifier.tap(onClick = tap).padding(top = 9.dp)) {
    T(label, 14, C.mut); T(value.ifEmpty { "Add" }, 18, if (value.isEmpty()) C.off else C.ink, W6, Modifier.padding(top = 2.dp, bottom = 9.dp), height = 1.2); Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
}
/** One number, or two for a range. */
@Composable private fun Metres(value: String, modifier: Modifier, set: (String) -> Unit) = Column(modifier.padding(top = 9.dp)) {
    var own by remember { mutableStateOf<String?>(null) }; val v = own ?: value; val a = v.substringBefore('-'); val z = v.substringAfter('-', ""); val style = TextStyle(C.ink, 18.sp, W6, fontFamily = Geist, lineHeight = 21.6.sp)
    @Composable fun one(t: String, name: String, hint: String, put: (String) -> Unit) = BasicTextField(t, { x -> put(x.filter(Char::isDigit).take(4)) }, Modifier.width(IntrinsicSize.Min).semantics { contentDescription = name }, textStyle = style, cursorBrush = SolidColor(C.ink), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)) { inner -> Box(Modifier.heightIn(23.dp).widthIn(30.dp)) { if (t.isEmpty()) BasicText(hint, style = style.copy(C.off)); inner() } }
    fun change(x: String, y: String) { val n = if (y.isEmpty()) x else "$x-$y"; if (n != v) { own = n; set(n) } }
    T("Altitude", 14, C.mut)
    Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 9.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { one(a, "Altitude", "Add") { change(it, z) }; if (a.length >= 3) { T("–", 18, if (z.isEmpty()) C.off else C.ink, W6); one(z, "Altitude up to", "to") { change(a, it) }; T("m", 16, C.mut) } }
    Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
}

/** The whole list on one page. What's chosen and what the library already has comes first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun PickFact(i: Info, value: String, country: String, had: List<String>, set: (String) -> Unit, back: () -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
    BackHandler(onBack = back); val many = i == Info.Variety; val chosen = if (many) value.split(", ").filter { it.isNotEmpty() } else listOf(value).filter { it.isNotEmpty() }
    val all = remember(i, country) { Facts.options(i, country).orEmpty() }; val first = remember(i) { (chosen + had.filter { i == Info.Region || it in all }).distinct() }; var find by remember { mutableStateOf("") }; val p = plain(find.trim())
    fun tap(x: String) { if (many) set((if (x in chosen) chosen - x else chosen + x).joinToString()).also { find = "" } else { set(if (x in chosen) "" else x); back() } }
    BackBar(back, if (chosen.isEmpty()) null else "Clear") { set("") }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Title(i.label)
        if (all.size > 12 || i == Info.Region) BasicTextField(find, { find = it.take(40) }, Modifier.fillMaxWidth().semantics { contentDescription = "Search" }, textStyle = TextStyle(C.ink, 18.sp, W5, fontFamily = Geist), cursorBrush = SolidColor(C.ink), singleLine = true, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done)) { inner ->
            Box(Modifier.fillMaxWidth().height(52.dp).border(1.dp, Color(0xFF3A3A40), RoundedCornerShape(14.dp)).padding(horizontal = 15.dp), Alignment.CenterStart) { if (find.isEmpty()) T("Search", 18, C.off, W5); inner() } }
        @Composable fun chips(l: List<String>) = FlowRow(Modifier.fillMaxWidth().padding(vertical = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { l.forEach { x -> Small(x, chosen = x in chosen, color = C.tile, size = 17) { tap(x) } } }
        fun fits(x: String): Boolean { return p.isEmpty() || p in plain(x) }
        val a = (first + (chosen - first.toSet())).filter(::fits); val z = all.filter { it !in a && fits(it) }.let { l -> if (p.isEmpty()) l else l.sortedBy { !plain(it).startsWith(p) } }
        if (a.isNotEmpty()) chips(a); if (a.isNotEmpty() && z.isNotEmpty()) Box(Modifier.fillMaxWidth().height(1.dp).background(C.line)); if (z.isNotEmpty()) chips(z)
        // written differently, "geisha" finds Gesha; a region that's missing can be added
        if (a.isEmpty() && z.isEmpty()) { val x = Facts.fix(i, find, country); if (x != null) chips(listOf(x)) else T("Not on the list", 17, C.mut, modifier = Modifier.padding(vertical = 18.dp)) } else if (i == Info.Region && p.length > 2 && (a + z).none { plain(it) == p }) Facts.fix(i, find, country)?.takeIf { it !in a && it !in z }?.let { chips(listOf(it)) }
    }
    if (many) Big("Done", Modifier.fillMaxWidth().padding(18.dp, 10.dp, 18.dp, 18.dp), onClick = back)
}
/** What the library's coffees have there, the most used first. */
fun Library.had(i: Info, country: String): List<String> = coffees.filter { i != Info.Region || country.isEmpty() || it.coffee.country == country }.flatMap { v -> if (i == Info.Variety) v.coffee.variety else listOf(v.coffee.fact(i)) }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(8)
