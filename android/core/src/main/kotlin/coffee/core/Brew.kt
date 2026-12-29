package coffee.core

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.roundToInt

/** [title]: its name everywhere. [weighs]: something is put on the scale, so it's needed there. */
@Serializable enum class Step(val title: String, val weighs: Boolean = false) {
    Start("Beans"), Beans("Beans", true), Purge("Beans", true), Concentrate("Concentrate", true), Distilled("Distilled water", true), Heat("Heat and grind"), Ground("Ground coffee", true), Pour("Pour"), Done("Done")
}

/** Beans on the scale that came from one bag. */
@Serializable data class Part(val bagId: Long, val tenths: Int)

/** Keeps the last steady weight when a cup is lifted off, so taking it away doesn't lose what was measured. [now]: what the scale says this moment. */
@Serializable data class Hold(val last: List<Int> = emptyList(), val held: Int = 0, val shown: Int = 0) {
    fun read(tenths: Int): Hold {
        val l = (last + tenths).takeLast(5)
        val h = if (l.size == 5 && l.max() - l.min() <= 3 && tenths > -10) tenths else held
        return Hold(l, h, if (tenths < -10) h else tenths)
    }
    val now get() = last.lastOrNull() ?: 0
}

/** One reading of the thermometer. */
@Serializable data class Degrees(val at: Long, val t: Int)

/**
 * The kettle: up to the boil, then down to the target. Whole degrees, about one reading a second.
 * [topAt]: when it was last as hot as [top]. While it heats the readings jump by ten degrees, so only 8 seconds below that mean it cools.
 * [air]: the lowest reading since the probe was taken out of the water. Meanwhile [now] stays what the water had.
 */
@Serializable data class Kettle(val now: Int? = null, val top: Int = 0, val low: Int = 200, val cooling: Boolean = false, val reheating: Boolean = false, val recent: List<Degrees> = emptyList(), val air: Int? = null, val topAt: Long = 0) {
    fun read(t: Int?, target: Int, at: Long): Kettle {
        if (t == null) return copy(now = now.takeIf { air != null }, recent = emptyList())
        val l = recent.filter { at - it.at in 0..WINDOW } + Degrees(at, t)
        if (air != null) {
            val steady = t >= 60 && at - l.first().at >= WINDOW * 4 / 5 && l.maxOf { it.t } - l.minOf { it.t } <= 1
            return if (t - air >= FALL || steady) copy(air = null).water(t, target, at).copy(recent = listOf(Degrees(at, t))) else copy(recent = l, air = minOf(air, t))
        }
        // water in a kettle loses about a degree in 10 seconds, a probe in the air many
        var i = l.indexOfLast { it.t - t >= FALL }; while (i > 0 && l[i - 1].t - l[i].t >= 2) i--
        val was = l.getOrNull(i)?.t
        return if (cooling && was != null) copy(now = was, low = minOf(low, was), reheating = false, recent = l, air = t) else water(t, target, at).copy(recent = l)
    }
    private fun water(t: Int, target: Int, at: Long): Kettle {
        // after a gap nobody knows what happened meanwhile
        val topAt = if (t >= top || recent.isEmpty()) at else topAt; val top = max(top, t)
        if (!cooling) return Kettle(t, top, 200, top >= max(target, 80) && t < top && at - topAt >= WINDOW * 4 / 5, false, topAt = topAt)
        val low = minOf(low, t)
        val re = if (reheating) t < target else target - low >= 2 && t > low
        return copy(now = t, top = top, low = if (reheating && !re) t else low, reheating = re)
    }
    fun state(target: Int): Heat = when {
        now == null -> Heat.Missing
        !cooling || reheating -> if (target >= BOIL && now >= BOIL) Heat.Ready else Heat.Heating
        now > target -> Heat.Cooling
        target - now >= 2 -> Heat.Under
        else -> Heat.Ready
    }
    /** Still at 100 °C. While it boils the readings fall below that for up to 2 seconds. */
    fun boils(at: Long) = recent.any { it.t >= BOIL && at - it.at < 3000 }
    /** What it does, in a word. */
    fun word(target: Int) = when (state(target)) { Heat.Missing -> ""; Heat.Heating -> "heating"; Heat.Cooling -> "cooling"; Heat.Ready -> "ready"; Heat.Under -> "*${target - now!!}°* under" }
    /** What's worth an alert now, and wasn't yet with the reading before, [was]. */
    fun alert(was: Kettle, target: Int): Alert? {
        val s = state(target); val before = was.state(target)
        return when {
            top >= BOIL && was.top < BOIL -> Alert.Boil
            // boiling water as the target has rung already
            target < BOIL && s == Heat.Ready && before != Heat.Ready && before != Heat.Under -> Alert.Ready
            // by the lowest so far: back and forth between two degrees is one alert
            s == Heat.Cooling && low <= target + 1 && was.low > target + 1 -> Alert.Near
            else -> null
        }
    }
    private companion object { const val WINDOW = 10_000L; const val FALL = 3; const val BOIL = 100 }
}
enum class Heat { Missing, Heating, Cooling, Ready, Under }
/** The water: at 100 °C, one degree above the target on the way down, at the target. */
enum class Alert { Boil, Near, Ready }

