package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.LocalDate

// everything that was ever bought, by order

/** Above the coffees and the purchases: the way from one to the other, and to a new bag. */
@Composable fun HomeBar(now: Page, go: (Page) -> Unit, new: () -> Unit) = Row(Modifier.fillMaxWidth().height(70.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    val all = listOf(Page.Coffees to "Coffees", Page.Purchases to "Purchases"); val gap = 14.dp
    BoxWithConstraints(Modifier.weight(1f)) {
        // as large as every title, unless large letters on a small phone don't fit
        val m = rememberTextMeasurer(); val d = LocalDensity.current; val room = with(d) { (maxWidth - gap).toPx() }
        val size = remember(room, d) { TITLE * minOf(1f, room / all.sumOf { (_, s) -> m.measure(s, TextStyle(fontSize = TITLE.sp, fontWeight = W6, fontFamily = Geist, letterSpacing = (-.01).em)).size.width + 1 }) }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) { all.forEach { (p, s) -> val on = p == now
            Box(Modifier.height(50.dp).tap(selected = on) { go(p) }, Alignment.CenterStart) { T(s, size, if (on) C.ink else C.off, W6, if (on) Modifier.asTitle() else Modifier, height = 1.2, spacing = -.01, lines = 1) } } }
    }
    Box(Modifier.origin(C.tile)) { Chip(null, R.drawable.ic_plus, "New", onClick = new) }
}

private fun weight(tenths: Int) = if (tenths >= 10_000) "%.1f kg".format(java.util.Locale.US, tenths / 10_000.0) else "${wholeGrams(tenths)} g"

private sealed interface Bill { val key: String
    data class Month(val title: String, val cost: String) : Bill { override val key get() = "m$title" }
    data class Shop(val o: Order) : Bill { override val key get() = "s${o.items[0].id}" }
    data class One(val p: Purchase, val last: Boolean) : Bill { override val key get() = "p${p.id}" }
}
private fun bills(l: List<Purchase>, home: String, today: LocalDate): List<Bill> = l.orders().groupBy { o -> o.day?.let { monthTitle(it.year * 12 + it.monthValue - 1, today) } ?: "No date" }.flatMap { (month, orders) ->
    listOf(Bill.Month(month, orders.flatMap { it.items }.paid(home)?.let(::money).orEmpty())) + orders.flatMap { o -> listOf(Bill.Shop(o)) + o.items.mapIndexed { i, p -> Bill.One(p, i == o.items.lastIndex) } }
}

/** [added]: the one that was just bought, to be seen when coming back. */
@Composable fun PurchasesPage(lib: Library, today: LocalDate, room: Dp, added: Long?, seen: () -> Unit, go: (Page) -> Unit, new: () -> Unit, open: (Purchase) -> Unit) = Column(Modifier.fillMaxSize()) {
    HomeBar(Page.Purchases, go, new)
    val home = lib.settings.currency; val all = lib.purchases; val l = remember(all, home, today) { bills(all, home, today) }; val list = rememberLazyListState()
    LaunchedEffect(added, l) { val at = l.indexOfFirst { it is Bill.One && it.p.id == added }; if (at >= 0) { val top = l.subList(0, at).indexOfLast { it is Bill.Shop }
        // the total is above them. A new one is mostly at the very top.
        list.scrollToItem(if (top <= 1) 0 else top + 1); seen() } }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room)) {
        if (all.isEmpty()) { if (lib.loaded) item { T("No purchases", 19, C.mut, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 90.dp)) } }
        else item("total") { Total(all, home) }
        items(l, { it.key }, { it::class }) { b -> when (b) {
            is Bill.Month -> MonthLine(b.title, b.cost, Money.sign(home), "Spent")
            is Bill.Shop -> Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(46.dp).thread(false, true), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.width(27.dp).background(C.black), Alignment.Center) { Ic(R.drawable.ic_receipt, 27, C.soft, Modifier.padding(vertical = 2.dp)) }
                T(b.o.shop.ifEmpty { "No shop" }, 18, weight = W6, height = 1.18, modifier = Modifier.weight(1f)); b.o.day?.let { T(it.short(today), 15, C.mut) }
            }
            is Bill.One -> { val v = lib.coffee(b.p.coffeeId); Paid(b.p, v?.coffee?.name.orEmpty(), v?.bags.orEmpty().any { it.purchase == b.p.id && it.emptied == null }, b.last, home) { open(b.p) } }
        } }
    }
}
/** The lines beside the large number end where it ends. */
@Composable private fun Total(all: List<Purchase>, home: String) = Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp)) {
    val paid = all.paid(home); val n = all.sumOf { it.bags }; val bags = if (n == 1) "1 bag" else "$n bags"; val kg = weight(all.tenths)
    T(if (paid != null) unit(money(paid), Money.sign(home), .72.em) else unit(kg.substringBefore(' '), kg.substringAfter(' '), .72.em), 47, weight = W5, modifier = Modifier.alignBy(FirstBaseline), font = Mono, height = 1.0, spacing = -.05, lines = 1)
    T(listOfNotNull(if (paid != null) "$kg in $bags" else "in $bags", all.perKg(home)?.let { "${money(it)} ${Money.sign(home)}/kg" }).joinToString("\n"), 15, C.mut, modifier = Modifier.weight(1f).alignBy(LastBaseline), align = TextAlign.End, height = 23 / 15.0)
}
/** [left]: there's still some of it. */
@Composable private fun Paid(p: Purchase, name: String, left: Boolean, last: Boolean, home: String, open: () -> Unit) = Row(Modifier.fillMaxWidth().thread(true, !last, 23.dp).tap(onClick = open).semantics { stateDescription = if (left) "Some left" else "Finished" }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp)) {
    Box(Modifier.size(27.dp).background(if (left) C.ink else C.black, CircleShape).border(2.5.dp, if (left) C.ink else C.bad, CircleShape))
    Column(Modifier.weight(1f).alignBy(FirstBaseline)) { T(name, 18, weight = W6, height = 22 / 18.0); T(p.size, 15, C.mut, height = 20 / 15.0) }
    p.price?.let { x -> val a = x.inside(home); val sign = Money.sign(if (a == null) x.currency else home)
        Column(Modifier.alignBy(FirstBaseline), horizontalAlignment = Alignment.End) { T(unit(money((a ?: (x.cents / 100.0)) * p.bags), sign, 14.sp), 19, weight = W5, font = Mono, height = 22 / 19.0, spacing = -.05, lines = 1); if (p.tenths > 0) T(x.perKg(p.tenths, home), 15, C.mut, height = 20 / 15.0, lines = 1) } }
}
