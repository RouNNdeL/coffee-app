package coffee.core

import coffee.core.Info.*
import org.junit.Assert.*
import org.junit.Test

class FactsTest {
    private fun all(i: Info, vararg t: Pair<String, String?>) = t.forEach { (s, v) -> assertEquals("$i $s", v, Facts.fix(i, s)) }
    @Test fun `one language, whatever is typed`() {
        all(Country, "Kenia" to "Kenya", "KOLUMBIEN" to "Colombia", "Origin: Brazylia" to "Brazil", "Gwatemala" to "Guatemala", "Papua Nowa Gwinea" to "Papua New Guinea", "Narnia" to null, "" to null)
        all(Process, "myta" to "Washed", "Naturalna anaerobowa" to "Natural", "fully washed" to "Washed", "Co-fermentation with peach" to null, "Yellow honey" to "Yellow honey", "Anaerobic honey" to "Honey", "Double washed" to "Washed", "wet-hulled" to "Wet hulled", "semi washed" to "Semi-washed", "secret" to null)
        all(RoastedFor, "Przelew" to "Filter", "omni" to "Filter and espresso", "ESPRESSO" to "Espresso", "Filter & Espresso" to "Filter and espresso", "espresso, filter" to "Filter and espresso", "moka" to null)
    }
    @Test fun `varieties are one or several from the list`() {
        all(Variety, "SL-28, SL 34" to "SL28, SL34", "Geisha" to "Gesha", "Red Bourbon" to "Red Bourbon", "Bourbon, Red Bourbon" to "Bourbon, Red Bourbon", "Ethiopian landraces" to "Heirloom", "żółty bourbon i Caturra" to "Yellow Bourbon, Caturra", "Colombia, Castillo" to "Colombia, Castillo", "Pink Bourbon / Gesha" to "Pink Bourbon, Gesha", "Bourbon Pointu" to "Laurina", "Arabica" to null, "IHCAFE-90" to "IHCAFE 90")
        assertEquals("a country, not the variety", emptyList<String>(), Facts.varieties("Colombia Huila", false)); Facts.varieties.forEach { assertEquals(it, Facts.fix(Variety, it)) }; assertEquals(Facts.varieties, Facts.varieties(Facts.varieties.joinToString()).sortedBy { Facts.varieties.indexOf(it) })
    }
    @Test fun `regions know their other names`() {
        all(Region, "Sidamo" to "Sidama", "Prowincja Południowa" to "Southern Province", "Dimtu Tero, Guji" to "Guji", "Guji, Ethiopia" to "Guji", "NARINO" to "Nariño", "Region Cusco" to "Cusco", "somewhere new" to "Somewhere New", "valle de plata" to "Valle de Plata", "Kenia" to null)
        assertEquals("West Java", Facts.region("West Java", "Indonesia")); assertTrue("Huila" in Facts.regions("Colombia") && "Nyeri" !in Facts.regions("Colombia")); assertTrue("Nyeri" in Facts.regions("")); assertEquals(emptySet<String>(), Facts.countries.filter { Facts.country(it) != it }.toSet())
        Facts.countries.forEach { c -> Facts.regions(c).forEach { assertEquals(it, Facts.region(it, c)) } }
    }
    @Test fun `every country and variety is in one group`() {
        for (i in listOf(Country, Variety)) assertEquals(Facts.options(i, "")!!.sorted(), Facts.groups(i).values.flatten().sorted()); assertEquals(Facts.processes, Facts.groups(Process).values.single())
        assertEquals("\uD83C\uDDF0\uD83C\uDDEA", Facts.flag("Kenya")); assertEquals("", Facts.flag("Narnia")); assertTrue(Facts.countries.all { Facts.flag(it).length == 4 }); assertEquals("only Hawaii borrows one", Facts.countries.size, Facts.countries.map(Facts::flag).distinct().size)
    }
    @Test fun `found while typing`() { fun hits(i: Info, t: String) = Facts.options(i, "")!!.filter { Facts.finds(i, it, t) }
        assertEquals(listOf("Colombia"), hits(Country, "kol")); assertEquals(listOf("Kenya"), hits(Country, "Keni")); assertEquals(listOf("Gesha"), hits(Variety, "geis")); assertEquals(listOf("SL28"), hits(Variety, "sl-28")); assertTrue("Washed" in hits(Process, "myt")); assertEquals(listOf("Nariño"), hits(Region, "narin")); assertEquals(listOf("Sidama"), hits(Region, "sidamo")); assertEquals(emptyList<String>(), hits(Country, "xyz")); assertEquals(Facts.countries, hits(Country, " ")) }
    @Test fun `metres are numbers`() {
        all(Altitude, "1600 m n.p.m." to "1600", "1,750–1,880 m" to "1750-1880", "1750 - 1880 m a.s.l." to "1750-1880", "1.900 bis 1.700" to "1700-1900", "1600" to "1600", "1600-1600" to "1600", "17" to null, "9000 m" to null, "high" to null, "1700 m to 1900 m" to "1700-1900", "1700, 1900" to "1700"); assertEquals("1,750–1,880 m", Facts.shown(Altitude, "1750-1880")); assertEquals("1,600 m", Facts.shown(Altitude, "1600"))
        all(Score, "86.75" to "86.75", "87,5 / 100" to "87.5", "88" to "88", "88.0" to "88", "0" to null, "8" to null, "101" to null)
    }
    @Test fun `harvests`() = all(Harvest, "październik 2025" to "Oct 2025", "October - December 2025" to "Oct–Dec 2025", "Nov 2025 - Jan 2026" to "Nov 2025 – Jan 2026", "2025-10" to "Oct 2025", "11.2025" to "Nov 2025", "2025/26" to "2025–2026", "2025" to "2025", "Oct–Dec" to "Oct–Dec", "main crop" to null, "Ernte Mai 2026" to "May 2026", "Fall 2025" to "Fall 2025", "autumn / 2025" to "Fall 2025", "jesień 2025" to "Fall 2025", "Fall 2025 - Winter 2026" to "Fall 2025 – Winter 2026", "spring–summer 2026" to "Spring–Summer 2026")
    @Test fun `written the same way twice`() { mapOf(Harvest to "Nov 2025 – Jan 2026", Altitude to "1750-1880", Variety to "SL28, SL34", Taste to "Blackcurrant, brown sugar", RoastedFor to "Filter and espresso", Region to "Southern Province").forEach { (i, v) -> assertEquals(v, Facts.fix(i, v)) } }
}
