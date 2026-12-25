package coffee.core

/** One message from or to the Timemore Dot. Protocol: re/timemore_dot/TES017-protocol.md */
class DotFrame(val op: Int, val cmd: Int, val payload: ByteArray)

sealed interface DotEvent {
    data class Weight(val tenths: Int, val flowTenths: Int, val timer: Int) : DotEvent
    /** [finalTenths] is only there when a pour-over has ended (stage 5). */
    data class Mode(val mode: Int, val stage: Int, val finalTenths: Int?, val pushed: Boolean) : DotEvent
    data class Battery(val percent: Int) : DotEvent
}

object Dot {
    const val SERVICE = "0000fff0-0000-1000-8000-00805f9b34fb"
    const val NOTIFY = "0000fff1-0000-1000-8000-00805f9b34fb"
    const val WRITE = "0000fff2-0000-1000-8000-00805f9b34fb"

    const val PUSH = 1; const val READ = 2; const val WRITE_OP = 3
    const val WEIGHT = 0x01; const val TIMER = 0x02; const val DOSE = 0x04; const val BATTERY = 0x05
    const val MODE = 0x08; const val TARE = 0x0D; const val MODEL = 0x13

    fun frame(op: Int, cmd: Int, payload: ByteArray = byteArrayOf()): ByteArray {
        val b = byteArrayOf(0xA5.toByte(), 0x5A, op.toByte(), cmd.toByte(), (payload.size shr 8).toByte(), payload.size.toByte()) + payload
        val c = crc(b)
        return b + byteArrayOf((c shr 8).toByte(), c.toByte())
    }

    /** One notification can hold several frames. The scale's own check bytes are always 0, so they aren't checked. */
    fun parse(b: ByteArray): List<DotFrame> = buildList {
        var i = 0
        while (i + 8 <= b.size) {
            if (b.u8(i) != 0xA5 || b.u8(i + 1) != 0x5A) { i++; continue }
            val end = i + 8 + b.u16(i + 4)
            if (end > b.size) break
            add(DotFrame(b.u8(i + 2), b.u8(i + 3), b.copyOfRange(i + 6, end - 2)))
            i = end
        }
    }

    fun read(cmd: Int) = frame(READ, cmd)
    fun tare() = frame(WRITE_OP, TARE, byteArrayOf(0, 0))
    fun timerReset() = frame(WRITE_OP, TIMER, byteArrayOf(3))
    /** Pour-over mode: 0 start over, 1 idle, 2 armed (waits for the first pour). */
    fun mode(stage: Int) = frame(WRITE_OP, MODE, byteArrayOf(2, stage.toByte()))
    fun dose(tenths: Int) = frame(WRITE_OP, DOSE, byteArrayOf(4, (tenths shr 24).toByte(), (tenths shr 16).toByte(), (tenths shr 8).toByte(), tenths.toByte()))
    fun clearDose() = frame(WRITE_OP, DOSE, byteArrayOf(2, 0, 0, 0, 0))

    /**
     * The only things that may ever be written to the scale: reads, and the few commands already tried on the real one.
     * No power off, no factory reset, no unpairing, no settings, no firmware.
     */
    fun allowed(frame: ByteArray): Boolean {
        val f = parse(frame).singleOrNull() ?: return false
        if (frame.size != 8 + f.payload.size || !frame.contentEquals(frame(f.op, f.cmd, f.payload))) return false
        val p = f.payload
        if (f.op == READ) return p.isEmpty()
        if (f.op != WRITE_OP) return false
        return when (f.cmd) {
            TARE -> p.contentEquals(byteArrayOf(0, 0))
            TIMER -> p.size == 1 && p[0].toInt() in 2..3
            MODE -> p.size == 2 && p[0].toInt() == 2 && p[1].toInt() in 0..2
            DOSE -> p.size == 5 && (p[0].toInt() == 4 && p.i32(1) in 10..1000 || p.contentEquals(byteArrayOf(2, 0, 0, 0, 0)))
            else -> false
        }
    }

    private fun crc(b: ByteArray): Int {
        var c = 0xFFFF
        for (x in b) { c = c xor (x.toInt() and 0xFF); repeat(8) { c = if (c and 1 == 1) (c shr 1) xor 0xA001 else c shr 1 } }
        return c
    }
}

fun DotFrame.event(): DotEvent? = when {
    op == Dot.WRITE_OP -> null
    cmd == Dot.WEIGHT && payload.size >= 8 -> DotEvent.Weight(payload.i32(0), payload.u16(4).toShort().toInt(), payload.u16(6))
    cmd == Dot.MODE && payload.size >= 2 -> {
        val end = payload.u8(0) == 2 && payload.u8(1) == 5 && payload.size >= 6
        DotEvent.Mode(payload.u8(0), payload.u8(1), if (end) payload.i32(2) else null, op == Dot.PUSH)
    }
    cmd == Dot.BATTERY && payload.size >= 2 -> DotEvent.Battery(payload.u8(1))
    else -> null
}

internal fun ByteArray.u8(i: Int) = this[i].toInt() and 0xFF
internal fun ByteArray.u16(i: Int) = u8(i) shl 8 or u8(i + 1)
internal fun ByteArray.i32(i: Int) = u16(i) shl 16 or u16(i + 2)
