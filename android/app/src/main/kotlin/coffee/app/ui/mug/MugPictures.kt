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
import coffee.app.ui.Scene.What
import kotlinx.coroutines.*
import java.time.LocalDate
import kotlin.math.abs

/** Seconds, going on for as long as [on]. Without animations it stays 0. */
@Composable private fun seconds(on: Boolean): State<Float> { val t = remember { mutableFloatStateOf(0f) }
    if (on && LocalMotion.current) LaunchedEffect(Unit) { val from = t.floatValue; var first = 0L; while (true) withInfiniteAnimationFrameMillis { if (first == 0L) first = it; t.floatValue = from + (it - first) / 1000f } }
    return t
}
/** How long the mug on a coffee's page moves by itself. After that it rests until it's tapped, a page that's only looked at shouldn't use up the battery. */
private const val PLAYS = 9000L

private val CoffeeView.level get() = large?.let { if (it.startTenths > 0) it.leftTenths.toFloat() / it.startTenths else 0f } ?: if (archived) 0f else .8f
/** Asleep while all of it is in the freezer or gone, sad when hardly any is left. */
private val CoffeeView.mood get() = large.let { if (it == null) Mood.Sleep else if (it.shownLeft < 20) Mood.Sad else Mood.Happy }

object MugPictures : Pictures {
    @Composable override fun Rating(r: coffee.core.Rating?, size: Dp, due: Color, modifier: Modifier) = Canvas(modifier.size(size)) { sketch(rated(r, due)) }

    @Composable override fun Above(v: CoffeeView, today: LocalDate?) = Row(Modifier.fillMaxWidth().zIndex(1f).padding(end = 18.dp).layout { m, c -> val p = m.measure(c); layout(p.width, p.height - 34.dp.roundToPx()) { p.place(0, 0) } }, Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (today != null) Box(Modifier.weight(1f).padding(end = 18.dp, bottom = 40.dp)) { Bubble(saying(today)) } else Spacer(Modifier)
        val scope = rememberCoroutineScope(); val hop = remember { Animatable(0f) }; val moves = LocalMotion.current; var plays by remember { mutableIntStateOf(1) }; LaunchedEffect(plays) { delay(PLAYS); plays = 0 }
        val t by seconds(plays > 0); val s = mug(v.level, v.mood, steam = v.large != null)
        Canvas(Modifier.flies("mug ${v.coffee.id}").size(118.dp, 125.dp).tap("The mug") { if (moves) { plays++; scope.launch { listOf(-15f, -9f, -4f).forEach { hop.animateTo(it, tween(110, easing = LinearOutSlowInEasing)); hop.animateTo(0f, tween(110, easing = FastOutLinearInEasing)) } } } }.graphicsLayer { translationY = hop.value * density }) { sketch(s, t) }
    }
    @Composable private fun Bubble(text: String) { val back = C.tile
        T(text, 16, C.ink, W5, Modifier.drawBehind { drawRoundRect(back, cornerRadius = CornerRadius(20.dp.toPx())); drawPath(Path().apply { val y = size.height - 22.dp.toPx(); moveTo(size.width - 2.dp.toPx(), y); lineTo(size.width + 13.dp.toPx(), y + 4.dp.toPx()); lineTo(size.width - 2.dp.toPx(), y + 15.dp.toPx()); close() }, back) }.padding(14.dp, 9.dp), height = 1.2)
    }
    @Composable override fun Small(v: CoffeeView, modifier: Modifier) { val s = mug(v.level, v.mood, legs = false); Canvas(modifier.flies("mug ${v.coffee.id}").size(58.dp, 62.dp)) { sketch(s) } }

