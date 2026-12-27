package coffee.app.ui

import android.graphics.Paint
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.ble.Link
import coffee.app.brew.SplitState
import coffee.app.data.*
import coffee.core.*
import java.time.LocalDate

/** The steps of adding bags. [Same]: this coffee may be there already. */
enum class Add { Scan, Link, Web, Form, Weight, Same, Tag }
/** What's known so far about bags that were just bought. [day]: when it was roasted. */
@kotlinx.serialization.Serializable data class NewBag(val coffee: Map<String, String> = emptyMap(), val decaf: Boolean = false, val day: Long? = null, val noDay: Boolean = false, val grams: Int = 0, val same: Long? = null, /** Looked at the ones much alike: it's none of them. */ val other: Boolean = false, val bags: Int = 1, /** Of the bags so far, null for none. */ val tags: List<String?> = emptyList(), val step: Add = Add.Form, val mine: Set<String> = emptySet(), /** From the shop's page. */ val web: Map<Info, String> = emptyMap(), val link: String? = null, /** The page that was opened in the end. */ val page: String = "", /** "72.50 PLN" */ val price: String = "", /** For a price that isn't typed yet. Empty: the one from the settings. */ val currency: String = "", /** Null: today. */ val bought: Long? = null, val shop: String = "") {
    fun with(found: Map<Info, String>): NewBag { fun open(k: String) = k !in mine
        val g = if (open("grams")) found[Info.Weight]?.toInt() ?: grams else grams
        return copy(price = if (open("price")) found.priceFor(g, web) ?: price else price, coffee = coffee + found.mapNotNull { (i, v) -> KEYS[i]?.takeIf(::open)?.let { it to v } }, decaf = if (open("decaf")) Info.Decaf in found || decaf else decaf,
            day = if (open("day")) found[Info.Date]?.let { LocalDate.parse(it).toEpochDay() } ?: day else day, grams = g)
    }
    /** The weight was picked. The price of another size is no longer right. */
    fun weighing(g: Int) = copy(grams = g, step = Add.Form, mine = mine + "grams", price = if ("price" in mine) price else mapOf(Info.Price to price).priceFor(g, web).orEmpty())
    fun paidIn(c: String) = if (price.isEmpty()) copy(currency = c) else copy(currency = c, price = "${price.substringBefore(' ')} $c", mine = mine + "price")
    /** For another page: only what was typed stays. */
    fun fresh() = copy(web = emptyMap(), coffee = coffee.filterKeys { it in mine }, decaf = decaf && "decaf" in mine, price = if ("price" in mine) price else "")
    /** A roaster that was read is written like before. */
    fun spelled(lib: Library) = if ("roaster" in mine || this["roaster"].isEmpty()) this else copy(coffee = coffee + ("roaster" to lib.roaster(this["roaster"])))
    fun typed(k: String, v: String) = copy(coffee = coffee + (k to v), mine = mine + k)
    operator fun get(k: String) = coffee[k].orEmpty()
    val ready get() = this["name"].isNotBlank() && (day != null || noDay) && grams > 0
    fun toCoffee() = KEYS.entries.fold(Coffee(name = this["name"].trim(), decaf = decaf)) { c, (i, k) -> c.with(i, this[k]) }
    fun toPurchase() = Purchase(tenths = grams * 10, bags = bags, roasted = day?.let(LocalDate::ofEpochDay), bought = bought?.let(LocalDate::ofEpochDay), shop = shop, website = page).harvested(this["harvest"])
    val facts get() = KEYS.entries.associate { (i, k) -> i to this[k] }.filter { it.key != Info.Name && it.value.isNotEmpty() }
    /** The coffees this could be, with whether it's sure because of the name. */
    fun known(lib: Library): Pair<List<CoffeeView>, Boolean> = if (same != null) emptyList<CoffeeView>() to false else lib.named(this["name"])?.let { listOf(it) to true } ?: ((if (other) emptyList() else toCoffee().let { c -> lib.like(Look(c.name, c.roaster, c.country, c.process, c.variety, setOf(page) - "")) }.take(4)) to false)
    companion object { const val MOST = 20; val Saver = androidx.compose.runtime.saveable.Saver<NewBag, String>({ json.encodeToString(serializer(), it) }, { json.decodeFromString(it) }) }
}
// the country first, the region is looked up in its list
private val KEYS = listOf(Info.Name, Info.Country, Info.Taste, Info.Process, Info.Region, Info.Farm, Info.Variety, Info.Altitude, Info.Harvest, Info.Roaster, Info.RoastedFor, Info.Score).associateWith { i -> i.name.replaceFirstChar(Char::lowercase) }
private val WEIGHTS = listOf(100, 125, 200, 250, 340, 350, 500, 1000)

