package coffee.app.ui

import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*

// How pages change. One switch in the settings turns all of it off. The numbers and dials of a brew have nothing to do with this.

val LocalMotion = staticCompositionLocalOf { true }
private class Morph(val shared: SharedTransitionScope, val visible: AnimatedVisibilityScope)
private val LocalMorph = compositionLocalOf<Morph?> { null }
/** Nothing in here flies to the page that comes, it fades with the rest. */
@Composable fun Still(content: @Composable () -> Unit) = CompositionLocalProvider(LocalMorph provides null, content = content)
const val TIME = 340
/** From tab to tab: used all the time, so it sets off at full speed and is over before anyone waits for it. */
private const val TAB = 180
private val MOVE = BoundsTransform { _, _ -> tween(TIME, easing = FastOutSlowInEasing) }

private val ORDER = listOf(Page.Coffees, Page.Purchases, Page.Brews, Page.Scale, Page.Settings)
/** [deep] grows out of something on [from]: a coffee out of its card, a brew out of its row. */
/** The coffees and the purchases are under the same titles, which stay where they are. */
private val HOME = setOf(Page.Coffees, Page.Purchases)
private fun grows(deep: Page, from: Page) = when (deep) { is Page.One -> from is Page.Coffees || from is Page.Archive; is Page.Brew -> from is Page.Brews || from is Page.One || from is Page.Theirs; is Page.Archive -> from is Page.Coffees; is Page.Pours, is Page.Words, is Page.Currency -> from is Page.Settings; else -> false }
/** What grows does so over a page that fades. Tabs go sideways in their order. All others come in from the right over the page before, and leave to the right on the way back. */
private fun change(moves: Boolean, from: Pair<Int, Page>, to: Pair<Int, Page>): ContentTransform {
    val (d0, a) = from; val (d1, b) = to; val t = tween<IntOffset>(TIME, easing = FastOutSlowInEasing); val top = d1.toFloat()
    return if (!moves || a is Page.One && b is Page.One && a.id == b.id || d0 == d1 && a.kept() == b.kept()) ContentTransform(EnterTransition.None, ExitTransition.None, top, null)
    else if (a in HOME && b in HOME) ContentTransform(fadeIn(tween(140)), fadeOut(tween(90, 60)), top, null)
    else if (a in ORDER && b in ORDER) { val s = if (ORDER.indexOf(b) > ORDER.indexOf(a)) 1 else -1; val q = tween<IntOffset>(TAB, easing = LinearOutSlowInEasing); ContentTransform(slideInHorizontally(q) { it * s }, slideOutHorizontally(q) { -it * s }, top, null) }
    else if (d1 > d0 && grows(b, a) || d1 < d0 && grows(a, b)) ContentTransform(fadeIn(tween(190, 60)), fadeOut(tween(if (a is Page.One || b is Page.One) 110 else 240)), top, null)
    else if (d1 >= d0) ContentTransform(slideInHorizontally(t) { it }, slideOutHorizontally(t) { -it / 4 } + fadeOut(tween(TIME), .35f), top, null)
    else ContentTransform(slideInHorizontally(t) { -it / 4 } + fadeIn(tween(TIME), .35f), slideOutHorizontally(t) { it }, top, null)
}
/** Shows [page]. For a moment the one before it is still there, so it's not for pages that hold on to the scale, the camera or tags. */
@Composable fun Turning(depth: Int, page: Page, content: @Composable (Int, Page) -> Unit) = SharedTransitionLayout(Modifier.fillMaxSize()) {
    val moves = LocalMotion.current
    AnimatedContent(depth to page, Modifier.fillMaxSize(), { change(moves, initialState, targetState) }, contentKey = { (d, p) -> place(d, p) }) { (d, p) -> CompositionLocalProvider(LocalMorph provides if (moves) Morph(this@SharedTransitionLayout, this) else null) {
        // without animations the page before is still there for a single frame, but never seen
        val seen = moves || d == depth && p == page; Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (seen) 1f else 0f }.background(C.black)) {
            when (p) { is Page.Brew -> Opened("brew ${p.id}", C.black) { content(d, p) }; is Page.Archive -> Opened("archive", C.black) { content(d, p) }; is Page.Pours -> Opened("profile ${p.id}", C.inner) { content(d, p) }; is Page.Words -> Opened("words", C.tile) { content(d, p) }; is Page.Currency -> Opened("currency", C.tile) { content(d, p) }; else -> content(d, p) }
        }
    } }
}

