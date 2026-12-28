package coffee.core

import coffee.core.Info.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class AskTest {
    private val day = LocalDate.of(2026, 12, 26)
    private val page = Site("https://a.example/k", "a.example", "Kenia Kaguyu", "", listOf("Region", "Prowincja Południowa", "Wysokość 1600 m n.p.m.", "SL-28, SL-34", "Obróbka myta", "Q Score 86,75", "Maliny", "Czerwone porzeczki", "250g"))
    private fun told(vararg t: Triple<Info, String, String>, bag: List<String> = emptyList()) = checked(t.associate { it.first to Told(it.second, it.third) }, Ask.of(day, page, bag))

    @Test fun `a translation counts when its words are there`() = assertEquals(mapOf(Country to "Kenya", Taste to "Raspberry, red currant", Process to "Washed", Region to "Southern Province", Altitude to "1600", Variety to "SL28, SL34", Score to "86.75", Weight to "250"),
        told(Triple(Country, "Kenya", "Kenia"), Triple(Taste, "raspberry, red currant", "Maliny Czerwone porzeczki"), Triple(Process, "Washed", "myta"), Triple(Region, "Southern Province", "Prowincja Południowa"), Triple(Altitude, "1600", "1600 m n.p.m."), Triple(Variety, "SL28, SL34", "SL-28, SL-34"), Triple(Score, "86.75", "86,75"), Triple(Weight, "250", "250g")))
    @Test fun `what's made up doesn't`() = assertEquals(emptyMap<Info, String>(), told(Triple(Country, "Ethiopia", "Etiopia"), Triple(Process, "Natural", ""), Triple(Roaster, "Somebody", "roasted by Somebody"), Triple(Altitude, "1850", "1600 m n.p.m."), Triple(Score, "88", "Q Score 86,75"), Triple(Weight, "0", "250g"), Triple(Country, "", ""), Triple(Farm, " ", "Kaguyu"), Triple(Date, "2026-12-01", "Kaguyu")))
    @Test fun `what else was done to it is kept`() { fun of(line: String, process: String, details: String) = checked(mapOf(Process to Told(process, line), ProcessDetails to Told(details, line)), Ask.of(day, page.copy(lines = listOf(line)), emptyList()))
        assertEquals(mapOf(Process to "Washed", ProcessDetails to "Co-fermented with jasmine"), of("Odmiana botaniczna: Washed + Co-fermented jasmine", "Washed", "co-fermented with  jasmine.")); assertEquals(mapOf(Process to "Natural", ProcessDetails to "Co-fermented"), of("Natural co-ferment", "Natural", "Co-fermented"))
        assertEquals("no base is no base", mapOf(ProcessDetails to "Wild fermentation, 48 h"), of("48-hour wild fermentation", "", "Wild fermentation, 48 h")); assertEquals("made up", emptyMap<Info, String>(), checked(mapOf(ProcessDetails to Told("Anaerobic", "72 hours without oxygen")), Ask.of(day, page, emptyList())))
    }
    @Test fun `feet become metres`() = assertEquals("1890", checked(mapOf(Altitude to Told("1890", "6,200 ft")), Ask.of(day, page.copy(lines = listOf("Grown at 6,200 ft")), emptyList()))[Altitude])
    @Test fun `a roast date can't be in the future`() { val bag = listOf("Roasted 14.12.2026"); assertEquals("2026-12-14", told(Triple(Date, "2026-12-14", "Roasted 14.12.2026"), bag = bag)[Date]); listOf("2027-01-02", "2020-01-01", "14.12.2026").forEach { assertNull(it, told(Triple(Date, it, "Roasted 14.12.2026"), bag = bag)[Date]) } }
    @Test fun `a shop's page can say when it was roasted`() { fun day(v: String, s: String) = checked(mapOf(Date to Told(v, s)), Ask.of(day, page.copy(lines = listOf("Something", s)), emptyList()))[Date]
        listOf("Roast date: 16.12.2026", "Roasted on 16 December", "2026-12-16", "Roasted 10 days ago").forEach { assertEquals(it, "2026-12-16", day("2026-12-16", it)) }; listOf("Roasted every Wednesday", "Freshly roasted", "Roasted 14.12.2026").forEach { assertNull(it, day("2026-12-16", it)) }
    }
    @Test fun `an address is kept without the tracking`() = mapOf("https://a.example/k/" to "https://a.example/k/", "https://a.example/k?utm_source=ig&utm_medium=x#top" to "https://a.example/k", "https://a.example/p?id=12&fbclid=abc&variant=3" to "https://a.example/p?id=12&variant=3", "https://a.example/p?srsltid=A_b" to "https://a.example/p").forEach { (a, z) -> assertEquals(z, kept(a)) }
    @Test fun `a very long page is cut`() { val a = Ask.of(day, page.copy(lines = List(5000) { "line $it of a page that never ends" }, about = "x".repeat(50_000)), List(500) { "y".repeat(900) }); assertTrue("${a.text.length}", a.text.length in 40_000..85_000); assertEquals("line 0 of a page that never ends", a.page[0]) }
}
