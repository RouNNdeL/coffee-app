package coffee.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.LocalDate
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.*

interface StartActions { fun weigh(); fun leave(); fun all(); fun brewer(b: Brewer); fun grinder(g: Grinder); fun profile(p: Profile); fun grind(n: Int); fun edit(p: Profile) }

/** The grind map of this coffee, and what to brew with. Turning it sets the grind, which can still change later. */
@Composable fun StartScreen(b: Brew, lib: Library, today: LocalDate, battery: Int?, on: StartActions) {
    var pick by remember { mutableIntStateOf(-1) }
    if (pick >= 0) { androidx.activity.compose.BackHandler { pick = -1 }; PickPage(pick, b.brewer, b.grinder, b.profile, lib, Picks(on::brewer, on::grinder, on::profile, on::edit)) { pick = -1 } } else FixedText { GrindMap(b, lib, today, battery, on) { pick = it } }
}

private const val PER_ROW = 7
@Composable private fun GrindMap(b: Brew, lib: Library, today: LocalDate, battery: Int?, on: StartActions, pick: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
    val w = min(maxWidth.value, 430f); val h = maxHeight.value; val q = dialScale(h); val small = h < 680; val scale = b.grinder.scale; val per = scale.degrees() * PI / 180
    val brews = lib.coffee(b.coffeeId)?.brews.orEmpty(); val list = brews.filter { it.brewer == b.brewer && it.grinder == b.grinder }; val at = list.groupBy { it.grind }; val old = remember(list, today) { list.filter { it.letGo(today) }.map { it.id }.toSet() }
    var name by remember { mutableFloatStateOf(26f) }; val ringTop = 12 + name + 10; val top = max(60f, 12 + name + 38)
    var held by remember { mutableStateOf<Double?>(null) }; var goal by remember(b.brewer, b.grinder) { mutableIntStateOf(b.grind) }; val turn = remember(b.brewer, b.grinder) { Animatable(goal.toFloat()) }
    LaunchedEffect(turn) { snapshotFlow { held to goal }.collectLatest { (h, g) -> if (h != null) turn.snapTo(h.toFloat()) else turn.animateTo(g.toFloat(), spring(1f, 300f)) } }
    fun set(n: Int) { goal = n.coerceIn(scale.range); on.grind(goal) }
    val from = remember(lib, b.coffeeId, b.brewer, b.grinder) { lib.start(b.coffeeId, b.brewer, b.grinder) }
    val here by remember(turn, scale) { derivedStateOf { turn.value.roundToInt().coerceIn(scale.range) } }; val nearby = at[here].orEmpty(); var sel by remember(here, b.brewer, b.grinder) { mutableStateOf(nearby.firstOrNull()?.id) }
    val fade = remember { Animatable(1f) }; LaunchedEffect(here) { fade.snapTo(0f); fade.animateTo(1f, tween(180, easing = LinearEasing)) }
    val paint = rememberDial(); val look = C
    Box(Modifier.width(w.dp).fillMaxHeight()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = h.dp).height(IntrinsicSize.Max).drawBehind { val d = this; val ring = Ring(turn.value.toDouble(), scale.degrees(), 1.0, 1.0, min = scale.range.first.toDouble(), max = scale.range.last.toDouble(), grind = scale)
            d.inDp { c -> paint.draw(c, w, top, q, d.size.height / d.density, listOf(ring), ring.value, true); paint.pointer(c, w, top) }
            // the small circles are only an overview: at most twelve per setting
            val r0 = w * RIM; val cy = top + r0
            at.forEach { (g, l) ->
                val a = (g - turn.value) * per; val seen = ((.58 - abs(a)) / .1).coerceIn(0.0, 1.0).toFloat(); val n = min(12, l.size)
                if (seen > 0) for (i in 0 until n) { val row = i / 6; val x = (i % 6 - (min(6, n - row * 6) - 1) / 2.0) * 10; val r = r0 + 12 - 107 * q - 3.75 - row * 10
                    d.circle(l[i].rating, ((w / 2 + sin(a) * r + cos(a) * x) * d.density).toFloat(), ((cy - cos(a) * r + sin(a) * x) * d.density).toFloat(), 7.5f * d.density, seen, 1.5f * d.density, if (l[i].id in old) look.off else null, look) }
            }
        }.padding(18.dp, 12.dp, 18.dp, 10.dp), Arrangement.spacedBy(10.dp)) {
            val density = LocalDensity.current
            Box(Modifier.fillMaxWidth().padding(40.dp, 4.dp, 40.dp, 0.dp).onSizeChanged { name = it.height / density.density + 4 }, Alignment.TopCenter) { T(b.coffee, 17, C.mut, W6, align = TextAlign.Center, height = 1.15) }
            val spin by rememberUpdatedState(turn); val put by rememberUpdatedState<(Int) -> Unit> { set(it) }
            Box(Modifier.fillMaxWidth().height(max(20f, top - ringTop + q * 107 + 35).dp).semantics { contentDescription = "Grind ${scale.text(here)}, ${nearby.size} brews" }.pointerInput(scale, w, top, ringTop) {
                fun angle(o: Offset) = atan2(o.x / density.density + 18 - w / 2, top + w * RIM - ringTop - o.y / density.density).toDouble()
                fun near(x: Double) = x.coerceIn(scale.range.first - .4, scale.range.last + .4)
                awaitEachGesture {
                    val d = awaitFirstDown(); var a0 = 0.0; var v0 = 0.0
                    val go = awaitHorizontalTouchSlopOrCancellation(d.id) { c, _ -> c.consume(); a0 = angle(c.position); v0 = spin.value.toDouble() }
                    if (go == null) { val up = currentEvent.changes.firstOrNull { it.id == d.id }; if (up != null && !up.pressed && !up.isConsumed) put(near(spin.value + angle(d.position) / per).roundToInt()) }
                    else { horizontalDrag(go.id) { held = near(v0 - (angle(it.position) - a0) / per); it.consume() }; held?.let { put(it.roundToInt()) }; held = null }
                }
            })
            val rows = min(if (h >= 800) 3 else if (h >= 720) 2 else 1, ceil((at.values.maxOfOrNull { it.size } ?: 0) / PER_ROW.toFloat()).toInt()); val fit = rows * PER_ROW; val more = nearby.size > fit
            Column(Modifier.fillMaxWidth().height((rows * 46).dp).alpha(fade.value), Arrangement.Center) {
                (nearby.take(if (more) fit - 1 else fit).map { it as BrewRow? } + if (more) listOf(null) else emptyList()).chunked(PER_ROW).forEach { row ->
                    Row(Modifier.fillMaxWidth(), Arrangement.Center) { row.forEach { x ->
                        Box(Modifier.size(((w - 36) / PER_ROW).dp, 46.dp).tap(x?.let { "${it.rating?.name ?: "Not rated"}, ${it.date.dayName(today)}" } ?: "All brews", selected = x != null && x.id == sel) { if (x == null) on.all() else sel = x.id }, Alignment.Center) {
                            if (x == null) T("+${nearby.size - fit + 1}", 17, weight = W5, font = Digits) else { if (x.id == sel) Canvas(Modifier.size(42.dp)) { drawCircle(look.dial.now, 19.75.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx())) }; Circle(x.rating, 31, color = if (x.id in old) C.off else null) }
                        }
                    } }
                }
            }
            Box(Modifier.fillMaxWidth().heightIn(if (list.isEmpty()) 60.dp else 82.dp), Alignment.TopCenter) { Result(nearby.find { it.id == sel }, b, brews, list, today, from) }
            Gear(b, small, pick)
            if (battery != null && battery <= 15) T("Scale battery $battery%", 16, C.warn, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
            Spacer(Modifier.weight(1f)); Big("Weigh beans", Modifier.fillMaxWidth(), height = if (h < 640) 46.dp else 54.dp, onClick = on::weigh)
        }
        Corner(R.drawable.ic_back, "Back", Modifier.align(Alignment.TopStart), on::leave)
    }
}
@Composable private fun Result(x: BrewRow?, b: Brew, all: List<BrewRow>, list: List<BrewRow>, today: LocalDate, from: Start?) {
    if (x != null) Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 5.dp).heightIn(32.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            T(x.rating?.name ?: "Not rated", 18, weight = W6)
            Row(Modifier.weight(1f), Arrangement.spacedBy(7.dp)) { x.tastes().take(3).forEach { t -> Box(Modifier.background(C.ink.copy(alpha = .2f), corner(10)).padding(10.dp, 3.dp)) { T(t, 16, weight = W5, lines = 1) } } }
            T(x.date.dayName(today), 16, C.mut, lines = 1)
        }
        Cells(listOfNotNull(Triple(grams(x.dose), "g", "beans"), x.mixed?.let { Triple("$it", "%", "TWW") }, x.kettle?.let { Triple("$it", "°C", "temp") }, Triple(clock(x.seconds), "", "time")), 22)
    } else if (list.isNotEmpty()) T("No brews", 19)
    else Column(horizontalAlignment = Alignment.CenterHorizontally) {
        T(if (all.isEmpty()) "First brew of this coffee" else "No brews with these yet", 19, align = TextAlign.Center)
        from?.grindFrom?.let { T("${b.grinder.scale.text(from.grind)} was the last grind, for $it", 15, C.mut, align = TextAlign.Center, modifier = Modifier.padding(top = 3.dp)) }
    }
}
@Composable private fun Gear(b: Brew, small: Boolean, pick: (Int) -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (small) 6.dp else 8.dp)) {
    val shape = corner(18)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
        listOf(b.brewer.icon to b.brewer.title, b.grinder.icon to b.grinder.title).forEachIndexed { i, (icon, title) ->
            val m = Modifier.weight(1f).fillMaxHeight().background(C.raised, shape).tap("${if (i == 0) "Brewer" else "Grinder"} $title") { pick(i) }
            if (small) Row(m.heightIn(52.dp).padding(8.dp, 6.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Ic(icon, 34); T(title, 14, weight = W5, height = 1.2) }
            else Column(m.padding(13.dp, 11.dp, 11.dp, 12.dp), Arrangement.spacedBy(7.dp)) { Row { Ic(icon, 46); Spacer(Modifier.weight(1f)); Ic(R.drawable.ic_right, 18, C.arrow) }; T(title, 16, weight = W5, height = 1.2) }
        }
    }
    Row(Modifier.fillMaxWidth().heightIn(if (small) 42.dp else 54.dp).background(C.raised, shape).tap("Profile ${b.profile.name}") { pick(2) }.padding(13.dp, if (small) 4.dp else 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        ProfilePicture(b.profile, 46, if (small) 30 else 36); T(b.profile.name, 16, weight = W5, modifier = Modifier.weight(1f)); Ic(R.drawable.ic_right, 18, C.arrow)
    }
}

/** Every choice at once, on a page of its own. */
class Picks(val brewer: (Brewer) -> Unit, val grinder: (Grinder) -> Unit, val profile: (Profile) -> Unit, val edit: ((Profile) -> Unit)? = null)
/** One choice on a page of its own. [what]: 0 brewer, 1 grinder, 2 profile. What's chosen is there even if it isn't in the settings any more. */
@Composable fun PickPage(what: Int, brewer: Brewer, grinder: Grinder, profile: Profile, lib: Library, on: Picks, done: () -> Unit) = Column(Modifier.fillMaxSize()) {
    BackBar(done); val s = lib.settings
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 16.dp), Arrangement.spacedBy(10.dp)) {
        Title(listOf("Brewer", "Grinder", "Profile")[what], below = 4.dp)
        @Composable fun tile(icon: Int, title: String, chosen: Boolean, m: Modifier, tap: () -> Unit) = Column(m.heightIn(132.dp).background(if (chosen) C.button else C.tile, corner(20)).tap(selected = chosen) { tap(); done() }.padding(14.dp), Arrangement.SpaceBetween) { val c = if (chosen) C.dark else C.ink; Ic(icon, 68, c); T(title, 17, c, W5, Modifier.padding(top = 14.dp), height = 1.2) }
        when (what) {
            0 -> Pairs((s.brewers + brewer).distinct()) { x, m -> tile(x.icon, x.title, x == brewer, m) { on.brewer(x) } }
            1 -> Pairs((s.grinders + grinder).distinct()) { x, m -> tile(x.icon, x.title, x == grinder, m) { on.grinder(x) } }
            else -> {
                lib.choices(brewer, profile).forEach { p -> val chosen = p.id == profile.id; val c = if (chosen) C.dark else C.ink
                    Row(Modifier.fillMaxWidth().heightIn(76.dp).background(if (chosen) C.button else C.tile, corner(20)).tap(selected = chosen) { on.profile(p); done() }.padding(16.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                        ProfilePicture(p, 58, 44, c); T(p.name, 17, c, W5, Modifier.weight(1f)); if (!p.free) T(clock(p.ends().last()), 17, if (chosen) C.darkSoft else C.mut, W5, font = Digits)
                    } }
                on.edit?.takeIf { !profile.free }?.let { e -> Small("Edit ${profile.name}", Modifier.fillMaxWidth().padding(top = 4.dp), size = 17, height = 54.dp) { e(profile) } }
            }
        }
    }
}
/** Two next to each other. [wide] ones have the whole row. */
@Composable fun <X> Pairs(l: List<X>, wide: (X) -> Boolean = { false }, item: @Composable (X, Modifier) -> Unit) = l.fold(emptyList<List<X>>()) { rows, x -> val last = rows.lastOrNull(); if (last?.size == 1 && !wide(last[0]) && !wide(x)) rows.dropLast(1) + listOf(last + x) else rows + listOf(listOf(x)) }.forEach { r -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) { r.forEach { item(it, Modifier.weight(1f).fillMaxHeight()) }; if (r.size == 1 && !wide(r[0])) Spacer(Modifier.weight(1f)) } }
