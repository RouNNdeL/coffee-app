package coffee.app.ui.mug

import androidx.compose.ui.graphics.Color
import coffee.core.*
import coffee.core.TastePicture.*

// Everyone with a face: the mug, the tastes and the helpers of a brew.

enum class Mood { Happy, Joy, Wow, Meh, Sad, Sleep }
val Rating.mood get() = when (this) { Rating.Great -> Mood.Joy; Rating.OK -> Mood.Meh; Rating.Bad -> Mood.Sad }

private fun c(rgb: Int) = Color(0xFF000000 or rgb.toLong())
internal val INK = c(0x4A1730); private val W = Color.White; internal val COFFEE = c(0x8A4B2A)
private val PINK = c(0xFF9DC4)

private fun Pen.face(x: Float, y: Float, k: Float, m: Mood, ink: Color, cheek: Color = c(0xFF7D9C)) = put(x, y, k) {
    val shut = t > 0 && t % 4.3f > 4.15f
    fun e(d: String) = line(d, ink, 3.4f)
    fun eyes(y: Float = 0f, shine: Boolean = true) { if (shut) e("M-17 ${y}h8M9 ${y}h8") else { dot(-13f, y, 4.2f, ink); dot(13f, y, 4.2f, ink); if (shine) { dot(-11.6f, y - 1.5f, 1.4f, W); dot(14.4f, y - 1.5f, 1.4f, W) } } }
    fun cheeks() { oval(-21f, 9f, 5.5f, 3.6f, cheek); oval(21f, 9f, 5.5f, 3.6f, cheek) }
    when (m) {
        Mood.Happy -> { eyes(); cheeks(); e("M-5 7q5 6 10 0") }
        Mood.Joy -> { e("M-19 2q6-9 12 0M7 2q6-9 12 0"); cheeks(); fill("M-7 6h14q-1 10-7 10t-7-10z", ink); fill("M-4 13q4-3 8 0-2 3-4 3t-4-3z", c(0xFF6B81)) }
        Mood.Wow -> { eyes(); cheeks(); oval(0f, 10f, 3.6f, 4.6f, ink) }
        Mood.Meh -> { eyes(shine = false); e("M-5 10h10") }
        Mood.Sad -> { eyes(1f, false); e("M-5 13q5-6 10 0M-20-7l8-3M20-7l-8-3"); val f = t % 1.6f / 1.6f; put(0f, 12 * f) { fill("M-17 8q-5 7 0 9 5-2 0-9z", c(0x5BB8F5), 1 - f * f) } }
        Mood.Sleep -> { e("M-18 1q5 5 10 0M8 1q5 5 10 0"); cheeks(); e("M-3 8q3 3 6 0") }
    }
}
private fun Pen.steam(x: Float, y: Float, col: Color = W) = listOf(-22f, 0f, 22f).forEachIndexed { i, d ->
    val f = if (t == 0f) .4f else (t + i * .9f) % 2.6f / 2.6f; val a = if (f < .4f) f / .4f else (1 - f) / .6f
    put(x + d, y + 8 - 17 * f) { line("M0 0q-8-9 0-17t0-17", col, 5f, .95f * a) }
}
/** What's in the mug. */
class Fill(val color: Color, /** Things above the rim: tastes that jump out. */ val above: (Pen.() -> Unit)? = null)
private const val BODY = "M38 62h114v66a42 42 0 0 1-42 42H80a42 42 0 0 1-42-42z"
/** The glass mug, full up to [level] of 0 to 1. */
fun mug(level: Float, m: Mood, legs: Boolean = true, steam: Boolean = false, color: Color = COFFEE, /** Its edge and handle. */ glass: Color = W, above: (Pen.() -> Unit)? = null) = Sketch(200f, 212f) {
    if (steam) steam(95f, 52f); above?.invoke(this)
    line("M150 84h14a20 20 0 0 1 0 44h-16", glass, 13f); if (legs) line("M78 168v26q-1 8-10 7M112 168v26q1 8 10 7", INK, 6f)
    fill(BODY, W); if (level > 0f) inside(BODY) { put(0f, 104 * (1 - level.coerceIn(0f, 1f))) { fill("M20 62q19-9 38 0t38 0 38 0 38 0v120H20z", color) } }
    line(BODY, glass, 8f); face(95f, 112f, 1.15f, m, if (level > .45f) c(0x2A0E18) else c(0x3A1626))
    if (legs) put(42f, 128f, turn = 24 * swing(3.2f)) { line("M0 0q-20 2-24-14", INK, 6f) }
}
private fun Pen.bean(x: Float, y: Float, k: Float, turn: Float, col: Color, m: Mood) { put(x, y, k, turn) { oval(0f, 0f, 30f, 23f, col); line("M-27-7q13 9 27 0t27 1", Color(0x38000000), 4f) }; put(x, y) { face(0f, k * 3, k * .74f, m, c(0x2A0F05), c(0xFF8F6B)) } }
private val BEANS = listOf(62 to 150, 95 to 154, 126 to 148, 56 to 126, 88 to 128, 120 to 124, 70 to 104, 104 to 102, 134 to 102, 62 to 82, 96 to 80)
/** The mug with beans falling into it: at [full] = 1 all of them are in. */
fun mugOfBeans(full: Float) = Sketch(200f, 212f) {
    line("M150 84h14a20 20 0 0 1 0 44h-16", W, 13f); line("M78 168v26q-1 8-10 7M112 168v26q1 8 10 7", INK, 6f); fill(BODY, W)
    inside("M38 0h114v128a42 42 0 0 1-42 42H80a42 42 0 0 1-42-42z") { BEANS.forEachIndexed { n, (x, y) -> val f = (full * 12 - n).coerceIn(0f, 1f)
        if (f > 0) bean(x.toFloat(), y - 90 * (1 - f) * (1 - f), .56f, n * 47 % 60 - 30f, listOf(c(0xA8623A), COFFEE, c(0xC07A4A))[n % 3], listOf(Mood.Happy, Mood.Joy, Mood.Wow)[n % 3]) } }
    line(BODY, W, 8f)
}

