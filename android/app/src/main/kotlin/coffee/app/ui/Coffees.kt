package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.*

private val CARD = RoundedCornerShape(20.dp)
private fun CoffeeView.about(today: LocalDate, bag: Bag? = main) = listOfNotNull(coffee.process.ifBlank { null }, age(bag?.ageDays(today))?.let { if (coffee.process.isBlank()) it.replaceFirstChar(Char::uppercase) else it }).joinToString()

private val TasteGroup?.color get() = Color(when (this) {
    TasteGroup.Chocolate -> 0xFF6B4027; TasteGroup.Flowers -> 0xFFA33A6E; TasteGroup.Tea -> 0xFF2C6A50; TasteGroup.Caramel -> 0xFF8F5A14; TasteGroup.Citrus -> 0xFF6C6A10
    TasteGroup.DarkFruit -> 0xFF5B2E6E; TasteGroup.RedFruit -> 0xFF9C1F36; TasteGroup.Other -> 0xFFB3500F; null -> 0xFF4A4A50
})
private val CoffeeView.color get() = TasteGroup.of(coffee.taste).color
/** "5 days old" never breaks in the middle. */
private fun String.together() = replace(Regex("(\\d+) (days?) old"), "$1\u00A0$2\u00A0old")
private val QUIET = C.ink.copy(alpha = .84f)
/** What flies is there twice for one frame, so it can't be see-through. */
private val CoffeeView.quiet get() = QUIET.compositeOver(color)
@Composable private fun Line(s: String, key: String, size: Number, color: Color, height: Double, top: Int, how: Goes) = Words(s, key, TextStyle(color, size.toFloat().sp, fontFamily = Geist, lineHeight = height.em), how, Modifier.padding(top = top.dp))
private val COLD = Color(0xFFDCEBFB)
private val ARCHIVED = Color(0xFF18181A)