/** What the model is doing with this coffee. */
data class Reading(val on: Boolean = false, val trouble: String = "")
@Composable fun ReadingLine(r: Reading, modifier: Modifier = Modifier, again: (() -> Unit)? = null) {
    if (!r.on && r.trouble.isEmpty()) return
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val a = if (r.on) rememberInfiniteTransition().animateFloat(1f, .25f, infiniteRepeatable(tween(700), RepeatMode.Reverse)) else null
        Lamp(if (r.on) C.ink else C.rate, Modifier.graphicsLayer { alpha = a?.value ?: 1f })
        T(if (r.on) "Reading" else r.trouble, 16, if (r.on) C.mut else C.ink, height = 1.25, modifier = Modifier.weight(1f)); if (!r.on && again != null) Small("Try again", onClick = again)
    }
}

/** How much is in a bag: the common sizes, or any other. */
@Composable fun Weights(set: (Int) -> Unit) = Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp)) {
    Title("Bag weight"); var t by remember { mutableStateOf("") }
    Pairs(WEIGHTS) { x, m -> Box(m.height(78.dp).background(C.tile, RoundedCornerShape(18.dp)).tap { set(x) }, Alignment.Center) { T(unit("$x", "g", 18.sp), 32, weight = W5, font = Mono, spacing = -.05) } }
    val done = { t.toIntOrNull()?.takeIf { it > 0 }?.let { set(it) }; Unit }
    BasicTextField(t, { x -> t = x.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth().semantics { contentDescription = "Other weight in grams" }, textStyle = TextStyle(C.ink, 30.sp, W5, fontFamily = Mono), cursorBrush = SolidColor(C.ink), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done), keyboardActions = KeyboardActions { done() }) { inner ->
        Row(Modifier.fillMaxWidth().height(78.dp).background(C.tile, RoundedCornerShape(18.dp)).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f), Alignment.CenterStart) { if (t.isEmpty()) T("Other", 21, C.mut, W5); inner() }; if (t.isEmpty()) T("g", 18, C.mut) else Small("Done", chosen = true, onClick = done) }
    }
}

