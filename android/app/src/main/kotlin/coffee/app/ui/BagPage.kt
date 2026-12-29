package coffee.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import coffee.app.R
import coffee.app.data.*
import coffee.core.*
import java.time.LocalDate

// one bag in the kitchen: what's in it, its tag and where it's from. What the coffee is, and its brews, are on the coffee's own pages

/** "Frozen for 6 days", or once it's out "27 days in the freezer". */
private fun Bag.cold(today: LocalDate): String? = coldDays(today)?.let { n -> val days = if (n == 1) "1 day" else "$n days"
    if (isFrozen) (if (n == 0) "Frozen today" else "Frozen for $days") else if (n == 0) null else "$days in the freezer" }

interface BagActions {
    /** No brew is being made from it. Until then it stays as it is. */
    val free: Boolean
    fun back()
    fun left(tenths: Int)
    fun freeze()
    fun takeOut()
    /** Null: it never was in the freezer. */
    fun frozen(day: LocalDate?)
    /** Null: it's still in there. */
    fun thawed(day: LocalDate?)
    fun empty()
    fun undoEmpty()
    /** Waits for one, new or instead of the one it has. Null: this phone can't read any. */
    val tag: (() -> Unit)?
    fun untag()
    fun purchase()
}

private enum class BagAsk { Empty, Frozen, TakenOut }
@Composable fun BagPage(b: Bag, p: Purchase?, today: LocalDate, on: BagActions) { val can = on.free && b.emptied == null
    var ask by remember { mutableStateOf<BagAsk?>(null) }
    // the grams while they're typed, and what they'll be if that's right. The field still says where its cursor is after it's done, that doesn't open it again
    var typed by remember { mutableStateOf<TextFieldValue?>(null) }; var grams by remember { mutableStateOf<Int?>(null) }; var number by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun done() { grams = typed?.text?.toIntOrNull()?.takeIf { it != b.shownLeft }; typed = null }
    BackHandler(typed != null) { typed = null }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) { BackBar({ if (typed != null) typed = null else on.back() })
            // a tap beside the number is the end of typing, and nothing else
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).endsTyping(typed != null, { number }, ::done).padding(18.dp, 6.dp, 18.dp, 18.dp)) {
                Column(Modifier.fillMaxWidth().clip(corner(20)).background(C.tile)) {
                    Box(Modifier.fillMaxWidth().height(14.dp).background(if (b.isFrozen) C.iceLid else C.bag))
                    Row(Modifier.fillMaxWidth().padding(17.dp, 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { val old = age(b.ageDays(today)); val cold = b.cold(today)
                        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                            if (old != null) T(old, 24, weight = W6, modifier = Modifier.asTitle()) else T("No roast date", 17, C.mut)
                            if (cold != null) Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_flake, 20, C.coldInk); T(cold, 17, C.coldInk, W6) }
                        }
                        GramsLeft(b.shownLeft, typed, Modifier.onGloballyPositioned { number = it }, if (can) ({ typed = "${b.shownLeft}".let { TextFieldValue(it, TextRange(0, it.length)) } }) else null, ::done) { if (typed != null) typed = it }
                    }
                    if (b.tag != null || on.tag != null) Row(Modifier.fillMaxWidth().background(C.raised).heightIn(60.dp).padding(17.dp, 9.dp, 10.dp, 9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Ic(R.drawable.ic_split_tag, 22, C.ice); T(if (b.tag != null) "Has a tag" else "No tag", 17, modifier = Modifier.weight(1f).padding(start = 4.dp))
                        if (b.tag != null) Small("Remove", color = C.key, size = 17, height = 42.dp, label = "Remove the tag", onClick = on::untag)
                        on.tag?.let { Small(if (b.tag != null) "New" else "Add", color = C.key, size = 17, height = 42.dp, label = if (b.tag != null) "New tag" else "Add a tag", onClick = it) }
                    }
                }
                Row(Modifier.padding(top = 10.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) { val m = Modifier.weight(1f)
                    // once it was taken out it isn't frozen again
                    if (b.isFrozen) Act(R.drawable.ic_flake, "Take it out", can, m, on::takeOut) else Act(R.drawable.ic_flake, "Freeze", can && !b.wasFrozen, m, on::freeze)
                    if (b.emptied != null) Act(R.drawable.ic_bag, "Not empty", true, m, on::undoEmpty) else Act(R.drawable.ic_bag, "Empty", can, m) { if (b.asksBeforeEmpty) ask = BagAsk.Empty else on.empty() }
                }
                val cold = listOf(Triple("Frozen", b.frozen, BagAsk.Frozen), Triple("Taken out", b.thawed, BagAsk.TakenOut)).mapNotNull { (l, d, a) -> d?.let { Triple(l, it.dayName(today).replaceFirstChar(Char::uppercase), a) } }
                if (cold.isNotEmpty()) Column(Modifier.padding(top = 10.dp)) { if (can) Pairs(cold) { (l, d, a), m -> Picked(l, d, m) { ask = a } } else Shown(cold.map { it.first to it.second }, Modifier.padding(top = 8.dp)) }
                if (p != null) Column(Modifier.fillMaxWidth().padding(top = 18.dp).tap(onClick = on::purchase).padding(bottom = 6.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T("Purchase", 22, weight = W6, modifier = Modifier.asTitle()); Ic(R.drawable.ic_right, 20, C.mut) }
                    Shown(p.facts(today), Modifier.padding(top = 4.dp))
                }
            }
        }
        grams?.let { n -> Sure("Change the weight?", "From ${b.shownLeft} g to $n g", { grams = null }, "Change") { grams = null; on.left(n * 10) } }
        when (ask) {
            BagAsk.Empty -> Sure("Is this bag empty?", "It should still have ${b.shownLeft} g", { ask = null }, "It's empty") { ask = null; on.empty() }
            BagAsk.Frozen -> DateDialog("Frozen", b.frozen, b.thawed ?: today, { on.frozen(null) }, { ask = null }, b.roasted, on::frozen)
            BagAsk.TakenOut -> DateDialog("Taken out", b.thawed, today, { on.thawed(null) }, { ask = null }, b.frozen, on::thawed)
            null -> {}
        }
    }
}
@Composable private fun Act(icon: Int, text: String, can: Boolean, modifier: Modifier, tap: () -> Unit) = Tile(modifier, height = 56.dp, enabled = can, onClick = tap) { Ic(icon, 21, if (can) C.soft else C.off); T(text, 17, if (can) C.ink else C.off, W6, lines = 1) }

