package coffee.core

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.roundToInt

/** One pour: when it started and ended (seconds in the brew) and the running total in tenths of a gram. */
@Serializable data class Poured(val start: Double, val end: Double, val tenths: Int)
/** [atLeast]: the scale was gone at the end, so more may have been poured. */
@Serializable data class Ended(val seconds: Double, val tenths: Int, val atLeast: Boolean)

/** Water without a stop, in seconds of the brew, and the running [total] in grams after it. A pour can have several, see [PourTracker.follow]. */
@Serializable data class Stream(val from: Double, val to: Double = 0.0, val total: Double = 0.0)

@Serializable enum class Phase { Waiting, Armed, Running, Ended }

/** Everything needed to carry on after the app was closed. */
@Serializable data class Track(
    val phase: Phase = Phase.Armed, val t0: Long = 0,
    val level: Double = 0.0, val rise: Double = 0.0, val stop: Double = 0.0, val from: Double? = null, val base: Double = 0.0,
    val pouring: Boolean = false, val starts: List<Double> = listOf(0.0), val stops: List<Double> = emptyList(), val totals: List<Double> = emptyList(),
    val liftedAt: Double? = null, val finalTenths: Int? = null, val lost: Boolean = false, val ended: Ended? = null,
    /** All the water so far. The last one is still open while [pouring]. */ val streams: List<Stream> = listOf(Stream(0.0)),
)

/**
 * Reads the pours from the weight. The scale itself notices the first pour (stage 3); the rest comes from here.
 * The numbers were found with a real scale (docs/mockups/live). Weights in grams, times in seconds since the first pour.
 */
class PourTracker(profile: Profile, private val doseTenths: Int, track: Track = Track()) {
    var track = track; private set
    /** What the pours follow: the brew's profile, or what's left of it after [follow]. */
    var plan = profile; private set(p) { field = p; targets = p.targets(doseTenths) }
    private var targets = profile.targets(doseTenths)
    private val buf = ArrayDeque<Double>()
    private var jump: Pair<Double, Long>? = null
    private var backAt = 0L

    /** The pour that's running or was last, counted from 0. */
    val pour get() = track.starts.lastIndex
    val ends get() = plan.ends(track.starts)
    fun seconds(at: Long) = if (track.phase == Phase.Running) (at - track.t0) / 1000.0 else track.ended?.seconds ?: 0.0
    /** What's shown: a lifted brewer keeps the last weight. */
    val shownTenths get() = track.ended?.tenths ?: tenths(max(0.0, if (track.liftedAt != null || track.lost) track.level else buf.lastOrNull() ?: track.level))
    val poured: List<Poured> get() = track.starts.mapIndexed { i, s ->
        Poured(s, track.stops.getOrNull(i) ?: max(track.rise, s + .5), tenths(track.totals.getOrNull(i) ?: track.level))
    }.takeIf { track.phase == Phase.Running || track.phase == Phase.Ended && track.t0 > 0 }.orEmpty()

    /** A reading. True: something was put on or taken off before the first pour, so the scale has to be tared and armed again. */
    fun weight(at: Long, tenths: Int): Boolean {
        if (track.phase == Phase.Ended) return false
        val w = tenths / 10.0
        buf.addLast(w); if (buf.size > 20) buf.removeFirst()
        if (track.lost) back(at)
        val t = seconds(at); val running = track.phase == Phase.Running
        if (track.phase == Phase.Waiting) return steady(15, .4) && w > -5
        if (steady(5, .3) && w < -5 && (!running || t < 15 && track.level < 5)) { reset(Phase.Waiting); return false }
        if (!running) return steady(12, .4) && w > 5
        if (t < 15) {
            val p = buf.getOrNull(buf.size - 5)
            if (jump == null && p != null && p > -5 && w - p >= 40) jump = p to at
            jump?.let { (from, since) -> if (at - since > 1100) { jump = null; if (steady(6, .5) && w >= from + 40) return true } }
        }
        if (lifted(at, t, w)) return false
        val m = buf.takeLast(4).let { if (it.size < 4) return false else it.min() }
        if (m > track.level + .3) track = track.copy(level = m, rise = t)
        if (track.pouring) { if (t - track.rise > 2.2) close() }
        else {
            if (m > track.base + .5 && track.from == null) track = track.copy(from = t - .4)
            if (steady(6, .5) && w > (track.totals.getOrNull(pour - 1) ?: 0.0) - 8) undo(w)
            if (m > track.base + 1.5) again(t, m)
        }
        return false
    }

    /** Water again after a stop: a top-up of the same pour, unless that one is full and the next is due, or the plan is over. */
    private fun again(t: Double, m: Double) {
        when (after(t - track.stop, track.totals.getOrNull(pour) ?: 0.0, t)) {
            After.Extra -> if (m > track.base + MORE) next(track.from ?: (t - LATE), t)
            After.Next -> next(t - LATE, t)
            After.Same -> track = track.copy(stops = track.stops.take(pour), pouring = true, rise = t, streams = track.streams + Stream(t - LATE))
        }
    }
    private enum class After { /** A top-up. */ Same, Next, /** Beyond the plan. */ Extra }
    /** What water is that comes at [t], after a stop of [gap] seconds with [total] grams poured. */
    private fun after(gap: Double, total: Double, t: Double): After {
        val i = pour; val full = targets.getOrNull(i)?.let { total / it }
        if (i >= targets.size - 1 && gap >= PAUSE && (full == null || full >= .8)) return After.Extra
        val due = (ends.getOrNull(i) ?: 0.0) - t
        return if (i < targets.size - 1 && full != null && (if (gap >= PAUSE) full >= .8 else full >= .95 && due <= 5)) After.Next else After.Same
    }
    private fun next(start: Double, t: Double) { track = track.copy(starts = track.starts + start, pouring = true, rise = t, streams = track.streams + Stream(start)) }
    private fun close() {
        val i = pour
        track = track.copy(pouring = false, stop = track.rise, base = track.level, from = null,
            stops = track.stops.take(i) + max(track.rise, track.starts[i] + .5), totals = track.totals.take(i) + track.level,
            streams = track.streams.dropLast(1) + track.streams.last().run { copy(to = max(track.rise, from + .5), total = track.level) })
    }
    /** Takes an extra pour back when its weight didn't stay: a swirl or a knock. */
    private fun undo(w: Double): Boolean {
        val i = pour
        if (i < max(1, targets.size) || w - track.totals[i - 1] >= MORE) return false
        val l = track.totals[i - 1]
        track = track.copy(starts = track.starts.take(i), stops = track.stops.take(i), totals = track.totals.take(i), base = l, level = l, streams = track.streams.filter { it.from < track.starts[i] })
        return true
    }