interface NewActions { fun link(); fun back(); /** For the next bag, null for none. */ fun tag(id: String?); fun finish(n: NewBag); fun turnOnNfc() }
/** Adding bags: details from the camera or typed, weight, then a tag for each. [twice]: the tag is on another one of them. [other]: the scanned tag is still on a bag with coffee in it. */
@Composable fun NewPage(n: NewBag, set: (NewBag) -> Unit, lib: Library, today: LocalDate, nfc: Boolean?, failed: Boolean, twice: Boolean, first: Int, other: Bag?, reading: Reading, reuse: (Boolean) -> Unit, on: NewActions) {
    val back = { if (other != null) reuse(false) else if (n.step == Add.Form && n.same != null) set(n.copy(same = null, step = Add.Same)) else if (n.step == Add.Form) on.back() else if (n.step == Add.Tag && n.tags.size > first) set(n.copy(tags = n.tags.dropLast(1))) else set(n.copy(step = Add.Form)) }
    androidx.activity.compose.BackHandler(onBack = back)
    if (other != null) return NotEmpty(other, lib.coffee(other.coffeeId)?.coffee?.name.orEmpty(), reuse)
    val scroll = rememberScrollState(); var pick by rememberSaveable { mutableStateOf<Info?>(null) }; var shop by rememberSaveable { mutableStateOf(false) }; var money by rememberSaveable { mutableStateOf(false) }; var roasted by rememberSaveable { mutableStateOf(false) }; var bought by rememberSaveable { mutableStateOf(false) }
    pick?.takeIf { n.step == Add.Form }?.let { i -> val k = KEYS.getValue(i); return PickFact(i, n[k], n["country"], lib.had(i, n["country"]), { set(n.typed(k, it)) }) { pick = null } }
    if (shop) return PickShop(n.shop, lib.shops, lib.shop(n.page, n["roaster"]), { set(n.copy(shop = it, mine = n.mine + "shop")) }) { shop = false }
    if (money) return CurrencyPage(n.price.substringAfter(' ', n.currency.ifEmpty { lib.settings.currency }), { money = false }) { set(n.paidIn(it)); money = false }
    if (roasted) DateDialog("Roast date", n.day?.let(LocalDate::ofEpochDay), today, { set(n.copy(day = null, mine = n.mine + "day")) }, { roasted = false }) { set(n.copy(day = it.toEpochDay(), noDay = false, mine = n.mine + "day")) }
    if (bought) DateDialog("Purchase date", n.bought?.let(LocalDate::ofEpochDay), today, null, { bought = false }) { set(n.copy(bought = it.toEpochDay())) }
    Column(Modifier.fillMaxSize().imePadding()) {
        val rest = n.bags - n.tags.size
        if (n.step == Add.Tag) BackBar(back, if (rest > 1) "Skip the rest" else null) { on.finish(n) } else BackBar(back, if (n.step == Add.Form && n.same == null) "Link" else null, on::link)
        when (n.step) {
            Add.Form -> {
                Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 18.dp)) {
                    // one closure per field sees the newest state
                    val now by rememberUpdatedState(n); fun put(k: String, v: String) = set(now.typed(k, v))
                    fun one(k: String, f: (NewBag) -> NewBag) = set(f(now).let { it.copy(mine = it.mine + k) })
                    ReadingLine(reading, Modifier.padding(bottom = 10.dp))
                    if (n.same != null) Title(lib.coffee(n.same)?.coffee?.name.orEmpty()) else { Field("Name", n["name"], big = true) { put("name", it) }; if (n.other && lib.named(n["name"]) != null) T("Another coffee has this name", 15, C.warn, modifier = Modifier.padding(top = 5.dp)) }
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
                        val d = n.day?.let(LocalDate::ofEpochDay)
                        Box2("Roast date", AnnotatedString(d?.short(today) ?: if (n.noDay) "No date" else "Add"), d == null && !n.noDay, Modifier.weight(1f).fillMaxHeight()) { roasted = true }
                        Box2("Bag weight", if (n.grams > 0) unit("${n.grams}", "g", 15.sp) else AnnotatedString("Add"), n.grams == 0, Modifier.weight(1f).fillMaxHeight()) { set(n.copy(step = Add.Weight)) }
                    }
                    if (n.day == null && !n.noDay) Rare("No date on the bag") { set(n.copy(noDay = true, mine = n.mine + "day")) }
                    HowMany(n.bags, n.bags > 1) { set(n.copy(bags = n.bags + it)) }
                    @Composable fun part(s: String) = T(s, 22, weight = W6, modifier = Modifier.padding(top = 26.dp).asTitle())
                    part("Purchase"); BoughtFields(n, lib, today, ::one, { bought = true }, { money = true }) { shop = true }
                    // what it is, is known already if it was there before
                    if (n.same == null) { part("Beans"); FactFields({ n[KEYS.getValue(it)] }, { i, v -> put(KEYS.getValue(i), v) }, n.decaf, { one("decaf") { it.copy(decaf = !it.decaf) } }) { pick = it } }
                    Spacer(Modifier.height(10.dp))
                }
                Big("Save", Modifier.fillMaxWidth().padding(18.dp, 10.dp, 18.dp, 18.dp), enabled = n.ready) { val x = n.copy(tags = n.tags.take(n.bags)); if (n.known(lib).first.isNotEmpty()) set(x.copy(step = Add.Same)) else if (x.tags.size == x.bags || nfc == null) on.finish(x) else set(x.copy(step = Add.Tag)) }
            }
            Add.Weight -> Weights { set(n.weighing(it)) }
            Add.Same -> { val (l, sure) = n.known(lib)
                if (l.isEmpty()) LaunchedEffect(Unit) { set(n.copy(step = Add.Form)) }
                SamePage(l, sure, today, { v -> set(n.copy(same = v.coffee.id, step = Add.Form)) }) { set(n.copy(other = true, step = Add.Form)) }
            }
            else -> TagPage(n.tags.map { it != null }, n.bags, if (failed) FAILED else if (twice) "This tag is on another of these bags" else null, nfc, on::turnOnNfc) { on.tag(null) }
        }
    }
}
@Composable fun NotEmpty(b: Bag, name: String, reuse: (Boolean) -> Unit) = Column(Modifier.fillMaxSize().padding(18.dp)) {
    Title("This bag isn't empty yet", modifier = Modifier.padding(top = 40.dp))
    Column(Modifier.fillMaxWidth().background(C.tile, RoundedCornerShape(22.dp)).padding(18.dp)) { T(name, 23, weight = W6, height = 1.18); Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { MiniBag(b.shownLeft, b.isFrozen, large = true); T("${b.shownLeft} g left", 17, C.mut) } }
    Spacer(Modifier.weight(1f)); Big("It's empty, use it again", Modifier.fillMaxWidth()) { reuse(true) }; Spacer(Modifier.height(10.dp)); Big("Use another bag", Modifier.fillMaxWidth(), false) { reuse(false) }
}