/** The first page: the coffee brewed last as a large card, all others as tiles in two columns below it. */
@Composable fun CoffeesPage(lib: Library, today: LocalDate, room: Dp, new: () -> Unit, archive: () -> Unit, brew: (Long) -> Unit, open: (Long) -> Unit) = Column(Modifier.fillMaxSize()) {
    TopBar("Coffees") { Box(Modifier.origin(C.tile)) { Chip("New", R.drawable.ic_plus, onClick = new) } }
    val latest = lib.latest; val id = latest?.coffee?.id
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (lib.loaded && lib.coffees.isEmpty()) item { T("No coffees", 19, C.mut, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 90.dp)) }
        if (latest != null) item(id) { LatestCard(latest, today, { open(latest.coffee.id) }) { if (latest.large != null) brew(latest.coffee.id) else open(latest.coffee.id) } }
        tiles(lib.open.filter { it.coffee.id != id }, today, open)
        val cold = lib.frozenOnly.filter { it.coffee.id != id }
        if (cold.isNotEmpty()) {
            item { Row(Modifier.padding(top = 17.dp, bottom = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_flake, 22, C.ice); T("Only in the freezer", 17, C.ice, W6, Modifier.asTitle()) } }
            tiles(cold, today, open)
        }
        if (lib.archive.isNotEmpty()) item {
            Sheet("archive", C.tile, 18.dp, Modifier.fillMaxWidth().padding(top = 13.dp).height(56.dp).tap(onClick = archive), Color.Black, 0.dp, wait = 150) { Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Ic(R.drawable.ic_archive, 23, C.mut); T("Archive", 17, weight = W5, modifier = Modifier.weight(1f)); T("${lib.archive.size}", 19, C.mut, W5, font = Mono)
            } }
        }
    }
}
/** Two in a row, equally tall. A last single one keeps its width. */
private fun LazyListScope.tiles(l: List<CoffeeView>, today: LocalDate, open: (Long) -> Unit) = items(l.chunked(2), { it[0].coffee.id }) { two ->
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(5.dp)) { two.forEach { v -> SmallTile(v, today, Modifier.weight(1f).fillMaxHeight()) { open(v.coffee.id) } }; if (two.size == 1) Spacer(Modifier.weight(1f)) }
}
@Composable private fun Name(v: CoffeeView, size: Number, height: Double, how: Goes, modifier: Modifier = Modifier) = Words(v.coffee.name, "name ${v.coffee.id}", how = how, modifier = modifier, style = TextStyle(C.ink, size.toFloat().sp, W6, fontFamily = Geist, lineHeight = height.em, lineBreak = LineBreak.Heading))
@Composable private fun LatestCard(v: CoffeeView, today: LocalDate, tap: () -> Unit, go: () -> Unit) = CoffeeCard(v.coffee.id, v.color, 20.dp, true, Modifier.fillMaxWidth().tap(onClick = tap)) {
    CardText(v, v.about(today), today, v.large?.shownLeft, false, if (v.large != null) "Brew" else "Take one out", go); Bags(v, true)
}
/** What a large card says, in the same places on the first page and on the coffee's own. [grams] of the bag that [button] is about. */
@Composable private fun CardText(v: CoffeeView, about: String, today: LocalDate, grams: Int?, frozen: Boolean, button: String?, go: () -> Unit, how: Goes = Goes.Same, openBrew: ((Long) -> Unit)? = null) = Column(Modifier.fillMaxWidth().padding(17.dp, 17.dp, 17.dp, 16.dp)) {
    val taste = v.coffee.fact(Info.Taste); val made = v.latestGreat ?: v.last
    Name(v, 26, 1.12, how, if (openBrew != null) Modifier.semantics { heading() } else Modifier)
    if (taste.isNotEmpty()) Line(taste, "taste ${v.coffee.id}", 17, C.ink, 1.25, 5, how); if (about.isNotEmpty()) Line(about.together(), "about ${v.coffee.id}", 17, v.quiet, 1.25, 3, how)
    if (frozen) Row(Modifier.padding(top = 9.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_flake, 20, COLD); T("Frozen", 17, COLD, W6) }
    // how it was great the last time, or how it was made last
    if (made != null) Row(Modifier.padding(top = 4.dp).then(if (openBrew != null) Modifier.tap { openBrew(made.id) } else Modifier).padding(vertical = 7.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        if (made.rating != null) Circle(made.rating, 22, color = C.ink); Ic(made.brewer.icon, 33); Ic(made.grinder.icon, 33); T(made.grindText, 23, weight = W5, font = Mono, spacing = 0.0, lines = 1); T(made.date.dayName(today).replaceFirstChar(Char::uppercase), 17, QUIET, lines = 1)
    }
    if (button != null) Row(Modifier.fillMaxWidth().padding(top = if (made != null) 8.dp else 15.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (grams != null) Grams(v, grams, 47) else Spacer(Modifier)
        Box(Modifier.heightIn(52.dp).then(if (button == "Brew") Modifier.origin(C.ink) else Modifier).background(C.ink, RoundedCornerShape(15.dp)).tap(onClick = go).padding(horizontal = 32.dp), Alignment.Center) { T(button, 18, C.dark, W6, lines = 1) }
    }
}
@Composable private fun SmallTile(v: CoffeeView, today: LocalDate, modifier: Modifier, tap: () -> Unit) = CoffeeCard(v.coffee.id, v.color, 16.dp, false, modifier.tap(onClick = tap)) {
    Column(Modifier.fillMaxWidth().weight(1f).padding(12.dp, 11.dp, 12.dp, 12.dp)) {
        Name(v, 16, 1.15, Goes.Narrow); val taste = v.coffee.fact(Info.Taste); val about = v.about(today).together()
        if (taste.isNotEmpty()) Line(taste, "taste ${v.coffee.id}", 14.5, C.ink, 1.22, 4, Goes.Narrow); if (about.isNotEmpty()) Line(about, "about ${v.coffee.id}", 14.5, v.quiet, 1.22, 4, Goes.Narrow)
        v.large?.let { Spacer(Modifier.weight(1f)); Box(Modifier.padding(top = 10.dp)) { Grams(v, it.shownLeft, 28) } }
    }
    Bags(v, false)
}
@Composable private fun Grams(v: CoffeeView, n: Int, size: Int) = FixedText { T(unit("$n", "g", .55.em, C.ink), size, weight = W5, modifier = Modifier.flies("grams ${v.coffee.id}"), font = Mono, height = 1.0, spacing = -.05, lines = 1) }
/** The other open bags, and the frozen ones, each in a row at the bottom. */
@Composable private fun Bags(v: CoffeeView, large: Boolean) {
    if (v.others.isNotEmpty()) BagStrip(v, v.others.inOrder(), large, false); if (v.frozen.isNotEmpty()) BagStrip(v, v.frozen.sortedBy { it.id }, large, true)
}
/** The darker bar behind them. On the way between two pages it, its icon and every bag change their size. */
@Composable private fun BagBar(bags: List<Bag>, frozen: Boolean, content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth()) {
    Box(Modifier.matchParentSize().flies("bar ${bags[0].coffeeId} $frozen", true).background(Color(if (frozen) 0x47000000 else 0x24000000))); FixedText { content() }
}
@Composable private fun BagIcon(bags: List<Bag>, frozen: Boolean, size: Int) = Ic(if (frozen) R.drawable.ic_flake else R.drawable.ic_bag, size, if (frozen) COLD else C.ink, Modifier.flies("bar icon ${bags[0].coffeeId} $frozen"))
/** The colour behind the grams of one. Nothing shines through, see [quiet]. */
private fun CoffeeView.chip(frozen: Boolean) = if (frozen) Color(0xFF2F5F8E) else Color(0x33FFFFFF).compositeOver(Color(0x24000000).compositeOver(color))
/** Whether a card on the first page has room for them one by one. */
private fun fits(bags: List<Bag>, large: Boolean) = bags.sumOf { "${it.shownLeft}".length * 2 + 3 } <= if (large) 55 else 23
/** Every bag with its grams, or if they don't fit how many there are and the grams together. */
@Composable private fun BagStrip(v: CoffeeView, bags: List<Bag>, large: Boolean, frozen: Boolean) = BagBar(bags, frozen) {
    val tint = if (frozen) COLD else C.ink; val chip = v.chip(frozen)
    Row(Modifier.fillMaxWidth().height(if (large) 40.dp else 32.dp).padding(horizontal = if (large) 17.dp else 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        BagIcon(bags, frozen, 16)
        if (fits(bags, large)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { bags.forEach { T("${it.shownLeft}", if (large) 16 else 14, C.ink, W5, Modifier.flies("bag ${it.id}").background(chip, RoundedCornerShape(5.dp)).padding(if (large) 7.dp else 5.dp, if (large) 2.dp else 1.dp), Mono, spacing = -.05, lines = 1) } }
        else Row(Modifier.weight(1f).turnsInto("bags ${v.coffee.id} $frozen"), verticalAlignment = Alignment.CenterVertically) { T("${bags.size} bags", 15, tint, W5, lines = 1); Spacer(Modifier.weight(1f)); T(unit("${wholeGrams(bags.sumOf { it.leftTenths.coerceAtLeast(0) })}", "g", .62.em, tint), 17, tint, W5, font = Mono, lines = 1) }
    }
}
/** The same row on the coffee's own page: every bag can be tapped. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun BagTaps(v: CoffeeView, bags: List<Bag>, frozen: Boolean, latest: Boolean, tap: (Bag) -> Unit) = BagBar(bags, frozen) {
    Row(Modifier.fillMaxWidth().heightIn(56.dp).padding(start = 17.dp, end = 12.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        BagIcon(bags, frozen, 19)
        val single = fits(if (frozen) v.frozen else v.others, latest)
        FlowRow(if (single) Modifier else Modifier.turnsInto("bags ${v.coffee.id} $frozen")) { bags.forEach { b -> Box(Modifier.height(52.dp).tap(if (frozen) "Look at the frozen bag with ${b.shownLeft} g" else "Use the bag with ${b.shownLeft} g") { tap(b) }.padding(horizontal = 4.dp), Alignment.Center) {
            T("${b.shownLeft}", 18, C.ink, W5, (if (single) Modifier.flies("bag ${b.id}") else Modifier).background(v.chip(frozen), RoundedCornerShape(8.dp)).widthIn(42.dp).padding(8.dp, 5.dp), Mono, spacing = -.05, lines = 1, align = TextAlign.Center)
        } } }
    }
}

@Composable fun ArchivePage(lib: Library, back: () -> Unit, room: Dp, open: (Long) -> Unit) = Column(Modifier.fillMaxSize()) {
    BackBar(back); val years = lib.archive.groupBy { v -> v.bags.maxOf { it.emptied!! }.year }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Title("Archive") }
        years.forEach { (y, l) ->
            item { T("$y", 17, C.mut, W5, Modifier.padding(top = 10.dp), Mono) }
            items(l, { it.coffee.id }) { v ->
                CoffeeCard(v.coffee.id, ARCHIVED, 18.dp, false, Modifier.fillMaxWidth().tap(onClick = { open(v.coffee.id) }), v.color) { Row(Modifier.padding(14.dp, 12.dp), Arrangement.spacedBy(13.dp)) {
                    Ic(R.drawable.ic_husk, 30, Color(0xFF6D6B71), h = 36)
                    Column(Modifier.weight(1f)) {
                        Name(v, 17, 1.18, Goes.Narrow); val end = v.bags.maxOf { it.emptied!! }; /* the year is above them */ val d = "finished ${end.short(end)}"
                        T(if (v.coffee.process.isBlank()) d.replaceFirstChar(Char::uppercase) else "${v.coffee.process}, $d", 14, C.mut, modifier = Modifier.padding(top = 2.dp))
                        Row(Modifier.padding(top = 5.dp), Arrangement.spacedBy(6.dp)) { v.brews.mapNotNull { it.rating }.take(5).forEach { Circle(it, 17) } }
                    }
                } }
            }
        }
    }
}

