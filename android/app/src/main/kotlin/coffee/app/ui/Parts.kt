package coffee.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.*
import kotlinx.coroutines.*
import kotlin.math.roundToInt

fun age(days: Int?) = when (days) { null -> null; 1 -> "1 day old"; else -> "$days days old" }
fun g(tenths: Int) = wholeGrams(tenths)
private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
/** With its year only if it isn't this one. */
fun LocalDate.short(today: LocalDate) = "$dayOfMonth ${MONTHS[monthValue - 1].take(3)}" + if (year == today.year) "" else " $year"
fun LocalDate.near(today: LocalDate) = when (this) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() } + " $dayOfMonth" }
fun LocalDate.dayName(today: LocalDate) = when (this) { today -> "today"; today.minusDays(1) -> "yesterday"; else -> short(today) }
fun monthTitle(m: Int, today: LocalDate) = MONTHS[m % 12] + if (m / 12 == today.year) "" else " ${m / 12}"
val BrewRow.date: LocalDate get() = dayOf(at)
/** Not rated, and older than yesterday: it can still be rated, but doesn't ask for it any more. */
fun BrewRow.letGo(today: LocalDate) = rating == null && date < today.minusDays(1)
val BrewRow.grindText get() = grinder.scale.text(grind)
val CoffeeView.last get() = brews.firstOrNull()

/** The large bag with what's left in it. */
@Composable fun BagPicture(left: Int, start: Int, frozen: Boolean = false, modifier: Modifier = Modifier) = FixedText { Box(modifier.size(72.dp, 77.dp)) {
    if (frozen) Pouch(1f, Modifier.fillMaxSize(), C.frozen, C.iceBag, C.frozenTop, C.frozenEdge)
    else Pouch(if (start > 0) left.toFloat() / start else 0f, Modifier.fillMaxSize(), back = C.bagBack, top = C.bagTop, edge = C.rim)
    val big = left > 999
    T(unit("$left", "g", if (big) 11.sp else 13.sp, C.ink, Digits), if (big) 19 else 22, C.ink, W5, Modifier.align(Alignment.TopCenter).padding(top = if (big) 40.dp else 38.dp), Digits, height = 1.0, spacing = -.05, lines = 1)
} }
/** A small bag, as wide as its number needs. */
@Composable fun MiniBag(left: Int, frozen: Boolean = false, large: Boolean = false, card: Boolean = false, modifier: Modifier = Modifier) {
    val k = 1 + maxOf(0, "$left".length - 2) * 10f / 44; val w = (if (large) 72 else if (card) 38 else 44) * k; val h = if (large) 85 else if (card) 45 else 52
    val body = if (frozen) C.iceBag else C.bag; val lid = if (frozen) C.iceLid else C.rim
    FixedText { Box(modifier.size(w.dp, h.dp), Alignment.TopCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val v = 44 * k; val s = size.width / v
            scale(s, size.height / 52, Offset.Zero) {
                drawPath(PathParser().parsePathString("M7 12h${v - 14}l3 34a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4z").toPath(), body)
                drawRect(lid, Offset(7f, 3f), Size(v - 14, 6f))
            }
        }
        T("$left", if (large) 25 else if (card) 15 else 17, if (frozen) C.iceNumber else C.ink, W5, Modifier.align(Alignment.Center).padding(top = if (large) 15.dp else if (card) 8.dp else 10.dp), Digits, lines = 1)
    } }
}
fun List<Bag>.inOrder() = sortedWith(compareByDescending<Bag> { it.startTenths }.thenByDescending { it.leftTenths }.thenBy { it.id })

// headings, rows and boxes

