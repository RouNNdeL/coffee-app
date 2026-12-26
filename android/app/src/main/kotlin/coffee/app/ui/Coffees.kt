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
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.*

private val CARD = RoundedCornerShape(20.dp)
private fun CoffeeView.about(today: LocalDate, bag: Bag? = large ?: frozen.firstOrNull()) = listOfNotNull(coffee.process.ifBlank { null }, age(bag?.ageDays(today))?.let { if (coffee.process.isBlank()) it.replaceFirstChar(Char::uppercase) else it }).joinToString()

private val TasteGroup?.color get() = Color(when (this) {
    TasteGroup.Chocolate -> 0xFF6B4027; TasteGroup.Flowers -> 0xFFA33A6E; TasteGroup.Tea -> 0xFF2C6A50; TasteGroup.Caramel -> 0xFF8F5A14; TasteGroup.Citrus -> 0xFF6C6A10
    TasteGroup.DarkFruit -> 0xFF5B2E6E; TasteGroup.RedFruit -> 0xFF9C1F36; TasteGroup.Other -> 0xFFB3500F; null -> 0xFF4A4A50
})
private val CoffeeView.color get() = TasteGroup.of(coffee.taste).color
/** "5 days old" never breaks in the middle. */
private fun String.together() = replace(Regex("(\\d+) (days?) old"), "$1\u00A0$2\u00A0old")
private val QUIET = C.ink.copy(alpha = .84f)