/** Where the last tap was that opens a page of its own, and in which colour. */
class Origin { var rect: Rect? = null; var color = Color.Black; fun take() = rect.also { rect = null } }
val LocalOrigin = staticCompositionLocalOf { Origin() }
/** The page this opens grows out of it. */
@Composable fun Modifier.origin(color: Color): Modifier { val o = LocalOrigin.current; val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onGloballyPositioned { at[0] = it }.pointerInput(color) { awaitPointerEventScope { while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) at[0]?.takeIf { it.isAttached }?.let { o.rect = it.boundsInRoot(); o.color = color } } }
}
/**
 * A page that holds on to the scale, the camera or tags: it grows out of the button over the page before, and nothing of it is ever there twice.
 * The button's colour is gone while it's still small, a large white area would be a flash. The page comes in whole, as wide as what grows, never cut by its edge.
 */
@Composable fun Arriving(on: Boolean, there: () -> Unit, content: @Composable () -> Unit) {
    val black = C.black; val page = C.page; val o = LocalOrigin.current; val from = remember { o.take() }; val color = remember { o.color }; val a = remember { Animatable(if (on) 0f else 1f) }; var at by remember { mutableStateOf(Offset.Zero) }; val path = remember { Path() }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(ARRIVE, easing = LinearEasing)); there() }
    fun part(from: Float, to: Float) = FastOutSlowInEasing.transform(((a.value - from) / (to - from)).coerceIn(0f, 1f))
    fun rect(size: Size) = lerp(from?.translate(-at) ?: Rect(0f, size.height, size.width, size.height * 2), Rect(Offset.Zero, size), part(0f, 1f))
    // nothing goes through to the page below
    Box(Modifier.fillMaxSize().onGloballyPositioned { at = it.positionInRoot() }.pointerInput(Unit) { }.drawWithContent {
        // the page below is still there for a moment after this one has arrived
        if (a.value >= 1f) { drawRect(black); return@drawWithContent drawContent() }
        drawRect(black, alpha = .7f * part(0f, .8f))
        path.rewind(); path.addRoundRect(RoundRect(rect(size), CornerRadius(lerp(15.dp, 30.dp, part(0f, .5f)).toPx() * (1 - part(.75f, 1f)))))
        clipPath(path) { drawRect(lerp(color, page, part(0f, .3f))); this@drawWithContent.drawContent() }
    }) { Box(Modifier.fillMaxSize().graphicsLayer { if (a.value < 1f) { val r = rect(size); val k = r.width / size.width; transformOrigin = TransformOrigin(0f, 0f); scaleX = k; scaleY = k; translationX = r.left; translationY = r.top; alpha = part(.22f, .75f) } }) { content() } }
}
private const val ARRIVE = 440
/** The page below it is back. */
@Composable fun Returning(on: Boolean, content: @Composable () -> Unit) {
    val move = LocalMotion.current && on; val a = remember { Animatable(if (move) 0f else 1f) }; LaunchedEffect(Unit) { a.animateTo(1f, tween(260, easing = LinearOutSlowInEasing)) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = a.value; val s = .92f + .08f * a.value; scaleX = s; scaleY = s }) { content() }
}
/** Folds out and in below what was tapped. */
@Composable fun Unfold(open: Boolean, content: @Composable () -> Unit) {
    if (!LocalMotion.current) { if (open) content() } else AnimatedVisibility(open, enter = expandVertically(tween(FOLD), Alignment.Top) + fadeIn(tween(FOLD)), exit = shrinkVertically(tween(FOLD), Alignment.Top) + fadeOut(tween(FOLD / 2))) { content() }
}
const val FOLD = 220
/** Something that has folded out is scrolled to, once it has its full height. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun Modifier.showsAll(open: Boolean): Modifier { val into = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }; val moves = LocalMotion.current
    LaunchedEffect(open) { if (open) { if (moves) kotlinx.coroutines.delay(FOLD + 30L); into.bringIntoView() } }
    return bringIntoViewRequester(into)
}
/** Comes and goes on the spot. */
@Composable fun Popping(shown: Boolean, content: @Composable () -> Unit) {
    if (!LocalMotion.current) { if (shown) content() } else AnimatedVisibility(shown, enter = fadeIn(tween(FOLD)) + scaleIn(tween(FOLD), .85f), exit = fadeOut(tween(160)) + scaleOut(tween(160), .92f)) { content() }
}
/** Like a bell, once a second: as long as the beep that goes with it. */
@Composable fun Shaking(content: @Composable () -> Unit) {
    val turn = if (!LocalMotion.current) null else rememberInfiniteTransition().animateFloat(0f, 0f, infiniteRepeatable(keyframes { durationMillis = 1000; listOf(80, 240, 400).forEach { 15f at it; -15f at it + 80 }; 0f at 600 }))
    Box(Modifier.graphicsLayer { rotationZ = turn?.value ?: 0f; transformOrigin = TransformOrigin(.5f, .15f) }) { content() }
}
/** The arrow of something that folds out. */
@Composable fun turned(open: Boolean): Float { val a by animateFloatAsState(if (open) 180f else 0f, if (LocalMotion.current) tween(FOLD) else snap()); return a }
/** The bar with the three tabs. */
@Composable fun Rising(shown: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    if (!LocalMotion.current) { if (shown) Box(modifier) { content() } } else AnimatedVisibility(shown, modifier, slideInVertically(tween(TIME)) { it }, slideOutVertically(tween(200)) { it }) { content() }
}
/** The strip above it: [what] says which one, null is none. */
@Composable fun <X : Any> Strip(what: X?, modifier: Modifier, content: @Composable (X) -> Unit) {
    if (!LocalMotion.current) { if (what != null) Box(modifier) { content(what) } }
    else AnimatedContent(what, modifier, { when { initialState == null -> ContentTransform(slideInVertically(tween(260)) { it } + fadeIn(tween(200)), ExitTransition.None, sizeTransform = null)
        targetState == null -> ContentTransform(EnterTransition.None, slideOutVertically(tween(200)) { it } + fadeOut(tween(160)), sizeTransform = null)
        else -> ContentTransform(fadeIn(tween(140)), fadeOut(tween(140)), sizeTransform = null) } }, Alignment.BottomCenter) { if (it != null) content(it) }
}

