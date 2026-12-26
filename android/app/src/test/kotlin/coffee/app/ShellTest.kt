package coffee.app

import androidx.compose.runtime.*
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
    @get:Rule(order = 1) val c = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob()); private val start = System.currentTimeMillis(); private val now = { Sample.now + System.currentTimeMillis() - start }
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), Db::class.java).build()
    private val repo = Repo(db, scope, now); private val dot = FakeDot(scope, now); private val scale = Scale(dot, scope, now); private val thermo = Thermometer(FakeThermo(), scope)
    private lateinit var holder: BrewHolder; private lateinit var nav: Nav; private lateinit var k: Kitchen; private var nfc: Boolean? = true
    @After fun close() { scope.cancel(); db.close() }

    private fun open(vararg p: Page, sample: Boolean = true) {
        runBlocking { repo.prepare(); if (sample) Sample.fill(db); repo.library.first { it.loaded && (!sample || it.brews.size > 20 && it.coffees.size == 5) } }
        holder = BrewHolder(repo, scale, thermo, File(dir.root, "b.json"), scope, now, { }, { })
        k = Kitchen(repo, holder, scale, thermo, Splitter(repo, scale, scope), scope, now, nfc = { nfc }); nav = Nav(listOf(Page.Coffees) + p); c.setContent { Shell(k, nav) }
    }
    private val lib get() = repo.library.value
    private fun until(what: String, f: () -> Boolean) { try { c.waitUntil(4000) { f() } } catch (e: ComposeTimeoutException) { throw AssertionError("never: $what; now ${nav.page}", e) } }
    private fun see(t: String) = until("see '$t'") { c.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(t: String) { see(t); val n = c.onAllNodes(hasText(t) and hasClickAction()).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); c.waitForIdle() }
    private fun press(d: String) { val n = c.onAllNodes(hasContentDescription(d, substring = true) and hasClickAction()).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); c.waitForIdle() }
    private fun scan(id: String?) { val mine = k.tags.wanted; k.tags.scans.tryEmit(Scan(id, mine)) }
    private fun backKey() { c.runOnUiThread { c.activity.onBackPressedDispatcher.onBackPressed() }; c.waitForIdle() }

    @Test fun `every page, to look at`() {
        open(); see("Coffees"); c.picture("app/01-coffees"); c.onNode(hasScrollToIndexAction()).performScrollToIndex(5); c.picture("app/02-coffees-end")
        nav.go(Page.Archive); see("Archive"); c.picture("app/03-archive"); nav.tab(Page.Coffees)
        nav.go(Page.One(1)); see("Split"); c.picture("app/04-coffee"); tap("Details"); c.picture("app/05-details"); tap("Details"); tap("Split"); c.picture("app/06-which-bag"); backKey(); assertEquals(Page.One(1), nav.page)
        nav.go(Page.One(1, 3)); see("Take it out"); c.picture("app/07-frozen"); nav.tab(Page.Coffees); nav.go(Page.One(4)); see("Take it out"); c.picture("app/08-only-frozen"); nav.go(Page.One(5)); see("finished"); c.picture("app/09-finished")
        nav.go(Page.Edit(1)); see("Done"); c.picture("app/10-edit")
        nav.tab(Page.Brews); see("December"); c.picture("app/11-brews"); press("Only Great"); press("Filter"); see("Country"); c.picture("app/12-filter"); tap("Hario V60 02"); tap("Kenya"); c.onNode(hasText("Show", substring = true)).performClick(); c.picture("app/13-filtered")
        nav.go(Page.Brew(3)); see("Let it cool"); c.picture("app/14-brew"); tap("Edit"); c.picture("app/15-brew-edit"); nav.tab(Page.Brews); nav.go(Page.Brew(26)); c.picture("app/16-aeropress")
        nav.tab(Page.Settings); see("Gear"); c.picture("app/17-settings"); tap("Grinders"); c.picture("app/18-grinders"); tap("Taste words"); c.picture("app/19-words"); nav.go(Page.Pours(1)); see("Pour 1"); c.picture("app/20-profile")
    }

    @Test fun `from the coffee to weighing beans and back`() {
        open(); runBlocking { repo.settings { it.copy(brewers = it.brewers + Brewer.Aeropress) } }; tap("Kenya Kiambu Gititu Peaberry"); tap("Brew"); see("Weigh beans"); c.picture("app/21-start"); assertEquals(Page.Flow, nav.page)
        press("Grinder "); see("Grinder"); c.picture("app/22-pick-grinder"); tap("Timemore C3 ESP"); until("the other grinder") { holder.brew.value!!.grinder == Grinder.C3Esp }; see("No brews with these yet"); c.picture("app/23-start-no-brews")
        press("Profile "); c.picture("app/24-pick-profile"); backKey(); see("Weigh beans"); press("Brewer "); tap("Aeropress"); until("a free pour") { holder.brew.value!!.profile.free }
        press("Grinder "); tap("Fellow Ode Gen 2"); until("the Ode") { holder.brew.value!!.grinder == Grinder.Ode2 }
        c.onNodeWithContentDescription("Grind 4", substring = true).performTouchInput { swipe(center, center.copy(x = center.x - 200), 400) }; until("the dial sets the grind") { holder.brew.value!!.grind > 14 }; val grind = holder.brew.value!!.grind; c.picture("app/27-turned")
        tap("Weigh beans"); assertEquals(grind, holder.brew.value!!.grind); until("the beans") { holder.brew.value!!.step == Step.Beans && scale.link.value == Link.On }; dot.load = 182.0; until("the cup") { scale.weight.value.let { it != null && it.tenths > 1800 } }; holder.tare(); until("tared") { holder.brew.value!!.tared }; dot.load = 197.2; until("beans") { holder.brew.value!!.live && holder.brew.value!!.hold.shown == 152 }; backKey(); assertEquals(Page.One(1), nav.page); see("Peaberry"); c.picture("app/25-strip")
        tap("Brew"); assertEquals(Page.Flow, nav.page); backKey(); press("Stop this brew"); c.picture("app/26-stop"); tap("Beans used"); until("no brew") { holder.brew.value == null }; until("the beans are off the bag") { lib.bag(1)!!.usedTenths == 1020 + 152 }
    }

    @Test fun `scanning tags`() {
        open(); scan("GUJIAAAA"); until("the coffee's page") { nav.page == Page.One(2) }
        scan("FROZENAA"); until("the frozen bag") { nav.page == Page.One(1, 3) }; see("Take it out"); assertTrue(lib.bag(3)!!.isFrozen)
        tap("Take it out"); until("out of the freezer") { !lib.bag(3)!!.isFrozen }; until("it's the large one") { lib.coffee(1)!!.large!!.id == 3L }; see("Brew")
        scan("NEWNEWAA"); see("This tag isn't on a bag yet"); tap("New coffee"); assertEquals(Page.New("NEWNEWAA"), nav.page)
    }

    @Test fun `adding a coffee, with its tag`() {
        open(); tap("New"); see("Roast date"); c.picture("app/30-new"); c.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Peru Cajamarca"); c.onNode(hasContentDescription("Country")).performScrollTo().performTextInput("Peru")
        c.onNodeWithText("Save").assertIsNotEnabled(); c.onNodeWithText("No date on the bag").performScrollTo(); tap("No date on the bag"); c.onNodeWithText("Bag weight").performScrollTo(); tap("Bag weight"); see("Other"); c.picture("app/31-weight"); tap("250 g"); c.picture("app/32-new-filled"); tap("Save"); see("Scan tag"); c.picture("app/33-scan"); until("a tag is wanted") { k.tags.wanted }
        scan(null); see("couldn't be written"); scan("KENYAAAA"); see("This bag isn't empty yet"); c.picture("app/34-not-empty"); tap("Use another bag"); until("a tag is wanted again") { k.tags.wanted }; scan("PERUAAAA")
        until("its page") { nav.page is Page.One }; lib.coffees.last().run { assertEquals("Peru Cajamarca", coffee.name); assertEquals("Peru", coffee.country); assertEquals("PERUAAAA", large!!.tag); assertEquals(2500, large!!.startTenths) }; assertEquals("KENYAAAA", lib.bag(1)!!.tag); until("no tag is wanted") { !k.tags.wanted }
    }
    @Test fun `a coffee I had before gets a new bag`() {
        nfc = null; open(); tap("New"); c.onAllNodes(hasSetTextAction()).onFirst().performTextInput("rwanda nyamasheke"); tap("No date on the bag"); tap("Bag weight"); c.onNodeWithContentDescription("Other weight in grams").performTextInput("225"); tap("Done"); tap("Save"); see("You've had this one before"); c.picture("app/35-same"); tap("Add as a new bag"); tap("Save")
        until("its page") { nav.page == Page.One(5) }; assertEquals(5, lib.coffees.size); assertEquals(2250, lib.coffee(5)!!.large!!.startTenths)
    }

    @Test fun `splitting a bag for the freezer`() {
        open(Page.One(2)); tap("Split"); assertEquals(Page.Split, nav.page); until("the scale") { scale.link.value == Link.On }; c.picture("app/40-split")
        dot.load = 3.6; until("the bag is tared") { k.splitter.state.value!!.phase == Fill.Fill }; dot.load = 53.9; until("ready to scan") { k.splitter.state.value!!.run { phase == Fill.Scan && canSave } }; c.picture("app/41-scan-tag"); until("a tag is wanted") { k.tags.wanted }
        scan("SMALLAAA"); until("saved") { lib.coffee(2)!!.frozen.size == 1 }; dot.load = 0.0; until("the next bag") { k.splitter.state.value!!.phase == Fill.Wait }; dot.load = 183.4; until("tared again, now in a bowl") { k.splitter.state.value!!.phase == Fill.Fill }; dot.load = 232.0
        until("full") { k.splitter.state.value!!.canSave && k.splitter.state.value!!.shown > 480 }; tap("Save without tag"); until("two bags") { lib.coffee(2)!!.frozen.size == 2 }; c.picture("app/42-two-bags"); tap("Finish"); see("Into the freezer"); c.picture("app/43-split-done"); tap("Done"); assertEquals(Page.One(2), nav.page)
        lib.coffee(2)!!.run { assertEquals("SMALLAAA", frozen.minBy { it.id }.tag); assertEquals(9960 - 503 - 486, large!!.leftTenths) }
    }

    @Test fun `rating later, and settings that stay`() {
        open(Page.Brew(5)); see("Bad"); tap("Great"); until("rated") { lib.brews.find { it.id == 5L }!!.rating == Rating.Great }; tap("Sour"); until("a word") { "Sour" in lib.brews.find { it.id == 5L }!!.words }; c.onNodeWithContentDescription("Your own word").performScrollTo().performTextInput("Cherry"); press("Add")
        until("its own word") { "Cherry" in lib.settings.words && "Cherry" in lib.brews.find { it.id == 5L }!!.words }; c.onNodeWithContentDescription("Note").performScrollTo().performTextInput("Finer next time"); until("the note") { lib.brews.find { it.id == 5L }!!.note == "Finer next time" }
        nav.tab(Page.Settings); tap("Extra water"); press("Extra water: more"); until("more water") { lib.settings.extraG == 15 }; tap("Rating reminder"); repeat(12) { press("Rating reminder: less") }; until("off") { lib.settings.reminderMin == null }; tap("Brewers"); press("Remove Cafec Deep 27"); until("removed") { lib.settings.brewers == listOf(Brewer.V60) }; press("Add Aeropress"); until("added") { lib.settings.brewers == listOf(Brewer.V60, Brewer.Aeropress) }
        tap("Pour profiles"); tap("New profile"); until("its page") { nav.page is Page.Pours }; see("Pour 2"); press("Pour 1 target: more"); until("saved") { lib.profiles.any { it.pours.firstOrNull()?.times == 3.5 } }; tap("Delete this profile"); see("Undo"); assertTrue(lib.profiles.none { it.pours.firstOrNull()?.times == 3.5 }); tap("Undo"); until("back again") { lib.profiles.any { it.pours.firstOrNull()?.times == 3.5 } }
    }
    @Test fun `editing, and a bag that's empty after all`() {
        open(Page.One(3)); tap("Edit"); c.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("Kenya Kiambu Gititu Peaberry"); see("Another coffee has this name"); c.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("Colombia Huila Decaf"); until("renamed") { lib.coffee(3)!!.coffee.name == "Colombia Huila Decaf" }
        c.onNodeWithText("This bag is empty").performScrollTo(); tap("This bag is empty"); until("archived") { lib.coffee(3)!!.archived }; see("finished"); tap("Edit"); c.onNodeWithText("isn't empty", substring = true).performScrollTo().performClick(); until("back") { !lib.coffee(3)!!.archived }
    }
    @Test fun `a first start with nothing in it`() { open(sample = false); see("No coffees"); c.picture("app/50-empty"); tap("Brews"); see("No brews"); tap("Settings"); see("Gear"); tap("Coffees"); tap("New"); see("Roast date") }

    @Test @Config(qualifiers = "w360dp-h616dp-xhdpi") fun `a small phone`() {
        open(); see("Coffees"); c.picture("small/01-coffees"); nav.go(Page.One(1)); see("Split"); c.picture("small/02-coffee"); tap("Brew"); see("Weigh beans"); c.picture("small/03-start"); holder.leave(); nav.tab(Page.Brews); see("December"); c.picture("small/04-brews"); nav.go(Page.Brew(3)); see("Let it cool"); c.picture("small/05-brew"); nav.go(Page.One(2)); tap("Split"); c.picture("small/06-split")
    }
    @Test @Config(fontScale = 1.3f) fun `large text`() {
        open(); see("Coffees"); c.picture("large/01-coffees"); nav.go(Page.One(1)); see("Split"); c.picture("large/02-coffee"); nav.go(Page.New()); see("Roast date"); c.picture("large/03-new"); nav.tab(Page.Brews); see("December"); c.picture("large/04-brews"); nav.go(Page.Brew(3)); see("Let it cool"); c.picture("large/05-brew"); tap("Edit"); c.picture("large/06-edit"); nav.tab(Page.Settings); see("Gear"); c.picture("large/07-settings"); nav.go(Page.Pours(1)); see("Pour 1"); c.picture("large/08-profile")
    }
}
