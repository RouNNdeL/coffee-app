package coffee.app.ui

import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import androidx.core.content.res.ResourcesCompat
import coffee.app.R
import coffee.app.ble.Link
import coffee.app.brew.BrewHolder
import coffee.core.*
import kotlinx.coroutines.delay
import kotlin.math.*

/** What the brew screens can ask for. The holder does the work; pictures and tests use their own. */
interface BrewActions {
    fun next(); fun back(); fun tare(); fun strength(by: Int); fun target(by: Int); fun grind(n: Int); fun leave(); fun close(); fun empty(yes: Boolean); fun dismiss(); fun profile(p: Profile)
}
fun BrewHolder.actions(leave: () -> Unit) = object : BrewActions {
    override fun next() = this@actions.next(); override fun back() = this@actions.back(); override fun tare() = this@actions.tare()
    override fun strength(by: Int) = this@actions.strength(by); override fun target(by: Int) = this@actions.target(by); override fun grind(n: Int) = this@actions.grind(n)
    override fun leave() = leave(); override fun close() = leave(); override fun empty(yes: Boolean) = answerEmpty(yes); override fun dismiss() = this@actions.dismiss(); override fun profile(p: Profile) = this@actions.profile(p)
}

/** Fixed sizes: these screens fill the phone exactly, and their numbers are huge already. */
@Composable fun FixedText(content: @Composable () -> Unit) { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, 1f), content = content) }

/** The time, moving on by itself while a pour runs. */
@Composable fun clockFor(b: Brew, now: () -> Long, every: Long = 100): Long {
    val run = b.track?.phase == Phase.Running; var t by remember { mutableLongStateOf(now()) }
    LaunchedEffect(run) { while (run) { t = now(); delay(every) } }
    return if (run) max(t, b.track?.t0 ?: 0) else 0
}

