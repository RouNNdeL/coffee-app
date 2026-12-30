package coffee.app

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import coffee.app.ble.*
import coffee.app.brew.*
import coffee.app.data.*
import coffee.app.nfc.*
import coffee.app.ui.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File

/** The whole app, tapped through with a made-up scale. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h850dp-xhdpi")
class ShellTest {
    @get:Rule(order = 0) val dir = TemporaryFolder()
    @get:Rule(order = 0) val longer = LongerScreen()
    @get:Rule(order = 1) val c = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    // one thing at a time, like the app's main thread: otherwise a reading can undo a tare that comes with it
    @OptIn(ExperimentalCoroutinesApi::class) private val scope = CoroutineScope(Dispatchers.Default.limitedParallelism(1) + SupervisorJob()); private val start = System.currentTimeMillis(); private val now = { Sample.now + System.currentTimeMillis() - start }
    private val server by lazy { Server(db, repo, RuntimeEnvironment.getApplication().getSharedPreferences("server", 0), scope, dir.root, { holder.brew.value != null }, now, 50) }
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), Db::class.java).build()
    private val repo = Repo(db, scope, now); private val dot = FakeDot(scope, now); private val scale = Scale(dot, scope, now); private val probe = FakeThermo(); private val thermo = Thermometer(probe, scope)
    private val tea by lazy { TeaHolder(scale, thermo, RuntimeEnvironment.getApplication().getSharedPreferences("tea", 0), File(dir.root, "tea.json"), scope, now, bell = { ringing = it }) }; private var ringing = false; private lateinit var holder: BrewHolder; private lateinit var nav: Nav; private lateinit var k: Kitchen; private var nfc: Boolean? = true; private var eye: (@Composable ((List<Seen>, String?) -> Unit) -> Unit)? = null; private var look: (List<Seen>, String?) -> Unit = { _, _ -> }; private var opened = ""; private var shop: (Site) -> Unit = {}
    @After fun close() { runBlocking { scope.coroutineContext.job.cancelAndJoin() }; db.close() }

    private var saidNo = CompletableDeferred<Boolean>(); private val updates by lazy { Updates(server, 1, RuntimeEnvironment.getApplication().getSharedPreferences("update", 0), scope, object : Installer { override suspend fun install(size: Long, write: suspend (java.io.OutputStream) -> Unit) = saidNo.await() }, { }) { 1 } }
    @Test fun `a new version asks in the middle of the screen`() { open(); see("Coffees"); val r = Release(60, "0.14.0", listOf("The flavor wheel on a coffee's details", "Updates from the server")); fun shown() = c.onAllNodesWithText("Version 0.14.0").fetchSemanticsNodes().isNotEmpty()
        c.runOnIdle { nav.go(Page.One(1)); updates.state.value = NewApp(r); updates.asks.value = true }; see("Split"); assertFalse("only on the main pages", shown()); c.runOnIdle { nav.tab(Page.Coffees) }; see("Version 0.14.0"); c.picture("app/60-update"); tap("Later"); until("gone") { !shown() }
        nav.tab(Page.Settings); see("0.14.0"); tap("Update"); see("Version 0.14.0"); see("The flavor wheel"); c.onAllNodes(hasText("Update") and hasClickAction()).onLast().performClick(); until("started") { updates.state.value!!.busy }; c.runOnIdle { updates.state.value = NewApp(r, .43f) }; see("Downloading, 43%"); c.picture("app/60b-loading"); backKey(); assertTrue("back doesn't stop it", shown()); c.runOnIdle { updates.state.value = NewApp(r, 1f) }; see("Installing"); c.picture("app/60c-installing")
        saidNo.complete(false); see("Couldn't install it"); c.picture("app/60d-trouble"); see("Try again"); tap("Later"); until("gone") { !shown() }; c.picture("app/60e-settings") }
    private fun open(vararg p: Page, sample: Boolean = true) {
        runBlocking { repo.prepare(); if (sample) Sample.fill(db); repo.library.first { it.loaded && (!sample || it.brews.size > 20 && it.coffees.size == 5) } }
        holder = BrewHolder(repo, scale, thermo, File(dir.root, "b.json"), scope, now, { }, { })
        k = Kitchen(repo, holder, scale, thermo, Splitter(repo, scale, scope), tea, server, scope, now, looks = Looks().apply { set(testLook.name) }, updates = updates, nfc = { nfc }, camera = { eye }, page = { u, f -> opened = u; shop = f; FakeBag(SHOP) }); nav = Nav(listOf(Page.Coffees) + p); c.setContent { Shell(k, nav) }
    }
    private val lib get() = repo.library.value
    private fun until(what: String, f: () -> Boolean) { try { c.waitUntil(4000) { c.waitForIdle(); f() } } catch (e: ComposeTimeoutException) { throw AssertionError("never: $what; now ${nav.page}", e) } }
    private fun see(t: String) = until("see '$t'") { c.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(t: String) { see(t); val n = c.onAllNodes(hasText(t) and hasClickAction()).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); c.waitForIdle() }
    /** Something that says more than [t]. */
    private fun button(t: String): SemanticsNodeInteraction { see(t); return c.onNode(hasText(t) and SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button)) }
    private fun touch(t: String) { see(t); val n = c.onAllNodes(hasText(t, substring = true) and hasClickAction() and !hasSetTextAction()).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); c.waitForIdle() }
    private fun press(d: String) { val n = c.onAllNodes(hasContentDescription(d, substring = true) and hasClickAction()).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); c.waitForIdle() }
    private fun scan(id: String?) { val mine = k.tags.wanted; k.tags.scans.tryEmit(Scan(id, mine)) }
    private fun backKey() { c.runOnUiThread { c.activity.onBackPressedDispatcher.onBackPressed() }; c.waitForIdle() }

    @Test fun `every page, to look at`() {
        open(); see("Coffees"); c.picture("app/01-coffees"); c.onNode(hasScrollToIndexAction()).performScrollToIndex(4); c.picture("app/02-coffees-end")
        nav.go(Page.Archive); see("Archive"); c.picture("app/03-archive"); nav.tab(Page.Coffees)
        nav.go(Page.One(1)); see("Split"); c.picture("app/04-coffee"); tap("Details"); see("Purchases"); c.picture("app/05-details"); press("Flavor wheel"); see("Berry"); c.picture("app/05d-wheel"); assertEquals(Page.Wheel(1), nav.page); tap("Grapefruit"); c.picture("app/05e-wheel-held"); backKey(); see("288"); see("19 Nov"); touch("14 Dec"); see("Purchase date"); c.picture("app/05c-purchase"); backKey(); backKey(); tap("Split"); c.picture("app/06-which-bag"); backKey(); assertEquals(Page.One(1), nav.page)
        nav.go(Page.One(1, 3)); see("Take it out"); c.picture("app/07-frozen"); nav.tab(Page.Coffees); nav.go(Page.One(4)); see("Take it out"); c.picture("app/08-only-frozen"); nav.go(Page.One(5)); see("finished"); c.picture("app/09-finished")
        nav.go(Page.Edit(1)); see("Done"); c.picture("app/10-edit")
        nav.tab(Page.Brews); see("December"); c.picture("app/11-brews"); press("Only Great"); press("Filter"); see("Country"); c.picture("app/12-filter"); tap("Hario V60 02"); tap("Kenya"); c.onNode(hasText("Show", substring = true)).performClick(); c.picture("app/13-filtered")
        nav.go(Page.Brew(3)); see("Let it cool"); c.picture("app/14-brew"); tap("Edit"); c.picture("app/15-brew-edit"); nav.tab(Page.Brews); nav.go(Page.Brew(26)); c.picture("app/16-aeropress")
        nav.tab(Page.Settings); see("Gear"); c.picture("app/17-settings"); tap("Grinders"); c.picture("app/18-grinders"); tap("Taste words"); see("like lemon"); c.picture("app/19-words"); nav.go(Page.Pours(1)); see("Pour 1"); c.picture("app/20-profile")
    }

    @Test fun `from the coffee to weighing beans and back`() {
        open(); runBlocking { repo.settings { it.copy(brewers = it.brewers + Brewer.Aeropress) } }; tap("Kenya Kiambu Gititu Peaberry"); tap("Brew"); see("Weigh beans"); c.picture("app/21-start"); assertEquals(Page.Flow, nav.page)
        press("Grinder "); see("Grinder"); c.picture("app/22-pick-grinder"); tap("Timemore C3 ESP"); until("the other grinder") { holder.brew.value!!.grinder == Grinder.C3Esp }; see("No brews with these yet"); c.picture("app/23-start-no-brews")
        press("Profile "); c.picture("app/24-pick-profile"); backKey(); see("Weigh beans"); press("Brewer "); tap("Aeropress"); until("a free pour") { holder.brew.value!!.profile.free }
        press("Grinder "); tap("Fellow Ode Gen 2"); until("the Ode") { holder.brew.value!!.grinder == Grinder.Ode2 }
        c.onNodeWithContentDescription("Grind 4", substring = true).performTouchInput { swipe(center, center.copy(x = center.x - 200), 400) }; until("the dial sets the grind") { holder.brew.value!!.grind > 14 }; val grind = holder.brew.value!!.grind; c.picture("app/27-turned")
        tap("Weigh beans"); assertEquals(grind, holder.brew.value!!.grind); until("the beans") { holder.brew.value!!.step == Step.Beans && scale.link.value == Link.On }; dot.load = 182.0; until("the cup") { scale.weight.value.let { it != null && it.tenths > 1800 } }; holder.tare(); until("tared") { holder.brew.value!!.tared }; dot.load = 197.2; until("beans") { holder.brew.value!!.live && holder.brew.value!!.hold.shown == 152 }; backKey(); assertEquals(Page.One(1), nav.page); see("Peaberry"); c.picture("app/25-strip")
        tap("Brew"); assertEquals(Page.Flow, nav.page); backKey(); press("Stop this brew"); press("No"); see("15.2"); dot.load = 199.2; see("17.2"); dot.load = 197.2; see("15.2"); until("steady") { holder.brew.value!!.hold.held == 152 }; dot.load = 0.0; see("−182.0"); c.picture("app/25b-strip-off"); dot.load = 197.2; see("15.2"); press("Stop this brew"); c.picture("app/26-stop"); tap("Beans used"); until("no brew") { holder.brew.value == null }; until("the beans are off the bag") { lib.bag(1)!!.usedTenths == 1020 + 152 }
    }

    @Test fun `tea on the scale's own page`() {
        open(); tap("Scale"); assertEquals(Page.Scale, nav.page); until("connected") { scale.link.value == Link.On }; dot.load = 300.0; see("300.0 g"); c.picture("app/50-scale"); tap("Tea"); until("tared") { tea.hold.value.now == 0 && tea.tea.value != null }; dot.load = 304.2; see("4.2 g"); until("steady") { tea.hold.value.held == 42 }; tap("Next"); until("water") { tea.tea.value!!.step == TeaStep.Water && tea.hold.value.now == 0 }
        press("Time down"); assertEquals(150, tea.tea.value!!.wanted); tap("Start"); until("runs") { tea.tea.value!!.start != null }; c.onNodeWithText("Finish").assertExists()
        // elsewhere a strip shows it, and a tap leads back
        tap("Coffees"); see("2:"); c.picture("app/51-tea-strip"); c.onAllNodes(hasText("Tea") and hasClickAction()).onFirst().performClick(); c.waitForIdle(); assertEquals(Page.Scale, nav.page); tap("Coffees")
        // coffee can be made meanwhile
        tap("Brew"); assertEquals(Page.Flow, nav.page); assertEquals(TeaStep.Steep, tea.tea.value!!.step); backKey(); see("Tea"); tap("Finish"); until("over") { tea.tea.value == null }
        tap("Coffees"); tap("Brew"); tap("Weigh beans"); until("the beans") { holder.brew.value!!.step == Step.Beans }; dot.load = 482.0; until("a cup") { holder.brew.value!!.hold.shown > 1000 }; holder.tare(); until("tared") { holder.brew.value!!.tared }; dot.load = 497.0; until("runs") { holder.brew.value!!.live }; backKey(); tap("Scale"); see("15.0 g"); c.picture("app/52-scale-busy"); tap("Tare"); see("Stop this brew?"); assertTrue(holder.brew.value!!.live)
    }

    @Test fun `the bar shows the kettle while it heats`() {
        val heat = Brew(1, "Kenya", 1, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 16, 60, 93, step = Step.Heat, dose = 150)
        File(dir.root, "b.json").writeText(coffee.app.data.json.encodeToString(Brew.serializer(), heat)); open(); see("Heat and grind"); c.onAllNodesWithText("°C", substring = true).assertCountEquals(0)
        probe.there = true; probe.start(); until("connected") { thermo.link.value == Link.On }; probe.temp(71); see("71 °C"); c.onAllNodesWithText("grind, 71", substring = true).assertCountEquals(0); c.picture("app/25c-strip-kettle"); probe.temp(72); see("72 °C")
        probe.stop(); until("gone") { c.onAllNodesWithText("°C", substring = true).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun `an unrated brew asks today and the day after, then no more`() {
        open(Page.Brews); see("December"); val today = java.time.Instant.ofEpochMilli(now()).atZone(java.time.ZoneId.systemDefault()).toLocalDate(); val b = lib.brews.first(); fun on(days: Long, h: Int, r: Rating? = null) = b.copy(rating = r, at = today.minusDays(days).atTime(h, 30).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()).letGo(today)
        assertEquals(listOf(false, false, false, true, true), listOf(on(0, 8), on(1, 0), on(1, 23), on(2, 23), on(200, 8))); assertFalse(on(200, 8, Rating.Bad))
        val old = lib.brews.first { it.letGo(today) }; c.onAllNodesWithText("Rate", substring = true).onFirst().performScrollTo(); c.picture("app/11b-unrated"); c.runOnUiThread { nav.go(Page.Brew(old.id)) }; tap("Great"); until("rated") { lib.brews.first { it.id == old.id }.rating == Rating.Great }
    }

    @Test fun `scanning tags`() {
        open(); scan("GUJIAAAA"); until("the coffee's page") { nav.page == Page.One(2) }
        scan("FROZENAA"); until("the frozen bag") { nav.page == Page.One(1, 3) }; see("Take it out"); assertTrue(lib.bag(3)!!.isFrozen)
        tap("Take it out"); until("out of the freezer") { !lib.bag(3)!!.isFrozen }; until("it's the large one") { lib.coffee(1)!!.large!!.id == 3L }; see("Brew")
        scan("NEWNEWAA"); see("This tag isn't on a bag yet"); tap("New coffee"); assertEquals(Page.New("NEWNEWAA"), nav.page)
    }

    private fun name() = c.onAllNodes(hasSetTextAction()).onFirst()
    @Test fun `a coffee that wasn't added is forgotten`() {
        fun blank() { see("Roast date"); assertEquals(0, c.onAllNodesWithText("Peru Cajamarca").fetchSemanticsNodes().size); assertTrue(c.onAllNodesWithText("No date").fetchSemanticsNodes().isEmpty()) }
        open(); press("New"); see("Roast date"); name().performTextInput("Peru Cajamarca"); tap("No date on the bag"); see("No date"); tap("Country"); tap("Peru"); see("Peru Cajamarca"); tap("← Back"); see("Coffees"); press("New"); blank()
        name().performTextInput("Peru Cajamarca"); backKey(); see("Coffees"); press("New"); blank()
        name().performTextInput("Peru Cajamarca"); tap("No date on the bag"); tap("Bag weight"); tap("250 g"); tap("Save"); until("a tag is wanted") { k.tags.wanted }; scan("PERUAAAA"); until("its page") { nav.page is Page.One }; nav.tab(Page.Coffees); press("New"); blank()
    }
    @Test fun `picking from the lists`() {
        open(); press("New"); see("Roast date"); tap("Region"); see("Search"); c.onNodeWithText("Yirgacheffe").assertIsNotDisplayed(); c.picture("app/35-regions"); c.onNodeWithContentDescription("Letters").performTouchInput { down(bottomCenter); up() }; c.waitForIdle(); c.onNodeWithText("Zamora-Chinchipe").assertIsDisplayed(); c.picture("app/36-regions-end"); tap("Yirgacheffe"); see("Yirgacheffe")
        tap("Country"); see("Used before"); c.onNodeWithContentDescription("Letters").assertDoesNotExist(); c.onNodeWithText("Papua New Guinea").performScrollTo(); c.picture("app/37-countries"); c.onNodeWithContentDescription("Search").performTextInput("kol"); see("South America"); assertEquals(0, c.onAllNodesWithText("Used before").fetchSemanticsNodes().size); c.picture("app/38-search"); tap("Colombia"); see("Roast date")
        tap("Process"); c.picture("app/39-process"); tap("Washed"); see("Roast date"); tap("Roasted for"); c.picture("app/39b-roasted"); tap("Filter and espresso"); see("Filter and espresso"); tap("Variety"); c.onNodeWithText("Bourbon and Caturra").performScrollTo(); c.picture("app/39c-varieties"); tap("Pink Bourbon"); c.onNodeWithContentDescription("Search").performTextInput("nothing like it"); see("Not on the list")
    }
    @Test fun `what's typed stays while another page is on top`() {
        open(); press("New"); name().performTextInput("Peru Cajamarca"); nav.go(Page.One(1)); see("Split"); backKey(); see("Peru Cajamarca")
    }
    @Test fun `adding a coffee, with its tag`() {
        open(); press("New"); see("Roast date"); c.picture("app/30-new"); c.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Peru Cajamarca"); tap("Country"); see("Search"); c.picture("app/30b-country"); c.onNodeWithContentDescription("Search").performTextInput("per"); tap("Peru"); see("Roast date"); tap("Country"); see("Search"); c.onAllNodesWithText("Peru").onFirst().performClick(); see("Roast date"); c.onNodeWithText("Peru").assertExists("tapped again it stays"); tap("Variety"); c.picture("app/30c-variety"); tap("Caturra"); c.onNodeWithContentDescription("Search").performTextInput("geisha"); tap("Gesha"); c.picture("app/30d-two"); tap("Done"); see("Caturra, Gesha"); tap("Region"); c.picture("app/30e-region"); c.onNodeWithContentDescription("Search").performTextInput("villa rica"); assertEquals(0, c.onAllNodesWithText("Kiambu").fetchSemanticsNodes().size); c.onNodeWithText("Not on the list").assertDoesNotExist(); c.onNode(hasText("Villa Rica") and hasClickAction()).performClick(); c.waitForIdle(); c.onNode(hasContentDescription("Altitude")).performScrollTo().performTextInput("1750 m"); c.onNode(hasContentDescription("Altitude up to")).performTextInput("1900")
        c.onNodeWithText("Save").assertIsNotEnabled(); c.onNodeWithText("No date on the bag").performScrollTo(); tap("No date on the bag"); c.onNodeWithText("Bag weight").performScrollTo(); tap("Bag weight"); see("Other"); c.picture("app/31-weight"); tap("250 g"); c.picture("app/32-new-filled"); tap("Save"); see("Scan tag"); c.picture("app/33-scan"); until("a tag is wanted") { k.tags.wanted }
        scan(null); see("couldn't be written"); scan("KENYAAAA"); see("This bag isn't empty yet"); c.picture("app/34-not-empty"); tap("Use another bag"); until("a tag is wanted again") { k.tags.wanted }; scan("PERUAAAA")
        until("its page") { nav.page is Page.One }; lib.coffees.last().run { assertEquals("Peru Cajamarca", coffee.name); assertEquals("Peru", coffee.country); assertEquals("Villa Rica", coffee.region); assertEquals(listOf("Caturra", "Gesha"), coffee.variety); assertEquals(1750, coffee.altitude); assertEquals(1900, coffee.altitudeTo); assertEquals("PERUAAAA", large!!.tag); assertEquals(2500, large!!.startTenths) }; assertEquals("KENYAAAA", lib.bag(1)!!.tag); until("no tag is wanted") { !k.tags.wanted }
    }
    @Test fun `reading a bag with the camera`() {
        var bag by mutableStateOf(LABEL); eye = { s -> look = s; FakeBag(bag) }
        open(); press("New"); see("Type it in"); c.picture("app/36-camera"); c.runOnIdle { look(lines(bag).take(2), null) }; c.picture("app/37-first-look"); repeat(6) { c.runOnIdle { look(lines(bag), null) } }; see("Ethiopia Guji Shakiso"); see("14 Dec"); see("Washing"); c.picture("app/38-found")
        // tapping a line says what it is
        c.onNodeWithContentDescription("Camera").performTouchInput { val l = lines(bag).first { it.text == "NORTH PIER" }; click(androidx.compose.ui.geometry.Offset(l.left + 20, (l.top + l.bottom) / 2)) }; see("NORTH PIER"); c.picture("app/39-tapped"); tap("Roaster"); see("North Pier")
        tap("Next"); see("Roast date"); see("14 Dec"); see("Heirloom"); c.picture("app/39b-form"); c.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("Guji Shakiso"); backKey(); see("Next"); tap("Next"); see("Save"); see("Guji Shakiso"); assertEquals(0, c.onAllNodesWithText("Ethiopia Guji Shakiso").fetchSemanticsNodes().size)
        tap("Save"); see("Scan tag"); tap("No tag"); until("its page") { nav.page is Page.One }; lib.coffees.last().run { assertEquals("Guji Shakiso", coffee.name); assertEquals("North Pier", coffee.roaster); assertEquals("Washed", coffee.process); assertEquals(java.time.LocalDate.of(2026, 12, 14), large!!.roasted); assertEquals(2500, large!!.startTenths) }
    }
    /** The real server, with somebody else answering for the model: what it's asked, and what it says to each. */
    private fun reads(say: (String) -> Map<String, String>?, test: () -> Unit) {
        val model = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0).apply { executor = java.util.concurrent.Executors.newCachedThreadPool(); createContext("/") { x ->
            val told = say(x.requestBody.readBytes().decodeToString()); val a = (if (told == null) "{}" else { val text = kotlinx.serialization.json.JsonObject(told.mapValues { (_, v) -> kotlinx.serialization.json.JsonObject(listOf("quote", "value").associateWith { kotlinx.serialization.json.JsonPrimitive(v) }) }).toString(); """{"choices":[{"message":{"content":${kotlinx.serialization.json.JsonPrimitive(text)}}}]}""" }).toByteArray()
            x.sendResponseHeaders(if (told == null) 401 else 200, a.size.toLong()); x.responseBody.use { it.write(a) } }; start() }
        val nas = Nas(File(dir.root, "nas"), model = "http://127.0.0.1:${model.address.port}"); runBlocking { repo.belongsTo("Ola") }; until("Ola is known") { lib.name(lib.who) == "Ola" }; server.connect(nas); until("the server") { server.model.value.isNotEmpty() }
        try { test() } finally { server.disconnect(); nas.close(); model.stop(0) }
    }
    private val kenya = mapOf("Name" to "Kenya Gakuyuini", "Region" to "Kirinyaga", "Variety" to "SL28, SL34", "Process" to "Washed", "Roaster" to "North Pier", "Score" to "87.5", "Taste" to "Blackcurrant, rhubarb, brown sugar")
    private fun web(u: String, vararg l: String) = Site(u, u.substringAfter("//").substringBefore("/"), l.first(), "", l.toList())
    private val shopPage = web("https://northpier.example/kenya-gakuyuini", "Kenya Gakuyuini", "North Pier", "Blackcurrant, rhubarb, brown sugar", "Region", "Kirinyaga", "Variety", "SL28, SL34", "Process", "Washed", "Roasted every Tuesday", "SCA score 87.5")

    @Test fun `from the shop's page, then the bag for its date`() { val gate = java.util.concurrent.CountDownLatch(1); open(); reads({ gate.await(); kenya }) {
        eye = { s -> look = s; FakeBag(BACK) }; press("New"); see("Type it in"); tap("Link"); see("Paste"); c.picture("app/40-link")
        c.onNodeWithContentDescription("Web address").performTextInput("northpier.example/kenya-gakuyuini"); tap("Open"); assertEquals("https://northpier.example/kenya-gakuyuini", opened); see("Type it in"); c.picture("app/41-page-loading")
        c.runOnIdle { shop(shopPage.copy(url = shopPage.url + "?utm_source=ig#top")) }; see("Reading"); c.picture("app/42-reading"); gate.countDown(); see("Kirinyaga"); see("North Pier"); c.picture("app/42-page"); tap("Next")
        // the page is kept while the bag gives its date and weight
        see("Kirinyaga"); assertTrue(c.onAllNodesWithText("16 Dec").fetchSemanticsNodes().isEmpty()); repeat(6) { c.runOnIdle { look(lines(BACK), null) } }; see("16 Dec"); see("250 g"); c.picture("app/43-then-the-bag"); tap("Next"); see("Save"); see("Kenya Gakuyuini"); see("16 Dec"); see("87.5"); c.picture("app/44-form")
        tap("Save"); see("Scan tag"); tap("No tag"); until("its page") { nav.page is Page.One }; lib.coffees.last().run { assertEquals("Kenya Gakuyuini", coffee.name); assertEquals("North Pier", coffee.roaster); assertEquals("Kirinyaga", coffee.region); assertEquals(listOf("SL28", "SL34"), coffee.variety); assertEquals(87.5, coffee.score!!, 0.0); assertEquals(listOf("blackcurrant", "rhubarb", "brown sugar"), coffee.taste); assertEquals(java.time.LocalDate.of(2026, 12, 16), large!!.roasted); purchase!!.run { assertEquals("without the tracking", "https://northpier.example/kenya-gakuyuini", website); assertEquals("whose page it is says nothing about where it was bought", "", shop); assertTrue(bought != null) } }
        // the purchase leads back to the page
        tap("Details"); see("Kirinyaga"); assertEquals("not known, not shown", 0, c.onAllNodesWithText("Harvest").fetchSemanticsNodes().size); c.onNodeWithText("Purchase").performScrollTo(); touch("Roasted "); see("Harvest"); tap("Shop"); see("From the website"); c.picture("app/44d-shop"); tap("North Pier"); until("the shop") { lib.coffees.last().purchase!!.shop == "North Pier" }; see("Harvest"); c.picture("app/44b-website"); press("Open northpier.example"); assertEquals("https://northpier.example/kenya-gakuyuini", org.robolectric.Shadows.shadowOf(c.activity).nextStartedActivity.dataString)
        val id = lib.coffees.last().coffee.id; fun site() = lib.coffee(id)!!.purchase!!.website
        val f = c.onNodeWithContentDescription("Website"); f.assertTextContains("northpier.example"); f.performTextReplacement("https://northpier.example/harvest-2"); until("a newer page") { site().endsWith("harvest-2") }; c.picture("app/44c-edit-website"); f.performTextReplacement(""); until("taken out") { site().isEmpty() }; c.onNodeWithContentDescription("Open northpier.example").assertDoesNotExist()
    } }
    @Test fun `editing a coffee, a website and the bag fill in what's missing`() { val gate = java.util.concurrent.CountDownLatch(1); val page = web("https://northpier.example/pitalito", "Colombia Pitalito", "North Pier", "Region", "Huila", "Variety", "Caturra", "Process", "Natural", "Farm", "El Mirador", "Altitude", "1700 m")
        open(Page.Edit(3)); fun coffee() = lib.coffee(3)!!.coffee
        val before = coffee(); reads({ gate.await(); mapOf("Name" to "Colombia Pitalito", "Region" to "Huila", "Variety" to "Caturra", "Process" to "Natural", "Farm" to "El Mirador", "Altitude" to "1700", "Roaster" to "North Pier") }) {
        see("Scan bag"); c.picture("app/50a-edit-read"); tap("Website"); see("Paste"); backKey(); see("Scan bag"); tap("Website"); c.onNodeWithContentDescription("Web address").performTextInput("northpier.example/pitalito"); tap("Open"); assertEquals(page.url, opened); c.runOnIdle { shop(page) }; see("Reading")
        // going on doesn't wait for the answer
        tap("Next"); see("Scan bag"); see("Reading"); c.picture("app/50b-edit-reading"); gate.countDown(); until("filled in") { coffee().region == "Huila" }; see("Filled in"); see("Region, Farm or station, Variety, Altitude, Roaster, Website"); c.picture("app/50c-edit-filled")
        assertEquals(before.copy(region = "Huila", farm = "El Mirador", variety = listOf("Caturra"), altitude = 1700, roaster = "North Pier"), coffee()); lib.coffee(3)!!.purchase!!.run { assertEquals(page.url, website); assertEquals("", shop) }
        // what's changed by hand afterwards isn't undone
        c.onNodeWithText("Roaster").performScrollTo(); tap("Roaster"); c.onNodeWithContentDescription("New roaster").performTextInput("Mine"); press("Add"); until("typed") { coffee().roaster == "Mine" }; press("Undo filling in"); until("undone") { coffee() == before.copy(roaster = "Mine") && lib.coffee(3)!!.purchase!!.run { website.isEmpty() } }; c.onAllNodesWithText("Filled in").assertCountEquals(0)
        // the bag has the date, and looking without going on changes nothing
        eye = { s -> look = s; FakeBag(BACK) }; tap("Scan bag"); see("Bag weight"); repeat(6) { c.runOnIdle { look(lines(BACK), null) } }; see("16 Dec"); backKey(); see("Scan bag"); c.waitForIdle(); assertEquals(null, lib.coffee(3)!!.large!!.roasted)
        tap("Scan bag"); repeat(6) { c.runOnIdle { look(lines(BACK), null) } }; see("16 Dec"); tap("Next"); until("the date") { lib.coffee(3)!!.large!!.roasted == java.time.LocalDate.of(2026, 12, 16) }; see("Roast date"); assertEquals("Colombia Huila", coffee().name); assertEquals("Washed", coffee().process)
        press("Undo filling in"); until("no date") { lib.coffee(3)!!.large!!.roasted == null }
    } }
    @Test fun `a roast date from the shop's page`() { val page = web("https://kofio.example/danche", "Ethiopia Danche", "The Naughty Dog", "Roast date", "16.12.2026", "Process", "Natural"); val said = mapOf("Name" to "Ethiopia Danche", "Process" to "Natural"); open(); reads({ said + ("Date" to "2026-12-16") }) {
        fun read() { until("opened") { opened == page.url }; c.runOnIdle { shop(page) }; see("16 Dec") }
        c.runOnIdle { nav.go(Page.New(link = page.url)) }; read(); tap("Next"); see("Bag weight"); see("16 Dec"); c.onNodeWithText("No date on the bag").assertDoesNotExist()
        // a coffee bought long before that can't be from this roast
        nav.tab(Page.Coffees); fun fill(id: Long) { opened = ""; nav.go(Page.Edit(id)); tap("Website"); c.onNodeWithContentDescription("Web address").performTextInput(page.url); tap("Open"); read(); tap("Next"); see("Filled in"); until("the page") { lib.coffee(id)!!.purchase!!.website == page.url } }
        fill(3); assertEquals(null, lib.coffee(3)!!.purchase!!.roasted); nav.tab(Page.Coffees); val p = lib.coffee(3)!!.purchase!!.id; runBlocking { repo.purchase(p) { it.on(java.time.LocalDate.of(2026, 12, 20)).copy(website = "") } }; until("bought") { lib.coffee(3)!!.purchase!!.run { bought != null && website.isEmpty() } }; fill(3); until("the date") { lib.coffee(3)!!.purchase!!.roasted == java.time.LocalDate.of(2026, 12, 16) }
    } }
    @Test fun `the bag is right, whatever the page says`() { val page = web("https://kofio.example/guji", "Guji Shakiso", "North Pier", "Roast date", "16.12.2026", "Weight", "200 g"); open(); reads({ mapOf("Name" to "Guji Shakiso", "Date" to "2026-12-16", "Weight" to "200") }) {
        eye = { s -> look = s; FakeBag(LABEL) }; fun read() { until("opened") { opened == page.url }; c.runOnIdle { shop(page) }; see("16 Dec"); see("200 g") }; fun scan() { repeat(6) { c.runOnIdle { look(lines(LABEL), null) } }; see("14 Dec"); see("250 g") }
        c.runOnIdle { nav.go(Page.New(link = page.url)) }; read(); tap("Next"); see("16 Dec"); scan(); tap("Next"); see("Save"); see("14 Dec"); c.waitForIdle(); c.onNodeWithText("16 Dec").assertDoesNotExist(); nav.tab(Page.Coffees)
        // the bag first and then the page is the same
        opened = ""; c.runOnIdle { nav.go(Page.New()) }; see("Type it in"); scan(); tap("Next"); see("Save"); tap("Link"); c.onNodeWithContentDescription("Web address").performTextInput(page.url); tap("Open"); until("opened") { opened == page.url }; c.runOnIdle { shop(page) }; c.waitForIdle(); see("14 Dec"); tap("Next"); see("Save"); see("14 Dec"); see("250"); c.onNodeWithText("16 Dec").assertDoesNotExist()
    } }
    @Test fun `the answer comes while the form is open, and what's typed stays`() { val gate = java.util.concurrent.CountDownLatch(1); open(); reads({ gate.await(); kenya }) {
        c.runOnIdle { nav.go(Page.New(link = shopPage.url)) }; until("opened") { opened == shopPage.url }; c.runOnIdle { shop(shopPage) }; see("Reading"); tap("Type it in"); see("Save"); see("Reading"); c.picture("app/46-form-reading"); c.onAllNodes(hasSetTextAction()).onFirst().performTextInput("My Kenya")
        gate.countDown(); see("Kirinyaga"); see("My Kenya"); assertTrue(c.onAllNodesWithText("Kenya Gakuyuini").fetchSemanticsNodes().isEmpty()); assertTrue(c.onAllNodesWithText("Reading").fetchSemanticsNodes().isEmpty())
    } }
    @Test fun `another page in the same shop starts over, and trouble can be tried again`() { var works = false; val asked = java.util.concurrent.atomic.AtomicInteger(); open(); reads({ q -> asked.incrementAndGet(); if (!works) null else if ("Peru Cajamarca" in q) mapOf("Name" to "Peru Cajamarca") else kenya }) {
        c.runOnIdle { nav.go(Page.New(link = shopPage.url)) }; until("opened") { opened == shopPage.url }; c.runOnIdle { shop(shopPage) }; see("Couldn't read it"); c.picture("app/47-trouble"); assertEquals("not again by itself", 1, asked.get()); works = true; tap("Try again"); see("Kirinyaga")
        c.runOnIdle { shop(web("https://northpier.example/peru", "Peru Cajamarca", "North Pier", "Region", "Cajamarca")) }; see("Peru Cajamarca"); assertTrue(c.onAllNodesWithText("Kirinyaga").fetchSemanticsNodes().isEmpty()); tap("Next"); see("Save"); see("Peru Cajamarca"); assertEquals(3, asked.get())
    } }
    @Test fun `the main taste is chosen from the list`() { open(Page.One(3), Page.Edit(3)); fun main() = lib.coffee(3)!!.coffee.main
        tap("Main taste"); see("Nutty/Cocoa"); c.picture("app/30f-main-taste"); tap("Citrus fruit"); until("chosen") { main() == TasteGroup.Citrus }; see("Decaf"); see("Citrus fruit"); c.picture("app/30g-main-taste-chosen")
        tap("Main taste"); tap("Clear"); until("none") { main() == null }; tap("Berry"); until("another") { main() == TasteGroup.Berry }; backKey(); see("Split"); assertEquals(TasteGroup.Berry, lib.coffee(3)!!.group)
    }
    @Test fun `the model reads the bag along with the camera`() { var q = ""; open(); reads({ q = it; mapOf("Name" to "Ethiopia Guji Shakiso", "Farm" to "North Pier farm", "Roaster" to "North Pier") }) {
        eye = { s -> look = s; FakeBag(LABEL) }; press("New"); repeat(6) { c.runOnIdle { look(lines(LABEL), null) } }; see("14 Dec"); tap("Next"); see("Harvest"); see("North Pier"); see("14 Dec"); see("Heirloom"); assertTrue(q, "NORTH PIER" in q)
    } }
    @Test fun `a code on the bag, a shared page, and no camera or server`() {
        eye = { s -> look = s; FakeBag(BACK) }; open(); press("New"); see("Type it in"); c.runOnIdle { look(lines(BACK), "https://www.northpier.example/k") }; see("Open northpier.example"); c.picture("app/45-code"); tap("Open northpier.example"); assertEquals("https://www.northpier.example/k", opened); backKey(); see("Type it in"); backKey(); see("Coffees")
        c.runOnIdle { nav.go(Page.New(link = "https://shop.example/x")) }; until("opened") { opened == "https://shop.example/x" }; nav.tab(Page.Coffees)
        eye = null; c.runOnIdle { nav.go(Page.New(link = "https://shop.example/y")) }; until("opened") { opened == "https://shop.example/y" }; c.runOnIdle { shop(shopPage) }; see("Connect your server"); c.picture("app/48-no-server"); tap("Type it in"); see("Save")
    }
    @Test fun `finding the address in a shared text`() {
        assertEquals("https://a.example/b?c=1", link("Look at this: https://a.example/b?c=1")); assertEquals("https://a.example/b", link("http://a.example/b")); assertEquals("https://a.example/b", link("a.example/b")); assertEquals("https://a.example", link(" a.example ")); org.junit.Assert.assertNull(link("Good coffee. Try it")); org.junit.Assert.assertNull(link("")); org.junit.Assert.assertNull(link(null)); org.junit.Assert.assertNull(link("250 g")); assertEquals("a.example", host("https://www.a.example/b"))
        assertEquals(Site("https://a.example/k", "a.example", "Kenya", "Shop", listOf("250 g")), site("\"{\\\"url\\\":\\\"https://a.example/k\\\",\\\"host\\\":\\\"a.example\\\",\\\"title\\\":\\\"Kenya\\\",\\\"about\\\":\\\"Shop\\\",\\\"lines\\\":[\\\"250 g\\\"]}\"")); org.junit.Assert.assertNull(site("null")); org.junit.Assert.assertNull(site("\"{}\""))
    }
    @Test fun `the server in the settings`() {
        val nas = Nas(File(dir.root, "nas")); try {
            open(Page.Settings); tap("Server"); see("nas or"); c.picture("app/60-server"); val f = c.onNodeWithContentDescription("nas or 192.168.1.20"); f.performTextInput("not an address"); press("Add"); assertEquals("", server.address.value)
            f.performTextReplacement(nas.address); press("Add"); see("Asks for its secret"); c.onNodeWithContentDescription("Secret").performTextInput(Nas.SECRET); press("Add"); see("Whose phone"); c.onNodeWithContentDescription("Name").performTextInput("Ola"); press("Add"); see("Saved"); until("the name is there too") { "Ola" in nas.copy() }; c.picture("app/61-saved"); assertEquals(5, nas.about().coffees)
            // another phone wrote to it
            val other = coffee.app.data.json.decodeFromString<coffee.app.data.Copy>(nas.copy()).copy(coffees = listOf(coffee.app.data.Coffee(1, "Only this one")), purchases = emptyList(), bags = emptyList(), brews = emptyList(), draws = emptyList(), reviews = emptyList(), past = emptyList()); nas.put(coffee.app.data.json.encodeToString(coffee.app.data.Copy.serializer(), other))
            server.retry(); see("The server's data"); c.picture("app/62-choose"); c.onNodeWithText("The server's data").assertIsDisplayed(); c.onNodeWithText("This phone's data").assertIsDisplayed(); press("Keep The server's data"); until("restored") { lib.coffees.size == 1 && server.state.value is Sync.Done }; tap("Disconnect"); see("nas or"); nav.tab(Page.Coffees); see("Coffees")
        } finally { nas.close(); server.disconnect() }
    }
    @Test fun `a coffee I had before gets a new bag`() {
        nfc = null; open(); press("New"); c.onAllNodes(hasSetTextAction()).onFirst().performTextInput("rwanda nyamasheke"); tap("No date on the bag"); tap("Bag weight"); c.onNodeWithContentDescription("Other weight in grams").performTextInput("225"); tap("Done"); tap("Save"); see("You've had this one before"); c.picture("app/35-same"); tap("Bought again"); tap("Save")
        until("its page") { nav.page == Page.One(5) }; assertEquals(5, lib.coffees.size); assertEquals(2250, lib.coffee(5)!!.large!!.startTenths)
    }

    @Test fun `splitting a bag for the freezer`() {
        open(Page.One(2)); tap("Split"); assertEquals(Page.Split, nav.page); until("the scale") { scale.link.value == Link.On }; c.picture("app/40-split")
        dot.load = 3.6; until("the empty bag shows") { k.splitter.state.value!!.now == 36 }; see("3.6"); c.picture("app/40b-empty-bag"); until("the bag is tared") { k.splitter.state.value!!.run { phase == Fill.Fill && now == 0 } }; dot.load = 53.9; until("ready to scan") { k.splitter.state.value!!.run { phase == Fill.Scan && canSave } }; c.picture("app/41-scan-tag"); dot.load = 0.0; until("lifted") { k.splitter.state.value!!.run { off && now == -36 && shown == 503 } }; see("−3.6"); c.picture("app/41b-bag-off"); dot.load = 53.9; until("back") { !k.splitter.state.value!!.off && k.splitter.state.value!!.canSave }; until("a tag is wanted") { k.tags.wanted }
        scan("SMALLAAA"); until("saved") { lib.coffee(2)!!.frozen.size == 1 }; dot.load = 0.0; until("the next bag") { k.splitter.state.value!!.phase == Fill.Wait }; dot.load = 183.4; until("tared again, now in a bowl") { k.splitter.state.value!!.phase == Fill.Fill }; dot.load = 232.0
        until("full") { k.splitter.state.value!!.canSave && k.splitter.state.value!!.shown > 480 }; tap("Save without tag"); until("two bags") { lib.coffee(2)!!.frozen.size == 2 }; c.picture("app/42-two-bags"); tap("Finish"); see("Into the freezer"); c.picture("app/43-split-done"); tap("Done"); assertEquals(Page.One(2), nav.page)
        lib.coffee(2)!!.run { assertEquals("SMALLAAA", frozen.minBy { it.id }.tag); assertEquals(9960 - 503 - 486, large!!.leftTenths) }
    }

    @Test fun `a frozen bag is split and stays in the freezer`() { open(Page.One(4)); see("Take it out"); val b = lib.coffee(4)!!.main!!; c.picture("app/45-frozen"); tap("Split"); assertEquals(Page.Split, nav.page); assertEquals(b.id, k.splitter.state.value!!.bag.id); until("the scale") { scale.link.value == Link.On }
        dot.load = 3.6; until("tared") { k.splitter.state.value!!.run { phase == Fill.Fill && now == 0 } }; dot.load = 23.6; until("full") { k.splitter.state.value!!.canSave }; c.picture("app/45b-frozen-split"); val had = lib.coffee(4)!!.frozen.size; tap("Save without tag"); until("one more") { lib.coffee(4)!!.frozen.size == had + 1 }
        assertEquals("as long as the other", b.frozen, lib.coffee(4)!!.frozen.maxBy { it.id }.frozen); assertTrue(lib.bag(b.id)!!.isFrozen); tap("Finish"); see("In small bags"); c.picture("app/45c-frozen-done")
        // one that's only looked at, while another is open
        nav.go(Page.One(1)); press("Look at the frozen bag with 51 g"); see("Take it out"); tap("Split"); assertEquals(Page.Split, nav.page); assertEquals(5L, k.splitter.state.value!!.bag.id)
    }
    @Test fun `long farms, several varieties and the website`() { open(); val v = lib.coffee(1)!!.coffee; runBlocking { repo.edit(v.copy(farm = "Gititu Farmers Cooperative Society washing station", variety = listOf("SL28", "SL34", "Ruiru 11", "Batian"))); repo.purchase(2) { it.copy(website = "https://northpier.example/an-older-one") } }; nav.go(Page.One(1)); tap("Details"); see("washing station"); see("northpier.example"); c.onNodeWithContentDescription("Open northpier.example").assertHasClickAction()
        runBlocking { repo.purchase(1) { it.copy(website = "https://kofio.example/kenya") } }; see("kofio.example"); c.onNodeWithText("northpier.example").assertDoesNotExist(); press("Open kofio.example"); assertEquals("https://kofio.example/kenya", org.robolectric.Shadows.shadowOf(c.activity).nextStartedActivity.dataString); c.picture("app/96-details"); nav.go(Page.Edit(1)); see("Batian"); c.onNodeWithText("Variety").performScrollTo(); c.picture("app/96b-edit")
    }
    @Test fun `the coffees end with what is left and what was finished last`() {
        open(); fun down() { c.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Finished")); c.waitForIdle() }; down(); see("Coffee left"); see("1.6 kg"); see("Finished"); c.onNodeWithText("All", substring = true).assertDoesNotExist()
        runBlocking { listOf(2L, 3L).forEach { id -> lib.coffee(id)!!.open.forEach { repo.empty(it.id) } } }; until("three") { lib.archive.size == 3 }; tap("Not now"); until("asked once") { lib.asks == null }; down(); see("All 3"); see("629 g"); c.picture("app/97-finished")
        val (a, b, old) = lib.archive.map { it.coffee.name }; see(a); see(b); c.onNodeWithText(old).assertDoesNotExist(); press("All 3 finished"); assertEquals(Page.Archive, nav.page); see(old); backKey(); down(); touch(a); assertEquals(Page.One(lib.archive[0].coffee.id), nav.page)
    }
    @Test fun `a coffee says whether it would be bought again`() {
        open(Page.One(1)); see("Split"); c.picture("app/99-heart"); press("Buy it again: not said"); see("Buy it again?"); c.picture("app/99b-again"); tap("Cancel"); press("Buy it again"); tap("Maybe"); until("said") { lib.coffee(1)!!.again == Again.Maybe }; c.picture("app/99c-maybe"); press("Buy it again: maybe"); tap("Maybe"); until("taken back") { lib.coffee(1)!!.again == null }
        // it runs out: asked once, in the middle of whatever page this is
        runBlocking { repo.again(5, Again.Yes); repo.again(2, Again.No); lib.coffee(2)!!.open.forEach { repo.empty(it.id) }; lib.coffee(3)!!.open.forEach { repo.empty(it.id) } }; see("Would you buy it again?"); see("Colombia Huila is finished"); c.picture("app/99d-finished"); tap("Yes"); until("said") { lib.coffee(3)!!.again == Again.Yes && lib.asks == null }; c.onNodeWithText("Would you buy it again?").assertDoesNotExist()
        nav.go(Page.Archive); see("Archive"); assertEquals(2, c.onAllNodesWithContentDescription("Buy it again: yes").fetchSemanticsNodes().size); c.onNodeWithContentDescription("Buy it again: no").assertExists(); c.picture("app/99e-archive")
    }
    private fun swipe(left: Boolean) { c.onRoot().performTouchInput { if (left) swipeLeft() else swipeRight() }; c.waitForIdle() }
    @Test fun `swiping goes through the brews of the list`() {
        open(Page.One(1)); val l = lib.coffee(1)!!.brews.map { it.id }; fun at() = (nav.page as Page.Brew).id
        c.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("December")); c.onAllNodesWithContentDescription("water", substring = true).onFirst().performClick(); c.waitForIdle(); assertEquals(l[0], at())
        swipe(false); assertEquals("nothing before the newest", l[0], at()); swipe(true); until("the next") { at() == l[1] }; swipe(true); until("one more") { at() == l[2] }; c.picture("app/98-swiped"); swipe(false); until("back one") { at() == l[1] }
        tap("Edit"); swipe(true); assertEquals("not while it's changed", l[1], at()); val was = lib.brews.associate { it.id to it.grind }; press("Grind up"); until("the one that's seen") { lib.brews.first { it.id == l[1] }.grind > was[l[1]]!! }; assertTrue(lib.brews.all { it.id == l[1] || it.grind == was[it.id] }); tap("Done"); swipe(true); until("again") { at() == l[2] }
        backKey(); assertEquals("one step back", Page.One(1), nav.page)
        // only what the filter shows, also when rating one takes it out of there
        nav.tab(Page.Brews); see("December"); press("Only Great"); val great = lib.brews.filter { it.rating == Rating.Great }; c.onAllNodes(hasText("Great", substring = true) and hasClickAction()).onFirst().performClick(); c.waitForIdle(); val first = at(); assertTrue(great.any { it.id == first })
        tap("Edit"); tap("Bad"); until("rated") { lib.brews.first { it.id == first }.rating == Rating.Bad }; assertEquals(first, at()); tap("Done"); swipe(true); until("another great one") { at() != first && great.any { it.id == at() } }
        // another one is opened from outside
        c.runOnUiThread { nav.back(); nav.go(Page.Brew(5, true)) }; see("like lemon"); assertEquals(5L, at())
    }
    /** Opens the app in the middle of a pour, and finishes that. */
    private fun brewed(): Long { File(dir.root, "b.json").writeText(json.encodeToString(Brew.serializer(), Brew(1, "x", 1, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 16, 60, 93, step = Step.Pour, parts = listOf(Part(1, 155)), weighed = 155, dose = 150, mixed = Mixed(2350, 62), track = Track(Phase.Running, now() - 60_000, 90.0, 40.0))))
        open(); c.runOnUiThread { holder.next() }; until("saved") { holder.last.value != null }; c.runOnUiThread { holder.leave(); nav.tab(Page.Brews) }; see("How was it?"); return holder.last.value!!.id }
    @Test fun `a brew rated on its page isn't asked about any more`() {
        val id = brewed(); c.runOnUiThread { nav.go(Page.Brew(id)) }; see("Edit"); tap("Great"); until("rated") { lib.brews.first { it.id == id }.rating == Rating.Great }; until("not asked") { holder.last.value == null }; c.runOnUiThread { nav.tab(Page.Brews) }; c.waitForIdle(); c.onAllNodesWithText("Taste").assertCountEquals(0)
    }
    @Test fun `the strip offers the taste for a moment`() {
        val id = brewed(); c.onAllNodes(hasContentDescription("OK") and hasClickAction()).onLast().performClick(); until("rated") { lib.brews.first { it.id == id }.rating == Rating.OK }; see("Taste"); c.mainClock.advanceTimeBy(8000); until("gone") { holder.last.value == null }; c.mainClock.advanceTimeBy(500); c.onAllNodesWithText("Taste").assertCountEquals(0)
    }
    @Test fun `what's finished doesn't fly`() {
        open(); runBlocking { repo.again(3, Again.No); lib.coffee(3)!!.open.forEach { repo.empty(it.id) } }; until("two") { lib.archive.size == 2 }; c.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Finished")); c.waitForIdle()
        val name = lib.archive[0].coffee.name; val was = c.onNodeWithText(name).fetchSemanticsNode().boundsInRoot; c.mainClock.autoAdvance = false; c.runOnUiThread { nav.go(Page.One(3)) }
        repeat(8) { c.mainClock.advanceTimeByFrame(); c.waitForIdle(); val now = c.onAllNodesWithText(name).fetchSemanticsNodes().map { it.boundsInRoot }; assertTrue("$was $now", now.all { it == was || it.top < 400f }) }
        c.mainClock.autoAdvance = true; c.waitForIdle(); see("Details")
    }
    /** Picks [f] where Android asks for a file. */
    private fun pick(f: File, action: String) { val s = org.robolectric.Shadows.shadowOf(c.activity); val asked = s.nextStartedActivityForResult.intent; assertEquals(action, asked.action); c.runOnUiThread { s.receiveResult(asked, android.app.Activity.RESULT_OK, android.content.Intent().setData(android.net.Uri.fromFile(f))) }; c.waitForIdle() }
    @Test fun `everything goes into a file and comes back`() {
        open(); val f = File(dir.root, "backup.json"); val was = runBlocking { repo.copy() }; nav.tab(Page.Settings); tap("Backup"); c.picture("app/98-backup"); tap("Export"); pick(f, android.content.Intent.ACTION_CREATE_DOCUMENT); see("Backup saved"); tap("OK"); assertEquals(was, Copy.read(f.readText()))
        runBlocking { repo.deleteCoffee(1); repo.addCoffee(Coffee(name = "After the backup"), 2500, null, null) }; until("changed") { lib.coffee(1) == null && lib.named("After the backup") != null }; fun import(x: File) { tap("Import"); pick(x, android.content.Intent.ACTION_OPEN_DOCUMENT) }
        import(f); see("Replace everything?"); see("5 coffees"); c.picture("app/98b-replace"); tap("Cancel"); assertNull(lib.coffee(1)); import(f); see("Replace everything?"); tap("Replace"); see("Backup imported"); until("back") { lib.coffee(1) != null && lib.named("After the backup") == null }; assertEquals(was, runBlocking { repo.copy() }); tap("OK")
        // nothing changes with a file that can't be used
        val bad = File(dir.root, "bad"); bad.writeText("hello"); import(bad); see("This isn't a coffee backup"); tap("OK"); bad.writeText(f.readText().replaceFirst("\"format\":${Copy.FORMAT}", "\"format\":99")); import(bad); see("from another version"); tap("OK"); import(File(dir.root, "gone")); see("Can't read this file"); assertEquals(was, runBlocking { repo.copy() })
    }
    @Test fun `a brew started while splitting has the scale for itself`() {
        open(Page.One(2)); tap("Split"); until("the scale") { scale.link.value == Link.On }; c.runOnUiThread { nav.go(Page.One(1)) }; tap("Brew"); tap("Weigh beans"); assertEquals(Step.Beans, holder.brew.value!!.step)
        dot.load = 180.0; until("the cup") { holder.brew.value!!.hold.shown == 1800 }; Thread.sleep(1500); assertEquals(0, dot.written.count { it.cmd == Dot.TARE }); assertEquals(1800, holder.brew.value!!.hold.shown)
    }
    @Test fun `just under five grams left after splitting is asked about`() {
        open(Page.One(3)); tap("Split"); until("the scale") { scale.link.value == Link.On }; dot.load = 3.6; until("the bag is tared") { k.splitter.state.value!!.phase == Fill.Fill }; dot.load = 9.9; until("full") { k.splitter.state.value!!.run { canSave && shown == 63 } }
        tap("Save without tag"); until("saved") { lib.coffee(3)!!.frozen.size == 1 }; tap("Finish"); see("Into the freezer"); see("Is the big bag empty?")
    }
    @Test fun `back from a bag that isn't empty yet waits for a tag again`() {
        open(); press("New"); name().performTextInput("Peru Cajamarca"); tap("No date on the bag"); tap("Bag weight"); tap("250 g"); tap("Save"); until("a tag is wanted") { k.tags.wanted }; scan("KENYAAAA"); see("This bag isn't empty yet")
        backKey(); see("Scan tag"); until("a tag is wanted again") { k.tags.wanted }; assertEquals("KENYAAAA", lib.bag(1)!!.tag)
    }
    @Test fun `without a camera the answer still fills the form`() { val gate = java.util.concurrent.CountDownLatch(1); open(); reads({ gate.await(); kenya }) {
        c.runOnIdle { nav.go(Page.New(link = shopPage.url)) }; until("opened") { opened == shopPage.url }; c.runOnIdle { shop(shopPage) }; see("Reading"); backKey(); see("Save"); gate.countDown(); see("Kirinyaga"); see("Kenya Gakuyuini")
    } }
    @Test fun `sorting brewers, removing one, and sorting again`() {
        open(Page.Settings); tap("Brewers"); press("Add Aeropress"); until("three") { lib.settings.brewers.size == 3 }; press("Add French press"); until("four") { lib.settings.brewers.size == 4 }
        fun drag(n: String, rows: Int) { c.onNodeWithContentDescription("Move $n").performScrollTo().performTouchInput { down(center); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, rows * 6f * density)) }; up() }; c.waitForIdle() }
        drag("Hario V60 02", 1); until("one down") { lib.settings.brewers.take(2) == listOf(Brewer.Deep27, Brewer.V60) }; drag("Hario V60 02", 1); until("two down") { lib.settings.brewers.take(3) == listOf(Brewer.Deep27, Brewer.Aeropress, Brewer.V60) }
        press("Remove Aeropress"); until("removed") { Brewer.Aeropress !in lib.settings.brewers }; drag("Hario V60 02", -1); until("up again") { lib.settings.brewers.first() == Brewer.V60 }; assertEquals(3, lib.settings.brewers.size); assertTrue(Brewer.Aeropress !in lib.settings.brewers)
    }

    @Test fun `rating later, and settings that stay`() {
        open(Page.Brew(5)); see("Bad"); tap("Great"); until("rated") { lib.brews.find { it.id == 5L }!!.rating == Rating.Great }; tap("Sour"); until("a word") { "Sour" in on(5) }; c.onNodeWithContentDescription("Your own word").performScrollTo().performTextInput("Cherry"); press("Add")
        until("its own word") { lib.words.any { it.name == "Cherry" && !it.archived } && "Cherry" in on(5) }; c.onNodeWithContentDescription("Note").performScrollTo().performTextInput("Finer next time"); until("the note") { lib.brews.find { it.id == 5L }!!.note == "Finer next time" }
        nav.tab(Page.Settings); tap("Extra water"); press("Extra water up"); until("more water") { lib.settings.extraG == 15 }; tap("Drinking temperature"); press("Drinking temperature down"); until("cooler") { lib.settings.drink == 59 }; c.picture("app/17b-drink"); tap("Rating reminder"); repeat(12) { press("Rating reminder down") }; until("off") { lib.settings.reminderMin == null }; tap("Brewers"); press("Remove Cafec Deep 27"); until("removed") { lib.settings.brewers == listOf(Brewer.V60) }; press("Add Aeropress"); until("added") { lib.settings.brewers == listOf(Brewer.V60, Brewer.Aeropress) }
        tap("Pour profiles"); tap("New profile"); until("its page") { nav.page is Page.Pours }; see("Pour 2"); press("Pour 1 target up"); until("saved") { lib.profiles.any { it.pours.firstOrNull()?.times == 3.5 } }; tap("Delete profile"); see("Undo"); assertTrue(lib.profiles.none { it.pours.firstOrNull()?.times == 3.5 }); tap("Undo"); until("back again") { lib.profiles.any { it.pours.firstOrNull()?.times == 3.5 } }
    }
    @Test fun `editing, and a bag that's empty after all`() {
        open(Page.One(3)); tap("Edit"); c.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("Kenya Kiambu Gititu Peaberry"); see("Another coffee has this name"); c.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("Colombia Huila Decaf"); until("renamed") { lib.coffee(3)!!.coffee.name == "Colombia Huila Decaf" }
        // there's a lot in it, so it asks. It has no roast date, so there's nothing about its age
        press("Bag with 11 g"); see("Purchase"); c.onNodeWithText("days old", substring = true).assertDoesNotExist(); c.picture("app/50e-bag-no-date"); tap("Empty"); see("Is this bag empty?"); c.picture("app/51-sure-empty"); tap("Cancel"); c.onNodeWithText("Is this bag empty?").assertDoesNotExist(); assertFalse(lib.coffee(3)!!.archived)
        tap("Empty"); tap("It's empty"); until("archived") { lib.coffee(3)!!.archived }; tap("Not now"); until("asked once") { lib.asks == null }; assertEquals(Page.Edit(3), nav.page); c.onNodeWithText("Bags").assertDoesNotExist(); see("Not empty"); c.picture("app/50d-edit-end"); tap("Not empty"); until("back") { !lib.coffee(3)!!.archived }; see("Bags"); c.onNodeWithText("Not empty").assertDoesNotExist(); assertEquals(Page.Edit(3), nav.page)
    }
    @Test fun `with little left in a bag, empty doesn't ask`() { open(); val l = lib.coffee(3)!!.large!!; runBlocking { repo.split(l.id, l.leftTenths - 100, null) }; until("10 g") { lib.bag(l.id)!!.leftTenths == 100 }
        nav.go(Page.Edit(3)); press("Bag with 10 g"); tap("Empty"); until("empty") { lib.coffee(3)!!.bags.first { it.id == l.id }.emptied != null }
    }
    @Test fun `a bag has its own page, and its tag is given there`() { open(Page.Edit(1)); see("Name"); c.onNodeWithText("Roast date").assertDoesNotExist(); c.onNodeWithText("Bags").performScrollTo(); c.onNodeWithText("Delete coffee").performScrollTo(); c.picture("app/10d-edit-bags"); press("Bag with 148 g, has a tag"); assertEquals(Page.Bag(1), nav.page)
        see("14 days old"); see("Has a tag"); see("12 Dec"); see("72 zł"); see("Oct 2025"); c.onNodeWithText("Brews").assertDoesNotExist(); c.picture("app/52-bag")
        press("Remove the tag"); until("no tag") { lib.bag(1)!!.tag == null }; see("No tag"); assertFalse(k.tags.wanted)
        press("Add a tag"); until("a tag is wanted") { k.tags.wanted }; see("Scan tag"); c.onNodeWithText("No tag").assertDoesNotExist(); c.picture("app/52b-bag-tag"); scan(null); see("couldn't be written"); scan("NEWNEWAA"); until("it has one") { lib.bag(1)!!.tag == "NEWNEWAA" }; see("Has a tag"); assertFalse(k.tags.wanted)
        // the one it has already is fine too
        press("New tag"); until("wanted") { k.tags.wanted }; scan("NEWNEWAA"); see("Has a tag"); assertEquals("NEWNEWAA", lib.bag(1)!!.tag)
        // one that's still on another bag with coffee in it
        press("New tag"); until("wanted") { k.tags.wanted }; scan("GUJIAAAA"); see("This bag isn't empty yet"); see("Ethiopia Guji"); backKey(); until("wanted again") { k.tags.wanted }; assertEquals("GUJIAAAA", lib.bag(6)!!.tag); backKey(); see("Has a tag"); assertFalse(k.tags.wanted); assertEquals(Page.Bag(1), nav.page)
        press("New tag"); until("wanted") { k.tags.wanted }; scan("GUJIAAAA"); tap("It's empty, use it again"); until("moved") { lib.bag(1)!!.tag == "GUJIAAAA" && lib.bag(6)!!.run { tag == null && emptied != null } }; see("Ethiopia Guji Shakiso Natural Anaerobic is finished"); tap("Not now"); until("asked once") { lib.asks == null }
        tap("Purchase"); assertEquals(Page.Bought(1, 1), nav.page); backKey(); backKey(); assertEquals(Page.Edit(1), nav.page); see("Bags")
        // without NFC there's nothing to scan
        nfc = null; press("Bag with 19 g"); see("27 days in the freezer"); see("13 days old"); see("26 Nov"); see("Taken out"); see("23 Dec"); button("Freeze").assertIsNotEnabled(); c.picture("app/52c-bag-was-frozen"); c.onNodeWithText("No tag").assertDoesNotExist(); c.onNodeWithText("Add").assertDoesNotExist()
    }
    @Test fun `every popup is in the middle of the screen`() { open()
        fun middle(title: String, name: String) { see(title); c.picture("app/$name"); val p = c.onNode(isDialog()).fetchSemanticsNode().boundsInRoot; val all = c.onRoot().fetchSemanticsNode().boundsInRoot
            assertEquals(title, all.center.x, p.center.x, 1f); assertEquals(title, all.center.y, p.center.y, 1f); backKey(); c.onNodeWithText(title).assertDoesNotExist() }
        nav.go(Page.Bag(1)); tap("Empty"); middle("Is this bag empty?", "54a-middle"); nav.go(Page.Edit(1)); tap("Delete coffee"); middle("Delete this coffee?", "54b-middle")
        nav.go(Page.Bought(1, 2)); tap("Delete purchase"); middle("Delete this purchase?", "54c-middle"); nav.go(Page.Brew(3, true)); tap("Delete brew"); middle("Delete this brew?", "54d-middle")
        nav.go(Page.One(1)); tap("Split"); middle("Split which bag?", "54e-middle")
    }
    @Test fun `a frozen bag is taken out on its page`() { open(Page.Edit(1), Page.Bag(3)); see("Frozen for 6 days"); see("8 days old"); button("Empty").assertIsEnabled(); c.picture("app/53-bag-frozen"); tap("Take it out"); until("out") { lib.bag(3)!!.thawed != null }; see("6 days in the freezer"); button("Freeze").assertIsNotEnabled(); button("Empty").assertIsEnabled(); see("Taken out"); c.picture("app/53b-bag-out"); backKey(); press("Bag with 50 g, has a tag"); assertEquals(Page.Bag(3), nav.page) }
    @Test fun `a bag is frozen on its page, and the days can be corrected`() { open(Page.Edit(1), Page.Bag(1)); see("14 days old"); c.onNodeWithText("Frozen").assertDoesNotExist(); tap("Freeze"); until("frozen") { lib.bag(1)!!.frozen == Sample.today }; see("Frozen today"); see("Take it out"); c.picture("app/53c-bag-just-frozen")
        fun day(d: String) { c.onNode(hasText("$d, 2026", substring = true) and hasClickAction() and hasAnyAncestor(isDialog())).performClick(); c.waitForIdle() }
        touch("Today"); see("Clear"); c.picture("app/53d-frozen-day"); day("December 20"); tap("OK"); until("on the 20th") { lib.bag(1)!!.frozen?.dayOfMonth == 20 }; see("Frozen for 6 days"); see("8 days old"); see("20 Dec")
        tap("Take it out"); until("out") { lib.bag(1)!!.thawed != null }; see("Taken out")
        // it can't have been taken out before it went in
        touch("Taken out"); see("Clear"); c.onNode(hasText("December 19, 2026", substring = true) and hasAnyAncestor(isDialog())).assertIsNotEnabled(); day("December 22"); tap("OK"); until("on the 22nd") { lib.bag(1)!!.thawed?.dayOfMonth == 22 }; see("2 days in the freezer")
        touch("Taken out"); tap("Clear"); until("back in") { lib.bag(1)!!.isFrozen }; see("Take it out"); touch("20 Dec"); tap("Clear"); until("never frozen") { !lib.bag(1)!!.wasFrozen }; see("14 days old"); button("Freeze").assertIsEnabled()
        // a frozen one can be empty too
        nav.go(Page.Bag(3)); tap("Empty"); see("Is this bag empty?"); tap("It's empty"); until("empty") { lib.bag(3)!!.emptied != null }; assertEquals(Page.Bag(1), nav.page)
    }
    @Test fun `the grams in a bag are typed over, and it asks first`() { open(Page.Edit(1), Page.Bag(1)); val sure = "Change the weight?"
        fun field() = c.onNodeWithContentDescription("Grams left")
        fun shut() = c.onNode(hasSetTextAction()).assertDoesNotExist()
        press("148 grams left"); field().assertIsFocused(); c.picture("app/55-grams"); field().performTextInput("120"); c.picture("app/55b-typed"); field().performImeAction(); see(sure); see("From 148 g to 120 g"); c.picture("app/55c-sure"); tap("Cancel"); shut(); assertEquals(1480, lib.bag(1)!!.leftTenths); press("148 grams left")
        // a tap beside it is the end of typing, and nothing else
        field().performTextInput("120"); c.onNode(hasText("Empty") and hasClickAction()).performClick(); see(sure); c.onNodeWithText("Is this bag empty?").assertDoesNotExist(); tap("Change"); until("120 g") { lib.bag(1)!!.leftTenths == 1200 }; press("120 grams left")
        // the same, nothing, or back: nothing to ask
        field().performImeAction(); shut(); press("120 grams left"); field().performTextClearance(); field().performImeAction(); shut(); press("120 grams left"); field().performTextInput("90"); backKey(); shut(); c.onNodeWithText(sure).assertDoesNotExist(); assertEquals(Page.Bag(1), nav.page); assertEquals(1200, lib.bag(1)!!.leftTenths)
        press("120 grams left"); field().performTextInput("1000"); field().performImeAction(); tap("Change"); until("1000 g") { lib.bag(1)!!.leftTenths == 10000 }; assertEquals("only this one", 190, lib.bag(2)!!.leftTenths); c.picture("app/55d-more")
    }
    @Test @Config(qualifiers = "w360dp-h616dp-xhdpi", fontScale = 1.3f) fun `a bag on a small phone with large text`() { open(Page.Edit(1), Page.Bag(2)); runBlocking { repo.left(2, 10000) }; until("1000 g") { lib.bag(2)!!.leftTenths == 10000 }; see("27 days in the freezer"); press("1000 grams left"); c.picture("small/30-bag"); backKey(); nav.go(Page.Bag(3)); see("Take it out"); c.picture("small/30b-bag-frozen") }
    @Test fun `a bag that's gone has no page any more`() { open(Page.Edit(1), Page.Bag(2)); see("13 days old"); touch("Purchase"); see("Delete purchase"); tap("Delete purchase"); see("Delete this purchase?"); val n = lib.coffee(1)!!.purchases.size; c.onAllNodes(hasText("Delete", substring = true) and hasClickAction()).onLast().performClick(); until("gone") { lib.coffee(1)!!.purchases.size == n - 1 }; until("back in Edit") { nav.page == Page.Edit(1) }; see("Bags")
        // one bag less on the purchase can be this one
        runBlocking { repo.purchase(3) { it.copy(bags = 2) }; repo.count(3, 1); repo.count(3, -1) }; until("one more, one less") { lib.coffee(2)!!.bags.size == 1 }; runBlocking { repo.count(3, 1) }; until("two") { lib.coffee(2)!!.bags.size == 2 }; val b = lib.coffee(2)!!.bags.maxOf { it.id }; nav.go(Page.Bag(b)); see("Purchase"); runBlocking { repo.count(3, -1) }; until("back") { nav.page == Page.Edit(1) }
    }
    @Test fun `what the coffee costs, and decaf`() {
        open(Page.One(1)); tap("Details"); see("288 zł/kg"); touch("14 Dec"); see("Purchase date"); c.onNodeWithContentDescription("Price").performTextReplacement("80,5"); until("the new price") { lib.paid(1).price?.text == "80.50 PLN" }; backKey(); see("322 zł/kg"); tap("Edit"); see("Taste")
        fun box() = c.onNode(hasText("Decaf") and hasClickAction())
        box().performScrollTo().assertIsOff().performClick(); until("decaf") { lib.coffee(1)!!.coffee.decaf }; box().assertIsOn(); c.picture("app/10c-decaf"); backKey(); see("Decaf")
        // the small bags were bought with the large one
        assertEquals("80.50 PLN", lib.paid(3).price!!.text)
        nav.go(Page.One(2)); tap("Details"); see("65 €/kg"); c.picture("app/05b-euros"); nav.tab(Page.Brews); see("December"); val had = "Coffee for ${Math.round(lib.cost(lib.brews.filter { it.date.monthValue == 12 && it.date.year == 2026 })!!)} zł"; until(had) { c.onAllNodesWithContentDescription(had).fetchSemanticsNodes().isNotEmpty() }
        nav.tab(Page.Settings); tap("Currency"); see("Czech koruna"); c.picture("app/17b-currency"); val find = c.onNodeWithContentDescription("Search")
        find.performTextInput("zloty"); see("Polish złoty"); c.onNodeWithText("Euro").assertDoesNotExist(); c.onNodeWithText("Others").assertDoesNotExist(); find.performTextReplacement("kr"); see("Danish krone"); see("Swedish krona"); c.picture("app/17c-currency-search"); find.performTextReplacement("xyz"); see("Not on the list"); c.picture("app/17d-currency-none"); find.performTextReplacement(""); see("Others"); c.onNodeWithText("Not on the list").assertDoesNotExist(); find.performTextReplacement("eur"); tap("Euro"); until("euros") { lib.settings.currency == "EUR" }; assertEquals(Page.Settings, nav.page); nav.tab(Page.Brews); see("December"); c.picture("app/11b-brews-euros"); assertEquals("only the coffee from the euro bag", 2 * 15.5 / 1000 * 64.5, lib.cost(lib.brews)!!, .001)
    }
    @Test fun `a new bag of a known coffee has its own price`() {
        open(Page.New()); c.onNodeWithContentDescription("Name").performTextInput("Colombia Huila"); tap("No date on the bag"); tap("Bag weight"); tap("250 g"); c.onNodeWithContentDescription("Price").performScrollTo().performTextInput("48"); c.picture("app/40-new-price")
        tap("Save"); see("You've had this one before"); c.picture("app/40b-same"); tap("Bought again"); see("Roast date"); c.onNode(hasText("Decaf")).assertDoesNotExist(); c.onNodeWithContentDescription("Price").assertTextContains("48"); c.picture("app/41-same-price"); tap("Save"); see("Scan tag"); scan("NEWTAGAA"); until("added") { lib.coffee(3)!!.purchase!!.price?.text == "48 PLN" }; assertEquals(2, lib.coffee(3)!!.count)
    }
    @Test fun `a price in another currency`() {
        fun price() = c.onNodeWithContentDescription("Price")
        nfc = null; open(); nav.go(Page.New()); c.onNodeWithContentDescription("Name").performTextInput("Peru Cajamarca"); tap("No date on the bag"); tap("Bag weight"); tap("250 g")
        // the currency first, then the price, and changed once more after it
        press("Currency, Polish złoty"); see("Czech koruna"); c.picture("app/42-currency"); backKey(); press("Currency, Polish złoty"); tap("Euro"); see("€"); price().performTextInput("16,5"); c.picture("app/42b-in-euros"); price().performTextClearance(); price().performTextInput("18,5"); press("Currency, Euro"); tap("Czech koruna"); see("Kč"); price().assertTextContains("18.50"); press("Currency, Czech koruna"); tap("Euro"); tap("Save")
        until("its page") { nav.page is Page.One }; val it = (nav.page as Page.One).id; assertEquals("18.50 EUR", lib.coffee(it)!!.purchase!!.price!!.text); tap("Details"); see("74 €/kg"); val id = lib.coffee(it)!!.purchase!!.id
        nav.go(Page.Bought(it, id)); press("Currency, Euro"); tap("British pound"); until("pounds") { lib.coffee(it)!!.purchase!!.price!!.text == "18.50 GBP" }; see("£"); c.picture("app/42c-purchase"); price().performTextClearance(); until("no price") { lib.coffee(it)!!.purchase!!.price == null }; price().performTextInput("20"); until("still pounds") { lib.coffee(it)!!.purchase!!.price?.text == "20 GBP" }
        assertEquals("the one in the settings stays", "PLN", lib.settings.currency)
    }
    @Test fun `a roaster is picked like a shop`() { open()
        runBlocking { listOf(1L to "HAYB", 2L to "HAYB", 3L to "HAYB Coffee Warsaw").forEach { (id, r) -> repo.edit(lib.coffee(id)!!.coffee.copy(roaster = r)) } }; until("three") { lib.roasters.size >= 2 && lib.roasters.first() == "HAYB" }
        nav.go(Page.Edit(3)); see("Name"); c.onNodeWithText("Roaster").performScrollTo(); tap("Roaster"); see("Your roasters"); c.picture("app/70b-roasters"); tap("HAYB"); until("one name") { lib.coffee(3)!!.coffee.roaster == "HAYB" }; assertFalse("HAYB Coffee Warsaw" in lib.roasters)
        // written a little differently it's still the same one
        c.onNodeWithText("Roaster").performScrollTo(); tap("Roaster"); c.onNodeWithContentDescription("New roaster").performTextInput("hayb "); press("Add"); see("Name"); c.waitForIdle(); assertEquals("HAYB", lib.coffee(3)!!.coffee.roaster)
        c.onNodeWithText("Roaster").performScrollTo(); tap("Roaster"); tap("Clear"); until("none") { lib.coffee(3)!!.coffee.roaster.isEmpty() }
    }
    @Test fun `three bags at once, a tag for each`() {
        open(Page.New()); name().performTextInput("Peru Cajamarca"); tap("No date on the bag"); tap("Bag weight"); tap("250 g"); repeat(2) { press("Bags up") }; c.onNodeWithContentDescription("Bags 3").assertExists(); c.onNodeWithContentDescription("Price per bag").performScrollTo().performTextInput("72"); tap("Shop"); see("Kofio"); c.picture("app/70-shops")
        c.onNodeWithContentDescription("New shop").performTextInput("Coffee and Tea Warehouse Kraków"); press("Add"); see("Price per bag"); c.onNodeWithText("Roast date").performScrollTo(); c.picture("app/71-three-bags")
        tap("Save"); see("Skip the rest"); until("a tag is wanted") { k.tags.wanted }; scan("PERUAAAA"); until("the second") { c.onAllNodesWithContentDescription("Bag 2 of 3").fetchSemanticsNodes().isNotEmpty() }; c.picture("app/72-second-tag"); scan("PERUAAAA"); see("another of these bags")
        // one step back, and the first one again
        backKey(); until("the first") { c.onAllNodesWithContentDescription("Bag 1 of 3").fetchSemanticsNodes().isNotEmpty() }; scan("PERUAAAA"); tap("No tag"); until("the last") { c.onAllNodesWithContentDescription("Bag 3 of 3").fetchSemanticsNodes().isNotEmpty() }; c.onNodeWithText("Skip the rest").assertDoesNotExist(); c.picture("app/73-last-tag"); scan("PERUCCCC")
        until("its page") { nav.page is Page.One }; val v = lib.coffees.last(); assertEquals(listOf("PERUAAAA", null, "PERUCCCC"), v.bags.sortedBy { it.id }.map { it.tag }); v.purchases.single().run { assertEquals(3, bags); assertEquals("72 PLN", price!!.text); assertEquals("Coffee and Tea Warehouse Kraków", shop) }; c.picture("app/74-with-three")
        tap("Details"); see("3 × 250 g"); c.picture("app/75-one-purchase"); touch("3 × 250 g"); see("Price per bag"); c.picture("app/76-purchase"); tap("Bag weight"); tap("200 g"); until("weighed again") { lib.coffees.last().bags.all { it.startTenths == 2000 } }
        // the rest without
        nav.go(Page.New("PERUDDDD")); name().performTextInput("Bolivia Caranavi"); tap("No date on the bag"); tap("Bag weight"); tap("250 g"); press("Bags up"); press("Bags up"); tap("Save"); until("the second") { c.onAllNodesWithContentDescription("Bag 2 of 3").fetchSemanticsNodes().isNotEmpty() }; tap("Skip the rest"); until("its page") { nav.page is Page.One }; assertEquals(listOf("PERUDDDD", null, null), lib.coffees.last().bags.sortedBy { it.id }.map { it.tag })
    }
    @Test fun `days from the calendar`() {
        nfc = null; open(Page.New()); name().performTextInput("Peru Cajamarca"); tap("Bag weight"); tap("250 g")
        fun day(s: String) = c.onNode(hasText(s, substring = true) and hasClickAction() and hasAnyAncestor(isDialog()))
        tap("Roast date"); see("OK"); c.picture("app/45-calendar", dialog = true); day("December 28,").assertIsNotEnabled(); day("December 14,").performClick(); c.onNodeWithText("Cancel").performClick(); c.waitForIdle(); c.onNodeWithText("Save").assertIsNotEnabled()
        tap("Roast date"); see("OK"); day("December 14,").performClick(); c.onNodeWithText("OK").performClick(); see("14 Dec"); tap("Purchase date"); see("OK"); day("December 20,").performClick(); c.onNodeWithText("OK").performClick(); see("20 Dec"); tap("Save"); until("its page") { nav.page is Page.One }
        fun p() = lib.coffees.last().purchase!!
        assertEquals(java.time.LocalDate.of(2026, 12, 14), p().roasted); assertEquals(java.time.LocalDate.of(2026, 12, 20), p().bought)
        nav.go(Page.Bought(p().coffeeId, p().id)); tap("Roast date"); see("Clear"); c.onNodeWithText("Clear").performClick(); until("no date") { p().roasted == null }; assertEquals("the bags know", null, lib.coffees.last().large!!.roasted)
    }
    @Test fun `a purchase and a coffee added by mistake`() {
        open(Page.One(1)); tap("Details"); touch("19 Nov"); val v = lib.coffee(1)!!; val old = v.purchases.first { it.id == 2L }; val its = lib.brewsOf(old); val mine = lib.brewsOf(v.purchases.first { it.id == 1L }); assertTrue(mine.isNotEmpty())
        tap("Delete purchase"); see("Delete this purchase?"); c.picture("app/80a-delete-purchase"); tap("Cancel"); assertEquals(2, lib.coffee(1)!!.purchases.size)
        tap("Delete purchase"); tap(if (its.isEmpty()) "Delete" else if (its.size == 1) "Keep its brew" else "Keep its ${its.size} brews"); until("one left") { lib.coffee(1)!!.purchases.map { it.id } == listOf(1L) }; assertEquals("the brews stay", v.brews.size, lib.coffee(1)!!.brews.size); assertTrue(nav.page is Page.Details)
        assertTrue(lib.coffee(1)!!.bags.all { it.purchase == 1L })
        // the only one left is the coffee itself
        touch("14 Dec"); tap("Delete coffee"); see("Delete this coffee?"); see("1 purchase and"); c.picture("app/80b-delete-coffee"); tap("Delete"); until("gone") { lib.coffee(1) == null }; assertEquals(Page.Coffees, nav.page); assertTrue(lib.brews.none { it.coffeeId == 1L }); see("Coffees")
        // from Edit
        nav.go(Page.Edit(3)); tap("Delete coffee"); see("Delete this coffee?"); c.picture("app/80c-delete-in-edit"); tap("Cancel"); assertTrue(lib.coffee(3) != null); tap("Delete coffee"); tap("Delete"); until("gone too") { lib.coffee(3) == null }; assertEquals(Page.Coffees, nav.page)
    }
    @Test fun `while a brew runs nothing can be deleted`() {
        open(); tap("Brew"); tap("Weigh beans"); until("the beans") { holder.brew.value!!.step == Step.Beans }; dot.load = 482.0; until("a cup") { holder.brew.value!!.hold.shown > 1000 }; holder.tare(); until("tared") { holder.brew.value!!.tared }; dot.load = 497.0; until("runs") { holder.brew.value!!.live }
        nav.go(Page.Edit(1)); see("Name"); c.onNodeWithText("Delete coffee").assertDoesNotExist(); c.onNodeWithText("Merge").assertDoesNotExist(); nav.go(Page.Bought(1, 1)); see("Purchase date"); c.onNodeWithText("Delete purchase").assertDoesNotExist()
        // the bag it's made with can't be marked as empty, another one can
        nav.go(Page.Bag(1)); see("14 days old"); button("Empty").assertIsNotEnabled(); button("Freeze").assertIsNotEnabled(); c.onNodeWithContentDescription("148 grams left", substring = true).assertHasNoClickAction(); nav.go(Page.Bag(2)); see("13 days old"); button("Empty").assertIsEnabled(); c.runOnUiThread { nav.back(); nav.back() }; see("Purchase date")
        holder.stop(false); until("no brew") { holder.brew.value == null }; see("Delete purchase"); nav.go(Page.Bag(1)); see("14 days old"); button("Empty").assertIsEnabled()
    }
    @Test fun `one bag more or less`() {
        open(Page.One(1)); tap("Details"); touch("14 Dec"); fun p() = lib.coffee(1)!!.purchases.first { it.id == 1L }
        val had = lib.coffee(1)!!.bags.size; val large = lib.coffee(1)!!.large!!.id; c.onNodeWithContentDescription("Bags down").assertIsNotEnabled()
        press("Bags up"); until("two") { p().bags == 2 && lib.coffee(1)!!.bags.size == had + 1 }; assertEquals("still the one in use", large, lib.coffee(1)!!.large!!.id); see("Price per bag"); c.picture("app/76b-two-bags"); press("Bags down"); until("one") { p().bags == 1 && lib.coffee(1)!!.bags.size == had }; assertEquals(large, lib.coffee(1)!!.large!!.id)
        c.onNodeWithContentDescription("Bags down").assertIsNotEnabled()
    }
    @Test fun `what else was done to a coffee`() { open(); see("Washed, 14"); see("Natural, anaerobic, 5"); val l = lib.coffees.associate { it.coffee.id to it.coffee }; runBlocking { repo.edit(l.getValue(1).copy(name = "#24 Indonesia Simalem", processDetails = "Co-fermented with jasmine")); repo.edit(l.getValue(2).copy(name = "The Fermentation Project, inoculated with Lactobacillus", process = "", processDetails = "Inoculated with Lactobacillus, 48 h")); repo.edit(l.getValue(3).copy(name = "The Fermentation Project", process = "", processDetails = "Mechanically demucilaged, no fermentation")) }
        see("Washed, co-fermented with jasmine, 14"); see("Inoculated with Lactobacillus, 48 h, 5"); see("Mechanically demucilaged, no fermentation"); c.picture("app/95-process-cards")
        nav.go(Page.One(1)); see("Split"); c.picture("app/95b-process"); tap("Details"); see("Process details"); see("Co-fermented with jasmine"); see("Washed"); c.picture("app/95c-process-details"); backKey(); nav.go(Page.Edit(1)); see("Process details"); c.picture("app/95d-process-edit")
        val field = c.onNode(hasSetTextAction() and hasText("Co-fermented with jasmine")); field.performScrollTo(); field.performTextReplacement("Anaerobic, 72 h"); until("changed") { lib.coffee(1)!!.coffee.processDetails == "Anaerobic, 72 h" }; nav.go(Page.One(4)); tap("Details"); see("Pulped natural"); c.onNodeWithText("Process details").assertDoesNotExist()
    }
    @Test fun `one that was there before under another name`() { open(); runBlocking { repo.edit(lib.coffee(3)!!.coffee.copy(roaster = "North Pier")) }; until("a roaster") { lib.coffee(3)!!.coffee.roaster.isNotEmpty() }
        reads({ mapOf("Name" to "Huila Lot 14", "Roaster" to "North Pier", "Region" to "Huila", "Process" to "Washed", "Harvest" to "Fall 2026") }) {
            c.runOnIdle { nav.go(Page.New(link = "https://kofio.example/huila")) }; until("opened") { opened == "https://kofio.example/huila" }; c.runOnIdle { shop(web("https://kofio.example/huila", "Huila Lot 14", "North Pier", "Region", "Huila", "Process", "Washed", "Harvest", "Fall 2026")) }; see("Huila Lot 14"); tap("Next")
            see("Is it this one?"); see("Colombia Huila"); c.picture("app/77-is-it-this-one"); tap("It's a different coffee"); see("Beans"); see("Huila Lot 14"); backKey(); if (eye != null) backKey(); nav.tab(Page.Coffees)
            c.runOnIdle { nav.go(Page.New(link = "https://kofio.example/huila")) }; until("opened again") { nav.page is Page.New }; c.runOnIdle { shop(web("https://kofio.example/huila", "Huila Lot 14", "North Pier", "Region", "Huila", "Process", "Washed", "Harvest", "Fall 2026")) }; see("Huila Lot 14"); tap("Next"); see("Is it this one?"); tap("Bought again"); see("Roast date"); see("Colombia Huila"); c.onNodeWithText("Beans").assertDoesNotExist(); c.picture("app/78-again")
            backKey(); see("Is it this one?"); tap("Bought again"); tap("No date on the bag"); tap("Bag weight"); tap("250 g"); tap("Save"); tap("No tag"); until("added") { lib.coffee(3)!!.count == 2 }; lib.coffee(3)!!.run { assertEquals("Colombia Huila", coffee.name); assertEquals("only what was missing", "Huila", coffee.region); purchases.first().run { assertEquals("Fall 2026", harvest) } }; assertEquals(5, lib.coffees.size)
        }
    }
    @Test fun `the look is this phone's own`() {
        open(Page.Settings); val before = runBlocking { db.copy() }; c.onNodeWithText("Look").performScrollTo(); tap("Look"); c.picture("app/90-looks")
        val other = coffee.app.ui.Look.entries.first { it != testLook }; c.onNodeWithText(other.title).performScrollTo().performClick(); until("the other look") { k.looks.name.value == other.name }; c.picture("app/91-other-look"); see("Gear")
        // nothing that's shared with the server or another phone knows about it
        assertEquals(before, runBlocking { db.copy() }); c.onAllNodesWithText(testLook.title).onFirst().performScrollTo().performClick(); until("back") { k.looks.name.value == testLook.name }
    }
    @Test fun `two entries become one`() {
        open(Page.One(3)); val n = lib.coffee(3)!!.brews.size + lib.coffee(2)!!.brews.size; tap("Edit"); tap("Merge"); see("Same as"); c.picture("app/79-same-as"); touch("Ethiopia Guji"); see("Which one stays?"); c.picture("app/80-which-stays"); backKey(); see("Same as"); touch("Ethiopia Guji"); touch("Ethiopia Guji"); see("1 purchase and"); tap("Make them one")
        until("one") { lib.coffee(3) == null && nav.page == Page.One(2) }; lib.coffee(2)!!.run { assertEquals(n, brews.size); assertEquals(2, purchases.size); assertEquals("Natural, anaerobic", coffee.processed) }; backKey(); assertEquals(Page.Coffees, nav.page)
    }
    @Longer @Test fun `the coffee brewed last is large and brews with one tap`() {
        open(); see("Kenya"); assertEquals(1L, lib.latest!!.coffee.id); c.onAllNodesWithText("Brew").assertCountEquals(1); c.onNodeWithText("Freezer").assertDoesNotExist(); see("Only in the freezer")
        tap("Brew"); see("Weigh beans"); assertEquals(Page.Flow, nav.page); assertEquals(1L, holder.brew.value!!.coffeeId)
        // while that brew runs, its button leads back to it
        nav.tab(Page.Coffees); see("Only in the freezer"); c.onAllNodesWithText("Brew").onFirst().performClick(); c.waitForIdle(); assertEquals(1L, holder.brew.value!!.coffeeId); assertEquals(Page.Flow, nav.page)
    }
    /** Pictures on the way from one page to the next. */
    /** A brew of the coffee with one bag, just made and not rated. */
    private fun made(): BrewRow = runBlocking { val bag = lib.coffee(2)!!.large!!; repo.save(Brew(2, "x", bag.id, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 16, 60, 93, step = Step.Done, parts = listOf(Part(bag.id, 155)), weighed = 155, dose = 150, mixed = Mixed(2350, 62),
        track = Track(phase = Phase.Ended, t0 = 1, starts = listOf(0.0, 35.0), stops = listOf(9.0, 45.0), totals = listOf(46.0, 90.0), ended = Ended(120.0, 900, false)))) }.also { r -> until("saved") { lib.brews.any { it.id == r.id } } }
    private fun number(s: String) { c.onNodeWithContentDescription(s).performScrollTo().assertIsDisplayed() }

    @Test fun `correcting a brew that isn't rated`() {
        open(Page.Brews); val id = made().id
        fun b() = lib.brews.first { it.id == id }
        c.runOnUiThread { nav.go(Page.Brew(id)) }; see("Edit"); c.picture("app/15a-unrated"); tap("Edit"); c.onNodeWithText("Delete brew").performScrollTo(); c.picture("app/15b-edit-end")
        number("Grind 5.1"); press("Grind up"); until("5.2") { b().grind == 17 }; tap("Fellow Ode Gen 2"); see("Timemore C3 ESP"); c.picture("app/15c-grinder"); tap("Timemore C3 ESP"); until("the other grinder") { b().grinder == Grinder.C3Esp }; assertEquals(lib.start(2, Brewer.V60, Grinder.C3Esp)!!.grind, b().grind)
        press("Grind down"); until("finer") { b().grind == lib.start(2, Brewer.V60, Grinder.C3Esp)!!.grind }; tap("Timemore C3 ESP"); tap("Fellow Ode Gen 2"); until("as it was") { b().grinder == Grinder.Ode2 && b().grind == 17 }
        tap("Hario V60 02"); backKey(); see("Delete brew"); assertEquals(Brewer.V60, b().brewer)
        press("TWW up"); until("63 %") { b().mixed == 63 && lib.settings.lastMix == 63 }; press("Add Water temperature"); until("the target") { b().kettle == 93 }; press("Water temperature down"); until("92") { b().kettle == 92 }
        // held down it goes on
        c.onNodeWithContentDescription("Water temperature down").performTouchInput { down(center) }; c.mainClock.advanceTimeBy(1200); c.onNodeWithContentDescription("Water temperature down").performTouchInput { up() }; until("a lot less") { b().kettle!! <= 86 }
        assertEquals(150, b().dose); assertNull(b().rating); backKey(); see("5.2"); assertEquals(Page.Brew(id), nav.page)
        // rating it: one Back and it's done
        tap("Great"); until("rated") { b().rating == Rating.Great }; see("Delete brew"); backKey(); assertEquals(Page.Brews, nav.page)
    }

    /** The words on a brew. */
    private fun on(brew: Long) = lib.brews.first { it.id == brew }.words.map { id -> lib.words.first { it.id == id }.name }
    @Test fun `the last battery level is remembered`() {
        open(Page.Settings); see("Gear"); c.onAllNodesWithText("Off, 80%").assertCountEquals(0); tap("Scale"); tap("Connect"); see("Battery 80%"); see("Connected"); assertEquals(80, scale.battery.value!!.percent)
        tap("Disconnect"); see("Battery 80% today"); c.picture("app/17d-battery"); tap("Scale"); see("Off, 80%"); c.picture("app/17e-battery-off")
        // the next start of the app
        val kept = coffee.app.ble.Charges(RuntimeEnvironment.getApplication().getSharedPreferences("test", 0)); assertEquals(null, kept.last("scale")); kept.keep("scale", scale.battery.value!!); assertEquals(scale.battery.value, Scale(FakeDot(scope, now), scope, now, kept.last("scale")).battery.value); assertEquals(null, kept.last("thermometer"))
    }
    @Test fun `the list of taste words`() {
        open(Page.Settings); tap("Taste words"); assertEquals(Page.Words, nav.page)
        fun type(field: String, s: String) { c.onNodeWithContentDescription(field).performScrollTo().performTextReplacement(s) }
        fun words() = lib.words.filter { !it.archived }.map { it.name }
        fun hint(w: String) = lib.words.first { it.name == w }.hint
        fun away() = lib.words.filter { it.archived }.map { it.name }
        tap("Dry"); type("Subtitle", "like black tea"); until("the subtitle") { hint("Dry") == "like black tea" }; c.picture("app/19b-word-open"); tap("Dry"); c.onAllNodesWithContentDescription("Subtitle").assertCountEquals(0)
        tap("Weak"); type("Word", "Thin"); until("renamed in its place") { words() == listOf("Sour", "Bitter", "Dry", "Thin", "Strong", "Flat") && hint("Thin") == "watery" }
        // a name that's taken or empty isn't used
        type("Word", "sour"); see("already there"); type("Word", "sweet"); see("in the archive"); type("Word", ""); assertEquals("Thin", words()[3]); tap("Strong"); see("Thin")
        tap("Archive"); until("one less") { words() == listOf("Sour", "Bitter", "Dry", "Thin", "Flat") && away() == listOf("Strong", "Sweet", "Juicy", "Floral") }
        tap("New word"); c.onAllNodesWithText("Archive").assertCountEquals(1); type("Word", "Blackcurrant jam and more than fits"); type("Subtitle", "dark"); until("a new one") { words().last() == "Blackcurrant jam and mor" && hint("Blackcurrant jam and mor") == "dark" }; c.picture("app/19c-word-new")
        tap("New word"); tap("Sour"); c.waitForIdle(); assertEquals(6, words().size); tap("Sour"); c.onAllNodesWithText("New word").assertCountEquals(1)
        c.onNodeWithContentDescription("Move Sour").performScrollTo().performTouchInput { down(center); repeat(12) { moveBy(androidx.compose.ui.geometry.Offset(0f, height * .2f)) }; up() }; until("moved down two") { words().take(4) == listOf("Bitter", "Dry", "Sour", "Thin") }
        c.onNodeWithContentDescription("Bring back Strong").performScrollTo(); c.picture("app/19e-word-archive"); press("Bring back Strong"); until("back at the end") { words().last() == "Strong" && "Strong" !in away() }
        backKey(); assertEquals(Page.Settings, nav.page); c.runOnUiThread { nav.go(Page.Brew(5, true)) }; see("like black tea"); see("dark"); c.picture("app/19d-on-a-brew")
    }
    @Test fun `a new name is on the brews that have the word, and an archived one stays on them`() {
        open(Page.Words); val n = lib.brews.count { "Sour" in on(it.id) }; assertTrue(n > 3)
        tap("Sour"); c.onNodeWithContentDescription("Word").performTextReplacement("Acidic"); until("renamed") { lib.words.any { it.name == "Acidic" } }; assertEquals(n, lib.brews.count { "Acidic" in on(it.id) })
        tap("Archive"); until("archived") { lib.words.first { it.name == "Acidic" }.archived }; c.runOnUiThread { nav.go(Page.Brew(2)) }; see("Acidic")
        // tapped off by mistake it can be tapped on again
        tap("Edit"); tap("Acidic"); until("off") { on(2).isEmpty() }; tap("Acidic"); until("on") { on(2) == listOf("Acidic") }
        // it isn't offered on others, but typing it brings it back
        c.runOnUiThread { nav.go(Page.Brew(1, true)) }; see("Bitter"); c.onAllNodesWithText("Acidic").assertCountEquals(0); c.onNodeWithContentDescription("Your own word").performScrollTo().performTextInput("acidic"); press("Add"); until("back") { "Acidic" in on(1) && !lib.words.first { it.name == "Acidic" }.archived }
        assertEquals(1, lib.words.count { it.name.equals("acidic", true) })
    }

    /** Others in the household: the sample's brews are shared out among them, and some had another one's too. The phone is Ola's. */
    private fun house(vararg others: String) = runBlocking { val r = db.rows(); repo.belongsTo("Ola"); others.forEachIndexed { i, n -> r.set(Person(i + 2L, n)) }; val w = lib.words
        lib.all.forEachIndexed { i, b -> if (i % 3 != 0) r.set(b.copy(by = 2L + i % others.size, note = if (i == 1) "Best one this week." else b.note)) }
        val l = r.brews().first(); val hers = l.first { it.by != 1L }; val own = l.first { it.by == 1L }; if (others.size > 1) r.set(Review(hers.id, others.indices.map { it + 2L }.first { it != hers.by }, Rating.OK, listOf(w[3].id))); r.set(Review(own.id, 2, Rating.OK, listOf(w[0].id, w[1].id), "A bit thin for me."))
        repo.library.first { x -> x.others.size == others.size && x.all.toSet() == l.toSet() && x.opinions(own.id, 1).isNotEmpty() }; hers to own }
    @Test fun `with two people, looking at a brew and joining it`() { open(Page.Brews); val (_, own) = house("Maja"); val mine = lib.brews.size; val hers = lib.seenBy(2).brews.first { it.by == 2L && it.rating != null }
        see("December"); c.picture("app/80-brews"); press("Filter"); see("Maja’s brews"); c.picture("app/80b-filter"); touch("Maja’s brews"); assertEquals(Page.Theirs(2), nav.page); see("Maja"); c.picture("app/81-theirs"); c.onAllNodesWithText("zł", substring = true).assertCountEquals(0)
        press("Only Bad"); c.waitForIdle(); press("Only Bad"); press("Filter"); see("Country"); c.onAllNodesWithText("Maja’s brews").assertCountEquals(0); backKey(); assertEquals(Page.Theirs(2), nav.page)
        c.runOnUiThread { nav.go(Page.Brew(hers.id, of = 2)) }; see("Join"); c.picture("app/82-theirs-brew"); c.onAllNodesWithText("Edit").assertCountEquals(0); tap("Join"); see("by Maja"); c.onNodeWithText("Done").assertIsNotEnabled(); c.picture("app/83-join")
        backKey(); assertEquals("Back joins nothing", mine, lib.brews.size); tap("Join"); tap("Bad"); tap("Sour"); c.onNodeWithContentDescription("Your own word").performTextInput("Soapy"); press("Add"); until("the word is there") { c.onAllNodes(hasText("Soapy") and isSelected()).fetchSemanticsNodes().isNotEmpty() }; tap("Done"); assertEquals(Page.Brews, nav.page)
        until("joined") { lib.brews.size == mine + 1 }; lib.brews.first { it.id == hers.id }.let { assertEquals(Rating.Bad, it.rating); assertEquals(2, it.words.size) }; assertEquals("Maja's stays", hers.rating, lib.all.first { it.id == hers.id }.rating); c.picture("app/84-joined-list")
        c.runOnUiThread { nav.go(Page.Brew(hers.id, of = 2)) }; see("Joined"); see("You"); c.onNodeWithText("Joined").assertIsNotEnabled(); c.picture("app/85-theirs-joined"); backKey()
        c.runOnUiThread { nav.go(Page.Brew(hers.id)) }; see("by Maja"); c.picture("app/86-joined"); tap("Edit"); see("Remove from my brews"); c.onAllNodesWithText("Delete brew").assertCountEquals(0); c.onAllNodesWithText("Water temperature").assertCountEquals(0); c.picture("app/87-joined-edit")
        tap("Great"); until("rated") { lib.brews.first { it.id == hers.id }.rating == Rating.Great }; tap("Remove from my brews"); see("Maja keeps it."); c.picture("app/88-remove"); tap("Remove"); until("it's off the list") { lib.brews.size == mine }; assertEquals(Page.Brews, nav.page); assertTrue(lib.all.any { it.id == hers.id })
        val open = lib.seenBy(2).brews.first { it.rating == null }; c.runOnUiThread { nav.go(Page.Brew(open.id, of = 2)) }; see("Join"); c.onAllNodesWithText("Great").assertCountEquals(0); c.picture("app/88b-not-rated"); backKey()
        // an own one that Maja had too, on both lists
        c.runOnUiThread { nav.go(Page.Brew(own.id)) }; see("A bit thin for me."); see("Edit"); c.picture("app/89-own"); backKey(); c.runOnUiThread { nav.go(Page.Brew(own.id, of = 2)) }; see("by you"); c.onAllNodesWithText("Join").assertCountEquals(0); c.onAllNodesWithText("Edit").assertCountEquals(0); c.picture("app/90-own-on-theirs")
    }
    @Test fun `a month costs what everyone drank, or only I`() { open(Page.Brews); house("Maja"); fun cost() = c.onAllNodes(hasContentDescription("Coffee for", substring = true)).onFirst().fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first().filter { it.isDigit() }.toInt()
        see("December"); val all = cost(); nav.tab(Page.Settings); touch("Month’s cost for everyone"); until("only mine") { !lib.settings.everyone }; c.picture("app/91-settings"); nav.tab(Page.Brews); see("December"); assertTrue("${cost()} < $all", cost() < all) }
    private fun many(to: String) { open(Page.Brews); house("Maja", "Aleksandra", "Bartłomiej-Jan K", "Jan"); see("December"); press("Filter"); see("Other people’s brews"); c.picture("$to/91b-filter"); touch("Other people’s brews"); see("Others"); see("Jan"); c.picture("$to/92-others"); touch("Bartłomiej"); c.picture("$to/93-long"); val b = lib.seenBy(4).brews.first { it.by == 4L && it.rating != null }
        runBlocking { repo.join(b.id, Rating.Great, listOf(1, 2, 3), "Mine now, with a note that takes more than one line on a phone.") }; until("joined") { lib.brews.any { it.id == b.id } }; c.runOnUiThread { nav.go(Page.Brew(b.id)) }; see("by Bartłomiej"); c.picture("$to/94-long-brew"); c.runOnUiThread { nav.go(Page.Whose) }; see("Someone new"); c.picture("$to/95-whose") }
    @Test fun `with five people`() = many("app")
    @Test @Config(qualifiers = "w360dp-h616dp-xhdpi", fontScale = 1.3f) fun `with five people, small phone and large text`() = many("small")
    @Test fun `the server asks for its secret`() { val nas = Nas(File(dir.root, "nas")); try { open(Page.Settings); runBlocking { repo.belongsTo("Ola") }; until("Ola is known") { lib.name(lib.who) == "Ola" }; tap("Server"); until("a field for the address") { c.onAllNodesWithContentDescription("nas or 192.168.1.20").fetchSemanticsNodes().size == 1 }; c.onNodeWithContentDescription("nas or 192.168.1.20").performTextInput(nas.address); press("Add")
        see("Asks for its secret"); c.picture("app/63-secret"); val f = c.onNodeWithContentDescription("Secret"); f.performTextInput("wrong-horse-battery"); press("Add"); see("not its secret"); c.picture("app/64-wrong-secret"); f.performTextReplacement(Nas.SECRET); press("Add"); see("Saved"); assertEquals(5, nas.about().coffees)
    } finally { nas.close(); server.disconnect() } }
    @Test fun `whose phone it is`() { val nas = Nas(File(dir.root, "nas")); try { open(Page.Settings); server.connect(nas); see("Whose phone is this?"); c.picture("app/96-first"); c.onNodeWithContentDescription("Name").performTextInput("Ola"); press("Add")
        until("it's Ola's") { lib.name(lib.who) == "Ola" }; assertEquals("and so is what was there", 1, lib.people.size); until("the question is gone") { c.onAllNodesWithText("Whose phone is this?").fetchSemanticsNodes().isEmpty() }; touch("This phone"); see("Correct the name"); c.onAllNodesWithContentDescription("Name").onLast().performTextReplacement("Olka"); until("corrected") { lib.name(lib.who) == "Olka" }
    } finally { nas.close(); server.disconnect() } }
    @Test fun `deleting a brew`() {
        open(Page.Brews); val id = made().id; val left = lib.coffee(2)!!.large!!.leftTenths; val n = lib.brews.size; c.runOnUiThread { nav.go(Page.Brew(id)) }; tap("Edit"); tap("Delete brew"); see("Put beans back"); see("+15.5 g"); c.picture("app/15d-delete")
        tap("Cancel"); c.onAllNodesWithText("Beans used").assertCountEquals(0); tap("Delete brew"); backKey(); c.onAllNodesWithText("Beans used").assertCountEquals(0); assertEquals(Page.Brew(id), nav.page); tap("Delete brew"); c.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(center.x, 150f)) }; c.waitForIdle(); c.onAllNodesWithText("Beans used").assertCountEquals(0); assertEquals(n, lib.brews.size)
        tap("Delete brew"); tap("Put beans back"); assertEquals(Page.Brews, nav.page); until("gone") { lib.brews.size == n - 1 }; until("the beans are back") { lib.coffee(2)!!.large!!.leftTenths == left + 155 }; see("December")
        // one the bags know nothing of has nothing to give back
        c.runOnUiThread { nav.go(Page.Brew(5)) }; tap("Edit"); tap("Delete brew"); see("Cancel"); c.onAllNodesWithText("Beans used").assertCountEquals(0); tap("Delete"); until("gone too") { lib.brews.none { it.id == 5L } }
    }

    @Longer @Test fun `from tab to tab is over in a fifth of a second`() {
        open(); fun at(t: String) = c.onNodeWithText(t).fetchSemanticsNode().positionInRoot.x
        fun quick(p: Page, old: String, new: String) { see(old); c.mainClock.autoAdvance = false; c.runOnUiThread { nav.tab(p) }; repeat(14) { c.mainClock.advanceTimeByFrame(); c.waitForIdle() }
            c.onAllNodesWithText(old).fetchSemanticsNodes().forEach { assertTrue(it.boundsInRoot.isEmpty) }; val x = at(new); c.mainClock.autoAdvance = true; c.waitForIdle(); assertEquals(at(new), x, .5f) }
        quick(Page.Settings, "Only in the freezer", "Gear"); quick(Page.Brews, "Gear", "December"); quick(Page.Coffees, "December", "Only in the freezer")
    }

    private fun way(name: String, start: () -> Unit) {
        c.waitForIdle(); c.mainClock.autoAdvance = false; start(); var at = 0L
        listOf(32L, 80L, 144L, 208L, 288L).forEach { t -> c.mainClock.advanceTimeBy(t - at); at = t; val f = File("$pictureFolder/way/$name-$t.png"); f.parentFile!!.mkdirs(); f.outputStream().use { c.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        c.mainClock.autoAdvance = true; c.waitForIdle()
    }
    @Longer @Test fun `a card grows into its page and back`() {
        open(); see("Coffees"); val bean = lib.open.first { it.coffee.id != 1L }.coffee
        way("large-open") { c.runOnUiThread { nav.go(Page.One(1)) } }; see("Split"); c.onAllNodesWithText("Only in the freezer").assertCountEquals(0); c.onAllNodesWithText("Brew").assertCountEquals(1)
        way("large-back") { c.runOnUiThread { nav.back() } }; see("Only in the freezer"); c.onAllNodesWithText("Split").assertCountEquals(0)
        way("small-open") { c.runOnUiThread { nav.go(Page.One(bean.id)) } }; c.onAllNodesWithText(bean.name).assertCountEquals(1)
        way("small-back") { c.runOnUiThread { nav.back() } }; see("Only in the freezer"); c.onAllNodesWithText(bean.name).assertCountEquals(1)
        c.runOnUiThread { nav.go(Page.Archive) }; see("Archive"); way("archive-open") { c.runOnUiThread { nav.go(Page.One(5)) } }; see("finished")
        // back again before it has arrived
        c.mainClock.autoAdvance = false; c.runOnUiThread { nav.back() }; c.mainClock.advanceTimeBy(100); c.runOnUiThread { nav.go(Page.One(5)) }; c.mainClock.advanceTimeBy(60); c.runOnUiThread { nav.back() }; c.mainClock.autoAdvance = true; c.waitForIdle(); c.onAllNodesWithText("Archive").assertCountEquals(1)
    }
    /** How much of a colour, or of its dimmed version behind a popup, is seen in every single frame of a change, in the upper part of the page. */
    private fun card(g: TasteGroup) = testLook.colors.tastes.getValue(g).toArgb() and 0xFFFFFF
    private fun seen(full: Int, start: () -> Unit): List<Pair<Int, Int>> { val dimmer = testLook.colors.dimmer.toArgb(); val a = (dimmer ushr 24) / 255f
        fun dimmed(s: Int) = ((full shr s and 255) * (1 - a) + ((dimmer shr s) and 255) * a).toInt()
        c.waitForIdle(); c.mainClock.autoAdvance = false; start()
        val l = List(34) { c.mainClock.advanceTimeByFrame(); c.waitForIdle(); val p = c.onRoot().captureToImage().asAndroidBitmap(); var bright = 0; var dim = 0
            for (y in 0 until p.height / 2 step 6) for (x in 0 until p.width step 6) { val q = p.getPixel(x, y) and 0xFFFFFF; if (q == full) bright++ else if (listOf(16, 8, 0).all { s -> kotlin.math.abs((q shr s and 255) - dimmed(s)) <= 3 } && q != 0) dim++ }; bright to dim }
        c.mainClock.autoAdvance = true; c.waitForIdle(); return l }
    @Test fun `the page below never shines through one that grows over it`() {
        fun ok(name: String, l: List<Pair<Int, Int>>) { val b = l.map { it.first }; assertTrue("$name $l", b.first() + l.first().second > 100 && b.last() == 0 && b.dropWhile { it == 0 }.zipWithNext().all { (x, y) -> y <= x + 2 } && (l.first().second == 0 || b.all { it < 50 })) }
        open(); see("Coffees"); c.runOnUiThread { nav.go(Page.One(2)) }; see("Split"); ok("split", seen(card(TasteGroup.Floral)) { c.onNodeWithText("Split").performClick() }); backKey(); see("Details")
        ok("brew", seen(card(TasteGroup.Floral)) { c.onNodeWithText("Brew").performClick() }); see("Weigh beans"); holder.leave(); c.runOnUiThread { nav.tab(Page.Coffees); nav.go(Page.One(1)) }; see("Split"); tap("Split")
        // it's still open once it has been drawn
        repeat(3) { c.onRoot().captureToImage(); c.mainClock.advanceTimeBy(200); c.waitForIdle() }; c.onNodeWithContentDescription("Split the bag with 148 g").assertIsDisplayed()
        ok("one of two bags", seen(card(TasteGroup.Berry)) { c.onNodeWithContentDescription("Split the bag with 148 g").performClick() }); assertEquals(Page.Split, nav.page)
    }
    /** Every frame of a change as a picture, only on demand: FRAMES=1. */
    private fun frames(name: String, start: () -> Unit) { c.waitForIdle(); c.mainClock.autoAdvance = false; start()
        for (i in 0 until 26) { c.mainClock.advanceTimeByFrame(); c.waitForIdle(); val f = File("$pictureFolder/frames/$name-%02d.png".format(i)); f.parentFile!!.mkdirs(); f.outputStream().use { c.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        c.mainClock.autoAdvance = true; c.waitForIdle() }
    @Test fun `card frames`() {
        org.junit.Assume.assumeTrue(System.getenv("FRAMES") != null); open(); see("Coffees")
        listOf("small" to 2L, "large" to 1L, "cold" to 4L).forEach { (n, id) -> frames("$n-in") { c.runOnUiThread { nav.go(Page.One(id)) } }; frames("$n-out") { c.runOnUiThread { nav.back() } } }
        c.runOnUiThread { nav.go(Page.Archive) }; see("finished"); val id = lib.archive.first().coffee.id; frames("old-in") { c.runOnUiThread { nav.go(Page.One(id)) } }; frames("old-out") { c.runOnUiThread { nav.back() } }
        c.runOnUiThread { nav.tab(Page.Coffees) }; see("Coffees"); frames("brew") { c.onAllNodesWithText("Brew").onFirst().performClick() }; holder.leave(); c.waitForIdle(); c.runOnUiThread { nav.tab(Page.Coffees); nav.go(Page.One(2)) }; see("Split"); frames("split") { c.onNodeWithText("Split").performClick() }
    }
    @Test fun `brew frames`() {
        org.junit.Assume.assumeTrue(System.getenv("FRAMES") != null); open(); see("Coffees"); val l = lib.coffee(2)!!.brews; val k = lib.coffee(1)!!.brews
        c.runOnUiThread { nav.go(Page.One(2)) }; see("Split"); frames("b1-in") { c.runOnUiThread { nav.go(Page.Brew(l.first().id)) } }; frames("b1-out") { c.runOnUiThread { nav.back() } }
        c.runOnUiThread { nav.tab(Page.Coffees); nav.go(Page.One(1)) }; see("Split"); frames("b2-in") { c.runOnUiThread { nav.go(Page.Brew(k.last().id)) } }; frames("b2-out") { c.runOnUiThread { nav.back() } }
        c.runOnUiThread { nav.tab(Page.Brews) }; see("December"); frames("b3-in") { c.runOnUiThread { nav.go(Page.Brew(k.first().id)) } }; frames("b3-out") { c.runOnUiThread { nav.back() } }
    }
    @Test fun `a brew closes without any gray, and nothing on it jumps`() {
        open(); see("Coffees"); c.runOnUiThread { nav.go(Page.One(2)) }; see("Split")
        /** What isn't the page's own colour at the edge, give or take what fading rounds off, where nothing is ever written, and where the coffee's name ends on the brew's page. */
        fun edge() = c.onRoot().captureToImage().asAndroidBitmap().let { p -> (0 until p.height).count { y -> val q = p.getPixel(12, y); val back = testLook.colors.black.toArgb(); listOf(16, 8, 0).any { kotlin.math.abs((q shr it and 255) - (back shr it and 255)) > if (back and 0xFFFFFF == 0) 0 else 2 } } }
        fun way(start: () -> Unit) { c.waitForIdle(); c.mainClock.autoAdvance = false; c.runOnUiThread { start() }; val l = List(26) { c.mainClock.advanceTimeByFrame(); c.waitForIdle(); edge() }; c.mainClock.autoAdvance = true; c.waitForIdle(); assertTrue("$l", l.all { it == 0 }) }
        val id = lib.coffee(2)!!.brews.first().id; way { nav.go(Page.Brew(id)) }; see("beans"); c.onAllNodesWithContentDescription("Coffee").assertCountEquals(0)
        fun top() = c.onAllNodesWithText("beans").onFirst().fetchSemanticsNode().size.height to c.onAllNodesWithText("Timemore C3 ESP").onFirst().fetchSemanticsNode().positionInRoot.y
        val before = top(); c.mainClock.autoAdvance = false; c.runOnUiThread { nav.back() }; c.mainClock.advanceTimeByFrame(); c.waitForIdle(); c.mainClock.advanceTimeByFrame(); c.waitForIdle(); val after = top(); c.mainClock.autoAdvance = true; c.waitForIdle()
        assertTrue("$before $after", kotlin.math.abs(before.second - after.second) < 10)
        way { nav.go(Page.Brew(id)) }; way { nav.back() }
    }
    @Test fun `the weight and the name are there all the way`() {
        open(); see("Coffees"); val red = card(TasteGroup.Floral)
        /** Bright pixels in the top and in the bottom left part of the red card. */
        fun look(): Pair<Int, Int> { val p = c.onRoot().captureToImage().asAndroidBitmap(); val x0 = 56
            fun at(x: Int, y: Int) = p.getPixel(x, y) and 0xFFFFFF
            val ys = (0 until p.height).filter { at(x0, it) == red }; if (ys.isEmpty()) return 0 to 0; val a = ys.first(); val h = ys.last() - a
            fun bright(from: Int, to: Int) = (from until to).sumOf { y -> (x0 until 260).count { x -> val q = at(x, y); if (testLook.colors.light) q shr 16 < 150 else listOf(16, 8, 0).all { s -> (q shr s and 255) > 215 } } }
            return bright(a, a + h * 3 / 10) to bright(a + h * 7 / 10, a + h) }
        fun way(name: String, start: () -> Unit) { c.waitForIdle(); val before = look(); c.mainClock.autoAdvance = false; c.runOnUiThread { start() }; val l = List(26) { c.mainClock.advanceTimeByFrame(); c.waitForIdle(); look() }; c.mainClock.autoAdvance = true; c.waitForIdle(); val after = look()
            assertTrue("$name name $before $l $after", l.all { it.first > minOf(before.first, after.first) / 2 }); assertTrue("$name weight $before $l $after", before.second > 100 && l.all { it.second > minOf(before.second, after.second) / 2 }) }
        way("open") { nav.go(Page.One(2)) }; way("back") { nav.back() }
    }
    /** What's see-through on the large card would get brighter if it was there twice. */
    @Test fun `nothing on the large card blinks on the way to its page`() {
        open(); see("Coffees")
        /** Nearly white pixels between the top of the card and its button: the name, the taste, and how it was made. */
        fun white() = c.onRoot().captureToImage().asAndroidBitmap().let { p -> (150 until 510).sumOf { y -> (56 until 700).count { x -> val q = p.getPixel(x, y); listOf(16, 8, 0).all { s -> (q shr s and 255) > 228 } } } }
        fun way(name: String, start: () -> Unit) { c.waitForIdle(); val before = white(); c.mainClock.autoAdvance = false; c.runOnUiThread { start() }; val l = List(26) { c.mainClock.advanceTimeByFrame(); c.waitForIdle(); white() }; c.mainClock.autoAdvance = true; c.waitForIdle(); val after = white()
            assertTrue("$name $before $l $after", before > 1000 && l.all { it < maxOf(before, after) * 1.02 && it > minOf(before, after) * .9 }) }
        way("open") { nav.go(Page.One(1)) }; way("back") { nav.back() }
    }
    @Longer @Test fun `other pages move too, and back is the same spot`() {
        open(); see("Coffees"); c.onNode(hasScrollToIndexAction()).performScrollToIndex(4); c.waitForIdle(); val y = { c.onNodeWithText("Finished").fetchSemanticsNode().boundsInRoot.top }; val was = y()
        c.runOnUiThread { nav.go(Page.One(4)) }; see("Take it out"); backKey(); see("Finished"); assertEquals(was, y())
        c.runOnUiThread { nav.go(Page.One(1)) }; see("Split"); tap("Split"); c.picture("app/06b-popup"); way("popup") { c.onNodeWithContentDescription("Split the bag with 148 g").performClick() }; backKey(); see("Split"); way("edit-open") { c.runOnUiThread { nav.go(Page.Edit(1)) } }; way("edit-back") { c.runOnUiThread { nav.back() } }; way("details") { c.onNodeWithText("Details").performClick() }; see("Gititu factory"); way("details-back") { c.runOnUiThread { nav.back() } }; see("Split")
        way("brew") { c.onNodeWithText("Brew").performClick() }; see("Weigh beans"); way("brew-back") { holder.leave(); c.runOnUiThread { nav.back() } }; see("Split"); c.onAllNodesWithText("Weigh beans").assertCountEquals(0)
        way("row-open") { c.onAllNodesWithText("Great", substring = true).onFirst().performScrollTo().performClick() }; assertTrue(nav.page is Page.Brew); way("row-back") { c.runOnUiThread { nav.back() } }; see("Split")
        c.runOnUiThread { nav.tab(Page.Settings) }; tap("Pour profiles"); way("profile") { c.onNodeWithText("3x 6x 15x").performClick() }; see("Pour 1"); way("profile-back") { c.runOnUiThread { nav.back() } }; c.onNodeWithText("New profile").assertExists()
        c.runOnUiThread { nav.tab(Page.Coffees) }; c.waitForIdle(); way("new") { c.onNodeWithContentDescription("New").performClick() }; see("Roast date"); backKey(); c.onNode(hasScrollToIndexAction()).performScrollToIndex(4); way("archive") { c.runOnUiThread { nav.go(Page.Archive) } }; way("archive-back") { c.runOnUiThread { nav.back() } }
        way("tab") { c.runOnUiThread { nav.tab(Page.Brews) } }; see("December")
    }
    @Longer @Test fun `without animations everything is there at once`() {
        open(Page.Settings); see("Gear"); assertTrue(lib.settings.motion); c.onNodeWithText("Animations").performScrollTo(); c.picture("app/17b-animations"); val y = { c.onNodeWithText("Animations").fetchSemanticsNode().boundsInRoot.top }; val was = y(); tap("Animations"); until("off") { !lib.settings.motion }; c.waitForIdle(); assertEquals(was, y()); c.picture("app/17c-animations-off")
        c.mainClock.autoAdvance = false; fun soon(f: () -> Unit) { c.runOnUiThread(f); repeat(4) { c.mainClock.advanceTimeByFrame(); c.waitForIdle() } }
        soon { nav.tab(Page.Coffees) }; c.onAllNodesWithText("Gear").assertCountEquals(0); c.onNodeWithText("Only in the freezer").assertExists(); soon { nav.go(Page.One(1)) }; c.onAllNodesWithText("Only in the freezer").assertCountEquals(0); c.onNodeWithText("Split").assertIsDisplayed(); c.onAllNodesWithText("Settings").assertCountEquals(0)
        c.onNodeWithText("Details").performClick(); repeat(9) { c.mainClock.advanceTimeByFrame(); c.waitForIdle() }; c.onNodeWithText("Gititu factory").assertExists(); c.onAllNodesWithText("Split").assertCountEquals(0); soon { nav.back() }; c.onNodeWithText("Split").assertIsDisplayed(); c.onAllNodesWithText("Gititu factory").assertCountEquals(0); c.mainClock.autoAdvance = true
    }
    @Test fun `the coffee brewed last is only in the freezer`() {
        open(); runBlocking { listOf(1L, 2L).forEach { repo.empty(it) } }; until("only frozen") { lib.latest!!.let { it.coffee.id == 1L && it.large == null } }
        see("Take one out"); c.onAllNodesWithText("Brew").assertCountEquals(0); c.picture("app/02-latest-frozen"); val before = lib.coffee(1)!!.frozen.size
        tap("Take one out"); see("Take it out"); assertEquals(Page.One(1), nav.page); assertEquals(before, lib.coffee(1)!!.frozen.size)
    }
    @Test fun `everything that was bought is on one page`() {
        open(); val y = { c.onNodeWithContentDescription("New").fetchSemanticsNode().boundsInRoot }; val plus = y(); tap("Purchases"); assertEquals(listOf<Page>(Page.Coffees, Page.Purchases), nav.stack); assertEquals("the + stays where it is", plus, y())
        // 72 + 69 + 48 zł. The euros aren't converted yet, so they aren't in it
        see("189 zł"); see("2.3 kg in 6 bags"); see("252 zł/kg"); c.onNodeWithText("December").assertIsDisplayed(); see("No shop"); see("65 €"); c.picture("app/85-purchases")
        val f = { t: String -> c.onNodeWithText(t).fetchSemanticsNode().let { n -> val r = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(r); n.boundsInRoot.top to r[0] } }
        val (a, big) = f("189 zł"); val (b, small) = f("2.3 kg in 6 bags\n252 zł/kg"); assertEquals("they end on one line", a + big.lastBaseline, b + small.lastBaseline, 1.5f)
        c.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("No date")); c.picture("app/86-purchases-end"); c.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        touch("Ethiopia Guji"); see("Purchase date"); assertEquals(Page.Bought(2, 3), nav.page); c.picture("app/87-purchase-with-its-coffee"); tap("Ethiopia Guji Shakiso Natural Anaerobic"); see("Split"); assertEquals(Page.One(2), nav.page)
        backKey(); assertEquals(Page.Bought(2, 3), nav.page); backKey(); assertEquals(Page.Purchases, nav.page); backKey(); assertEquals(Page.Coffees, nav.page)
        // from its coffee there's no need for the way there
        nav.go(Page.Details(2)); nav.go(Page.Bought(2, 3)); see("Purchase date"); c.onNodeWithText("Ethiopia Guji Shakiso Natural Anaerobic").assertDoesNotExist()
    }
    @Test fun `a receipt with several coffees has a total`() {
        open(Page.Purchases); see("Kofio"); c.onNodeWithText("Total").assertDoesNotExist(); val both = java.time.LocalDate.of(2026, 12, 14)
        // on the same day in the same shop, but the euros aren't converted: a total would be too low
        runBlocking { repo.purchase(3) { it.on(both).copy(shop = "Kofio") } }; until("one receipt") { c.onAllNodesWithText("Kofio").fetchSemanticsNodes().size == 1 && lib.purchases.first { it.id == 3L }.shop == "Kofio" }; c.waitForIdle(); c.onNodeWithText("Total").assertDoesNotExist()
        runBlocking { repo.purchase(3) { it.copy(price = Price(8000, "PLN", both.toEpochDay())) } }; see("Total"); assertEquals("in the order and in the month", 2, c.onAllNodesWithText("152 zł").fetchSemanticsNodes().size); c.picture("app/89-two-on-one")
        touch("Kenya Kiambu"); see("Purchase date"); assertEquals(1L, (nav.page as Page.Bought).coffee)
    }
    @Test fun `what's bought from the purchases ends up there`() {
        nfc = null; open(Page.Purchases); press("New"); name().performTextInput("Peru Cajamarca"); tap("No date on the bag"); tap("Bag weight"); tap("250 g"); tap("Save")
        until("back") { nav.page == Page.Purchases }; assertEquals(listOf<Page>(Page.Coffees, Page.Purchases), nav.stack); see("Peru Cajamarca"); c.onNodeWithText("Peru Cajamarca").assertIsDisplayed(); see("26 Dec"); c.picture("app/88-just-bought")
        // the same with one that was there before
        press("New"); name().performTextInput("rwanda nyamasheke"); tap("No date on the bag"); tap("Bag weight"); tap("250 g"); tap("Save"); tap("Bought again"); if (nav.page != Page.Purchases) tap("Save")
        until("back again") { nav.page == Page.Purchases }; assertEquals(2, lib.coffee(5)!!.purchases.size); c.onAllNodesWithText("Rwanda Nyamasheke").onFirst().assertIsDisplayed()
        // deleting the only one leads back here too
        touch("Peru Cajamarca"); tap("Delete coffee"); tap("Delete"); until("gone") { lib.coffees.none { it.coffee.name == "Peru Cajamarca" } }; assertEquals(Page.Purchases, nav.page)
    }
    @Test fun `notes on a coffee`() {
        open(); nav.go(Page.Details(2)); see("Ethiopia Guji"); c.onNodeWithText("Notes").assertDoesNotExist(); tap("Edit"); see("Scan bag")
        val f = c.onNodeWithContentDescription("Notes"); f.performScrollTo(); f.performTextInput("Needs a coarser grind than it looks.\nBest after three weeks, before that it's sharp."); until("kept") { lib.coffee(2)!!.coffee.note.contains("three weeks") }; c.picture("app/90-notes-edit")
        tap("Done"); see("Needs a coarser grind"); c.onNodeWithText("Needs a coarser grind", substring = true).performScrollTo(); c.picture("app/91-notes")
        assertEquals("Needs a coarser grind than it looks.\nBest after three weeks, before that it's sharp.", lib.coffee(2)!!.coffee.note)
    }
    @Test fun `a first start with nothing in it`() { open(sample = false); see("No coffees"); c.picture("app/50-empty"); tap("Purchases"); see("No purchases"); c.picture("app/50b-no-purchases"); tap("Coffees"); tap("Brews"); see("No brews"); tap("Settings"); see("Gear"); tap("Coffees"); press("New"); see("Roast date") }

    private fun camera(name: String) {
        eye = { s -> look = s; FakeBag(LABEL) }; open(); press("New"); see("Type it in"); repeat(6) { c.runOnIdle { look(lines(LABEL), null) } }; see("14 Dec"); c.picture("$name-camera"); c.onNodeWithText("Next").assertIsDisplayed()
        c.onNodeWithContentDescription("Camera").performTouchInput { val l = lines(LABEL).first { it.text == "NORTH PIER" }; click(androidx.compose.ui.geometry.Offset(l.left + 20, (l.top + l.bottom) / 2)) }; see("Roaster"); c.picture("$name-tapped"); c.onNodeWithText("Cancel").assertIsDisplayed(); tap("Farm or station"); see("Next")
    }
    @Test @Config(qualifiers = "w360dp-h616dp-xhdpi") fun `the camera on a small phone`() = camera("app/small")
    @Test @Config(fontScale = 1.3f) fun `the camera with large text`() = camera("app/large")
    @Test @Config(qualifiers = "w360dp-h616dp-xhdpi") fun `a small phone`() {
        open(); see("Coffees"); c.picture("small/01-coffees"); tap("Purchases"); see("189 zł"); c.picture("small/01b-purchases"); touch("Ethiopia Guji"); see("Purchase date"); c.picture("small/01c-purchase"); nav.tab(Page.Coffees); nav.go(Page.One(1)); see("Split"); c.picture("small/02-coffee"); tap("Brew"); see("Weigh beans"); c.picture("small/03-start"); holder.leave(); nav.tab(Page.Brews); see("December"); c.picture("small/04-brews"); nav.go(Page.Bag(2)); see("13 days old"); c.picture("small/06a-bag"); nav.go(Page.Bag(3)); see("Take it out"); c.picture("small/06b-bag-frozen"); nav.go(Page.Brew(3)); see("Let it cool"); c.picture("small/05-brew"); tap("Edit"); tap("Delete brew"); see("Cancel"); c.picture("small/05b-delete"); val id = made().id; c.runOnUiThread { nav.go(Page.Brew(id)) }; tap("Edit"); tap("Delete brew"); see("Beans used"); c.picture("small/05c-delete"); nav.go(Page.Words); tap("Bitter"); c.picture("small/07-words"); nav.go(Page.Edit(3)); see("Scan bag"); c.picture("small/08-edit"); nav.go(Page.Edit(1)); see("Scan bag"); press("Bag with 148 g"); tap("Empty"); see("Is this bag empty?"); c.picture("small/08b-sure"); tap("Cancel"); backKey(); see("Scan bag"); tap("Delete coffee"); see("Delete this coffee?"); c.picture("small/08c-delete-coffee"); tap("Cancel"); nav.go(Page.Bought(1, 1)); tap("Delete purchase"); see("Delete this purchase?"); c.picture("small/08d-delete-purchase"); tap("Cancel"); nav.go(Page.Details(1)); see("Purchases"); c.picture("small/09-details"); nav.go(Page.Bought(1, 1)); see("Kofio"); c.picture("small/10-purchase"); nav.go(Page.New()); see("Roast date"); c.picture("small/11-new"); nav.go(Page.Merge(1)); see("Same as"); touch("Ethiopia Guji"); c.picture("small/12-merge"); nav.tab(Page.Coffees); nav.go(Page.One(2)); tap("Split"); c.picture("small/06-split")
    }
    @Test @Config(fontScale = 1.3f) fun `large text`() {
        open(); see("Coffees"); c.picture("large/01-coffees"); tap("Purchases"); see("189 zł"); c.picture("large/01b-purchases"); touch("Ethiopia Guji"); see("Purchase date"); c.picture("large/01c-purchase"); nav.tab(Page.Coffees); nav.go(Page.One(1)); see("Split"); c.picture("large/02-coffee"); nav.go(Page.New()); see("Roast date"); c.picture("large/03-new"); nav.go(Page.Bag(2)); see("13 days old"); c.picture("large/03e-bag"); nav.go(Page.Edit(1)); see("Bags"); c.onNodeWithText("Delete coffee").performScrollTo(); c.picture("large/03f-edit"); nav.go(Page.Details(1)); see("Purchases"); c.picture("large/03b-details"); c.onNodeWithText("Purchases").performScrollTo(); c.picture("large/03c-purchases"); nav.go(Page.Bought(1, 1)); see("Kofio"); c.picture("large/03d-purchase"); nav.tab(Page.Brews); see("December"); c.picture("large/04-brews"); nav.go(Page.Brew(3)); see("Let it cool"); c.picture("large/05-brew"); tap("Edit"); c.picture("large/06-edit"); val id = made().id; c.runOnUiThread { nav.go(Page.Brew(id)) }; tap("Edit"); tap("Delete brew"); see("Beans used"); c.picture("large/06b-delete"); tap("Cancel"); c.picture("large/06c-edit-end"); nav.go(Page.Edit(1)); see("Scan bag"); press("Bag with 148 g"); tap("Empty"); see("Is this bag empty?"); c.picture("large/08b-sure"); tap("Cancel"); backKey(); see("Scan bag"); tap("Delete coffee"); see("Delete this coffee?"); c.picture("large/08c-delete-coffee"); tap("Cancel"); nav.go(Page.Bought(1, 1)); tap("Delete purchase"); see("Delete this purchase?"); c.picture("large/08d-delete-purchase"); tap("Cancel"); nav.tab(Page.Settings); see("Gear"); c.picture("large/07-settings"); nav.go(Page.Words); tap("Bitter"); c.picture("large/09-words"); nav.go(Page.Pours(1)); see("Pour 1"); c.picture("large/08-profile")
    }
}

// a drawn bag in place of the camera's picture

private val LABEL = listOf(Triple(90f, 58f, "NORTH PIER"), Triple(250f, 74f, "Ethiopia"), Triple(330f, 74f, "Guji Shakiso"), Triple(460f, 32f, "Station: Shakiso Washing Station"), Triple(510f, 32f, "Process: Washed"), Triple(560f, 32f, "Variety: Heirloom"), Triple(610f, 32f, "1950 - 2100 masl"), Triple(680f, 34f, "Strawberry, jasmine, milk chocolate"), Triple(790f, 30f, "Roasted on 14.12.2026"), Triple(840f, 30f, "250 g"))
private val SHOP = listOf(Triple(60f, 26f, "Home / Filter coffee"), Triple(130f, 54f, "Kenya Gakuyuini"), Triple(230f, 28f, "Blackcurrant, rhubarb, brown sugar"), Triple(310f, 24f, "Region"), Triple(345f, 30f, "Kirinyaga"), Triple(410f, 24f, "Variety"), Triple(445f, 30f, "SL28, SL34"), Triple(510f, 24f, "Process"), Triple(545f, 30f, "Washed"), Triple(620f, 30f, "Roasted every Tuesday"))
private val BACK = listOf(Triple(120f, 30f, "Roasted 16.12.2026"), Triple(170f, 30f, "250 g"))
private fun paint(h: Float) = android.graphics.Paint().apply { textSize = h; color = 0xFF2A1D14.toInt(); isAntiAlias = true; typeface = android.graphics.Typeface.DEFAULT_BOLD }
private fun lines(b: List<Triple<Float, Float, String>>) = b.map { (y, h, t) -> Seen(t, 130f, y, 130f + paint(h).measureText(t), y + h) }
@Composable private fun FakeBag(b: List<Triple<Float, Float, String>>) = androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize()) { drawRect(androidx.compose.ui.graphics.Color(0xFF6D665F)); drawRect(androidx.compose.ui.graphics.Color(0xFFD9C7AE), androidx.compose.ui.geometry.Offset(80f, 20f), androidx.compose.ui.geometry.Size(660f, 1000f)); drawIntoCanvas { c -> b.forEach { (y, h, t) -> c.nativeCanvas.drawText(t, 130f, y + h * .85f, paint(h)) } } }
