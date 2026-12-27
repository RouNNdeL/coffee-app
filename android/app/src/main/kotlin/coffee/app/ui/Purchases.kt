package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.LocalDate

// what was bought, when, where and for how much: kept apart from what a coffee is

private fun weighed(tenths: Int) = if (tenths % 10 == 0) "${tenths / 10}" else grams(tenths)
/** "2 × 250 g" */
val Purchase.size get() = (if (bags > 1) "$bags × " else "") + "${weighed(tenths)} g"
fun Purchase.dated(today: LocalDate) = bought?.let { "Bought ${it.short(today)}" } ?: roasted?.let { "Roasted ${it.short(today)}" }

/** What's known about it, to read. */
fun Purchase.facts(today: LocalDate) = listOf("Purchase date" to bought?.short(today), "Roast date" to roasted?.short(today), "Bag weight" to "${weighed(tenths)} g",
    (if (bags > 1) "Price per bag" else "Price") to price?.text?.let { Facts.shown(Info.Price, it) }, "Shop" to shop, "Harvest" to harvest).mapNotNull { (l, x) -> if (x.isNullOrBlank()) null else l to x }
/** Labels with what's behind them, two next to each other. */
@Composable fun Shown(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(15.dp)) { Pairs(facts) { (l, x), m -> Column(m) { T(l, 14, C.label); T(x, 17, modifier = Modifier.padding(top = 2.dp)) } } }

/** What a coffee is, and every time it was bought, the newest first. */
@Composable fun DetailsPage(v: CoffeeView, today: LocalDate, home: String, room: Dp, back: () -> Unit, edit: () -> Unit, open: (Long) -> Unit) = Column(Modifier.fillMaxSize()) {
    val now = v.purchase
    val facts = (Info.BEANS.map { it.title to Facts.shown(it, v.coffee.fact(it)) } +
        listOf("Decaf" to if (v.coffee.decaf) "Yes" else "", "In all" to if (v.count > 1) "${v.totalG} g in ${v.count} bags" else "")).filter { it.second.isNotBlank() }
    BackBar(back, "Edit", edit)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp + room)) {
        Title(v.coffee.name, below = 4.dp); val taste = v.coffee.fact(Info.Taste); if (taste.isNotEmpty()) T(taste, 17, C.soft, height = 1.3)
        Shown(facts, Modifier.padding(2.dp, 18.dp, 2.dp, 0.dp))
        if (v.purchases.isNotEmpty()) T(if (v.purchases.size > 1) "Purchases" else "Purchase", 22, weight = W6, modifier = Modifier.padding(top = 30.dp, bottom = 4.dp).asTitle())
        v.purchases.forEachIndexed { i, p -> Bought(p, p == now, i == 0, i == v.purchases.lastIndex, today, home) { open(p.id) } }
    }
}
/** One purchase on the timeline. [now]: the bag in use is from it. */
@Composable private fun Bought(p: Purchase, now: Boolean, first: Boolean, last: Boolean, today: LocalDate, home: String, open: () -> Unit) = Row(Modifier.fillMaxWidth().drawBehind {
    val x = 13.5.dp.toPx(); val y = 28.5.dp.toPx(); drawLine(C.edge, Offset(x, if (first) y else 0f), Offset(x, if (last) y else size.height), 2.dp.toPx())
}.tap(onClick = open).padding(vertical = 15.dp), Arrangement.spacedBy(14.dp)) {
    Box(Modifier.size(27.dp).background(if (now) C.ink else C.black, CircleShape).border(2.5.dp, if (now) C.ink else C.bad, CircleShape))
    Column(Modifier.weight(1f)) {
        T(p.dated(today) ?: "No date", 18, weight = W6)
        // its date never breaks inside
        T(listOfNotNull(p.size + if (p.shop.isEmpty()) "" else " from ${p.shop}", p.roasted?.takeIf { p.bought != null }?.let { "roasted ${it.short(today)}".replace(' ', '\u00a0') }).joinToString(), 15, C.mut, height = 1.3, modifier = Modifier.padding(top = 3.dp))
    }
    // "288 zł/kg"
    p.price?.takeIf { p.tenths > 0 }?.perKg(p.tenths, home)?.let { T(unit(it.substringBeforeLast(' '), it.substringAfterLast(' '), 14.sp), 19, weight = W5, font = Mono, spacing = -.05, lines = 1) }
    Ic(R.drawable.ic_right, 20, C.mut, Modifier.padding(top = 3.dp))
}

