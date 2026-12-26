package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.ble.*
import coffee.app.brew.*
import coffee.app.data.*
import coffee.app.nfc.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.time.*

@Serializable sealed interface Page {
    @Serializable data object Coffees : Page; @Serializable data object Archive : Page; @Serializable data object Brews : Page; @Serializable data object Filter : Page; @Serializable data object Settings : Page
    /** [look]: a frozen bag to look at. */
    @Serializable data class One(val id: Long, val look: Long? = null) : Page
    @Serializable data class Edit(val id: Long) : Page
    @Serializable data class Brew(val id: Long, val edit: Boolean = false) : Page
    @Serializable data class Pours(val id: Long) : Page; @Serializable data object Words : Page
    @Serializable data object Flow : Page; @Serializable data class New(val tag: String? = null, val link: String? = null) : Page; @Serializable data object Split : Page
}
private val TABS = setOf(Page.Coffees, Page.Brews, Page.Settings)
/** The strip at the bottom is only on pages that are looked at. */
private val Page.strip get() = this in TABS || this is Page.Archive || this is Page.One
/** Where Back leads: every step is remembered. */
class Nav(first: List<Page> = listOf(Page.Coffees)) {
    var stack by mutableStateOf(first); private set
    val page get() = stack.last()
    fun go(p: Page) { if (p != page) stack = stack.filterNot { p == Page.Flow && it == p } + p }
    fun back() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun tab(p: Page) { stack = if (p == Page.Coffees) listOf(p) else listOf(Page.Coffees, p) }
    /** Leaves this page and shows [p], without coming back here. */
    fun swap(p: Page) { val s = stack.dropLast(1); stack = if (s.lastOrNull()?.let { it is Page.One && p is Page.One && it.id == p.id } == true) s.dropLast(1) + p else s + p }
    companion object { private val S = ListSerializer(Page.serializer()); val Saver = androidx.compose.runtime.saveable.Saver<Nav, String>({ json.encodeToString(S, it.stack) }, { Nav(json.decodeFromString(S, it)) }) }
}

/** A tag held to the phone. [mine]: a page was waiting for it, so a blank one got an id. No id: it couldn't be read or written. */
data class Scan(val id: String?, val mine: Boolean)
class TagDesk {
    @Volatile var wanted = false; val scans = MutableSharedFlow<Scan>(extraBufferCapacity = 8); private var first: Scan? = null
    /** A tag can open the app: then it's here before anything listens, and waits. */
    @Synchronized fun send(s: Scan) { if (scans.subscriptionCount.value == 0 && !s.mine) first = s else scans.tryEmit(s) }
    @Synchronized private fun waiting() = first.also { first = null }
    /** The ones no page was waiting for. */
    val others: Flow<Scan> = scans.onSubscription { waiting()?.let { emit(it) } }.filter { !it.mine }
}

/** Everything the screens need. Tests build one with a made-up scale. */
class Kitchen(val repo: Repo, val holder: BrewHolder, val scale: Scale, val thermometer: Thermometer, val splitter: Splitter, val server: Server, val scope: CoroutineScope, val now: () -> Long = System::currentTimeMillis, val tags: TagDesk = TagDesk(),
    /** Asks for what Bluetooth needs, if it's missing. */ val ready: () -> Unit = {}, /** Null: this phone has no NFC. */ val nfc: () -> Boolean? = { true }, val turnOnNfc: () -> Unit = {}, /** The camera, reading. Null: there's none, or it's not allowed. */ val camera: @Composable () -> (@Composable ((List<Seen>, String?) -> Unit) -> Unit)? = { null }, val page: @Composable (String, (Site) -> Unit) -> Unit = { u, see -> Browser(u, see) }, val rated: (Long) -> Unit = {})
private class Notice(val text: String, val action: String, val run: () -> Unit)

