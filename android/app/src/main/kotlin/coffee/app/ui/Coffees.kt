package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.*

private fun CoffeeView.about(today: LocalDate, bag: Bag? = main) = listOfNotNull(coffee.processed.ifBlank { null }, age(bag?.ageDays(today))?.let { if (coffee.processed.isBlank()) it.replaceFirstChar(Char::uppercase) else it }).joinToString()

private val CoffeeView.color @Composable @ReadOnlyComposable get() = C.tastes.getValue(group)
/** "5 days old" never breaks in the middle. */
private fun String.together() = replace(Regex("(\\d+) (days?) old"), "$1\u00A0$2\u00A0old")
private val QUIET @Composable @ReadOnlyComposable get() = C.ink.copy(alpha = .84f)
/** What flies is there twice for one frame, so it can't be see-through. */
private val CoffeeView.quiet @Composable @ReadOnlyComposable get() = QUIET.compositeOver(color)
@Composable private fun Line(s: String, key: String, size: Number, color: Color, height: Double, top: Int, how: Goes) = Words(s, key, TextStyle(color, size.toFloat().sp, fontFamily = Letters, lineHeight = height.em), how, Modifier.padding(top = top.dp))

/** The first page: the coffee brewed last as a large card, all others as tiles in two columns below it. */
@Composable fun CoffeesPage(lib: Library, today: LocalDate, room: Dp, go: (Page) -> Unit, new: () -> Unit, archive: () -> Unit, brew: (Long) -> Unit, open: (Long) -> Unit) = Column(Modifier.fillMaxSize()) {
    HomeBar(Page.Coffees, go, new)
    val latest = lib.latest; val id = latest?.coffee?.id
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (lib.loaded && lib.coffees.isEmpty()) item { pictures.Nothing("No coffees", 90.dp) }
        if (latest != null) item(id) { Column { pictures.Above(latest, today); LatestCard(latest, today, { open(latest.coffee.id) }) { if (latest.large != null) brew(latest.coffee.id) else open(latest.coffee.id) } } }
        tiles(lib.open.filter { it.coffee.id != id }, today, open)
        val cold = lib.frozenOnly.filter { it.coffee.id != id }
        if (cold.isNotEmpty()) {
            item { Row(Modifier.padding(top = 17.dp, bottom = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_flake, 22, C.ice); T("Only in the freezer", 17, C.ice, W6, Modifier.asTitle()) } }
            tiles(cold, today, open)
        }
        if (lib.coffees.isNotEmpty()) item { Column { if (lib.leftTenths > 0) Left(lib.leftTenths); if (lib.archive.isNotEmpty()) Finished(lib.archive, today, archive, open) } }
    }
}
/** How much coffee there is, open and frozen. */
@Composable private fun Left(tenths: Int) = Row(Modifier.fillMaxWidth().padding(top = 13.dp).heightIn(40.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    T("Coffee left", 17, weight = W6); val (n, u) = weight(tenths).split(' '); T(unit(n, u, .7.em), 20, weight = W5, font = Digits, spacing = -.04)
}
/** The two finished last, in quieter colours. The page with all of them grows out of the line above, if there are more. */
@Composable private fun Finished(l: List<CoffeeView>, today: LocalDate, all: () -> Unit, open: (Long) -> Unit) {
    val more = l.size > 2
    OpensOut("archive", C.black, Modifier.fillMaxWidth().padding(top = 6.dp).then(if (more) Modifier.tap("All ${l.size} finished", onClick = all) else Modifier)) { Row(Modifier.fillMaxWidth().heightIn(48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        T("Finished", 17, weight = W6, modifier = Modifier.weight(1f).asTitle()); if (more) { T("All ${l.size}", 15, C.mut); Ic(R.drawable.ic_right, 18, C.mut) }
    } }
    Still { Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(5.dp)) {
        l.take(2).forEach { v -> CoffeeCard(v.coffee.id, v.color.copy(alpha = .42f).compositeOver(C.black), round(16), false, Modifier.weight(1f).fillMaxHeight().heightIn(92.dp).tap(onClick = { open(v.coffee.id) }), v.color) { Column(Modifier.fillMaxWidth().weight(1f).padding(12.dp, 11.dp, 12.dp, 12.dp), Arrangement.SpaceBetween) {
            Name(v, 16, 1.15, Goes.Narrow); T(v.finished!!.short(today), 14, C.mut, modifier = Modifier.padding(top = 6.dp))
        } } }
        if (l.size == 1) Spacer(Modifier.weight(1f))
    } }
}
/** Two in a row, equally tall. A last single one keeps its width. */
private fun LazyListScope.tiles(l: List<CoffeeView>, today: LocalDate, open: (Long) -> Unit) = items(l.chunked(2), { it[0].coffee.id }) { two ->
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(5.dp)) { two.forEach { v -> SmallTile(v, today, Modifier.weight(1f).fillMaxHeight()) { open(v.coffee.id) } }; if (two.size == 1) Spacer(Modifier.weight(1f)) }
}
@Composable private fun Name(v: CoffeeView, size: Number, height: Double, how: Goes, modifier: Modifier = Modifier) = Words(v.coffee.name, "name ${v.coffee.id}", how = how, modifier = modifier, style = TextStyle(C.ink, size.toFloat().sp, W6, fontFamily = Letters, lineHeight = height.em, lineBreak = LineBreak.Heading))
@Composable private fun LatestCard(v: CoffeeView, today: LocalDate, tap: () -> Unit, go: () -> Unit) = TasteCard(v, round(20), true, Modifier.fillMaxWidth().tap(onClick = tap)) {
    CardText(v, v.about(today), today, v.large?.shownLeft, false, if (v.large != null) "Brew" else "Take one out", go); Bags(v, true)
}
/** The card of a coffee: in the colour of its taste, and what's on it in the one that goes with it. */
@Composable private fun TasteCard(v: CoffeeView, corner: Dp, same: Boolean, modifier: Modifier, other: Color = v.color, content: @Composable ColumnScope.() -> Unit) = CoffeeCard(v.coffee.id, v.color, corner, same, modifier, other) { OnCard(v.group) { content() } }
/** What a large card says, in the same places on the first page and on the coffee's own. [grams] of the bag that [button] is about. */
@Composable private fun CardText(v: CoffeeView, about: String, today: LocalDate, grams: Int?, frozen: Boolean, button: String?, go: () -> Unit, how: Goes = Goes.Same, openBrew: ((Long) -> Unit)? = null) = Column(Modifier.fillMaxWidth().padding(17.dp, 17.dp, 17.dp, 16.dp)) {
    val taste = v.coffee.fact(Info.Taste); val made = v.latestGreat ?: v.last
    Name(v, 26, 1.12, how, (if (openBrew != null) Modifier.semantics { heading() } else Modifier).padding(end = pictures.besideName))
    if (taste.isNotEmpty()) pictures.Tastes(v.coffee.taste, true) { Line(taste, "taste ${v.coffee.id}", 17, C.ink, 1.25, 5, how) }; if (about.isNotEmpty()) Line(about.together(), "about ${v.coffee.id}", 17, v.quiet, 1.25, 3, how)
    if (frozen) Row(Modifier.padding(top = 9.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_flake, 20, C.coldInk); T("Frozen", 17, C.coldInk, W6) }
    // how it was great the last time, or how it was made last
    if (made != null) Row(Modifier.padding(top = 4.dp).then(if (openBrew != null) Modifier.tap { openBrew(made.id) } else Modifier).padding(vertical = 7.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        if (made.rating != null) Circle(made.rating, 22, color = C.ink); Ic(made.brewer.icon, 33); Ic(made.grinder.icon, 33); T(made.grindText, 23, weight = W5, font = Digits, spacing = 0.0, lines = 1); T(made.date.dayName(today).replaceFirstChar(Char::uppercase), 17, QUIET, lines = 1)
    }
    if (button != null) Row(Modifier.fillMaxWidth().padding(top = if (made != null) 8.dp else 15.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (grams != null) Grams(v, grams, 47) else Spacer(Modifier)
        Box(Modifier.heightIn(52.dp).then(if (button == "Brew") Modifier.origin(C.button) else Modifier).background(C.button, corner(15)).tap(onClick = go).padding(horizontal = 32.dp), Alignment.Center) { T(button, 18, C.dark, W6, lines = 1) }
    }
}
@Composable private fun SmallTile(v: CoffeeView, today: LocalDate, modifier: Modifier, tap: () -> Unit) = TasteCard(v, round(16), false, modifier.tap(onClick = tap)) {
    Column(Modifier.fillMaxWidth().weight(1f).padding(12.dp, 11.dp, 12.dp, 12.dp)) {
        Name(v, 16, 1.15, Goes.Narrow); val taste = v.coffee.fact(Info.Taste); val about = v.about(today).together()
        if (taste.isNotEmpty()) pictures.Tastes(v.coffee.taste, false) { Line(taste, "taste ${v.coffee.id}", 14.5, C.ink, 1.22, 4, Goes.Narrow) }; if (about.isNotEmpty()) Line(about, "about ${v.coffee.id}", 14.5, v.quiet, 1.22, 4, Goes.Narrow)
        with(pictures) { Foot(v, v.large?.let { b -> { Grams(v, b.shownLeft, 28) } }) }
    }
    Bags(v, false)
}
@Composable private fun Grams(v: CoffeeView, n: Int, size: Int) = FixedText { T(unit("$n", "g", .55.em, C.ink), size, weight = W5, modifier = Modifier.flies("grams ${v.coffee.id}"), font = Digits, height = 1.0, spacing = -.05, lines = 1) }
/** The other open bags, and the frozen ones, each in a row at the bottom. */
@Composable private fun Bags(v: CoffeeView, large: Boolean) {
    if (v.others.isNotEmpty()) BagStrip(v, v.others.inOrder(), large, false); if (v.frozen.isNotEmpty()) BagStrip(v, v.frozen.sortedBy { it.id }, large, true)
}
/** The darker bar behind them. On the way between two pages it, its icon and every bag change their size. */
@Composable private fun BagBar(bags: List<Bag>, frozen: Boolean, content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth()) {
    Box(Modifier.matchParentSize().flies("bar ${bags[0].coffeeId} $frozen", true).background(if (frozen) C.coldBar else C.openBar)); FixedText { content() }
}
@Composable private fun BagIcon(bags: List<Bag>, frozen: Boolean, size: Int) = Ic(if (frozen) R.drawable.ic_flake else R.drawable.ic_bag, size, if (frozen) C.coldInk else C.ink, Modifier.flies("bar icon ${bags[0].coffeeId} $frozen"))
/** The colour behind the grams of one. Nothing shines through, see [quiet]. */
@Composable @ReadOnlyComposable private fun CoffeeView.chip(frozen: Boolean) = if (frozen) C.coldChip else C.openChip.compositeOver(C.openBar.compositeOver(color))
@Composable @ReadOnlyComposable private fun chipInk(frozen: Boolean) = if (frozen) C.coldChipInk else C.ink
/** Whether a card on the first page has room for them one by one. */
private fun fits(bags: List<Bag>, large: Boolean) = bags.sumOf { "${it.shownLeft}".length * 2 + 3 } <= if (large) 55 else 23
/** Every bag with its grams, or if they don't fit how many there are and the grams together. */
@Composable private fun BagStrip(v: CoffeeView, bags: List<Bag>, large: Boolean, frozen: Boolean) = BagBar(bags, frozen) {
    val tint = if (frozen) C.coldInk else C.ink; val chip = v.chip(frozen); val ink = chipInk(frozen)
    Row(Modifier.fillMaxWidth().height(if (large) 40.dp else 32.dp).padding(horizontal = if (large) 17.dp else 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        BagIcon(bags, frozen, 16)
        if (fits(bags, large)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { bags.forEach { T("${it.shownLeft}", if (large) 16 else 14, ink, W5, Modifier.flies("bag ${it.id}").background(chip, corner(5)).padding(if (large) 7.dp else 5.dp, if (large) 2.dp else 1.dp), Digits, spacing = -.05, lines = 1) } }
        else Row(Modifier.weight(1f).turnsInto("bags ${v.coffee.id} $frozen"), verticalAlignment = Alignment.CenterVertically) { T("${bags.size} bags", 15, tint, W5, lines = 1); Spacer(Modifier.weight(1f)); T(unit("${wholeGrams(bags.sumOf { it.leftTenths.coerceAtLeast(0) })}", "g", .62.em, tint), 17, tint, W5, font = Digits, lines = 1) }
    }
}
/** The same row on the coffee's own page: every bag can be tapped. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun BagTaps(v: CoffeeView, bags: List<Bag>, frozen: Boolean, latest: Boolean, tap: (Bag) -> Unit) = BagBar(bags, frozen) {
    Row(Modifier.fillMaxWidth().heightIn(56.dp).padding(start = 17.dp, end = 12.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        BagIcon(bags, frozen, 19)
        val single = fits(if (frozen) v.frozen else v.others, latest)
        FlowRow(if (single) Modifier else Modifier.turnsInto("bags ${v.coffee.id} $frozen")) { bags.forEach { b -> Box(Modifier.height(52.dp).tap(if (frozen) "Look at the frozen bag with ${b.shownLeft} g" else "Use the bag with ${b.shownLeft} g") { tap(b) }.padding(horizontal = 4.dp), Alignment.Center) {
            T("${b.shownLeft}", 18, chipInk(frozen), W5, (if (single) Modifier.flies("bag ${b.id}") else Modifier).background(v.chip(frozen), corner(8)).widthIn(42.dp).padding(8.dp, 5.dp), Digits, spacing = -.05, lines = 1, align = TextAlign.Center)
        } } }
    }
}

@Composable fun ArchivePage(lib: Library, back: () -> Unit, room: Dp, open: (Long) -> Unit) = Column(Modifier.fillMaxSize()) {
    BackBar(back); val years = lib.archive.groupBy { it.finished!!.year }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Title("Archive") }
        years.forEach { (y, l) ->
            item { T("$y", 17, C.mut, W5, Modifier.padding(top = 10.dp), Digits) }
            items(l, { it.coffee.id }) { v ->
                CoffeeCard(v.coffee.id, C.archived, round(18), false, Modifier.fillMaxWidth().tap(onClick = { open(v.coffee.id) }), v.color) { Row(Modifier.padding(14.dp, 12.dp), Arrangement.spacedBy(13.dp)) {
                    pictures.Finished()
                    Column(Modifier.weight(1f)) {
                        Name(v, 17, 1.18, Goes.Narrow); val end = v.finished!!; /* the year is above them */ val d = "finished ${end.short(end)}"
                        T(if (v.coffee.processed.isBlank()) d.replaceFirstChar(Char::uppercase) else "${v.coffee.processed}, $d", 14, C.mut, modifier = Modifier.padding(top = 2.dp))
                        Row(Modifier.padding(top = 5.dp), Arrangement.spacedBy(6.dp)) { v.brews.mapNotNull { it.rating }.take(5).forEach { Circle(it, 17) } }
                    }
                    v.again?.let { a -> Heart(a, 25.dp, Modifier.align(Alignment.CenterVertically).semantics { contentDescription = "Buy it again: ${a.name.lowercase()}" }, if (a == Again.Yes) C.ink else C.mut) }
                } }
            }
        }
    }
}