// the tastes, all in a box of 100 by 100

private val LEAF = c(0x58B95C)
private fun Pen.stalk() = fill("M50 18q2-14 20-14 0 14-20 14z", LEAF)
/** A round fruit with a leaf. */
private fun round(col: Color, shine: Color, ink: Color, cheek: Color = c(0xFF6B4A)) = one { dot(50f, 54f, 38f, col); stalk(); dot(32f, 38f, 4f, shine); face(50f, 56f, .95f, it, ink, cheek) }
private fun flower(n: Int, leaf: Color, edge: Color, heart: Color, ink: Color, a: Float = 14.5f, b: Float = 22f) = one { m -> repeat(n) { i -> put(50f, 50f, turn = i * 360f / n) { oval(0f, -27f, a + 1.5f, b + 1.5f, edge); oval(0f, -27f, a, b, leaf) } }; dot(50f, 50f, 19f, heart); face(50f, 48f, .62f, m, ink, c(0xFF9A6B)) }
private fun bunch(a: Color, b: Color, c1: Color, ink: Color, cheek: Color) = one { m -> line("M50 24V8", c(0x8A6A3A), 5f); fill("M50 16q16-14 30-4-12 16-30 4z", LEAF)
    listOf(28 to 34, 50 to 30, 72 to 34).forEach { (x, y) -> dot(x.toFloat(), y.toFloat(), 14f, a) }; listOf(38 to 82, 62 to 82).forEach { (x, y) -> dot(x.toFloat(), y.toFloat(), 13f, c1) }; dot(28f, 60f, 15f, b); dot(72f, 60f, 15f, b); dot(50f, 60f, 24f, a); face(50f, 60f, .72f, m, ink, cheek) }
private fun one(f: Pen.(Mood) -> Unit) = f
private val ZEST = "M8 52q2-8 10-10Q30 18 52 20q24 0 34 24 8 2 8 9t-8 9Q76 84 50 84 28 84 18 62 9 60 8 52z"
private fun lemon(col: Color, ink: Color) = one { fill(ZEST, col); fill("M52 20q4-14 22-14-2 14-22 14z", LEAF); face(52f, 52f, .85f, it, ink, c(0xFF9A5C)) }

