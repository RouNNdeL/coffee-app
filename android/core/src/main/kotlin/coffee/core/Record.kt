package coffee.core

import kotlinx.serialization.Serializable

/** Something that happened, [at] tenths of a second after the start: a step, a tare, a lost device. */
@Serializable data class Mark(val at: Int, val what: String)

/**
 * What the scale (0.1 g) and the thermometer (°C) said during a brew. Kept for later graphs and for finding faults, nothing shows it yet.
 * The curves are texts, see [points]: a brew has more than a thousand weights.
 */
@Serializable data class Record(val start: Long, val weight: String = "", val temperature: String = "", val marks: List<Mark> = emptyList()) {
    companion object {
        /** Tenths of a second since the start, and the value from then until the next one. */
        fun points(curve: String): List<Pair<Int, Int>> {
            var t = 0; var v = 0
            return curve.split(' ').filter { it.isNotEmpty() }.map { p -> val (dt, dv) = p.split(':'); t += dt.toInt(); v += dv.toInt(); t to v }
        }
    }
}

/** Writes a [Record], and goes on with an [old] one after a restart. */
class Recorder(private val start: Long, old: Record? = null) {
    /** Only changes are kept, each as the difference to the one before: "1:3" is 0.1 s later and 3 more. */
    private class Curve(old: String) {
        private val text = StringBuilder(old); private var at = 0; private var last: Int? = null
        init { Record.points(old).lastOrNull()?.let { (t, v) -> at = t; last = v } }
        fun add(t: Int, v: Int, least: Int) {
            val l = last; if (l != null && kotlin.math.abs(v - l) < least || text.length > MOST) return
            val now = maxOf(t, at); if (l != null) text.append(' ')
            text.append(now - at).append(':').append(v - (l ?: 0)); at = now; last = v
        }
        override fun toString() = text.toString()
    }
    private val weight = Curve(old?.weight.orEmpty()); private val temperature = Curve(old?.temperature.orEmpty()); private val marks = old?.marks.orEmpty().toMutableList()
    private fun tenths(at: Long) = ((at - start) / 100).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    /** [every]: every change counts. Else only from 0.3 g, so a scale that flickers for an hour doesn't fill the disk. */
    fun weight(at: Long, tenths: Int, every: Boolean) = weight.add(tenths(at), tenths, if (every) 1 else 3)
    fun temperature(at: Long, t: Int) = temperature.add(tenths(at), t, 1)
    fun mark(at: Long, what: String) { if (marks.size < 1000) marks += Mark(tenths(at), what) }
    fun record() = Record(start, weight.toString(), temperature.toString(), marks.toList())
    private companion object { const val MOST = 300_000 }
}
