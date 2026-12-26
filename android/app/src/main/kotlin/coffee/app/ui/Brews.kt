package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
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
interface BrewPageActions { fun back(); fun coffee(); fun rate(r: Rating); fun taste(words: List<String>, note: String); fun newWord(w: String); fun correct(change: (BrewRow) -> BrewRow); fun delete(beansBack: Boolean) }

/** One brew. Edit changes how it was and what it was made with. What the scale measured stays. An unrated one opens ready to be rated. [beans]: what it took off the bags. */
@Composable fun BrewPage(b: BrewRow, lib: Library, today: LocalDate, edit0: Boolean, linked0: Boolean, beans: Int, on: BrewPageActions) {
    // not another one while the page goes away, or everything jumps
    val linked = remember { linked0 }; val name = lib.coffee(b.coffeeId)?.coffee?.name.orEmpty()
    var edit by remember { mutableStateOf(edit0) }; var pick by remember { mutableIntStateOf(-1) }; var ask by remember { mutableStateOf(false) }; val scroll = rememberScrollState()
    var button by remember { mutableStateOf(Rect.Zero) }; var page by remember { mutableStateOf<LayoutCoordinates?>(null) }; val focus = LocalFocusManager.current
    // changed by mistake and back again: the grind and the profile are what they were
    val grinds = remember { mutableMapOf<Grinder, Int>() }; val pours = remember { arrayOf<Profile?>(null) }
    // came to rate it: Back leaves the page, not only the editing
    var rating by remember { mutableStateOf(edit0) }; BackHandler(edit && !rating) { edit = false }
    if (pick >= 0) { BackHandler { pick = -1 }
        PickPage(pick, b.brewer, b.grinder, b.profile, lib, Picks({ x -> if (b.brewer.pourOver && !b.profile.free) pours[0] = b.profile; val was = pours[0]
            on.correct { it.copy(brewer = x, profile = if (!x.pourOver && !it.profile.free) lib.profiles.find { p -> p.free } ?: Profile(0, emptyList()) else if (x.pourOver && !it.brewer.pourOver && was != null) was else it.profile) }
        }, { x -> if (x != b.grinder) { grinds[b.grinder] = b.grind; val n = grinds[x] ?: lib.start(b.coffeeId, b.brewer, x)?.grind ?: x.scale.start; on.correct { it.copy(grinder = x, grind = n) } } }, { p -> pours[0] = null; on.correct { it.copy(profile = p) } })) { pick = -1 }
        return
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { page = it }) {
        Column(Modifier.fillMaxSize().imePadding()) {
            if (edit && !rating) Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), Arrangement.End) { Box(Modifier.height(58.dp).widthIn(70.dp).tap { edit = false }, Alignment.CenterEnd) { T("Done", 17, weight = W5) } }
            else BackBar(on::back, if (edit) "Done" else "Edit") { edit = !edit; rating = false }
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(18.dp, 0.dp, 18.dp, 18.dp)) {
                Row(if (linked && !edit) Modifier.tap(onClick = on::coffee) else Modifier, verticalAlignment = Alignment.CenterVertically) { T(name, 25, weight = W6, height = 1.14, modifier = Modifier.weight(1f, false).padding(top = 2.dp, bottom = 12.dp)); if (linked && !edit) Ic(R.drawable.ic_right, 24, C.off, Modifier.padding(bottom = 8.dp)) }
                if (edit || b.rating == null) {
                    T(b.date.dayName(today).replaceFirstChar(Char::uppercase), 17, C.mut, modifier = Modifier.padding(bottom = 14.dp))
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) { Rating.entries.forEach { r -> Column(Modifier.weight(1f).background(if (b.rating == r) C.chosen else C.tile, RoundedCornerShape(18.dp)).tap(selected = b.rating == r) { if (!edit) { edit = true; rating = true }; on.rate(r) }.padding(0.dp, 14.dp, 0.dp, 11.dp), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) { Circle(r, 34); T(r.name, 18, weight = W6) } } }
                }
                if (edit) { Taste(b, lib.settings.words, on); Made(b, on) { focus.clearFocus(); pick = it }
                    Row(Modifier.padding(top = 26.dp).fillMaxWidth().heightIn(58.dp).onGloballyPositioned { c -> page?.takeIf { it.isAttached }?.let { button = it.localBoundingBoxOf(c) } }.background(C.goneTile, RoundedCornerShape(16.dp)).tap { focus.clearFocus(); ask = true }, Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Ic(R.drawable.ic_bin, 24, C.gone); T("Delete brew", 18, C.gone, W6) }
                } else Facts(b, today)
            }
        }
        if (ask) Hanging(button, { ask = false }, wide = true) { Column(Modifier.padding(14.dp, 20.dp, 14.dp, 10.dp)) {
            T("Delete this brew?", 22, weight = W6, modifier = Modifier.padding(horizontal = 6.dp)); T("${b.rating?.name ?: "Not rated"}, ${b.date.dayName(today)}", 16, C.mut, modifier = Modifier.padding(6.dp, 3.dp, 6.dp, 10.dp))
            @Composable fun way(s: String, right: String?, back: Boolean) = Row(Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(60.dp).background(C.chosen, RoundedCornerShape(15.dp)).tap { ask = false; on.delete(back) }.padding(16.dp, 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(s, 17, weight = W6); if (right != null) T(right, 20, weight = W5, font = Mono, lines = 1) }
            if (beans > 0) { way("Put beans back", "+${grams(beans)} g", true); way("Beans used", null, false) } else way("Delete", null, false)
            Box(Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(52.dp).tap { ask = false }, Alignment.Center) { T("Cancel", 17, weight = W5) }
        } }
    }
}
@Composable private fun Taste(b: BrewRow, words: List<String>, on: BrewPageActions) {
    Spacer(Modifier.height(12.dp)); Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Pairs((words + b.words).distinct()) { w, m -> val c = w in b.words
        Column(m.heightIn(50.dp).background(if (c) C.ink else C.tile, RoundedCornerShape(14.dp)).tap(selected = c) { on.taste(if (c) b.words - w else b.words + w, b.note) }.padding(14.dp, 9.dp), Arrangement.Center) { T(w, 17, if (c) C.dark else C.ink, W5, height = 1.15); HINTS[w]?.let { T(it, 14, if (c) Color55 else Color(0xFFA3A1A5), modifier = Modifier.padding(top = 2.dp)) } } } }
    WordInput("Your own word") { w -> val known = words.find { it.equals(w, true) } ?: w.also(on::newWord); if (known !in b.words) on.taste(b.words + known, b.note) }
    Field("Note", b.note, Modifier.padding(top = 4.dp), single = false) { on.taste(b.words, it) }
}
/** What was set by hand or can be wrong: gear, grind, water and kettle. */
@Composable private fun Made(b: BrewRow, on: BrewPageActions, pick: (Int) -> Unit) = Column(Modifier.padding(top = 26.dp).fillMaxWidth().background(C.tile, RoundedCornerShape(20.dp)).padding(14.dp, 4.dp)) {
    @Composable fun line() = Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
    @Composable fun gear(s: String, what: Int, pic: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(62.dp).tap { pick(what) }, Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { pic(); T(s, 17, weight = W5, modifier = Modifier.weight(1f)); Ic(R.drawable.ic_right, 20, C.off) }
    @Composable fun number(label: String, value: String?, u: String, add: () -> Unit, by: (Int) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(62.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        T(label, 17, weight = W5, modifier = Modifier.weight(1f))
        if (value == null) Box(Modifier.heightIn(46.dp).widthIn(60.dp).tap("Add $label", onClick = add), Alignment.CenterEnd) { T("Add", 17, C.off, W6) }
        else { T(unit(value, u, 15.sp), 25, weight = W5, modifier = Modifier.padding(end = 5.dp).semantics { contentDescription = "$label $value $u".trim() }, font = Mono, spacing = -.05, lines = 1); Bit("−", "$label down") { by(-1) }; Bit("+", "$label up") { by(1) } }
    }
    gear(b.brewer.title, 0) { Ic(b.brewer.icon, 34) }; line(); gear(b.grinder.title, 1) { Ic(b.grinder.icon, 34) }; line()
    number("Grind", b.grindText, "", {}) { n -> on.correct { it.copy(grind = (it.grind + n).coerceIn(it.grinder.scale.range)) } }; line()
    gear(b.profile.name, 2) { ProfilePicture(b.profile, 34, 34) }; line()
    number("TWW", b.mixed?.toString(), "%", { on.correct { it.copy(mixed = it.strength) } }) { n -> on.correct { it.copy(mixed = ((it.mixed ?: it.strength) + n).coerceIn(0, 200)) } }; line()
    number("Kettle", b.kettle?.toString(), "°C", { on.correct { it.copy(kettle = it.target) } }) { n -> on.correct { it.copy(kettle = ((it.kettle ?: it.target) + n).coerceIn(20, 100)) } }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Facts(b: BrewRow, today: LocalDate) {
    if (b.rating != null) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Circle(b.rating, 34); T(b.rating.name, 30, weight = W6, modifier = Modifier.weight(1f)); T(b.date.dayName(today), 17, C.mut) }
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
private val Color55 = androidx.compose.ui.graphics.Color(0xFF55535A)
private fun Color(v: Long) = androidx.compose.ui.graphics.Color(v)