private val TASTES: Map<TastePicture, Pen.(Mood) -> Unit> = mapOf(
    Chocolate to one { put(50f, 50f, turn = -8f) { put(-50f, -50f) { fill("M18 10h64v80H18z", c(0x7A4526)); fill("M23 15h25v21H23zM52 15h25v21H52z", c(0x95593A)); fill("M14 44h72v48H14z", c(0xFF6FA0)); fill("M14 44l9 7 9-7 9 7 9-7 9 7 9-7 9 7 9-7v14H14z", c(0xFFD6E4)); face(50f, 72f, .8f, it, c(0x4A0B2A), c(0xFFC2D8)) } } },
    Hazelnut to one { fill("M50 94Q12 80 16 44h68q4 36-34 50z", c(0xC67B3B)); fill("M12 46q4-28 38-28t38 28q-12 8-19 0-9 8-19 0-10 8-19 0-9 8-19 0z", c(0x7FB04A)); face(50f, 64f, .8f, it, c(0x3A1B06), c(0xFFB38A)) },
    CinnamonRoll to one { dot(50f, 52f, 40f, c(0xD98E4A)); dot(50f, 52f, 34f, c(0xF0B878)); line("M50 24a28 28 0 1 1-28 28", c(0xB86A2C), 5f); fill("M20 38q8-20 30-20t30 20q-2 10-9 4-6 12-13 2-8 12-16 0-6 10-12 0-6 4-10-6z", c(0xFFF6E6)); face(50f, 58f, .85f, it, c(0x4A2408), c(0xFF9A7A)) },
    Tea to one { fill("M16 40h60v22a26 26 0 0 1-26 26h-8a26 26 0 0 1-26-26z", W); line("M16 40h60v22a26 26 0 0 1-26 26h-8a26 26 0 0 1-26-26z", c(0xE9A9BF), 3f); line("M76 48h6a9 9 0 0 1 0 18h-8", c(0xE9A9BF), 6f); oval(46f, 40f, 30f, 7f, c(0xB5602A)); line("M58 38q12-4 14-22", c(0xB08A7A), 2.5f); fill("M64 4h16v14H64z", c(0x6FBF73)); face(46f, 62f, .78f, it, INK, c(0xFF9DB8)) },
    Leaf to one { fill("M10 88Q4 30 48 18 78 10 92 8q2 70-46 78-20 2-30-4z", c(0x7CC36A)); line("M16 84Q40 60 74 28", c(0x4F9A45), 3f); face(54f, 52f, .85f, it, c(0x123D10), c(0xFF9DB0)) },
    Lavender to one { m -> line("M50 96V40", c(0x5E9E57), 5f); fill("M50 90q-22-2-26-20 22 0 26 20zM50 90q22-2 26-20-22 0-26 20z", c(0x6FB565)); listOf(50 to 12, 38 to 24, 62 to 24, 32 to 40, 68 to 40, 34 to 58, 66 to 58).forEach { (x, y) -> dot(x.toFloat(), y.toFloat(), 11f, c(0xA98BE8)) }; dot(50f, 46f, 21f, c(0x8E6BDB)); face(50f, 45f, .66f, m, c(0x20104A), PINK) },
    Rose to flower(5, c(0xFF7FA8), c(0xE0527F), c(0xFFC2D6), c(0x5A0A28), 18f, 21f), Jasmine to flower(5, c(0xFFF6FB), c(0xF3C6DD), c(0xFFD23E), c(0x5A3500)), Vanilla to flower(5, c(0xFFF3C9), c(0xEBCB7A), c(0xFFE08A), c(0x5A3A00), 13f, 23f),
    Honey to one { fill("M22 34h56q10 10 10 28 0 28-14 30H26Q12 90 12 62q0-18 10-28z", c(0xF6A81C)); fill("M22 34h56q6 6 8 14-8 10-14 2-6 12-13 2-7 12-14 0-8 10-14 0-5 6-17-4 2-8 8-14z", c(0xFFD35C)); box(18f, 16f, 64f, 18f, 7f, c(0xFF7FA8)); face(50f, 66f, .85f, it, c(0x4A2600), c(0xFF7D5C)) },
    Caramel to one { fill("M22 50 4 32v36zM78 50l18-18v36z", c(0xFFD089)); box(18f, 24f, 64f, 52f, 14f, c(0xD9822B)); line("M30 32q20-8 40 0", c(0xF3B066), 4f); face(50f, 52f, .95f, it, c(0x3D1A00), c(0xFFB08A)) },
    BrownSugar to one { fill("M12 34 50 16l38 18-38 18z", c(0xE2A868)); fill("M12 34v36l38 20V52z", c(0xC9833F)); fill("M88 34v36L50 90V52z", c(0xB06C2D)); face(50f, 62f, .78f, it, c(0x3A1B06), c(0xFFB38A)) },
    Grapefruit to one { fill("M6 34a44 44 0 0 0 88 0z", c(0xFF9A3C)); fill("M13 34a37 37 0 0 0 74 0z", c(0xFFF0DC)); fill("M18 36h28L30 60q-10-9-12-24zM54 36h28q-2 15-12 24zM35 63l15-22 15 22q-14 8-30 0z", c(0xFF5C6E)); face(50f, 47f, .72f, it, c(0x4A0B1D), c(0xFFC2C9)) },
    Lime to lemon(c(0x9BD63C), c(0x1D3D00)), Lemon to lemon(c(0xFFDD33), c(0x4A3A00)), Orange to round(c(0xFF9430), c(0xFFC07D), c(0x4A1D00)),
    Blackcurrant to one { line("M50 30q4-18 20-20", c(0x3E8E41), 6f); fill("M50 26q-22-16-34 2 20 12 34-2z", LEAF); dot(32f, 46f, 22f, c(0x4B2A8C)); dot(70f, 46f, 22f, c(0x5A35A5)); dot(51f, 72f, 25f, c(0x6B43BF)); dot(24f, 38f, 4f, c(0x8F6BE0)); dot(64f, 37f, 4f, c(0x8F6BE0)); face(51f, 70f, .72f, it, c(0x160A33), c(0xFF8FC0)) },
    Blueberry to one { dot(50f, 54f, 37f, c(0x4F6FD9)); fill("M50 28l-14-8 4 12-10 6 14 2 6 10 6-10 14-2-10-6 4-12z", c(0x2F48A8)); face(50f, 62f, .9f, it, c(0x0B1540), PINK) },
    Raspberry to one { m -> listOf(32 to 36, 50 to 32, 68 to 36, 24 to 52, 76 to 52, 32 to 68, 68 to 68, 42 to 82, 58 to 82).forEachIndexed { i, (x, y) -> dot(x.toFloat(), y.toFloat(), 13f, if (i % 2 == 0) c(0xE8386F) else c(0xF2578A)) }; dot(50f, 56f, 23f, c(0xF2578A)); fill("M50 26q-20 6-26-8 14-4 20 2-2-12 6-14 8 2 6 14 6-6 20-2-6 14-26 8z", c(0x3FAE4E)); face(50f, 56f, .76f, m, c(0x4A0322), c(0xFFC2D6)) },
    Strawberry to one { m -> fill("M50 94Q8 66 14 36q6-16 36-12 30-4 36 12 6 30-36 58z", c(0xFF3B56)); fill("M50 28q-22 10-28-6 14-4 20 0-2-10 8-14 10 4 8 14 6-4 20 0-6 16-28 6z", c(0x3FAE4E)); listOf(28 to 42, 72 to 42, 38 to 76, 62 to 76, 50 to 86).forEach { (x, y) -> oval(x.toFloat(), y.toFloat(), 2f, 3.2f, c(0xFFE08A)) }; face(50f, 54f, .85f, m, c(0x4A0512), c(0xFFB0BC)) },
    Cherry to one { line("M32 54Q36 22 64 10 66 34 68 50", c(0x3E8E41), 5f); fill("M64 10q20-8 28 6-16 10-28-6z", LEAF); dot(30f, 68f, 23f, c(0xE22B4C)); dot(70f, 66f, 25f, c(0xC9183A)); dot(22f, 60f, 4f, c(0xFF7D95)); face(70f, 65f, .72f, it, c(0x3D0210), c(0xFF8FA8)) },
    Plum to one { oval(50f, 56f, 34f, 38f, c(0x8E3A8C)); line("M50 20Q40 50 48 92", c(0x6E2670), 3f); fill("M50 20q4-14 22-14-2 14-22 14z", LEAF); face(52f, 58f, .9f, it, c(0x260428), c(0xFF8FC0)) },
    Grapes to bunch(c(0xA83A78), c(0x8E2A66), c(0x7A1F58), c(0x2E0420), c(0xFF9DC4)), WhiteGrapes to bunch(c(0xC6DE6A), c(0xB2CE52), c(0x9FBC42), c(0x2C3A00), c(0xFFAF8A)),
    Peach to one { fill("M50 90Q10 86 12 50 14 18 50 28 86 18 88 50 90 86 50 90z", c(0xFFA77F)); fill("M50 28Q14 18 12 50q-1 20 12 30Q20 40 50 28z", c(0xFF8A73)); fill("M50 26q4-18 26-18-2 18-26 18z", LEAF); face(52f, 58f, .9f, it, c(0x4A1408), c(0xFF6A6A)) },
    Mango to one { fill("M14 62Q10 28 44 18q34-6 44 22 4 40-32 48-34 6-42-26z", c(0xFFB02E)); fill("M88 40q4 40-32 48-20 3-31-7 40 0 63-41z", c(0xFF7D3B)); fill("M44 18q4-14 24-14-4 14-24 14z", LEAF); face(48f, 52f, .9f, it, c(0x4A2000), c(0xFF6A4A)) },
    Lychee to one { m -> dot(50f, 54f, 38f, c(0xF2577A)); listOf(28 to 34, 50 to 26, 72 to 34, 20 to 54, 80 to 54, 30 to 78, 70 to 78).forEach { (x, y) -> dot(x.toFloat(), y.toFloat(), 4f, c(0xC93458)) }; oval(50f, 56f, 25f, 21f, c(0xFFF3F6)); stalk(); face(50f, 55f, .74f, m, INK, PINK) },
    Banana to one { fill("M20 14q8-6 14 2 2 38 52 42 8 4 4 12-10 18-40 16Q10 80 18 24z", c(0xFFD93B)); fill("M20 14q8-6 14 2l-2 8q-8-4-14 0z", c(0x8A6A2A)); face(46f, 64f, .8f, it, c(0x4A3400), c(0xFF9A5C)) },
    Melon to one { fill("M4 34h92a46 46 0 0 1-92 0z", c(0x7FBF5A)); fill("M11 34h78a39 39 0 0 1-78 0z", c(0xFFB27A)); face(50f, 50f, .8f, it, c(0x4A1C00), c(0xFF7D5C)) },
    Pineapple to one { m -> fill("M50 40Q24 26 26 8q14 4 18 14Q42 8 50 0q8 8 6 22Q60 12 74 8q2 18-24 32z", c(0x4FAE5A)); oval(50f, 64f, 29f, 33f, c(0xFFC533)); line("M28 48l40 44M72 48 32 92M22 66l24 28M78 66 54 94", c(0xE09A1A), 2.5f); face(50f, 62f, .85f, m, c(0x4A2C00), c(0xFF8A5C)) },
    Apple to one { fill("M50 32Q76 16 88 40 94 84 62 92 50 88 38 92 6 84 12 40 24 16 50 32z", c(0xE8384F)); line("M50 32q-2-12 4-22", c(0x7A4A26), 5f); fill("M54 18q8-14 26-10-6 16-26 10z", LEAF); face(50f, 60f, .95f, it, c(0x3D0210), c(0xFFA0AE)) },
    Pear to one { fill("M50 14q18 0 18 22 0 10 10 20 14 36-28 38-42-2-28-38 10-10 10-20 0-22 18-22z", c(0xB8D14A)); line("M50 16q-2-8 4-14", c(0x7A4A26), 5f); fill("M54 10q8-10 22-6-6 12-22 6z", LEAF); face(50f, 64f, .9f, it, c(0x2C3A00), c(0xFF9A7A)) },
    Candy to one { m -> dot(30f, 20f, 12f, c(0xFF6F9F)); dot(70f, 20f, 12f, c(0xFF6F9F)); oval(18f, 62f, 10f, 8f, c(0xFF6F9F)); oval(82f, 62f, 10f, 8f, c(0xFF6F9F)); oval(34f, 90f, 12f, 8f, c(0xFF6F9F)); oval(66f, 90f, 12f, 8f, c(0xFF6F9F)); oval(50f, 68f, 30f, 26f, c(0xFF6F9F)); dot(50f, 36f, 29f, c(0xFF85AE)); face(50f, 38f, .85f, m, c(0x5A0A28), c(0xFFC9DB)) },
    Juice to one { fill("M20 26h60l-8 66H28z", W); fill("M23 42h54l-6 46H29z", c(0xFFA63D)); line("M56 34 66 4h14", c(0xFF6F9F), 6f); line("M20 26h60l-8 66H28z", W, 5f); face(50f, 64f, .85f, it, c(0x4A2000), c(0xFF7D5C)) },
    Bean to one { bean(50f, 52f, 1.35f, -18f, c(0xA8623A), it) },
)
private val drawn = HashMap<Pair<TastePicture, Mood>, Sketch>()
fun taste(p: TastePicture, m: Mood = Mood.Happy) = drawn.getOrPut(p to m) { Sketch(100f, 100f) { TASTES.getValue(p)(m) } }

