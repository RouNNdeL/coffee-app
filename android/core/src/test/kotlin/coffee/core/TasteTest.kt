package coffee.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TasteTest {
    @Test fun `chosen from the list and from nothing else`() {
        TasteGroup.entries.forEach { assertEquals(it, TasteGroup.of(it.title)); assertEquals(it.title, Facts.fix(Info.MainTaste, it.title.uppercase())) }
        listOf("", "Fruity", "blackcurrant", "DriedFruit").forEach { assertNull(it, Facts.fix(Info.MainTaste, it)) }; assertEquals(TasteGroup.titles, Facts.options(Info.MainTaste, ""))
    }
    @Test fun `most of the notes decide, in a tie the first one`() { fun most(vararg g: TasteGroup) = TasteGroup.most(g.toList())
        assertEquals(TasteGroup.OtherFruit, most(TasteGroup.Berry, TasteGroup.OtherFruit, TasteGroup.OtherFruit)); assertEquals(TasteGroup.Berry, most(TasteGroup.Berry, TasteGroup.Nutty, TasteGroup.OtherFruit)); assertNull(most()) }
    @Test fun `each note with its group`() { val s = "peach: Other fruit, jasmine: Floral, rose: Floral"; val m = TasteGroup.placed(s); assertEquals(mapOf("peach" to TasteGroup.OtherFruit, "jasmine" to TasteGroup.Floral, "rose" to TasteGroup.Floral), m); assertEquals(s, TasteGroup.placing(m)); assertEquals(s, Facts.fix(Info.MainTaste, "Peach: other fruit, x: Fruity, : Berry, jasmine: Floral, rose: Floral")); assertEquals("Floral", Facts.shown(Info.MainTaste, s)); assertEquals("Berry", Facts.shown(Info.MainTaste, "Berry")); assertEquals("", Facts.shown(Info.MainTaste, "")) }
    @Test fun `around the wheel every group stands once`() { assertEquals(TasteGroup.entries.toSet(), TasteGroup.ring.toSet()); assertEquals(12, TasteGroup.ring.size); assertEquals(TasteGroup.Other, TasteGroup.ring[TasteGroup.ring.indexOf(TasteGroup.Green) + 1]) }
    @Test fun `the model's choice counts if it goes by notes that are there`() { val ask = Ask.of(LocalDate.of(2026, 12, 26), Site("https://a.example", lines = listOf("Notes: peach, jasmine, rose")), emptyList()); fun told(v: String, q: String) = checked(mapOf(Info.MainTaste to Told(v, q)), ask)[Info.MainTaste]
        assertEquals("not the first one", "Floral", told("Floral", "peach, jasmine, rose")); assertNull("not on the list", told("Fruity", "peach, jasmine, rose")); assertNull("made up", told("Citrus fruit", "lemon and lime")); assertNull(told("Citrus fruit", "")) }
}