/** Every step from the beans to the summary: a dial on top, one large number, and at most two buttons. */
@Composable fun BrewScreen(b: Brew, link: Link, bags: List<Bag>, askEmpty: Bag?, now: () -> Long, on: BrewActions, /** What the coffee tastes of. */ tastes: List<String> = emptyList(), /** The water boils. */ ringing: Boolean = false, /** To pick from for the pour. */ profiles: List<Profile> = emptyList()) = FixedText {
    val at = clockFor(b, now); val f = b.face(at, link == Link.On, link == Link.Connecting); val low = b.step == Step.Done
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
        val w = min(maxWidth.value, 430f); val h = maxHeight.value; val q = dialScale(h); val top = if (low || h < 640) 72f else 88f; val small = h < 730
        val paint = rememberDial(); val outer = f.rings.firstOrNull(); val soft by soften(outer?.value ?: 0.0, b.step to b.tared)
        // the kettle's ring beside the ground coffee
        val degrees = f.warm?.degrees; val softWarm by soften(degrees?.toDouble() ?: 0.0, degrees == null)
        // the grind ring sticks to the finger and stops on whole settings
        var held by remember { mutableStateOf<Double?>(null) }; val grind = remember { androidx.compose.animation.core.Animatable(b.grind.toFloat()) }
        LaunchedEffect(b.grind, held) { held?.let { grind.snapTo(it.toFloat()) } ?: grind.animateTo(b.grind.toFloat(), androidx.compose.animation.core.spring(stiffness = 300f, dampingRatio = 1f)) }
        val brew by rememberUpdatedState(b)
        val list = if (b.step == Step.Pour && profiles.size > 1) rememberUnfolding(b.track?.phase == Phase.Running) else null
        Box(Modifier.width(w.dp).fillMaxHeight().onPlaced { list?.page = it }.then(if (b.step != Step.Heat) Modifier else Modifier.pointerInput(w, h) {
            awaitEachGesture {
                val d = awaitFirstDown(); val cx = w / 2; val cy = top + w * RIM; fun angle(o: androidx.compose.ui.geometry.Offset) = atan2(o.x / density - cx, cy - o.y / density).toDouble()
                val far = hypot(d.position.x / density - cx, d.position.y / density - cy); val r = innerRing(w, q); if (far > r + 8 || far < r - 125 * q) return@awaitEachGesture
                val s = brew.grinder.scale.range; var v0 = 0.0; var a0 = 0.0
                val go = awaitTouchSlopOrCancellation(d.id) { c, _ -> c.consume(); v0 = brew.grind.toDouble(); a0 = angle(c.position) } ?: return@awaitEachGesture
                fun move(c: PointerInputChange) { val v = (v0 - (angle(c.position) - a0) / GRIND_STEP).coerceIn(s.first - .4, s.last + .4); held = v; on.grind(v.roundToInt().coerceIn(s)); c.consume() }
                move(go); drag(go.id) { move(it) }; held = null
            }
        })) {
            if (!(low && small)) Canvas(Modifier.fillMaxSize()) {
                val rings = f.rings.mapIndexed { i, r -> if (i == 1 && r.grind != null) r.copy(value = grind.value.toDouble()) else if (i == 1 && f.warm != null) r.copy(value = softWarm) else r }
                inDp { c -> paint.draw(c, w, top, q, size.height / density, rings, soft); paint.pointer(c, w, top) }
            }
            if (!low) StepRing(b.step, w, top, Modifier.fillMaxWidth().height(120.dp))
            val pad = if (low && small) 52f else top + w * .06f + q * if (b.step == Step.Heat || b.step == Step.Pour || b.step == Step.Ground && b.probe) 182 else 98
            val body = Modifier.fillMaxSize().then(if (low) Modifier.verticalScroll(rememberScrollState()).heightIn(min = h.dp) else Modifier).padding(18.dp, pad.dp, 18.dp, 16.dp)
            Column(body) {
                if (!low) Spacer(Modifier.weight(1f))
                BigNumber(f, w, h, b.step)
                Box(Modifier.fillMaxWidth().onPlaced { list?.below(it) }.padding(top = if (small) 7.dp else 10.dp).then((if (small) 26.dp else 30.dp).let { if (f.kept != null) Modifier.height(it) else Modifier.heightIn(it) }), Alignment.TopCenter) { f.kept?.let { Kept(it, b.step) } ?: T(stars(f.sub), if (small) 20 else 23, C.quiet, height = 1.3) }
                if (!low) { val heat = b.step == Step.Heat; pictures.Live({ b.scene(f) }, tastes, Modifier.under(list).fillMaxWidth().weight(5f).heightIn(max = 210.dp).padding(top = 6.dp, bottom = if (heat && ringing) 44.dp else 6.dp)); if (heat) Boils(ringing, small, 0.dp, Modifier.weight(1f), on::dismiss) else Spacer(Modifier.weight(1f)) }
                f.second?.let { SecondLine(it, w, h, f.dimSecond, Modifier.under(list)); Spacer(Modifier.weight(1f)) }
                    // its room is there before the first pour too, or the large number would jump up just then
                    ?: if (b.step == Step.Pour) { Box(Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics { }) { SecondLine("*0*s", w, h, false) }; Spacer(Modifier.weight(1f)) } else Unit
                f.warm?.let { Kettle(it, small, ringing); Boils(ringing, small, if (small) 24.dp else 28.dp, Modifier.weight(1f), on::dismiss) }
                if (f.fields.isNotEmpty()) Fields(f.fields, w - 48, Modifier.under(list))
                list?.let { l -> Spacer(Modifier.padding(top = if (small) 8.dp else 16.dp).fillMaxWidth().height(row(small)).onPlaced { l.place(it) }) }
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (small) 6.dp else 8.dp)) { Extra(b, bags, askEmpty, small, on) }
                if (low) { Spacer(Modifier.height(14.dp)); Spacer(Modifier.weight(1f)) }
                if (f.next != null || f.tare != Button.None) Row(Modifier.fillMaxWidth().padding(top = if (small) 10.dp else 14.dp), Arrangement.spacedBy(8.dp)) {
                    val size = if (small) 50.dp else 58.dp
                    if (f.tare != Button.None) Big("Tare", Modifier.weight(1f), f.tare == Button.Loud, height = size, onClick = on::tare)
                    f.next?.let { Big(it, Modifier.weight(1f), f.nextButton == Button.Loud, f.nextOn, if (f.tare != Button.None && it != "Next") 16 else 19, size) { if (low) on.close() else on.next() } }
                }
            }
            list?.let { ProfileList(it, b.profile, profiles, small, on::profile) }
        }
        Box(Modifier.width(w.dp)) {
            if (b.canBack) Corner(R.drawable.ic_back, "Back", Modifier.align(Alignment.TopStart), on::back)
            if (!low) Corner(R.drawable.ic_leave, "Leave, the brew goes on", Modifier.align(Alignment.TopEnd), on::leave)
        }
    }
}