/** One purchase, to correct. Everything counts at once. */
@Composable fun PurchasePage(p: Purchase, lib: Library, today: LocalDate, /** To its coffee, where that isn't the page before. */ to: (() -> Unit)?, back: () -> Unit, /** Whether one of its bags is still closed. */ spare: Boolean, set: ((Purchase) -> Purchase) -> Unit, weigh: (Int) -> Unit, count: (Int) -> Unit, /** With these brews, or null for the whole coffee. No function: not now, a brew is running. */ delete: ((List<BrewRow>?) -> Unit)?) {
    var ask by remember { mutableStateOf(false) }; val focus = LocalFocusManager.current; val v = lib.coffee(p.coffeeId); val only = v?.purchases?.size == 1
    val open = LocalUriHandler.current; var shop by rememberSaveable { mutableStateOf(false) }; var money by rememberSaveable { mutableStateOf(false) }; var paidIn by rememberSaveable { mutableStateOf("") }; var weight by rememberSaveable { mutableStateOf(false) }; var bought by rememberSaveable { mutableStateOf(false) }; var roasted by rememberSaveable { mutableStateOf(false) }
    if (shop) return PickShop(p.shop, lib.shops, lib.shop(p.website, lib.coffee(p.coffeeId)?.coffee?.roaster.orEmpty()), { x -> set { it.copy(shop = x) } }) { shop = false }
    val currency = paidIn.ifEmpty { lib.settings.currency }
    if (money) return CurrencyPage(p.price?.currency ?: currency, { money = false }) { x -> paidIn = x; set { it.priced(it.price?.text?.replaceAfter(' ', x).orEmpty(), today) }; money = false }
    if (weight) { val shut = { weight = false }; BackHandler(onBack = shut); return Column(Modifier.fillMaxSize().imePadding()) { BackBar(shut); Weights { weigh(it * 10); shut() } } }
    if (bought) DateDialog("Purchase date", p.bought, today, { set { it.copy(bought = null) } }, { bought = false }) { d -> set { it.on(d) } }
    if (roasted) DateDialog("Roast date", p.roasted, today, { set { it.copy(roasted = null) } }, { roasted = false }) { d -> set { it.copy(roasted = d) } }
    Box(Modifier.fillMaxSize()) { Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 18.dp)) {
            if (to == null) Title("Purchase", below = 2.dp) else { Row(Modifier.tap(onClick = to), verticalAlignment = Alignment.CenterVertically) { Title(v?.coffee?.name.orEmpty(), Modifier.weight(1f, false), 10.dp); Ic(R.drawable.ic_right, 24, C.off, Modifier.padding(bottom = 8.dp)) }; T("Purchase", 22, weight = W6, modifier = Modifier.asTitle()) }
            HowMany(p.bags, spare && p.bags > 1, count)
            Two({ m -> Picked("Purchase date", p.bought?.short(today).orEmpty(), m) { bought = true } }, { m -> Picked("Roast date", p.roasted?.short(today).orEmpty(), m) { roasted = true } })
            Two({ m -> Picked("Bag weight", weighed(p.tenths), m, "g") { weight = true } },
                { m -> PriceField(p.price?.text.orEmpty(), currency, p.bags, m, { money = true }) { x, c -> paidIn = c; set { it.priced(x, today) } } })
            Two({ m -> Picked("Shop", p.shop, m) { shop = true } }, { m -> Field("Harvest", p.harvest, m) { x -> set { it.harvested(x) } } })
            val url = link(p.website)
            Row(verticalAlignment = Alignment.Bottom) { Website(p.website, Modifier.weight(1f)) { x -> set { it.copy(website = x) } }
                if (url != null) Box(Modifier.size(50.dp).tap("Open ${host(url)}") { runCatching { open.openUri(url) } }, Alignment.CenterEnd) { Ic(R.drawable.ic_web, 24, C.soft) } }
            if (delete != null) Delete(if (only) "Delete coffee" else "Delete purchase") { focus.clearFocus(); ask = true }
        }
    }
        if (ask && delete != null && v != null) { val shut = { ask = false }
            if (only) DeleteCoffee(v, shut) { delete(null) } else { val bags = (v.open + v.frozen).filter { it.purchase == p.id && it.leftTenths > 0 }; val brews = lib.brewsOf(p)
                val about = listOfNotNull(p.size, p.shop.takeIf { it.isNotEmpty() }?.let { "from $it" }).joinToString(" ") + p.bought?.let { ", ${it.short(today)}" }.orEmpty()
                Sure("Delete this purchase?", about + if (bags.isEmpty()) "" else ". ${some(bags.size, "bag")} with ${wholeGrams(bags.sumOf { it.leftTenths })}\u00a0g ${if (bags.size == 1) "goes" else "go"} with it", shut) {
                    if (brews.isEmpty()) Answer("Delete") { shut(); delete(brews) }
                    else { val n = if (brews.size == 1) "brew" else "${brews.size} brews"; Answer("Keep its $n") { shut(); delete(emptyList()) }; Answer("Delete its $n too") { shut(); delete(brews) } }
                }
            }
        }
    }
}
private fun some(n: Int, what: String) = if (n == 1) "1 $what" else "$n ${what}s"
/** Asks whether the whole coffee can go. */
@Composable fun DeleteCoffee(v: CoffeeView, close: () -> Unit, delete: () -> Unit) { val with = listOf(v.purchases.size to "purchase", v.brews.size to "brew").filter { it.first > 0 }
    Sure("Delete this coffee?", with.joinToString(" and ") { some(it.first, it.second) } + if (with.sumOf { it.first } == 1) " goes with it" else " go with it", close) { Answer("Delete") { close(); delete() } }
}
@Composable fun Two(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) = Pairs(listOf(a, b)) { f, m -> f(m) }
/** Only whose page it is, as long as nothing is typed: the whole address is long. */
@Composable fun Website(url: String, modifier: Modifier = Modifier, set: (String) -> Unit) = Field("Website", url, modifier, quiet = { if (link(it) != null) host(it) else it }) { set(it) }

