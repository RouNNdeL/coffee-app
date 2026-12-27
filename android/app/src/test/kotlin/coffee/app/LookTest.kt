package coffee.app

import androidx.compose.ui.graphics.*
import coffee.app.data.Looks
import coffee.app.ui.*
import coffee.app.ui.mug.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class LookTest {
    private val kept get() = RuntimeEnvironment.getApplication().getSharedPreferences("look", 0)
    @Test fun `the look stays on the phone, and is the plain one until another is chosen`() {
        assertEquals(Look.Plain, Looks(kept).look.value); Looks(kept).set(Look.Mug); assertEquals(Look.Mug, Looks(kept).look.value)
        // one that a later version doesn't have any more
        kept.edit().putString("look", "Gone").apply(); assertEquals(Look.Plain, Looks(kept).look.value)
        assertFalse(File("src/main/res/xml/backup.xml").readText().contains("look"))
    }
    @Test fun `only the plain look has no pictures`() { assertNull(Look.Plain.pictures); assertTrue((Look.entries - Look.Plain).all { it.pictures != null }) }
    @Test fun `everything can be read in every look`() {
        fun ratio(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + .05f) / (minOf(a.luminance(), b.luminance()) + .05f)
        val low = Look.entries.flatMap { l -> val c = l.colors; listOf(Triple("page", c.ink, c.black), Triple("quiet", c.mut, c.black), Triple("tile", c.ink, c.tile), Triple("quiet tile", c.mut, c.tile), Triple("button", c.dark, c.button), Triple("chosen", c.ink, c.chosen), Triple("cold", c.ice, c.black), Triple("cold chip", c.coldChipInk, c.coldChip), Triple("warning", c.warn, c.goneTile), Triple("rate", c.rate, c.black), Triple("dial", c.dial.number, c.dial.face), Triple("popup", c.popupText, c.popup)) .plus(c.tastes.map { (g, back) -> Triple("card $g", c.on(g).ink, back) })
            .mapNotNull { (what, a, b) -> ratio(a, b).takeIf { it < 4.5f }?.let { "${l.name} $what $it" } } }
        assertEquals("", low.joinToString("\n"))
    }
    @Test fun `the mug says something else every day`() {
        val day = LocalDate.of(2026, 12, 28); val said = List(SAYINGS.size) { saying(day.plusDays(it.toLong())) }; assertEquals(SAYINGS.size, said.toSet().size); assertTrue(SAYINGS.size >= 60)
        assertEquals(saying(day), saying(day)); assertTrue(SAYINGS.all { it.length <= 47 })
    }
}