// the profile of the pour

private fun row(small: Boolean) = if (small) 46.dp else 54.dp
/**
 * The profiles on the pour page: all of them until the first water comes, then only the chosen one, in its [place] at the bottom. A tap there shows them all again.
 * [part]: how far it is open. What the list would cover goes away meanwhile, see [under]. The grams never do.
 */
@Stable private class Unfolding(private val pouring: State<Boolean>, val part: State<Float>, private val shown: MutableState<Boolean>) {
    var page: LayoutCoordinates? = null
    /** Where the list ends, and what it may reach up to at most, in pixels of the page. */ var bottom by mutableFloatStateOf(0f); private set; var most by mutableFloatStateOf(0f); private set
    /** Where it begins when it's open. */ var top by mutableFloatStateOf(0f)
    val open get() = shown.value
    /** Before the first water there's nothing else to do here, so it stays. */ val closes get() = open && pouring.value
    fun open() { shown.value = true }
    fun close() { if (pouring.value) shown.value = false }
    fun ends(c: LayoutCoordinates) = page?.takeIf { it.isAttached && c.isAttached }?.let { it.localPositionOf(c, Offset(0f, c.size.height.toFloat())).y } ?: 0f
    fun place(c: LayoutCoordinates) { bottom = ends(c) }
    fun below(c: LayoutCoordinates) { most = ends(c) }
}
@Composable private fun rememberUnfolding(pouring: Boolean): Unfolding {
    val now = rememberUpdatedState(pouring); val shown = remember { mutableStateOf(!pouring) }; LaunchedEffect(pouring) { shown.value = !pouring }
    val part = animateFloatAsState(if (shown.value) 1f else 0f, if (LocalMotion.current) tween(UNFOLD, easing = FastOutSlowInEasing) else snap(), label = "profiles")
    return remember { Unfolding(now, part, shown) }
}
private const val UNFOLD = 280
@Composable private fun Modifier.under(l: Unfolding?): Modifier { if (l == null) return this; var end by remember { mutableFloatStateOf(0f) }
    return onPlaced { end = l.ends(it) }.graphicsLayer { alpha = if (end > l.top) (1 - l.part.value * 4).coerceAtLeast(0f) else 1f } }

/** The window grows upwards from the chosen row, and all rows move with that one as one piece. */
@Composable private fun ProfileList(l: Unfolding, chosen: Profile, all: List<Profile>, small: Boolean, pick: (Profile) -> Unit) {
    val d = LocalDensity.current; val row = with(d) { row(small).roundToPx() }; val gap = with(d) { 8.dp.roundToPx() }; val n = all.indexOfFirst { it.id == chosen.id }.coerceAtLeast(0)
    if (l.closes) { BackHandler(onBack = l::close); Box(Modifier.fillMaxSize().tap("Close", onClick = l::close)) }
    if (l.bottom <= 0f) return
    // when they don't all fit, half of one shows that there are more
    val most = (l.bottom - l.most).toInt() - gap; val every = all.size * (row + gap) - gap
    val whole = if (every <= most) every else ((most - row / 2) / (row + gap) * (row + gap) + row / 2).coerceAtLeast(row); SideEffect { l.top = l.bottom - whole }
    val y = n * (row + gap); val scroll = rememberScrollState(max(0, y - (whole - row) / 2)); val open = l.open
    Box(Modifier.layout { m, room -> val h = row + ((whole - row) * l.part.value).roundToInt(); val p = m.measure(room.copy(minHeight = h, maxHeight = h)); layout(room.maxWidth, room.maxHeight) { p.place(0, l.bottom.roundToInt() - h) } }.padding(horizontal = 18.dp).clip(corner(18))) {
        Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).height(with(d) { whole.toDp() }).offset { IntOffset(0, -((y - scroll.value) * (1 - l.part.value)).roundToInt()) }.verticalScroll(scroll, open), Arrangement.spacedBy(8.dp)) {
            all.forEachIndexed { i, p -> val here = i == n; val a = if (here) l.part.value else 0f; val ink = if (a > .5f) C.dark else C.ink // in between it would be the row's own colour
                Row(Modifier.fillMaxWidth().height(row(small)).then(if (here || open) Modifier else Modifier.clearAndSetSemantics { }).background(lerp(C.raised, C.button, a), corner(18))
                    .tap(if (open) null else "Profile ${p.name}", here || open, if (open) here else null) { if (!open) l.open() else { pick(p); l.close() } }.padding(horizontal = 13.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    ProfilePicture(p, 46, if (small) 30 else 36, ink); T(p.name, 16, ink, W5, Modifier.weight(1f), lines = 1)
                    if (here) Ic(R.drawable.ic_down, 18, C.arrow, Modifier.graphicsLayer { alpha = 1 - l.part.value; rotationZ = 180f })
                } }
        }
    }
}