/** What's different every time, on the form for new bags. */
@Composable fun BoughtFields(n: NewBag, lib: Library, today: LocalDate, set: (String, (NewBag) -> NewBag) -> Unit, day: () -> Unit, currency: () -> Unit, shop: () -> Unit) { val d = n.bought?.let(LocalDate::ofEpochDay) ?: today
    Two({ m -> PriceField(n.price, n.currency.ifEmpty { lib.settings.currency }, n.bags, m, currency) { x, c -> set("price") { it.copy(price = x, currency = c) } } }, { m -> Picked("Purchase date", d.dayName(today).replaceFirstChar(Char::uppercase), m, tap = day) })
    Two({ m -> Picked("Shop", n.shop, m, tap = shop) }, { m -> Field("Harvest", n["harvest"], m) { x -> set("harvest") { it.copy(coffee = it.coffee + ("harvest" to x)) } } })
    Website(n.page) { x -> set("page") { it.copy(page = x) } }
}
/** How many equal ones. [less]: whether one can go. */
@Composable fun HowMany(n: Int, less: Boolean, by: (Int) -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 10.dp).background(C.tile, RoundedCornerShape(20.dp)).padding(14.dp, 8.dp, 8.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
    T("Bags", 15, C.mut, modifier = Modifier.weight(1f)); T("$n", 20, weight = W6, modifier = Modifier.padding(end = 18.dp).semantics { contentDescription = "Bags $n" }); Bits("Bags", less = less, more = n < NewBag.MOST, by = by)
}

/** The bags of one purchase, one after the other. [done]: whether each one so far got a tag. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun ColumnScope.TagPage(done: List<Boolean>, all: Int, trouble: String?, nfc: Boolean?, turnOn: () -> Unit, /** Goes on without one. */ none: (() -> Unit)?) {
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(26.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.ic_scan), null, Modifier.size(250.dp, if (all > 1) 200.dp else 230.dp)); T("Scan tag", 30, weight = W6)
        if (all > 1) FlowRow(Modifier.semantics(true) { contentDescription = "Bag ${done.size + 1} of $all" }, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) { repeat(all) { i -> Box(Modifier.size(44.dp, 46.dp), Alignment.Center) {
            Ic(R.drawable.ic_bag, 44, if (i == done.size) C.ink else if (done.getOrNull(i) == true) C.good else C.edge); if (done.getOrNull(i) == true) Box(Modifier.padding(top = 10.dp).size(22.dp).drawBehind { tick(C.good) })
        } } }
        if (trouble != null) T(trouble, 17, C.warn, align = TextAlign.Center); if (nfc == false) Small("Turn on NFC", chosen = true, onClick = turnOn)
    }
    if (none != null) Big("No tag", Modifier.fillMaxWidth().padding(18.dp), false, onClick = none)
}

