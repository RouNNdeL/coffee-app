package coffee.core

/** Deiss TMWR1516U ("BBQ"). Protocol: re/deiss_thermo/TMWR1516U-protocol.md */
object Thermo {
    const val SERVICE = "0000fff0-0000-1000-8000-00805f9b34fb"
    const val EVENTS = "0000fff1-0000-1000-8000-00805f9b34fb"
    const val TEMPS = "0000fff5-0000-1000-8000-00805f9b34fb"
    const val WRITE = "0000fff4-0000-1000-8000-00805f9b34fb"
    const val NAME = "BBQ"
    private const val NO_PROBE = 0xFFF6

    /** Readings only start once the unit and all six alarm slots have been set. This clears alarms set on the device. */
    fun setup(): List<ByteArray> = listOf(cmd(0x23, 0, 5)) + (1..6).map { cmd(0x22, it) }
    fun battery() = cmd(0x24)

    /** Whole degrees Celsius per probe, null where none is plugged in. */
    fun temps(b: ByteArray): List<Int?> = if (b.size != 12) emptyList() else (0..5).map { i ->
        (b.u8(2 * i) or (b.u8(2 * i + 1) shl 8)).takeIf { it != NO_PROBE }
    }
    fun batteryPercent(b: ByteArray): Int? = if (b.size >= 2 && b.u8(0) == 0x24) b.u8(1) else null

    private fun cmd(vararg v: Int) = ByteArray(8).also { a -> v.forEachIndexed { i, x -> a[i] = x.toByte() }; a[7] = a[0] }
}
