package coffee.core

import org.junit.Assert.*
import org.junit.Test

class ThermoTest {
    @Test fun `setup sets celsius and then all six slots`() {
        val l = Thermo.setup().map { it.hex() }
        assertEquals("2300050000000023", l[0])
        assertEquals((1..6).map { "220${it}000000000022" }, l.drop(1))
        assertEquals("2400000000000024", Thermo.battery().hex())
    }

    @Test fun `readings, with and without a probe`() {
        assertEquals(listOf(96, null, null, null, null, null), Thermo.temps(hex("6000f6fff6fff6fff6fff6ff")))
        assertEquals(emptyList<Int?>(), Thermo.temps(hex("6000")))
        assertEquals(80, Thermo.batteryPercent(hex("2450000000000024")))
        assertNull(Thermo.batteryPercent(hex("2250000000000022")))
    }
}
