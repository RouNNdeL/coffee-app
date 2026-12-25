package coffee.core

enum class Fill { Wait, Taring, Fill, Scan, Saved }

/**
 * Filling small bags on the scale, one after the other. An empty bag that stands still is tared by itself.
 * It never decides that a bag is full: steady coffee only brings up "Scan tag", and pouring on goes back to filling.
 */
class Filling {
    var phase = Fill.Wait; private set
    private var hold = Hold(); private val buf = ArrayDeque<Int>(); private var saved = 0; private var after = Fill.Wait; private var peak = 0
    /** What's in the bag, in tenths. A bag lifted off to reach its tag keeps its weight. */
    val shown get() = when (phase) { Fill.Fill, Fill.Scan -> maxOf(0, hold.shown); Fill.Saved -> saved; else -> 0 }
    val canSave get() = (phase == Fill.Fill || phase == Fill.Scan) && shown >= 10

    /** True: the scale has to be tared now; then call [tared]. */
    fun read(tenths: Int): Boolean {
        buf.addLast(tenths); if (buf.size > 15) buf.removeFirst()
        when (phase) {
            Fill.Wait -> if (steady(8)) {
                if (tenths < -10) return tare(Fill.Wait)
                if (tenths in 10..EMPTY_BAG) return tare(Fill.Fill)
                if (tenths > EMPTY_BAG) { phase = Fill.Fill; hold = Hold().read(tenths) }
            }
            Fill.Fill, Fill.Scan -> {
                hold = hold.read(tenths)
                if (phase == Fill.Fill && tenths >= 10 && steady(15)) { phase = Fill.Scan; peak = tenths } else if (phase == Fill.Scan && tenths > peak + 5) phase = Fill.Fill
            }
            Fill.Saved -> if (tenths < saved - 20 && steady(5)) return tare(Fill.Wait)
            Fill.Taring -> {}
        }
        return false
    }
    private fun tare(then: Fill): Boolean { phase = Fill.Taring; after = then; return true }
    fun tared(ok: Boolean) { phase = if (ok || after == Fill.Fill) (if (ok) after else Fill.Wait) else Fill.Wait; hold = Hold(); buf.clear() }
    fun saved(): Int { saved = shown; phase = Fill.Saved; buf.clear(); return saved }
    private fun steady(n: Int) = buf.size >= n && buf.takeLast(n).let { it.max() - it.min() <= 3 }

    private companion object { /** An empty small bag is lighter than this, so more must be coffee. */ const val EMPTY_BAG = 150 }
}