/** What's in the bag. A tap on it, and it's typed right there. [type]: null if that isn't possible now. */
@Composable private fun GramsLeft(left: Int, typed: TextFieldValue?, modifier: Modifier, type: (() -> Unit)?, done: () -> Unit, change: (TextFieldValue) -> Unit) {
    val line = if (typed != null) C.ink else if (type != null) C.edge else Color.Transparent
    Box(modifier.heightIn(56.dp).then(if (typed != null) Modifier else if (type != null) Modifier.tap("$left grams left, change", onClick = type) else Modifier.semantics { contentDescription = "$left grams left" })
        .drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(bottom = 5.dp), Alignment.Center) {
        if (typed == null) T(unit("$left", "g", .55.em), 47, weight = W5, font = Digits, height = 1.0, spacing = -.05, lines = 1)
        else Row { val focus = remember { FocusRequester() }; LaunchedEffect(Unit) { focus.requestFocus() }
            BasicTextField(typed, { x -> change(x.copy(text = x.text.filter(Char::isDigit).take(4))) }, Modifier.alignByBaseline().width(IntrinsicSize.Min).widthIn(min = 26.dp).focusRequester(focus).semantics { contentDescription = "Grams left" },
                textStyle = TextStyle(C.ink, 47.sp, W5, fontFamily = Digits, lineHeight = 1.em, letterSpacing = (-.05 * LocalLook.current.type.tight).em), singleLine = true, cursorBrush = SolidColor(C.ink),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { done() })
            T(" g", 26, C.mut, W5, Modifier.alignByBaseline(), lines = 1)
        }
    }
}
/** While something is typed: a tap that isn't on [field] only ends that. */
private fun Modifier.endsTyping(typing: Boolean, field: () -> LayoutCoordinates?, done: () -> Unit) = if (!typing) this else composed { var here by remember { mutableStateOf<LayoutCoordinates?>(null) }; val end by rememberUpdatedState(done)
    onGloballyPositioned { here = it }.pointerInput(Unit) { awaitEachGesture {
        val d = awaitFirstDown(false, PointerEventPass.Initial); val f = field(); val h = here
        if (f == null || h == null || !f.isAttached || !h.isAttached || !h.localBoundingBoxOf(f).contains(d.position)) { d.consume(); end() }
    } }
}

/** The bags of a coffee, on its Edit page: each one opens its own. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Bags(l: List<Bag>, open: (Bag) -> Unit) { T("Bags", 22, weight = W6, modifier = Modifier.padding(top = 26.dp, bottom = 8.dp).asTitle())
    // the pictures line up with the text, not the room around them that can be tapped too
    FlowRow(Modifier.fillMaxWidth().offset((-6).dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) { l.forEach { b ->
        Column(Modifier.heightIn(86.dp).tap((if (b.isFrozen) "Frozen bag" else "Bag") + " with ${b.shownLeft} g" + if (b.tag != null) ", has a tag" else "") { open(b) }.padding(6.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
            MiniBag(b.shownLeft, b.isFrozen); if (b.tag != null) Ic(R.drawable.ic_split_tag, 22, C.ice)
        }
    } }
}
