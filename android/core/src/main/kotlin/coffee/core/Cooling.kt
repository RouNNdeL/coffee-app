package coffee.core

/**
 * The thermometer after a brew. First it lies around, until [until]. When it gets hot suddenly it was put into the coffee: [hot].
 * The numbers are from recorded brews: at their end the probe has 22 to 34 °C and falls, and near 60 °C the air takes 4 to 9 degrees off it in 10 seconds. Coffee in a cup loses one at most.
 */
data class Cooling(val since: Long, val until: Long = since + WAIT, /** The coldest since it's out of what was hot. */ val low: Int? = null, val now: Int? = null, val heard: Long = since, val hot: Boolean = false, /** It was in the coffee before. */ val out: Boolean = false, val recent: List<Degrees> = emptyList()) {
    fun read(t: Int?, at: Long): Cooling {
        if (t == null) return copy(now = null, recent = emptyList())
        val l = recent.filter { at - it.at in 0..WINDOW } + Degrees(at, t); val n = copy(now = t, heard = at, recent = l); val low = minOf(low ?: t, t)
        return if (hot) { if (l.maxOf { it.t } - t >= FALL) n.copy(hot = false, out = true, low = t, until = at + WAIT) else n }
        else if (t >= WARM && (t - low >= JUMP || out && l.long && l.maxOf { it.t } - l.minOf { it.t } <= 1)) n.copy(hot = true, recent = listOf(Degrees(at, t)))
        else n.copy(low = low)
    }
    /** As cold as [target], and not because the probe was just taken out or is still getting warm. */
    fun ready(target: Int): Boolean { val t = now ?: return false; val at = recent.lastOrNull()?.at ?: return false
        return hot && recent.long && recent.first().t >= t && recent.maxOf { it.t } - t <= 1 && recent.filter { at - it.at <= HELD }.all { it.t <= target } }
    /** Nobody put it into the coffee, it's gone, or it was forgotten. */
    fun over(at: Long) = !hot && at >= until || at - heard >= WAIT || at - since >= FORGOTTEN
    /** For the notification. Null: it isn't in the coffee. */
    fun notice(target: Int): Notice? = if (!hot) null else now?.let { Notice("$it °C", "Coffee, target $target °C", "$it °C") } ?: Notice("Coffee", "Thermometer not connected", null)
    private val List<Degrees>.long get() = last().at - first().at >= WINDOW * 4 / 5
    companion object {
        val targets = 40..80
        private const val WAIT = 2 * 60_000L; private const val FORGOTTEN = 60 * 60_000L; private const val WINDOW = 10_000L; private const val HELD = 4_000L
        private const val FALL = 4; private const val JUMP = 5; /** A hand doesn't get that warm. */ private const val WARM = 40
    }
}
