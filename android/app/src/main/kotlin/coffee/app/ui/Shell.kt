package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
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
    @Serializable data object Coffees : Page; /** Everything that was bought. */ @Serializable data object Purchases : Page; @Serializable data object Archive : Page; @Serializable data object Brews : Page; /** [of]: someone else's brews. */ @Serializable data class Filter(val of: Long? = null) : Page; @Serializable data object Settings : Page; /** Plain weighing, and tea. */ @Serializable data object Scale : Page
    /** [look]: a frozen bag to look at. */
    @Serializable data class One(val id: Long, val look: Long? = null) : Page
    @Serializable data class Edit(val id: Long) : Page; @Serializable data class Details(val id: Long) : Page; @Serializable data class Bought(val coffee: Long, val id: Long) : Page; @Serializable data class Bag(val id: Long) : Page; /** Two entries that are the same coffee. */ @Serializable data class Merge(val id: Long) : Page
    /** [of]: on someone else's list. */ @Serializable data class Brew(val id: Long, val edit: Boolean = false, val of: Long? = null) : Page; @Serializable data class Join(val id: Long) : Page
    /** What others in the household brewed. */ @Serializable data object Others : Page; @Serializable data class Theirs(val id: Long) : Page; @Serializable data object Whose : Page
    @Serializable data class Pours(val id: Long) : Page; @Serializable data object Words : Page; @Serializable data object Currency : Page
    @Serializable data object Flow : Page; @Serializable data class New(val tag: String? = null, val link: String? = null) : Page; @Serializable data object Split : Page
}
private val TABS = setOf(Page.Coffees, Page.Purchases, Page.Brews, Page.Scale, Page.Settings)
/** The strip at the bottom is only on pages that are looked at. */
private val Page.strip get() = this in TABS || this is Page.Archive || this is Page.One || this is Page.Details || this is Page.Others || this is Page.Theirs
/** Where Back leads: every step is remembered. */
class Nav(first: List<Page> = listOf(Page.Coffees)) {
    var stack by mutableStateOf(first); private set
    val page get() = stack.last(); val before get() = stack.getOrNull(stack.size - 2)
    fun go(p: Page) { if (p in TABS) tab(p) else if (p != page) stack = stack.filterNot { p == Page.Flow && it == p } + p }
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
class Kitchen(val repo: Repo, val holder: BrewHolder, val scale: Scale, val thermometer: Thermometer, val splitter: Splitter, val tea: TeaHolder, val server: Server, val scope: CoroutineScope, val now: () -> Long = System::currentTimeMillis, val tags: TagDesk = TagDesk(), val looks: Looks = Looks(),
    /** Asks for what Bluetooth needs, if it's missing. */ val ready: () -> Unit = {}, /** Null: this phone has no NFC. */ val nfc: () -> Boolean? = { true }, val turnOnNfc: () -> Unit = {}, /** The camera, reading. Null: there's none, or it's not allowed. */ val camera: @Composable () -> (@Composable ((List<Seen>, String?) -> Unit) -> Unit)? = { null }, val page: @Composable (String, (Site) -> Unit) -> Unit = { u, see -> Browser(u, see) }, val rated: (Long) -> Unit = {})
private class Notice(val text: String, val action: String, val run: () -> Unit)

private val TAB_BAR = 66.dp
private enum class Bar { Notice, Stop, Brew, Tea, Rate }
/** [x], or once it's null what it was before. */
@Composable private fun <X : Any> lately(x: X?): X? { val k = remember { arrayOfNulls<Any>(1) }; if (x != null) k[0] = x; @Suppress("UNCHECKED_CAST") return k[0] as X? }

private fun place(depth: Int, p: Page) = "$depth $p"

@Composable fun Shell(k: Kitchen, nav: Nav) {
    val lib by k.repo.library.collectAsState(); val look by k.looks.name.collectAsState(); val brew = k.holder.brew.collectAsState(); val last by k.holder.last.collectAsState(); val link by k.scale.link.collectAsState()
    var stop by remember { mutableStateOf(false) }; var notice by remember { mutableStateOf<Notice?>(null) }; /** The own, and by whose brews they're for. */ var filters by remember { mutableStateOf(emptyMap<Long?, Filters>()) }; val kept = rememberSaveableStateHolder()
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
    fun delete(id: Long, drop: suspend () -> Unit) { val moves = lib.settings.motion; k.rated(id); if (last?.id == id) k.holder.last.value = null; nav.back()
        launch { if (moves) { delay(TIME + 20L); gone = id; delay(FOLD + 30L) }; drop(); gone = null } }
    /** The library as someone else sees it. */
    val eyes = remember(lib) { mutableMapOf<Long, Library>() }; fun seen(who: Long?) = if (who == null) lib else eyes.getOrPut(who) { lib.seenBy(who) }
    /** Away from its page first, then it's gone: [brews] too, or everything of the coffee. */
    fun delete(brews: List<BrewRow>, leave: () -> Unit, gone: suspend () -> Unit) { val moves = lib.settings.motion; brews.filter { it.rating == null }.forEach { k.rated(it.id) }; if (brews.any { it.id == last?.id }) k.holder.last.value = null; leave()
        launch { if (moves) delay(TIME + 20L); gone() } }
    fun deleteCoffee(v: CoffeeView, leave: () -> Unit = { nav.tab(Page.Coffees) }) = delete(v.all, leave) { k.repo.deleteCoffee(v.coffee.id) }
    /** The purchase that was just added from their page. */
    var added by remember { mutableStateOf<Long?>(null) }
    /** On to a brew of this coffee: a new one, or back to the one that runs. */
    fun brewNow(id: Long) { k.ready(); if (k.holder.open(id)) { k.splitter.stop(); k.tea.giveWay(); nav.go(Page.Flow) } else if (running) stop = true }
    LaunchedEffect(k) { k.tags.others.collect { s ->
        val l = k.repo.library.first { it.loaded }
        when (val a = route(s.id, l, k.holder.brew.value)) {
            is TagAction.Show -> { if (a.bag.isFrozen) nav.go(Page.One(a.bag.coffeeId, a.bag.id)) else { k.repo.pick(a.bag.id); nav.go(Page.One(a.bag.coffeeId)) } }
            is TagAction.SecondBag -> k.holder.secondBag(a.bag.id)
            is TagAction.Unknown -> notice = Notice("This tag isn't on a bag yet", "New coffee") { nav.go(Page.New(a.tag)) }
        }
    } }
    BackHandler(nav.stack.size > 1) { if (nav.page == Page.Flow) k.holder.leave(); nav.back() }

    val page = nav.page; val tabs = page in TABS; val strip = page.strip; val teaRuns by remember(k) { k.tea.tea.map { it?.start != null } }.collectAsState(false); val teaUp by remember(k) { k.tea.tea.map { it?.due == true } }.collectAsState(false)
    // the scale's page is full already, and shows the tea itself
    val what = if (!strip) null else if (notice != null) Bar.Notice else if (running && stop) Bar.Stop else if (teaUp && page != Page.Scale) Bar.Tea else if (running) Bar.Brew else if (page == Page.Scale) null else if (teaRuns) Bar.Tea else if (last != null) Bar.Rate else null; val room = if (what != null) 84.dp else 0.dp
    CompositionLocalProvider(LocalLook provides Look.of(look), LocalMotion provides lib.settings.motion, LocalGone provides gone, LocalWords provides remember(lib.words) { lib.words.associateBy { it.id } }) { Box(Modifier.fillMaxSize().background(C.black).safeDrawingPadding(), Alignment.TopCenter) { Box(Modifier.fillMaxSize().widthIn(max = 640.dp).clipToBounds()) {
            val moves = LocalMotion.current
            val show: @Composable (Int, Page) -> Unit = { depth, page -> kept.SaveableStateProvider(place(depth, page)) { Box(Modifier.fillMaxSize().padding(bottom = if (page in TABS) TAB_BAR else 0.dp)) { when (page) {
                Page.Coffees -> CoffeesPage(lib, day, room, nav::tab, { nav.go(Page.New()) }, { nav.go(Page.Archive) }, ::brewNow) { nav.go(Page.One(it)) }
                Page.Purchases -> PurchasesPage(lib, day, room, added, { added = null }, nav::tab, { nav.go(Page.New()) }) { nav.go(Page.Bought(it.coffeeId, it.id)) }
                Page.Archive -> ArchivePage(lib, nav::back, room) { nav.go(Page.One(it)) }
                Page.Brews -> BrewsPage(lib, filters[null] ?: Filters(), day, room, { filters += null to it }, { nav.go(Page.Filter()) }, { nav.go(Page.One(it)) }) { nav.go(Page.Brew(it)) }
                is Page.Filter -> FilterPage(seen(page.of), filters[page.of] ?: Filters(), { filters += page.of to it }, nav::back, if (page.of != null) null else ({ nav.go(lib.others.singleOrNull()?.let { Page.Theirs(it.id) } ?: Page.Others) }))
                Page.Others -> OthersPage(lib, day, room, nav::back) { nav.go(Page.Theirs(it)) }
                is Page.Theirs -> BrewsPage(seen(page.id), filters[page.id] ?: Filters(), day, room, { filters += page.id to it }, { nav.go(Page.Filter(page.id)) }, { nav.go(Page.One(it)) }, nav::back) { nav.go(Page.Brew(it, of = page.id)) }
                Page.Whose -> WhosePage(lib, nav::back, { launch { k.repo.belongsTo(it) } }, { launch { k.repo.belongsTo(it) } }) { launch { k.repo.rename(it) } }
                is Page.Join -> lib.all.find { it.id == page.id }?.let { b -> JoinPage(b, lib, day, nav::back, { w, got -> launch { got(k.repo.word(w)) } }) { r, words, note -> launch { k.repo.join(b.id, r, words, note) }; nav.tab(Page.Brews) } }
                Page.Settings -> { val sb by k.scale.battery.collectAsState(); val tb by k.thermometer.battery.collectAsState(); val tl by k.thermometer.link.collectAsState(); val sync by k.server.state.collectAsState(); val at by k.server.address.collectAsState()
                    SettingsPage(lib, Device("Timemore Dot", link, sb) { if (it) { k.ready(); k.scale.connect() } else k.scale.disconnect() }, Device("Deiss TMWR1516U", tl, tb) { if (it) { k.ready(); k.thermometer.connect() } else k.thermometer.disconnect() }, ServerLine(at, sync, day, running, k.server::connect, k.server::unlock, k.server::disconnect, { k.server.keepPhone() }, { k.server.takeServer() }, { k.server.retry() }), room, { f -> launch { k.repo.settings(f) } }, { nav.go(Page.Pours(it)) }, { launch { nav.go(Page.Pours(k.repo.saveProfile(Profile(0, listOf(Pour(3.0, 30), Pour(15.0, 90)))))) } }, { nav.go(Page.Words) }, { nav.go(Page.Currency) }, { nav.go(Page.Whose) }, { k.looks.set(it.name) }) }
                Page.Scale -> ScaleTab(k, link, room, running) { stop = true }
                Page.Currency -> CurrencyPage(lib.settings.currency, nav::back) { c -> launch { k.repo.settings { it.copy(currency = c) } }; nav.back() }
                Page.Words -> if (lib.loaded) WordsPage(lib.words, nav::back) { launch { k.repo.words(it) } }
                is Page.Pours -> lib.profiles.find { it.id == page.id }?.let { p -> ProfilePage(p, lib.profiles.size == 1, nav::back, { launch { k.repo.saveProfile(it) } }) { launch { k.repo.deleteProfile(p.id)?.let { row -> nav.back(); notice = Notice("Deleted ${p.name}", "Undo") { launch { k.repo.restore(row) } } } } } }
                is Page.One -> lib.coffee(page.id)?.let { v -> CoffeePage(v, lib.latest?.coffee?.id == v.coffee.id, page.look, day, room, object : CoffeeActions {
                    override fun back() = nav.back(); override fun edit() = nav.go(Page.Edit(page.id)); override fun details() = nav.go(Page.Details(page.id)); override fun brew() = brewNow(page.id)
                    override fun split(b: Bag): Boolean { if (running) stop = true else { k.ready(); k.tea.giveWay(); k.splitter.start(b); nav.go(Page.Split) }; return !running }
                    override fun takeOut(b: Bag) = launch { k.repo.takeOut(b.id) }; override fun pick(b: Bag) = launch { k.repo.pick(b.id) }; override fun openBrew(id: Long) = nav.go(Page.Brew(id))
                }) }
                is Page.Details -> lib.coffee(page.id)?.let { v -> DetailsPage(v, day, lib.settings.currency, room, nav::back, { nav.go(Page.Edit(page.id)) }) { nav.go(Page.Bought(page.id, it)) } }
                is Page.Bought -> lib.coffee(page.coffee)?.purchases?.find { it.id == page.id }?.let { p -> PurchasePage(p, lib, day, if (nav.before == Page.Purchases) ({ nav.go(Page.One(page.coffee)) }) else null, nav::back, lib.coffee(page.coffee)!!.bags.any { it.purchase == p.id && it.untouched && it.id != inUse }, { f -> launch { k.repo.purchase(p.id, f) } }, { launch { k.repo.weigh(p.id, it) } }, { launch { k.repo.count(p.id, it, inUse) } }, if (running) null else ({ l -> if (l == null) lib.coffee(page.coffee)?.let { if (nav.before == Page.Purchases) deleteCoffee(it, nav::back) else deleteCoffee(it) } else delete(l, { nav.back(); /* its bag goes too */ if (nav.page is Page.Bag) nav.back() }) { k.repo.deletePurchase(p.id, l.map { it.id }) } })) }
                is Page.Bag -> OneBag(k, nav, lib, day, page, inUse)
                is Page.Merge -> lib.coffee(page.id)?.let { v -> MergePage(v, lib, day, nav::back) { stays, goes -> launch { k.repo.merge(stays, goes); k.holder.last.value?.let { if (it.coffeeId == goes) k.holder.last.value = it.copy(coffeeId = stays) }; k.repo.library.first { it.coffee(goes) == null }; nav.tab(Page.Coffees); nav.go(Page.One(stays)) } } }
                is Page.Edit -> lib.coffee(page.id)?.let { v -> EditCoffee(k, nav, lib, day, v, inUse) { deleteCoffee(v) } }
                is Page.Brew -> seen(page.of).let { l -> l.brews.find { it.id == page.id }?.let { b -> val own = nav.before is Page.One
                    val beans by produceState(0, page.id) { value = k.repo.drawn(page.id) }
                    BrewPage(b, l, day, page.edit, !own, beans, lib.who, object : BrewPageActions {
                        override fun back() = nav.back(); override fun coffee() = nav.go(Page.One(b.coffeeId)); override fun rate(r: Rating) { rate(b.id, r) }; override fun taste(words: List<Long>, note: String) = launch { k.repo.taste(b.id, words, note) }; override fun word(w: String) = launch { k.repo.word(b.id, w) }
                        override fun correct(change: (BrewRow) -> BrewRow) = launch { k.repo.correct(b.id, change) }; override fun delete(beansBack: Boolean) = delete(b.id) { k.repo.delete(b.id, beansBack) }
                        override fun join() = nav.go(Page.Join(b.id)); override fun leave() = delete(b.id) { k.repo.leave(b.id) }
                    }) } }
                Page.Flow -> FlowPage(k, nav, lib, link, day)
                is Page.New -> AddPage(k, nav, lib, day, page.tag, page.link) { added = it }
                Page.Split -> Splitting(k, nav, lib, link, day)
            } } } }
            // Brewing, splitting and adding hold on to the scale, tags or the camera. They grow over the page before, which is gone once they're there, and leave at once.
            val busy = page is Page.Flow || page is Page.New || page is Page.Split; val first = remember { booleanArrayOf(true) }; val start = first[0]; SideEffect { first[0] = false }
            val here = place(nav.stack.size, page); var there by remember(if (busy) here else "") { mutableStateOf(start || !moves) }; val ground = lately((nav.stack.size to page).takeIf { !busy })
            if (ground != null && (!busy || !there)) Returning(!start) { Turning(ground.first, ground.second, show) }
            if (busy) key(here) { Arriving(!there, { there = true }) { show(nav.stack.size, page) } }
            val low by animateDpAsState(if (tabs) TAB_BAR else 0.dp, if (moves) tween(260) else snap())
            // what's on its way out still shows what it was
            val n = lately(notice); val l = lately(last)
            Strip(what, Modifier.align(Alignment.BottomCenter).offset { IntOffset(0, -low.roundToPx()) }.fillMaxWidth()) { w -> Box(Modifier.padding(10.dp).fillMaxWidth().background(C.strip, corner(20)).padding(6.dp, 4.dp, 4.dp, 4.dp).heightIn(60.dp), Alignment.CenterStart) { when (w) {
                Bar.Notice -> if (n != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { T(n.text, 17, weight = W6, modifier = Modifier.weight(1f).padding(start = 9.dp), height = 1.2); Small(n.action, color = C.stripKey) { notice = null; n.run() }; Close("Close") { notice = null } }
                Bar.Stop -> lately(brew.value?.takeIf { it.live })?.let { b -> StopIt(b, { stop = false }) { used -> stop = false; k.holder.stop(used) } }
                Bar.Brew -> lately(brew.value?.takeIf { it.live })?.let { b -> Running(b, link, k.now, { nav.go(Page.Flow) }) { stop = true } }
                Bar.Tea -> TeaBar(lately(k.tea.tea.collectAsState().value?.takeIf { it.start != null }), k.now, { nav.go(Page.Scale) }, k.tea::finish)
                Bar.Rate -> if (l != null) HowWasIt(l, lib.coffee(l.coffeeId)?.coffee?.name.orEmpty(), { rate(l.id, it) }, { k.holder.last.value = null; nav.go(Page.Brew(l.id, true)) }) { k.holder.last.value = null }
            } } }
            val tab = lately(page.takeIf { tabs })
            Rising(tabs, Modifier.align(Alignment.BottomCenter)) { Row(Modifier.fillMaxWidth().height(TAB_BAR).background(C.black)) { listOf(Triple(Page.Coffees, "Coffees", R.drawable.ic_step_bean), Triple(Page.Brews, "Brews", R.drawable.ic_nav_brews), Triple(Page.Scale, "Scale", R.drawable.ic_nav_scale), Triple(Page.Settings, "Settings", R.drawable.ic_nav_settings)).forEach { (p, t, i) -> val on = p == if (tab == Page.Purchases) Page.Coffees else tab; val c = if (on) C.ink else C.tabOff; Column(Modifier.weight(1f).fillMaxHeight().tap(selected = on) { nav.tab(p) }, Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Ic(i, 24, c); T(t, 14, c, W5) } } } }
            val sync by k.server.state.collectAsState()
            if (lib.loaded && lib.nobody && tabs && !running && sync is Sync.Done) Box(Modifier.fillMaxSize().background(C.black).pointerInput(Unit) {}) { WhosePage(lib, null, { launch { k.repo.belongsTo(it) } }, { launch { k.repo.belongsTo(it) } }) {} }
    } } }
}

// the strip that keeps a brew in sight

@Composable private fun Close(label: String, tap: () -> Unit) = Box(Modifier.size(44.dp, 52.dp).tap(label, onClick = tap), Alignment.Center) { Ic(R.drawable.ic_cross, 19, C.stripText) }
@Composable private fun Running(b: Brew, link: Link, now: () -> Long, open: () -> Unit, ask: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val t = clockFor(b, now, 250); val n = maxOf(0, b.step.place()); val f = b.face(t, link == Link.On, link == Link.Connecting)
    Row(Modifier.weight(1f).origin(C.strip).heightIn(56.dp).tap(onClick = open).padding(start = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { StepPicture(b.step, 26); Column(Modifier.weight(1f)) { T(if (b.step == Step.Heat) b.step.title else b.label(t), 17, weight = W6, height = 1.2, lines = 1); T(b.coffee, 14, C.stripText, height = 1.2, lines = 1) }
        // the same number as on the brew screen; while heating the kettle's, but without a thermometer that's only the target
        if (f.unit == "g" || b.step == Step.Heat && b.probe && b.kettle.now != null) T(unit(f.number, f.unit, 15.sp), 24, if ((link == Link.On || b.step == Step.Heat) && !f.dimNumber) C.ink else C.stripText, W5, font = Digits, spacing = -.05, lines = 1) }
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

@Composable private fun TeaBar(t: Tea?, now: () -> Long, open: () -> Unit, finish: () -> Unit) { if (t != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.weight(1f).heightIn(56.dp).tap(onClick = open).padding(start = 9.dp, end = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Drawn(pictures.step(TeaStep.Steep), R.drawable.ic_clock, 26, C.tea); T(if (t.due) "Tea is ready" else "Tea", 17, weight = W6, modifier = Modifier.weight(1f), height = 1.2, lines = 1); T(teaClock(teaLeft(t, now)), 24, weight = W5, font = Digits, spacing = -.05, lines = 1) }
    Small("Finish", Modifier.padding(end = 4.dp), color = C.stripKey, onClick = finish)
} }

// the pages with a life of their own

/** While a brew runs the scale belongs to it: anything but looking asks first. */
@Composable private fun ScaleTab(k: Kitchen, link: Link, room: Dp, running: Boolean, ask: () -> Unit) {
    DisposableEffect(k) { k.tea.shown(true); onDispose { k.tea.shown(false) } }; LaunchedEffect(k) { k.ready() }
    val tea by k.tea.tea.collectAsState(); val hold by k.tea.hold.collectAsState(); val temp by k.thermometer.temp.collectAsState(); if (link == Link.On && tea?.step != TeaStep.Steep) KeepOn()
    val busy by rememberUpdatedState(running); val a = remember(k) { k.tea.actions { k.ready(); k.scale.connect() } }
    Box(Modifier.padding(bottom = room)) { ScalePage(tea, hold, temp, link, k.now, remember(a) { object : ScaleActions by a { override fun tare() { if (busy) ask() else a.tare() }; override fun tea() { if (busy) ask() else a.tea() }; override fun again() { if (busy) ask() else a.again() } } }) }
}

@Composable private fun FlowPage(k: Kitchen, nav: Nav, lib: Library, link: Link, day: LocalDate) {
    KeepOn(); val b = k.holder.brew.collectAsState().value
    if (b == null) { LaunchedEffect(Unit) { if (nav.page == Page.Flow) nav.back() }; return }
    val leave = { val id = b.coffeeId; k.holder.leave(); if (nav.page == Page.Flow) nav.swap(Page.One(id)) }
    if (b.step == Step.Start) {
        // a profile edited from here changes this brew too
        LaunchedEffect(lib.profiles) { lib.profiles.find { it.id == b.profile.id }?.let { if (it != b.profile) k.holder.profile(it) } }
        val battery by k.scale.battery.collectAsState()
        StartScreen(b, lib, day, battery?.percent?.takeIf { link == Link.On }, object : StartActions {
            override fun weigh() { k.ready(); k.holder.next() }; override fun leave() { leave() }; override fun all() { leave() }; override fun brewer(b: Brewer) = k.holder.gear(brewer = b); override fun grinder(g: Grinder) = k.holder.gear(grinder = g)
            override fun grind(n: Int) = k.holder.grind(n); override fun profile(p: Profile) = k.holder.profile(p); override fun edit(p: Profile) = nav.go(Page.Pours(p.id))
        })
    } else { val ask by k.holder.askEmpty.collectAsState(); val a = remember(k) { k.holder.actions { } }
        BrewScreen(b, link, lib.coffee(b.coffeeId)?.bags.orEmpty(), ask, k.now, tastes = lib.coffee(b.coffeeId)?.coffee?.taste.orEmpty(), on = object : BrewActions by a { override fun next() { if (link != Link.On) k.ready(); a.next() }; override fun leave() { leave() }; override fun close() { leave() } }) }
}

@Composable private fun KeepOn() { val v = LocalView.current; DisposableEffect(v) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } } }
/** [failed]: the last one couldn't be written. [other]: it's still on this bag, which has coffee in it. [answer]: whether that bag is empty and the tag can be used again. */
private class TagWait(val failed: Boolean, val other: Bag?, val answer: (Boolean) -> Unit)
/** Waits for a tag while this is shown and [on]. */
@Composable private fun WantTag(k: Kitchen, on: Boolean, /** The bag it's for, if it's there already. */ own: Long? = null, got: (String) -> Unit): TagWait {
    var other by remember { mutableStateOf<Pair<Bag, String>?>(null) }; val waits = on && other == null; var failed by remember(waits) { mutableStateOf(false) }; val g by rememberUpdatedState(got)
    DisposableEffect(waits) { k.tags.wanted = waits; onDispose { k.tags.wanted = false } }
    LaunchedEffect(waits) { if (waits) k.tags.scans.filter { it.mine }.collect { s -> val id = s.id; failed = id == null; if (id == null) return@collect; val o = k.repo.tag(id)?.takeIf { it.id != own && it.emptied == null && it.leftTenths > 0 }; if (o != null) other = o to id else g(id) } }
    return TagWait(failed, other?.first) { yes -> other?.let { (b, id) -> other = null; if (yes) k.scope.launch { k.repo.empty(b.id); g(id) } } }
}
/** One bag, and waiting for its tag. */
@Composable private fun OneBag(k: Kitchen, nav: Nav, lib: Library, day: LocalDate, page: Page.Bag, inUse: Long?) { val b = lib.bag(page.id)
    // its purchase can have lost it meanwhile
    if (b == null) { if (lib.loaded) LaunchedEffect(Unit) { if (nav.page == page) nav.back() }; return }
    var scan by rememberSaveable { mutableStateOf(false) }; val wait = WantTag(k, scan, b.id) { id -> scan = false; k.scope.launch { k.repo.retag(b.id, id) } }; val other = wait.other; val nfc = k.nfc(); val moves = LocalMotion.current
    if (scan) { val back = { if (other != null) wait.answer(false) else scan = false }; BackHandler(onBack = back)
        if (other != null) NotEmpty(other, lib.coffee(other.coffeeId)?.coffee?.name.orEmpty(), wait.answer) else Column(Modifier.fillMaxSize()) { BackBar(back); TagPage(emptyList(), 1, if (wait.failed) FAILED else null, nfc, k.turnOnNfc, null) }
    } else BagPage(b, lib.coffee(b.coffeeId)?.purchases?.find { it.id == b.purchase }, day, BagActions(nav::back,
        // away from its page first, then it's gone from the others
        if (b.id == inUse) null else ({ nav.back(); k.scope.launch { if (moves) delay(TIME + 20L); k.repo.empty(b.id) } }), { k.scope.launch { k.repo.undoEmpty(b.id) } }, { k.scope.launch { k.repo.takeOut(b.id) } },
        if (nfc == null) null else ({ scan = true }), { k.scope.launch { k.repo.retag(b.id, null) } }) { nav.go(Page.Bought(b.coffeeId, b.purchase)) })
}
/** Reads about one coffee: the bag's lines on the phone, and by the server's model websites, and bags too when there's one to ask. */
private class Reads(private val k: Kitchen, private val day: LocalDate, lib: Library, private val io: CoroutineScope) {
    val reader = LabelReader(Label(day, lib.coffees.map { it.coffee.name }, lib.coffees.map { it.coffee.roaster }.distinct()))
    var reading by mutableStateOf(Reading()); private set
    /** The website read last. */
    var site: Site? = null; private set
    private var asked = ""
    /** The answer comes when it comes, also after going on. The same is only asked once, unless there was trouble. */
    fun ask(page: Site?, got: (Map<Info, String>) -> Unit) {
        site = page; val lines = reader.texts.takeIf { it.size >= 3 }.orEmpty(); val key = "${page?.url} ${lines.isNotEmpty()}"
        if (asked == key || page == null && (lines.isEmpty() || k.server.model.value.isEmpty())) return; asked = key
        io.launch {
            reading = Reading(true); val a = k.server.read(Ask.of(day, page, lines)); if (asked != key) return@launch
            reading = Reading(trouble = if (a == null) "Connect your server in Settings to read websites" else a.trouble.ifEmpty { if (a.found.isEmpty() && page != null) "Nothing found on this page" else "" }); if (reading.trouble.isNotEmpty()) asked = ""
            if (a != null && a.found.isNotEmpty()) got(a.found)
        }
    }
    /** What's still being read doesn't matter any more. */
    fun stop() { asked = "" }
}
/** Correcting a coffee. A bag or a website can be read for what's missing; what's there already stays. */
@Composable private fun EditCoffee(k: Kitchen, nav: Nav, lib: Library, day: LocalDate, v: CoffeeView, inUse: Long?, delete: () -> Unit) {
    var c by remember { mutableStateOf(v.coffee) }; var taken by remember { mutableStateOf(false) }; var filled by remember { mutableStateOf<Filled?>(null) }; val paid by rememberUpdatedState(v.purchase)
    var step by remember { mutableStateOf<Add?>(null) }; var link by remember { mutableStateOf("") }; var web by remember { mutableStateOf(emptyMap<Info, String>()) }; var scans by remember { mutableIntStateOf(0) }
    val io = rememberCoroutineScope(); var reads by remember { mutableStateOf(Reads(k, day, lib, io)) }
    fun save(n: Coffee) { c = n; k.scope.launch { taken = !k.repo.edit(n) && n.name.isNotBlank() } }
    fun buy(change: (Purchase) -> Purchase) { paid?.let { p -> k.scope.launch { k.repo.purchase(p.id, change) } } }
    /** Whatever was read and not used is forgotten. */
    fun forget() { reads.stop(); reads = Reads(k, day, lib, io); web = emptyMap() }
    fun back() { forget(); step = null }
    fun fill() {
        val found = reads.reader.over(web).let { l -> l[Info.Roaster]?.let { l + (Info.Roaster to lib.roaster(it)) } ?: l }; val page = reads.site?.url?.let(::kept).orEmpty(); val old = c; val n = old.filled(found)
        val new = Info.entries.filter { old.fact(it).isEmpty() && n.fact(it).isNotEmpty() }.toMutableSet(); if (n != old) save(n); val was = filled; var site = false
        paid?.let { p -> fun open(i: Info, empty: Boolean) = empty && i !in was?.facts.orEmpty()
            // the shop's page says when what it sells now was roasted, that needn't be what was bought back then
            val d = found[Info.Date]?.let(LocalDate::parse)?.takeIf { reads.reader.found[Info.Date] != null || reads.site == null || p.bought != null && it <= p.bought }; val h = found[Info.Harvest]; val cost = found.priceFor(wholeGrams(p.tenths), web)
            val changes = buildList<(Purchase) -> Purchase> {
                if (d != null && open(Info.Date, p.roasted == null)) { new += Info.Date; add { it.copy(roasted = d) } }; if (h != null && open(Info.Harvest, p.harvest.isEmpty())) { new += Info.Harvest; add { it.harvested(h) } }
                if (cost != null && open(Info.Price, p.price == null)) { new += Info.Price; add { it.priced(cost, day) } }; if (page.isNotEmpty() && p.website.isEmpty()) { site = true; add { it.copy(website = page) } }
            }; if (changes.isNotEmpty()) buy { changes.fold(it) { x, f -> f(x) } } }
        filled = Filled(was?.facts.orEmpty() + new, was?.website == true || site)
    }
    fun ask(page: Site?) { if (page != null && reads.site.let { it != null && it.url != page.url }) web = emptyMap(); reads.ask(page) { web = web + it; if (step == null) fill() } }
    if (step == Add.Link) { BackHandler(onBack = ::back); return LinkPage(::back) { link = it; step = Add.Web } }
    if (step == Add.Web) { KeepOn(); BackHandler(onBack = ::back); return ShopPage(link, reads.reader.over(web), day, reads.reading, k.page, ::back, ::ask, "Next") { step = null; fill() } }
    // asks for the camera only now, and again with every tap if it wasn't allowed
    val camera = if (step == Add.Scan) key(scans) { k.camera() } else null
    if (camera != null) { KeepOn(); BackHandler(onBack = ::back); return ScanPage(reads.reader, web, day, camera, ::back, { u -> link = u.orEmpty(); step = if (u == null) Add.Link else Add.Web }, "Next") { step = null; fill(); ask(null) } }
    EditPage(v, c, taken, lib, day, reads.reading, filled, object : EditActions {
        override fun done() = nav.back()
        // what's changed by hand isn't undone any more
        override fun set(n: Coffee) { val old = c; filled = filled?.let { f -> Filled(f.facts.filter { it !in Info.BEANS && it != Info.Taste || n.fact(it) == old.fact(it) }.toSet(), f.website) }; save(n) }
        override fun bag(b: Bag) = nav.go(Page.Bag(b.id)); override fun undo(b: Bag) { k.scope.launch { k.repo.undoEmpty(b.id) } }
        override fun scan() { scans++; step = Add.Scan }; override fun web() { val u = link(paid?.website); link = u.orEmpty(); step = if (u == null) Add.Link else Add.Web }
        override fun unfill() { val f = filled ?: return; forget(); filled = null; save(f.facts.fold(c) { x, i -> x.with(i, "") })
            buy { p -> p.copy(roasted = p.roasted.takeIf { Info.Date !in f.facts }, price = p.price.takeIf { Info.Price !in f.facts }, harvest = if (Info.Harvest in f.facts) "" else p.harvest, website = if (f.website) "" else p.website) } }
        override val merge = if (inUse == null) ({ nav.go(Page.Merge(v.coffee.id)) }) else null
        override val delete = if (inUse == null) delete else null
    })
}
@Composable private fun AddPage(k: Kitchen, nav: Nav, lib: Library, day: LocalDate, tag: String?, link: String?, added: (Long) -> Unit) {
    val camera = k.camera(); var bag by rememberSaveable(stateSaver = NewBag.Saver) { mutableStateOf(NewBag(tags = listOfNotNull(tag), step = if (link != null) Add.Web else Add.Scan, link = link)) }; var saving by remember { mutableStateOf(false) }
    // without a camera it's typed in
    val n = if (camera == null && bag.step == Add.Scan) bag.copy(step = Add.Form) else bag
    fun finish(x: NewBag) { if (saving) return; saving = true; k.scope.launch {
        val same = x.same; val bags = if (same != null) k.repo.buy(same, x.toPurchase(), x.price, x.tags, x.facts) else null; val id = same ?: k.repo.addCoffee(x.toCoffee(), x.toPurchase(), x.price, x.tags)
        if (id == null) { saving = false; bag = x.copy(step = Add.Same) } else { val new = k.repo.library.map { l -> if (bags != null) l.bag(bags.first()) else l.coffee(id)?.large }.first { it != null }
            // back to the purchases, if it was started there
            if (nav.before == Page.Purchases) { new?.let { added(it.purchase) }; nav.back() } else nav.swap(Page.One(id)) }
    } }
    val io = rememberCoroutineScope(); val reads = remember { Reads(k, day, lib, io) }; val reader = reads.reader; val reading = reads.reading
    /** On to the form, with all that's known by now. First, if it looks like one that was there before, whether it's that one. */
    fun form() { val x = bag.with(reader.over(bag.web)).spelled(lib); bag = x.copy(step = if (x.known(lib).first.isNotEmpty() && x["name"].isNotEmpty()) Add.Same else Add.Form) }
    /** To the bag itself: the camera, or without one what's typed. */
    fun look() { if (camera != null) bag = bag.copy(step = Add.Scan) else form() }
    fun open(u: String?) { bag = (if (u != null && u != bag.link) bag.fresh() else bag).let { it.copy(step = if (u == null) Add.Link else Add.Web, link = u ?: it.link) } }
    fun ask(page: Site? = reads.site) {
        if (page != null) { if (reads.site.let { it != null && it.url != page.url }) bag = bag.fresh(); bag = bag.copy(page = kept(page.url)) }
        reads.ask(page) { found -> if (saving) return@ask; val x = bag.copy(web = bag.web + found); bag = if (x.step in setOf(Add.Form, Add.Weight, Add.Tag) && x.same == null) x.with(reader.over(x.web)).spelled(lib) else x }
    }
    if (n.step == Add.Link) { BackHandler { look() }; return LinkPage(::look) { open(it) } }
    val url = n.link
    if (n.step == Add.Web && url != null) { KeepOn(); BackHandler { look() }
        // roast date and weight are mostly only on the bag, so the camera is next, unless it has been used already
        return ShopPage(url, reader.over(n.web), day, reading, k.page, ::look, ::ask) { if (reader.found.isEmpty()) look() else form() } }
    if (n.step == Add.Scan && camera != null) { KeepOn(); return ScanPage(reader, n.web, day, camera, nav::back, ::open) { form(); ask() } }
    var twice by remember { mutableStateOf(false) }
    fun tagged(id: String?) { twice = id != null && id in bag.tags; if (!twice && !saving) { val x = bag.copy(tags = bag.tags + id); if (x.tags.size < x.bags) bag = x else finish(x) } }
    val wait = WantTag(k, n.step == Add.Tag && !saving, got = ::tagged)
    NewPage(n, { bag = it }, lib, day, k.nfc(), wait.failed, twice, if (tag != null) 1 else 0, wait.other, reading, wait.answer, object : NewActions {
        override fun link() = open(null); override fun back() { if (camera != null) look() else nav.back() }; override fun tag(id: String?) = tagged(id); override fun finish(n: NewBag) = finish(n); override fun turnOnNfc() = k.turnOnNfc()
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
