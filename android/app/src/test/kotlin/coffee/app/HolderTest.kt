package coffee.app

import androidx.room.Room
import coffee.app.ble.*
import coffee.app.brew.*
import coffee.app.data.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.time.LocalDate

/** Whole brews with a made-up scale, in fast-forward. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HolderTest {
    @get:Rule val dir = TemporaryFolder()

    private inner class Kitchen(private val t: TestScope) {
        val base = 1_790_000_000_000L; val now = { base + t.testScheduler.currentTime }
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), Db::class.java).allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        val bg = t.backgroundScope
        val repo = Repo(db, bg, now); val dot = FakeDot(bg, now); val bbq = FakeThermo()
        val file = File(dir.root, "brew.json"); val alerts = mutableListOf<Alert>(); var quiet = 0; var undone = 0; val saved = mutableListOf<BrewRow>()
        var life = CoroutineScope(bg.coroutineContext + SupervisorJob(bg.coroutineContext[Job]))
        lateinit var scale: Scale; lateinit var splitter: Splitter; lateinit var thermo: Thermometer; lateinit var cooling: CoolingHolder; val cooled = mutableListOf<Int>(); val tea = MutableStateFlow(false)
        fun make(): BrewHolder { scale = Scale(dot, life, now); splitter = Splitter(repo, scale, life); thermo = Thermometer(bbq, life); return BrewHolder(repo, scale, thermo, file, life, now, { saved += it }, { alerts += it }, { quiet++ }, { undone++ }).also { cooling = CoolingHolder(thermo, it.brew, tea, { repo.library.value.settings.drink }, life, now) { t -> cooled += t } } }
        var h = make(); var coffee = 0L; var bag = 0L
        val b get() = h.brew.value!!

        suspend fun open(grams: Int = 2500) {
            repo.prepare(); coffee = repo.addCoffee(Coffee(name = "Kenya"), grams, LocalDate.of(2026, 9, 1), null)!!
            bag = repo.library.first { it.coffee(coffee)?.large != null }.coffee(coffee)!!.large!!.id
            assertTrue(h.open(coffee)); wait(1.0)
        }
        fun wait(s: Double) { t.testScheduler.advanceTimeBy((s * 1000).toLong()); t.testScheduler.runCurrent() }
        fun put(g: Double, s: Double = 1.5) { dot.load = g; wait(s) }
        fun next(s: Double = .5) { h.next(); wait(s) }
        fun tare() { h.tare(); wait(1.0) }
        fun pour(by: Double) { repeat((by / .5).toInt()) { dot.load += .5; wait(.1) } }
        fun toHeat() {
            next(); put(182.0); tare(); put(197.5); next(); put(197.0); next()
            put(400.0); tare(); put(419.0); next(); put(645.0); next()
            assertEquals(Step.Heat, b.step); assertEquals(150, b.dose)
        }
        fun toPour() { toHeat(); next(); put(180.0); tare(); put(194.8); next(); put(520.0, 4.0); assertEquals(Step.Pour, b.step) }
        /** Until the clock of the pour shows [s]. */
        fun until(s: Double) { while ((now() - b.track!!.t0) / 1000.0 < s) wait(.1) }
        suspend fun row() = repo.library.first { it.brews.isNotEmpty() }.brews.first()
        fun restart() { life.cancel(); dot.stop(); life = CoroutineScope(bg.coroutineContext + SupervisorJob(bg.coroutineContext[Job])); h = make(); h.resume(); wait(1.0) }
    }
    private fun kitchen(f: suspend Kitchen.() -> Unit) = runTest { Kitchen(this).run { try { f() } finally { db.close() } } }

    /** A whole brew. The probe lies beside the kettle at its end. */
    private suspend fun Kitchen.finished() { bbq.there = true; open(); toPour(); probe(40, 28, 12); pour(45.0); until(33.0); next(1.0); assertEquals(Step.Done, b.step); assertFalse(cooling.cooling.value!!.hot) }
    private fun Kitchen.probe(from: Int, to: Int, s: Int) { for (i in 1..s) { bbq.temp(from + (to - from) * i / s); wait(1.0) } }
    @Test fun `the thermometer goes into the coffee`() = kitchen {
        finished(); h.leave(); probe(28, 26, 90); assertEquals("longer than otherwise", Link.On, thermo.link.value); probe(26, 72, 8); assertTrue(cooling.cooling.value!!.hot); probe(72, 61, 900); assertTrue(cooled.isEmpty()); assertEquals(Link.On, thermo.link.value)
        repo.settings { it.copy(drink = 55) }; repo.library.first { it.settings.drink == 55 }; probe(61, 56, 400); assertTrue(cooled.isEmpty()); probe(56, 54, 100); assertEquals("once", listOf(55), cooled); assertNull(cooling.cooling.value); wait(61.0); assertEquals(Link.Off, thermo.link.value); assertEquals("nothing is saved", 1, repo.library.value.brews.size)
    }
    @Test fun `it isn't put into the coffee`() = kitchen { finished(); h.leave(); probe(28, 24, 122); assertNull(cooling.cooling.value); wait(61.0); assertEquals(Link.Off, thermo.link.value); assertTrue(cooled.isEmpty()) }
    @Test fun `going back to the pour`() = kitchen {
        finished(); h.back(); wait(1.0); assertNull(cooling.cooling.value); h.next(); wait(1.0)
        h.stop(false); wait(1.0); assertNull(cooling.cooling.value)
    }
    @Test fun `the next brew's kettle isn't coffee`() = kitchen { finished(); h.leave(); wait(5.0); assertNotNull(cooling.cooling.value); assertTrue(h.open(coffee)); wait(1.0); assertNull(cooling.cooling.value); probe(28, 95, 10); assertNull(cooling.cooling.value); assertTrue(cooled.isEmpty()) }
    @Test fun `tea water needs it more`() = kitchen { finished(); tea.value = true; wait(1.0); assertNull(cooling.cooling.value) }
    @Test fun `without a thermometer nothing waits for coffee to cool`() = kitchen { open(); toPour(); pour(45.0); until(33.0); next(1.0); assertEquals(Step.Done, b.step); assertNull(cooling.cooling.value) }

    private suspend fun Kitchen.boil() { bbq.there = true; open(); toHeat(); listOf(98, 99).forEach { bbq.temp(it); wait(1.0) }; assertFalse(h.ringing.value); reads(100); assertTrue(h.ringing.value); assertEquals(listOf(Alert.Boil), alerts) }
    private fun Kitchen.reads(vararg t: Int) = t.forEach { bbq.temp(it); wait(1.0) }
    @Test fun `the boil rings until it's over`() = kitchen { boil(); listOf(98, 100, 99, 99, 100, 99, 99).forEach { reads(it); assertTrue(h.ringing.value) }; reads(99); assertFalse(h.ringing.value); assertEquals(1, quiet)
        reads(100); assertFalse("once is enough", h.ringing.value); assertEquals(listOf(Alert.Boil), alerts) }
    @Test fun `the boil rings until it's dismissed`() = kitchen { boil(); h.dismiss(); assertFalse(h.ringing.value); assertEquals(1, quiet); reads(100, 100, 100); assertFalse(h.ringing.value); h.dismiss(); assertEquals(1, quiet); assertEquals(listOf(Alert.Boil), alerts) }
    @Test fun `whoever goes on has heard the boil`() = kitchen { boil(); next(); assertEquals(Step.Ground, b.step); assertFalse(h.ringing.value); assertEquals(1, quiet) }
    @Test fun `begun and forgotten`() = kitchen { open(); next(); wait(3500.0); assertTrue(b.busy); assertFalse(b.live); wait(110.0); assertNull(h.brew.value); wait(61.0); assertEquals(Link.Off, scale.link.value) }
    @Test fun `a brew with something weighed stays`() = kitchen { open(); next(); put(182.0); tare(); put(197.5); wait(7200.0); assertTrue(b.live); assertEquals(Link.On, scale.link.value) }
    @Test fun `no brew, no ringing`() = kitchen { boil(); h.stop(false); assertFalse(h.ringing.value); assertEquals(1, quiet) }
    @Test fun `a kettle that keeps it at 100, and nobody there`() = kitchen { boil(); repeat(295) { reads(100) }; assertTrue(h.ringing.value); repeat(8) { reads(100) }; assertFalse(h.ringing.value) }
    @Test fun `a whole brew, from the bag to the summary`() = kitchen {
        bbq.there = true; open(); toHeat()
        listOf(60, 98, 99).forEach { bbq.temp(it); wait(20.0) }; assertEquals(emptyList<Alert>(), alerts); listOf(100, 99, 100, 99, 97, 96, 95).forEach { bbq.temp(it); wait(20.0) }; assertEquals(listOf(Alert.Boil), alerts); assertEquals(93, b.target)
        listOf(94, 95, 94).forEach { bbq.temp(it); wait(20.0) }; assertEquals("once", listOf(Alert.Boil, Alert.Near), alerts); bbq.temp(93); wait(20.0); bbq.temp(92); wait(1.0); assertEquals(listOf(Alert.Boil, Alert.Near, Alert.Ready), alerts)
        // the probe is taken out for pouring
        listOf(90, 87, 85, 82, 80, 77, 75, 73, 71).forEach { bbq.temp(it); wait(1.0) }; assertEquals(92, b.kettle.now); assertEquals(3, alerts.size)
        next(); put(180.0); tare(); put(194.8); next(); put(520.0, 4.0)
        assertEquals(148, b.pourDose); assertEquals(Phase.Armed, b.track!!.phase); assertEquals("0", b.face(now(), true).number)
        pour(45.0); until(33.0); pour(44.0); until(64.0); pour(134.0); until(125.0); dot.load = 0.0; wait(4.0)
        assertEquals(Step.Done, b.step); val r = row()
        assertEquals(listOf(45, 89, 223), r.pours.map { it.tenths / 10 }); assertEquals(125.0, r.seconds, 1.0); assertFalse(r.atLeast)
        assertEquals(92, r.kettle); assertEquals(148, r.ground); assertEquals(5, r.purge); assertEquals(1, saved.size)
        assertEquals(2345, repo.library.first { it.bag(bag)!!.usedTenths > 0 }.bag(bag)!!.leftTenths)
        val rec = db.rows().record(r.id)!!.record; val w = Record.points(rec.weight); val c = Record.points(rec.temperature); assertEquals(listOf(60, 98, 99), c.map { it.second }.take(3)); assertEquals(71, c.last().second); assertEquals(2230.0, w.dropLast(1).last().second.toDouble(), 5.0)
        assertTrue("${rec.marks}", rec.marks.map { it.what }.containsAll(listOf("scale on", "thermometer on", "tare", "Heat", "Pour", "ready for water", "first water", "Done"))); assertTrue("${rec.weight.length} letters", rec.weight.length in 1000..20_000)
        val poured = rec.marks.last { it.what == "first water" }.at; assertEquals("45 g in the first ten seconds", 450.0, w.last { it.first <= poured + 150 }.second.toDouble(), 6.0)
        assertEquals(rec, db.copy().records.single().record); val all = db.copy(); db.restore(all); assertEquals(all, db.copy())
        assertEquals(1, dot.stage); h.leave(); assertNull(h.brew.value); assertFalse(file.exists()); assertFalse(File(file.path + ".record").exists())
        repo.delete(r.id, true); assertNull("gone with its brew", db.rows().record(r.id))
        assertEquals(Link.On, dot.link.value); wait(61.0); assertEquals(Link.Off, dot.link.value)
    }

    @Test fun `another profile in the middle of the pour`() = kitchen {
        val (steps, free) = Profile.defaults; open(); h.profile(free); toPour(); assertEquals("", b.face(now(), true).sub); pour(45.0); wait(3.0); assertEquals("poured", b.face(now(), true).sub)
        h.profile(steps); assertEquals("next *89* g", b.face(now(), true).sub); until(33.0); pour(20.0); assertEquals("of *89* g", b.face(now(), true).sub)
        h.profile(free); assertEquals("", b.face(now(), true).sub); assertEquals(2, b.track!!.starts.size); h.profile(steps); restart(); wait(1.0); assertEquals(steps, b.profile); assertEquals("89", b.face(now(), true).sub.split('*')[1])
        pour(24.0); until(64.0); pour(134.0); until(125.0); dot.load = 0.0; wait(4.0)
        val r = row(); assertEquals(steps, r.profile); assertEquals(listOf(45, 89, 223), r.pours.map { it.tenths / 10 }); assertTrue(db.rows().record(r.id)!!.record.marks.any { it.what == "profile Free pour" }); assertEquals("the next one starts with it", steps, repo.library.first { it.brews.isNotEmpty() }.start(coffee)!!.profile)
    }
    @Test fun `another profile when its first targets are long passed`() = kitchen {
        val (steps, free) = Profile.defaults; open(); h.profile(free); toPour(); pour(130.0); wait(3.0); h.profile(steps); assertEquals(steps, b.profile); assertEquals("next *222* g", b.face(now(), true).sub); restart(); wait(1.0); assertEquals("next *222* g", b.face(now(), true).sub)
        h.back(); wait(1.0); assertNull("a new pour has all of them", b.plan); next(); assertEquals("pour to *44* g", b.face(now(), true).sub)
    }
    @Test fun `a lost scale and a restart are in the record`() = kitchen {
        open(); toHeat(); dot.reason = 8; dot.inRange = false; wait(3.0); dot.inRange = true; wait(2.0); wait(12.0); restart(); next(); put(180.0); tare(); put(194.8); next(); put(520.0, 4.0); pour(45.0); until(33.0); pour(44.0); until(64.0); pour(134.0); until(125.0); dot.load = 0.0; wait(4.0)
        val m = db.rows().record(row().id)!!.record.marks; val lost = m.indexOfFirst { it.what == "scale looking, 8" }; assertTrue("$m", lost > 0); assertEquals("scale on", m[lost + 1].what); assertEquals(30.0, m[lost + 1].at - m[lost].at + 0.0, 5.0)
        assertTrue("$m", m.any { it.what == "restart, Heat" })
    }
    @Test fun `putting the dripper on doesn't start the brew`() = kitchen {
        open(); toHeat(); next(); next(.2)   // straight on without weighing the ground coffee
        put(700.0, 5.0); assertEquals(Phase.Armed, b.track!!.phase); assertEquals(2, dot.stage)
        put(880.0, 5.0); assertEquals(Phase.Armed, b.track!!.phase); assertEquals(2, dot.stage); assertEquals("0", b.face(now(), true).number)
        pour(46.0); assertEquals(Phase.Running, b.track!!.phase); assertEquals("46", b.face(now(), true).number)
    }

    @Test fun `the scale goes out of range in the middle of a pour`() = kitchen {
        open(); toPour(); pour(45.0); until(33.0); pour(20.0); dot.inRange = false; wait(.5)
        assertTrue(b.track!!.lost); assertEquals("scale lost, connecting", b.face(now(), false).sub)
        dot.load += 24; wait(6.0); dot.inRange = true; wait(3.0); assertFalse(b.track!!.lost)
        until(64.0); pour(136.0); until(120.0); dot.load = 0.0; wait(4.0)
        assertEquals(listOf(45, 89, 225), row().pours.map { it.tenths / 10 })
    }

    @Test fun `finished without the scale`() = kitchen {
        open(); toPour(); pour(45.0); until(33.0); dot.inRange = false; wait(2.0); next(1.0)
        assertTrue(row().atLeast); assertEquals(450, row().tenths)
    }

    @Test fun `the app is closed by Android during a pour and opened again`() = kitchen {
        open(); toPour(); pour(45.0); until(33.0); pour(20.0); val t0 = b.track!!.t0; wait(1.5); restart()
        assertEquals(t0, b.track!!.t0); pour(24.0); until(64.0); pour(136.0); until(120.0); dot.load = 0.0; wait(4.0)
        assertEquals(listOf(45, 89, 225), row().pours.map { it.tenths / 10 }); assertEquals(1, repo.library.value.brews.size)
    }

    @Test fun `closed while weighing, everything measured is still there`() = kitchen {
        open(); toHeat(); val was = b; wait(1.5); restart(); assertEquals(was.dose, b.dose); assertEquals(was.mixed, b.mixed); assertEquals(Step.Heat, b.step)
    }

    @Test fun `a pour that started by itself, back, and once more`() = kitchen {
        open(); toPour(); pour(5.0); assertEquals(Phase.Running, b.track!!.phase); h.back(); wait(2.0)
        assertEquals(Step.Ground, b.step); assertNull(b.track); assertEquals(1, dot.stage); assertEquals("Keep 14.8 g", b.face(now(), true).next); assertEquals(150, b.dose)
        put(700.0, 3.0); assertEquals(Step.Ground, b.step); next(4.0); assertEquals(Phase.Armed, b.track!!.phase); assertEquals("0", b.face(now(), true).number)
        pour(45.0); until(33.0); pour(44.0); until(64.0); pour(134.0); until(120.0); dot.load = 0.0; wait(4.0)
        val r = row(); assertEquals(listOf(45, 89, 223), r.pours.map { it.tenths / 10 }); assertEquals(120.0, r.seconds, 1.0); assertEquals(150, r.dose); assertEquals(148, r.ground)
        assertEquals(1, repo.library.value.brews.size)
    }

    @Test fun `a brew that ended by itself is taken back from the summary`() = kitchen {
        open(190); toPour(); pour(8.0); dot.load = 0.0; wait(25.0); assertEquals(Step.Done, b.step); assertNotNull(h.askEmpty.value); row()
        h.back(); wait(1.0); assertEquals(Step.Ground, b.step); assertEquals(148, b.ground); assertNull(h.last.value); assertNull(h.askEmpty.value); assertEquals(1, undone)
        repo.library.first { it.brews.isEmpty() && it.bag(bag)!!.usedTenths == 0 }; assertNull(repo.library.value.bag(bag)!!.emptied); assertTrue(db.rows().draws().isEmpty())
        wait(70.0); assertEquals(Link.On, dot.link.value)
        put(520.0); next(4.0); pour(45.0); until(33.0); pour(44.0); until(64.0); pour(134.0); until(120.0); dot.load = 0.0; wait(4.0)
        assertEquals(2230, row().tenths); assertEquals(1, repo.library.value.brews.size); assertEquals(35, repo.library.first { it.bag(bag)!!.usedTenths > 0 }.bag(bag)!!.leftTenths)
    }

    @Test fun `back before the pour puts the scale back to weighing`() = kitchen {
        open(); toPour(); h.back(); wait(2.0); assertEquals(Step.Ground, b.step); assertEquals(1, dot.stage); assertEquals(148, b.ground)
    }

    @Test fun `a tare the scale doesn't answer changes nothing`() = kitchen {
        open(); next(); put(182.0); dot.deaf = true; tare(); wait(2.0); assertFalse(b.tared); assertEquals("182.0", b.face(now(), true).number)
        dot.deaf = false; tare(); assertTrue(b.tared)
    }

    @Test fun `stopped, with and without using the beans`() = kitchen {
        open(); toHeat(); h.stop(false); wait(1.0); assertEquals(2500, repo.library.value.bag(bag)!!.leftTenths); assertNull(h.brew.value)
        assertTrue(h.open(coffee)); wait(1.0); toHeat(); h.stop(true); wait(1.0)
        assertEquals(2345, repo.library.first { it.bag(bag)!!.usedTenths > 0 }.bag(bag)!!.leftTenths); assertTrue(repo.library.value.brews.isEmpty())
    }

    @Test fun `only one brew at a time`() = kitchen {
        open(); val other = repo.addCoffee(Coffee(name = "Brazil"), 2500, null, null)!!; repo.library.first { it.coffee(other)?.large != null }
        assertTrue(h.open(other)); assertTrue(h.open(coffee)); toHeat(); assertFalse(h.open(other)); assertEquals(coffee, b.coffeeId)
    }

    @Test fun `asks about a bag with next to nothing left`() = kitchen {
        open(190); toPour(); pour(45.0); until(33.0); pour(44.0); until(64.0); pour(134.0); until(120.0); dot.load = 0.0; wait(4.0)
        assertEquals(bag, h.askEmpty.value!!.id); h.answerEmpty(true); wait(.5); assertNotNull(repo.library.first { it.bag(bag)!!.emptied != null })
    }

    @Test fun `the scale stays while a bag is split right after a brew`() = kitchen {
        open(); h.leave(); wait(20.0); splitter.start(repo.library.value.bag(bag)!!); wait(70.0); assertEquals(Link.On, dot.link.value)
        splitter.stop(); wait(50.0); assertEquals(Link.On, dot.link.value); wait(15.0); assertEquals(Link.Off, dot.link.value)
    }
    @Test fun `a scale connected by hand after a brew stays`() = kitchen {
        open(); h.leave(); wait(20.0); scale.connect(); wait(70.0); assertEquals(Link.On, dot.link.value)
    }
    @Test fun `an open summary doesn't keep the scale`() = kitchen {
        open(); toPour(); pour(45.0); until(33.0); next(1.0); assertEquals(Step.Done, b.step); wait(50.0); assertEquals(Link.On, dot.link.value); wait(15.0); assertEquals(Link.Off, dot.link.value); assertEquals(Step.Done, b.step)
        h.back(); wait(2.0); assertEquals(Step.Ground, b.step); assertEquals(Link.On, dot.link.value); wait(70.0); assertEquals(Link.On, dot.link.value)
    }
    @Test fun `a small bag can't be saved while the scale is lost`() = kitchen {
        open(); h.leave(); splitter.start(repo.library.value.bag(bag)!!); wait(1.0); put(3.6, 3.0); put(53.9, 3.0); assertTrue(splitter.state.value!!.canSave)
        dot.inRange = false; wait(1.0); assertFalse(splitter.state.value!!.canSave); dot.inRange = true; wait(2.0); assertTrue(splitter.state.value!!.canSave); assertEquals(503, splitter.state.value!!.shown)
    }
    @Test fun `a first brew on an Aeropress has no pour targets`() = kitchen {
        repo.prepare(); repo.settings { it.copy(brewers = listOf(Brewer.Aeropress)) }; repo.library.first { it.settings.brewers.size == 1 }
        open(); assertEquals(Brewer.Aeropress, b.brewer); assertTrue(b.profile.free)
    }
    @Test fun `leaving before the brew is saved doesn't lose it`() = kitchen {
        open(); toPour(); pour(45.0); until(33.0); h.next(); assertEquals(Step.Done, b.step); assertNull(b.savedId); h.leave(); wait(1.0)
        assertEquals(1, repo.library.value.brews.size); assertNull(h.brew.value); assertFalse(file.exists())
    }

    @Test fun `nothing but the known commands goes to the scale`() = kitchen {
        open(); toPour(); pour(45.0); h.next(); wait(3.0)
        val names = dot.written.map { "${it.op} ${it.cmd} " + it.payload.joinToString("") { b -> "%02x".format(b) } }.toSet()
        assertEquals(setOf("2 5 ", "2 8 ", "3 13 0000", "3 2 03", "3 4 0400000094", "3 4 0200000000", "3 8 0200", "3 8 0201", "3 8 0202"), names)
        assertThrows(IllegalArgumentException::class.java) { runBlocking { Scale(dot, CoroutineScope(Dispatchers.Unconfined)).send(Dot.frame(3, 0x0B, byteArrayOf(1))) } }
    }
}