/** The water mixed: what's wanted is in [Brew.strength]. [strength] is what it became. */
@Serializable data class Mixed(val tenths: Int, val strength: Int, val leftover: Boolean = false)

/**
 * One running brew. Every change gives a new one, which is written to disk, so a brew survives leaving the app.
 * [strength] and [target] are what was wanted; [mixed] and [kettleAt] what was measured.
 */
@Serializable data class Brew(
    val coffeeId: Long, val coffee: String, val bagId: Long,
    val brewer: Brewer, val grinder: Grinder, val profile: Profile, val grind: Int, val strength: Int, val target: Int,
    val extraG: Int = 10, val best: Set<Int> = emptySet(),
    /** Strength of the water mixed last, whatever the coffee. Null: none yet, so there's no "same water". */
    val lastMix: Int? = null,
    val step: Step = Step.Start, val tared: Boolean = false, val hold: Hold = Hold(),
    /** The step the scale was tared for last. Until the next tare, going back there shows the same weight again. */
    val zero: Step? = null,
    val parts: List<Part> = emptyList(), val weighed: Int = 0, val dose: Int? = null,
    val concentrate: Int = 0, val mixed: Mixed? = null,
    val probe: Boolean = false, val kettle: Kettle = Kettle(), val kettleAt: Int? = null,
    val ground: Int? = null, val track: Track? = null, /** What's left of [profile], if it was chosen after some of its targets were passed. */ val plan: Profile? = null, val flowTenths: Int = 0, val savedId: Long? = null,
) {
    /** Something was weighed, so leaving means the brew goes on. */
    val live get() = step != Step.Done && (step > Step.Beans || dose != null || parts.isNotEmpty() || weighing && hold.shown >= 10)
    /** Needs the scale and the thermometer, also when nobody looks: from the first step on, with nothing weighed yet. */
    val busy get() = live || step == Step.Beans
    /** Beans on the scale that aren't settled yet, also while a look back at the start screen is taken. */
    private val weighing get() = step == Step.Beans && tared || step == Step.Start && zero == Step.Beans
    val need get() = Water.need(dose ?: 150, profile, extraG)
    /** The dose the pour targets follow. */
    val pourDose get() = ground ?: dose ?: 150
    /** What the pour follows. */
    val course get() = plan ?: profile
    val fill get() = Water.total(need.toDouble(), concentrate / 10.0, strength)
    /** What was weighed isn't on the scale right now. */
    val off get() = (step.weighs || step == Step.Pour) && hold.now < -10 || step == Step.Pour && track?.phase == Phase.Running && track.liftedAt != null
    /** The weight that counts while it's off. Null: nothing was weighed yet. */
    val kept get() = when (step) {
        Step.Beans, Step.Concentrate, Step.Ground -> if (tared) hold.held else 0
        Step.Purge -> purged()
        Step.Distilled -> max(concentrate, hold.held)
        Step.Pour -> track?.takeIf { it.phase == Phase.Running }?.let { (it.level * 10).roundToInt() } ?: 0
        else -> 0
    }.takeIf { off && it >= 10 }
    val beansNow get() = if (weighing) max(0, hold.shown) else weighed
    /** In this bag after what's been weighed, in tenths. Null: it's finished, because the next one was opened. */
    fun leftIn(b: Bag): Int? = (b.leftTenths - fromBag(b.id)).takeIf { b.id == bagId || it >= SMALL_LEFTOVER }?.let { max(0, it) }
    fun fromBag(id: Long) = parts.filter { it.bagId == id }.sumOf { it.tenths } +
        if (id == bagId && weighing) max(0, beansNow - parts.sumOf { it.tenths }) else 0

    fun scale(tenths: Int, flow: Int = 0) = copy(hold = hold.read(tenths), flowTenths = flow.coerceAtLeast(0))
    fun thermometer(t: Int?, at: Long) = copy(probe = true, kettle = kettle.read(t, target, at))

    /** The scale has been tared. What this step had measured before is gone. */
    fun tare(): Brew = copy(tared = true, hold = Hold(), zero = step).run {
        when (step) {
            Step.Beans -> copy(parts = emptyList(), weighed = 0, dose = null)
            Step.Concentrate -> copy(concentrate = 0, mixed = null)
            Step.Ground -> copy(ground = null)
            else -> this
        }
    }
    val canTare get() = step == Step.Beans || step == Step.Concentrate || step == Step.Ground

    /** A second bag of the same coffee, scanned while weighing: the rest comes from that one. */
    fun secondBag(id: Long): Brew {
        if (step != Step.Beans || id == bagId) return this
        val more = beansNow - parts.sumOf { it.tenths }
        return copy(bagId = id, parts = if (tared && more >= 4) parts + Part(bagId, more) else parts)
    }

    private fun go(s: Step) = copy(step = s, tared = false, hold = Hold())
    /** Back on a step the scale is still tared for: [tenths] were on it, and more can be added. */
    private fun again(s: Step, tenths: Int) = copy(step = s, tared = true, hold = Hold(listOf(tenths), tenths, tenths))
    private fun mix() = Mixed(hold.shown, Water.strength(concentrate / 10.0, hold.shown / 10.0))

    val canNext get() = when (step) {
        Step.Beans -> if (tared) hold.shown >= 10 else dose != null
        Step.Concentrate -> if (tared && hold.shown >= 1) true else mixed != null || lastMix != null
        else -> true
    }

    fun next(): Brew = if (!canNext) this else when (step) {
        Step.Start -> if (zero == Step.Beans) again(Step.Beans, hold.shown) else go(Step.Beans)
        Step.Beans -> if (!tared) go(Step.Concentrate) else {
            val w = hold.shown; val more = w - parts.sumOf { it.tenths }
            copy(step = Step.Purge, weighed = w, parts = parts + Part(bagId, more))
        }
        Step.Purge -> copy(dose = purged()).go(Step.Concentrate)
        Step.Concentrate -> when {
            tared && hold.shown >= 1 -> copy(step = Step.Distilled, concentrate = hold.shown)
            mixed != null -> go(Step.Heat)
            else -> copy(mixed = Mixed(need * 10, lastMix!!, leftover = true)).go(Step.Heat)
        }
        // back here with the empty jug on the scale: what was mixed stays
        Step.Distilled -> copy(mixed = mixed?.takeIf { !it.leftover && hold.shown < concentrate } ?: mix()).go(Step.Heat)
        Step.Heat -> if (zero == Step.Ground) again(Step.Ground, hold.shown) else go(Step.Ground)
        Step.Ground -> copy(ground = if (tared) hold.shown.takeIf { it >= 10 } else ground, zero = null).go(Step.Pour)
        Step.Pour, Step.Done -> this
    }
    /** Beans left after the purge. A cup lifted off for a moment, or more than was weighed, doesn't count. */
    fun purged() = listOf(hold.shown, hold.held).firstOrNull { it in 10..weighed } ?: weighed

    val canBack get() = step != Step.Start && (step != Step.Done || savedId != null)
    /**
     * One step back, from anywhere. What was weighed is kept, and as long as the scale wasn't tared since, it can be added to.
     * A pour, running or finished, can only start over, so that goes back to the ground coffee.
     */
    fun back(): Brew = if (!canBack) this else when (step) {
        Step.Start -> this
        Step.Beans -> copy(step = Step.Start, tared = false)
        Step.Purge -> copy(step = Step.Beans, parts = parts.dropLast(1))
        Step.Concentrate -> if (zero == Step.Beans) again(Step.Purge, dose ?: weighed) else go(Step.Beans)
        // with the distilled water in, it's too late to add concentrate
        Step.Distilled -> if (hold.shown > concentrate + 10) copy(mixed = mix()).go(Step.Concentrate) else again(Step.Concentrate, concentrate)
        Step.Heat -> mixed?.takeIf { zero == Step.Concentrate && !it.leftover }?.let { again(Step.Distilled, it.tenths) } ?: go(Step.Concentrate)
        Step.Ground -> copy(step = Step.Heat, tared = false)
        Step.Pour, Step.Done -> copy(track = null, plan = null, kettleAt = null, savedId = null).go(Step.Ground)
    }

    /** The first water: from now on the kettle's temperature is known, if it was measured on the way down from the boil. */
    fun pouring(t: Track) = copy(track = t, kettleAt = if (track?.phase != Phase.Running && t.phase == Phase.Running) kettle.now?.takeIf { probe && kettle.cooling } else kettleAt)
    fun done(t: Track) = copy(step = Step.Done, track = t)

    /** Beans to take off the bags: what was poured into the cup, purge included. */
    fun used(): List<Pair<Long, Int>> {
        val l = parts.map { it.bagId to it.tenths }
        val open = if (weighing) beansNow - parts.sumOf { it.tenths } else 0
        return if (open >= 4) l + (bagId to open) else l
    }
    val purge get() = dose?.let { (weighed - it).coerceAtLeast(0) } ?: 0
}
