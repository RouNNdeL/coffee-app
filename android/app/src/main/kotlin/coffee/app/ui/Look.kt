package coffee.app.ui

import androidx.annotation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import coffee.app.R
import coffee.app.ui.mug.*
import coffee.core.*

// How the app looks. A look is a Palette, its letters, its corners and its Pictures, and the pages only ever ask for those.
// A new one: one more Palette and one more entry in Look. What it draws itself it overrides from Pictures, the rest stays as in the plain look.

private val WHEEL = mapOf(TasteGroup.Floral to Color(0xFFD9589A), TasteGroup.Berry to Color(0xFFD93A55), TasteGroup.DriedFruit to Color(0xFF8E57AB), TasteGroup.OtherFruit to Color(0xFFEC7A2F), TasteGroup.Citrus to Color(0xFFB5B12A), TasteGroup.Sour to Color(0xFF7376D6),
    TasteGroup.Green to Color(0xFF4FA67F), TasteGroup.Other to Color(0xFF4A9BB3), TasteGroup.Roasted to Color(0xFF8A6E60), TasteGroup.Spices to Color(0xFFC95B3A), TasteGroup.Nutty to Color(0xFFA8714B), TasteGroup.Sweet to Color(0xFFDFA03A))

/** The dial's own colours. */
@Immutable class DialColors(val face: Color, val rim: Color, /** What's still to come. */ val rest: Color, val major: Color, val minor: Color, val number: Color, /** The pointer, and the number under it. */ val now: Color, val tones: Map<Tone, Color>, /** What a colour fades into that isn't reached yet. */ val fade: Color = face, /** Inside the rings, where the number is. */ val core: Color = face)

/** The colours of one look. The ones without a default are what makes it, the others follow from them unless it says otherwise. */
@Immutable data class Palette(
    /** Behind everything. */ val black: Color, val ink: Color, /** On [button]. */ val dark: Color, /** The quieter words there. */ val darkSoft: Color,
    val mut: Color, val soft: Color, val faint: Color, val off: Color, val tile: Color, val line: Color, val chosen: Color, val press: Color,
    val bag: Color, val ice: Color, val iceBag: Color, val iceLid: Color,
    val brew: Color, val bad: Color, val rate: Color, val warn: Color, val gone: Color, val goneTile: Color, val good: Color,
    val dial: DialColors, /** The five steps of a brew. */ val steps: List<Color>, /** The three of a split. */ val split: List<Color>, val leaf: Color, val tea: Color,
    /** A coffee's card. Null: no taste is known. */ val tastes: Map<TasteGroup?, Color>, /** What's written on it, if that's another colour than on the page. */ val inks: Map<TasteGroup?, Color> = emptyMap(), /** On the flavor wheel, brighter than the cards. */ val wheel: Map<TasteGroup, Color> = WHEEL,
    /** The main button, and what's picked. */ val button: Color = ink,
    val dim: Color = mut, val ghost: Color = line, val card: Color = tile, val raised: Color = tile, /** Quiet words on a tile. */ val label: Color = mut, val arrow: Color = mut, /** On the brew's screens. */ val quiet: Color = mut,
    /** A box inside a tile, a button in it, and the lines there. */ val inner: Color = press, val key: Color = press, val hair: Color = line, val seam: Color = line,
    val edge: Color = line, val rim: Color = line, /** Held by a finger. */ val held: Color = chosen, val half: Color = chosen,
    /** The strip at the bottom. */ val strip: Color = tile, val stripKey: Color = press, val stripText: Color = mut, val tabOff: Color = mut,
    val popup: Color = tile, val dimmer: Color = ink.copy(alpha = .5f), val popupText: Color = soft,
    /** What a page of its own has while it grows. */ val page: Color = black, val camera: Color = tile, /** Around what the camera sees. */ val overCamera: Color = Color(0xFFF4F3F1),
    val ready: Color = ice, /** On something frozen. */ val coldInk: Color = ink, val iceNumber: Color = coldInk, val coldChip: Color = iceBag, val coldBar: Color, val openBar: Color, val openChip: Color, val coldChipInk: Color = ink,
    val archived: Color = tile, val husk: Color = mut,
    /** An empty part of a bag, and its top. */ val pouch: Color = press, val pouchTop: Color = line, val bagBack: Color = pouch, val bagTop: Color = pouchTop,
    val frozen: Color = iceBag, val frozenEdge: Color = iceLid,
) {
    /** A light page needs dark signs in the phone's status bar. */
    val light get() = black.luminance() > .5f
    private val cards by lazy { inks.mapValues { (_, i) -> copy(ink = i, dim = i, mut = i, soft = i, faint = i, coldInk = i, inks = emptyMap()) } }
    /** The colours on a coffee's card. */
    fun on(card: TasteGroup?) = cards[card] ?: this
}

