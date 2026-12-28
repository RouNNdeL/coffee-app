package coffee.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.ble.Link
import coffee.app.brew.TeaHolder
import coffee.core.*
import coffee.core.Button
import kotlinx.coroutines.delay
import kotlin.math.*

interface ScaleActions { fun tare(); fun tea(); fun next(); fun start(); fun again(); fun finish(); fun back(); fun time(by: Int); fun target(by: Int); fun dismiss(); fun connect() }
fun TeaHolder.actions(connect: () -> Unit) = object : ScaleActions {
    override fun tare() = this@actions.tare(); override fun tea() = open(); override fun next() = this@actions.next(); override fun start() = this@actions.start(); override fun again() = this@actions.again()
    override fun finish() = this@actions.finish(); override fun back() = this@actions.back(); override fun time(by: Int) = this@actions.time(by); override fun target(by: Int) = this@actions.target(by); override fun dismiss() = this@actions.dismiss(); override fun connect() = connect()
}

/** The dial: how far it turns per gram, a line every, a number every. Each step keeps its own, so it never zooms while weighing. */
private val FINE = Triple(9.2, .2, 1.0); private val COARSE = Triple(.72, 5.0, 25.0)

/** What's left of the time, moving on by itself. */
@Composable fun teaLeft(t: Tea, now: () -> Long): Double {
    var at by remember { mutableLongStateOf(now()) }; val run = t.start != null; LaunchedEffect(run) { while (run) { at = now(); delay(100) } }
    return t.left(max(at, t.start ?: 0))
}