/** What was weighed, below the scale's own number while it's lifted off. It takes no room, so nothing moves when it comes and goes. */
@Composable fun Kept(text: String, step: Step, modifier: Modifier = Modifier) = Row(modifier.wrapContentHeight(Alignment.Top, unbounded = true).clearAndSetSemantics { contentDescription = "Weighed $text g" }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    StepPicture(step, 24); T(unit(text, "g", 18.sp), 33, weight = W5, font = Digits, height = 1.1, spacing = -.05, lines = 1)
}

@Composable fun Corner(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.padding(2.dp).size(50.dp).tap(label, onClick = onClick), Alignment.Center) { Ic(icon, 23, C.arrow) }

/** How large three, four and five digits can be, so that number and unit always fit. In dp. */
private class Sizes(w: Float, h: Float, step: Step, mono: Paint, sans: Paint, tight: Float) {
    private val digit = mono.measureText("0") - 5 * tight; private val room = w - 70
    private val part = when { step == Step.Heat && h < 790 -> if (h < 640) .108f else if (h < 730) .117f else .127f; step in listOf(Step.Heat, Step.Done, Step.Concentrate, Step.Pour) -> if (h < 730) .125f else .15f; else -> .21f }
    private val unit = { u: String -> sans.textSize = 34f; 10.2f + sans.measureText(u) }
    private val k = { n: Int, u: String -> min(room / (n * digit + unit(u)), h * part / 86) }
    val three = k(3, "g") * 100; private val four = k(4, "g") * 100; private val minutes = k(4, "min") * 100; private val five = k(5, "g") * 100; private val more = { n: Int -> k(n, "g") * 100 }
    val height = three * .86f
    fun of(f: Face) = when { f.unit == "min" -> minutes; max(f.digits, f.number.length) > 5 -> more(max(f.digits, f.number.length)); f.digits == 5 -> five; f.digits == 4 -> four; else -> three }
}
/** For measuring numbers and words. */
@Composable fun paints(): Pair<Paint, Paint> { val c = LocalContext.current; val type = LocalLook.current.type; return remember(type) { paint(c, type.digitsMedium) to paint(c, type.medium) } }
private fun paint(c: android.content.Context, id: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(c, id); textSize = 100f }

