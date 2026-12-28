package coffee.core

import kotlinx.serialization.Serializable
import kotlin.math.ceil
import kotlin.math.max

/** "2:41" while it runs, "+0:12" once it's up. */
fun teaClock(left: Double) = if (left > 0) clock(ceil(left)) else "+" + clock(-left)

/** More than this, in tenths, is a cup. */
private const val MOST_LEAVES = 500
/** What the scale says to whoever looks. [g]: tenths, with the leaves that were tared away. [off]: something was taken off it. [was]: what was there before that, if it's worth showing. [cup]: too heavy for leaves, so it has to be tared first. */
data class OnScale(val g: Int, val off: Boolean, val was: Int?) { val cup get() = g > MOST_LEAVES }
fun Tea?.reads(h: Hold, linked: Boolean): OnScale { val add = if (this?.step == TeaStep.Leaves) removed else 0; val g = h.now + add; val off = linked && g < -10; return OnScale(g, off, (h.held + add).takeIf { off && it > 3 }) }

enum class TeaStep { Leaves, Water, Steep }

/**
 * A cup of tea: leaves, water, then the time. Weights in tenths, times in seconds. Nothing of it is kept afterwards.
 * The clock starts with the water by itself: something that's over [POUR] and still rising after [SURE] readings is a pour, a cup put down has settled by then, or nearly.
 * [removed]: what Next tared away, so going back shows the leaves again.
 */
@Serializable data class Tea(
    val chosen: Int = 180, val step: TeaStep = TeaStep.Leaves, /** For this cup: it can still change while it runs. */ val wanted: Int = chosen,
    val leaves: Int? = null, val start: Long? = null, val poured: Int = 0, /** Time is up, and nobody has said so yet. */ val due: Boolean = false, val removed: Int = 0,
    /** For the water, in °C. */ val target: Int = 85, /** The thermometer has been there. */ val probe: Boolean = false, val kettle: Kettle = Kettle(),
    private val last: List<Int> = emptyList(), /** Before the water; unknown until the scale is steady. */ private val base: Int? = null, private val steadyAt: Long = 0,
) {
    /** The clock runs and the scale is still needed. */
    val pouring get() = start != null && step == TeaStep.Water
    /** The water isn't hot or cool enough yet, as far as anybody knows. */
    val waiting get() = start == null && probe
    /** Goes on without its page. */
    val live get() = start != null || waiting
    /** Needs the scale and the thermometer, also when nobody looks. */
    val busy get() = waiting || pouring
    val end get() = start?.let { it + wanted * 1000L }
    fun left(at: Long) = end?.let { (it - at) / 1000.0 } ?: wanted.toDouble()

    fun read(at: Long, t: Int): Tea {
        if (step != TeaStep.Water) return this
        val l = (last + t).takeLast(FLAT); val five = l.takeLast(5); val steady = five.size == 5 && five.max() - five.min() <= 3
        if (start != null) { val b = base ?: 0; val p = max(poured, t - b)
            return if (t < b - 10 || l.size == FLAT && p >= POUR && l.max() - l.min() <= 5) copy(step = TeaStep.Steep, poured = p) else copy(poured = p, last = l) }
        val b = if (steady) t else if (t - five.first() > JUMP || base != null && t < base - 10) null else base
        val pours = b != null && l.size >= SURE && l.takeLast(SURE).all { it - b >= POUR } && t - five.first() >= 10 && (t - five.first()) * 4 >= t - l.takeLast(SURE).first()
        return if (pours) copy(start = steadyAt, poured = t - b, base = b, last = emptyList()) else copy(last = l, base = b, steadyAt = if (steady) at else steadyAt)
    }
    /** The thermometer says [t], or is gone. Once the clock runs the kettle doesn't matter. */
    fun warm(t: Int?, at: Long) = if (start != null || t == null && !probe) this else copy(probe = true, kettle = kettle.read(t, target, at))
    fun target(by: Int) = copy(target = (target + by * DEGREES).coerceIn(TARGETS))
    /** The scale is at zero now. [by]: how many leaves went with it. */
    fun tared(at: Long, by: Int = if (step == TeaStep.Leaves) 0 else removed) = copy(removed = by, last = emptyList(), base = 0, steadyAt = at)
    /** On to the water, with [now] on the scale. A cup isn't leaves. */
    fun next(now: Int) = copy(step = TeaStep.Water, leaves = if (now in 3..MOST_LEAVES) now else leaves, last = emptyList(), base = null)
    /** By hand, if the water wasn't noticed. */
    fun start(at: Long) = if (step == TeaStep.Water && start == null) copy(start = at, base = base ?: last.lastOrNull(), last = emptyList()) else this
    /** The scale is gone, or wanted for something else: the time goes on. */
    fun alone() = if (start != null) copy(step = TeaStep.Steep) else this
    fun up() = if (start != null) copy(step = TeaStep.Steep, due = true) else this
    /** The same leaves once more. */
    fun again() = Tea(chosen, TeaStep.Water, leaves = leaves, removed = removed, target = target, probe = probe)
    /** The step before, null: plain weighing. What's in the cup by now doesn't start the clock again. */
    fun back(): Tea? = when { step == TeaStep.Leaves -> null; start != null -> again(); else -> Tea(chosen, leaves = leaves, removed = removed, target = target, probe = probe, kettle = kettle) }
    fun canTake(by: Int, at: Long) = (wanted + by * STEP).let { it in STEP..MOST && (start == null || start + it * 1000L > at) }
    fun time(by: Int, at: Long) = when { due || !canTake(by, at) -> this; start != null -> copy(wanted = wanted + by * STEP); else -> copy(wanted = wanted + by * STEP, chosen = wanted + by * STEP) }

    companion object { const val STEP = 30; private const val DEGREES = 5; private val TARGETS = 50..100; private const val MOST = 540; private const val POUR = 80; private const val JUMP = 600; private const val SURE = 8; private const val FLAT = 25 }
}