// the helpers of a brew, in the same box

enum class Helper(val draw: Pen.(Mood) -> Unit) {
    Beans({ bean(50f, 50f, 1.35f, -18f, c(0xA8623A), it) }),
    Water({ fill("M50 6Q86 50 86 66a36 36 0 0 1-72 0Q14 50 50 6z", c(0x4AA8F5)); oval(34f, 56f, 5f, 9f, c(0xA9DAFF), 20f); face(50f, 66f, .95f, it, c(0x0B2A4A), PINK) }),
    Concentrate({ m -> box(38f, 2f, 24f, 15f, 4f, c(0xD9A066)); fill("M36 14h28v16q20 8 20 28v26a12 12 0 0 1-12 12H28a12 12 0 0 1-12-12V58q0-20 20-28z", c(0xEAF3FF)); fill("M20 56q15-7 30 0t30 0v27a9 9 0 0 1-9 9H29a9 9 0 0 1-9-9z", c(0x2C5FD0)); box(33f, 13f, 34f, 7f, 3.5f, c(0xBFD6F5))
        listOf(30 to 86, 70 to 88, 50 to 90).forEach { (x, y) -> dot(x.toFloat(), y.toFloat(), 2.6f, c(0xFFE27A)) }; face(50f, 68f, .88f, m, c(0x0A1B4A), PINK) }),
    Heat({ line("M74 44q24-4 22 16t-20 22", c(0x2B9C8E), 7f); line("M28 74Q10 70 8 34", c(0x2B9C8E), 8f); fill("M28 34h44l8 56H20z", c(0x3FBFAE)); fill("M26 26h48v10H26z", c(0x2B9C8E)); dot(50f, 21f, 6f, c(0x2B9C8E)); face(50f, 62f, .88f, it, c(0x07352F), c(0xFFB0A0)) }),
    Ground({ fill("M4 86Q26 74 36 40q14-26 28 0 10 34 32 46z", COFFEE); dot(24f, 34f, 3.5f, c(0xB5713F)); dot(76f, 30f, 4f, c(0xB5713F)); dot(60f, 14f, 3f, c(0xB5713F)); face(50f, 66f, .9f, it, c(0x2A0E08), c(0xFF8F8F)) }),
    Pour({ fill("M8 16h84L62 66H38z", c(0xFF7FA8)); box(24f, 68f, 52f, 8f, 4f, c(0xD42A66)); fill("M50 80q-7 11 0 15 7-4 0-15z", COFFEE); face(50f, 36f, .85f, it, c(0x4A0B2A), c(0xFFD0DE)) }),
    Leaves({ fill("M10 88Q4 30 48 18 78 10 92 8q2 70-46 78-20 2-30-4z", c(0x7CC36A)); line("M16 84Q40 60 74 28", c(0x4F9A45), 3f); face(54f, 52f, .85f, it, c(0x123D10), c(0xFF9DB0)) }),
    Time({ dot(50f, 52f, 38f, c(0xFFB84D)); dot(50f, 52f, 30f, c(0xFFF3DA)); box(42f, 4f, 16f, 10f, 3f, c(0xE08A1E)); face(50f, 54f, .9f, it, c(0x4A2A00), c(0xFF9A8A)) }),
}
fun helper(h: Helper, m: Mood = Mood.Happy) = Sketch(100f, 100f) { h.draw(this, m) }

/** A small mug for a rating, the whole of it in its colour. Not rated yet: only its outline, in [due]. */
fun rated(r: Rating?, due: Color) = Sketch(32f, 30f) { val b = "M3 5h20v11a9 9 0 0 1-9 9h-2a9 9 0 0 1-9-9z"; val h = "M23 9h2a4 4 0 0 1 0 8h-2"
    if (r == null) { dashed(h, due, 2.2f, 4f, 3.5f); dashed(b, due, 2.2f, 4f, 3.5f) } else { val col = c(when (r) { Rating.Great -> 0xFF8FA8; Rating.OK -> 0xFFD98A; Rating.Bad -> 0xE3CBD6 })
        line(h, INK, 2.6f); fill(b, col); line(b, INK, 2.4f); face(13f, 13f, .42f, r.mood, INK, if (r == Rating.Great) c(0xFF4F7E) else col) }
}