interface SplitActions { fun tare(); fun stop(); fun keep(); fun connect(); fun done(empty: Boolean) }
private const val FAILED = "The tag couldn't be written, hold it still"
private val SPLIT_ICONS = listOf(R.drawable.ic_split_bag, R.drawable.ic_step_bean, R.drawable.ic_split_tag); private val SPLIT_COLORS = listOf(Color(0xFFC9C6C3), Color(0xFFC4875A), Color(0xFF8FC1F0))
/** Filling small bags for the freezer. The scale shows what's in the bag; scanning its tag saves it. */
@Composable fun SplitPage(s: SplitState, link: Link, failed: Boolean, other: Bag?, otherName: String, reuse: (Boolean) -> Unit, on: SplitActions) = FixedText {
    if (other != null) return@FixedText NotEmpty(other, otherName, reuse)
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
        val w = minOf(maxWidth.value, 430f); val h = maxHeight.value; val top = if (h < 700) 72f else 88f; val paint = rememberDial(); val linked = link == Link.On; val empty = s.phase == Fill.Wait || s.phase == Fill.Taring; val soft by soften((if (s.off || empty) s.now.coerceAtLeast(0) else s.shown) / 10.0, s.made.size, 60.0)
        Box(Modifier.width(w.dp).fillMaxHeight()) {
            val ring = Ring(0.0, 30 / 45.0, 1.0, 10.0, bands = if (empty) emptyList() else listOf(1e4 to Tone.Beans)).let { if (s.off) it.copy(next = s.shown / 10.0, marks = listOf(s.shown / 10.0), keep = Tone.Beans) else it }; Canvas(Modifier.fillMaxSize()) { inDp { c -> paint.draw(c, w, top, dialScale(h), size.height / density, listOf(ring), soft); paint.pointer(c, w, top) } }
            val n = if (empty) 0 else if (s.phase == Fill.Fill) 1 else 2
            StepRing(n, listOf("Empty bag", "Fill", if (s.phase == Fill.Saved) "Saved" else "Scan tag")[n], if (s.phase == Fill.Saved) SPLIT_ICONS.dropLast(1) + R.drawable.ic_split_saved else SPLIT_ICONS, SPLIT_COLORS, w, top, Modifier.fillMaxWidth().height(120.dp))
            Column(Modifier.fillMaxSize().padding(18.dp, 90.dp, 18.dp, 16.dp)) {
                Spacer(Modifier.weight(1f)); val mono = LocalContext.current; val p = remember { Paint().apply { typeface = androidx.core.content.res.ResourcesCompat.getFont(mono, R.font.mono_medium); textSize = 100f } }
                T(unit(if (linked) grams(s.now) else if (s.shown > 0) grams(s.shown) else "–", "g", .36.em), minOf(104f, (w - 80) / ((if (s.off) 6 else 4) * p.measureText("0") + 60) * 100), if (linked && !s.off) C.ink else C.dim, W5, Modifier.fillMaxWidth(), Mono, TextAlign.Center, 1.0, -.06, 1)
                Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(0.dp), Alignment.TopCenter) { if (linked && s.off) Kept(grams(s.shown), 0) }
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
                @OptIn(ExperimentalLayoutApi::class) FlowRow(Modifier.weight(1f), Arrangement.spacedBy(9.dp), Arrangement.spacedBy(9.dp), itemVerticalAlignment = Alignment.Bottom) {
                    val left = wholeGrams(s.left); Box(Modifier.size(74.dp, 80.dp), Alignment.Center) { Pouch(left.coerceAtLeast(0) / wholeGrams(s.bag.startTenths).coerceAtLeast(1).toFloat(), Modifier.fillMaxSize()); T(if (left < 0) "+${-left}" else "$left", 20, weight = W5, font = Mono, modifier = Modifier.padding(top = 20.dp)) }
                    s.made.forEach { MiniBag(wholeGrams(it), true) }
                }
                if (linked && s.phase != Fill.Saved) Small("Tare", Modifier.width(88.dp), color = C.inner, size = 17, height = 54.dp, onClick = on::tare)
                }
                if (failed) T(FAILED, 17, C.warn, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), align = TextAlign.Center)
                if (!linked) Big(if (link == Link.Connecting) "Connecting" else "Connect scale", Modifier.fillMaxWidth().padding(bottom = 10.dp), enabled = link == Link.Off, onClick = on::connect)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    Big(if (s.made.isEmpty()) "Cancel" else "Finish", Modifier.weight(1f), s.made.isNotEmpty() && !s.canSave && s.left < ASK_EMPTY, size = 17, onClick = on::stop); Big("Save without tag", Modifier.weight(1f), false, s.canSave, 17, onClick = on::keep)
                }
            }
        }
    }
}
@Composable fun SplitDone(s: SplitState, name: String, today: LocalDate, on: SplitActions) = Column(Modifier.fillMaxSize()) {
    val left = wholeGrams(s.rest); @Composable fun kv(k: String, v: String, u: String) { Rule(); Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.SpaceBetween) { T(k, 18, modifier = Modifier.alignByBaseline()); T(unit(v, u, 17.sp), 25, weight = W5, font = Mono, modifier = Modifier.alignByBaseline()) } }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp, 22.dp, 18.dp, 0.dp)) {
        Title(name); @OptIn(ExperimentalLayoutApi::class) FlowRow(Modifier.padding(top = 8.dp, bottom = 26.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp)) { s.made.forEach { MiniBag(wholeGrams(it), true, large = true) } }
        kv("Into the freezer", "${wholeGrams(s.made.sum())}", "g"); if (left < 0) kv("More than expected", "${-left}", "g") else kv("Left in the big bag", "$left", "g"); s.bag.ageDays(today)?.let { kv("Age when frozen", "$it", if (it == 1) "day" else "days") }
    }
    Column(Modifier.padding(18.dp, 10.dp, 18.dp, 18.dp), Arrangement.spacedBy(10.dp)) {
        if (s.rest < ASK_EMPTY) { T("Is the big bag empty?", 21, weight = W6); Big("Yes, it's empty", Modifier.fillMaxWidth()) { on.done(true) }; Big("No, there's some left", Modifier.fillMaxWidth(), false) { on.done(false) } } else Big("Done", Modifier.fillMaxWidth()) { on.done(false) }
    }
}
