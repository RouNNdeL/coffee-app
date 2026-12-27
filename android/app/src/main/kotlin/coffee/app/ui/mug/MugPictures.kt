package coffee.app.ui.mug

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coffee.app.data.CoffeeView
import coffee.app.ui.*
import coffee.core.*
import coffee.core.Scene.What
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import kotlin.math.abs

/** Seconds, going on while [on]. Without animations it stays 0. Read it while drawing, or the page is composed anew all the time. */
@Composable private fun seconds(on: Boolean): State<Float> { val t = remember { mutableFloatStateOf(0f) }; val going by rememberUpdatedState(on)
    if (LocalMotion.current) LaunchedEffect(Unit) { while (true) { snapshotFlow { going }.first { it }; val from = t.floatValue; var first = 0L
        // never rests with its eyes shut
        while (going || blinks(t.floatValue)) withInfiniteAnimationFrameMillis { if (first == 0L) first = it; t.floatValue = from + (it - first) / 1000f } } }
    return t
}
/** How long something moves by itself. After that it rests until something happens: a page that's only looked at shouldn't use up the battery. */
private const val PLAYS = 9000L

/** Asleep while all of it is in the freezer or gone, sad when hardly any is left. */
private val CoffeeView.mood get() = if (large == null) Mood.Sleep else if (low) Mood.Sad else Mood.Happy
private val CoffeeView.fill get() = level ?: if (archived) 0f else .8f

object MugPictures : Pictures {
    @Composable override fun Rating(r: coffee.core.Rating?, size: Dp, color: Color?, modifier: Modifier) { val due = if (r == null && color != null) color else C.rate; val s = remember(r, due) { rated(r, due) }; Canvas(modifier.size(size * 1.15f)) { sketch(s) } }
    @Composable override fun Rated(r: coffee.core.Rating, tastes: List<String>) = Judge(r, tastes, Modifier.size(100.dp, 106.dp))
    @Composable override fun ToRate(r: coffee.core.Rating?, tastes: List<String>) = Judge(r, tastes, Modifier.padding(bottom = 14.dp).fillMaxWidth().height(190.dp))
    @Composable private fun Judge(r: coffee.core.Rating?, tastes: List<String>, modifier: Modifier) {
        var plays by remember(r) { mutableStateOf(true) }; LaunchedEffect(r) { delay(PLAYS); plays = false }; val t by seconds(plays); val great = r == coffee.core.Rating.Great
        val s = remember(r, tastes) { mug(if (r == coffee.core.Rating.Bad) .35f else .8f, r?.mood ?: Mood.Happy, steam = !great, above = if (great) jumping(tastes) else null) }
        Canvas(modifier.graphicsLayer { }) { sketch(s, t) }
    }
    @Composable override fun Sample() = Judge(coffee.core.Rating.OK, emptyList(), Modifier.fillMaxSize())

