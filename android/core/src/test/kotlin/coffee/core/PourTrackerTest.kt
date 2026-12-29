package coffee.core

import org.junit.Assert.*
import org.junit.Test

class PourTrackerTest {
    private val mine = Profile.defaults[0]

    /** A made-up scale: 10 readings a second. */
    private inner class Sim(profile: Profile = mine, dose: Int = 150) {
        val p = PourTracker(profile, dose); var at = 1_000_000L; var w = 0.0; var rearm = false
        fun read(g: Double = w) { at += 100; if (p.weight(at, Math.round(g * 10).toInt())) rearm = true; p.tick(at) }
        fun wait(s: Double) = repeat((s * 10).toInt()) { read() }
        fun until(t: Double) { while (p.seconds(at) < t && p.track.phase == Phase.Running) read() }
        fun pour(to: Double, rate: Double = 5.0) { while (w < to) { w = minOf(to, w + rate / 10); read() } }
        fun start(to: Double) { wait(1.0); w = .6; read(); p.stage(at, 3, null); pour(to) }
        fun lift(s: Double) = repeat((s * 10).toInt()) { read(-420.0) }
        val totals get() = p.poured.map { it.tenths / 10 }
    }

    @Test fun `three pours`() = Sim().run {
        start(46.0); until(35.0); pour(90.0); until(66.0); pour(226.0); until(130.0); lift(3.0)
        assertEquals(listOf(46, 90, 226), totals)
        assertEquals(130.0, p.track.ended!!.seconds, .6); assertEquals(2260, p.track.ended!!.tenths); assertFalse(p.track.ended!!.atLeast)
        assertEquals(35.0, p.poured[1].start, .8)
    }

    @Test fun `a short stop and a top-up are one pour`() = Sim().run {
        start(30.0); wait(4.0); pour(46.0); until(35.0); pour(90.0)
        wait(3.0); assertEquals(listOf(46, 90), totals)
    }

    @Test fun `a fourth pour is kept, and a knock isn't one`() = Sim().run {
        start(45.0); until(33.0); pour(90.0); until(64.0); pour(224.0); wait(9.0)
        repeat(3) { read(260.0) }; wait(4.0); assertEquals(3, totals.size)
        pour(283.0); wait(9.0); lift(3.0)
        assertEquals(listOf(45, 90, 224, 283), totals)
    }

    @Test fun `lifting to swirl after the bloom doesn't end the brew`() = Sim().run {
        start(45.0); until(25.0); lift(8.0); assertEquals(450, p.shownTenths); assertEquals(Phase.Running, p.track.phase)
        wait(3.0); pour(90.0); until(66.0); pour(226.0); wait(20.0); lift(3.0)
        assertEquals(listOf(45, 90, 226), totals); assertEquals(Phase.Ended, p.track.phase)
    }

    @Test fun `lifted early for good ends at the moment of the lift`() = Sim().run {
        start(45.0); until(33.0); pour(90.0); until(50.0); lift(19.0); assertNull(p.track.ended); lift(3.0)
        assertEquals(50.0, p.track.ended!!.seconds, .6); assertEquals(listOf(45, 90), totals)
    }

    @Test fun `the scale drops out and comes back`() = Sim().run {
        start(45.0); until(33.0); pour(70.0); p.lost(at); assertEquals(700, p.shownTenths)
        at += 6000; w = 90.0; wait(5.0); assertFalse(p.track.lost); assertEquals(listOf(45, 90), totals)
        until(66.0); pour(226.0); wait(20.0); lift(3.0); assertEquals(listOf(45, 90, 226), totals); assertFalse(p.track.ended!!.atLeast)
    }

    @Test fun `finishing without the scale says at least`() = Sim().run {
        start(45.0); until(33.0); pour(84.0); p.lost(at); at += 5000; p.finish(at)
        assertEquals(840, p.track.ended!!.tenths); assertTrue(p.track.ended!!.atLeast)
    }

    @Test fun `putting the dripper on is not a pour`() = Sim().run {
        wait(2.0); w = 180.0; wait(2.0); assertTrue(rearm); assertEquals(Phase.Armed, p.track.phase)
    }

    @Test fun `a dripper that starts the scale's timer is tared again`() = Sim().run {
        wait(2.0); w = 180.0; read(); p.stage(at, 3, null); wait(2.5); assertTrue(rearm)
    }

    @Test fun `taking the server off before the pour waits until it is back`() = Sim().run {
        wait(2.0); w = -520.0; wait(2.0); assertEquals(Phase.Waiting, p.track.phase); assertFalse(rearm)
        w = 0.0; wait(2.5); assertTrue(rearm)
    }

    @Test fun `free pour`() = Sim(Profile.defaults[1]).run {
        start(50.0); wait(20.0); pour(120.0); wait(20.0); pour(240.0); wait(15.0); lift(21.0)
        assertEquals(listOf(50, 120, 240), totals)
    }

    // another profile in the middle of it

