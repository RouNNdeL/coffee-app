package coffee.core

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Colours of the bands on the dial. */
enum class Tone { Cup, Beans, Grounds, Concentrate, Water, Coffee, Time, Over, Leaf, Tea }

/**
 * One ring of the dial, turning under the pointer. [value] is at the pointer, [per] degrees per unit, a line every [tick], a number every [label].
 * [next]: the grey band up to a target. [bands]: colour up to that value. [keep]: the band up to [next] is what was weighed before it was lifted off, in this colour, dimmed. [names]: marks with a text of their own.
 */
data class Ring(
    val value: Double, val per: Double, val tick: Double, val label: Double, val next: Double = 0.0, val marks: List<Double> = emptyList(),
    val bands: List<Pair<Double, Tone>> = emptyList(), val names: Map<Double, String> = emptyMap(),
    val min: Double = 0.0, val max: Double = 1e4, val time: Boolean = false, val grind: GrindScale? = null, val keep: Tone? = null,
)
data class Field(val label: String, val value: String, val unitAfter: Boolean = false, val dim: Boolean = false)
/** The kettle, on a page about something else. */
data class Warm(val degrees: Int, val word: String, val ready: Boolean)
enum class Button { None, Quiet, Loud }

/** Everything the brew screen shows for one moment. In texts, *stars* mark the bright part. [digits]: room kept for the number. [kept]: what was weighed, while it's off the scale. */
data class Face(
    val number: String, val digits: Int, val unit: String, val sub: String = "",
    val second: String? = null, val dimNumber: Boolean = false, val dimSecond: Boolean = false, val fields: List<Field> = emptyList(),
    val rings: List<Ring> = emptyList(), val next: String? = null, val nextOn: Boolean = true, val nextButton: Button = Button.Loud,
    val tare: Button = Button.None, val kept: String? = null, val warm: Warm? = null,
)

/** How far the grind ring turns per setting while brewing. */
const val GRIND_DEGREES = 3.6
const val OVER_CONCENTRATE = 10; const val OVER_WATER = 40; const val OVER_POUR = 3

private fun Brew.heating(t: Int) = when (kettle.state(target)) { Heat.Heating -> "heating"; Heat.Ready -> "ready"; Heat.Under -> "*${target - t}°* under"; else -> "cooling" }
/** The kettle's ring: the target is a mark, what's above it is red. */
private fun Brew.degrees(t: Int) = Ring(t.toDouble(), 3.0, 1.0, 5.0, if (kettle.state(target) in listOf(Heat.Heating, Heat.Under)) target.toDouble() else 0.0, listOf(target.toDouble()),
    listOf(target.toDouble() to Tone.Water, 1e4 to Tone.Over), max = 100.0)
private fun beans(v: Int, tone: Tone) = Ring(v / 10.0, 25 / 15.0, .5, 5.0, bands = listOf(1e4 to tone))
private fun coffee(v: Double, next: Double, marks: List<Double>, to: Double = 1e4, near: Boolean = true) =
    if (near) Ring(v, .45, 2.0, 20.0, next, marks, listOf(to to Tone.Coffee, 1e4 to Tone.Over)) else Ring(v, 25 / 135.0, 5.0, 50.0, next, marks, listOf(to to Tone.Coffee, 1e4 to Tone.Over))
private fun time(v: Double, next: Double = 0.0, marks: List<Double> = emptyList()) = Ring(v, .75, 2.0, 20.0, next, marks, listOf(1e4 to Tone.Time), time = true)
private fun over(v: Int, to: Int) = "*${v - to}* g over"
private fun whole(tenths: Int) = "${wholeGrams(tenths)}".replace('-', '−')

/**
 * The number is always the scale's newest reading, below zero too. It never waits to see where a fall ends, and never jumps back to an earlier weight.
 * With the cup off the scale, what was weighed stands below it, and as a band on the dial.
 */
fun Brew.face(at: Long, linked: Boolean, connecting: Boolean = false): Face {
    val f = still(at, linked, connecting); if (!off || !linked || track?.lost == true) return f
    val now = hold.now; val k = kept; val rounded = step == Step.Distilled || step == Step.Pour
    val tone = when (step) { Step.Concentrate -> Tone.Concentrate; Step.Distilled -> Tone.Water; Step.Ground -> Tone.Grounds; Step.Pour -> Tone.Coffee; else -> Tone.Beans }
    return f.copy(number = if (rounded) whole(now) else grams(now), digits = if (rounded) 4 else 6, dimNumber = true, sub = if (k == null) f.sub else "", kept = k?.let { if (rounded) whole(it) else grams(it) },
        rings = f.rings.mapIndexed { i, r -> if (i > 0) r else r.copy(value = max(0, now) / 10.0).let { if (k == null) it else it.copy(next = k / 10.0, marks = listOf(k / 10.0), names = emptyMap(), keep = tone) } })
}

