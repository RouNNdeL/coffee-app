package coffee.core

import org.junit.Assert.*
import org.junit.Test

class TimelineTest {
    private data class B(val day: Long, val coffee: Long, val n: Int, val month: Int = 12)
    private fun order(vararg b: B) = timeline(b.toList(), B::day, B::month, B::coffee)

    @Test fun `going back and forth between two coffees in a day gives two groups`() =
        assertEquals(listOf(listOf(4, 2), listOf(3, 1)), order(B(9, 1, 4), B(9, 2, 3), B(9, 1, 2), B(9, 2, 1)).map { r -> r.brews.map { it.n } })
    @Test fun `a coffee from the day before goes next to it, so its line carries on`() {
        val r = order(B(9, 1, 5), B(9, 2, 4), B(9, 3, 3), B(8, 2, 2), B(8, 1, 1)); assertEquals(listOf(1L, 3L, 2L, 1L), r.map { it.coffee }); assertEquals(listOf(4, 2), r[2].brews.map { it.n })
    }
    @Test fun `a new month starts again`() = assertEquals(listOf(12, 11), order(B(9, 1, 2), B(8, 1, 1, 11)).map { it.month })
    @Test fun `nothing`() = assertTrue(order().isEmpty())
}

class FillingTest {
    private val f = Filling(); private var tares = 0
    private fun on(g: Double, s: Double = 2.0) = repeat((s * 10).toInt()) { if (f.read((g * 10).toInt())) { tares++; f.tared(true) } }
    private fun pour(from: Double, to: Double) { var g = from; while (g < to) { on(g, .1); g += .8 } }

    @Test fun `an empty bag is tared, coffee isn't`() {
        on(0.0); assertEquals(Fill.Wait, f.phase); on(3.6, .8); assertEquals(1, tares); on(0.0); assertEquals(Fill.Fill, f.phase); assertFalse(f.canSave)
        pour(0.0, 50.0); on(50.3); assertEquals(Fill.Scan, f.phase); assertEquals(503, f.shown); assertEquals(1, tares)
        pour(50.3, 55.0); assertEquals(Fill.Fill, f.phase); on(55.0); assertEquals(Fill.Scan, f.phase)
    }
    @Test fun `an empty bag shows its weight until it's tared, but it isn't coffee`() {
        on(0.0); on(1.4, .1); assertEquals(14, f.now); on(3.6, .6); assertEquals(Fill.Wait, f.phase); assertEquals(36, f.now); assertEquals(0, f.shown); assertFalse(f.canSave)
        repeat(3) { if (f.phase == Fill.Wait) f.read(36) }; assertEquals(Fill.Taring, f.phase); assertEquals(36, f.now); f.tared(true); assertEquals(0, f.now); assertEquals(Fill.Fill, f.phase)
    }
    @Test fun `coffee shows from the first gram in a bag too light to be noticed`() { on(0.0); on(.4); assertEquals(4, f.now); pour(.4, 4.5); assertEquals(Fill.Wait, f.phase); assertTrue("${f.now}", f.now >= 35); pour(4.5, 30.0); on(30.0); assertEquals(0, tares); assertEquals(300, f.shown) }
    @Test fun `lifted to reach the tag, the weight stays, and then the next bag`() {
        on(3.6, .8); pour(0.0, 50.0); on(50.0); on(20.0, .1); assertEquals(200, f.now); assertFalse(f.off); on(-3.6); assertEquals(500, f.shown); assertEquals(-36, f.now); assertTrue(f.off); assertTrue(f.canSave)
        assertEquals(500, f.saved()); assertFalse(f.canSave); on(-3.6, .5); assertEquals(Fill.Wait, f.phase); assertEquals(2, tares); on(0.0); on(3.5, .8); assertEquals(3, tares); assertEquals(Fill.Fill, f.phase)
    }
    @Test fun `coffee poured before the bag was noticed isn't tared away`() { on(0.0); pour(0.0, 31.0); on(31.0); assertEquals(0, tares); assertEquals(310, f.shown) }
    @Test fun `a bowl with its bag is tared, and stays for the next bag`() {
        on(0.0); on(183.6, .8); assertEquals(1, tares); on(0.0); pour(0.0, 50.0); on(50.2); assertEquals(Fill.Scan, f.phase); assertEquals(502, f.shown); assertEquals(1, tares)
        on(-2.4, 1.0); assertEquals(502, f.shown); f.saved(); on(-2.4, .5); assertEquals(Fill.Wait, f.phase); on(0.0); on(2.4, .8); assertEquals(3, tares); on(0.0); pour(0.0, 48.0); on(48.0); assertEquals(480, f.shown)
    }
    @Test fun `first the bowl, then the bag into it`() { on(180.0, .8); on(0.0); on(2.4, .8); assertEquals(2, tares); on(0.0); pour(0.0, 4.0); on(4.0, 3.0); assertEquals(2, tares); assertEquals(40, f.shown) }
    @Test fun `the bowl is lifted to put the next bag in`() { on(180.0, .8); on(0.0); pour(0.0, 50.0); on(50.0); f.saved(); on(-180.0, .5); on(0.0); on(182.4, .8); assertEquals(3, tares); assertEquals(Fill.Fill, f.phase); on(0.0); assertEquals(0, f.shown) }
    @Test fun `a bag that weighs next to nothing keeps its coffee when it's lifted`() { on(180.0, .8); on(0.0); pour(0.0, 50.0); on(50.0); on(-.6); assertEquals(500, f.shown); assertTrue(f.canSave) }
    @Test fun `the button tares anything`() { on(0.0); pour(0.0, 30.0); on(30.0); f.tare(); assertEquals(Fill.Taring, f.phase); f.tared(true); assertEquals(Fill.Fill, f.phase); on(0.0); assertEquals(0, f.shown); f.tare(); f.tared(true); assertEquals(Fill.Wait, f.phase) }
    @Test fun `a tare that failed is tried again`() { repeat(8) { if (f.read(36)) f.tared(false) }; assertEquals(Fill.Wait, f.phase); on(3.6, .8); assertEquals(Fill.Fill, f.phase) }
}
