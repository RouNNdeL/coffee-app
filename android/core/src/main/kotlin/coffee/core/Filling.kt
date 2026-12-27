package coffee.core

enum class Fill { Wait, Taring, Fill, Scan, Saved }

/**
 * Filling small bags on the scale, one after the other. What's put down first is tared by itself: an empty bag,
 * a bowl that holds it, or both. Things put down arrive in one jump, coffee trickles in, and is never tared away.
 * It never decides that a bag is full: steady coffee only brings up "Scan tag", and pouring on goes back to filling.
 */
class Filling {
    var phase = Fill.Wait; private set
    private var hold = Hold(); private val buf = ArrayDeque<Int>(); private var saved = 0; private var after = Fill.Wait; private var peak = 0
    /** The biggest rise within 0.3 s since the scale was last at zero. */
    private var rise = 0
    /** A bowl was tared; its bag may still follow. */
    private var bowl = false
    /** What's in the bag, in tenths. A bag lifted off to reach its tag keeps its weight. */
    val shown get() = when (phase) { Fill.Fill, Fill.Scan -> maxOf(0, hold.shown); Fill.Saved -> saved; else -> 0 }
    /** What the scale says this moment, also for an empty bag that isn't tared yet. */
    val now get() = if (phase == Fill.Saved) saved else buf.lastOrNull() ?: 0
    /** The bag was lifted off with its coffee. */
    val off get() = (phase == Fill.Fill || phase == Fill.Scan) && now < 10 && hold.held >= 50
    val canSave get() = (phase == Fill.Fill || phase == Fill.Scan) && shown >= 10

    /** True: the scale has to be tared now; then call [tared]. */
    fun read(tenths: Int): Boolean {
        rise = if (tenths in -9..9) 0 else maxOf(rise, tenths - if (buf.size < 3) 0 else buf[buf.size - 3])
        buf.addLast(tenths); if (buf.size > 15) buf.removeFirst()
        val putDown = rise * 10 >= tenths * 6
        when (phase) {
            Fill.Wait -> if (steady(8) && tenths < -10) return tare(Fill.Wait)
                else if (steady(8) && tenths >= 10 && (putDown || tenths <= BAG)) return tare(Fill.Fill, tenths)
                else if (tenths >= 50 && !putDown && buf.size >= 10) { phase = Fill.Fill; hold = Hold().read(tenths) }
            Fill.Fill, Fill.Scan -> {
                if (bowl && tenths in 10..BAG && putDown && steady(8)) return tare(Fill.Fill)
                if (tenths > BAG) bowl = false
                // lifted out of its bowl: a very light bag hardly goes below zero
                if (tenths >= 10 || hold.held < 50) hold = hold.read(tenths) else hold = hold.copy(shown = hold.held)
                if (phase == Fill.Fill && tenths >= 10 && steady(15)) { phase = Fill.Scan; peak = tenths } else if (phase == Fill.Scan && tenths > peak + 5) phase = Fill.Fill
            }
            Fill.Saved -> if (tenths < saved - 20 && steady(5)) return tare(Fill.Wait)
            Fill.Taring -> {}
        }
        return false
    }
    /** The Tare button: what's on the scale now isn't coffee. */
    fun tare() { val now = buf.lastOrNull() ?: 0; if (phase != Fill.Taring) tare(if (now >= 10) Fill.Fill else Fill.Wait, now) }
    private fun tare(then: Fill, load: Int = 0): Boolean { phase = Fill.Taring; after = then; bowl = load > BAG; return true }
    fun tared(ok: Boolean) { phase = if (ok) after else Fill.Wait; hold = Hold(); buf.clear(); rise = 0 }
    fun saved(): Int { saved = shown; phase = Fill.Saved; buf.clear(); return saved }
    private fun steady(n: Int) = buf.size >= n && buf.takeLast(n).let { it.max() - it.min() <= 3 }

    private companion object { /** An empty small bag is lighter than this. */ const val BAG = 60 }
}
