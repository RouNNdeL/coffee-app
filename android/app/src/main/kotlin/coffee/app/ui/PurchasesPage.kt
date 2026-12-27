package coffee.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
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
import kotlin.math.roundToInt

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
    data class Shop(val o: Order, /** Only if every price in it is known. */ val total: String?) : Bill { override val key get() = "s${o.items[0].id}" }
}
private fun bills(l: List<Purchase>, home: String, today: LocalDate): List<Bill> = l.orders().groupBy { o -> o.day?.let { monthTitle(it.year * 12 + it.monthValue - 1, today) } ?: "No date" }.flatMap { (month, orders) ->
    listOf(Bill.Month(month, orders.flatMap { it.items }.paid(home)?.let(::money).orEmpty())) + orders.map { o -> Bill.Shop(o, o.items.takeIf { x -> x.size > 1 && x.all { it.price?.inside(home) != null } }?.paid(home)?.let(::money)) }
}

/** [added]: the one that was just bought, to be seen when coming back. */
@Composable fun PurchasesPage(lib: Library, today: LocalDate, room: Dp, added: Long?, seen: () -> Unit, go: (Page) -> Unit, new: () -> Unit, open: (Purchase) -> Unit) = Column(Modifier.fillMaxSize()) {
    HomeBar(Page.Purchases, go, new)
    val home = lib.settings.currency; val all = lib.purchases; val l = remember(all, home, today) { bills(all, home, today) }; val list = rememberLazyListState()
    // the total is above them. A new one is mostly at the very top.
    LaunchedEffect(added, l) { val at = l.indexOfFirst { b -> b is Bill.Shop && b.o.items.any { it.id == added } }; if (at >= 0) { list.scrollToItem(if (at == 1) 0 else at + 1); seen() } }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(18.dp, 0.dp, 18.dp, 18.dp + room)) {
        if (all.isEmpty()) { if (lib.loaded) item { T("No purchases", 19, C.mut, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 90.dp)) } }
        else item("total") { Total(all, home) }
        items(l, { it.key }, { it::class }) { b -> when (b) {
            is Bill.Month -> MonthLine(b.title, b.cost, Money.sign(home), "Spent")
            is Bill.Shop -> Receipt(Modifier.padding(top = 4.dp, bottom = 5.dp)) { ReceiptHead(b.o.shop, b.o.day?.short(today)); Dashes(Modifier.padding(top = 10.dp, bottom = 5.dp))
                b.o.items.forEach { p -> Paid(p, lib.coffee(p.coffeeId)?.coffee?.name.orEmpty(), home) { open(p) } }
                b.total?.let { x -> Dashes(Modifier.padding(top = 6.dp, bottom = 11.dp)); Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) { T("Total", 15, C.soft, modifier = Modifier.alignByBaseline()); T(unit(x, Money.sign(home), 14.sp), 19, weight = W5, modifier = Modifier.alignByBaseline(), font = Mono, spacing = -.05, lines = 1) } }
            }
        } }
    }
}
/** The lines beside the large number end where it ends. */
@Composable private fun Total(all: List<Purchase>, home: String) = Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp)) {
    val paid = all.paid(home); val n = all.sumOf { it.bags }; val bags = if (n == 1) "1 bag" else "$n bags"; val kg = weight(all.tenths)
    T(if (paid != null) unit(money(paid), Money.sign(home), .72.em) else unit(kg.substringBefore(' '), kg.substringAfter(' '), .72.em), 47, weight = W5, modifier = Modifier.alignBy(FirstBaseline), font = Mono, height = 1.0, spacing = -.05, lines = 1)
    T(listOfNotNull(if (paid != null) "$kg in $bags" else "in $bags", all.perKg(home)?.let { "${money(it)} ${Money.sign(home)}/kg" }).joinToString("\n"), 15, C.mut, modifier = Modifier.weight(1f).alignBy(LastBaseline), align = TextAlign.End, height = 23 / 15.0)
}
@Composable private fun Paid(p: Purchase, name: String, home: String, open: () -> Unit) = Row(Modifier.fillMaxWidth().tap(onClick = open).padding(vertical = 7.dp), Arrangement.spacedBy(14.dp)) {
    Column(Modifier.weight(1f).alignBy(FirstBaseline)) { T(name, 18, weight = W6, height = 22 / 18.0); T(p.size, 15, C.mut, height = 20 / 15.0) }
    p.price?.let { x -> val a = x.inside(home); val sign = Money.sign(if (a == null) x.currency else home)
        Column(Modifier.alignBy(FirstBaseline), horizontalAlignment = Alignment.End) { T(unit(money((a ?: (x.cents / 100.0)) * p.bags), sign, 14.sp), 19, weight = W5, font = Mono, height = 22 / 19.0, spacing = -.05, lines = 1); if (p.tenths > 0) T(x.perKg(p.tenths, home), 15, C.mut, height = 20 / 15.0, lines = 1) } }
}

