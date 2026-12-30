package coffee.app

import android.app.*
import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import coffee.app.ble.*
import coffee.app.brew.*
import coffee.app.ui.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File

/** Tea with a made-up scale, in fast-forward. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TeaTest {
    @get:Rule val dir = TemporaryFolder()
    private val c: Context = ApplicationProvider.getApplicationContext()
    private inner class Cup(private val t: TestScope) {
        val now = { 1_790_000_000_000L + t.testScheduler.currentTime }; val dot = FakeDot(t.backgroundScope, now); var life = scope(); val alarms = mutableListOf<Long?>(); var rings = false; val bbq = FakeThermo(); val water = mutableListOf<Alert>(); var quiet = 0; lateinit var thermo: Thermometer
        lateinit var scale: Scale; val kept = c.getSharedPreferences("tea test", 0).also { it.edit().clear().commit() }; var h = make()
        private fun scope() = CoroutineScope(t.backgroundScope.coroutineContext + SupervisorJob(t.backgroundScope.coroutineContext[Job]))
        fun make(): TeaHolder { scale = Scale(dot, life, now); thermo = Thermometer(bbq, life); return TeaHolder(scale, thermo, kept, File(dir.root, "tea.json"), life, now, { alarms += it }, { rings = it }, { water += it }, { quiet++ }) }
        fun restart() { life.cancel(); dot.stop(); rings = false; life = scope(); h = make(); wait(.1) }
        val tea get() = h.tea.value!!; val g get() = h.hold.value.now
        fun wait(s: Double) { t.testScheduler.advanceTimeBy((s * 1000).toLong()); t.testScheduler.runCurrent() }
        fun put(g: Double, s: Double = 1.5) { dot.load = g; wait(s) }
        fun pour(by: Double) { repeat((by / 1.0).toInt()) { dot.load += 1.0; wait(.1) } }
        fun reads(vararg t: Int, s: Double = 1.0) = t.forEach { bbq.temp(it); wait(s) }
        val tares get() = dot.written.count { it.op == Dot.WRITE_OP && it.cmd == Dot.TARE }
        /** A cup, leaves, and on to the water. */
        fun toWater() { h.shown(true); wait(1.0); put(312.0); h.open(); wait(1.0); assertEquals(1, tares); put(316.2); h.next(); wait(1.0); assertEquals(42, tea.leaves); assertEquals(0, g) }
    }
    private fun cup(f: Cup.() -> Unit) = runTest { Cup(this).f() }

    @Test fun `from the cup to the beep`() = cup {
        toWater(); wait(20.0); assertNull("waiting for the kettle isn't tea time", tea.start); val began = now(); pour(250.0); assertTrue("${tea.start!! - began}", tea.start!! in began - 500..began + 300); assertEquals(TeaStep.Water, tea.step); assertTrue(tea.pouring)
        wait(4.0); assertEquals(TeaStep.Steep, tea.step); assertFalse(tea.pouring); assertEquals(2500, tea.poured); assertEquals(tea.end, alarms.last()); assertFalse(rings)
        put(-10.0); wait((tea.end!! - now()) / 1000.0 - 1); assertFalse(rings); wait(1.1); assertTrue(rings); assertTrue(tea.due)
        dot.load = 312.0; h.finish(); wait(.1); assertFalse(rings); assertNull(h.tea.value); assertNull(alarms.last())
    }
    @Test fun `it gives up after five minutes`() = cup { toWater(); pour(100.0); wait(200.0); assertTrue(rings); wait(300.0); assertFalse(rings); assertTrue(tea.due) }
    @Test fun `leaves already on the scale aren't tared away`() = cup { h.shown(true); wait(1.0); put(4.2); h.open(); wait(2.0); assertEquals(0, tares); assertEquals(42, g); h.next(); wait(1.0); assertEquals(42, tea.leaves) }
    @Test fun `tared only once it's steady`() = cup { h.shown(true); wait(1.0); dot.load = 100.0; wait(.1); dot.load = 250.0; h.open(); wait(.1); dot.load = 312.0; wait(2.0); assertEquals(1, tares); assertEquals(0, g) }
    @Test fun `going back`() = cup {
        toWater(); h.back(); wait(.5); assertEquals(TeaStep.Leaves, tea.step); assertEquals("the leaves are there again", 42, g + tea.removed); put(317.2); h.next(); wait(1.0); assertEquals(52, tea.leaves)
        pour(100.0); wait(3.0); assertEquals(TeaStep.Steep, tea.step); h.back(); wait(5.0); assertNull(tea.start); assertNull(alarms.last()); pour(50.0); assertNotNull(tea.start)
    }
    @Test fun `the same leaves again`() = cup { toWater(); h.time(1); pour(100.0); h.time(1); assertEquals(240, tea.wanted); wait(250.0); assertTrue(rings); h.again(); wait(1.0); assertFalse(rings); assertEquals(0, g); assertEquals(42, tea.leaves); assertEquals("the longer time was for that cup", 210, tea.wanted); wait(3.0); assertNull(tea.start); pour(60.0); assertNotNull(tea.start)
        h.finish(); h.open(); assertEquals("as last time", 210, tea.wanted) }
    @Test fun `without the scale the time goes on`() = cup { toWater(); pour(100.0); dot.inRange = false; wait(1.0); assertEquals(TeaStep.Steep, tea.step); wait(200.0); assertTrue(rings) }
    @Test fun `it survives the app being closed`() = cup { toWater(); pour(100.0); val end = tea.end; restart(); assertEquals(end, tea.end); assertEquals(TeaStep.Steep, tea.step); assertEquals(end, alarms.last()); wait(200.0); assertTrue(rings); h.finish(); restart(); assertNull(h.tea.value) }
    @Test fun `it was over long ago`() = cup { toWater(); pour(100.0); life.cancel(); dot.stop(); wait(3600.0); restart(); assertNull(h.tea.value); assertFalse(rings) }
    @Test fun `coffee goes first`() = cup { toWater(); h.giveWay(); assertNull(h.tea.value); toWater2(); h.giveWay(); assertEquals(TeaStep.Steep, tea.step) }
    @Test fun `the water's temperature`() = cup {
        bbq.there = true; toWater(); assertFalse("no reading yet", tea.waiting); reads(98, 99); assertTrue(tea.waiting); assertEquals(85, tea.target); reads(100); assertEquals(listOf(Alert.Boil), water); assertTrue(h.ringing.value); h.dismiss(); assertFalse(h.ringing.value); assertEquals(1, quiet)
        (99 downTo 87).forEach { reads(it, s = 10.0) }; assertEquals("nothing to hear on the way", 1, water.size); reads(86, s = 10.0); reads(85, s = 10.0); assertEquals(listOf(Alert.Boil, Alert.Near, Alert.Ready), water); assertEquals(Heat.Ready, tea.kettle.state(tea.target))
        pour(100.0); assertFalse(tea.waiting); reads(60, 100); assertEquals("the kettle doesn't matter any more", 3, water.size)
    }
    @Test fun `whoever goes on has heard the boil`() = cup { bbq.there = true; h.shown(true); wait(1.0); h.open(); reads(99, 100); assertTrue(h.ringing.value); h.next(); assertFalse(h.ringing.value); assertEquals(1, quiet); reads(100, 100); assertFalse(h.ringing.value) }
    @Test fun `no tea, no ringing`() = cup { bbq.there = true; h.shown(true); wait(1.0); reads(99, 100, 90); assertTrue(water.isEmpty()); h.open(); reads(100); assertTrue(h.ringing.value); h.finish(); assertFalse(h.ringing.value); assertEquals(1, quiet) }
    @Test fun `the target comes back`() = cup { h.open(); h.target(-3); assertEquals(70, tea.target); repeat(9) { h.target(1) }; assertEquals(100, tea.target); h.target(-1); h.next(); assertEquals(95, tea.target); h.back(); assertEquals(95, tea.target); h.finish(); h.open(); assertEquals(95, tea.target) }
    @Test fun `both devices stay while the water cools, whatever page is open`() = cup {
        bbq.there = true; toWater(); reads(95); h.shown(false); wait(600.0); assertEquals(Link.On, scale.link.value); assertEquals(Link.On, thermo.link.value)
        pour(100.0); wait(3.0); assertEquals(TeaStep.Steep, tea.step); wait(61.0); assertEquals("they aren't needed any more", Link.Off, scale.link.value); assertEquals(Link.Off, thermo.link.value)
    }
    @Test fun `without a thermometer nothing waits`() = cup { toWater(); assertFalse(tea.live); h.shown(false); wait(61.0); assertEquals(Link.Off, scale.link.value) }
    @Test fun `forgotten water`() = cup { bbq.there = true; toWater(); reads(95); h.shown(false); wait(3500.0); assertTrue(tea.waiting); wait(110.0); assertNull(h.tea.value); wait(61.0); assertEquals(Link.Off, scale.link.value) }
    private fun Cup.toWater2() { put(312.0); h.open(); wait(1.0); h.next(); wait(1.0); pour(30.0); assertNotNull(tea.start) }

    private fun Notification.says(title: String, text: String?, short: String?, vararg taps: String) { assertEquals(title, extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()); assertEquals(text, extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()); assertEquals(short, NotificationCompat.getShortCriticalText(this)); assertEquals(taps.toList(), actions.orEmpty().map { it.title.toString() })
        assertFalse(extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)); assertFalse(extras.getBoolean(Notification.EXTRA_SHOW_WHEN)); assertTrue("asked for", NotificationCompat.isRequestPromotedOngoing(this)); assertTrue("under its own name", extras.keySet().none { "ongoingActivityNoti" in it }); allowed(this) }
    @Test @Config(sdk = [36]) fun `the notification may go to the top of the screen`() {
        val t = Tea(start = 0, step = TeaStep.Steep); teaNote(c, t, 14_500).says("2:46 left", "Tea", "2:46", "Finish"); teaNote(c, t, 180_100).says("0:00 left", "Tea", "0:00", "Finish"); val up = teaNote(c, t.up(), 190_000); assertEquals(Channels.TEA_UP, up.channelId); up.says("Tea is ready", null, "Ready", "Finish")
        fun k(vararg d: Int) = d.foldIndexed(Tea(step = TeaStep.Water)) { i, x, d -> x.warm(d, i * 20_000L) }
        teaNote(c, k(99, 100), 0, true).says("100 °C", "Water is boiling", "100 °C", "Dismiss"); teaNote(c, k(100, 95, 91), 0).says("91 °C", "Water, target 85 °C", "91 °C"); teaNote(c, k(100, 90, 85), 0).says("85 °C", "Water is ready", "85 °C"); teaNote(c, k(91).warm(null, 5), 0).says("Water", "Thermometer not connected", null)
    }
    @Test @Config(sdk = [36]) fun `coffee's water says the same`() {
        val b = Brew(1, "Kenya", 10, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 16, 60, 93, lastMix = 60)
        val heat = b.copy(step = Step.Heat, dose = 150).thermometer(100, 0).thermometer(96, 10_000).thermometer(95, 20_000)
        brewNote(c, heat, false).says("95 °C", "Water, target 93 °C", "95 °C"); brewNote(c, heat.copy(step = Step.Ground), true).says("95 °C", "Water is boiling", "95 °C", "Dismiss")
        listOf(heat.copy(step = Step.Distilled), heat.copy(probe = false)).forEach { x -> val n = brewNote(c, x, false); assertEquals(x.step.title, n.extras.getCharSequence(Notification.EXTRA_TITLE).toString()); assertEquals("Kenya", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()); assertFalse(NotificationCompat.isRequestPromotedOngoing(n)) }
    }
    @Test @Config(sdk = [36]) fun `coffee that cools down says the same`() {
        val x = Cooling(0, low = 30).read(72, 1000); coolingNote(c, x, 60).says("72 °C", "Coffee, target 60 °C", "72 °C", "Finish"); coolingNote(c, x.read(null, 2000), 60).says("Coffee", "Thermometer not connected", null, "Finish")
        val n = coolingNote(c, Cooling(0).read(24, 1000), 60); assertEquals("24 °C", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()); assertFalse("it's only waiting", NotificationCompat.isRequestPromotedOngoing(n)); assertEquals("Finish", n.actions.single().title); assertEquals(0, cooledNote(c, 60).flags and Notification.FLAG_ONGOING_EVENT)
    }
    /** Google's conditions of today. The first Android 16, which the tests run on, asked for a coloured one instead. */
    private fun allowed(n: Notification) { assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0); assertFalse(n.extras.getCharSequence(Notification.EXTRA_TITLE).isNullOrEmpty()); assertFalse(n.extras.getBoolean(Notification.EXTRA_COLORIZED)); assertNull(n.contentView); assertNull(n.bigContentView); assertEquals(0, n.flags and Notification.FLAG_GROUP_SUMMARY)
        Channels.create(c); assertTrue(c.getSystemService(NotificationManager::class.java).getNotificationChannel(n.channelId).importance > NotificationManager.IMPORTANCE_MIN) }
    /** The real service with the app's own tea, on the phone's own clock. */
    @Test fun `the notification stays until the tea is finished`() {
        val app = c.app; val looper = Shadows.shadowOf(android.os.Looper.getMainLooper()); val notes = Shadows.shadowOf(c.getSystemService(NotificationManager::class.java))
        fun pass() { Thread.sleep(5); looper.idleFor(java.time.Duration.ofMillis(5)) }
        fun title() = notes.getNotification(TeaService.ID)?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        fun until(what: String, ok: () -> Boolean) { repeat(600) { if (ok()) return; pass() }; fail("$what, but ${title()}") }
        app.tea.open(); until("the thermometer") { app.thermometer.readings.tryEmit(95); app.tea.tea.value!!.waiting }
        val s = Robolectric.buildService(TeaService::class.java).create(); try {
            until("the water") { title() == "95 °C" }; app.thermometer.readings.tryEmit(94); until("cooler") { title() == "94 °C" }
            app.tea.next(); app.tea.start(); until("the clock") { title()?.endsWith(" left") == true }; val first = title(); until("it goes on by itself") { title() != first }; assertTrue(title()!!, title()!!.endsWith(" left"))
            app.tea.finish(); until("over") { Shadows.shadowOf(s.get()).isStoppedBySelf }
        } finally { app.tea.finish(); s.destroy() }
    }
    @Test fun `the alarm is planned and taken back`() { val a = Shadows.shadowOf(c.getSystemService(AlarmManager::class.java)); TeaReceiver.plan(c, 5_000); TeaReceiver.plan(c, 9_000); assertEquals(1, a.scheduledAlarms.size); TeaReceiver.plan(c, null); assertEquals(0, a.scheduledAlarms.size) }
    @Test fun `two and three beeps`() { fun count(b: ShortArray) = b.toList().chunked(441).map { p -> p.any { it > 5000 } }.zipWithNext().count { (x, y) -> !x && y } + if (b.take(441).any { it > 5000 }) 1 else 0
        assertEquals(2, count(Bell.beeps(2, .1))); assertEquals(3, count(Bell.beeps(3, .1))); assertEquals(1, count(Bell.beep())); assertEquals("a second, again and again", 44100, Bell.beep().size); listOf(Bell.beeps(2, .1), Bell.beeps(3, .1), Bell.beep()).forEach { assertTrue("ends quietly", it.takeLast(2000).all { x -> x.toInt() == 0 }) } }
    @Test fun `the bell`() { val b = Bell.beeps(); assertEquals(48510, b.size); assertEquals(0, b.last().toInt()); assertTrue(b.max() in 20000..22000); assertTrue(b.take(100).zipWithNext().all { (x, y) -> kotlin.math.abs(x - y) < 4000 }) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h720dp-xhdpi")
class ScalePageTest {
    @get:Rule val c = createComposeRule()
    private val did = mutableListOf<String>(); private var tea by mutableStateOf<Tea?>(null); private var hold by mutableStateOf(Hold()); private var temp by mutableStateOf<Int?>(94); private var link by mutableStateOf(Link.On); private var at = 0L; private var ringing by mutableStateOf(false)
    private val on = object : ScaleActions { override fun tare() { did += "tare" }; override fun tea() { did += "tea" }; override fun next() { did += "next" }; override fun start() { did += "start" }; override fun again() { did += "again" }; override fun finish() { did += "finish" }; override fun back() { did += "back" }; override fun time(by: Int) { did += "time $by" }; override fun target(by: Int) { did += "target $by" }; override fun dismiss() { did += "dismiss" }; override fun connect() { did += "connect" } }
    private fun weigh(vararg t: Int) = t.fold(Hold()) { h, x -> (1..6).fold(h) { a, _ -> a.read(x) } }
    private val water = Tea(leaves = 42, step = TeaStep.Water, removed = 42); private val runs = water.copy(start = 0, poured = 638); private fun Tea.temps(vararg d: Int) = d.foldIndexed(this) { i, x, d -> x.warm(d, i * 20_000L) }; private val steep = runs.copy(step = TeaStep.Steep, poured = 2500)
    private val states get() = listOf<Triple<String, Tea?, Pair<Hold, Long>>>(
        Triple("01-scale", null, weigh(3124) to 0), Triple("02-lifted", null, weigh(3124, -3124) to 0), Triple("03-cup", Tea(), weigh(3124) to 0), Triple("04-leaves", Tea(), weigh(42) to 0), Triple("05-water", water, weigh(0) to 0),
        Triple("04b-leaves-cooling", Tea().temps(100, 97, 94), weigh(42) to 0), Triple("05b-water-cooling", water.temps(100, 97, 94), weigh(0) to 0), Triple("05c-water-ready", water.temps(100, 90, 85), weigh(0) to 0), Triple("05d-water-under", water.temps(100, 90, 82), weigh(0) to 0), Triple("05e-water-boils", water.temps(98, 100), weigh(0) to 0),
        Triple("06b-pour-after", runs.copy(probe = true), weigh(638) to 3_000), Triple("06-pour", runs, weigh(638) to 3_000), Triple("07-steep", steep, weigh(2500) to 14_500), Triple("08-up", steep.copy(due = true), weigh(2500) to 192_000), Triple("09-long", steep.copy(leaves = 126, poured = 10240, wanted = 540), weigh(2500) to 1_000))
    private fun all(dir: String) {
        c.show { ScalePage(tea, hold, temp, link, { at }, on, ringing) }; val tops = mutableListOf<List<Float>>()
        states.forEach { (n, t, h) -> at = h.second; tea = t; hold = h.first; link = Link.On; ringing = n.endsWith("boils"); c.picture("$dir/$n")
            val num = c.onAllNodes(SemanticsMatcher("the large number") { x -> x.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.any { Regex("([−\\d.]+ g|\\+?\\d+:\\d+ )").matches(it.text) } == true && x.size.width > 500 }).fetchSemanticsNodes().first(); val button = c.onAllNodes(hasText("Finish") or hasText("Tare")).fetchSemanticsNodes().first(); tops += listOf(num.positionInRoot.y, button.positionInRoot.y) }
        assertEquals("nothing moves up or down: $tops", 1, tops.map { l -> l.map { Math.round(it) } }.distinct().size)
        tea = null; hold = Hold(); temp = null; link = Link.Connecting; c.picture("$dir/10-connecting"); link = Link.Off; c.waitForIdle(); c.onNodeWithText("Connect scale").performClick(); assertEquals(listOf("connect"), did)
    }
    @Test fun `every step, and nothing moves`() = all("tea")
    @Test @Config(qualifiers = "w360dp-h540dp-xhdpi") fun `on a small phone`() = all("tea-small")
    @Test fun `buttons`() {
        c.show { ScalePage(tea, hold, temp, link, { at }, on, ringing) }; c.onNodeWithText("Tea").performClick(); tea = Tea(); c.waitForIdle(); c.onNodeWithText("Next").performClick(); c.onNodeWithContentDescription("Time up").performClick(); c.onNodeWithContentDescription("Back").performClick()
        tea = water; c.waitForIdle(); c.onNodeWithContentDescription("Step 2 of 3: Water, 4.2 g leaves").assertExists(); c.onNodeWithText("Tare").performClick(); c.onNodeWithText("Start").performClick(); tea = steep.copy(due = true); c.waitForIdle(); c.onNodeWithContentDescription("Time up").assertDoesNotExist(); c.onNodeWithText("Again").performClick(); c.onNodeWithText("Finish").performClick()
        assertEquals(listOf("tea", "next", "time 1", "back", "tare", "start", "again", "finish"), did)
    }
    @Test fun `the target and the boil`() {
        c.show { ScalePage(tea, hold, temp, link, { at }, on, ringing) }; tea = water; c.waitForIdle(); c.onNodeWithContentDescription("Target up").assertDoesNotExist(); tea = water.temps(100, 97, 94); c.waitForIdle(); c.onNodeWithText("cooling").assertExists(); c.onNodeWithText("85 °C").assertExists(); c.onNodeWithContentDescription("Target up").performClick(); c.onNodeWithContentDescription("Target down").performClick()
        ringing = true; c.waitForIdle(); c.onNodeWithText("Dismiss").performClick(); tea = runs.copy(probe = true); ringing = false; c.waitForIdle(); c.onNodeWithContentDescription("Target up").assertDoesNotExist(); assertEquals(listOf("target 1", "target -1", "dismiss"), did)
    }
    @Test fun `a cup put on the fine dial doesn't make it spin`() {
        var seen = 0.0; var goal by mutableDoubleStateOf(0.0); c.mainClock.autoAdvance = false; c.setContent { seen = soften(goal, "leaves", 5.0).value }; c.mainClock.advanceTimeByFrame(); goal = 312.0; repeat(8) { c.mainClock.advanceTimeByFrame(); c.waitForIdle() }; assertTrue("$seen", seen >= 307)
        c.mainClock.advanceTimeBy(2000); assertEquals(312.0, seen, .1)
    }
}
