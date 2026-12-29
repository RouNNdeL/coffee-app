package coffee.app

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import coffee.app.ble.Link
import coffee.app.ui.*
import coffee.core.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h850dp-xhdpi")
class BrewScreenTest {
    @get:Rule val c = createComposeRule()
    private val did = mutableListOf<String>()
    private var brew by mutableStateOf(Brew(1, "Kenya", 10, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 16, 60, 93, lastMix = 60, best = setOf(16, 17)))
    private var link by mutableStateOf(Link.On); private var ringing by mutableStateOf(false); private var time = 0L; private var profiles by mutableStateOf(Profile.defaults)
    private val bags = listOf(Bag(10, 1, 2500, 2400), Bag(11, 1, 2500, 0))
    private val on = object : BrewActions {
        override fun next() { did += "next" }; override fun back() { did += "back" }; override fun tare() { did += "tare" }; override fun strength(by: Int) { did += "strength $by" }; override fun target(by: Int) { did += "target $by" }
        override fun grind(n: Int) { did += "grind $n"; brew = brew.copy(grind = n) }; override fun leave() { did += "leave" }; override fun close() { did += "close" }; override fun empty(yes: Boolean) { did += "empty $yes" }; override fun dismiss() { did += "dismiss"; ringing = false }; override fun profile(p: Profile) { did += "profile ${p.name}"; brew = brew.copy(profile = p) }
    }
    private fun Brew.on(t: Int, flow: Int = 0) = (1..6).fold(this) { b, _ -> b.scale(t, flow) }
    /** A minute between two readings. */ private fun Brew.temps(vararg t: Int) = t.fold(this) { b, x -> b.thermometer(x, (b.kettle.recent.lastOrNull()?.at ?: 0) + 60_000) }
    private fun states(): Map<String, Pair<Brew, Long>> {
        val s = brew; val beans = s.next(); val dosed = beans.on(1824).tare().on(155).next().on(150).next(); val water = dosed.tare().on(194)
        val heat = water.next().on(2450).next(); val ground = heat.temps(99, 98, 94, 92).next(); val pour = ground.tare().on(148).next()
        val run = Track(phase = Phase.Running, t0 = 0, pouring = true, level = 30.0)
        val p2 = run.copy(starts = listOf(0.0, 35.0), stops = listOf(9.0), totals = listOf(45.0), level = 70.0); val wait = run.copy(pouring = false, level = 45.0, stops = listOf(9.0), totals = listOf(45.0))
        val all = p2.copy(starts = listOf(0.0, 35.0, 66.0), stops = listOf(9.0, 45.0, 98.0), totals = listOf(45.0, 90.0, 223.0), level = 223.0, pouring = false)
        return linkedMapOf(
            "01-cup" to (beans.on(1824) to 0), "02-beans" to (beans.tare().on(152) to 0), "03-two-bags" to (beans.tare().on(90).secondBag(11).on(152) to 0), "04-purge" to (beans.tare().on(155).next().on(150) to 0),
            "05-jug" to (dosed.on(4126) to 0), "06-concentrate" to (dosed.tare().on(121) to 0), "07-too-much" to (dosed.tare().on(203) to 0), "08-distilled" to (water.next().on(1312) to 0), "09-short" to (dosed.tare().on(140).next().on(900) to 0),
            "10-heating" to (heat.temps(22, 64) to 0), "11-cooling" to (heat.temps(99, 98, 96) to 0), "12-ready" to (heat.temps(99, 98, 93) to 0), "13-under" to (heat.temps(99, 98, 93, 90) to 0), "14-no-thermometer" to (heat to 0),
            "15-dripper" to (ground.on(5200) to 0), "16-ground" to (ground.tare().on(148) to 0), "16b-ground-cooling" to (heat.temps(99, 98, 95).next().tare().on(148) to 0), "16c-ground-under" to (heat.temps(99, 98, 94, 92, 90).next().on(5200) to 0), "16d-ground-no-thermometer" to (heat.next().tare().on(148) to 0), "17-before-pour" to (pour.pouring(Track()).on(0) to 0), "18-pour" to (pour.pouring(p2).on(700, 46) to 41_000), "19-wait" to (pour.pouring(wait).on(450) to 20_000),
            "20-due" to (pour.pouring(wait).on(450) to 33_000), "21-poured" to (pour.pouring(all).on(2230) to 118_000), "22-lost" to (pour.pouring(p2.copy(lost = true)).on(700) to 43_000),
            "23-done" to (pour.pouring(run).copy(kettleAt = 92).done(all.copy(phase = Phase.Ended, t0 = 1, ended = Ended(125.0, 2230, false))) to 0),
            "30-cup-off" to (beans.tare().on(152).on(-1820) to 0), "31-cup-off-purge" to (beans.tare().on(155).next().on(150).on(-1820) to 0), "32-jug-off" to (dosed.tare().on(121).on(-4126) to 0), "33-glass-off" to (water.next().on(1312).on(-4126) to 0),
            "34-ground-off" to (ground.tare().on(148).on(-5200) to 0), "35-pour-off" to (pour.pouring(all.copy(liftedAt = 118.0)).on(-5200) to 119_000), "36-dripper-off" to (pour.pouring(wait.copy(liftedAt = 20.0)).on(-150) to 21_000), "37-only-dripper" to (pour.pouring(all.copy(liftedAt = 118.0)).on(1630) to 119_000),
        )
    }
    private fun screen(empty: Bag? = null) = c.show { BrewScreen(brew, link, bags, empty, { time }, on, ringing = ringing, profiles = profiles) }
    private fun set(b: Pair<Brew, Long>) { time = b.second; brew = b.first }
    private fun all(suffix: String) { val l = states(); screen(Bag(10, 1, 2500, 2460)); l.forEach { (n, b) -> link = if (n == "22-lost") Link.Connecting else Link.On; set(b); c.picture("brew$suffix/$n") } }