/** Whether it's one of these. [sure]: it has the same name, otherwise it's only much alike. */
@Composable fun ColumnScope.SamePage(l: List<CoffeeView>, sure: Boolean, today: LocalDate, same: (CoffeeView) -> Unit, other: () -> Unit) { var at by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp)) {
        Title(if (sure) "You've had this one before" else if (l.size > 1) "Is it one of these?" else "Is it this one?", below = 4.dp)
        l.forEachIndexed { i, v -> CoffeeBox(v, today, l.size > 1 && i == at, if (l.size > 1) ({ at = i }) else null) }
    }
    Column(Modifier.padding(18.dp, 10.dp, 18.dp, 18.dp), Arrangement.spacedBy(10.dp)) { Big("Bought again", Modifier.fillMaxWidth()) { l.getOrNull(at)?.let(same) }; Big("It's a different coffee", Modifier.fillMaxWidth(), false, onClick = other) }
}
/** A coffee to tell apart from another one that's much alike. */
@Composable private fun CoffeeBox(v: CoffeeView, today: LocalDate, chosen: Boolean, tap: (() -> Unit)?) = Column(Modifier.fillMaxWidth().background(if (chosen) C.chosen else C.tile, RoundedCornerShape(22.dp)).then(if (tap != null) Modifier.tap(selected = chosen, onClick = tap) else Modifier).padding(18.dp)) {
    val quiet = if (chosen) C.ink else C.mut
    T(v.coffee.name, 21, weight = W6, height = 1.18); val about = listOf(v.coffee.roaster, v.coffee.process).filter { it.isNotEmpty() }.joinToString(); if (about.isNotEmpty()) T(about, 16, quiet, modifier = Modifier.padding(top = 5.dp))
    v.purchases.firstOrNull()?.dated(today)?.let { T(it, 16, quiet, modifier = Modifier.padding(top = 3.dp)) }
    val rated = v.brews.mapNotNull { it.rating }.take(7); if (rated.isNotEmpty()) Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(7.dp)) { rated.forEach { Circle(it, 24) } }
}

/** Two entries that are the same coffee become one. First which other one, then whose name and facts stay. */
@Composable fun MergePage(v: CoffeeView, lib: Library, today: LocalDate, back: () -> Unit, merge: (stays: Long, goes: Long) -> Unit) {
    var with by rememberSaveable { mutableStateOf<Long?>(null) }; var stays by rememberSaveable { mutableLongStateOf(v.coffee.id) }; val o = with?.let(lib::coffee)
    if (o == null) { BackHandler(onBack = back); val like = lib.like(v.look).filter { it.coffee.id != v.coffee.id }; val rest = lib.coffees.filter { it.coffee.id != v.coffee.id && it !in like }.sortedBy { plain(it.coffee.name) }
        Column(Modifier.fillMaxSize()) { BackBar(back); Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 24.dp)) {
            Title("Same as", below = 4.dp); T(v.coffee.name, 17, C.mut, height = 1.25, modifier = Modifier.padding(bottom = 16.dp))
            listOf("Much alike" to like, "Others" to rest).filter { it.second.isNotEmpty() }.forEach { (t, l) -> if (like.isNotEmpty()) T(t, 21, weight = W6, modifier = Modifier.padding(bottom = 10.dp).asTitle())
                Column(Modifier.fillMaxWidth().padding(bottom = 26.dp).background(C.tile, RoundedCornerShape(18.dp)).padding(15.dp, 3.dp)) { l.forEachIndexed { i, x -> if (i > 0) Rule()
                    Column(Modifier.fillMaxWidth().heightIn(58.dp).tap { with = x.coffee.id }.padding(vertical = 9.dp), Arrangement.Center) { T(x.coffee.name, 17, weight = W5, height = 1.18); if (x.coffee.roaster.isNotEmpty()) T(x.coffee.roaster, 14, C.mut, modifier = Modifier.padding(top = 2.dp)) } } } }
        } }
    } else { val no = { with = null; stays = v.coffee.id }; BackHandler(onBack = no)
        Column(Modifier.fillMaxSize()) { BackBar(no)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp)) { Title("Which one stays?", below = 4.dp)
                listOf(v, o).forEach { x -> CoffeeBox(x, today, x.coffee.id == stays) { stays = x.coffee.id } }
                fun many(n: Int, one: String, more: String) = if (n == 1) "1 $one" else "$n $more"
                T("It gets the other one's " + listOf(o, v).first { it.coffee.id != stays }.let { listOfNotNull(many(it.purchases.size, "purchase", "purchases"), it.brews.size.takeIf { n -> n > 0 }?.let { n -> many(n, "brew", "brews") }).joinToString(" and ") }, 17, C.mut, height = 1.3, modifier = Modifier.padding(4.dp, 8.dp))
            }
            Big("Make them one", Modifier.fillMaxWidth().padding(18.dp, 10.dp, 18.dp, 18.dp)) { merge(stays, if (stays == v.coffee.id) o.coffee.id else v.coffee.id) }
        }
    }
}