interface CoffeeActions { fun back(); fun edit(); fun details(); fun brew(); /** False: not now, a brew is running. */ fun split(b: Bag): Boolean; fun takeOut(b: Bag); fun pick(b: Bag); /** [among]: the list it's in. */ fun openBrew(id: Long, among: List<Long>); fun again(a: Again?) }

/** One coffee: its bags, what can be done with them, and all its brews. [look0]: a frozen bag that's only looked at. [latest]: it's the large card on the first page. */
@Composable fun CoffeePage(v: CoffeeView, latest: Boolean, look0: Long?, today: LocalDate, room: Dp, on: CoffeeActions) {
    var look by remember(look0) { mutableStateOf(look0) }; var ratings by remember { mutableStateOf(setOf<Rating>()) }; var ask by remember { mutableStateOf(false) }; var again by remember { mutableStateOf(false) }
    // a coffee that's only in the freezer shows one of its frozen bags large
    val frozen = v.frozen.find { it.id == look } ?: v.main.takeIf { v.large == null }
    val brews = remember(v.brews, ratings) { lines(v.brews.filter { ratings.isEmpty() || it.rating in ratings }, emptyMap(), today, true) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            BackBar(on::back, "Edit", on::edit)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room)) {
                item { Column { pictures.Above(v, null); TasteCard(v, round(20), latest, Modifier.fillMaxWidth(), if (v.archived) C.archived else v.color) {
                    val b = frozen ?: v.large; val end = v.finished
                    val about = if (b == null && end != null) listOfNotNull(v.coffee.processed.ifBlank { null }, "finished ${end.short(today)}").joinToString().replaceFirstChar(Char::uppercase) else v.about(today, b)
                    Box { CardText(v, about, today, b?.shownLeft, frozen != null, if (frozen != null) "Take it out" else if (b != null) "Brew" else null, { if (frozen != null) { on.takeOut(frozen); look = null } else on.brew() }, if (latest) Goes.Same else Goes.Wide, { on.openBrew(it, v.brews.map { b -> b.id }) }); HeartButton(v.again, Modifier.align(Alignment.TopEnd)) { again = true } }
                    val outside = if (frozen != null) v.open else v.others; val cold = v.frozen.filter { it.id != frozen?.id }.sortedBy { it.id }
                    if (outside.isNotEmpty()) BagTaps(v, outside.inOrder(), false, latest) { look = null; on.pick(it) }; if (cold.isNotEmpty()) BagTaps(v, cold, true, latest) { look = it.id }
                } } }
                val first = if (frozen != null) frozen.takeIf { it.canSplit } else v.open.find { it.canSplit }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(9.dp)) {
                        if (first != null) Tile(Modifier.weight(1f).origin(C.tile), onClick = { if (frozen == null && v.filled.size > 1) ask = true else on.split(first) }) { Ic(R.drawable.ic_flake, 21, C.soft); T("Split", 17, weight = W5) }
                        Tile(Modifier.weight(1f), onClick = on::details) { T("Details", 17, weight = W5, lines = 1) }
                    }
                }
                item { Row(Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T("Brews", 22, weight = W6, modifier = Modifier.asTitle()); if (v.brews.map { it.rating }.distinct().size > 1) Ratings(ratings) { ratings = if (it in ratings) ratings - it else ratings + it } } }
                if (brews.isEmpty()) item { pictures.Nothing("No brews", 60.dp) }
                items(brews, { it.key }, { it::class }) { LineView(it, today, {}) { id -> on.openBrew(id, brews.brews()) } }
            }
        }
        if (ask) WhichBag(v.filled.inOrder(), today, { ask = false }) { if (!on.split(it)) ask = false }
        if (again) AgainPopup(v, false, { again = false }) { again = false; on.again(it) }
    }
}
/** With several open bags: which one to split. Bags that were frozen before can't be frozen again. */
@Composable private fun WhichBag(bags: List<Bag>, today: LocalDate, close: () -> Unit, pick: (Bag) -> Unit) {
    @OptIn(ExperimentalLayoutApi::class) Popup(close) { Column(Modifier.padding(8.dp, 18.dp, 8.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { T("Split which bag?", 22, weight = W6, modifier = Modifier.padding(12.dp, 0.dp, 12.dp, 8.dp).asTitle()); FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        bags.forEach { b -> Column(Modifier.width(84.dp).origin(C.popup).tap(if (b.wasFrozen) "${b.shownLeft} g, can't be frozen again" else "Split the bag with ${b.shownLeft} g", !b.wasFrozen) { pick(b) }.padding(6.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.TopCenter) { BagPicture(b.shownLeft, g(b.startTenths), modifier = Modifier.alpha(if (b.wasFrozen) .35f else 1f)); if (b.wasFrozen) Ic(R.drawable.ic_flake, 23, C.ice, Modifier.padding(top = 16.dp)) }
            b.ageDays(today)?.let { T(if (it == 1) "1 day" else "$it days", 14, if (b.wasFrozen) C.label else C.popupText, modifier = Modifier.padding(top = 5.dp), lines = 1) }
        } }
    } } }
}

interface EditActions { fun done(); fun set(c: Coffee); /** Its own page. */ fun bag(b: Bag); /** It wasn't empty. */ fun undo(b: Bag); /** Read what's missing. */ fun scan(); fun web(); fun unfill(); /** Null: not now, a brew is running. */ val merge: (() -> Unit)?; val delete: (() -> Unit)? }
private val Filled.names get() = facts.sorted().map { it.title } + listOfNotNull("Website".takeIf { website })
/** What the coffee is. Its bags and purchases are corrected on pages of their own. Everything typed counts at once. [taken]: another coffee has the name. [filled] null: nothing was read yet. */
@Composable fun EditPage(v: CoffeeView, c: Coffee, taken: Boolean, lib: Library, today: LocalDate, reading: Reading, filled: Filled?, on: EditActions) {
    val scroll = rememberScrollState(); var pick by rememberSaveable { mutableStateOf<Info?>(null) }; val set = on::set
    pick?.let { i -> return PickFact(i, c.fact(i), c.country, lib.had(i, c.country), { set(c.with(i, it)) }, i != Info.MainTaste || c.wheel != null) { pick = null } }
    var away by remember { mutableStateOf(false) }; val focus = LocalFocusManager.current
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().imePadding()) {
    BackBar(null, "Done", on::done)
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(18.dp, 0.dp, 18.dp, 18.dp)) {
        val paid = v.purchase; if (filled != null || paid != null && (paid.price == null || paid.harvest.isEmpty() || paid.website.isEmpty()) || Info.COFFEE.any { c.fact(it).isEmpty() }) Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
            Tile(Modifier.weight(1f), onClick = on::scan) { Ic(R.drawable.ic_camera, 21, C.soft); T("Scan bag", 17, weight = W5) }; Tile(Modifier.weight(1f), onClick = on::web) { Ic(R.drawable.ic_web, 21, C.soft); T("Website", 17, weight = W5) }
        }
        if (reading.on || reading.trouble.isNotEmpty()) ReadingLine(reading, Modifier.padding(bottom = 12.dp))
        if (filled != null && (filled.names.isNotEmpty() || !reading.on && reading.trouble.isEmpty())) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { if (filled.names.isEmpty()) T("Nothing new found", 16, C.mut) else { T("Filled in", 14, C.mut); T(filled.names.joinToString(), 16, height = 1.25) } }
            if (filled.names.isNotEmpty()) Small("Undo", color = C.tile, label = "Undo filling in", onClick = on::unfill)
        }
        Field("Name", c.name, big = true) { set(c.copy(name = it)) }; if (taken) T("Another coffee has this name", 15, C.warn, modifier = Modifier.padding(top = 5.dp))
        FactFields({ c.fact(it) }, { i, x -> set(c.with(i, x)) }, c.decaf, { set(c.copy(decaf = !c.decaf)) }) { pick = it }
        Field("Notes", c.note, single = false) { set(c.copy(note = it)) }
        val bags = v.open + v.frozen.sortedBy { it.id }; if (bags.isNotEmpty()) Bags(bags, on::bag)
        val merge = on.merge?.takeIf { lib.coffees.size > 1 }; val had = v.lastEmptied?.takeIf { v.large == null || it.emptied == today }
        val last = listOfNotNull<@Composable (Modifier) -> Unit>(
            had?.let { e -> { m -> Last("Not empty", m, onClick = { on.undo(e) }) { MiniBag(e.shownLeft, card = true) } } },
            merge?.let { go -> { m -> Last("Merge", m, label = "Merge with another coffee", onClick = go) { Ic(R.drawable.ic_merge, 24, C.soft) } } })
        Spacer(Modifier.height(16.dp)); last.chunked(2).forEach { l -> Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) { l.forEach { it(Modifier.weight(1f).fillMaxHeight()) } } }
        if (on.delete != null) Delete("Delete coffee", gap = 10.dp) { focus.clearFocus(); away = true }
    }
    }
    if (away) DeleteCoffee(v, { away = false }) { on.delete?.invoke() }
    }
}
