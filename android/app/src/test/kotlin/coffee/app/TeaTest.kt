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
        val now = { 1_790_000_000_000L + t.testScheduler.currentTime }; val dot = FakeDot(t.backgroundScope, now); var life = scope(); val alarms = mutableListOf<Long?>(); var rings = false
        lateinit var scale: Scale; val kept = c.getSharedPreferences("tea test", 0).also { it.edit().clear().commit() }; var h = make()
        private fun scope() = CoroutineScope(t.backgroundScope.coroutineContext + SupervisorJob(t.backgroundScope.coroutineContext[Job]))
        fun make(): TeaHolder { scale = Scale(dot, life, now); return TeaHolder(scale, Thermometer(FakeThermo(), life), kept, File(dir.root, "tea.json"), life, now, { alarms += it }, { rings = it }) }
        fun restart() { life.cancel(); dot.stop(); rings = false; life = scope(); h = make(); wait(.1) }
        val tea get() = h.tea.value!!; val g get() = h.hold.value.now
        fun wait(s: Double) { t.testScheduler.advanceTimeBy((s * 1000).toLong()); t.testScheduler.runCurrent() }
        fun put(g: Double, s: Double = 1.5) { dot.load = g; wait(s) }
        fun pour(by: Double) { repeat((by / 1.0).toInt()) { dot.load += 1.0; wait(.1) } }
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
    private fun Cup.toWater2() { put(312.0); h.open(); wait(1.0); h.next(); wait(1.0); pour(30.0); assertNotNull(tea.start) }

    @Test @Config(sdk = [36]) fun `the notification counts down and may go to the top of the screen`() {
        val t = Tea(start = System.currentTimeMillis(), step = TeaStep.Steep); val n = teaNote(c, t); assertEquals(t.end, n.`when`); assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)); assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)); assertTrue("asked for", NotificationCompat.isRequestPromotedOngoing(n)); allowed(n); assertEquals(1, n.actions.size)
        val up = teaNote(c, t.up()); assertEquals(Channels.TEA_UP, up.channelId); assertEquals("Ready", NotificationCompat.getShortCriticalText(up)); allowed(up)
    }
    /** Google's conditions of today. The first Android 16, which the tests run on, asked for a coloured one instead. */
    private fun allowed(n: Notification) { assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0); assertFalse(n.extras.getCharSequence(Notification.EXTRA_TITLE).isNullOrEmpty()); assertFalse(n.extras.getBoolean(Notification.EXTRA_COLORIZED)); assertNull(n.contentView); assertNull(n.bigContentView); assertEquals(0, n.flags and Notification.FLAG_GROUP_SUMMARY)
        Channels.create(c); assertTrue(c.getSystemService(NotificationManager::class.java).getNotificationChannel(n.channelId).importance > NotificationManager.IMPORTANCE_MIN) }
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
    private val did = mutableListOf<String>(); private var tea by mutableStateOf<Tea?>(null); private var hold by mutableStateOf(Hold()); private var temp by mutableStateOf<Int?>(94); private var link by mutableStateOf(Link.On); private var at = 0L
    private val on = object : ScaleActions { override fun tare() { did += "tare" }; override fun tea() { did += "tea" }; override fun next() { did += "next" }; override fun start() { did += "start" }; override fun again() { did += "again" }; override fun finish() { did += "finish" }; override fun back() { did += "back" }; override fun time(by: Int) { did += "time $by" }; override fun connect() { did += "connect" } }
    private fun weigh(vararg t: Int) = t.fold(Hold()) { h, x -> (1..6).fold(h) { a, _ -> a.read(x) } }
    private val water = Tea(leaves = 42, step = TeaStep.Water, removed = 42); private val runs = water.copy(start = 0, poured = 638); private val steep = runs.copy(step = TeaStep.Steep, poured = 2500)
    private val states get() = listOf<Triple<String, Tea?, Pair<Hold, Long>>>(
        Triple("01-scale", null, weigh(3124) to 0), Triple("02-lifted", null, weigh(3124, -3124) to 0), Triple("03-cup", Tea(), weigh(3124) to 0), Triple("04-leaves", Tea(), weigh(42) to 0), Triple("05-water", water, weigh(0) to 0),
        Triple("06-pour", runs, weigh(638) to 3_000), Triple("07-steep", steep, weigh(2500) to 14_500), Triple("08-up", steep.copy(due = true), weigh(2500) to 192_000), Triple("09-long", steep.copy(leaves = 126, poured = 10240, wanted = 540), weigh(2500) to 1_000))
    private fun all(dir: String) {
        c.show { ScalePage(tea, hold, temp, link, { at }, on) }; val tops = mutableListOf<List<Float>>()
        states.forEach { (n, t, h) -> at = h.second; tea = t; hold = h.first; link = Link.On; c.picture("$dir/$n")
            val num = c.onAllNodes(SemanticsMatcher("the large number") { x -> x.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.any { Regex("([−\\d.]+ g|\\+?\\d+:\\d+ )").matches(it.text) } == true && x.size.width > 500 }).fetchSemanticsNodes().first(); val button = c.onAllNodes(hasText("Finish") or hasText("Tare")).fetchSemanticsNodes().first(); tops += listOf(num.positionInRoot.y, button.positionInRoot.y) }
        assertEquals("nothing moves up or down: $tops", 1, tops.map { l -> l.map { Math.round(it) } }.distinct().size)
        tea = null; hold = Hold(); temp = null; link = Link.Connecting; c.picture("$dir/10-connecting"); link = Link.Off; c.waitForIdle(); c.onNodeWithText("Connect scale").performClick(); assertEquals(listOf("connect"), did)
    }
    @Test fun `every step, and nothing moves`() = all("tea")
    @Test @Config(qualifiers = "w360dp-h540dp-xhdpi") fun `on a small phone`() = all("tea-small")
    @Test fun `buttons`() {
        c.show { ScalePage(tea, hold, temp, link, { at }, on) }; c.onNodeWithText("Tea").performClick(); tea = Tea(); c.waitForIdle(); c.onNodeWithText("Next").performClick(); c.onNodeWithContentDescription("Time up").performClick(); c.onNodeWithContentDescription("Back").performClick()
        tea = water; c.waitForIdle(); c.onNodeWithContentDescription("Step 2 of 3: Water, 4.2 g leaves").assertExists(); c.onNodeWithText("Tare").performClick(); c.onNodeWithText("Start").performClick(); tea = steep.copy(due = true); c.waitForIdle(); c.onNodeWithContentDescription("Time up").assertDoesNotExist(); c.onNodeWithText("Again").performClick(); c.onNodeWithText("Finish").performClick()
        assertEquals(listOf("tea", "next", "time 1", "back", "tare", "start", "again", "finish"), did)
    }
    @Test fun `a cup put on the fine dial doesn't make it spin`() {
        var seen = 0.0; var goal by mutableDoubleStateOf(0.0); c.mainClock.autoAdvance = false; c.setContent { seen = soften(goal, "leaves", 5.0).value }; c.mainClock.advanceTimeByFrame(); goal = 312.0; repeat(8) { c.mainClock.advanceTimeByFrame(); c.waitForIdle() }; assertTrue("$seen", seen >= 307)
        c.mainClock.advanceTimeBy(2000); assertEquals(312.0, seen, .1)
    }
}
