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

    companion object {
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
