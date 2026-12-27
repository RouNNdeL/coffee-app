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

/** The steps of adding a bag. [Same]: this coffee is already there. */
enum class Add { Scan, Link, Web, Form, Weight, Same, Tag }
/** What's known about a new bag so far. */
@kotlinx.serialization.Serializable data class NewBag(val coffee: Map<String, String> = emptyMap(), val decaf: Boolean = false, val day: Long? = null, val noDay: Boolean = false, val grams: Int = 0, val same: Long? = null, val tag: String? = null, val step: Add = Add.Form, val mine: Set<String> = emptySet(), /** From the shop's page. */ val web: Map<Info, String> = emptyMap(), val link: String? = null, /** The page that was opened in the end. */ val page: String = "", /** "72.50 PLN" */ val price: String = "") {
    fun with(found: Map<Info, String>): NewBag { fun open(k: String) = k !in mine
        val g = if (open("grams")) found[Info.Weight]?.toInt() ?: grams else grams
        return copy(price = if (open("price")) found.priceFor(g, web) ?: price else price, coffee = coffee + found.mapNotNull { (i, v) -> KEYS[i]?.takeIf(::open)?.let { it to v } }, decaf = if (open("decaf")) Info.Decaf in found || decaf else decaf,
            day = if (open("day")) found[Info.Date]?.let { LocalDate.parse(it).toEpochDay() } ?: day else day, grams = g)
    }
    /** The weight was picked. The price of another size is no longer right. */
    fun weighing(g: Int) = copy(grams = g, step = Add.Form, mine = mine + "grams", price = if ("price" in mine) price else mapOf(Info.Price to price).priceFor(g, web).orEmpty())
    /** For another page: only what was typed stays. */
    fun fresh() = copy(web = emptyMap(), coffee = coffee.filterKeys { it in mine }, decaf = decaf && "decaf" in mine, price = if ("price" in mine) price else "")
    operator fun get(k: String) = coffee[k].orEmpty()
    val ready get() = this["name"].isNotBlank() && (day != null || noDay) && grams > 0
    fun toCoffee() = KEYS.entries.fold(Coffee(name = this["name"].trim(), decaf = decaf, website = page)) { c, (i, k) -> c.with(i, this[k]) }
    companion object { val Saver = androidx.compose.runtime.saveable.Saver<NewBag, String>({ json.encodeToString(serializer(), it) }, { json.decodeFromString(it) }) }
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

interface NewActions { fun link(); fun back(); fun finish(n: NewBag); fun turnOnNfc() }
/** Adding a bag: details from the camera or typed, weight, then its tag. [other]: the scanned tag is still on a bag with coffee in it. */
@Composable fun NewPage(n: NewBag, set: (NewBag) -> Unit, lib: Library, today: LocalDate, nfc: Boolean?, failed: Boolean, other: Bag?, reading: Reading, reuse: (Boolean) -> Unit, on: NewActions) {
    val c = LocalContext.current; val back = { if (other != null) reuse(false) else if (n.step == Add.Form) on.back() else set(n.copy(step = Add.Form)) }
    androidx.activity.compose.BackHandler(onBack = back)
    if (other != null) return NotEmpty(other, lib.coffee(other.coffeeId)?.coffee?.name.orEmpty(), reuse)
    val scroll = rememberScrollState(); var pick by rememberSaveable { mutableStateOf<Info?>(null) }
    pick?.takeIf { n.step == Add.Form }?.let { i -> val k = KEYS.getValue(i); return PickFact(i, n[k], n["country"], lib.had(i, n["country"]), { set(n.copy(coffee = n.coffee + (k to it), mine = n.mine + k)) }) { pick = null } }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(back, if (n.step == Add.Form && n.same == null) "Link" else null, on::link)
        when (n.step) {
            Add.Form -> {
                Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 18.dp)) {
                    // one closure per field sees the newest state
                    val now by rememberUpdatedState(n); val put2 by rememberUpdatedState<(String, String) -> Unit> { k, v -> set(now.copy(coffee = now.coffee + (k to v), mine = now.mine + k)) }
                    ReadingLine(reading, Modifier.padding(bottom = 10.dp))
                    if (n.same != null) Title(n["name"]) else Field("Name", n["name"], big = true) { put2("name", it) }
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
                        val d = n.day?.let(LocalDate::ofEpochDay)
                        Box2("Roast date", AnnotatedString(d?.short(today) ?: if (n.noDay) "No date" else "Add"), d == null && !n.noDay, d == null, Modifier.weight(1f).fillMaxHeight()) { pickDate(c, d, today) { set(n.copy(day = it.toEpochDay(), noDay = false, mine = n.mine + "day")) } }
                        Box2("Bag weight", if (n.grams > 0) unit("${n.grams}", "g", 19.sp) else AnnotatedString("Add"), n.grams == 0, n.grams == 0, Modifier.weight(1f).fillMaxHeight()) { set(n.copy(step = Add.Weight)) }
                    }
                    if (n.day == null && !n.noDay) Rare("No date on the bag") { set(n.copy(noDay = true, mine = n.mine + "day")) }
                    if (n.same == null) {
                        FactFields({ n[KEYS.getValue(it)] }, { i, v -> put2(KEYS.getValue(i), v) }) { pick = it }
                    }
                    // a bag of a known coffee only has a price of its own
                    val price: @Composable (Modifier) -> Unit = { m -> PriceField(n.price, lib.settings.currency, m) { set(now.copy(price = it, mine = now.mine + "price")) } }
                    if (n.same != null) price(Modifier.fillMaxWidth()) else Pairs(listOf(Info.Price, Info.Decaf)) { i, m -> if (i == Info.Price) price(m) else Check("Decaf", n.decaf, m) { set(now.copy(decaf = !now.decaf, mine = now.mine + "decaf")) } }
                    Spacer(Modifier.height(10.dp))
                }
                Big("Save", Modifier.fillMaxWidth().padding(18.dp, 10.dp, 18.dp, 18.dp), enabled = n.ready) { if (n.same == null && lib.named(n["name"]) != null) set(n.copy(step = Add.Same)) else if (n.tag != null || nfc == null) on.finish(n) else set(n.copy(step = Add.Tag)) }
            }
            Add.Weight -> Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp)) {
                Title("Bag weight"); var t by remember { mutableStateOf("") }
                Pairs(WEIGHTS) { x, m -> Box(m.height(78.dp).background(C.tile, RoundedCornerShape(18.dp)).tap { set(n.weighing(x)) }, Alignment.Center) { T(unit("$x", "g", 18.sp), 32, weight = W5, font = Mono, spacing = -.05) } }
                val done = { t.toIntOrNull()?.takeIf { it > 0 }?.let { set(n.weighing(it)) }; Unit }
                BasicTextField(t, { x -> t = x.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth().semantics { contentDescription = "Other weight in grams" }, textStyle = TextStyle(C.ink, 30.sp, W5, fontFamily = Mono), cursorBrush = SolidColor(C.ink), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done), keyboardActions = KeyboardActions { done() }) { inner ->
                    Row(Modifier.fillMaxWidth().height(78.dp).background(C.tile, RoundedCornerShape(18.dp)).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f), Alignment.CenterStart) { if (t.isEmpty()) T("Other", 21, C.mut, W5); inner() }; if (t.isEmpty()) T("g", 18, C.mut) else Small("Done", chosen = true, onClick = done) }
                }
            }
            Add.Same -> { val k = lib.named(n["name"])
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                    Title("You've had this one before")
                    if (k != null) Column(Modifier.fillMaxWidth().background(C.tile, RoundedCornerShape(22.dp)).padding(18.dp)) {
                        T(k.coffee.name, 23, weight = W6, height = 1.18); k.bags.maxByOrNull { it.id }?.roasted?.let { T("Last bag roasted ${it.short(today)}", 17, C.mut, modifier = Modifier.padding(top = 6.dp)) }
                        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(7.dp)) { k.brews.mapNotNull { it.rating }.take(7).forEach { Circle(it, 27) } }
                    }
                }
                Column(Modifier.padding(18.dp, 10.dp, 18.dp, 18.dp), Arrangement.spacedBy(10.dp)) { Big("Add as a new bag", Modifier.fillMaxWidth()) { k?.let { v -> set(n.copy(same = v.coffee.id, coffee = n.coffee + ("name" to v.coffee.name), step = Add.Form)) } }; Big("It's a different coffee", Modifier.fillMaxWidth(), false) { set(n.copy(step = Add.Form)) } }
            }
            else -> {
                Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(26.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Image(painterResource(R.drawable.ic_scan), null, Modifier.size(250.dp, 230.dp)); T("Scan tag", 30, weight = W6); if (failed) T(FAILED, 17, C.warn, align = TextAlign.Center); if (nfc == false) Small("Turn on NFC", chosen = true, onClick = on::turnOnNfc) }
                Big("No tag", Modifier.fillMaxWidth().padding(18.dp), false) { on.finish(n) }
            }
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
        val w = minOf(maxWidth.value, 430f); val h = maxHeight.value; val top = if (h < 700) 72f else 88f; val paint = rememberDial(); val linked = link == Link.On; val soft by soften((if (s.off) s.now.coerceAtLeast(0) else s.shown) / 10.0, s.made.size)
        Box(Modifier.width(w.dp).fillMaxHeight()) {
            val ring = Ring(0.0, 30 / 45.0, 1.0, 10.0, bands = listOf(1e4 to Tone.Beans)).let { if (s.off) it.copy(next = s.shown / 10.0, marks = listOf(s.shown / 10.0), keep = Tone.Beans) else it }; Canvas(Modifier.fillMaxSize()) { inDp { c -> paint.draw(c, w, top, dialScale(h), size.height / density, listOf(ring), soft); paint.pointer(c, w, top) } }
            val n = when (s.phase) { Fill.Wait, Fill.Taring -> 0; Fill.Fill -> 1; else -> 2 }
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
