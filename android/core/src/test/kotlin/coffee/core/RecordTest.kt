package coffee.core

import org.junit.Assert.*
import org.junit.Test

class RecordTest {
    @Test fun `the curves come back as they were`() {
        val r = Recorder(1000); listOf(0, 0, 3, 12, 12, -40, -39).forEachIndexed { i, v -> r.weight(1000L + i * 100, v, true) }; r.temperature(1500, 95); r.temperature(2500, 95); r.temperature(3500, 94); r.mark(2000, "tare")
        val x = r.record(); assertEquals(listOf(0 to 0, 2 to 3, 3 to 12, 5 to -40, 6 to -39), Record.points(x.weight)); assertEquals(listOf(5 to 95, 25 to 94), Record.points(x.temperature)); assertEquals(listOf(Mark(10, "tare")), x.marks); assertEquals(emptyList<Pair<Int, Int>>(), Record.points(""))
        val on = Recorder(x.start, x); on.weight(2000, 500, true); on.temperature(4000, 94); assertEquals(Record.points(x.weight) + (10 to 500), Record.points(on.record().weight)); assertEquals(x.temperature, on.record().temperature); assertEquals(x.marks, on.record().marks)
    }
    @Test fun `a scale that flickers doesn't fill the disk`() { val r = Recorder(0); repeat(36_000) { r.weight(it * 100L, it % 2, false) }; assertEquals(1, Record.points(r.record().weight).size); r.weight(3_600_100, 5, false); assertEquals(5, Record.points(r.record().weight).last().second) }
}