// what a receipt is made of

/** Every time one coffee was bought, on a single receipt. */
@Composable fun ReceiptOf(all: List<Purchase>, today: LocalDate, home: String, modifier: Modifier = Modifier, open: (Purchase) -> Unit) = Receipt(modifier) { all.forEachIndexed { i, p ->
    if (i > 0) Dashes(Modifier.padding(vertical = 6.dp))
    Column(Modifier.fillMaxWidth().tap(onClick = { open(p) }).padding(vertical = if (i == 0) 0.dp else 7.dp).padding(bottom = if (i == 0) 7.dp else 0.dp)) {
        ReceiptHead(p.shop, p.bought?.short(today) ?: if (p.roasted == null) "No date" else null, true)
        Row(Modifier.fillMaxWidth().padding(top = 9.dp), Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f).alignBy(FirstBaseline)) { T(p.size, 18, weight = W6, height = 22 / 18.0); p.roasted?.let { T("Roasted ${it.short(today)}", 15, C.mut, height = 20 / 15.0) } }
            p.price?.takeIf { p.tenths > 0 }?.perKg(p.tenths, home)?.let { T(unit(it.substringBeforeLast(' '), it.substringAfterLast(' '), 14.sp), 19, weight = W5, modifier = Modifier.alignBy(FirstBaseline), font = Mono, height = 22 / 19.0, spacing = -.05, lines = 1) }
        }
    }
} }
@Composable private fun Receipt(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().background(C.tile, Torn).padding(16.dp, 14.dp, 16.dp, 17.dp), content = content)
@Composable private fun ReceiptHead(shop: String, day: String?, /** To show that it can be opened. */ arrow: Boolean = false) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    T(shop.ifEmpty { "No shop" }, 15, C.soft, W5, Modifier.weight(1f)); day?.let { T(it, 15, C.soft, lines = 1) }; if (arrow) Ic(R.drawable.ic_right, 17, C.mut)
}
@Composable private fun Dashes(modifier: Modifier) { val line = C.chosen; Spacer(modifier.fillMaxWidth().height(2.dp).drawBehind { drawLine(line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))) }) }
/** Round at the top, torn off at the bottom. */
private object Torn : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = with(density) { val r = 16.dp.toPx(); val deep = 7.dp.toPx(); val n = (size.width / 14.dp.toPx()).roundToInt().coerceAtLeast(1); val w = size.width / n; val y = size.height - deep
        Outline.Generic(Path().apply { moveTo(0f, y); lineTo(0f, r); quadraticTo(0f, 0f, r, 0f); lineTo(size.width - r, 0f); quadraticTo(size.width, 0f, size.width, r); lineTo(size.width, y)
            for (i in n downTo 1) { lineTo((i - .5f) * w, size.height); lineTo((i - 1) * w, y) }; close() })
    }
}