    /**
     * Another profile, also in the middle of the brew. The water so far is read as if it had been this one from the start, so going there and back changes nothing.
     * Targets the water is well past already are left out of the [plan]: the next one is closer.
     */
    fun follow(p: Profile) {
        plan = p; if (track.phase != Phase.Running) return
        val all = track.streams; track = track.copy(starts = listOf(0.0), stops = emptyList(), totals = emptyList())
        all.forEachIndexed { k, r ->
            val open = track.pouring && k == all.lastIndex; val total = if (open) track.level else r.total
            all.getOrNull(k - 1)?.let { b -> val a = after(r.from + LATE - b.to, b.total, r.from + LATE); if (a == After.Next || a == After.Extra && total > b.total + MORE) track = track.copy(starts = track.starts + r.from) }
            if (!open) track = track.copy(stops = track.stops.take(pour) + r.to, totals = track.totals.take(pour) + total)
        }
        while (pour < targets.lastIndex && track.level > (targets[pour] + targets[pour + 1]) / 2.0) plan = plan.passed(pour, track.starts)
    }

    /** Lifting before the last target is a pause. After it, or without coming back, the brew is over from the moment of the lift. */
    private fun lifted(at: Long, t: Double, w: Double): Boolean {
        val up = w < track.level - LIFT
        val since = track.liftedAt
        if (since == null) {
            if (buf.takeLast(3).let { it.size < 3 || it.any { x -> x >= track.level - LIFT } }) return at - backAt < 1000
            if (track.pouring) close()
            track = track.copy(liftedAt = t)
        } else if (!up) {
            track = track.copy(liftedAt = null, finalTenths = null, from = null); buf.clear(); backAt = at
            return true
        }
        tick(at)
        return true
    }

    /** To be called now and then: ends the brew when the brewer stays away. */
    fun tick(at: Long) {
        val up = track.liftedAt ?: return
        if (track.phase != Phase.Running) return
        val last = targets.lastOrNull()
        val done = last != null && track.level >= last * .9
        if (seconds(at) - up >= if (done) 2.0 else AWAY) end(up, false)
    }

    /** Pour-over stage pushed by the scale: 3 when the first water arrives, 5 when everything was lifted. */
    fun stage(at: Long, stage: Int, finalTenths: Int?) {
        if (stage == 3 && track.phase == Phase.Armed) begin(at)
        if (stage == 5 && track.phase == Phase.Running) track = track.copy(finalTenths = finalTenths)
    }
    private fun begin(at: Long) {
        track = Track(phase = Phase.Running, t0 = at, pouring = true)
        buf.lastOrNull()?.let { if (it >= 40) jump = 0.0 to at }
    }
    /** The connection came back and the scale says it has been timing a brew since [seconds] ago. */
    fun startedAlready(at: Long, seconds: Int) { if (track.phase == Phase.Armed) begin(at - seconds * 1000L) }

    /** The last reading counts, unless it was a jump. The level alone lags a little behind while pouring. */
    fun lost(at: Long) {
        if (track.phase != Phase.Running) return
        val w = buf.lastOrNull()?.takeIf { track.liftedAt == null && it > track.level && it < track.level + 8 }
        track = if (w == null) track.copy(lost = true) else track.copy(lost = true, level = w, rise = seconds(at))
    }
    private fun back(at: Long) {
        val w = buf.last(); buf.clear(); buf.addLast(w); backAt = at
        track = track.copy(lost = false)
    }

    /** The Finish button. */
    fun finish(at: Long) {
        if (track.phase == Phase.Running) end(track.liftedAt ?: seconds(at), track.lost)
        else if (track.phase != Phase.Ended) track = track.copy(phase = Phase.Ended, ended = Ended(0.0, 0, track.lost))
    }
    private fun end(seconds: Double, atLeast: Boolean) {
        if (track.pouring) close()
        val f = track.finalTenths?.div(10.0)?.takeIf { kotlin.math.abs(it - track.level) < 8 } ?: track.level
        while (undo(f)) { /* until only real pours are left */ }
        track = track.copy(phase = Phase.Ended, liftedAt = null, totals = track.totals.dropLast(1) + f, ended = Ended(seconds, tenths(f), atLeast))
    }

    fun reset(phase: Phase = Phase.Armed) { buf.clear(); jump = null; track = Track(phase = phase) }

    private fun steady(n: Int, d: Double) = buf.size >= n && buf.takeLast(n).let { it.max() - it.min() <= d }
    private fun tenths(g: Double) = (g * 10).roundToInt()

    private companion object {
        const val PAUSE = 6.0; const val MORE = 5.0; const val LIFT = 15.0; const val AWAY = 20.0; /** This long until water is noticed. */ const val LATE = .4
    }
}