interface CoffeeActions { fun back(); fun edit(); fun brew(); /** False: not now, a brew is running. */ fun split(b: Bag): Boolean; fun takeOut(b: Bag); fun pick(b: Bag); fun openBrew(id: Long) }
private fun CoffeeView.details(today: LocalDate, home: String) = (Info.FACTS.map { it.title to Facts.shown(it, coffee.fact(it)) } + listOf("In all" to if (count > 1) "$totalG g in $count bags" else "", "Price" to purchase?.takeIf { it.startTenths > 0 }?.let { it.price?.perKg(it.startTenths, home) }.orEmpty(), "Decaf" to if (coffee.decaf) "Yes" else "", "Roasted" to ((main ?: bags.maxByOrNull { it.id })?.roasted?.short(today) ?: ""))).filter { it.second.isNotBlank() }

/** One coffee: its bags, what can be done with them, and all its brews. [look0]: a frozen bag that's only looked at. [latest]: it's the large card on the first page. */
@Composable fun CoffeePage(v: CoffeeView, latest: Boolean, look0: Long?, today: LocalDate, home: String, room: Dp, on: CoffeeActions) {
    var look by remember(look0) { mutableStateOf(look0) }; var details by remember { mutableStateOf(false) }; var ratings by remember { mutableStateOf(setOf<Rating>()) }; var ask by remember { mutableStateOf(false) }
    // a coffee that's only in the freezer shows one of its frozen bags large
    val frozen = v.frozen.find { it.id == look } ?: v.main.takeIf { v.large == null }
    var button by remember { mutableStateOf(Rect.Zero) }; var page by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val brews = remember(v.brews, ratings) { lines(v.brews.filter { ratings.isEmpty() || it.rating in ratings }, emptyMap(), today, true) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { page = it }) {
        Column(Modifier.fillMaxSize()) {
            BackBar(on::back, "Edit", on::edit)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room)) {
                item { CoffeeCard(v.coffee.id, v.color, 20.dp, latest, Modifier.fillMaxWidth(), if (v.archived) ARCHIVED else v.color) {
                    val b = frozen ?: v.large; val end = v.bags.mapNotNull { it.emptied }.maxOrNull()
                    val about = if (b == null && end != null) listOfNotNull(v.coffee.process.ifBlank { null }, "finished ${end.short(today)}").joinToString().replaceFirstChar(Char::uppercase) else v.about(today, b)
                    CardText(v, about, today, b?.shownLeft, frozen != null, if (frozen != null) "Take it out" else if (b != null) "Brew" else null, { if (frozen != null) { on.takeOut(frozen); look = null } else on.brew() }, if (latest) Goes.Same else Goes.Wide, on::openBrew)
                    val outside = if (frozen != null) v.open else v.others; val cold = v.frozen.filter { it.id != frozen?.id }.sortedBy { it.id }
                    if (outside.isNotEmpty()) BagTaps(v, outside.inOrder(), false, latest) { look = null; on.pick(it) }; if (cold.isNotEmpty()) BagTaps(v, cold, true, latest) { look = it.id }
                } }
                val facts = v.details(today, home); val web = link(v.coffee.website); val splittable = v.open.filter { !it.wasFrozen && it.leftTenths > 0 }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(9.dp)) {
                        if (frozen == null && splittable.isNotEmpty()) Tile(Modifier.weight(1f).origin(C.tile).onGloballyPositioned { c -> page?.takeIf { it.isAttached }?.let { button = it.localBoundingBoxOf(c) } }, onClick = { if (v.open.count { it.leftTenths > 0 } > 1) ask = true else on.split(splittable[0]) }) { Ic(R.drawable.ic_flake, 21, C.soft); T("Split", 17, weight = W5) }
                        if (facts.isNotEmpty() || web != null) Tile(Modifier.weight(1f), onClick = { details = !details }) { Ic(R.drawable.ic_down, 20, C.soft, Modifier.rotate(turned(details))); T("Details", 17, weight = W5, lines = 1) }
                    }
                }
                item { Unfold(details) { Column(Modifier.padding(2.dp, 18.dp, 2.dp, 0.dp), Arrangement.spacedBy(15.dp)) { Pairs(facts) { (l, x), m -> Column(m) { T(l, 14, C.label); T(x, 17, modifier = Modifier.padding(top = 2.dp)) } }; if (web != null) Website(web) } } }
                item { Row(Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T("Brews", 22, weight = W6, modifier = Modifier.asTitle()); if (v.brews.map { it.rating }.distinct().size > 1) Ratings(ratings) { ratings = if (it in ratings) ratings - it else ratings + it } } }
                if (brews.isEmpty()) item { T("No brews", 19, C.mut, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 60.dp)) }
                items(brews, { it.key }, { it::class }) { LineView(it, today, {}, on::openBrew) }
            }
        }
        if (ask) WhichBag(v.open.filter { it.leftTenths > 0 }.inOrder(), button, today, { ask = false }) { if (!on.split(it)) ask = false }
    }
}
/** Only whose page it is, the whole address is long. */
@Composable private fun Website(url: String) { val open = LocalUriHandler.current; val host = host(url)
    Column(Modifier.tap("Open $host") { runCatching { open.openUri(url) } }) { T("Website", 14, C.label); Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { T(host, 17, modifier = Modifier.drawBehind { drawLine(C.dim, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }) } }
}
/** With several open bags: a small popup at the button. Bags that were frozen before can't be frozen again. */
@Composable private fun WhichBag(bags: List<Bag>, at: Rect, today: LocalDate, close: () -> Unit, pick: (Bag) -> Unit) {
    @OptIn(ExperimentalLayoutApi::class) Hanging(at, close) { FlowRow(Modifier.padding(8.dp), Arrangement.spacedBy(4.dp)) {
        bags.forEach { b -> Column(Modifier.width(84.dp).origin(POPUP).tap(if (b.wasFrozen) "${b.shownLeft} g, can't be frozen again" else "Split the bag with ${b.shownLeft} g", !b.wasFrozen) { pick(b) }.padding(6.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.TopCenter) { BagPicture(b.shownLeft, g(b.startTenths), modifier = Modifier.alpha(if (b.wasFrozen) .35f else 1f)); if (b.wasFrozen) Ic(R.drawable.ic_flake, 23, C.ice, Modifier.padding(top = 16.dp)) }
            b.ageDays(today)?.let { T(if (it == 1) "1 day" else "$it days", 14, if (b.wasFrozen) C.label else Color(0xFFD8D5D6), modifier = Modifier.padding(top = 5.dp), lines = 1) }
        } }
    } }
}

interface EditActions { fun done(); fun set(c: Coffee); fun roasted(b: Bag, d: LocalDate?); fun price(b: Bag, text: String); fun empty(b: Bag); fun undo(b: Bag); /** Read what's missing. */ fun scan(); fun web(); fun unfill() }
/** What was filled in by reading the bag or a website. Null: nothing was read yet. */
class Filled(val facts: Set<Info> = emptySet(), val website: Boolean = false) { val names get() = facts.sorted().map { it.title } + listOfNotNull("Website".takeIf { website }) }
/** Everything typed counts at once. [taken]: another coffee has the name. Marking a bag as empty is rare, so it's at the very end. */
@Composable fun EditPage(v: CoffeeView, c: Coffee, taken: Boolean, lib: Library, today: LocalDate, inUse: Long?, reading: Reading, filled: Filled?, on: EditActions) {
    val scroll = rememberScrollState(); val context = LocalContext.current; var pick by rememberSaveable { mutableStateOf<Info?>(null) }; val set = on::set
    pick?.let { i -> return PickFact(i, c.fact(i), c.country, lib.had(i, c.country), { set(c.with(i, it)) }) { pick = null } }
    Column(Modifier.fillMaxSize().imePadding()) {
    BackBar(null, "Done", on::done)
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(18.dp, 0.dp, 18.dp, 18.dp)) {
        val paid = v.purchase; if (filled != null || paid != null && paid.price == null || (Info.FACTS + Info.Taste).any { c.fact(it).isEmpty() }) Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
            Tile(Modifier.weight(1f), onClick = on::scan) { Ic(R.drawable.ic_camera, 21, C.soft); T("Scan bag", 17, weight = W5) }; Tile(Modifier.weight(1f), onClick = on::web) { Ic(R.drawable.ic_web, 21, C.soft); T("Website", 17, weight = W5) }
        }
        if (reading.on || reading.trouble.isNotEmpty()) ReadingLine(reading, Modifier.padding(bottom = 12.dp))
        if (filled != null && (filled.names.isNotEmpty() || !reading.on && reading.trouble.isEmpty())) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { if (filled.names.isEmpty()) T("Nothing new found", 16, C.mut) else { T("Filled in", 14, C.mut); T(filled.names.joinToString(), 16, height = 1.25) } }
            if (filled.names.isNotEmpty()) Small("Undo", color = C.tile, label = "Undo filling in", onClick = on::unfill)
        }
        Field("Name", c.name, big = true) { set(c.copy(name = it)) }; if (taken) T("Another coffee has this name", 15, C.warn, modifier = Modifier.padding(top = 5.dp))
        val b = v.main
        if (b != null) Picked("Roasted", b.roasted?.short(today).orEmpty(), Modifier.fillMaxWidth()) { pickDate(context, b.roasted, today) { on.roasted(b, it) } }
        FactFields({ c.fact(it) }, { i, x -> set(c.with(i, x)) }) { pick = it }
        Pairs(listOfNotNull(paid, "")) { x, m -> if (x is Bag) PriceField(x.price?.text.orEmpty(), lib.settings.currency, m) { on.price(x, it) } else Check("Decaf", c.decaf, m) { set(c.copy(decaf = !c.decaf)) } }
        Field("Website", c.website) { set(c.copy(website = it.trim())) }
        v.large?.let { l -> if (l.id != inUse) Rare(if (v.count > 1) "The bag with ${l.shownLeft} g is empty" else "This bag is empty", Modifier.padding(top = 22.dp)) { on.empty(l) } }
        v.lastEmptied?.let { e -> Rare("The bag isn't empty, ${e.shownLeft} g left") { on.undo(e) } }
    }
    }
}
/** The phone's own calendar. */
fun pickDate(c: android.content.Context, d: LocalDate?, today: LocalDate, set: (LocalDate) -> Unit) { val s = d ?: today
    android.app.DatePickerDialog(c, android.R.style.Theme_DeviceDefault_Dialog_Alert, { _, y, m, x -> set(LocalDate.of(y, m + 1, x)) }, s.year, s.monthValue - 1, s.dayOfMonth).apply { datePicker.maxDate = today.atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }.show()
}
