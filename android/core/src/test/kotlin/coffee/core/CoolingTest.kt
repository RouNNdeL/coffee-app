package coffee.core

import org.junit.Assert.*
import org.junit.Test

class CoolingTest {
    private var at = 0L; private var c = Cooling(0, low = 30); private var rang = 0
    /** From one temperature to another in [s] seconds, a reading each. True if it was ready on the way. */
    private fun go(from: Int, to: Int, s: Int): Boolean { for (i in 1..s) { at += 1000; c = c.read(from + (to - from) * i / s, at); if (c.ready(60)) return true }; return false }

    @Test fun `it's in the coffee, and that cools down`() {
        assertFalse(go(30, 26, 60)); assertFalse(c.hot); assertNull(c.notice(60)); assertFalse(go(26, 74, 8)); assertTrue(c.hot); assertEquals(Notice("74 °C", "Coffee, target 60 °C", "74 °C"), c.notice(60))
        assertFalse(go(74, 61, 600)); assertFalse(c.over(at)); assertTrue(go(61, 58, 120)); assertEquals(60, c.now)
    }
    @Test fun `nobody puts it in`() { go(30, 24, 119); assertFalse(c.over(at)); go(24, 24, 1); assertTrue(c.over(at)) }
    @Test fun `a warm hand isn't coffee`() { go(24, 34, 20); assertFalse(c.hot) }
    @Test fun `still hot from the kettle, it only gets colder`() { c = Cooling(0); go(80, 45, 60); assertFalse(c.hot) }
    @Test fun `put in before the brew was over`() { c = Cooling(0, low = 31).read(70, 0); assertTrue(c.hot) }
    @Test fun `taken out just before, and put back`() {
        for (from in 61..66) { at = 0; c = Cooling(0, low = 25); go(25, 72, 6); assertFalse(go(72, from, 300)); assertFalse("$from", go(from, 40, 30)); assertFalse(c.hot); val left = c.until; assertTrue(left > at + 60_000)
            go(40, 63, 5); assertTrue(c.hot); assertTrue(go(63, 59, 200)) }
    }
    @Test fun `out for so short that it hardly got colder`() { go(25, 75, 6); go(75, 75, 20); go(75, 69, 5); assertFalse(c.hot); go(69, 72, 3); go(72, 72, 12); assertTrue(c.hot) }
    @Test fun `cooler than that already`() { assertFalse(go(25, 55, 8)); assertTrue(c.hot); assertTrue(go(55, 55, 15)) }
    @Test fun `the connection`() { go(25, 75, 6); c = c.read(null, at); assertEquals(Notice("Coffee", "Thermometer not connected", null), c.notice(60)); assertFalse(c.over(at + 119_000)); assertTrue(c.over(at + 120_000)); at += 60_000; go(68, 68, 1); assertTrue(c.hot); assertFalse(c.over(at)) }
    @Test fun `forgotten`() { go(25, 75, 6); go(75, 70, 3600); assertTrue(c.over(at)) }
}