@Composable fun BigNumber(f: Face, w: Float, h: Float, step: Step) {
    val (mono, sans) = paints(); val tight = LocalLook.current.type.tight.toFloat(); val s = remember(w, h, step, mono) { mono.textSize = 100f; Sizes(w, h, step, mono, sans, tight) }; val look = C
    Canvas(Modifier.fillMaxWidth().height(s.height.dp).semantics { text = AnnotatedString("${f.number} ${f.unit}") }) {
        inDp { c ->
            val z = s.of(f); val gap = f.digits - f.number.length; val ghost = if (gap > 0 && f.number.first() != '−') (if (f.number.first().isDigit()) "0" else " ").repeat(gap) else ""
            mono.textSize = z; mono.letterSpacing = -.05f * tight; sans.textSize = z * .34f
            val a = mono.measureText(ghost); val b = mono.measureText(f.number); val u = sans.measureText(f.unit) + z * .102f; var x = (size.width / density - a - b - u) / 2
            val y = s.height - .86f * z + (.86f * z - (mono.descent() - mono.ascent())) / 2 - mono.ascent()
            mono.color = look.ghost.toArgb(); c.drawText(ghost, x, y, mono); x += a
            mono.color = (if (f.dimNumber) look.dim else look.ink).toArgb(); c.drawText(f.number, x, y, mono); x += b
            sans.color = look.quiet.toArgb(); c.drawText(f.unit, x + z * .102f, y, sans)
            mono.letterSpacing = 0f
        }
    }
}
@Composable private fun SecondLine(s: String, w: Float, h: Float, dim: Boolean, modifier: Modifier = Modifier) {
    val (mono, sans) = paints(); val tight = LocalLook.current.type.tight.toFloat(); val size = remember(w, h, mono) { mono.textSize = 100f; Sizes(w, h, Step.Pour, mono, sans, tight).three * .56f }
    val (_, value, rest) = s.split('*')
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        T(if (':' in value) value else value.padStart(3), size, if (dim) C.dim else C.ink, W5, Modifier.alignByBaseline(), Digits, height = 1.05)
        T(rest, 18, C.quiet, modifier = Modifier.alignByBaseline(), lines = 1)
    }
}
@Composable private fun Kettle(w: Warm, small: Boolean, /** The word makes room for the button. */ ringing: Boolean) = Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Water ${w.degrees} °C, ${w.word.replace("*", "")}" }, horizontalAlignment = Alignment.CenterHorizontally) {
    Row(horizontalArrangement = Arrangement.spacedBy(if (small) 11.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
        StepPicture(Step.Heat, if (small) 34 else 42)
        T(unit("${w.degrees}", "°C", (if (small) 19 else 23).sp), if (small) 52 else 66, if (w.ready) C.ready else C.ink, W5, font = Digits, height = 1.0, spacing = -.05, lines = 1)
    }
    T(stars(w.word), if (small) 18 else 21, C.quiet, modifier = Modifier.alpha(if (ringing) 0f else 1f), height = 1.3)
}
/** Fills the room below the temperature. While the water boils there's a button in the middle of it, and of the [word] above that's hidden now. If the room is low it reaches up, and is a little lower itself: nothing moves when it comes and goes, and nothing below is covered. */
@Composable fun Boils(ringing: Boolean, small: Boolean, word: Dp, modifier: Modifier, dismiss: () -> Unit) = Box(modifier.fillMaxWidth().layout { m, room ->
    val h = room.maxHeight; val up = word.roundToPx(); val p = m.measure(room.copy(minHeight = 0, maxHeight = max(h + up, 40.dp.roundToPx())))
    layout(p.width, h) { p.place(0, min((h - up - p.height) / 2, h - p.height)) }
}, Alignment.Center) {
    Popping(ringing) {
        Row(Modifier.width(190.dp).height(if (small) 46.dp else 54.dp).background(C.dial.tones.getValue(Tone.Over), corner(14)).tap(onClick = dismiss), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            Shaking { Ic(R.drawable.ic_bell, 25, Color.White) }; T("Dismiss", 19, Color.White, W6, height = 1.15)
        }
    }
}
@Composable private fun Fields(l: List<Field>, room: Float, modifier: Modifier = Modifier) {
    val m = rememberTextMeasurer(); val d = LocalDensity.current; val digits = Digits; val letters = Letters
    val size = remember(l.map { it.label to it.value.length }, room, digits) {
        (34 downTo 14 step 2).first { z -> z == 14 || l.sumOf { f -> (m.measure(f.value, TextStyle(fontFamily = digits, fontWeight = W5, fontSize = z.sp)).size.width + m.measure(f.label, TextStyle(fontFamily = letters, fontSize = 16.sp)).size.width) / d.density.toDouble() + 7 } + 16 * (l.size - 1) <= room }
    }
    Row(modifier.fillMaxWidth().padding(horizontal = 6.dp), if (l.size == 1 && l[0].unitAfter) Arrangement.End else Arrangement.SpaceBetween) {
        l.forEach { f -> Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            val value = @Composable { T(f.value, size, if (f.dim) C.off else C.ink, W5, Modifier.alignByBaseline(), Digits, height = 1.1, spacing = 0.0, lines = 1) }
            if (f.unitAfter) value(); T(f.label, 16, if (f.dim) C.off else C.quiet, modifier = Modifier.alignByBaseline(), lines = 1); if (!f.unitAfter) value()
        } }
    }
}

@Composable fun Stepper(label: String, sub: String, value: String, small: Boolean, by: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { T(label, 16, height = 1.2); if (sub.isNotEmpty()) T(sub, 14, C.quiet, height = 1.2, lines = 1) }
    if (value.isNotEmpty()) T(value, 27, C.ink, W5, font = Digits, spacing = 0.0, lines = 1)
    Bits(label, if (small) 42.dp else 46.dp, by = by)
}

