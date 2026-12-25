package coffee.core

import org.junit.Assert.*
import org.junit.Test

fun hex(s: String) = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

class DotFramesTest {
    @Test fun `frames match the protocol document`() {
        assertEquals("a55a030d000200007bfc", Dot.tare().hex())
        assertEquals("a55a020500005a51", Dot.read(Dot.BATTERY).hex())
        assertEquals("a55a021300009eb0", Dot.read(Dot.MODEL).hex())
        assertEquals("a55a030200010 3d9e6".replace(" ", ""), Dot.timerReset().hex())
        assertEquals("a55a030800020201dbf0", Dot.mode(1).hex())
    }

    @Test fun `weight frames`() {
        val e = Dot.parse(hex("a55a01010009000004ce00000000000000")).single().event() as DotEvent.Weight
        assertEquals(1230, e.tenths)
        val n = Dot.parse(hex("a55a010100 09fffffb32000c003f000000")).single().event() as DotEvent.Weight
        assertEquals(-1230, n.tenths); assertEquals(12, n.flowTenths); assertEquals(63, n.timer)
    }

    @Test fun `several frames in one notification, and a cut off one`() {
        val l = Dot.parse(hex("a55a0208000201000000a55a010100090000000000000000000000"))
        assertEquals(listOf(8, 1), l.map { it.cmd })
        assertEquals(DotEvent.Mode(1, 0, null, pushed = false), l[0].event())
        assertTrue(Dot.parse(hex("a55a0101000900000000")).isEmpty())
        assertEquals(1, Dot.parse(hex("00ffa55a0205000203500000")).size)
    }

    @Test fun `end of a brew carries the final weight`() {
        val e = Dot.parse(hex("a55a01080006 02050000080e0000")).single().event()
        assertEquals(DotEvent.Mode(2, 5, 2062, pushed = true), e)
    }

    @Test fun `only harmless commands may be sent`() {
        listOf(Dot.tare(), Dot.timerReset(), Dot.mode(0), Dot.mode(1), Dot.mode(2), Dot.dose(150), Dot.dose(10), Dot.dose(1000), Dot.clearDose(), Dot.read(5))
            .forEach { assertTrue(it.hex(), Dot.allowed(it)) }
        // power off, factory reset, forget pairing, disconnect, rename, unit, buzzer, auto-off, sensitivity, precision
        listOf(0x0B, 0x19, 0x1A, 0x1C, 0x0C, 0x06, 0x07, 0x16, 0x17, 0x18).forEach { c ->
            listOf(byteArrayOf(), byteArrayOf(0, 0), byteArrayOf(1)).forEach { p -> assertFalse("$c", Dot.allowed(Dot.frame(3, c, p))) }
        }
        assertFalse(Dot.allowed(Dot.frame(3, Dot.MODE, byteArrayOf(2, 4))))
        assertFalse(Dot.allowed(Dot.frame(3, Dot.TIMER, byteArrayOf(1))))
        assertFalse(Dot.allowed(Dot.frame(3, Dot.DOSE, byteArrayOf(4, 0, 0, 0, 9))))
        assertFalse(Dot.allowed(Dot.frame(3, Dot.DOSE, byteArrayOf(4, 0, 0, 3, 0xE9.toByte()))))
        assertFalse(Dot.allowed(Dot.frame(2, 5, byteArrayOf(1))))
        assertFalse(Dot.allowed(Dot.frame(1, 5)))
        assertFalse(Dot.allowed(hex("0102030405060708")))
        assertFalse(Dot.allowed(Dot.tare() + Dot.frame(3, 0x19)))
        assertFalse(Dot.allowed(byteArrayOf()))
    }
}
