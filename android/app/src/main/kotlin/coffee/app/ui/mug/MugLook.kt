package coffee.app.ui.mug

import androidx.compose.ui.graphics.Color
import coffee.app.R
import coffee.app.ui.*
import coffee.core.*

// The pink look with the glass mug, taken over from docs/mockups/cute-app.

internal val INK = Color(0xFF4A1730); internal val COFFEE = Color(0xFF8A4B2A); internal val BEAN = Color(0xFFA8623A); internal val CONCENTRATE = Color(0xFF2C5FD0)
private val PINK = Color(0xFFFFD6E4); private val BERRY = Color(0xFFD42A66); private val QUIET = Color(0xFF8A4A66); private val BLUE = Color(0xFF2262A0); private val WHITE = Color.White
/** Every card and what's written on it. */
private val CARDS = mapOf<TasteGroup?, Pair<Color, Color>>(
    TasteGroup.Nutty to (Color(0xFFEFC39A) to Color(0xFF4B2308)), TasteGroup.Floral to (Color(0xFFFFB3DA) to Color(0xFF560B3A)), TasteGroup.Green to (Color(0xFFB9E6C2) to Color(0xFF0E3B1E)),
    TasteGroup.Sweet to (Color(0xFFFFD08A) to Color(0xFF4A2600)), TasteGroup.Citrus to (Color(0xFFDDF0A4) to Color(0xFF33400A)), TasteGroup.DriedFruit to (Color(0xFFCDB2FF) to Color(0xFF331560)),
    TasteGroup.Berry to (Color(0xFFFF9CB0) to Color(0xFF560B22)), TasteGroup.OtherFruit to (Color(0xFFFFC49A) to Color(0xFF4A1C00)),
    TasteGroup.Sour to (Color(0xFFC3C8FF) to Color(0xFF1E2160)), TasteGroup.Roasted to (Color(0xFFDBBBAA) to Color(0xFF3F1D10)), TasteGroup.Spices to (Color(0xFFFFB29B) to Color(0xFF551B0A)),
    TasteGroup.Other to (Color(0xFFAEE3EA) to Color(0xFF0B3A44)), null to (Color(0xFFFFE7A3) to INK))
internal val MUG = Palette(
    black = PINK, ink = INK, dark = WHITE, darkSoft = PINK, button = BERRY, mut = QUIET, soft = Color(0xFF7A3B57), faint = QUIET, off = Color(0xFF9A6079), dim = Color(0xFFA8748B), ghost = Color(0xFFF1A9C2),
    tile = WHITE, line = Color(0xFFF2A3BF), chosen = Color(0xFFFFC2D4), press = Color(0xFFFFBBD0), held = Color(0xFFFFE0EA), inner = Color(0xFFFFEAF1), key = Color(0xFFFFBCD1), hair = Color(0xFFF8C9D9), seam = Color(0xFFFFE6EE), edge = Color(0xFFDD8AA7),
    stripKey = Color(0xFFFFE0EA), dimmer = Color(0x804A1730), camera = Color(0xFFC98FA6), popupText = QUIET,
    bag = Color(0xFFF2B78A), rim = Color(0xFFB5713F), pouch = Color(0xFFFFE9D6), pouchTop = Color(0xFFB5713F),
    ice = BLUE, iceBag = Color(0xFFA9D3FF), iceLid = Color(0xFF4A8FD8), coldInk = BLUE, iceNumber = Color(0xFF0B2A4A), coldChip = Color(0xFF2F76B5), coldChipInk = WHITE, coldBar = Color(0x33000000), openBar = Color(0x1C000000), openChip = Color(0x4DFFFFFF),
    brew = BERRY, bad = Color(0xFFB58A9C), rate = Color(0xFFBA1C54), warn = Color(0xFFA31243), gone = Color(0xFFA31243), goneTile = Color(0xFFFFC2D4), good = Color(0xFF1F8A4C), husk = Color(0xFFB07C92),
    steps = listOf(BEAN, CONCENTRATE, Color(0xFFBA1C54), COFFEE, BERRY), split = listOf(QUIET, BEAN, BLUE), leaf = Color(0xFF3E8E41), tea = Color(0xFFB86A00),
    dial = DialColors(WHITE, Color(0xFFF2A3BF), Color(0xFFF9DCE6), INK, Color(0xFFBF9AAB), INK, INK, mapOf(Tone.Cup to Color(0xFFD9B3C2), Tone.Beans to BEAN, Tone.Grounds to COFFEE, Tone.Concentrate to CONCENTRATE, Tone.Water to Color(0xFF5BB0FF),
        Tone.Coffee to COFFEE, Tone.Time to BERRY, Tone.Over to Color(0xFFF2545B), Tone.Leaf to Color(0xFF7CC36A), Tone.Tea to Color(0xFFE08A1E)), core = PINK),
    tastes = CARDS.mapValues { it.value.first }, inks = CARDS.mapValues { it.value.second },
)
internal val FREDOKA = Type(R.font.round_regular, R.font.round_medium, R.font.round_semibold, R.font.digits_regular, R.font.digits_medium, R.font.digits_semibold, tight = 0.0)
