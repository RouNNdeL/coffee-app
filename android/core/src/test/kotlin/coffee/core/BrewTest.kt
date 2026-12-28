package coffee.core

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class BrewTest {
    private val fresh = Brew(1, "Kenya", 10, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 16, 60, 93, lastMix = 60)
    private fun Brew.on(t: Int) = (1..6).fold(this) { b, _ -> b.scale(t) }
    private fun Brew.f(linked: Boolean = true) = face(0, linked)
    /** A minute between two readings. */ private fun Brew.temps(vararg t: Int) = t.fold(this) { b, x -> b.thermometer(x, (b.kettle.recent.lastOrNull()?.at ?: 0) + 60_000) }
    /** Beans weighed, purged and kept: 15.5 g in, 15.0 g dose. */
    private val dosed = fresh.next().on(1824).tare().on(155).next().on(150).next()

    @Test fun `beans, cup and purge`() {
        val cup = fresh.next().on(1824)
        cup.f().run { assertEquals("182.4", number); assertEquals(Button.Loud, tare); assertFalse(nextOn) }
        assertSame(cup, cup.next())
        val b = cup.tare().on(155)
        b.f().run { assertEquals("15.5", number); assertEquals("Next", next); assertEquals(Button.Quiet, tare); assertEquals("", sub) }
        b.next().f().run { assertEquals("Skip purge", next); assertEquals(Button.None, tare) }
        b.next().on(150).f().run { assertEquals("purge *0.5* g", sub); assertEquals("Next", next) }
        assertEquals(150, dosed.dose); assertEquals(5, dosed.purge); assertEquals(listOf(10L to 155), dosed.used())
    }

    @Test fun `lifting the cup off keeps the weight`() {
        val b = fresh.next().tare().on(155).on(-1820)
        b.f().run { assertEquals("−182.0", number); assertEquals("15.5", kept); assertTrue(dimNumber); assertEquals(0.0, rings[0].value, 0.0); assertEquals(15.5, rings[0].next, 0.0) }; assertEquals(155, b.next().weighed)
        assertEquals(155, b.next().on(-1820).next().dose); assertEquals("purge *0.5* g", b.next().on(150).scale(4).f().sub); assertEquals("15.0", b.next().on(150).on(-1820).f().kept)
        assertNull(fresh.next().tare().on(0).on(-1820).f().kept); assertNull(fresh.next().on(1824).on(-20).f().kept)
        val c = dosed.tare().on(121); assertEquals("12.1", c.on(-4126).f().kept); assertEquals("", c.on(-4126).f().sub); assertEquals("of *18.6* g", dosed.tare().on(0).on(-4126).f().sub)
        c.next().on(1312).on(-4126).f().run { assertEquals("−413", number); assertEquals("131", kept) }
        assertNull(b.on(155).f().kept)
    }

    @Test fun `the number is always the newest reading, on the way down too`() {
        val beans = fresh.next().tare().on(155); val water = dosed.tare().on(121); val ground = generateSequence(dosed) { it.next() }.first { it.step == Step.Ground }.tare().on(148)
        for (b in listOf(beans, beans.next(), water, ground)) listOf(120, 119, 60, 7, -4, -157, -1197, -1820, -940, -3, 24, 150).fold(b) { x, t -> x.scale(t).also { assertEquals("${b.step}", grams(t), it.f().number) } }
        val run = ground.next().pouring(Track(phase = Phase.Running, t0 = 0, pouring = true, level = 223.0)).on(2230)
        for (b in listOf(water.next(), run)) listOf(1900, 600, 3, -20, -4126, 1500).fold(b) { x, t -> x.scale(t).also { assertEquals("${b.step}", "${wholeGrams(t)}".replace('-', '−'), it.f().number) } }
        // the server stays, only the dripper is lifted
        run.pouring(run.track!!.copy(pouring = false, liftedAt = 100.0)).on(1630).f().run { assertEquals("163", number); assertEquals("223", kept); assertEquals("Finish", next) }
    }

    @Test fun `back keeps what was measured until the next tare`() {
        val b = dosed.tare().back()
        assertEquals("Keep 15.0 g", b.f().next); assertEquals(dosed.dose, b.next().dose); assertEquals(Step.Concentrate, b.next().step)
        assertNull(b.tare().dose); assertEquals(emptyList<Pair<Long, Int>>(), b.tare().used())
        val p = fresh.next().tare().on(155).next()
        assertEquals(listOf(10L to 155), p.back().on(155).used()); assertEquals(155, p.back().on(155).next().weighed)
    }

    @Test fun `Next too early, back, and the rest goes on top`() {
        // beans, then the start screen for the grinder
        fresh.next().tare().on(100).back().next().run { assertEquals("10.0", f().number); assertEquals(155, on(155).next().weighed) }
        // the purge forgotten
        fresh.next().tare().on(155).next().next().back().run { assertEquals(Step.Purge, step); assertEquals("15.5", f().number); on(150).next().run { assertEquals(150, dose); assertEquals(listOf(10L to 155), used()) } }
        // concentrate
        val c = dosed.tare().on(121).next().on(122).back(); assertEquals(Step.Concentrate, c.step); assertEquals("12.2", c.on(122).f().number); assertEquals(194, c.on(194).next().concentrate)
        // distilled water in already: it stays mixed
        assertEquals("Keep 131 g", dosed.tare().on(121).next().on(1312).back().f().next)
        // distilled water, with the glass still there, lifted off, or emptied into the kettle and put back
        val w = dosed.tare().on(194).next().on(2000).next().back(); assertEquals(Step.Distilled, w.step); assertEquals("200", w.f().number)
        assertEquals(2450, w.on(2450).next().mixed!!.tenths); assertEquals(2000, w.on(-4126).next().mixed!!.tenths); assertEquals(w.mixed, w.on(3).next().mixed)
        // ground coffee, then a look at the grind
        val g = dosed.next().next().tare().on(100).back(); assertEquals(Step.Heat, g.step); assertEquals(148, g.next().on(148).next().ground)
    }

    @Test fun `every step has a way back, down to the start, and nothing weighed is lost`() {
        val run = Track(phase = Phase.Running, t0 = 5, pouring = true, level = 30.0)
        val pour = dosed.tare().on(194).next().on(2450).next().next().tare().on(148).next().pouring(run)
        for (b in listOf(pour, pour.done(run.copy(phase = Phase.Ended)).copy(savedId = 7))) {
            val way = generateSequence(b) { it.back().takeIf { n -> n.step != it.step } }.toList()
            assertEquals(listOf(b.step, Step.Ground, Step.Heat, Step.Concentrate, Step.Beans, Step.Start), way.map { it.step })
            assertNull(way[1].track); assertNull(way[1].savedId); assertNull(way[1].kettleAt); assertEquals("Keep 14.8 g", way[1].f().next)
            way.last().run { assertEquals(150, dose); assertEquals(148, ground); assertEquals(2450, mixed!!.tenths); assertTrue(live) }
            assertEquals(pour.copy(track = null), generateSequence(way.last()) { it.next() }.first { it.step == Step.Pour })
        }
        assertFalse(pour.done(run).canBack)
    }

    @Test fun `one dose from two bags`() {
        val b = fresh.next().tare().on(90).secondBag(11).on(155)
        assertEquals(listOf(10L to 90, 11L to 65), b.used()); assertEquals(90, b.fromBag(10)); assertEquals(65, b.fromBag(11))
        assertEquals(listOf(10L to 90, 11L to 65), b.next().on(150).next().used())
        assertEquals(emptyList<Pair<Long, Int>>(), fresh.next().on(1824).secondBag(11).used())
    }

    @Test fun `concentrate and distilled water`() {
        val c = dosed.on(4126)
        assertEquals("Same water, 60%", c.f().next)
        assertEquals("of *18.6* g", c.tare().on(0).f().sub)
        assertEquals("*1.0* g over", c.tare().on(196).f().sub)
        val d = c.tare().on(194).next()
        d.f().run { assertEquals("of *245* g", sub); assertEquals("60%", fields[1].value) }
        assertEquals("*5* g over", d.on(2498).f().sub)
        assertEquals(60, d.on(2450).next().mixed!!.strength)
        // too little concentrate: the total stays, a mark shows where the strength is right
        c.tare().on(140).next().f().run { assertEquals("of *235* g", sub); assertEquals(1, fields.size); assertEquals("60%", rings[0].names.values.single()) }
        assertEquals("Keep 245 g", d.on(2450).next().next().tare().on(148).back().back().f().next)
    }

    @Test fun `same water has the strength mixed last, not the one wanted here`() {
        assertEquals(Mixed(2350, 80, true), dosed.copy(lastMix = 80).next().mixed)
        assertFalse(dosed.copy(lastMix = null).f().nextOn)
    }

    @Test fun `another profile changes the water`() {
        val more = Profile(3, listOf(Pour(3.0, 30), Pour(18.0, 90)))
        assertEquals("of *22.2* g", dosed.copy(profile = more).tare().on(0).f().sub.let { it })
        assertEquals(280, dosed.copy(profile = more).need)
    }

    @Test fun `kettle goes up, then down to the target`() {
        val h = dosed.next().temps(22, 60, 95, 94)
        assertEquals("cooling", h.f().sub)
        assertEquals("heating", dosed.next().temps(22, 60, 59, 61).f().sub)
        assertEquals("heating", dosed.next().temps(22, 60, 98, 99).f().sub)
        val c = dosed.next().temps(98, 99, 98, 95)
        assertEquals("ready", c.temps(93).f().sub); assertEquals("ready", c.temps(92).f().sub)
        assertEquals("*3°* under", c.temps(92, 91, 90).f().sub)
        assertEquals("heating", c.temps(90, 91).f().sub); assertEquals("ready", c.temps(90, 91, 92, 93).f().sub)
        assertEquals("ready", c.temps(90, 91, 92, 93, 92).f().sub)
        dosed.next().f().run { assertEquals("93", number); assertEquals("target, no thermometer", sub) }
        assertEquals("target, no thermometer", c.temps(93).thermometer(null, 0).f().sub)
    }

    @Test fun `the kettle beside the ground coffee`() {
        fun f(vararg t: Int) = dosed.next().temps(*t).next().f()
        f(98, 99, 98, 95).run { assertEquals(Warm(95, "cooling", false), warm); assertEquals(2, rings.size); assertEquals(95.0, rings[1].value, 0.0); assertEquals(listOf(93.0), rings[1].marks); assertTrue(fields.isEmpty()) }
        assertEquals(Warm(93, "ready", true), f(98, 99, 98, 93).warm); assertEquals(Warm(90, "*3°* under", false), f(98, 99, 98, 90).warm); assertEquals(Warm(60, "heating", false), f(22, 60).warm)
        dosed.next().next().f().run { assertNull(warm); assertEquals(1, rings.size) }
        assertEquals("the same ring as while heating", dosed.next().temps(98, 99, 98, 95).f().rings[0], f(98, 99, 98, 95).rings[1])
    }
    @Test fun `alerts at the boil, a degree before the target, and at it`() {
        fun alerts(target: Int, vararg t: Int): List<Pair<Int, Alert>> { var k = Kettle(); return t.withIndex().mapNotNull { (i, x) -> val n = k.read(x, target, i * 60_000L); val a = n.alert(k, target); k = n; a?.let { x to it } } }
        assertEquals(listOf(100 to Alert.Boil, 97 to Alert.Near, 96 to Alert.Ready), alerts(96, 22, 60, 99, 100, 100, 99, 100, 99, 98, 97, 98, 97, 96, 95))
        assertEquals("a boil that only reads 99", listOf(97 to Alert.Near, 96 to Alert.Ready), alerts(96, 22, 98, 99, 98, 97, 96))
        assertEquals("past both at once", listOf(100 to Alert.Boil, 93 to Alert.Ready), alerts(93, 100, 99, 97, 93))
        assertEquals("not on the way up", listOf(100 to Alert.Boil), alerts(80, 22, 79, 80, 81, 100))
    }
    /** The readings of 27 December: a reading a second, jumping by up to 11 degrees while the kettle heats, lost for 8 seconds, at 100 °C, and the probe taken out at 95. */
    private fun real(target: Int): Pair<List<Pair<Int, Alert>>, Kettle> {
        val p = Record.points(javaClass.getResource("/kettle.txt")!!.readText()); var k = Kettle(); val out = mutableListOf<Pair<Int, Alert>>()
        for (s in 170..380) { if (s == 223) k = k.read(null, target, s * 1000L); if (s in 223..234) continue
            val t = p.last { it.first <= s * 10 + 5 }.second; val n = k.read(t, target, s * 1000L); n.alert(k, target)?.let { out += s to it }; k = n }
        return out to k
    }
    @Test fun `a kettle that heats with jumping readings`() {
        for (target in 84..98) { val (alerts, k) = real(target); assertEquals("$target", 95, k.now); assertEquals("$target", 283 to Alert.Boil, alerts.first())
            assertEquals("$target", when { target < 94 -> listOf(Alert.Boil); target == 94 -> listOf(Alert.Boil, Alert.Near); else -> Alert.entries }, alerts.map { it.second }) }
        assertEquals(listOf(283 to Alert.Boil, 339 to Alert.Near, 357 to Alert.Ready), real(96).first)
    }
    @Test fun `how long it boils`() {
        fun boils(vararg t: Pair<Double, Int>): List<Boolean> { var k = Kettle(); return t.map { (s, x) -> k = k.read(x, 93, (s * 1000).toLong()); k.boils((s * 1000).toLong()) } }
        // as recorded on 27 and 28 December
        assertEquals(listOf(false, true, true, true, true, true, true, true, false), boils(0.0 to 99, 1.0 to 100, 1.4 to 98, 1.9 to 100, 7.0 to 100, 8.0 to 99, 9.0 to 99, 10.0 to 100, 13.0 to 99))
        assertFalse(Kettle().read(100, 93, 0).read(null, 93, 1000).boils(1000))
    }
    /** A second between two readings. */
    private fun Brew.each(vararg t: Int) = t.fold(this) { b, x -> b.thermometer(x, (b.kettle.recent.lastOrNull()?.at ?: 0) + 1000) }
    @Test fun `a probe taken out of the kettle doesn't change the water's temperature`() {
        fun saved(b: Brew) = b.next().next().pouring(Track()).pouring(Track(phase = Phase.Running, t0 = 5)).kettleAt
        val h = dosed.next().each(99, 100, *IntArray(48) { 100 - it / 8 }); assertEquals(95, h.kettle.now)
        val out = h.each(94, 92, 91, 89, 88, 86, 85, 83, 82, 80, 79, 78, 76, 75, 74, 73, 72, 71); assertEquals(95, out.kettle.now); assertEquals(95, saved(out)); assertEquals("cooling", out.f().sub)
        assertEquals("until it's as warm as the room", 95, saved(out.each(*IntArray(200) { 70 - it / 4 })))
        assertEquals("the thermometer is switched off", 95, saved(out.thermometer(null, 99_000)))
        assertEquals("lost with the probe in the water: not measured", null, saved(h.thermometer(null, 99_000)))
        assertEquals("a slow probe", 95, saved(h.each(*IntArray(60) { 95 - it / 3 })))
        assertEquals("a quick probe", 95, saved(h.each(92, 86, 79, 71)))
        assertEquals("back in the water", 91, out.each(74, 80, 86, 90, 91, 91).kettle.now)
        assertEquals("cold water added", 80, h.each(92, 88, 84, 82, 81, *IntArray(12) { 80 }).kettle.now)
        assertEquals("a kettle that cools fast is still the kettle", 85, h.each(*IntArray(100) { 95 - it / 10 }, 85).kettle.now)
    }
    @Test fun `the kettle's temperature is saved when pouring starts, but only if it was measured`() {
        fun start(b: Brew) = b.pouring(Track()).pouring(Track(phase = Phase.Running, t0 = 5))
        val cooled = dosed.next().temps(98, 99, 95, 91).next().next()
        assertEquals(91, start(cooled).kettleAt); assertEquals(93, start(cooled).target)
        assertEquals(91, start(cooled).temps(89).pouring(Track(phase = Phase.Running, t0 = 5)).kettleAt)
        assertNull(start(dosed.next().temps(22, 60).next().next()).kettleAt)
        assertNull(start(dosed.next().next().next()).kettleAt)
    }

    @Test fun `ground coffee can be weighed or skipped`() {
        val g = dosed.next().next()
        assertEquals("Skip", g.f().next); assertNull(g.next().ground); assertEquals(150, g.next().pourDose)
        assertEquals("*15.0* g beans", g.tare().on(148).f().sub); assertEquals(148, g.tare().on(148).next().pourDose)
        assertEquals("pour to *44* g", g.tare().on(148).next().f().sub)
    }

    @Test fun `texts while pouring`() {
        val b = dosed.next().next().next(); val run = Track(phase = Phase.Running, t0 = 0, pouring = true, level = 30.0)
        fun f(t: Track, at: Double, g: Int) = b.pouring(t).on(g).face((at * 1000).toLong(), true)
        f(run, 6.0, 300).run { assertEquals("30", number); assertEquals("of *45* g", sub); assertTrue(dimSecond); assertFalse(dimNumber); assertEquals("0:06", fields[0].value) }
        assertEquals("*7* g over", f(run, 9.0, 520).sub)
        val wait = run.copy(pouring = false, level = 46.0, stops = listOf(9.0), totals = listOf(46.0))
        f(wait, 20.0, 460).run { assertEquals("next *90* g", sub); assertEquals("*10*s to next pour", second); assertTrue(dimNumber); assertFalse(dimSecond) }
        f(wait, 33.0, 460).run { assertEquals("*33*s so far", second); assertFalse(dimNumber); assertTrue(dimSecond) }
        val end = wait.copy(starts = listOf(0.0, 35.0, 66.0), stops = listOf(9.0, 45.0, 98.0), totals = listOf(46.0, 90.0, 226.0), level = 226.0)
        f(end, 120.0, 2260).run { assertEquals("poured", sub); assertEquals("*2:00*min", second); assertNull(next) }
        b.pouring(run.copy(lost = true)).face(49_000, false).run { assertEquals("scale lost, connecting", sub); assertEquals("Finish", next); assertEquals("*0:49*min", second) }
    }

    @Test fun `no scale`() {
        assertEquals("Connect scale", fresh.next().f(false).next); assertEquals("Connecting", fresh.next().face(0, false, true).next)
        assertEquals("target, no thermometer", dosed.next().f(false).sub)
    }

    @Test fun `summary lines`() {
        val l = listOf(Poured(0.0, 10.0, 460), Poured(35.0, 45.5, 900), Poured(66.0, 98.4, 2260))
        assertEquals(listOf("35", "31", "69"), pourLines(Profile.defaults[0], l, 135.0).map { it.time }); assertEquals(listOf(46, 90, 226), pourLines(Profile.defaults[0], l, 135.0).map { it.grams })
        assertEquals("4.6", pourLines(Profile.defaults[0], l, 135.0)[0].flow)
        assertEquals("1:06", pourLines(Profile(1, listOf(Pour(3.0, 30, true), Pour(6.0, 60, true))), l, 135.0)[1].time)
    }

    @Test fun `only a brew with something weighed goes on after leaving`() {
        assertFalse(fresh.live); assertFalse(fresh.busy); assertTrue(fresh.next().busy); assertFalse(fresh.next().live); assertFalse(dosed.copy(step = Step.Done).busy); assertFalse(fresh.next().on(1824).live); assertTrue(fresh.next().tare().on(80).live); assertTrue(dosed.back().live)
        val start = fresh.next().tare().on(80).back(); assertEquals(Step.Start, start.step); assertTrue(start.live); assertEquals(listOf(10L to 80), start.used()); assertFalse(fresh.next().on(1824).back().live)
    }

    @Test fun `every step survives being written to disk`() {
        val all = generateSequence(dosed) { it.next().takeIf { n -> n.step != it.step } }.toList() + fresh.next().tare().on(90).secondBag(11) + dosed.temps(99, 98).pouring(Track(phase = Phase.Running, t0 = 5))
        all.forEach { assertEquals(it, Json.decodeFromString<Brew>(Json.encodeToString(Brew.serializer(), it))) }
        assertEquals(listOf(Step.Concentrate, Step.Heat, Step.Ground, Step.Pour), all.take(4).map { it.step })
    }
}
