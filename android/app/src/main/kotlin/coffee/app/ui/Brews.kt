package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.*

data class Filters(val ratings: Set<Rating> = emptySet(), val brewers: Set<Brewer> = emptySet(), val grinders: Set<Grinder> = emptySet(), val countries: Set<String> = emptySet()) {
    fun fits(b: BrewRow, country: String) = (ratings.isEmpty() || b.rating in ratings) && (brewers.isEmpty() || b.brewer in brewers) && (grinders.isEmpty() || b.grinder in grinders) && (countries.isEmpty() || country in countries)
    val any get() = brewers.isNotEmpty() || grinders.isNotEmpty() || countries.isNotEmpty()
}
private fun <X> Set<X>.flip(x: X) = if (x in this) this - x else this + x
private fun Library.hits(f: Filters, l: List<BrewRow> = brews) = l.filter { f.fits(it, coffee(it.coffeeId)?.coffee?.country.orEmpty()) }

@OptIn(ExperimentalLayoutApi::class)
/** The own brews. With [back] it's someone else's page, without what they cost. */
@Composable fun BrewsPage(lib: Library, f: Filters, today: LocalDate, room: Dp, set: (Filters) -> Unit, filter: () -> Unit, coffee: (Long) -> Unit, back: (() -> Unit)? = null, brew: (Long) -> Unit) = Column(Modifier.fillMaxSize()) {
    val tools: @Composable RowScope.() -> Unit = { Ratings(f.ratings) { set(f.copy(ratings = f.ratings.flip(it))) }; Chip(null, R.drawable.ic_filter, "Filter", onClick = filter) }
    if (back == null) TopBar("Brews", tools) else { Row(Modifier.fillMaxWidth().height(70.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { GoBack(back); Spacer(Modifier.weight(1f)); tools() }; Title(lib.name(lib.who), Modifier.padding(horizontal = 18.dp), 4.dp) }
    if (f.any) FlowRow(Modifier.fillMaxWidth().padding(18.dp, 0.dp, 18.dp, 6.dp), Arrangement.spacedBy(7.dp), Arrangement.spacedBy(7.dp)) {
        @Composable fun one(s: String, n: Filters) = Row(Modifier.background(C.button, corner(11)).tap("Without $s") { set(n) }.padding(12.dp, 7.dp, 10.dp, 7.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { T(s, 15, C.dark, W5); Ic(R.drawable.ic_cross, 13, C.dark) }
        f.brewers.forEach { one(it.title, f.copy(brewers = f.brewers - it)) }; f.grinders.forEach { one(it.title, f.copy(grinders = f.grinders - it)) }; f.countries.forEach { one(it, f.copy(countries = f.countries - it)) }
    }
    val l = remember(lib, f, today) { val own = lib.brews.associateBy { it.id }; val months = lib.hits(f, lib.all.map { own[it.id] ?: it }).groupBy { YearMonth.from(it.date) }
        lines(lib.hits(f), lib.coffees.associate { it.coffee.id to it.coffee.name }, today, false, Money.sign(lib.settings.currency)) { l -> if (back != null) null else lib.cost(if (lib.settings.everyone) months[YearMonth.from(l[0].date)].orEmpty() else l) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room)) {
        if (l.isEmpty() && lib.loaded) item { None("No brews", 90.dp) }
        items(l, { it.key }, { it::class }) { LineView(it, today, coffee, brew) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun FilterPage(lib: Library, f: Filters, set: (Filters) -> Unit, back: () -> Unit, /** To what others brewed. */ others: (() -> Unit)? = null) = Column(Modifier.fillMaxSize()) {
    BackBar(back, if (f.any) "Clear" else null) { set(Filters(f.ratings)) }; val n = lib.hits(f).size
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(9.dp)) {
        @Composable fun head(s: String) = T(s, 21, weight = W6, modifier = Modifier.padding(top = 8.dp).asTitle())
        @Composable fun opt(icon: Int, s: String, on: Boolean, m: Modifier, tap: () -> Unit) = Row(m.heightIn(66.dp).background(if (on) C.button else C.tile, corner(18)).tap(selected = on, onClick = tap).padding(11.dp, 9.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) { val c = if (on) C.dark else C.ink; Ic(icon, 36, c); T(s, 16, c, W5, height = 1.18) }
        head("Brewer"); Pairs(Brewer.entries.filter { x -> lib.brews.any { it.brewer == x } }) { x, m -> opt(x.icon, x.title, x in f.brewers, m) { set(f.copy(brewers = f.brewers.flip(x))) } }
        head("Grinder"); Pairs(Grinder.entries.filter { x -> lib.brews.any { it.grinder == x } }) { x, m -> opt(x.icon, x.title, x in f.grinders, m) { set(f.copy(grinders = f.grinders.flip(x))) } }
        val c = lib.coffees.filter { it.brews.isNotEmpty() && it.coffee.country.isNotBlank() }.map { it.coffee.country }.distinct().sorted()
        if (c.isNotEmpty()) { head("Country"); FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) { c.forEach { Small(it, selected = it in f.countries, color = C.tile, size = 17) { set(f.copy(countries = f.countries.flip(it))) } } } }
        val o = lib.others; if (others != null && o.isNotEmpty()) Row(Modifier.padding(top = 17.dp, bottom = 8.dp).fillMaxWidth().heightIn(58.dp).background(C.tile, corner(18)).tap(onClick = others).padding(14.dp, 8.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_people, 27, C.soft); T(if (o.size == 1) "${o[0].name}’s brews" else "Other people’s brews", 17, weight = W5, modifier = Modifier.weight(1f)); Ic(R.drawable.ic_right, 20, C.off) }
    }
    Big(if (n == 0) "No brews" else "Show $n ${if (n == 1) "brew" else "brews"}", Modifier.fillMaxWidth().padding(18.dp, 10.dp, 18.dp, 18.dp), enabled = n > 0, onClick = back)
}

interface BrewPageActions { fun back(); fun coffee(); fun rate(r: Rating); fun taste(words: List<Long>, note: String); /** One that was typed. */ fun word(w: String); fun correct(change: (BrewRow) -> BrewRow); fun delete(beansBack: Boolean); /** Someone else's becomes one of the own ones. */ fun join(); /** And isn't any more. */ fun leave() }

/** One brew. Edit changes how it was and what it was made with. What the scale measured stays. An unrated one opens ready to be rated. [beans]: what it took off the bags.
 * [lib]: the way whoever's list it's on sees it. It's only to look at on someone else's, [me] can join it there. A joined one has the own rating, the rest is up to who made it. */
@Composable fun BrewPage(b: BrewRow, lib: Library, today: LocalDate, edit0: Boolean, linked0: Boolean, beans: Int, me: Long, on: BrewPageActions) {
    // not another one while the page goes away, or everything jumps
    val theirs = lib.who != me; val joined = b.by != lib.who; val by = if (!joined) "" else ", by " + if (b.by == me) "you" else lib.name(b.by)
    val linked = remember { linked0 }; val name = lib.coffee(b.coffeeId)?.coffee?.name.orEmpty()
    var edit by remember { mutableStateOf(edit0) }; var pick by remember { mutableIntStateOf(-1) }; var ask by remember { mutableStateOf(false) }; val scroll = rememberScrollState()
    val focus = LocalFocusManager.current
    // changed by mistake and back again: the grind and the profile are what they were
    val grinds = remember { mutableMapOf<Grinder, Int>() }; val pours = remember { arrayOf<Profile?>(null) }
    // came to rate it: Back leaves the page, not only the editing
    var rating by remember { mutableStateOf(edit0) }; BackHandler(edit && !rating) { edit = false }
    if (pick >= 0) { BackHandler { pick = -1 }
        PickPage(pick, b.brewer, b.grinder, b.profile, lib, Picks({ x -> if (b.brewer.pourOver && !b.profile.free) pours[0] = b.profile; val was = pours[0]
            on.correct { it.copy(brewer = x, profile = if (x.pourOver && !it.brewer.pourOver && was != null) was else if (it.profile.fits(x)) it.profile else lib.profiles.fitting(x)) }
        }, { x -> if (x != b.grinder) { grinds[b.grinder] = b.grind; val n = grinds[x] ?: lib.start(b.coffeeId, b.brewer, x)?.grind ?: x.scale.start; on.correct { it.copy(grinder = x, grind = n) } } }, { p -> pours[0] = null; on.correct { it.copy(profile = p) } })) { pick = -1 }
        return
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding()) {
            if (edit && !rating) BackBar(null, "Done") { edit = false }
            else if (theirs) { val had = remember(lib, me) { lib.opinions(b.id, lib.who).any { it.person == me } }; if (b.by == me) BackBar(on::back) else BackBar(on::back, if (had) "Joined" else "Join", !had, on::join) }
            else BackBar(on::back, if (edit) "Done" else "Edit") { edit = !edit; rating = false }
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(18.dp, 0.dp, 18.dp, 18.dp)) {
                Row(if (linked && !edit) Modifier.tap(onClick = on::coffee) else Modifier, verticalAlignment = Alignment.CenterVertically) { Title(name, Modifier.weight(1f, false), 12.dp); if (linked && !edit) Ic(R.drawable.ic_right, 24, C.off, Modifier.padding(bottom = 8.dp)) }
                if (edit || b.rating == null) {
                    T(b.date.dayName(today).replaceFirstChar(Char::uppercase) + by, 17, C.mut, modifier = Modifier.padding(bottom = if (theirs) 0.dp else 14.dp))
                    if (!theirs) { pictures?.Rated(b.rating, lib.coffee(b.coffeeId)?.coffee?.taste.orEmpty(), Modifier.padding(bottom = 14.dp).fillMaxWidth().height(190.dp)); Rate(b.rating) { r -> if (!edit) { edit = true; rating = true }; on.rate(r) } }
                }
                if (edit) { Taste(b, lib.words, on::taste, on::word); if (!joined) Made(b, on) { focus.clearFocus(); pick = it }
                    Delete(if (joined) "Remove from my brews" else "Delete brew") { focus.clearFocus(); ask = true }
                } else Facts(b, lib.coffee(b.coffeeId)?.coffee?.taste.orEmpty(), today, by) { Opinions(lib, lib.opinions(b.id, lib.who), me) }
            }
        }
        if (ask && joined) Sure("Remove from your brews?", "${lib.name(b.by)} keeps it.", { ask = false }, "Remove") { ask = false; on.leave() }
        else if (ask) { val title = "Delete this brew?"; val what = "${b.rating?.name ?: "Not rated"}, ${b.date.dayName(today)}"; val shut = { ask = false }; val go = { back: Boolean -> ask = false; on.delete(back) }
            if (beans > 0) Sure(title, what, shut) { Answer("Put beans back", "+${grams(beans)} g") { go(true) }; Answer("Beans used") { go(false) } } else Sure(title, what, shut, "Delete") { go(false) }
        }
    }
}
/** Someone else's brew that was had too: what I think of it. It's only among the own ones once that's done. */
@Composable fun JoinPage(b: BrewRow, lib: Library, today: LocalDate, back: () -> Unit, /** One that was typed. It gets its number. */ word: (String, (Long) -> Unit) -> Unit, done: (Rating, List<Long>, String) -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
    var r by rememberSaveable { mutableStateOf<Rating?>(null) }; var words by rememberSaveable { mutableStateOf(emptyList<Long>()) }; var note by rememberSaveable { mutableStateOf("") }
    BackBar(back, "Done", r != null) { r?.let { done(it, words, note) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp)) {
        Title(lib.coffee(b.coffeeId)?.coffee?.name.orEmpty(), below = 12.dp); T(b.date.dayName(today).replaceFirstChar(Char::uppercase) + ", by ${lib.name(b.by)}", 17, C.mut, modifier = Modifier.padding(bottom = 14.dp))
        Rate(r) { r = it }; Taste(b.copy(words = words, note = note), lib.words, { w, n -> words = w; note = n }) { w -> word(w) { if (it !in words) words = words + it } }
    }
}
@Composable private fun Rate(now: Rating?, tap: (Rating) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) { Rating.entries.forEach { r -> Column(Modifier.weight(1f).background(if (now == r) C.chosen else C.tile, corner(18)).tap(selected = now == r) { tap(r) }.padding(0.dp, 14.dp, 0.dp, 11.dp), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) { Circle(r, 34); T(r.name, 18, weight = W6) } } }
/** What the others who had it think of it, a line each. */
@Composable private fun Opinions(lib: Library, l: List<Review>, me: Long) { val all = LocalWords.current
    if (l.isNotEmpty()) Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { l.forEach { o -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Circle(o.rating, 20, Modifier.padding(top = 2.dp))
        Column { T(buildAnnotatedString { withStyle(SpanStyle(C.ink, fontWeight = W6)) { append(if (o.person == me) "You" else lib.name(o.person)) }; append(" " + (listOf(o.rating.name) + o.words.mapNotNull { all[it]?.name?.lowercase() }).joinToString()) }, 17, C.soft, height = 1.3)
            if (o.note.isNotEmpty()) T(o.note, 16, C.mut, height = 1.35, modifier = Modifier.padding(top = 3.dp)) }
    } } }
}
/** The others in the household, with the day of the last brew. */
@Composable fun OthersPage(lib: Library, today: LocalDate, room: Dp, back: () -> Unit, open: (Long) -> Unit) = Column(Modifier.fillMaxSize()) { BackBar(back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp + room)) { Title("Others", below = 16.dp)
        Column(Modifier.fillMaxWidth().background(C.tile, corner(18)).padding(15.dp, 3.dp)) { lib.others.forEachIndexed { i, p -> if (i > 0) Rule()
            Row(Modifier.fillMaxWidth().heightIn(58.dp).tap(onClick = { open(p.id) }).padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T(p.name, 17, weight = W5, modifier = Modifier.weight(1f)); lib.all.firstOrNull { it.by == p.id }?.let { T(it.date.near(today), 16, C.label) }; Ic(R.drawable.ic_right, 20, C.off) } } }
    }
}
@Composable private fun Taste(b: BrewRow, words: List<TasteWord>, taste: (List<Long>, String) -> Unit, word: (String) -> Unit) {
    // an archived one only where it's on the brew, and it stays when it's tapped off by mistake
    val had = remember(b.id) { b.words }
    Spacer(Modifier.height(12.dp)); Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Pairs(words.filter { !it.archived || it.id in b.words || it.id in had }.sortedBy { it.archived }) { w, m -> val c = w.id in b.words
        Column(m.heightIn(50.dp).background(if (c) C.button else C.tile, corner(14)).tap(selected = c) { taste(if (c) b.words - w.id else b.words + w.id, b.note) }.padding(14.dp, 9.dp), Arrangement.Center) { T(w.name, 17, if (c) C.dark else C.ink, W5, height = 1.15); if (w.hint.isNotEmpty()) T(w.hint, 14, if (c) C.darkSoft else C.label, modifier = Modifier.padding(top = 2.dp)) } } }
    WordInput("Your own word", onAdd = word)
    Field("Note", b.note, Modifier.padding(top = 4.dp), single = false) { taste(b.words, it) }
}
/** What was set by hand or can be wrong: gear, grind, water and its temperature. */
@Composable private fun Made(b: BrewRow, on: BrewPageActions, pick: (Int) -> Unit) = Column(Modifier.padding(top = 26.dp).fillMaxWidth().background(C.tile, corner(20)).padding(14.dp, 4.dp)) {
    @Composable fun gear(s: String, what: Int, pic: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(62.dp).tap { pick(what) }, Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { pic(); T(s, 17, weight = W5, modifier = Modifier.weight(1f)); Ic(R.drawable.ic_right, 20, C.off) }
    @Composable fun number(label: String, value: String?, u: String, add: () -> Unit, by: (Int) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(62.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        T(label, 17, weight = W5, modifier = Modifier.weight(1f))
        if (value == null) Box(Modifier.heightIn(46.dp).widthIn(60.dp).tap("Add $label", onClick = add), Alignment.CenterEnd) { T("Add", 17, C.off, W6) }
        else { T(unit(value, u, 15.sp), 25, weight = W5, modifier = Modifier.padding(end = 5.dp).semantics { contentDescription = "$label $value $u".trim() }, font = Digits, spacing = -.05, lines = 1); Bits(label, hold = true, by = by) }
    }
    gear(b.brewer.title, 0) { Ic(b.brewer.icon, 34) }; Rule(); gear(b.grinder.title, 1) { Ic(b.grinder.icon, 34) }; Rule()
    number("Grind", b.grindText, "", {}) { n -> on.correct { it.copy(grind = (it.grind + n).coerceIn(it.grinder.scale.range)) } }; Rule()
    gear(b.profile.name, 2) { ProfilePicture(b.profile, 34, 34) }; Rule()
    number("TWW", b.mixed?.toString(), "%", { on.correct { it.copy(mixed = it.strength) } }) { n -> on.correct { it.copy(mixed = ((it.mixed ?: it.strength) + n).coerceIn(0, 200)) } }; Rule()
    number("Water temperature", b.kettle?.toString(), "°C", { on.correct { it.copy(kettle = it.target) } }) { n -> on.correct { it.copy(kettle = ((it.kettle ?: it.target) + n).coerceIn(20, 100)) } }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Facts(b: BrewRow, /** What the coffee tastes of. */ coffee: List<String>, today: LocalDate, by: String, others: @Composable () -> Unit) {
    if (b.rating != null) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { pictures?.Rated(b.rating, coffee, Modifier.size(100.dp, 106.dp)) ?: Circle(b.rating, 34); T(b.rating.name, 30, weight = W6); T(b.date.dayName(today) + by, 17, C.mut, align = TextAlign.End, modifier = Modifier.weight(1f)) }
        val tastes = b.tastes(); if (tastes.isNotEmpty()) FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { tastes.forEach { Box(Modifier.background(C.button, corner(12)).padding(14.dp, 6.dp)) { T(it, 18, C.dark, W6) } } }
        if (b.note.isNotEmpty()) T(b.note, 19, height = 1.35, modifier = Modifier.padding(top = 13.dp))
    }
    others()
    Column(Modifier.padding(0.dp, 20.dp, 0.dp, 18.dp), Arrangement.spacedBy(9.dp)) {
        @Composable fun gear(s: String, pic: @Composable () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) { pic(); T(s, 17, weight = W5) }
        gear(b.brewer.title) { Ic(b.brewer.icon, 34) }; gear(b.grinder.title) { Ic(b.grinder.icon, 34) }; gear(b.profile.name) { ProfilePicture(b.profile, 34, 34) }
        b.ageDays?.let { gear(age(it)!! + if (b.wasFrozen) ", was frozen" else "") { Ic(if (b.wasFrozen) R.drawable.ic_flake else R.drawable.ic_step_bean, 26, if (b.wasFrozen) C.ice else C.soft, Modifier.padding(4.dp)) } }
    }
    // what wasn't measured isn't shown as if it were
    val cells = listOfNotNull(Triple(grams(b.dose), "g", "beans"), Triple(b.grindText, "", "grind"), Triple(clock(b.seconds), "", "time"), b.mixed?.let { Triple("$it", "%", "TWW") }, b.kettle?.let { Triple("$it", "°C", "temp") }, Triple("${wholeGrams(b.tenths)}", "g", if (b.atLeast) "at least" else "water"))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { cells.chunked(3).forEach { r -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        r.forEach { (v, u, l) -> Column(Modifier.weight(1f).background(C.card, corner(16)).padding(12.dp, 11.dp, 8.dp, 10.dp)) { T(unit(v, u, 15.sp), 25, weight = W5, font = Digits, height = 1.1, spacing = -.05, lines = 1); T(l, 14, C.mut) } }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) }
    } } }
    val lines = pourLines(b.profile, b.pours, b.seconds); if (lines.isNotEmpty()) { Spacer(Modifier.height(18.dp)); PourTable(lines, 9.dp) }
}