@Composable fun TopBar(title: String, right: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().height(70.dp).padding(horizontal = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    T(title, TITLE, weight = W6, height = 1.2, spacing = -.01, modifier = Modifier.asTitle()); Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = right)
}
/** Without [onBack] there's only what's on the right. */
@Composable fun BackBar(onBack: (() -> Unit)?, right: String? = null, onRight: () -> Unit = {}) = BackBar(onBack, right, true, onRight)
@Composable fun BackBar(onBack: (() -> Unit)?, right: String?, /** What's on the right can be tapped. */ can: Boolean, onRight: () -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    if (onBack == null) Spacer(Modifier) else GoBack(onBack)
    if (right != null) Box(Modifier.height(58.dp).widthIn(70.dp).tap(enabled = can, onClick = onRight), Alignment.CenterEnd) { T(right, 17, if (can) C.ink else C.off, W5) }
}
@Composable fun GoBack(onBack: () -> Unit) = Box(Modifier.height(58.dp).widthIn(90.dp).tap("Back", onClick = onBack), Alignment.CenterStart) { T("← Back", 17, weight = W5) }
/** What a page is about, as large everywhere. */
@Composable fun Title(s: String, modifier: Modifier = Modifier, below: Dp = 14.dp) = T(s, TITLE, weight = W6, height = 1.14, modifier = modifier.padding(top = 2.dp, bottom = below).asTitle())
const val TITLE = 27
/** Where there's nothing to show. */
@Composable fun None(text: String, top: Dp) { val p = pictures
    if (p == null) T(text, 19, C.mut, align = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = top))
    else Column(Modifier.fillMaxWidth().padding(top = top * .6f), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { p.Empty(false, Modifier.size(113.dp, 120.dp)); T(text, 19, C.mut) }
}
/** A button in the title bar. */
@Composable fun Chip(text: String?, icon: Int?, label: String? = null, color: Color = C.tile, tint: Color = C.ink, outline: Boolean = false, onClick: () -> Unit) =
    Row(Modifier.height(44.dp).then(if (outline) Modifier.border(1.5.dp, C.edge, corner(14)) else Modifier.background(color, corner(14))).tap(label, onClick = onClick).padding(horizontal = 13.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (icon != null) Ic(icon, if (icon == R.drawable.ic_plus) 18 else 21, tint); if (text != null) T(text, 17, tint, W5)
    }
@Composable fun Tile(modifier: Modifier = Modifier, color: Color = C.tile, height: Dp = 50.dp, enabled: Boolean = true, label: String? = null, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) =
    Row(modifier.heightIn(height).background(color, corner(15)).tap(label, enabled, onClick = onClick).padding(horizontal = 6.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically, content)
/** Quiet, underlined, for what's rare. */
@Composable fun Rare(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(modifier.fillMaxWidth(), Alignment.Center) {
    Box(Modifier.heightIn(46.dp).tap(onClick = onClick).padding(18.dp, 12.dp), Alignment.Center) { T(buildAnnotatedString { withStyle(SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)) { append(text) } }, 16, C.soft) }
}
/** At the end of a page: takes away what it's about. */
@Composable fun Delete(text: String, modifier: Modifier = Modifier, gap: Dp = 26.dp, onClick: () -> Unit) = Last(text, modifier.padding(top = gap).fillMaxWidth(), C.goneTile, C.gone, onClick = onClick) { Ic(R.drawable.ic_bin, 24, C.gone) }
/** A button for something rare, at the end of a page. */
@Composable fun Last(text: String, modifier: Modifier = Modifier, color: Color = C.tile, ink: Color = C.ink, label: String? = null, onClick: () -> Unit, picture: @Composable () -> Unit) =
    Row(modifier.heightIn(58.dp).background(color, corner(16)).tap(label, onClick = onClick).padding(horizontal = 8.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { picture(); T(text, 18, ink, W6) }
/** The three ratings as a filter; the ones not picked fade. */
@Composable fun Ratings(on: Set<Rating>, tap: (Rating) -> Unit) = Row(Modifier.background(C.tile, corner(14)).padding(3.dp)) {
    listOf(Rating.Great, Rating.OK, Rating.Bad).forEach { r -> Box(Modifier.size(42.dp, 38.dp).tap("Only ${r.name}", selected = r in on) { tap(r) }, Alignment.Center) { Circle(r, 20, Modifier.alpha(if (on.isEmpty() || r in on) 1f else .25f)) } }
}

/** A line of text to fill in. What's typed counts at once. */
@Composable fun Field(label: String, value: String, modifier: Modifier = Modifier, big: Boolean = false, single: Boolean = true, /** For numbers: what's left of what was typed. */ keep: ((String) -> String)? = null, most: Int = 2000, /** Nothing comes after it. */ last: Boolean = false, /** Behind a number. */ unit: String = "", /** And in front of it. */ before: String = "", /** What it says while nothing is typed. */ quiet: ((String) -> String)? = null, focus: FocusRequester? = null, /** At the right, to tap. */ end: (@Composable () -> Unit)? = null, onChange: (String) -> Unit) = Column(modifier.padding(top = 9.dp)) {
    T(label, 14, C.mut); val style = TextStyle(C.ink, (if (big) 26 else 18).sp, W6, fontFamily = Letters, lineHeight = 1.2.em)
    // once typed in, the field keeps its own text, so a slow save can't make letters jump
    var own by remember { mutableStateOf<String?>(null) }; val t = own ?: value; var typing by remember { mutableStateOf(false) }
    Row { BasicTextField(t, { x -> val t = (keep?.invoke(x) ?: if (single) x.replace('\n', ' ') else x).take(most); if (own != null || t != value) { own = t; onChange(t.trim()) } }, Modifier.weight(1f).alignByBaseline().then(if (focus != null) Modifier.focusRequester(focus) else Modifier).then(if (quiet != null) Modifier.onFocusChanged { typing = it.isFocused } else Modifier).padding(top = 2.dp, bottom = 9.dp).semantics { contentDescription = label }, visualTransformation = if (quiet == null || typing) VisualTransformation.None else short(quiet), textStyle = style, cursorBrush = SolidColor(C.ink), singleLine = false,
        keyboardOptions = if (keep != null) KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next) else KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = if (last) ImeAction.Done else if (single) ImeAction.Next else ImeAction.Default)) { inner -> Box(Modifier.heightIn(if (big) 32.dp else 23.dp)) { if (t.isEmpty()) BasicText("Add", style = style.copy(C.off)); if (unit.isEmpty() || t.isEmpty()) inner() else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { if (before.isNotEmpty()) T(before, 18, C.ink, W6, lines = 1, modifier = Modifier.alignByBaseline()); Box(Modifier.weight(1f, false).width(IntrinsicSize.Min)) { inner() }; T(unit, 16, C.mut, lines = 1, modifier = Modifier.alignByBaseline()) } } }
    if (end != null) Box(Modifier.alignByBaseline()) { end() } }
    Rule()
}
/** Shows a shorter text than there is. A tap into it is one into what's there. */
private fun short(say: (String) -> String) = VisualTransformation { x -> val s = say(x.text).take(x.length); TransformedText(AnnotatedString(s), object : OffsetMapping { override fun originalToTransformed(offset: Int) = offset.coerceAtMost(s.length); override fun transformedToOriginal(offset: Int) = offset.coerceAtMost(x.length) }) }
/** What a bag cost. [value]: "18.50 EUR" or empty. Without one, [currency] is what it will be in. [set] gets both, so the currency stays when the price is typed again. */
@Composable fun PriceField(value: String, currency: String, bags: Int, modifier: Modifier = Modifier, pick: () -> Unit, set: (String, String) -> Unit) { val c = value.substringAfter(' ', currency)
    Field(if (bags > 1) "Price per bag" else "Price", value.substringBefore(' '), modifier, keep = { x -> x.filter { it.isDigit() || it == '.' || it == ',' }.take(9) },
        end = { Row(Modifier.tap("Currency, ${Money.names[c] ?: c}", onClick = pick), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { T(Money.sign(c), 16, C.soft, W5, lines = 1); Ic(R.drawable.ic_down, 16, C.mut) } }) { set(Money.read("$it $c").orEmpty(), c) }
}
/** Yes or no, in line with the fields beside it. */
@Composable fun Check(label: String, on: Boolean, modifier: Modifier = Modifier, tap: () -> Unit) = Column(modifier.semantics { role = Role.Checkbox; toggleableState = ToggleableState(on) }.tap(onClick = tap)) { val mark = C.dark
    Row(Modifier.weight(1f).heightIn(60.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).then(if (on) Modifier.background(C.button, corner(8)) else Modifier.border(2.dp, C.off, corner(8))).drawBehind { if (on) tick(mark) }); T(label, 18, weight = W6, lines = 1)
    }
    Rule()
}
/** What's chosen out of a list. */
@Composable fun Modifier.ticked(on: Boolean): Modifier { val mark = C.dark; return if (on) background(C.button, CircleShape).drawBehind { tick(mark) } else this }
fun DrawScope.tick(color: Color) = drawPath(Path().apply { moveTo(size.width * .28f, size.height * .52f); lineTo(size.width * .44f, size.height * .68f); lineTo(size.width * .73f, size.height * .35f) }, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
/** A box to type one line into. */
@Composable fun Entry(t: String, hint: String, modifier: Modifier, keys: KeyboardOptions, label: String = hint, go: () -> Unit, change: (String) -> Unit) =
    BasicTextField(t, change, modifier.semantics { contentDescription = label }, textStyle = TextStyle(C.ink, 17.sp, W5, fontFamily = Letters), cursorBrush = SolidColor(C.ink), singleLine = true, keyboardOptions = keys, keyboardActions = KeyboardActions { go() }) { inner ->
        Box(Modifier.height(52.dp).background(C.black, corner(14)).border(1.dp, C.hair, corner(14)).padding(horizontal = 15.dp), Alignment.CenterStart) { if (t.isEmpty()) T(hint, 17, C.off, W5); inner() }
    }
/** An own word or a new one: a box with a plus. */
@Composable fun WordInput(hint: String, most: Int = 24, /** An address: no capitals, and only added when it's a real one. */ address: ((String) -> String?)? = null, onAdd: (String) -> Unit) {
    var t by remember { mutableStateOf("") }; val add = { if (address != null) { if (address(t) != null) onAdd(t) } else { if (t.isNotBlank()) onAdd(t.trim()); t = "" } }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
        Entry(t, hint, Modifier.weight(1f), if (address != null) KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done) else KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), go = add) { t = it.take(most) }
        Box(Modifier.size(52.dp).background(C.strip, corner(14)).tap("Add", onClick = add), Alignment.Center) { Ic(R.drawable.ic_plus, 20) }
    }
}
/** Like a [Field], but it's picked somewhere else. */
@Composable fun Picked(label: String, value: String, modifier: Modifier = Modifier, u: String = "", tap: () -> Unit) = Column(modifier.tap(onClick = tap).padding(top = 9.dp)) {
    T(label, 14, C.mut); T(if (value.isEmpty()) AnnotatedString("Add") else if (u.isEmpty()) AnnotatedString(value) else unit(value, u, 16.sp), 18, if (value.isEmpty()) C.off else C.ink, W6, Modifier.padding(top = 2.dp, bottom = 9.dp), height = 1.2); Rule()
}
/** − and +, the same everywhere. With [hold] they go on by themselves while held down. */
@Composable fun Bits(label: String, high: Dp = 46.dp, hold: Boolean = false, /** Whether there's less, and more. */ less: Boolean = true, more: Boolean = true, by: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Bit("−", "$label down", high, hold, less) { by(-1) }; Bit("+", "$label up", high, hold, more) { by(1) } }
@Composable private fun Bit(sign: String, label: String, high: Dp, hold: Boolean, can: Boolean, tap: () -> Unit) { val act by rememberUpdatedState(tap); var down by remember { mutableStateOf(false) }
    Box(Modifier.size(48.dp, high).graphicsLayer { alpha = if (!can) .4f else if (down) .65f else 1f }.background(C.key, corner(12)).semantics { contentDescription = label; role = Role.Button; if (can) onClick { act(); true } else disabled() }.pointerInput(hold, can) { if (!can) return@pointerInput
        coroutineScope { detectTapGestures(onPress = { down = true; var held = false
            val go = launch { if (!hold) return@launch; delay(450); held = true; while (true) { act(); delay(90) } }
            val up = tryAwaitRelease(); go.cancel(); down = false; if (up && !held) act()
        }) }
    }, Alignment.Center) { T(sign, 25, weight = W5) }
}
/** A label and value box, two next to each other. */
@Composable fun Box2(label: String, value: AnnotatedString, missing: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.heightIn(84.dp).background(C.tile, corner(20)).then(if (missing) Modifier.border(2.dp, C.rate, corner(20)) else Modifier).tap(onClick = onClick).padding(14.dp)) {
        T(label, 15, C.mut); T(value, 20, if (missing) C.rate else C.ink, W6, Modifier.padding(top = 9.dp))
    }