/** [linked]: the scale is connected; [connecting]: it's trying. [at]: now, for the clock of the pour. */
private fun Brew.still(at: Long, linked: Boolean, connecting: Boolean): Face {
    val pouring = step == Step.Pour && track?.phase == Phase.Running
    if (!linked && (step.weighs || step == Step.Pour && !pouring))
        return Face("–", 3, "g", rings = listOf(beans(0, Tone.Cup)), next = if (connecting) "Connecting" else "Connect scale", nextOn = !connecting)
    fun next(on: Boolean = canNext, label: String = "Next") = Triple(label, on, if (label == "Next") Button.Loud else Button.Quiet)
    fun Face.with(b: Triple<String, Boolean, Button>, tare: Button = Button.None) =
        copy(next = b.first, nextOn = b.second, nextButton = if (tare == Button.Loud && !b.second) Button.Quiet else b.third, tare = tare)

    return when (step) {
        Step.Start -> Face("", 0, "")
        Step.Beans -> if (!tared) Face(grams(hold.shown), 5, "g", rings = listOf(beans(hold.shown, Tone.Cup)))
            .with(dose?.let { next(true, "Keep ${grams(it)} g") } ?: next(false), Button.Loud)
        else Face(grams(hold.now), 4, "g", rings = listOf(beans(beansNow, Tone.Beans))).with(next(), Button.Quiet)

        Step.Purge -> { val out = weighed - purged()
            val now = if (hold.last.isEmpty()) weighed else hold.now
            Face(grams(now), 4, "g", "purge *${grams(out)}* g", rings = listOf(beans(max(0, now), Tone.Beans))).with(Triple(if (out < 1) "Skip purge" else "Next", true, Button.Loud)) }

        Step.Concentrate -> {
            val same = mixed?.let { "Keep ${wholeGrams(it.tenths)} g" } ?: lastMix?.let { "Same water, $it%" }
            if (!tared) Face(grams(hold.shown), 5, "g", rings = listOf(Ring(hold.shown / 10.0, 1.0, 1.0, 10.0, bands = listOf(1e4 to Tone.Cup))))
                .with(same?.let { next(true, it) } ?: next(false), Button.Loud)
            else {
                val want = (Water.concentrate(need.toDouble(), strength) * 10).roundToInt(); val v = max(0, hold.shown); val past = v - want >= OVER_CONCENTRATE
                Face(grams(hold.now), 4, "g", if (past) "*${grams(v - want)}* g over" else "of *${grams(want)}* g",
                    rings = listOf(Ring(v / 10.0, 1.0, 1.0, 10.0, want / 10.0, listOf(want / 10.0), listOf((if (past) want / 10.0 else 1e4) to Tone.Concentrate, 1e4 to Tone.Over))))
                    .with(if (v < 1 && same != null) next(true, same) else next(v >= 1), Button.Quiet)
            }
        }
        Step.Distilled -> {
            val w = max(concentrate, hold.shown); val lim = fill; val past = w - lim * 10 >= OVER_WATER
            val early = concentrate / 10.0 * 757 / strength; val short = early < need * .91
            Face(whole(hold.now), 3, "g", if (past) over(wholeGrams(w), lim.roundToInt()) else "of *${lim.roundToInt()}* g",
                fields = listOf(Field("now", "${Water.strength(concentrate / 10.0, w / 10.0)}%")) + if (short) emptyList() else listOf(Field("target", "$strength%")),
                rings = listOf(Ring(max(0, hold.now) / 10.0, 25 / 135.0, 10.0, 50.0, lim, if (short) listOf(early, need.toDouble()) else listOf(lim),
                    listOf(concentrate / 10.0 to Tone.Concentrate, (if (past) lim else 1e4) to Tone.Water, 1e4 to Tone.Over), if (short) mapOf(early to "$strength%") else emptyMap())))
                .with(next(true))
        }
        Step.Heat -> {
            val g = Ring(grind.toDouble(), GRIND_DEGREES, 1.0, grinder.scale.major.toDouble(), marks = best.map { it.toDouble() }, min = grinder.scale.range.first.toDouble(), max = grinder.scale.range.last.toDouble(), grind = grinder.scale)
            val t = kettle.now
            if (!probe || t == null) Face("$target", 2, "°C", "target, no thermometer", rings = listOf(Ring(target.toDouble(), 3.0, 1.0, 5.0, marks = listOf(target.toDouble()), max = 100.0), g)).with(next(true))
            else Face("$t", 2, "°C", heating(t), rings = listOf(degrees(t), g)).with(next(true))
        }
        Step.Ground -> {
            val t = kettle.now?.takeIf { probe }; val water = t?.let { listOf(degrees(it)) }.orEmpty(); val warm = t?.let { Warm(it, heating(it), kettle.state(target) == Heat.Ready) }
            if (!tared) Face(grams(hold.shown), 5, "g", warm = warm, rings = listOf(Ring(hold.shown / 10.0, 25 / 135.0, 5.0, 50.0, bands = listOf(1e4 to Tone.Cup))) + water)
                .with(Triple(ground?.let { "Keep ${grams(it)} g" } ?: "Skip", true, Button.Quiet), Button.Loud)
            else Face(grams(hold.shown), 4, "g", dose?.let { "*${grams(it)}* g beans" } ?: "", warm = warm, rings = listOf(beans(max(0, hold.shown), Tone.Grounds)) + water).with(next(true), Button.Quiet)
        }
        Step.Pour -> pourFace(at, linked)
        Step.Done -> { val e = track?.ended ?: Ended(0.0, 0, false); val l = PourTracker(profile, pourDose, track ?: Track()).poured.map { wholeGrams(it.tenths).toDouble() }
            Face(clock(e.seconds), 4, "min", "${if (e.atLeast) "at least " else ""}*${wholeGrams(e.tenths)}* g", rings = listOf(coffee(e.tenths / 10.0, 0.0, l, near = false)), next = "Done") }
    }
}