@Composable private fun Extra(b: Brew, bags: List<Bag>, askEmpty: Bag?, small: Boolean, on: BrewActions) = when (b.step) {
    Step.Beans -> {
        val ids = (b.parts.filter { it.tenths > 0 }.map { it.bagId } + b.bagId).distinct()
        if (ids.size > 1) Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally)) {
            ids.forEach { id -> bags.find { it.id == id }?.let { bag ->
                val left = b.leftIn(bag)
                MiniBag(wholeGrams(left ?: 0), modifier = Modifier.graphicsLayer { alpha = if (left == null) .38f else 1f })
            } }
        }
        Unit
    }
    Step.Concentrate -> { Spacer(Modifier.height(6.dp)); Stepper("TWW", "", "${b.strength}%", small) { on.strength(it * Water.STEP) } }
    Step.Heat -> {
        Spacer(Modifier.height(if (small) 2.dp else 6.dp))
        Stepper("Target", "", if (b.probe && b.kettle.now != null) "${b.target} °C" else "", small) { on.target(it) }
        Stepper("Grind", if (b.best.isEmpty()) "" else "best " + b.best.sorted().joinToString { b.grinder.scale.text(it) }, b.grinder.scale.text(b.grind), small) { on.grind(b.grind + it) }
    }
    Step.Done -> Summary(b, askEmpty, small, on)
    else -> Unit
}

@Composable fun Cells(l: List<Triple<String, String, String>>, size: Number) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
    l.forEach { (v, u, label) -> Column { T(unit(v, u), size, C.ink, W5, font = Digits, height = 1.15, lines = 1); T(label, 14, C.quiet, height = 1.3, lines = 1) } }
}

@Composable private fun Summary(b: Brew, askEmpty: Bag?, small: Boolean, on: BrewActions) {
    Spacer(Modifier.height(if (small) 2.dp else 6.dp))
    // what wasn't measured isn't shown as if it were
    Cells(listOfNotNull(Triple(grams(b.dose ?: 0), "g", "beans"), Triple(b.grinder.scale.text(b.grind), "", "grind"), b.mixed?.let { Triple("${it.strength}", "%", "TWW") }, b.kettleAt?.let { Triple("$it", "°C", "temp") }), 23)
    val track = b.track ?: return; val lines = pourLines(b.profile, PourTracker(b.profile, b.pourDose, track).poured, track.ended?.seconds ?: 0.0)
    if (lines.isNotEmpty()) PourTable(lines, if (small) 3.dp else 6.dp)
    if (askEmpty != null) Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        MiniBag(askEmpty.shownLeft); T("Is this bag empty?", 17, weight = W6, modifier = Modifier.weight(1f))
        Small("Yes", Modifier.widthIn(58.dp), color = C.inner) { on.empty(true) }; Small("No", Modifier.widthIn(58.dp), color = C.inner) { on.empty(false) }
    }
}
@Composable fun PourTable(lines: List<PourLine>, pad: Dp) = Column(Modifier.fillMaxWidth()) {
    @Composable fun row(a: @Composable () -> Unit, b: @Composable () -> Unit, c: @Composable () -> Unit, p: Dp) = Row(Modifier.fillMaxWidth().padding(vertical = p)) {
        Box(Modifier.weight(1f)) { a() }; Box(Modifier.weight(1.2f), Alignment.CenterEnd) { b() }; Box(Modifier.weight(1.3f), Alignment.CenterEnd) { c() }
    }
    row({ T("Time", 14, C.quiet) }, { T("Poured", 14, C.quiet) }, { T("Flow", 14, C.quiet) }, 2.dp)
    lines.forEach { l ->
        Rule(C.ink.copy(alpha = .18f))
        row({ T(if (l.until) buildAnnotatedString { withStyle(SpanStyle(C.quiet, 13.sp, fontFamily = Letters)) { append("to ") }; append(l.time) } else unit(l.time, "s"), 21, weight = W5, font = Digits) },
            { T(unit("${l.grams}", "g"), 21, weight = W5, font = Digits) }, { T(unit(l.flow, "g/s"), 21, weight = W5, font = Digits) }, pad)
    }
}
