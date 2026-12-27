package coffee.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TasteTest {
    @Test fun `chosen from the list and from nothing else`() {
        TasteGroup.entries.forEach { assertEquals(it, TasteGroup.of(it.title)); assertEquals(it.title, Facts.fix(Info.MainTaste, it.title.uppercase())) }
        listOf("", "Fruity", "blackcurrant", "DarkFruit").forEach { assertNull(it, Facts.fix(Info.MainTaste, it)) }; assertEquals(TasteGroup.titles, Facts.options(Info.MainTaste, ""))
    }
    @Test fun `the model's choice counts if it goes by notes that are there`() { val ask = Ask.of(LocalDate.of(2026, 12, 26), Site("https://a.example", lines = listOf("Notes: peach, jasmine, rose")), emptyList()); fun told(v: String, q: String) = checked(mapOf(Info.MainTaste to Told(v, q)), ask)[Info.MainTaste]
        assertEquals("not the first one", "Flowers", told("Flowers", "peach, jasmine, rose")); assertNull("not on the list", told("Fruity", "peach, jasmine, rose")); assertNull("made up", told("Citrus", "lemon and lime")); assertNull(told("Citrus", "")) }
}
