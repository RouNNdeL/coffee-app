package coffee.core

import coffee.core.Info.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class AskTest {
    private val day = LocalDate.of(2026, 12, 26)
    private val page = Site("https://a.example/k", "a.example", "Kenya Kaguyu", "", listOf("Region", "Kirinyaga", "Wysokość 1600 m n.p.m.", "SL28, SL34", "Q Score 86,75", "Maliny", "Czerwone porzeczki", "250g"))
    private fun told(vararg t: Pair<Info, String>, bag: List<String> = emptyList()) = checked(mapOf(*t), Ask.of(day, page, bag))

    @Test fun `what stands in the text counts`() {
        val all = mapOf(Name to "Kenya Kaguyu", Region to "Kirinyaga", Altitude to "1,600 m", Variety to "SL28, SL34", Score to "86.75", Taste to "Maliny, czerwona porzeczka", Weight to "250", Country to "Kenya", Process to "Washed"); assertEquals(all, checked(all, Ask.of(day, page, emptyList())))
    }
    @Test fun `written alike`() = assertEquals(mapOf(Altitude to "1,600 m", Taste to "Maliny, czerwone porzeczki"), told(Altitude to "1600 m n.p.m.", Taste to "Maliny, Czerwone porzeczki"))
    @Test fun `what's made up doesn't`() = assertEquals(emptyMap<Info, String>(), told(Name to "Ethiopia Guji", Region to "Nyeri", Altitude to "1,850 m", Variety to "Ruiru 11", Score to "88.5", Taste to "bergamot, jasmine, peach", Weight to "a lot", Farm to " ", Date to "2026-12-01"))
    @Test fun `a roast date comes from the bag, and can't be in the future`() { val bag = listOf("Roasted 14.12.2026"); assertEquals("2026-12-14", told(Date to "2026-12-14", bag = bag)[Date]); listOf("2027-01-02", "2020-01-01", "14.12.2026").forEach { assertNull(it, told(Date to it, bag = bag)[Date]) } }
    @Test fun `a very long page is cut`() { val a = Ask.of(day, page.copy(lines = List(5000) { "line $it of a page that never ends" }, about = "x".repeat(50_000)), List(500) { "y".repeat(900) }); assertTrue("${a.text.length}", a.text.length in 40_000..85_000); assertEquals("line 0 of a page that never ends", a.page[0]) }
}