    @Composable override fun Tastes(words: List<String>, large: Boolean, modifier: Modifier) {
        // long words or large letters need more room, a word must never break in the middle
        val n = if (LocalDensity.current.fontScale > 1.15f || words.any { w -> w.split(' ', '-').any { it.length > 12 } }) 2 else 3
        if (large) Column(modifier, Arrangement.spacedBy(8.dp)) { words.chunked(n).forEach { l -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { l.forEach { w ->
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Picture(taste(TastePicture.of(w)), 46.dp); T(w, 15, C.ink, W5, align = TextAlign.Center, height = 1.15) } }; repeat(n - l.size) { Spacer(Modifier.weight(1f)) } } } }
        else Row(modifier, Arrangement.spacedBy(6.dp)) { words.take(3).forEach { Picture(taste(TastePicture.of(it)), 34.dp) } }
    }
    @Composable private fun Picture(s: Sketch, size: Dp) = Canvas(Modifier.size(size)) { sketch(s) }

    @Composable override fun Rated(r: coffee.core.Rating?, tastes: List<String>, modifier: Modifier) {
        val t by seconds(true); val s = mug(if (r == coffee.core.Rating.Bad) .35f else .8f, r?.mood ?: Mood.Happy, steam = r != coffee.core.Rating.Great, above = if (r == coffee.core.Rating.Great) jumping(tastes) else null)
        Canvas(modifier) { sketch(s, t) }
    }
    @Composable override fun Empty(card: Boolean, modifier: Modifier) { val glass = if (card) C.line else Color.White; Canvas(modifier) { sketch(mug(0f, Mood.Sleep, legs = false, glass = glass)) } }

    /** Up to three tastes above the mug. */
    private fun jumping(tastes: List<String>): (Pen.() -> Unit)? = if (tastes.isEmpty()) null else ({ tastes.take(3).forEachIndexed { i, w -> put(listOf(95f, 36f, 156f)[i], listOf(18f, 38f, 38f)[i] - 7 * swing(1.1f, i * .3f), .5f, listOf(4f, -12f, 12f)[i]) { put(-50f, -50f) { taste(TastePicture.of(w), Mood.Joy).draw(this) } } } })

    @Composable override fun Live(s: Scene, modifier: Modifier) { val t by seconds(true)
        // what's poured in fast looks surprised
        var busy by remember(s.what) { mutableStateOf(false) }; val last = remember(s.what) { doubleArrayOf(s.value) }
        val more = abs(s.value - last[0]) > if (s.what == What.Heat) .5 else .3
        LaunchedEffect(s.what, if (more) s.value else last[0]) { if (more) { last[0] = s.value; busy = true }; delay(900); busy = false }
        val mood = if (s.there) Mood.Joy else if (busy) Mood.Wow else Mood.Happy
        val full by animateFloatAsState(s.full, if (LocalMotion.current) tween(220, easing = LinearEasing) else snap(), label = "full")
        Canvas(modifier.clearAndSetSemantics { }) { sketch(live(s.what, full, mood, s.tastes), t) }
    }
    /** The mug with a helper beside it, who pours. */
    private fun duo(level: Float, m: Mood, color: Color, h: Helper, tilt: Float) = Sketch(290f, 212f) { put(18f, 0f) { mug(level, m, color = color).draw(this) }; put(238f, 48f - 8 * swing(2.4f), .92f, tilt + 6 * swing(2.4f)) { put(-50f, -50f) { h.draw(this, m) } } }
    private fun live(what: What, full: Float, m: Mood, tastes: List<String>) = when (what) {
        What.Beans -> mugOfBeans(full)
        What.Concentrate -> duo(.12f * full, m, Color(0xFF2C5FD0), Helper.Concentrate, -28f)
        What.Distilled -> duo(.1f + .8f * full, m, Color(0xFF7CC4FF), Helper.Water, 0f)
        What.Heat -> Sketch(120f, 124f) { val f = t; put(60f, 14f, .5f) { listOf(-22f, 0f, 22f).forEachIndexed { i, d -> val g = if (f == 0f) .4f else (f + i * .9f) % 2.6f / 2.6f; put(d, 14 - 20 * g) { line("M0 0q-8-9 0-17t0-17", Color.White, 6f, if (g < .4f) g / .4f else (1 - g) / .6f) } } }; put(10f, 24f) { Helper.Heat.draw(this, m) } }
        What.Ground -> Sketch(100f, 92f) { val k = .3f + .7f * full; put(50f, 88f, k) { put(-50f, -88f) { Helper.Ground.draw(this, m) } } }
        What.Pour -> mug(full, m, steam = m != Mood.Joy, above = if (m == Mood.Joy) jumping(tastes) else null)
        What.Scale -> mug(full, m, steam = full > .05f)
        What.Leaves -> Sketch(100f, 94f) { val k = .4f + .6f * full; put(50f, 90f, k) { put(-50f, -90f) { Helper.Leaves.draw(this, m) } } }
        What.Water -> duo(.95f * full, m, Color(0xFFE3B25A), Helper.Leaves, 0f)
        What.Steep -> mug(.95f, if (m == Mood.Joy) m else Mood.Sleep, steam = true, color = Color(0xFFD08A34))
    }

    private val STEPS = listOf(Helper.Beans, Helper.Water, Helper.Heat, Helper.Ground, Helper.Pour).map { SketchPainter(helper(it)) }; private val MIX = STEPS.toMutableList().also { it[1] = SketchPainter(helper(Helper.Concentrate)) }
    override fun steps(now: Step): List<Painter> = if (now == Step.Concentrate) MIX else STEPS
    override val tea: List<Painter> = listOf(Helper.Leaves, Helper.Water, Helper.Time).map { SketchPainter(helper(it)) }
}