/** The letters of a look: regular, medium and bold, and the ones for numbers, whose digits are all equally wide. [tight]: how much of the usual closing up the numbers get. */
@Immutable class Type(@param:FontRes private val regular: Int, @param:FontRes val medium: Int, @param:FontRes val bold: Int, @param:FontRes private val digitsRegular: Int, @param:FontRes val digitsMedium: Int, @param:FontRes val digitsBold: Int, val tight: Double = 1.0) {
    val letters = FontFamily(Font(regular), Font(medium, FontWeight.Medium), Font(bold, FontWeight.SemiBold))
    val digits = FontFamily(Font(digitsRegular), Font(digitsMedium, FontWeight.Medium), Font(digitsBold, FontWeight.SemiBold))
}

/** Colours, taken over from docs/mockups/coffee-screens.html. */
private val PLAIN = Palette(
    black = Color.Black, ink = Color(0xFFF4F3F1), dark = Color(0xFF111111), darkSoft = Color(0xFF55535A),
    mut = Color(0xFFAAA8A6), soft = Color(0xFFC2BFC0), faint = Color(0xFF98969B), off = Color(0xFF77757B), dim = Color(0xFF908E92), ghost = Color(0xFF29292B),
    tile = Color(0xFF1F1F22), card = Color(0xFF1D1D20), raised = Color(0xFF29292C), press = Color(0xFF373739), line = Color(0xFF38383B), chosen = Color(0xFF4A494F), held = Color(0xFF38383D), half = Color(0xFF55555E),
    bag = Color(0xFF8A5733), ice = Color(0xFFA9CDF0), iceBag = Color(0xFF2F5276), iceLid = Color(0xFF6F9CC8), coldInk = Color(0xFFDCEBFB), iceNumber = Color(0xFFE8F2FC),
    brew = Color(0xFFCF6A34), bad = Color(0xFF8F8D92), rate = Color(0xFFE0B03A), warn = Color(0xFFE3B341), gone = Color(0xFFFF9C90), goneTile = Color(0xFF2B1715), good = Color(0xFF6FBF73),
    label = Color(0xFFA3A1A5), arrow = Color(0xFFA3A19E), quiet = Color(0xFFB4B2AF), ready = Color(0xFF79B8FF),
    inner = Color(0xFF2A2A2E), key = Color(0xFF3D3D43), hair = Color(0xFF3A3A40), seam = Color(0xFF2F2F34), edge = Color(0xFF55535A), rim = Color(0xFF6C6B73),
    strip = Color(0xFF323238), stripKey = Color(0xFF4A4A51), stripText = Color(0xFFB5B2B5), tabOff = Color(0xFF8B898D),
    popup = Color(0xFF232327), dimmer = Color(0xAA000000), popupText = Color(0xFFD8D5D6), page = Color(0xFF151516), camera = Color(0xFF161617),
    archived = Color(0xFF18181A), husk = Color(0xFF6D6B71), coldBar = Color(0x47000000), openBar = Color(0x24000000), openChip = Color(0x33FFFFFF), coldChip = Color(0xFF2F5F8E),
    pouch = Color(0xFF232326), pouchTop = Color(0xFF3A3A3E), bagBack = Color(0xFF39393F), bagTop = Color(0xFF4B4B52), frozen = Color(0xFF335A80), frozenEdge = Color(0xFF8FB6DC),
    steps = listOf(Color(0xFFC4875A), Color(0xFF4F86F0), Color(0xFFE0B03A), Color(0xFFA8714B), Color(0xFFD9743D)), split = listOf(Color(0xFFC9C6C3), Color(0xFFC4875A), Color(0xFF8FC1F0)), leaf = Color(0xFF8FB661), tea = Color(0xFFC9853A),
    dial = DialColors(Color(0xFF151516), Color(0xFF38383B), Color(0xFF3D3D41), Color(0xFFC9C7C4), Color(0xFF6B696D), Color(0xFFA3A19E), Color.White, mapOf(
        Tone.Cup to Color(0xFF6B696D), Tone.Beans to Color(0xFFB8794A), Tone.Grounds to Color(0xFF7D4E30), Tone.Concentrate to Color(0xFF2457C5), Tone.Water to Color(0xFF79B8FF),
        Tone.Coffee to Color(0xFFCF6A34), Tone.Time to Color(0xFFF4F3F1), Tone.Over to Color(0xFFE5484D), Tone.Leaf to Color(0xFF8FB661), Tone.Tea to Color(0xFFC9853A)), fade = Color(0xFF151515)),
    tastes = mapOf(TasteGroup.Floral to Color(0xFFA33A6E), TasteGroup.Berry to Color(0xFF9C1F36), TasteGroup.DriedFruit to Color(0xFF5B2E6E), TasteGroup.OtherFruit to Color(0xFFB3500F), TasteGroup.Citrus to Color(0xFF6C6A10), TasteGroup.Sour to Color(0xFF44468C),
        TasteGroup.Green to Color(0xFF2C6A50), TasteGroup.Roasted to Color(0xFF3E302A), TasteGroup.Spices to Color(0xFF8A3A22), TasteGroup.Nutty to Color(0xFF6B4027), TasteGroup.Sweet to Color(0xFF8F5A14), TasteGroup.Other to Color(0xFF2B6173), null to Color(0xFF4A4A50)),
)