/** The scale by itself, and tea on it. A dial, one large number, one more reading below it. Every part keeps its place on every step. */
@Composable fun ScalePage(tea: Tea?, hold: Hold, temp: Int?, link: Link, now: () -> Long, on: ScaleActions, /** The water boils. */ ringing: Boolean = false) = FixedText {
    val linked = link == Link.On; val step = tea?.step; val steep = step == TeaStep.Steep; val runs = tea?.start != null; val left = if (tea != null) teaLeft(tea, now) else 0.0
    val leaves = step == TeaStep.Leaves; val scale = tea.reads(hold, linked); val (g, off, was) = scale
    val kettle = tea?.takeIf { it.waiting }?.kettle; val degrees = kettle?.now ?: temp; val ready = kettle?.state(tea.target) == Heat.Ready
    val tone = if (leaves) Tone.Leaf else if (step == TeaStep.Water) Tone.Water else Tone.Time
    val ring = if (steep) Ring(max(0.0, left), .48, 10.0, 30.0, bands = listOf(1e4 to Tone.Tea), time = true)
        else (if (leaves) FINE else COARSE).let { (per, tick, label) -> Ring(if (linked) max(0, g) / 10.0 else 0.0, per, tick, label, was?.div(10.0) ?: 0.0, listOfNotNull(was?.div(10.0)), listOf(1e4 to tone), keep = tone) }
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
        val w = min(maxWidth.value, 430f); val h = maxHeight.value; val q = dialScale(h); val small = h < 640; val top = if (small) 72f else 84f
        val paint = rememberDial(); val soft by soften(ring.value, if (steep) "time" else "$leaves", if (steep) Double.MAX_VALUE else 45 / ring.per)
        Box(Modifier.width(w.dp).fillMaxHeight()) {
            Canvas(Modifier.fillMaxSize()) { inDp { c -> paint.draw(c, w, top, q, size.height / density, listOf(ring), soft); paint.pointer(c, w, top) } }
            if (tea != null) Steps(tea, Modifier.align(Alignment.TopCenter).padding(top = if (small) 0.dp else 4.dp).height(50.dp))
            Column(Modifier.fillMaxSize().padding(18.dp, (top + w * .06f + q * 98).dp, 18.dp, if (small) 10.dp else 14.dp)) {
                Spacer(Modifier.weight(1f))
                BigNumber(if (steep) Face(teaClock(left), 4, "") else Face(if (linked) grams(g) else "–", if (linked) 5 else 3, "g", dimNumber = off || !linked), w, h, Step.Pour)
                Spacer(Modifier.height(if (small) 14.dp else 24.dp))
                val size = if (small) 38 else 50
                Row(Modifier.fillMaxWidth().height((size * 1.15f).dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    @Composable fun reading(v: String, u: String, color: Color = C.ink) = T(unit(v, u, .42.em), size, color, W5, font = Digits, height = 1.1, spacing = -.05, lines = 1)
                    if (steep) Unit else if (runs) { Drawn(pictures.step(TeaStep.Steep), R.drawable.ic_clock, size * .62f, C.tea); reading(teaClock(left), "") }
                    else if (was != null) reading(grams(was), "g")
                    else if (degrees != null) { StepPicture(Step.Heat, size * .86f); reading("$degrees", "°C", if (ready) C.ready else C.ink) }
                }
                val row = if (small) 42.dp else 46.dp; val word = if (small) 16 else 18; val above = row + 6.dp
                Box(Modifier.fillMaxWidth().weight(6f)) {
                    // with a thermometer it keeps clear of the word and the target on every step, and makes room for the button
                    Column(if (tea?.probe == true) Modifier.padding(top = (word * 1.3f).dp, bottom = above) else Modifier) { if (ringing) Unit else { pictures.Live({ tea.scene(ring.value, left) }, emptyList(), Modifier.fillMaxWidth().weight(5f).heightIn(max = 190.dp).padding(vertical = 6.dp)); Spacer(Modifier.weight(1f)) } }
                    if (kettle != null) {
                        if (was == null && !ringing) T(stars(kettle.word(tea.target)), word, C.quiet, modifier = Modifier.align(Alignment.TopCenter), height = 1.3, lines = 1)
                        Boils(ringing, small, 0.dp, Modifier.fillMaxSize().padding(bottom = above), on::dismiss)
                        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).height(row)) { Stepper("Target", "", "${tea.target} °C", small, on::target) }
                    }
                }
                Box(Modifier.fillMaxWidth().height(row)) { if (tea != null && !tea.due) Stepper("Time", "", clock(tea.wanted.toDouble()), small, on::time) }
                Row(Modifier.fillMaxWidth().padding(top = if (small) 10.dp else 14.dp), Arrangement.spacedBy(8.dp)) {
                    @Composable fun key(text: String, loud: Boolean, icon: Int? = null, tap: () -> Unit) = Big(text, Modifier.weight(1f), loud, height = if (small) 50.dp else 58.dp, icon = icon, tint = C.leaf, onClick = tap)
                    if (tea != null && tea.due) { key("Again", false, tap = on::again); key("Finish", true, tap = on::finish) }
                    else if (runs) key("Finish", false, tap = on::finish)
                    else if (!linked) Big(if (link == Link.Connecting) "Connecting" else "Connect scale", Modifier.weight(1f), enabled = link != Link.Connecting, height = if (small) 50.dp else 58.dp, onClick = on::connect)
                    else if (tea == null) { key("Tare", true, tap = on::tare); key("Tea", false, R.drawable.ic_leaf, on::tea) }
                    // with a cup on the scale Tare comes first, with leaves in it Next
                    else if (leaves) scale.cup.let { cup -> key("Tare", cup, tap = on::tare); key("Next", !cup, tap = on::next) }
                    else { key("Tare", false, tap = on::tare); key("Start", false, tap = on::start) }
                }
            }
            if (tea != null) Corner(R.drawable.ic_back, "Back", Modifier.align(Alignment.TopStart), on::back)
        }
    }
}

/** The three steps. A finished one says what was weighed. */
@Composable private fun Steps(t: Tea, modifier: Modifier) {
    val name = t.step.name; val n = t.step.ordinal; val said = listOf(t.leaves?.let(::grams), "${wholeGrams(t.poured)}")
    Row(modifier.clearAndSetSemantics { contentDescription = "Step ${n + 1} of 3: $name" + listOf("leaves", "water").filterIndexed { i, _ -> i < n && said[i] != null }.withIndex().joinToString("") { ", ${said[it.index]} g ${it.value}" } }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        listOf(R.drawable.ic_leaf to C.leaf, R.drawable.ic_step_water to C.steps[1], R.drawable.ic_clock to C.tea).forEachIndexed { i, (icon, color) ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Drawn(pictures.step(TeaStep.entries[i]), icon, 23, color, i <= n)
                if (i == n) T(name, 20, weight = W6, lines = 1) else if (i < n) said[i]?.let { T(unit(it, "g", 13.sp), 18, weight = W5, font = Digits, lines = 1) }
            }
        }
    }
}