private val TAB_BAR = 66.dp; private val TAB_OFF = androidx.compose.ui.graphics.Color(0xFF8B898D)
private enum class Bar { Notice, Stop, Brew, Rate }
/** [x], or once it's null what it was before. */
@Composable private fun <X : Any> lately(x: X?): X? { val k = remember { arrayOfNulls<Any>(1) }; if (x != null) k[0] = x; @Suppress("UNCHECKED_CAST") return k[0] as X? }

private fun place(depth: Int, p: Page) = "$depth $p"

@Composable fun Shell(k: Kitchen, nav: Nav) {
    val lib by k.repo.library.collectAsState(); val brew = k.holder.brew.collectAsState(); val last by k.holder.last.collectAsState(); val link by k.scale.link.collectAsState()
    var stop by remember { mutableStateOf(false) }; var notice by remember { mutableStateOf<Notice?>(null) }; var filters by remember { mutableStateOf(Filters()) }; val kept = rememberSaveableStateHolder()
    // a page that was left starts over next time. The tabs keep their place.
    val open = remember { mutableSetOf<String>() }
    LaunchedEffect(nav.stack) { val now = nav.stack.mapIndexed { i, p -> place(i + 1, p) }.toSet(); (open - now).forEach(kept::removeState); open.clear(); nav.stack.forEachIndexed { i, p -> if (p !in TABS) open += place(i + 1, p) } }
    // a brew changes with every reading. All the pages want to know is whether one runs, and with which bag.
    val inUse by remember { derivedStateOf { brew.value?.takeIf { it.live }?.bagId } }; val running = inUse != null
    val day by produceState(dayOf(k.now())) { while (true) { value = dayOf(k.now()); delay(30_000) } }
    LaunchedEffect(notice) { if (notice != null) { delay(7000); notice = null } }; LaunchedEffect(running) { if (!running) stop = false }
    fun launch(f: suspend () -> Unit) { k.scope.launch { f() } }
    fun rate(id: Long, r: Rating) { launch { k.repo.rate(id, r) }; if (last?.id == id) k.holder.last.value = last?.copy(rating = r); k.rated(id) }
    /** Back first, then its row folds away, then it's gone. */
    var gone by remember { mutableStateOf<Long?>(null) }
    fun delete(id: Long, back: Boolean) { val moves = lib.settings.motion; k.rated(id); if (last?.id == id) k.holder.last.value = null; nav.back()
        launch { if (moves) { delay(TIME + 20L); gone = id; delay(FOLD + 30L) }; k.repo.delete(id, back); gone = null } }
    /** On to a brew of this coffee: a new one, or back to the one that runs. */
    fun brewNow(id: Long) { k.ready(); if (k.holder.open(id)) { k.splitter.stop(); nav.go(Page.Flow) } else if (running) stop = true }
    LaunchedEffect(k) { k.tags.others.collect { s ->
        val l = k.repo.library.first { it.loaded }
        when (val a = route(s.id, l, k.holder.brew.value)) {
            is TagAction.Show -> { if (a.bag.isFrozen) nav.go(Page.One(a.bag.coffeeId, a.bag.id)) else { k.repo.pick(a.bag.id); nav.go(Page.One(a.bag.coffeeId)) } }
            is TagAction.SecondBag -> k.holder.secondBag(a.bag.id)
            is TagAction.Unknown -> notice = Notice("This tag isn't on a bag yet", "New coffee") { nav.go(Page.New(a.tag)) }
        }
    } }
    BackHandler(nav.stack.size > 1) { if (nav.page == Page.Flow) k.holder.leave(); nav.back() }

    val page = nav.page; val tabs = page in TABS; val strip = page.strip; val room = if (strip && (running || last != null || notice != null)) 84.dp else 0.dp
    CompositionLocalProvider(LocalMotion provides lib.settings.motion, LocalGone provides gone) { Box(Modifier.fillMaxSize().background(C.black).safeDrawingPadding(), Alignment.TopCenter) { Box(Modifier.fillMaxSize().widthIn(max = 640.dp).clipToBounds()) {
            val moves = LocalMotion.current
            val show: @Composable (Int, Page) -> Unit = { depth, page -> kept.SaveableStateProvider(place(depth, page)) { Box(Modifier.fillMaxSize().padding(bottom = if (page in TABS) TAB_BAR else 0.dp)) { when (page) {
                Page.Coffees -> CoffeesPage(lib, day, room, { nav.go(Page.New()) }, { nav.go(Page.Archive) }, ::brewNow) { nav.go(Page.One(it)) }
                Page.Archive -> ArchivePage(lib, nav::back, room) { nav.go(Page.One(it)) }
                Page.Brews -> BrewsPage(lib, filters, day, room, { filters = it }, { nav.go(Page.Filter) }, { nav.go(Page.One(it)) }) { nav.go(Page.Brew(it)) }
                Page.Filter -> FilterPage(lib, filters, { filters = it }, nav::back)
                Page.Settings -> { val sb by k.scale.battery.collectAsState(); val tb by k.thermometer.battery.collectAsState(); val tl by k.thermometer.link.collectAsState(); val sync by k.server.state.collectAsState(); val at by k.server.address.collectAsState()
                    SettingsPage(lib, Device("Timemore Dot", link, sb) { if (it) { k.ready(); k.scale.connect() } else k.scale.disconnect() }, Device("Deiss TMWR1516U", tl, tb) { if (it) { k.ready(); k.thermometer.connect() } else k.thermometer.disconnect() }, ServerLine(at, sync, day, running, k.server::connect, k.server::disconnect, { k.server.keepPhone() }, { k.server.takeServer() }, { k.server.retry() }), room, { f -> launch { k.repo.settings(f) } }, { nav.go(Page.Pours(it)) }, { launch { nav.go(Page.Pours(k.repo.saveProfile(Profile(0, listOf(Pour(3.0, 30), Pour(15.0, 90)))))) } }) { nav.go(Page.Words) } }
                Page.Words -> if (lib.loaded) WordsPage(lib.settings, nav::back) { launch { k.repo.settings(it) } }
                is Page.Pours -> lib.profiles.find { it.id == page.id }?.let { p -> ProfilePage(p, lib.profiles.size == 1, nav::back, { launch { k.repo.saveProfile(it) } }) { launch { k.repo.deleteProfile(p.id)?.let { row -> nav.back(); notice = Notice("Deleted ${p.name}", "Undo") { launch { k.repo.restore(row) } } } } } }
                is Page.One -> lib.coffee(page.id)?.let { v -> CoffeePage(v, lib.latest?.coffee?.id == v.coffee.id, page.look, day, room, object : CoffeeActions {
                    override fun back() = nav.back(); override fun edit() = nav.go(Page.Edit(page.id)); override fun brew() = brewNow(page.id)
                    override fun split(b: Bag): Boolean { if (running) stop = true else { k.ready(); k.splitter.start(b); nav.go(Page.Split) }; return !running }
                    override fun takeOut(b: Bag) = launch { k.repo.takeOut(b.id) }; override fun pick(b: Bag) = launch { k.repo.pick(b.id) }; override fun openBrew(id: Long) = nav.go(Page.Brew(id))
                }) }
                is Page.Edit -> lib.coffee(page.id)?.let { v -> EditPage(v, lib, day, inUse, object : EditActions {
                    override fun done() = nav.back(); override fun save(c: Coffee, ok: (Boolean) -> Unit) = launch { ok(k.repo.edit(c)) }; override fun roasted(b: Bag, d: LocalDate?) = launch { k.repo.roasted(b.id, d) }
                    override fun empty(b: Bag) { launch { k.repo.empty(b.id) }; nav.back() }; override fun undo(b: Bag) { launch { k.repo.undoEmpty(b.id) }; nav.back() }
                }) }
                is Page.Brew -> lib.brews.find { it.id == page.id }?.let { b -> val own = nav.stack.getOrNull(nav.stack.size - 2) is Page.One
                    val beans by produceState(0, page.id) { value = k.repo.drawn(page.id) }
                    BrewPage(b, lib, day, page.edit, !own, beans, object : BrewPageActions {
                        override fun back() = nav.back(); override fun coffee() = nav.go(Page.One(b.coffeeId)); override fun rate(r: Rating) { rate(b.id, r) }; override fun taste(words: List<String>, note: String) = launch { k.repo.taste(b.id, words, note) }; override fun newWord(w: String) = launch { k.repo.settings { it.copy(words = it.words + w) } }
                        override fun correct(change: (BrewRow) -> BrewRow) = launch { k.repo.correct(b.id, change) }; override fun delete(beansBack: Boolean) = delete(b.id, beansBack)
                    }) }
                Page.Flow -> FlowPage(k, nav, lib, link, day)
                is Page.New -> AddPage(k, nav, lib, day, page.tag, page.link)
                Page.Split -> Splitting(k, nav, lib, link, day)
            } } } }
            // Brewing, splitting and adding hold on to the scale, tags or the camera. They grow over the page before, which is gone once they're there, and leave at once.
            val busy = page is Page.Flow || page is Page.New || page is Page.Split; val first = remember { booleanArrayOf(true) }; val start = first[0]; SideEffect { first[0] = false }
            val here = place(nav.stack.size, page); var there by remember(if (busy) here else "") { mutableStateOf(start || !moves) }; val ground = lately((nav.stack.size to page).takeIf { !busy })
            if (ground != null && (!busy || !there)) Returning(!start) { Turning(ground.first, ground.second, show) }
            if (busy) key(here) { Arriving(!there, { there = true }) { show(nav.stack.size, page) } }
            val low by animateDpAsState(if (tabs) TAB_BAR else 0.dp, if (moves) tween(260) else snap()); val what = if (!strip) null else if (notice != null) Bar.Notice else if (running && stop) Bar.Stop else if (running) Bar.Brew else if (last != null) Bar.Rate else null
            // what's on its way out still shows what it was
            val n = lately(notice); val l = lately(last)
            Strip(what, Modifier.align(Alignment.BottomCenter).offset { IntOffset(0, -low.roundToPx()) }.fillMaxWidth()) { w -> Box(Modifier.padding(10.dp).fillMaxWidth().background(C.strip, RoundedCornerShape(20.dp)).padding(6.dp, 4.dp, 4.dp, 4.dp).heightIn(60.dp), Alignment.CenterStart) { when (w) {
                Bar.Notice -> if (n != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { T(n.text, 17, weight = W6, modifier = Modifier.weight(1f).padding(start = 9.dp), height = 1.2); Small(n.action, color = C.stripKey) { notice = null; n.run() }; Close("Close") { notice = null } }
                Bar.Stop -> lately(brew.value?.takeIf { it.live })?.let { b -> StopIt(b, { stop = false }) { used -> stop = false; k.holder.stop(used) } }
                Bar.Brew -> lately(brew.value?.takeIf { it.live })?.let { b -> Running(b, link, k.now, { nav.go(Page.Flow) }) { stop = true } }
                Bar.Rate -> if (l != null) HowWasIt(l, lib.coffee(l.coffeeId)?.coffee?.name.orEmpty(), { rate(l.id, it) }, { k.holder.last.value = null; nav.go(Page.Brew(l.id, true)) }) { k.holder.last.value = null }
            } } }
            val tab = lately(page.takeIf { tabs })
            Rising(tabs, Modifier.align(Alignment.BottomCenter)) { Row(Modifier.fillMaxWidth().height(TAB_BAR).background(C.black)) { listOf(Triple(Page.Coffees, "Coffees", R.drawable.ic_step_bean), Triple(Page.Brews, "Brews", R.drawable.ic_nav_brews), Triple(Page.Settings, "Settings", R.drawable.ic_nav_settings)).forEach { (p, t, i) -> val c = if (p == tab) C.ink else TAB_OFF; Column(Modifier.weight(1f).fillMaxHeight().tap(selected = p == tab) { nav.tab(p) }, Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Ic(i, 24, c); T(t, 14, c, W5) } } } }
    } } }
}

// the strip that keeps a brew in sight

@Composable private fun Close(label: String, tap: () -> Unit) = Box(Modifier.size(44.dp, 52.dp).tap(label, onClick = tap), Alignment.Center) { Ic(R.drawable.ic_cross, 19, C.stripText) }
@Composable private fun Running(b: Brew, link: Link, now: () -> Long, open: () -> Unit, ask: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val t = clockFor(b, now, 250); val n = maxOf(0, b.step.place()); val f = b.face(t, link == Link.On, link == Link.Connecting)
    Row(Modifier.weight(1f).origin(C.strip).heightIn(56.dp).tap(onClick = open).padding(start = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ic(STEP_ICONS[n], 26, STEP_COLORS[n]); Column(Modifier.weight(1f)) { T(if (b.step == Step.Heat) b.step.title else b.label(t), 17, weight = W6, height = 1.2, lines = 1); T(b.coffee, 14, C.stripText, height = 1.2, lines = 1) }
        // the same number as on the brew screen; while heating the kettle's, but without a thermometer that's only the target
        if (f.unit == "g" || b.step == Step.Heat && b.probe && b.kettle.now != null) T(unit(f.number, f.unit, 15.sp), 24, if ((link == Link.On || b.step == Step.Heat) && !f.dimNumber) C.ink else C.stripText, W5, font = Mono, spacing = -.05, lines = 1) }
    Close("Stop this brew", ask)
}
@Composable private fun StopIt(b: Brew, keep: () -> Unit, stop: (Boolean) -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(start = 8.dp)) { T("Stop this brew?", 17, weight = W6); T(b.coffee, 14, C.stripText, lines = 1) }; Close("No", keep) }
    Row(Modifier.fillMaxWidth().padding(end = 2.dp), Arrangement.spacedBy(8.dp)) { val c = C.stripKey
        if (b.used().isEmpty()) Small("Stop", Modifier.weight(1f), color = c, height = 48.dp) { stop(false) } else { Small("Put beans back", Modifier.weight(1f), color = c, size = 15, height = 48.dp) { stop(false) }; Small("Beans used", Modifier.weight(1f), color = c, size = 15, height = 48.dp) { stop(true) } } }
}
@Composable private fun HowWasIt(b: BrewRow, name: String, rate: (Rating) -> Unit, open: () -> Unit, close: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).heightIn(56.dp).tap(onClick = open).padding(start = 9.dp), Arrangement.Center) { T(b.rating?.name ?: "How was it?", 17, weight = W6, height = 1.2, lines = 1); T(name, 14, C.stripText, height = 1.2, lines = 1) }
    val r = b.rating; if (r == null) Rating.entries.forEach { x -> Box(Modifier.size(44.dp, 52.dp).tap(x.name) { rate(x) }, Alignment.Center) { Circle(x, 27, Modifier.clearAndSetSemantics { }) } } else { Circle(r, 27); Spacer(Modifier.width(12.dp)); Small("Taste", color = C.stripKey, onClick = open) }
    Close("Close", close)
}