    override val besideName = 78.dp
    @Composable override fun Above(v: CoffeeView, today: LocalDate?) = Row(Modifier.fillMaxWidth().zIndex(1f).padding(end = 18.dp).layout { m, c -> val p = m.measure(c); layout(p.width, p.height - 34.dp.roundToPx()) { p.place(0, 0) } }, Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (today != null) Box(Modifier.weight(1f).padding(end = 18.dp, bottom = 40.dp)) { Bubble(saying(today)) } else Spacer(Modifier)
        val scope = rememberCoroutineScope(); val hop = remember { Animatable(0f) }; val moves = LocalMotion.current; var plays by remember { mutableIntStateOf(1) }; LaunchedEffect(plays) { delay(PLAYS); plays = 0 }
        val t by seconds(plays > 0); val s = remember(v) { mug(v.fill, v.mood, steam = v.large != null) }
        Canvas(Modifier.flies("mug ${v.coffee.id}").size(118.dp, 125.dp).tap("The mug") { if (moves) { plays++; scope.launch { HOPS.forEach { hop.animateTo(it, tween(110, easing = LinearOutSlowInEasing)); hop.animateTo(0f, tween(110, easing = FastOutLinearInEasing)) } } } }.graphicsLayer { translationY = hop.value * density }) { sketch(s, t) }
    }
    private val HOPS = listOf(-15f, -9f, -4f)
    @Composable private fun Bubble(text: String) { val back = C.tile
        T(text, 16, C.ink, W5, Modifier.drawBehind { drawRoundRect(back, cornerRadius = CornerRadius(20.dp.toPx())); drawPath(Path().apply { val y = size.height - 22.dp.toPx(); moveTo(size.width - 2.dp.toPx(), y); lineTo(size.width + 13.dp.toPx(), y + 4.dp.toPx()); lineTo(size.width - 2.dp.toPx(), y + 15.dp.toPx()); close() }, back) }.padding(14.dp, 9.dp), height = 1.2)
    }
    @Composable override fun ColumnScope.Foot(v: CoffeeView, grams: (@Composable () -> Unit)?) { Spacer(Modifier.weight(1f)); Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween, Alignment.Bottom) {
        if (grams != null) grams() else Spacer(Modifier)
        Picture(remember(v) { mug(v.fill, v.mood, legs = false) }, Modifier.weight(1f, false).flies("mug ${v.coffee.id}").size(58.dp, 62.dp)) } }
    @Composable override fun Finished() { val glass = C.line; Picture(remember(glass) { mug(0f, Mood.Sleep, legs = false, glass = glass) }, Modifier.size(46.dp, 49.dp)) }
    @Composable override fun Nothing(text: String, top: Dp) = Column(Modifier.fillMaxWidth().padding(top = top * .6f), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { Picture(remember { mug(0f, Mood.Sleep, legs = false) }, Modifier.size(113.dp, 120.dp)); T(text, 19, C.mut) }

    @Composable override fun Tastes(words: List<String>, large: Boolean, line: @Composable () -> Unit) {
        // long words or large letters need more room, a word must never break in the middle
        val n = if (LocalDensity.current.fontScale > 1.15f || words.any { w -> w.split(' ', '-').any { it.length > 12 } }) 2 else 3
        if (large) Column(Modifier.padding(top = 9.dp, bottom = 5.dp), Arrangement.spacedBy(8.dp)) { words.chunked(n).forEach { l -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { l.forEach { w ->
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Taste(w, 46.dp); T(w, 15, C.ink, W5, align = TextAlign.Center, height = 1.15) } }; repeat(n - l.size) { Spacer(Modifier.weight(1f)) } } } }
        else { Row(Modifier.padding(top = 7.dp, bottom = 1.dp), Arrangement.spacedBy(6.dp)) { words.take(3).forEach { Taste(it, 34.dp) } }; line() }
    }
    @Composable private fun Taste(word: String, size: Dp) = Picture(remember(word) { taste(TastePicture.of(word)) }, Modifier.size(size))
    @Composable private fun Picture(s: Sketch, modifier: Modifier) = Canvas(modifier) { sketch(s) }

    /** Up to three tastes above the mug. */
    private fun jumping(tastes: List<String>): (Pen.() -> Unit)? { val l = tastes.take(3).map { taste(TastePicture.of(it), Mood.Joy) }; if (l.isEmpty()) return null
        return { l.forEachIndexed { i, s -> val (x, y, turn) = JUMPS[i]; at(x, y - 7 * swing(1.1f, i * .3f), .5f, turn) { s.draw(this) } } } }
    private val JUMPS = listOf(Triple(95f, 18f, 4f), Triple(36f, 38f, -12f), Triple(156f, 38f, 12f))

    @Composable override fun Live(scene: () -> Scene?, tastes: List<String>, modifier: Modifier) { val s = scene() ?: return; val value by rememberUpdatedState(s.value)
        // it moves while something happens, and what's poured in fast looks surprised
        var busy by remember(s.what) { mutableStateOf(false) }; var plays by remember(s.what) { mutableStateOf(true) }
        LaunchedEffect(s.what, s.there) { var last: Double? = null; val jump = if (s.what == What.Heat) .5 else .3
            snapshotFlow { value }.filter { v -> last.let { it == null || abs(v - it) > jump } }.collectLatest { busy = last != null; last = it; plays = true; delay(900); busy = false; delay(PLAYS); plays = false } }
        val t by seconds(plays); val mood = if (s.there) Mood.Joy else if (busy) Mood.Wow else Mood.Happy
        val full by animateFloatAsState(s.full, if (LocalMotion.current) tween(220, easing = LinearEasing) else snap(), label = "full"); val above = remember(tastes) { jumping(tastes) }
        // a layer of its own, so the numbers around it aren't drawn again with it
        Canvas(modifier.graphicsLayer { }.clearAndSetSemantics { }) { sketch(live(s.what, full, mood, above), t) }
    }
    /** The mug with a helper beside it, who pours. */
    private fun duo(level: Float, m: Mood, color: Color, h: Helper, tilt: Float) = Sketch(290f, 212f) { put(18f, 0f) { mug(level, m, color = color).draw(this) }; at(238f, 48f - 8 * swing(2.4f), .92f, tilt + 6 * swing(2.4f)) { h.draw(this, m) } }
    /** A helper who grows from [least] up. */
    private fun growing(h: Helper, height: Float, least: Float, full: Float, m: Mood) = Sketch(100f, height) { at(50f, height - 4, least + (1 - least) * full, foot = height - 4) { h.draw(this, m) } }
    private fun live(what: What, full: Float, m: Mood, above: (Pen.() -> Unit)?) = when (what) {
        What.Beans -> mugOfBeans(full)
        What.Concentrate -> duo(.12f * full, m, CONCENTRATE, Helper.Concentrate, -28f)
        What.Distilled -> duo(.1f + .8f * full, m, Color(0xFF7CC4FF), Helper.Water, 0f)
        What.Heat -> Sketch(120f, 124f) { put(60f, 16f, .5f) { steam(0f, 0f) }; put(10f, 24f) { Helper.Heat.draw(this, m) } }
        What.Ground -> growing(Helper.Ground, 92f, .3f, full, m)
        What.Pour -> mug(full, m, steam = m != Mood.Joy, above = if (m == Mood.Joy) above else null)
        What.Scale -> mug(full, m, steam = full > .05f)
        What.Leaves -> growing(Helper.Leaves, 94f, .4f, full, m)
        What.Water -> duo(.95f * full, m, Color(0xFFE3B25A), Helper.Leaves, 0f)
        What.Steep -> mug(.95f, if (m == Mood.Joy) m else Mood.Sleep, steam = true, color = Color(0xFFD08A34))
    }

    private val painters = Helper.entries.associateWith { SketchPainter(helper(it)) }
    override fun step(s: Step): Painter = painters.getValue(when (s) { Step.Concentrate -> Helper.Concentrate; Step.Distilled -> Helper.Water; Step.Heat -> Helper.Heat; Step.Ground -> Helper.Ground; Step.Pour, Step.Done -> Helper.Pour; else -> Helper.Beans })
    override fun step(s: TeaStep): Painter = painters.getValue(when (s) { TeaStep.Leaves -> Helper.Leaves; TeaStep.Water -> Helper.Water; TeaStep.Steep -> Helper.Time })
}