/** The card of a coffee. [same]: the other page's card says the same in the same places. If not, what's only on this one waits until there's room for it. [other]: the other page's colour. */
@Composable fun CoffeeCard(id: Long, color: Color, corner: Dp, same: Boolean, modifier: Modifier = Modifier, other: Color = color, content: @Composable ColumnScope.() -> Unit) = Sheet("coffee $id", color, corner, modifier, other, corner, same, 190, content = content)
/** A row that a page grows out of. [ground]: what it lies on. Nothing of it shows until then. */
@Composable fun OpensOut(key: String, ground: Color, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Sheet(key, ground, 0.dp, modifier, C.black, wait = 110, plain = true, content = content)
/** The page that grows out of a row, which lies on [ground] and has round corners if it's a [corner] of its own. */
@Composable private fun Opened(key: String, ground: Color, corner: Dp = 0.dp, content: @Composable () -> Unit) = Sheet(key, C.black, 0.dp, Modifier.fillMaxSize(), ground, corner, plain = true, leave = 150) { Box(Modifier.fillMaxSize()) { content() } }
/**
 * Something that's on two pages in different sizes, and moves from one to the other. Its colour never fades on the way, only what's written on it.
 * [same]: it says the same in the same places on both, so nothing fades at all. [other], [otherCorner]: what it looks like on the other page.
 * [plain]: it has the colour of what's around it, on the way as well. No gray, no outline, that was a flash.
 */
@Composable fun Sheet(key: String, color: Color, corner: Dp, modifier: Modifier = Modifier, other: Color = color, otherCorner: Dp = corner, same: Boolean = false, wait: Int = 50, leave: Int = 90, plain: Boolean = false, content: @Composable ColumnScope.() -> Unit) = Box(modifier) {
    val m = LocalMorph.current; val shape = RoundedCornerShape(corner)
    if (m == null) { Box(Modifier.matchParentSize().background(color, shape)); Column(Modifier.fillMaxSize().clip(shape), content = content) }
    else with(m.shared) {
        val sheet = rememberSharedContentState("sheet $key"); val t = m.visible.transition
        val c by t.animateColor({ tween(TIME) }, "colour") { if (it == EnterExitState.Visible) color else other }
        val r by t.animateDp({ tween(TIME) }, "corner") { if (it == EnterExitState.Visible) corner else otherCorner }
        Box(Modifier.matchParentSize().sharedElement(sheet, m.visible, MOVE).drawBehind {
            // nothing of a row that isn't on the way: it has the colour it lies on, and the line of the timeline goes through behind it
            if (!sheet.isMatchFound) { if (!plain) drawRoundRect(color, cornerRadius = CornerRadius(corner.toPx())); return@drawBehind }
            drawRoundRect(c, cornerRadius = CornerRadius(r.toPx()))
        })
        val text = rememberSharedContentState("text $key")
        Column(Modifier.fillMaxSize().sharedBounds(text, m.visible,
            if (same) EnterTransition.None else fadeIn(tween(if (wait > 50) 120 else 170, wait)), if (same) fadeOut(snap()) else fadeOut(tween(leave)), MOVE,
            SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopStart), clipInOverlayDuringTransition = OverlayClip(shape), zIndexInOverlay = 1f).clip(shape)
            // what's the same on both is only drawn by the page that comes: twice, anything see-through in it would flash
            .drawWithContent { if (!same || !text.isMatchFound || t.targetState == EnterExitState.Visible) drawContent() }, content = content)
    }
}
/** A part of it that's on both pages in different sizes, like the bar with the frozen bags: it goes its own way. [stretch]: a background, otherwise it's scaled. */
@Composable fun Modifier.flies(key: String, stretch: Boolean = false): Modifier { val m = LocalMorph.current ?: return this
    return with(m.shared) { val s = rememberSharedContentState(key); if (stretch) sharedElement(s, m.visible, MOVE, zIndexInOverlay = 2f)
        else sharedBounds(s, m.visible, EnterTransition.None, fadeOut(snap()), MOVE, SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillBounds, Alignment.Center), zIndexInOverlay = 3f) }
}
/** Something in the same place on both pages that doesn't say it the same way: one turns into the other on the way. */
@Composable fun Modifier.turnsInto(key: String): Modifier { val m = LocalMorph.current ?: return this
    return with(m.shared) { sharedBounds(rememberSharedContentState(key), m.visible, fadeIn(tween(170, 50)), fadeOut(tween(90)), MOVE, SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.None, Alignment.CenterStart), zIndexInOverlay = 3f) }
}
/** How a text goes from one page to the other. [Same]: it's the same on both. [Wide], [Narrow]: its lines break elsewhere on the narrow one. */
enum class Goes { Same, Wide, Narrow }
/**
 * A text that's on both pages in different sizes. At every moment both have letters of the same size and start at the same place, so what's in the same line on both stays readable all the way.
 * The lines change at the narrow end, where the narrow one still has room above what's below it. Its colour must be opaque, for one frame it's there twice.
 */
