package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.LocalDate

data class Filters(val ratings: Set<Rating> = emptySet(), val brewers: Set<Brewer> = emptySet(), val grinders: Set<Grinder> = emptySet(), val countries: Set<String> = emptySet()) {
    fun fits(b: BrewRow, country: String) = (ratings.isEmpty() || b.rating in ratings) && (brewers.isEmpty() || b.brewer in brewers) && (grinders.isEmpty() || b.grinder in grinders) && (countries.isEmpty() || country in countries)
    val any get() = brewers.isNotEmpty() || grinders.isNotEmpty() || countries.isNotEmpty()
}
private fun <X> Set<X>.flip(x: X) = if (x in this) this - x else this + x
private fun Library.hits(f: Filters) = brews.filter { f.fits(it, coffee(it.coffeeId)?.coffee?.country.orEmpty()) }

@OptIn(ExperimentalLayoutApi::class)
@Composable fun BrewsPage(lib: Library, f: Filters, today: LocalDate, room: Dp, set: (Filters) -> Unit, filter: () -> Unit, coffee: (Long) -> Unit, brew: (Long) -> Unit) = Column(Modifier.fillMaxSize()) {
    TopBar("Brews") { Ratings(f.ratings) { set(f.copy(ratings = f.ratings.flip(it))) }; Chip(null, R.drawable.ic_filter, "Filter", onClick = filter) }
    if (f.any) FlowRow(Modifier.fillMaxWidth().padding(18.dp, 0.dp, 18.dp, 6.dp), Arrangement.spacedBy(7.dp), Arrangement.spacedBy(7.dp)) {
        @Composable fun one(s: String, n: Filters) = Row(Modifier.background(C.ink, RoundedCornerShape(11.dp)).tap("Without $s") { set(n) }.padding(12.dp, 7.dp, 10.dp, 7.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { T(s, 15, C.dark, W5); Ic(R.drawable.ic_cross, 13, C.dark) }
        f.brewers.forEach { one(it.title, f.copy(brewers = f.brewers - it)) }; f.grinders.forEach { one(it.title, f.copy(grinders = f.grinders - it)) }; f.countries.forEach { one(it, f.copy(countries = f.countries - it)) }
    }
    val l = remember(lib, f, today) { lines(lib.hits(f), lib.coffees.associate { it.coffee.id to it.coffee.name }, today, false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room)) {
        if (l.isEmpty() && lib.loaded) item { T("No brews", 19, C.mut, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 90.dp)) }
        items(l, { it.key }) { LineView(it, today, coffee, brew) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun FilterPage(lib: Library, f: Filters, set: (Filters) -> Unit, back: () -> Unit) = Column(Modifier.fillMaxSize()) {
    BackBar(back, if (f.any) "Clear" else null) { set(Filters(f.ratings)) }; val n = lib.hits(f).size
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(9.dp)) {
        @Composable fun head(s: String) = T(s, 21, weight = W6, modifier = Modifier.padding(top = 8.dp))
        @Composable fun opt(icon: Int, s: String, on: Boolean, m: Modifier, tap: () -> Unit) = Row(m.heightIn(66.dp).background(if (on) C.ink else C.tile, RoundedCornerShape(18.dp)).tap(selected = on, onClick = tap).padding(11.dp, 9.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) { val c = if (on) C.dark else C.ink; Ic(icon, 36, c); T(s, 16, c, W5, height = 1.18) }
        head("Brewer"); Pairs(Brewer.entries.filter { x -> lib.brews.any { it.brewer == x } }) { x, m -> opt(x.icon, x.title, x in f.brewers, m) { set(f.copy(brewers = f.brewers.flip(x))) } }
        head("Grinder"); Pairs(Grinder.entries.filter { x -> lib.brews.any { it.grinder == x } }) { x, m -> opt(x.icon, x.title, x in f.grinders, m) { set(f.copy(grinders = f.grinders.flip(x))) } }
        val c = lib.coffees.filter { it.brews.isNotEmpty() && it.coffee.country.isNotBlank() }.map { it.coffee.country }.distinct().sorted()
        if (c.isNotEmpty()) { head("Country"); FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) { c.forEach { Small(it, chosen = it in f.countries, color = C.tile, size = 17) { set(f.copy(countries = f.countries.flip(it))) } } } }
    }
    Big(if (n == 0) "No brews" else "Show $n ${if (n == 1) "brew" else "brews"}", Modifier.fillMaxWidth().padding(18.dp, 10.dp, 18.dp, 18.dp), enabled = n > 0, onClick = back)
}

private val HINTS = mapOf("Sour" to "like lemon", "Bitter" to "like burnt toast", "Dry" to "like strong tea", "Weak" to "watery", "Strong" to "too intense", "Flat" to "little flavour")
interface BrewPageActions { fun back(); fun coffee(); fun rate(r: Rating); fun taste(words: List<String>, note: String); fun newWord(w: String) }

/** One brew. Rating, words and note can be changed; an unrated one opens ready to be rated. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun BrewPage(b: BrewRow, name: String, words: List<String>, today: LocalDate, edit0: Boolean, linked0: Boolean, on: BrewPageActions) = Column(Modifier.fillMaxSize().imePadding()) {
    // not another one while the page goes away, or everything jumps
    val linked = remember { linked0 }
    var edit by remember { mutableStateOf(edit0) }; val open = edit || b.rating == null
    BackBar(on::back, if (b.rating != null) (if (edit) "Done" else "Edit") else null) { edit = !edit }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp)) {
        Row(if (linked) Modifier.tap(onClick = on::coffee) else Modifier, verticalAlignment = Alignment.CenterVertically) { T(name, 25, weight = W6, height = 1.14, modifier = Modifier.weight(1f, false).padding(top = 2.dp, bottom = 12.dp)); if (linked) Ic(R.drawable.ic_right, 24, C.off, Modifier.padding(bottom = 8.dp)) }
        if (open) {
            T(b.date.dayName(today).replaceFirstChar(Char::uppercase), 17, C.mut, modifier = Modifier.padding(bottom = 14.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) { Rating.entries.forEach { r -> Column(Modifier.weight(1f).background(if (b.rating == r) C.chosen else C.tile, RoundedCornerShape(18.dp)).tap(selected = b.rating == r) { edit = true; on.rate(r) }.padding(0.dp, 14.dp, 0.dp, 11.dp), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) { Circle(r, 34); T(r.name, 18, weight = W6) } } }
            if (b.rating != null) {
                Spacer(Modifier.height(12.dp)); Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Pairs((words + b.words).distinct()) { w, m -> val c = w in b.words
                    Column(m.heightIn(50.dp).background(if (c) C.ink else C.tile, RoundedCornerShape(14.dp)).tap(selected = c) { on.taste(if (c) b.words - w else b.words + w, b.note) }.padding(14.dp, 9.dp), Arrangement.Center) { T(w, 17, if (c) C.dark else C.ink, W5, height = 1.15); HINTS[w]?.let { T(it, 14, if (c) Color55 else Color(0xFFA3A1A5), modifier = Modifier.padding(top = 2.dp)) } } } }
                WordInput("Your own word") { w -> val known = words.find { it.equals(w, true) } ?: w.also(on::newWord); if (known !in b.words) on.taste(b.words + known, b.note) }
                Field("Note", b.note, Modifier.padding(top = 4.dp), single = false) { on.taste(b.words, it) }
            }
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Circle(b.rating, 34); T(b.rating!!.name, 30, weight = W6, modifier = Modifier.weight(1f)); T(b.date.dayName(today), 17, C.mut) }
            if (b.words.isNotEmpty()) FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { b.words.forEach { Box(Modifier.background(C.ink, RoundedCornerShape(12.dp)).padding(14.dp, 6.dp)) { T(it, 18, C.dark, W6) } } }
            if (b.note.isNotEmpty()) T(b.note, 19, height = 1.35, modifier = Modifier.padding(top = 13.dp))
        }
        Column(Modifier.padding(0.dp, 20.dp, 0.dp, 18.dp), Arrangement.spacedBy(9.dp)) {
            @Composable fun gear(s: String, pic: @Composable () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) { pic(); T(s, 17, weight = W5) }
            gear(b.brewer.title) { Ic(b.brewer.icon, 34) }; gear(b.grinder.title) { Ic(b.grinder.icon, 34) }; gear(b.profile.name) { ProfilePicture(b.profile, 34, 34) }
            b.ageDays?.let { gear(age(it)!! + if (b.wasFrozen) ", was frozen" else "") { Ic(if (b.wasFrozen) R.drawable.ic_flake else R.drawable.ic_step_bean, 26, if (b.wasFrozen) C.ice else C.soft, Modifier.padding(4.dp)) } }
        }
        // what wasn't measured isn't shown as if it were
        val cells = listOfNotNull(Triple(grams(b.dose), "g", "beans"), Triple(b.grindText, "", "grind"), Triple(clock(b.seconds), "", "time"), b.mixed?.let { Triple("$it", "%", "TWW") }, b.kettle?.let { Triple("$it", "°C", "kettle") }, Triple("${wholeGrams(b.tenths)}", "g", if (b.atLeast) "at least" else "water"))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { cells.chunked(3).forEach { r -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            r.forEach { (v, u, l) -> Column(Modifier.weight(1f).background(C.card, RoundedCornerShape(16.dp)).padding(12.dp, 11.dp, 8.dp, 10.dp)) { T(unit(v, u, 15.sp), 25, weight = W5, font = Mono, height = 1.1, spacing = -.05, lines = 1); T(l, 14, C.mut) } }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) }
        } } }
        val lines = pourLines(b.profile, b.pours, b.seconds); if (lines.isNotEmpty()) { Spacer(Modifier.height(18.dp)); PourTable(lines, 9.dp) }
    }
}
private val Color55 = androidx.compose.ui.graphics.Color(0xFF55535A)
private fun Color(v: Long) = androidx.compose.ui.graphics.Color(v)
