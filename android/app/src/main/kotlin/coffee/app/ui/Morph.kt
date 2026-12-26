package coffee.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.*

// How pages change. One switch in the settings turns all of it off. The numbers and dials of a brew have nothing to do with this.

val LocalMotion = staticCompositionLocalOf { true }
private class Morph(val shared: SharedTransitionScope, val visible: AnimatedVisibilityScope)
private val LocalMorph = compositionLocalOf<Morph?> { null }
private const val TIME = 320
private val MOVE = BoundsTransform { _, _ -> tween(TIME, easing = FastOutSlowInEasing) }

private fun Page.hasCards() = this is Page.Coffees || this is Page.Archive
private val ORDER = listOf(Page.Coffees, Page.Brews, Page.Settings)
/** Between a coffee's page and the ones with its card, the card moves and the rest fades. Tabs fade. Others come in from the side, and leave to it on the way back. */
private fun change(moves: Boolean, from: Pair<Int, Page>, to: Pair<Int, Page>, way: Int): ContentTransform {
    val (d0, a) = from; val (d1, b) = to; val fade = fadeIn(tween(190, 60)); val gone = fadeOut(tween(100))
    return if (!moves || a is Page.One && b is Page.One && a.id == b.id) ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
    else if (a is Page.One && b.hasCards() || b is Page.One && a.hasCards() || a in ORDER && b in ORDER) ContentTransform(fade, gone, sizeTransform = null)
    else { val w = if (d1 >= d0) way else -way; val t = tween<IntOffset>(260, easing = FastOutSlowInEasing); ContentTransform(fade + slideInHorizontally(t) { w }, gone + slideOutHorizontally(t) { -w }, sizeTransform = null) }
}
/** Shows [page]. For a moment the one before it is still there, so it's not for pages that hold on to the scale, the camera or tags. */
@Composable fun Turning(depth: Int, page: Page, content: @Composable (Int, Page) -> Unit) = SharedTransitionLayout(Modifier.fillMaxSize()) {
    val moves = LocalMotion.current; val way = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.roundToPx() }
    AnimatedContent(depth to page, Modifier.fillMaxSize(), { change(moves, initialState, targetState, way) }, contentKey = { it.toString() }) { (d, p) -> CompositionLocalProvider(LocalMorph provides if (moves) Morph(this@SharedTransitionLayout, this) else null) {
        // without animations the page before is still there for a single frame, but never seen
        val seen = moves || d == depth && p == page; Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (seen) 1f else 0f }) { content(d, p) }
    } }
}
/** Comes in alone, after the page before it has gone: from below, or if not [rise] just fading. */
@Composable fun Arriving(on: Boolean, rise: Boolean, content: @Composable () -> Unit) {
    val move = LocalMotion.current && on; val a = remember { Animatable(if (move) 0f else 1f) }; LaunchedEffect(Unit) { a.animateTo(1f, tween(260, easing = LinearOutSlowInEasing)) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = a.value; translationY = if (rise) (1 - a.value) * 56.dp.toPx() else 0f }) { content() }
}
/** Folds out and in below what was tapped. */
@Composable fun Unfold(open: Boolean, content: @Composable () -> Unit) {
    if (!LocalMotion.current) { if (open) content() } else AnimatedVisibility(open, enter = expandVertically(tween(FOLD), Alignment.Top) + fadeIn(tween(FOLD)), exit = shrinkVertically(tween(FOLD), Alignment.Top) + fadeOut(tween(FOLD / 2))) { content() }
}
const val FOLD = 220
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

/**
 * The card of a coffee. Its colour never fades on the way, only what's written on it.
 * [same]: the other page's card says the same in the same places, so nothing fades at all. [other]: the other page's colour.
 */
@Composable fun CoffeeCard(id: Long, color: Color, shape: RoundedCornerShape, same: Boolean, modifier: Modifier = Modifier, other: Color = color, content: @Composable ColumnScope.() -> Unit) = Box(modifier) {
    val m = LocalMorph.current
    if (m == null) { Box(Modifier.matchParentSize().background(color, shape)); Column(Modifier.fillMaxSize().clip(shape), content = content) }
    else with(m.shared) {
        val c by m.visible.transition.animateColor({ tween(TIME) }, "card") { if (it == EnterExitState.Visible) color else other }
        Box(Modifier.matchParentSize().sharedElement(rememberSharedContentState("card $id"), m.visible, MOVE).background(c, shape))
        Column(Modifier.fillMaxSize().sharedBounds(rememberSharedContentState("text $id"), m.visible,
            if (same) EnterTransition.None else fadeIn(tween(170, 50)), fadeOut(tween(if (same) 50 else 90)), MOVE,
            SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopStart), clipInOverlayDuringTransition = OverlayClip(shape), zIndexInOverlay = 1f).clip(shape), content = content)
    }
}