/** The looks to choose from. */
enum class Look(val title: String, val colors: Palette, val type: Type, /** How round a corner is that's [Int] in the plain look. */ val round: (Int) -> Int = { it }, private val drawn: () -> Pictures = { PlainPictures }, /** What the phone shows while the app starts. 0: the usual. */ @param:StyleRes val start: Int = 0) {
    Plain("Plain", PLAIN, Type(R.font.geist_regular, R.font.geist_medium, R.font.geist_semibold, R.font.mono_regular, R.font.mono_medium, R.font.mono_semibold)),
    Mug("Pink mug", MUG, FREDOKA, { it * 13 / 10 }, { MugPictures }, R.style.App_Mug);

    /** Only made when they are needed. */ val pictures by lazy(drawn)
    companion object { /** One that's gone, or none chosen: the plain one. */ fun of(name: String?) = entries.find { it.name == name } ?: Plain }
}

val LocalLook = staticCompositionLocalOf { Look.Plain }
/** The colours of the look that's on. Where nothing is composed, like while drawing, they're read before. */
val C: Palette @Composable @ReadOnlyComposable get() = LocalCard.current ?: LocalLook.current.colors
/** Inside a coffee's card: the colours there. */
private val LocalCard = compositionLocalOf<Palette?> { null }
/** What's on the card of a coffee that tastes of [taste]. */
@Composable fun OnCard(taste: TasteGroup?, content: @Composable () -> Unit) { val look = LocalLook.current.colors; val card = look.on(taste); if (card === look) content() else CompositionLocalProvider(LocalCard provides card, content = content) }
val Letters: FontFamily @Composable @ReadOnlyComposable get() = LocalLook.current.type.letters
/** For numbers: they stay where they are while they change. */
val Digits: FontFamily @Composable @ReadOnlyComposable get() = LocalLook.current.type.digits
val pictures: Pictures @Composable @ReadOnlyComposable get() = LocalLook.current.pictures
@Composable @ReadOnlyComposable fun round(n: Int) = LocalLook.current.round(n).dp
@Composable @ReadOnlyComposable fun corner(n: Int) = RoundedCornerShape(round(n))