private fun Brew.pourFace(at: Long, linked: Boolean): Face {
    val targets = profile.targets(pourDose); val marks = targets.map { it.toDouble() }
    val t = track ?: Track(); val p = PourTracker(profile, pourDose, t); val free = profile.free
    if (t.phase != Phase.Running) return Face(whole(hold.now), 3, "g", if (free) "" else "pour to *${targets[0]}* g",
        fields = listOf(Field("time", "0:00"), Field("g/s", "0.0", true)), rings = listOf(coffee(0.0, marks.firstOrNull() ?: 0.0, marks), time(0.0, if (free) 0.0 else p.ends[0], p.ends)))
    val s = p.seconds(at)
    val shown = if (linked && !t.lost) hold.now else if (t.lost || t.liftedAt != null) (t.level * 10).roundToInt() else max(0, hold.shown); val w = wholeGrams(shown)
    if (!linked || t.lost) return Face("$w", 3, "g", "scale lost, connecting", "*${clock(s)}*min", dimNumber = true, rings = listOf(coffee(w.toDouble(), 0.0, marks), time(s)), next = "Finish", nextButton = Button.Quiet)

    val i = p.pour; val target = targets.getOrNull(i); val last = i >= targets.size - 1; val pouring = t.pouring && t.liftedAt == null
    val end = p.ends.getOrNull(i) ?: 0.0; val d = end - s; val due = !pouring && !last && d <= 0
    val past = target != null && w - target >= OVER_POUR
    val sub = when {
        pouring && target == null -> ""
        pouring -> if (past) over(w, target!!) else "of *$target* g"
        last -> "poured"
        else -> "next *${targets[i + 1]}* g"
    }
    val count = if (d > 0) ceil(d).toInt() else (s - t.starts[i]).toInt()
    val rate = Field("g/s", grams(flowTenths), true, dim = !pouring && (last || d > 0))
    return Face(whole(shown), 3, "g", sub, if (last) "*${clock(s)}*min" else "*$count*s ${if (d > 0) "to next pour" else "so far"}",
        dimNumber = !pouring && !due, dimSecond = pouring || due,
        fields = if (last) (if (pouring) listOf(rate) else emptyList()) else listOf(Field("time", clock(s)), rate),
        rings = listOf(
            coffee(max(0, shown) / 10.0, if (last) (if (pouring) target?.toDouble() ?: 0.0 else 0.0) else targets[if (pouring) i else i + 1].toDouble(), marks, if (past) target!!.toDouble() else 1e4),
            time(s, if (last) 0.0 else end, p.ends.mapIndexed { j, e -> if (j < i) t.starts[j + 1] else e })),
        next = if (t.liftedAt != null) "Finish" else null, nextButton = Button.Quiet)
}

/** One line of the summary. Time follows the profile: how long the pour took with its wait, or when it ended. */
data class PourLine(val time: String, val until: Boolean, val grams: Int, val flow: String)
fun pourLines(profile: Profile, poured: List<Poured>, end: Double): List<PourLine> = poured.mapIndexed { i, p ->
    val from = p.start.roundToInt(); val to = (poured.getOrNull(i + 1)?.start ?: end).roundToInt(); val at = profile.pours.getOrNull(i)?.endsAt == true
    val g = p.tenths - (poured.getOrNull(i - 1)?.tenths ?: 0)
    PourLine(if (at) clock(to.toDouble()) else "${to - from}", at, wholeGrams(p.tenths), grams((g / (p.end - p.start).coerceAtLeast(.5)).roundToInt()))
}