// the pages with a life of their own

@Composable private fun FlowPage(k: Kitchen, nav: Nav, lib: Library, link: Link, day: LocalDate) {
    KeepOn(); val b = k.holder.brew.collectAsState().value
    if (b == null) { LaunchedEffect(Unit) { if (nav.page == Page.Flow) nav.back() }; return }
    val leave = { val id = b.coffeeId; k.holder.leave(); if (nav.page == Page.Flow) nav.swap(Page.One(id)) }
    if (b.step == Step.Start) {
        // a profile edited from here changes this brew too
        LaunchedEffect(lib.profiles) { lib.profiles.find { it.id == b.profile.id }?.let { if (it != b.profile) k.holder.profile(it) } }
        val battery by k.scale.battery.collectAsState()
        StartScreen(b, lib, day, battery?.takeIf { link == Link.On }, object : StartActions {
            override fun weigh() { k.ready(); k.holder.next() }; override fun leave() { leave() }; override fun all() { leave() }; override fun brewer(b: Brewer) = k.holder.gear(brewer = b); override fun grinder(g: Grinder) = k.holder.gear(grinder = g)
            override fun grind(n: Int) = k.holder.grind(n); override fun profile(p: Profile) = k.holder.profile(p); override fun edit(p: Profile) = nav.go(Page.Pours(p.id))
        })
    } else { val ask by k.holder.askEmpty.collectAsState(); val a = remember(k) { k.holder.actions { } }
        BrewScreen(b, link, lib.coffee(b.coffeeId)?.bags.orEmpty(), ask, k.now, object : BrewActions by a { override fun next() { if (link != Link.On) k.ready(); a.next() }; override fun leave() { leave() }; override fun close() { leave() } }) }
}