// the timeline, the same everywhere

sealed interface Line { val key: String
    data class Month(val title: String, /** What was drunk in it. */ val cost: String = "", val sign: String = "") : Line { override val key get() = "m$title" }
    data class Name(val coffee: Long, val name: String, val brewer: Brewer, val first: Long) : Line { override val key get() = "n$first" }
    data class Gear(val brewer: Brewer, val before: Long, val top: Boolean) : Line { override val key get() = "g$before" }
    data class One(val b: BrewRow, val last: Boolean) : Line { override val key get() = "b${b.id}" }
}
/** The taste words by their id. */
val LocalWords = compositionLocalOf<Map<Long, TasteWord>> { emptyMap() }
/** What it tasted like, in the order it was tapped. */
@Composable fun BrewRow.tastes(): List<String> { val all = LocalWords.current; return words.mapNotNull { all[it]?.name } }
/** The brew that's just being deleted: its row folds away. */
val LocalGone = compositionLocalOf<Long?> { null }
@Composable private fun Modifier.folds(away: Boolean): Modifier {
    val h by animateFloatAsState(if (away) 0f else 1f, if (LocalMotion.current) tween(FOLD) else snap())
    return if (h == 1f) this else clipToBounds().graphicsLayer { alpha = h }.layout { m, c -> val p = m.measure(c); layout(p.width, (p.height * h).toInt()) { p.place(0, 0) } }
}
/** "1 410", with a thin space. */
fun money(x: Double) = "%,d".format(java.util.Locale.US, x.roundToInt()).replace(',', '\u2009')
/** [own]: on a coffee's page, where the brewer takes the place of the coffee's name. */
fun lines(brews: List<BrewRow>, names: Map<Long, String>, today: LocalDate, own: Boolean, sign: String = "", cost: (List<BrewRow>) -> Double? = { null }): List<Line> = buildList {
    var month = -1; val months = brews.groupBy { it.date.year * 12 + it.date.monthValue - 1 }
    timeline(brews, { it.date.toEpochDay() }, { it.date.year * 12 + it.date.monthValue - 1 }, { it.coffeeId }).forEach { r ->
        if (r.month != month) { month = r.month; add(Line.Month(monthTitle(month, today), months[month]?.let(cost)?.let(::money).orEmpty(), sign)) }
        var gear = r.brews[0].brewer; val f = r.brews[0].id
        add(if (own) Line.Gear(gear, f, true) else Line.Name(r.coffee, names[r.coffee].orEmpty(), gear, f))
        r.brews.forEachIndexed { i, b -> if (b.brewer != gear) { gear = b.brewer; add(Line.Gear(gear, b.id, false)) }; add(Line.One(b, i == r.brews.lastIndex)) }
    }
}
@Composable private fun Modifier.thread(up: Boolean, down: Boolean): Modifier { val line = C.edge; return drawBehind { val x = 13.5.dp.toPx(); drawLine(line, Offset(x, if (up) 0f else size.height / 2), Offset(x, if (down) size.height else size.height / 2), 2.dp.toPx()) } }
/** [what]: what [cost] is, for who has it read out. */
@Composable fun MonthLine(title: String, cost: String, sign: String, what: String) = Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp), Arrangement.SpaceBetween) { T(title, 17, C.mut, W5, Modifier.alignByBaseline(), Digits)
    if (cost.isNotEmpty()) T(unit(cost, sign, 15.sp), 19, weight = W5, modifier = Modifier.alignByBaseline().semantics { contentDescription = "$what $cost $sign" }, font = Digits, lines = 1) }