    @Test fun `all steps`() = all("")
    @Test @Config(qualifiers = "w360dp-h800dp-xhdpi") fun `a tall, narrow phone`() { val l = states(); screen(); listOf("11-cooling", "18-pour").forEach { set(l[it]!!); c.picture("brew-tall/$it") } }
    @Test @Config(qualifiers = "w360dp-h616dp-xhdpi") fun `all steps on a small phone`() = all("-small")

    @Test fun `buttons`() {
        val s = states(); screen(); set(s["02-beans"]!!)
        c.onNodeWithText("Tare").performClick(); c.onNodeWithText("Next").performClick(); c.onNodeWithContentDescription("Leave, the brew goes on").performClick(); c.onNodeWithContentDescription("Back").performClick()
        set(s["06-concentrate"]!!); c.waitForIdle(); c.onNodeWithContentDescription("TWW up").performClick()
        set(s["11-cooling"]!!); c.waitForIdle(); c.onNodeWithContentDescription("Target down").performClick(); c.onNodeWithContentDescription("Grind up").performClick()
        assertEquals(listOf("tare", "next", "leave", "back", "strength 5", "target -1", "grind 17"), did); assertEquals(17, brew.grind)
    }
    private fun rings(to: String) { val s = states(); screen(); ringing = true; brew = s["16b-ground-cooling"]!!.first.copy(kettle = Kettle(100, 100, recent = listOf(Degrees(0, 100)))); c.picture("$to/26b-boils-ground"); brew = s["10-heating"]!!.first.temps(98, 100); c.picture("$to/26-boils")
        fun places() = listOf("100 °C", "Grind", "Next").map { c.onNodeWithText(it).getUnclippedBoundsInRoot() }
        val before = places()
        c.onNodeWithText("Dismiss").performClick(); c.onNodeWithText("Dismiss").assertDoesNotExist(); assertEquals(listOf("dismiss"), did); assertEquals("nothing moves", before, places()) }
    @Test fun `the boil is dismissed`() = rings("brew")
    @Test @Config(qualifiers = "w360dp-h616dp-xhdpi") fun `the boil on a small phone`() = rings("brew-small")
    @Test fun `nothing to press by mistake while pouring`() {
        screen(); set(states()["18-pour"]!!); c.waitForIdle(); c.onNodeWithText("Next").assertDoesNotExist(); c.onNodeWithText("Tare").assertDoesNotExist(); c.onNodeWithText("70 g").assertExists()
        c.onNodeWithContentDescription("Back").performClick(); set(states()["23-done"]!!.let { (b, t) -> b.copy(savedId = 7) to t }); c.waitForIdle(); c.onNodeWithContentDescription("Back").performClick(); assertEquals(listOf("back", "back"), did); c.picture("brew/25-done-back")
    }
    private fun staysPut() { screen(); fun top(n: String): Float { set(states()[n]!!); c.waitForIdle(); return c.onNode(SemanticsMatcher("the large number") { x -> x.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.any { Regex("\\d+ g").matches(it.text) } == true }).fetchSemanticsNode().positionInRoot.y }
        val y = top("17-before-pour"); listOf("18-pour", "19-wait", "20-due").forEach { assertEquals(it, y, top(it), 1f) } }
    @Test fun `the large number stays where it is when the pour starts`() = staysPut()
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun `also on a small phone`() = staysPut()
    private val five = Profile.defaults + Profile(3, listOf(3, 6, 9, 12, 15).map { Pour(it.toDouble(), 30) }) + Profile(4, listOf(Pour(2.0, 40), Pour(15.0, 80))) + Profile(5, listOf(Pour(3.0, 45), Pour(9.0, 35), Pour(15.0, 70)))
    private fun top(t: String) = c.onNode(hasText(t) and hasClickAction()).getUnclippedBoundsInRoot().top
    private fun folds(to: String) {
        val s = states(); profiles = five; brew = brew.copy(profile = five[1]); screen(); set(s["17-before-pour"]!!.let { (b, t) -> b.copy(profile = five[1]) to t }); c.picture("$to/40-profiles")
        c.onNodeWithText("Free pour").assertIsSelected(); c.onNodeWithText("3x 6x 15x").performClick(); assertEquals(listOf("profile 3x 6x 15x"), did); c.onNodeWithText("3x 6x 15x").assertIsSelected(); c.onNodeWithText("Free pour").assertExists()
        c.onNodeWithContentDescription("Close").assertDoesNotExist() // nothing to pour yet, so it stays
        // the first water folds it up
        c.mainClock.autoAdvance = false; val at = top("3x 6x 15x"); set(s["18-pour"]!!); repeat(10) { c.mainClock.advanceTimeByFrame(); c.waitForIdle() }; c.picture("$to/41-folding", moving = true); val half = top("3x 6x 15x"); c.mainClock.autoAdvance = true; c.waitForIdle(); val down = top("3x 6x 15x")
        assertTrue("$at, $half, $down", at < half && half < down); c.onNodeWithText("Free pour").assertDoesNotExist(); c.onNodeWithText("24", substring = true).assertExists(); c.picture("$to/42-folded")
        // open again; a tap beside it closes it, and changes nothing
        c.onNodeWithContentDescription("Profile 3x 6x 15x").performClick(); c.picture("$to/43-while-pouring"); c.onNodeWithText("70 g").assertExists(); did.clear()
        c.onRoot().performTouchInput { click(Offset(center.x, 200 * density)) }; c.waitForIdle(); c.onNodeWithText("Free pour").assertDoesNotExist(); assertEquals(emptyList<String>(), did); assertEquals(down, top("3x 6x 15x"))
        c.onNodeWithContentDescription("Profile 3x 6x 15x").performClick(); c.onNodeWithText("Free pour").performClick(); assertEquals(listOf("profile Free pour"), did); c.waitForIdle(); c.onNodeWithText("3x 6x 15x").assertDoesNotExist(); assertEquals(down, top("Free pour")); c.picture("$to/44-switched")
        // Back and Leave are still there with the list open
        c.onNodeWithContentDescription("Profile Free pour").performClick(); did.clear(); c.onNodeWithContentDescription("Leave, the brew goes on").performClick(); assertEquals(listOf("leave"), did)
    }
    @Test fun `the profiles fold up with the first water`() = folds("brew")
    @Test @Config(qualifiers = "w360dp-h616dp-xhdpi") fun `the profiles on a small phone`() = folds("brew-small")
    @Test fun `with only one there's nothing to pick`() { profiles = listOf(Profile.defaults[1]); screen(); set(states()["17-before-pour"]!!); c.waitForIdle(); c.onNodeWithText("Free pour").assertDoesNotExist(); c.onNodeWithText("3x 6x 15x").assertDoesNotExist() }
    @Test fun `the grind dial follows the finger and stops on whole settings`() {
        screen(); set(states()["11-cooling"]!!); c.waitForIdle()
        // the inner ring's band is about 112 dp further in than the outer one
        c.onRoot().performTouchInput { val y = 260 * density; down(Offset(center.x, y)); repeat(12) { moveBy(Offset(-10 * density, 0f)) }; up() }
        c.waitForIdle(); assertTrue("${brew.grind}", brew.grind in 20..24); assertTrue(did.all { it.startsWith("grind") }); c.picture("brew/24-grind-turned")
    }
}
