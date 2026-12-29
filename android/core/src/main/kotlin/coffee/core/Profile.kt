package coffee.core

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.roundToInt

/** Pour up to [times] the dose. [seconds] includes the wait before the next pour: how long it lasts, or when it ends. */
@Serializable data class Pour(val times: Double, val seconds: Int, val endsAt: Boolean = false)

@Serializable data class Profile(val id: Long, val pours: List<Pour>) {
    val free get() = pours.isEmpty()
    val name get() = if (free) "Free pour" else pours.joinToString(" ") { times(it.times) + "x" }

    /** Targets are for pouring over; the other brewers only take a free pour. */
    fun fits(b: Brewer) = b.pourOver || free

    /** Running totals in whole grams. */
    fun targets(doseTenths: Int): List<Int> = pours.map { (it.times * doseTenths / 10).roundToInt() }

    /** When each pour ends: counted from the real start of those that have begun, and as planned for the rest. */
    fun ends(starts: List<Double> = emptyList()): List<Double> = buildList {
        pours.forEachIndexed { i, p ->
            val from = starts.getOrNull(i) ?: lastOrNull() ?: 0.0
            add(if (p.endsAt) max(p.seconds.toDouble(), from) else from + p.seconds)
        }
    }

    // changing it, a tap at a time

    private fun set(i: Int, p: Pour) = copy(pours = pours.mapIndexed { j, y -> if (i == j) p else y })
    /** Half a dose more or less, and always between the pours around it. */
    fun aim(i: Int, by: Int): Profile { val lo = pours.getOrNull(i - 1)?.times?.plus(.5) ?: .5; val hi = pours.getOrNull(i + 1)?.times?.minus(.5) ?: 20.0; return pours[i].let { set(i, it.copy(times = (it.times + .5 * by).coerceIn(lo, max(lo, hi)))) } }
    /** Five seconds more or less. */
    fun time(i: Int, by: Int): Profile { val least = 5 + if (pours[i].endsAt) before(i) else 0; return pours[i].let { set(i, it.copy(seconds = (it.seconds + 5 * by).coerceIn(least, 600))) } }
    /** [at]: it ends at a time. Otherwise it lasts for one. It's still as long as it was. */
    fun ending(i: Int, at: Boolean): Profile { val x = pours[i]; val end = ends()[i].toInt(); return if (x.endsAt == at) this else set(i, Pour(x.times, if (at) end else end - before(i), at)) }
    private fun before(i: Int) = ends().getOrNull(i - 1)?.toInt() ?: 0
    fun without(i: Int) = copy(pours = pours.filterIndexed { j, _ -> j != i })
    /** For a pour that already went past target [i]: without it, and the next one ends when it would have anyway. */
    fun passed(i: Int, starts: List<Double>): Profile { val end = ends(starts)[i + 1].roundToInt(); return without(i).run { set(i, pours[i].copy(seconds = end, endsAt = true)) } }
    fun longer() = copy(pours = pours + Pour((pours.lastOrNull()?.times ?: 0.0) + 3, 30))

    companion object {
        /** To start from. */
        val new = Profile(0, listOf(Pour(3.0, 30), Pour(15.0, 90)))
        fun times(x: Double) = if (x % 1.0 == 0.0) "${x.toInt()}" else "$x"
        /** What the app starts with. Times are the user's; only the first is really in use. */
        val defaults = listOf(
            Profile(1, listOf(Pour(3.0, 30), Pour(6.0, 30), Pour(15.0, 75))),
            Profile(2, emptyList()),
        )
    }
}
/** One of these that fits [b]: [wanted] if it does. A free pour is always possible. */
fun List<Profile>.fitting(b: Brewer, wanted: Long? = null): Profile = find { it.id == wanted && it.fits(b) } ?: find { it.fits(b) } ?: Profile(0, emptyList())