@Composable fun LineView(l: Line, today: LocalDate, openCoffee: (Long) -> Unit, openBrew: (Long) -> Unit) = when (l) {
    is Line.Month -> MonthLine(l.title, l.cost, l.sign, "Coffee for")
    is Line.Name -> Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(46.dp).thread(false, true).tap(onClick = { openCoffee(l.coffee) }), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.width(27.dp).background(C.black), Alignment.Center) { Ic(l.brewer.icon, 29, modifier = Modifier.requiredSize(29.dp)) }; T(l.name, 18, weight = W6, height = 1.18, modifier = Modifier.weight(1f)); Ic(R.drawable.ic_right, 20, C.off)
    }
    is Line.Gear -> Row(Modifier.fillMaxWidth().padding(top = if (l.top) 8.dp else 0.dp).heightIn(42.dp).thread(!l.top, true), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.width(27.dp).background(C.black), Alignment.Center) { Ic(l.brewer.icon, 29, modifier = Modifier.requiredSize(29.dp)) }; T(l.brewer.title, 15, C.soft)
    }
    is Line.One -> { val b = l.b; val tastes = b.tastes()
        Box(Modifier.folds(LocalGone.current == b.id)) { OpensOut("brew ${b.id}", C.black, Modifier.fillMaxWidth().thread(true, !l.last).tap(onClick = { openBrew(b.id) })) { Row(Modifier.fillMaxWidth().heightIn(60.dp).padding(vertical = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.background(C.black, CircleShape).padding(vertical = 5.dp)) { Circle(b.rating, 27, color = if (b.letGo(today)) C.off else null) }
            Column(Modifier.weight(1f)) {
                T(buildAnnotatedString { withStyle(SpanStyle(if (b.letGo(today)) C.faint else if (b.rating == null) C.rate else C.ink, fontWeight = W5)) { append(b.rating?.name ?: "Rate") }; if (tastes.isNotEmpty()) append(", " + tastes.joinToString().lowercase()) }, 17, C.soft)
                T(b.date.near(today), 14, C.faint)
            }
            Ic(b.grinder.icon, 38, C.soft)
            Column(Modifier.widthIn(58.dp).semantics(true) { contentDescription = "${b.grinder.title}, grind ${b.grindText}, ${grams(b.dose)} g" }, horizontalAlignment = Alignment.End) { T(b.grindText, 19, weight = W5, font = Digits, lines = 1); T("${grams(b.dose)} g", 14, C.faint, lines = 1) }
        } } }
    }
}
