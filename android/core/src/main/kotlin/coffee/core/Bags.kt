package coffee.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class Bag(
    val id: Long, val coffeeId: Long, val startTenths: Int, val usedTenths: Int = 0,
    val roasted: LocalDate? = null, val frozen: LocalDate? = null, val thawed: LocalDate? = null,
    val emptied: LocalDate? = null, val tag: String? = null, val lastUsed: Long = 0, /** What it was bought in: small bags have the one of the bag they were split off. */ val purchase: Long = 0,
) {
    val isFrozen get() = frozen != null && thawed == null
    val wasFrozen get() = frozen != null
    /** As it was bought. */
    val untouched get() = usedTenths == 0 && frozen == null && emptied == null
    /** Could be one that was never there, if there was one less. Not the one a brew is made from. */
    fun spare(inUse: Long?) = untouched && id != inUse
    /** Into small bags for the freezer. A frozen one stays frozen, and so do they. What was taken out isn't frozen again. */
    val canSplit get() = thawed == null && leftTenths > 0
    /** Marking it as empty is likely a mistake with this much in it. */
    val asksBeforeEmpty get() = leftTenths > MUCH
    /** So little is left that it may be empty. */
    val maybeEmpty get() = leftTenths < ASK_EMPTY
    /** Can be below zero: the roaster may have put in more, and the scale always counts. Shown as 0. */
    val leftTenths get() = startTenths - usedTenths
    val shownLeft get() = wholeGrams(leftTenths.coerceAtLeast(0))

    /** Days in the freezer, until now or until it was taken out. Null: never there. */
    fun coldDays(today: LocalDate): Int? = frozen?.let { ChronoUnit.DAYS.between(it, thawed ?: today).toInt().coerceAtLeast(0) }
    /** Days since roasting, without the days in the freezer. */
    fun ageDays(today: LocalDate): Int? {
        val r = roasted ?: return null
        val until = if (isFrozen) frozen!! else today
        val cold = if (thawed != null) coldDays(today) ?: 0 else 0
        return (ChronoUnit.DAYS.between(r, until) - cold).toInt().coerceAtLeast(0)
    }
}

private const val MUCH = 100
/** Beans taken from one bag for a brew. [finished]: that bag is empty now. */
data class Draw(val bagId: Long, val tenths: Int, val finished: Boolean)

/** A second bag is only opened when the first had a small leftover, so the first is finished then. Not if this much should still be in it. */
const val SMALL_LEFTOVER = 200
/** Below this a bag may be empty, so the app asks. */
const val ASK_EMPTY = 50

/** [parts]: bag and grams in the order they went on the scale. The last bag is the one in use. */
fun draws(parts: List<Pair<Long, Int>>, left: Map<Long, Int>): List<Draw> {
    val used = LinkedHashMap<Long, Int>()
    parts.forEach { (id, g) -> val sum = (used.remove(id) ?: 0) + g; used[id] = sum }
    return used.filter { it.value > 0 }.toList().let { l ->
        l.mapIndexed { i, (id, g) -> Draw(id, g, i < l.lastIndex && (left[id] ?: 0) - g < SMALL_LEFTOVER) }
    }
}