@Composable fun Words(s: String, key: String, style: TextStyle, how: Goes, modifier: Modifier = Modifier) {
    val m = LocalMorph.current ?: return BasicText(s, modifier, style)
    val a by m.visible.transition.animateFloat({ val comes = targetState == EnterExitState.Visible; when (how) { Goes.Same -> snap(); Goes.Wide -> if (comes) tween(40, 35) else tween(40, TIME - 135); Goes.Narrow -> if (comes) tween(40, TIME - 145) else tween(40, 45) } }, "words") { if (it == EnterExitState.Visible) 1f else 0f }
    val state = with(m.shared) { rememberSharedContentState("words $key") }
    val flies = with(m.shared) { Modifier.sharedBounds(state, m.visible, EnterTransition.None, ExitTransition.None, MOVE, SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopStart), zIndexInOverlay = 3f) }
    // the same on both: the page that comes has it from the first frame on
    // it says it's as wide as four letters are high, whatever it says: that makes the scale the one of the letters. It fades inside of that, or it would be cut off there
    BasicText(s, modifier.then(flies).layout { t, c -> val p = t.measure(c); layout((style.fontSize * 4).roundToPx(), p.height) { p.place(0, 0) } }.graphicsLayer { alpha = if (!state.isMatchFound) 1f else if (how != Goes.Same) a else if (m.visible.transition.targetState == EnterExitState.Visible) 1f else 0f }, style)
}
