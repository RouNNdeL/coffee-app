package coffee.core

import org.junit.Assert.*
import org.junit.Test

class TeaTest {
    private var at = 1_000_000L
    /** Ten readings a second. */
    private fun Tea.on(vararg t: Int) = t.fold(this) { x, r -> at += 100; x.read(at, r) }
    private fun Tea.flat(t: Int, s: Double = 1.0) = on(*IntArray((s * 10).toInt()) { t })
    private fun Tea.pour(from: Int, to: Int, by: Int = 12) = on(*(from..to step by).toList().toIntArray())
    private val water get() = Tea().next(42).tared(at, 42)

    @Test fun `the water starts the clock, from when it began`() {
        val w = water.flat(0, 2.0); val began = at; assertNull(w.start); val p = w.pour(6, 300); assertEquals(42, p.leaves!!); assertNotNull(p.start); assertTrue("${p.start!! - began}", p.start in began - 300..began + 100); assertEquals(TeaStep.Water, p.step)
        val q = p.pour(300, 2500); assertEquals(TeaStep.Water, q.step); val s = q.flat(2500, 3.0); assertEquals(TeaStep.Steep, s.step); assertEquals(2500, s.poured)
    }
    @Test fun `water right after Next counts too`() { assertNotNull(water.pour(5, 200).start) }
    @Test fun `putting down a cup is not a pour`() {
        assertNull(water.flat(0).on(400, 1900, 2900, 3100).flat(3124, 4.0).start); assertNull("a light cup", water.flat(0).on(100, 180, 220, 240).flat(240, 4.0).start); assertNull(water.flat(0).on(150, 400).flat(410, 4.0).start); assertNull("slow to settle", water.flat(0).on(90, 200, 300, 350, 375, 388, 394, 397, 399).flat(400, 4.0).start)
    }
    @Test fun `a cup that wasn't tared doesn't count as water`() { val s = water.flat(0).on(1900, 3100).flat(3124, 2.0).pour(3130, 4000); assertNotNull(s.start); assertTrue("${s.poured}", s.poured in 860..880) }
    @Test fun `lifting the cup and putting it back is not a pour`() { assertNull(water.flat(0).on(-1500, -3000).flat(-3124, 2.0).on(-900, -20).flat(0, 2.0).start); assertNull("a light cup", water.flat(0).on(-150).flat(-300, 2.0).on(-180, -40).flat(0, 2.0).start) }
    @Test fun `lifting it after the pour goes on to steeping`() { val s = water.flat(0).pour(6, 1500).on(700, -800); assertEquals(TeaStep.Steep, s.step); assertTrue(s.poured > 1400) }
    @Test fun `a slow start or a break in the pour is fine`() { val s = water.flat(0).pour(6, 200).flat(200, 1.5); assertEquals(TeaStep.Water, s.step); assertEquals(TeaStep.Water, s.pour(200, 900).step) }
    @Test fun `boiling water as the target`() {
        fun k(target: Int, vararg d: Int): Pair<Kettle, List<Alert>> { val l = mutableListOf<Alert>(); return d.foldIndexed(Kettle()) { i, k, t -> k.read(t, target, i * 5_000L).also { n -> n.alert(k, target)?.let { l += it } } } to l }
        k(100, 97, 100).let { (k, a) -> assertEquals("ready", k.word(100)); assertEquals("one is enough", listOf(Alert.Boil), a) }; k(100, 97, 100, 99, 100, 99, 99, 99).let { (k, a) -> assertEquals("ready", k.word(100)); assertEquals(listOf(Alert.Boil), a) }
        assertEquals("*3°* under", k(100, 100, 98, 97, 97).first.word(100)); assertEquals("heating", k(85, 97, 100).first.word(85)); assertEquals("", Kettle().word(85))
    }
    @Test fun `by hand`() { val s = water.flat(0).start(5_000); assertEquals(5_000L, s.start!!); assertEquals(TeaStep.Water, s.flat(0, 5.0).step); assertEquals(120, s.pour(0, 120).poured); assertEquals(TeaStep.Steep, s.up().step); assertTrue(s.up().due) }
    @Test fun `back stops the clock and the water in the cup doesn't start it again`() {
        val s = water.flat(0).pour(6, 2000).flat(2000, 3.0); val b = s.back()!!; assertEquals(TeaStep.Water, b.step); val still = b.flat(2000, 3.0); assertNull(still.start)
        val more = still.pour(2010, 2400); assertNotNull(more.start); assertTrue("${more.poured}", more.poured in 380..400)
        val l = still.back()!!; assertEquals(TeaStep.Leaves, l.step); assertEquals(42, l.leaves!!); assertEquals(42, l.removed); assertNull(l.back())
    }
    @Test fun `what counts as leaves`() { assertEquals(42, Tea().next(42).leaves); assertNull(Tea().next(3124).leaves); assertNull(Tea().next(0).leaves); assertEquals(0, Tea(removed = 42).tared(at).removed); assertEquals(42, water.tared(at).removed) }
    @Test fun `the time`() {
        val t = Tea(); assertEquals(210, t.time(1, at).chosen); assertEquals(30, (1..20).fold(t) { x, _ -> x.time(-1, at) }.wanted); assertEquals(540, (1..30).fold(t) { x, _ -> x.time(1, at) }.wanted)
        // while it runs only this cup changes, and not to a time that's over
        val s = water.start(0L); assertEquals(90, (1..9).fold(s) { x, _ -> x.time(-1, 61_000) }.wanted); val m = s.time(1, 61_000); assertEquals(210_000L, m.end!!); assertEquals(180, m.chosen); assertEquals(180, m.again().wanted); assertEquals(149.0, m.left(61_000), .001)
        assertEquals(210, m.up().time(1, 0).wanted); assertEquals(TeaStep.Steep, s.alone().step); assertEquals(TeaStep.Water, water.alone().step)
    }
}