@Composable private fun KeepOn() { val v = LocalView.current; DisposableEffect(v) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } } }
/** [failed]: the last one couldn't be written. [other]: it's still on this bag, which has coffee in it. [answer]: whether that bag is empty and the tag can be used again. */
private class TagWait(val failed: Boolean, val other: Bag?, val answer: (Boolean) -> Unit)
/** Waits for a tag while this is shown and [on]. */
@Composable private fun WantTag(k: Kitchen, on: Boolean, got: (String) -> Unit): TagWait {
    var other by remember { mutableStateOf<Pair<Bag, String>?>(null) }; val waits = on && other == null; var failed by remember(waits) { mutableStateOf(false) }; val g by rememberUpdatedState(got)
    DisposableEffect(waits) { k.tags.wanted = waits; onDispose { k.tags.wanted = false } }
    LaunchedEffect(waits) { if (waits) k.tags.scans.filter { it.mine }.collect { s -> val id = s.id; failed = id == null; if (id == null) return@collect; val o = k.repo.tag(id)?.takeIf { it.emptied == null && it.leftTenths > 0 }; if (o != null) other = o to id else g(id) } }
    return TagWait(failed, other?.first) { yes -> other?.let { (b, id) -> other = null; if (yes) k.scope.launch { k.repo.empty(b.id); g(id) } } }
}
@Composable private fun AddPage(k: Kitchen, nav: Nav, lib: Library, day: LocalDate, tag: String?, link: String?) {
    val camera = k.camera(); var bag by rememberSaveable(stateSaver = NewBag.Saver) { mutableStateOf(NewBag(tag = tag, step = if (link != null) Add.Web else Add.Scan, link = link)) }; var saving by remember { mutableStateOf(false) }
    // without a camera it's typed in
    val n = if (camera == null && bag.step == Add.Scan) bag.copy(step = Add.Form) else bag
    fun finish(x: NewBag) { if (saving) return; saving = true; k.scope.launch {
        val d = x.day?.let(LocalDate::ofEpochDay); val same = x.same
        val id = if (same != null) { k.repo.addBag(same, x.grams * 10, d, x.tag); if (x.page.isNotEmpty()) k.repo.website(same, x.page); same } else k.repo.addCoffee(x.toCoffee(), x.grams * 10, d, x.tag)
        if (id == null) { saving = false; bag = x.copy(step = Add.Same) } else { k.repo.library.first { it.coffee(id)?.large != null }; nav.swap(Page.One(id)) }
    } }
    val label = remember { Label(day, lib.coffees.map { it.coffee.name }, lib.coffees.map { it.coffee.roaster }.distinct()) }; val reader = remember { LabelReader(label) }
    /** On to the form, with all that's known by now. */
    fun form() { bag = bag.with(reader.over(bag.web)).copy(step = Add.Form) }
    /** To the bag itself: the camera, or without one what's typed. */
    fun look() { if (camera != null) bag = bag.copy(step = Add.Scan) else form() }
    fun open(u: String?) { bag = (if (u != null && u != bag.link) bag.fresh() else bag).let { it.copy(step = if (u == null) Add.Link else Add.Web, link = u ?: it.link) } }
    // The model reads websites, and bags too when there's one to ask. Its answer comes when it comes, also after going on.
    var reading by remember { mutableStateOf(Reading()) }; var asked by remember { mutableStateOf("") }; var site by remember { mutableStateOf<Site?>(null) }; val io = rememberCoroutineScope()
    fun ask(page: Site? = site) {
        if (page != null && site.let { it != null && it.url != page.url }) bag = bag.fresh(); site = page; if (page != null) bag = bag.copy(page = kept(page.url))
        val lines = reader.texts.takeIf { it.size >= 3 }.orEmpty(); val key = "${page?.url} ${lines.isNotEmpty()}"; if (asked == key || page == null && (lines.isEmpty() || k.server.model.value.isEmpty())) return; asked = key
        io.launch {
            reading = Reading(true); val a = k.server.read(Ask.of(day, page, lines)); if (asked != key || saving) return@launch
            reading = Reading(trouble = if (a == null) "Connect your server in Settings to read websites" else a.trouble.ifEmpty { if (a.found.isEmpty() && page != null) "Nothing found on this page" else "" }); if (reading.trouble.isNotEmpty()) asked = ""
            if (a != null && a.found.isNotEmpty()) { val x = bag.copy(web = bag.web + a.found); bag = if (x.step in setOf(Add.Form, Add.Weight, Add.Tag) && x.same == null) x.with(reader.over(x.web)) else x }
        }
    }
    if (n.step == Add.Link) { BackHandler { look() }; return LinkPage(::look) { open(it) } }
    val url = n.link
    if (n.step == Add.Web && url != null) { KeepOn(); BackHandler { look() }
        // roast date and weight are only on the bag, so the camera is next, unless it has been used already
        return ShopPage(url, reader.over(n.web), day, reading, k.page, ::look, ::ask) { if (reader.found.isEmpty()) look() else form() } }
    if (n.step == Add.Scan && camera != null) { KeepOn(); return ScanPage(reader, n.web, day, camera, nav::back, ::open) { form(); ask() } }
    val wait = WantTag(k, n.step == Add.Tag) { finish(bag.copy(tag = it)) }
    NewPage(n, { bag = it }, lib, day, k.nfc(), wait.failed, wait.other, reading, wait.answer, object : NewActions {
        override fun link() = open(null); override fun back() { if (camera != null && n.same == null) look() else nav.back() }; override fun finish(n: NewBag) = finish(n); override fun turnOnNfc() = k.turnOnNfc()
    })
}
@Composable private fun Splitting(k: Kitchen, nav: Nav, lib: Library, link: Link, day: LocalDate) {
    val s = k.splitter.state.collectAsState().value; if (s == null) { LaunchedEffect(Unit) { if (nav.page == Page.Split) nav.back() }; return }
    KeepOn()
    var done by remember { mutableStateOf(false) }; fun name(b: Bag) = lib.coffee(b.coffeeId)?.coffee?.name.orEmpty()
    val on = object : SplitActions {
        override fun stop() { if (s.made.isEmpty()) { nav.back(); k.splitter.stop() } else { k.splitter.pause(); done = true } }
        override fun tare() = k.splitter.tare(); override fun keep() = k.splitter.save(null); override fun connect() { k.ready(); k.scale.connect() }
        override fun done(empty: Boolean) { if (empty) k.scope.launch { k.repo.empty(s.bag.id) }; nav.back(); k.splitter.stop() }
    }
    val wait = WantTag(k, !done && s.canSave) { k.splitter.save(it) }
    BackHandler { if (done) on.done(false) else if (wait.other != null) wait.answer(false) else on.stop() }
    if (done) SplitDone(s, name(s.bag), day, on) else SplitPage(s, link, wait.failed, wait.other, wait.other?.let(::name).orEmpty(), wait.answer, on)
}