/** The first page: the coffee brewed last as a large card, all others as tiles in two columns below it. */
@Composable fun CoffeesPage(lib: Library, today: LocalDate, room: Dp, new: () -> Unit, archive: () -> Unit, brew: (Long) -> Unit, open: (Long) -> Unit) = Column(Modifier.fillMaxSize()) {
    TopBar("Coffees") { Chip("New", R.drawable.ic_plus, onClick = new) }
    val latest = lib.latest; val id = latest?.coffee?.id
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (lib.loaded && lib.coffees.isEmpty()) item { T("No coffees", 19, C.mut, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 90.dp)) }
        if (latest != null) item(id) { LargeCard(latest, today, { open(latest.coffee.id) }) { if (latest.large != null) brew(latest.coffee.id) else open(latest.coffee.id) } }
        tiles(lib.open.filter { it.coffee.id != id }, today, open)
        val cold = lib.frozenOnly.filter { it.coffee.id != id }
        if (cold.isNotEmpty()) {
            item { Row(Modifier.padding(top = 17.dp, bottom = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_flake, 22, C.ice); T("Only in the freezer", 17, C.ice, W6) } }
            tiles(cold, today, open)
        }
        if (lib.archive.isNotEmpty()) item {
            Row(Modifier.fillMaxWidth().padding(top = 13.dp).height(56.dp).background(C.tile, RoundedCornerShape(18.dp)).tap(onClick = archive).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Ic(R.drawable.ic_archive, 23, C.mut); T("Archive", 17, weight = W5, modifier = Modifier.weight(1f)); T("${lib.archive.size}", 19, C.mut, W5, font = Mono)
            }
        }
    }
}
/** Two in a row, equally tall. A last single one keeps its width. */
private fun LazyListScope.tiles(l: List<CoffeeView>, today: LocalDate, open: (Long) -> Unit) = items(l.chunked(2), { it[0].coffee.id }) { two ->
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(5.dp)) { two.forEach { v -> SmallTile(v, today, Modifier.weight(1f).fillMaxHeight()) { open(v.coffee.id) } }; if (two.size == 1) Spacer(Modifier.weight(1f)) }
}
@Composable private fun Name(s: String, size: Number, height: Double) = BasicText(s, style = TextStyle(C.ink, size.toFloat().sp, W6, fontFamily = Geist, lineHeight = height.em, lineBreak = LineBreak.Heading))
@Composable private fun LargeCard(v: CoffeeView, today: LocalDate, tap: () -> Unit, go: () -> Unit) = Column(Modifier.fillMaxWidth().clip(CARD).background(v.color).tap(onClick = tap)) {
    Column(Modifier.fillMaxWidth().padding(17.dp, 17.dp, 17.dp, 16.dp)) {
        Name(v.coffee.name, 26, 1.12); val taste = v.coffee.fact(Info.Taste); val about = v.about(today).together()
        if (taste.isNotEmpty()) T(taste, 17, modifier = Modifier.padding(top = 5.dp)); if (about.isNotEmpty()) T(about, 17, QUIET, modifier = Modifier.padding(top = 3.dp))
        // how it was great the last time, or how it was made last
        (v.latestGreat ?: v.last)?.let { b -> Row(Modifier.padding(top = 11.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            if (b.rating != null) Circle(b.rating, 22, color = C.ink); Ic(b.brewer.icon, 33); Ic(b.grinder.icon, 33); T(b.grindText, 23, weight = W5, font = Mono, spacing = 0.0, lines = 1); T(b.date.dayName(today).replaceFirstChar(Char::uppercase), 17, QUIET, lines = 1)
        } }
        Row(Modifier.fillMaxWidth().padding(top = 15.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            v.large?.let { Grams(it.shownLeft, 47) } ?: Spacer(Modifier)
            Box(Modifier.heightIn(52.dp).background(C.ink, RoundedCornerShape(15.dp)).tap(onClick = go).padding(horizontal = 32.dp), Alignment.Center) { T(if (v.large != null) "Brew" else "Take one out", 18, C.dark, W6, lines = 1) }
        }
    }
    Bags(v, true)
}
@Composable private fun SmallTile(v: CoffeeView, today: LocalDate, modifier: Modifier, tap: () -> Unit) = Column(modifier.clip(RoundedCornerShape(16.dp)).background(v.color).tap(onClick = tap)) {
    Column(Modifier.fillMaxWidth().weight(1f).padding(12.dp, 11.dp, 12.dp, 12.dp)) {
        Name(v.coffee.name, 16, 1.15); val taste = v.coffee.fact(Info.Taste); val about = v.about(today).together()
        if (taste.isNotEmpty()) T(taste, 14.5, height = 1.22, modifier = Modifier.padding(top = 4.dp)); if (about.isNotEmpty()) T(about, 14.5, QUIET, height = 1.22, modifier = Modifier.padding(top = 4.dp))
        v.large?.let { Spacer(Modifier.weight(1f)); Box(Modifier.padding(top = 10.dp)) { Grams(it.shownLeft, 28) } }
    }
    Bags(v, false)
}
@Composable private fun Grams(n: Int, size: Int) = FixedText { T(unit("$n", "g", .55.em, C.ink), size, weight = W5, font = Mono, height = 1.0, spacing = -.05, lines = 1) }
/** The other open bags, and the frozen ones, each in a row at the bottom. */
@Composable private fun Bags(v: CoffeeView, large: Boolean) {
    if (v.others.isNotEmpty()) BagStrip(v.others.inOrder(), large, R.drawable.ic_bag, C.ink, Color(0x24000000), Color(0x33FFFFFF))
    if (v.frozen.isNotEmpty()) BagStrip(v.frozen.sortedBy { it.id }, large, R.drawable.ic_flake, Color(0xFFDCEBFB), Color(0x47000000), Color(0xFF2F5F8E))
}
/** Every bag with its grams, or if they don't fit how many there are and the grams together. */
@Composable private fun BagStrip(bags: List<Bag>, large: Boolean, icon: Int, tint: Color, back: Color, chip: Color) = FixedText {
    val fit = bags.sumOf { "${it.shownLeft}".length * 2 + 3 } <= if (large) 55 else 23
    Row(Modifier.fillMaxWidth().background(back).height(if (large) 40.dp else 32.dp).padding(horizontal = if (large) 17.dp else 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Ic(icon, 16, tint)
        if (fit) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { bags.forEach { T("${it.shownLeft}", if (large) 16 else 14, C.ink, W5, Modifier.background(chip, RoundedCornerShape(5.dp)).padding(if (large) 7.dp else 5.dp, if (large) 2.dp else 1.dp), Mono, spacing = -.05, lines = 1) } }
        else { T("${bags.size}", 16, tint, W5, lines = 1); Spacer(Modifier.weight(1f)); T(unit("${wholeGrams(bags.sumOf { it.leftTenths })}", "g", .62.em, tint), 17, tint, W5, font = Mono, lines = 1) }
    }
}
@Composable private fun About(line: String, taste: String, color: Color = Color(0xFFA3A1A5)) {
    if (line.isNotEmpty()) T(line, 14, color, modifier = Modifier.padding(top = 2.dp)); if (taste.isNotEmpty()) T(taste, 15, Color(0xFFDCD9D6), height = 1.22, modifier = Modifier.padding(top = 3.dp))
}

@Composable fun ArchivePage(lib: Library, back: () -> Unit, room: Dp, open: (Long) -> Unit) = Column(Modifier.fillMaxSize()) {
    BackBar(back); val years = lib.archive.groupBy { v -> v.bags.maxOf { it.emptied!! }.year }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Title("Archive", 27) }
        years.forEach { (y, l) ->
            item { T("$y", 17, C.mut, W5, Modifier.padding(top = 10.dp), Mono) }
            items(l, { it.coffee.id }) { v ->
                Row(Modifier.fillMaxWidth().background(Color(0xFF18181A), RoundedCornerShape(18.dp)).tap(onClick = { open(v.coffee.id) }).padding(14.dp, 12.dp), Arrangement.spacedBy(13.dp)) {
                    Ic(R.drawable.ic_husk, 30, Color(0xFF6D6B71), h = 36)
                    Column(Modifier.weight(1f)) {
                        T(v.coffee.name, 17, weight = W6, height = 1.18); val d = "finished ${v.bags.maxOf { it.emptied!! }.short()}"
                        T(if (v.coffee.process.isBlank()) d.replaceFirstChar(Char::uppercase) else "${v.coffee.process}, $d", 14, C.mut, modifier = Modifier.padding(top = 2.dp))
                        Row(Modifier.padding(top = 5.dp), Arrangement.spacedBy(6.dp)) { v.brews.mapNotNull { it.rating }.take(5).forEach { Circle(it, 17) } }
                    }
                }
            }
        }
    }
}

interface CoffeeActions { fun back(); fun edit(); fun brew(); fun split(b: Bag); fun takeOut(b: Bag); fun pick(b: Bag); fun openBrew(id: Long) }
private fun CoffeeView.details(today: LocalDate) = (listOf(Info.Process, Info.Country, Info.Region, Info.Farm, Info.Variety, Info.Altitude, Info.Harvest, Info.Roaster, Info.RoastedFor, Info.Score).map { it.label to Facts.shown(it, coffee.fact(it)) } + listOf("Decaf" to if (coffee.decaf) "Yes" else "", "Roasted" to ((large ?: frozen.firstOrNull() ?: bags.maxByOrNull { it.id })?.roasted?.let { if (it.year == today.year) it.short() else "${it.short()} ${it.year}" } ?: ""))).filter { it.second.isNotBlank() }

/** One coffee: its bags, what can be done with them, and all its brews. [look]: a frozen bag that's only looked at. */
@Composable fun CoffeePage(v: CoffeeView, look0: Long?, today: LocalDate, room: Dp, on: CoffeeActions) {
    var look by remember(look0) { mutableStateOf(look0) }; var details by remember { mutableStateOf(false) }; var ratings by remember { mutableStateOf(setOf<Rating>()) }; var ask by remember { mutableStateOf(false) }
    // a coffee that's only in the freezer shows one of its frozen bags large
    val frozen = v.frozen.find { it.id == look } ?: if (v.large == null) v.frozen.minByOrNull { it.id } else null
    var button by remember { mutableStateOf(Rect.Zero) }; var page by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val brews = remember(v.brews, ratings) { lines(v.brews.filter { ratings.isEmpty() || it.rating in ratings }, emptyMap(), today, true) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { page = it }) {
        Column(Modifier.fillMaxSize()) {
            BackBar(on::back, "Edit", on::edit)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room)) {
                item { Title(v.coffee.name) }
                item { TheCard(v, frozen, today, { look = null; on.pick(it) }, { look = it.id }, on::openBrew) }
                val facts = v.details(today); val web = link(v.coffee.website); val splittable = v.open.filter { !it.wasFrozen && it.leftTenths > 0 }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(9.dp)) {
                        if (frozen != null) Tile(Modifier.weight(1.3f), C.ink, onClick = { on.takeOut(frozen); look = null }) { T("Take it out", 17, C.dark, W6, lines = 1) }
                        else if (v.large != null) Tile(Modifier.weight(1f), C.ink, onClick = on::brew) { T("Brew", 17, C.dark, W6) }
                        if (frozen == null && splittable.isNotEmpty()) Tile(Modifier.weight(1f).onGloballyPositioned { c -> page?.takeIf { it.isAttached }?.let { button = it.localBoundingBoxOf(c) } }, onClick = { if (v.open.count { it.leftTenths > 0 } > 1) ask = true else on.split(splittable[0]) }) { Ic(R.drawable.ic_flake, 21, C.soft); T("Split", 17, weight = W5) }
                        if (facts.isNotEmpty() || web != null) Tile(Modifier.weight(1f), onClick = { details = !details }) { Ic(R.drawable.ic_down, 20, C.soft, Modifier.rotate(if (details) 180f else 0f)); T("Details", 17, weight = W5, lines = 1) }
                    }
                }
                if (details) item { Column(Modifier.padding(2.dp, 18.dp, 2.dp, 0.dp), Arrangement.spacedBy(15.dp)) { Pairs(facts) { (l, x), m -> Column(m) { T(l, 14, Color(0xFFA3A1A5)); T(x, 17, modifier = Modifier.padding(top = 2.dp)) } }; if (web != null) Website(web) } }
                item { Row(Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T("Brews", 22, weight = W6); if (v.brews.map { it.rating }.distinct().size > 1) Ratings(ratings) { ratings = if (it in ratings) ratings - it else ratings + it } } }
                if (brews.isEmpty()) item { T("No brews", 19, C.mut, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 60.dp)) }
                items(brews, { it.key }) { LineView(it, today, {}, on::openBrew) }
            }
        }
        if (ask) WhichBag(v.open.filter { it.leftTenths > 0 }.inOrder(), button, today, { ask = false }) { ask = false; on.split(it) }
    }
}
/** Only whose page it is, the whole address is long. */
@Composable private fun Website(url: String) { val open = LocalUriHandler.current; val host = android.net.Uri.parse(url).host.orEmpty().lowercase().removePrefix("www.")
    Column(Modifier.tap("Open $host") { runCatching { open.openUri(url) } }) { T("Website", 14, Color(0xFFA3A1A5)); Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { T(host, 17, modifier = Modifier.drawBehind { drawLine(C.dim, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }) } }
}
@Composable private fun TheCard(v: CoffeeView, frozen: Bag?, today: LocalDate, pick: (Bag) -> Unit, look: (Bag) -> Unit, openBrew: (Long) -> Unit) {
    val total = if (v.count > 1) "${v.totalG} g in ${v.count} bags" else ""; val best = v.latestGreat
    if (frozen == null && v.large == null) Column(Modifier.padding(bottom = if (best != null) 12.dp else 0.dp)) {
        val end = v.bags.mapNotNull { it.emptied }.maxOrNull()?.let { "finished ${it.short()}" }; T(listOfNotNull(v.coffee.process.ifBlank { null }, end).joinToString().replaceFirstChar(Char::uppercase), 17, C.soft); if (v.coffee.taste.isNotEmpty()) T(v.coffee.fact(Info.Taste), 17, C.soft)
    }
    if (frozen == null && v.large == null && best == null) return
    Column(Modifier.fillMaxWidth().clip(CARD).background(C.card)) {
        val b = frozen ?: v.large
        if (b != null) Row(Modifier.fillMaxWidth().background(if (frozen != null) C.iceTile else C.card).padding(12.dp, 12.dp, 14.dp, 12.dp), Arrangement.spacedBy(13.dp)) {
            BagPicture(b.shownLeft, g(b.startTenths), frozen != null); val c = if (frozen != null) Color(0xFF9FB3C8) else Color(0xFFA3A1A5)
            Column(Modifier.weight(1f)) {
                if (frozen != null) Row(Modifier.padding(bottom = 1.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Ic(R.drawable.ic_flake, 19, C.ice); T("Frozen", 17, C.ice, W6) }
                About(v.about(today, b), v.coffee.fact(Info.Taste), c); if (total.isNotEmpty()) T(total, 14, c, modifier = Modifier.padding(top = 6.dp))
            }
        }
        val outside = if (frozen != null) v.open else v.others; val cold = v.frozen.filter { it.id != frozen?.id }.sortedBy { it.id }
        if (outside.isNotEmpty()) BagRowView(R.drawable.ic_bag, Color(0xFF29292D), Color(0xFFB9A898), outside.inOrder(), false, pick)
        if (cold.isNotEmpty()) BagRowView(R.drawable.ic_flake, C.iceTile, C.ice, cold, true, look)
        if (best != null) Row(Modifier.fillMaxWidth().heightIn(54.dp).drawBehind { drawLine(Color(0xFF323238), Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.tap(onClick = { openBrew(best.id) }).padding(16.dp, 6.dp, 14.dp, 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Circle(best.rating, 24); T("Great", 17, weight = W6, modifier = Modifier.weight(1f)); Ic(best.brewer.icon, 33, C.soft); Ic(best.grinder.icon, 33, C.soft); T(best.grindText, 22, weight = W5, font = Mono)
        }
    }
}
/** With several open bags: a small popup at the button. Bags that were frozen before can't be frozen again. */
@Composable private fun WhichBag(bags: List<Bag>, at: Rect, today: LocalDate, close: () -> Unit, pick: (Bag) -> Unit) {
    androidx.activity.compose.BackHandler(onBack = close); val bg = Color(0xFF232327)
    Layout({
        Box(Modifier.background(Color(0xAA000000)).tap("Close", onClick = close))
        @OptIn(ExperimentalLayoutApi::class) FlowRow(Modifier.background(bg, CARD).padding(8.dp), Arrangement.spacedBy(4.dp)) {
            bags.forEach { b -> Column(Modifier.width(84.dp).tap(if (b.wasFrozen) "${b.shownLeft} g, can't be frozen again" else "Split the bag with ${b.shownLeft} g", !b.wasFrozen) { pick(b) }.padding(6.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.TopCenter) { BagPicture(b.shownLeft, g(b.startTenths), modifier = Modifier.alpha(if (b.wasFrozen) .35f else 1f)); if (b.wasFrozen) Ic(R.drawable.ic_flake, 23, C.ice, Modifier.padding(top = 16.dp)) }
                b.ageDays(today)?.let { T(if (it == 1) "1 day" else "$it days", 14, if (b.wasFrozen) Color(0xFFA3A1A5) else Color(0xFFD8D5D6), modifier = Modifier.padding(top = 5.dp), lines = 1) }
            } }
        }
        Canvas(Modifier.size(18.dp, 9.dp)) { drawPath(Path().apply { moveTo(0f, size.height); lineTo(size.width / 2, 0f); lineTo(size.width, size.height); close() }, bg) }
    }, Modifier.fillMaxSize()) { m, c ->
        val edge = 18.dp.roundToPx(); val gap = 12.dp.roundToPx(); val scrim = m[0].measure(Constraints.fixed(c.maxWidth, c.maxHeight)); val pop = m[1].measure(Constraints(maxWidth = c.maxWidth - 2 * edge)); val tip = m[2].measure(Constraints())
        layout(c.maxWidth, c.maxHeight) {
            scrim.place(0, 0); val x = (at.center.x - pop.width / 2).toInt().coerceIn(edge, maxOf(edge, c.maxWidth - edge - pop.width)); val up = at.bottom + gap + pop.height > c.maxHeight - gap
            pop.place(x, if (up) at.top.toInt() - gap - pop.height else at.bottom.toInt() + gap); if (!up) tip.place(at.center.x.toInt() - tip.width / 2, at.bottom.toInt() + gap - tip.height)
        }
    }
}

interface EditActions { fun done(); fun save(c: Coffee, ok: (Boolean) -> Unit); fun roasted(b: Bag, d: LocalDate?); fun empty(b: Bag); fun undo(b: Bag) }
/** Everything typed counts at once. Marking a bag as empty is rare, so it's at the very end. */
@Composable fun EditPage(v: CoffeeView, lib: Library, today: LocalDate, inUse: Long?, on: EditActions) {
    var c by remember { mutableStateOf(v.coffee) }; var taken by remember { mutableStateOf(false) }; val scroll = rememberScrollState(); var pick by rememberSaveable { mutableStateOf<Info?>(null) }; fun set(n: Coffee) { c = n; on.save(n) { taken = !it && n.name.isNotBlank() } }
    pick?.let { i -> return PickFact(i, c.fact(i), c.country, lib.had(i, c.country), { set(c.with(i, it)) }) { pick = null } }
    Column(Modifier.fillMaxSize().imePadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), Arrangement.End) { Box(Modifier.height(58.dp).widthIn(70.dp).tap(onClick = on::done), Alignment.CenterEnd) { T("Done", 17, weight = W5) } }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(18.dp, 0.dp, 18.dp, 18.dp)) {
        Field("Name", c.name, big = true) { set(c.copy(name = it)) }; if (taken) T("Another coffee has this name", 15, C.warn, modifier = Modifier.padding(top = 5.dp))
        val b = v.large ?: v.frozen.minByOrNull { it.id }
        if (b != null) Dated("Roasted", b.roasted, today, Modifier.fillMaxWidth()) { on.roasted(b, it) }
        FactFields({ c.fact(it) }, { i, x -> set(c.with(i, x)) }) { pick = it }
        Field("Website", c.website) { set(c.copy(website = it.trim())) }
        Small("Decaf", Modifier.padding(top = 16.dp), chosen = c.decaf, color = C.tile) { set(c.copy(decaf = !c.decaf)) }
        v.large?.let { l -> if (l.id != inUse) Rare(if (v.count > 1) "The bag with ${l.shownLeft} g is empty" else "This bag is empty", Modifier.padding(top = 22.dp)) { on.empty(l) } }
        v.lastEmptied?.let { e -> Rare("The bag isn't empty, ${e.shownLeft} g left") { on.undo(e) } }
    }
    }
}
@Composable private fun Dated(label: String, d: LocalDate?, today: LocalDate, modifier: Modifier, set: (LocalDate?) -> Unit) { val c = LocalContext.current
    Column(modifier.tap(onClick = { pickDate(c, d, today, set) }).padding(top = 9.dp)) { T(label, 14, C.mut); T(d?.let { "${it.short()} ${it.year}" } ?: "Add", 18, if (d == null) C.off else C.ink, W6, Modifier.padding(top = 2.dp, bottom = 9.dp)); Box(Modifier.fillMaxWidth().height(1.dp).background(C.line)) }
}
/** The phone's own calendar. */
fun pickDate(c: android.content.Context, d: LocalDate?, today: LocalDate, set: (LocalDate) -> Unit) { val s = d ?: today
    android.app.DatePickerDialog(c, android.R.style.Theme_DeviceDefault_Dialog_Alert, { _, y, m, x -> set(LocalDate.of(y, m + 1, x)) }, s.year, s.monthValue - 1, s.dayOfMonth).apply { datePicker.maxDate = today.atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }.show()
}