    private val free = Profile.defaults[1]
    @Test fun `from a free pour to one with targets, and back`() = Sim(free).run {
        start(45.0); until(33.0); pour(70.0); assertEquals(1, p.pour); val before = p.track
        p.follow(mine); assertEquals(mine, p.plan); assertEquals(before, p.track); assertEquals(63.0, p.ends[1], .5)
        p.follow(free); assertEquals(before, p.track); p.follow(mine)
        pour(90.0); until(64.0); pour(225.0); wait(10.0); lift(3.0); assertEquals(listOf(45, 90, 225), totals); assertEquals(Phase.Ended, p.track.phase)
    }
    @Test fun `it's as if it had been chosen from the start`() {
        // stops, a top-up after a long pause and one just before the next pour is due
        fun pours(f: Profile, then: Profile?) = Sim(f).run { start(20.0); wait(7.0); pour(44.0); until(27.0); pour(60.0); wait(3.0); pour(90.0); until(64.0); pour(225.0); wait(9.0); pour(240.0); wait(5.0); then?.let { p.follow(it) }; p.poured }
        fun same(a: List<Poured>, b: List<Poured>) { assertEquals(a.map { it.tenths }, b.map { it.tenths }); a.zip(b).forEach { (x, y) -> assertEquals(x.start, y.start, .3); assertEquals(x.end, y.end, .3) } }
        same(pours(mine, null), pours(free, mine)); same(pours(free, null), pours(mine, free)); assertNotEquals(pours(free, null).size, pours(mine, null).size)
    }
    @Test fun `targets that are long passed are left out`() = Sim(free).run {
        start(60.0); p.follow(mine); assertEquals("still the first", mine, p.plan); p.follow(free)
        pour(120.0); p.follow(mine); assertEquals(listOf(90, 225), p.plan.targets(150)); assertEquals("when it would have ended", 60.0, p.ends[0], .1); assertEquals(135.0, p.ends[1], .1); assertEquals(0, p.pour)
        until(62.0); pour(225.0); wait(5.0); lift(3.0); assertEquals(listOf(120, 225), totals)
    }
    @Test fun `before the first water it's simply the other one`() = Sim(free).run { wait(1.0); p.follow(mine); assertEquals(Phase.Armed, p.track.phase); start(45.0); until(33.0); pour(90.0); wait(3.0); assertEquals(listOf(45, 90), totals) }
    @Test fun `a swirl isn't water for the other one either`() = Sim(free).run { start(45.0); wait(10.0); w = 53.0; wait(3.0); w = 45.0; wait(3.0); assertEquals(1, p.poured.size); p.follow(mine); p.follow(free); assertEquals(listOf(45), totals); assertEquals(1, p.track.streams.size) }

    @Test fun `carries on from what was saved`() = Sim().run {
        start(45.0); until(33.0); pour(80.0)
        val q = PourTracker(mine, 150, kotlinx.serialization.json.Json.decodeFromString(kotlinx.serialization.json.Json.encodeToString(Track.serializer(), p.track)))
        repeat(20) { at += 100; w = minOf(90.0, w + .5); q.weight(at, (w * 10).toInt()) }
        assertEquals(p.track.t0, q.track.t0); assertEquals(1, q.pour); assertEquals(900, q.shownTenths)
    }
}

/** The four pours recorded with the real scale (water only). */
class RecordingTest {
    private fun replay(n: Int): PourTracker {
        val lines = javaClass.getResource("/brews.txt")!!.readText().trim().split("brew ").drop(1)[n].trim().lines()
        val p = PourTracker(Profile.defaults[0], (lines[0].toDouble() * 10).toInt())
        lines.drop(1).forEach { l ->
            val at = 1_000_000L + l.substringBefore(' ').toLong()
            Dot.parse(hex(l.substringAfter(' '))).forEach { f -> when (val e = f.event()) {
                is DotEvent.Weight -> p.weight(at, e.tenths)
                is DotEvent.Mode -> if (e.pushed) p.stage(at, e.stage, e.finalTenths)
                else -> {}
            } }
            p.tick(at)
        }
        return p
    }
    private fun check(n: Int, seconds: Double, tenths: Int, vararg grams: Int) {
        val p = replay(n); val e = p.track.ended
        assertNotNull("ended", e); assertEquals(seconds, e!!.seconds, 1.5); assertEquals(tenths, e.tenths)
        assertEquals(p.poured.toString(), grams.size, p.poured.size)
        grams.zip(p.poured).forEach { (g, x) -> assertEquals(p.poured.toString(), g.toDouble(), x.tenths / 10.0, 1.0) }
    }

    @Test fun `45, 88, 223 g in 2 min 2 s`() {
        check(1, 122.0, 2230, 45, 88, 223)
        assertEquals(listOf(0.0, 32.0, 64.0), replay(1).poured.map { it.start }.zip(listOf(0.0, 32.0, 64.0)) { a, b -> if (Math.abs(a - b) <= 2) b else a })
    }
    @Test fun `47, 100, 226 g in 2 min 9 s`() = check(2, 129.0, 2260, 47, 100, 226)
    @Test fun `with a fourth pour`() = check(3, 119.0, 2829, 45, 88, 220, 283)
}
