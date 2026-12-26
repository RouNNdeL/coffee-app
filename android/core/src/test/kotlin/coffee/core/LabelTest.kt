package coffee.core

import coffee.core.Info.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class LabelTest {
    private val today = LocalDate.of(2026, 12, 26); private val l = Label(today, listOf("Kenya Kiambu Gititu Peaberry"), listOf("Hala Kawa"))
    /** Lines from top to bottom: height, text. Two texts with | stand side by side. */
    private fun bag(vararg t: Pair<Int, String>): List<Seen> { var y = 0f; return t.flatMap { (h, s) -> val r = s.split("|"); var x = 100f; r.map { c -> Seen(c.trim(), x, y, x + c.trim().length * h * .55f, y + h).also { x += 300 } }.also { y += h * 1.5f } } }
    private fun read(vararg t: Pair<Int, String>) = l.read(bag(*t)).associate { it.info to it.value }

    @Test fun `labels with a colon`() = assertEquals(mapOf(Roaster to "North Pier Coffee Roasters", Name to "Ethiopia Guji Shakiso", Region to "Guji, Oromia", Farm to "Shakiso washing station", Process to "Anaerobic natural", Variety to "74110, Kurume", Altitude to "1,950–2,100 m", Taste to "Strawberry, jasmine, milk chocolate", Date to "2026-12-14", Weight to "250", Country to "Ethiopia"),
        read(30 to "NORTH PIER COFFEE ROASTERS", 70 to "ETHIOPIA", 70 to "GUJI SHAKISO", 22 to "Region: Guji, Oromia", 22 to "Station: Shakiso washing station", 22 to "Process: Natural Anaerobic", 22 to "Varieties: 74110 / Kurume", 22 to "Altitude: 1950 - 2100 masl", 22 to "Notes: Strawberry, jasmine & milk chocolate", 22 to "Roasted on: 14.12.2026", 22 to "Net weight: 250g / 8.8oz"))
    @Test fun `small headings with the value below or beside`() = assertEquals(mapOf(Name to "La Palma y El Tucán", Country to "Colombia", Process to "Washed", Variety to "Gesha", Harvest to "June 2026", Taste to "Bergamot, peach, honey"),
        read(60 to "La Palma y El Tucán", 14 to "ORIGIN | PROCESS", 24 to "Colombia | Washed", 14 to "VARIETY | HARVEST", 24 to "Gesha | June 2026", 20 to "Bergamot, Peach, Honey"))
    @Test fun `no labels at all`() = assertEquals(mapOf(Name to "Brazil Santa Inês", Country to "Brazil", Process to "Pulped natural", RoastedFor to "Espresso", Taste to "Hazelnut, milk chocolate, caramel", Weight to "1000"),
        read(50 to "Brazil Santa Inês", 20 to "PULPED NATURAL", 20 to "ESPRESSO", 20 to "Hazelnut • Milk chocolate • Caramel", 18 to "1 kg", 18 to "Whole bean coffee"))
    @Test fun `Polish and German bags`() {
        assertEquals(mapOf(Name to "Rwanda Nyamasheke", Country to "Rwanda", Process to "Washed", Taste to "Czerwona porzeczka, karmel, herbata", Date to "2026-12-03", Weight to "250", RoastedFor to "Filter", Roaster to "Hala Kawa"), read(50 to "Hala Kawa", 45 to "Rwanda Nyamasheke", 20 to "Obróbka: myta", 20 to "Profil smakowy: czerwona porzeczka, karmel, herbata", 20 to "Data palenia: 3 grudnia 2026", 20 to "Najlepiej spożyć przed 03.12.2027", 20 to "250 g", 20 to "PRZELEW"))
        assertEquals("2026-12-01", read(20 to "Röstdatum 01.12.2026")[Date]); assertEquals("Brazil", read(20 to "Herkunft: Brasilien")[Country])
    }
    @Test fun `dates`() {
        fun d(s: String): String? { return l.date(s)?.toString() }
        listOf("14.12.2026", "14/12/26", "2026-12-14", "14 DEC 2026", "Dec 14, 2026", "14th December 2026", "DEC 14 26", "14.l2.2O26").forEach { assertEquals(it, "2026-12-14", d(it)) }
        assertEquals("2026-12-03", d("03/12/2026")); assertEquals("american", "2026-12-14", d("12/14/2026")); assertEquals("day first would be too old", "2026-12-05", d("12/05/2026")); assertNull("still to come", d("14.12.2027")); assertNull(d("Lot 14/2026")); assertNull(d("+48 12 345 67 89")); assertNull(d("31.02.2026"))
        assertNull(read(20 to "Best before 01.12.2026")[Date]); assertNull(read(20 to "Harvest: 11.2026")[Date])
    }
    @Test fun `weights`() { mapOf("250g" to 250, "Net 25Og" to 250, "12 oz (340g)" to 340, "12 OZ" to 340, "1kg" to 1000, "0,5 kg" to 500, "15 g coffee" to null, "Dose 60g per liter" to null, "250 ml water 60g" to null, "1.250g" to null, "20g/l" to null).forEach { (s, g) -> assertEquals(s, g, l.weight(s)) } }
    @Test fun `sentences aren't facts`() { val r = read(20 to "We love the natural sweetness of this honey coloured cup from the hills", 20 to "Farm fresh coffee every single day", 20 to "www.example.com"); assertNull(r[Process]); assertNull(r[Farm]); assertNull(r[Taste]) }
    @Test fun `a coffee from the library is recognised, however it's laid out`() = assertEquals("Kenya Kiambu Gititu Peaberry", read(80 to "GITITU", 30 to "Kenya, Kiambu", 20 to "Peaberry 250g")[Name])
    private fun site(title: String, name: String = "", brand: String = "", about: String = "", vararg t: Pair<Int, String>) = l.site(Site(title, name, brand, about, bag(*t))).associate { it.info to it.value }
    @Test fun `shop pages`() {
        assertEquals(mapOf(Region to "Guji, Hambela", Farm to "Boku Abel", Variety to "Heirloom", Process to "Natural", Altitude to "1,750–1,880 m", Country to "Ethiopia", Roaster to "Yoco", Weight to "250", RoastedFor to "Filter", Taste to "Chocolate, peach, dark plum", Name to "Ethiopia Guji Hambela Natural"),
            site("YOCO - Ethiopia Guji Hambela Natural Filter 250g", "Beans & Co", "YOCO", "Light roast from Ethiopia. The flavour\u00a0of the brew resembles\u00a0chocolate, peach, and dark plum. 250 g", 14 to "Decaf coffees", 20 to "Country: Ethiopia", 20 to "Region: Guji, Hambela", 20 to "Farm: Boku Abel", 20 to "Varietal: Heirloom", 20 to "Processing: Natural", 20 to "Altitude: 1750 - 1880 m a.s.l.", 20 to "Best before 01.12.2026", 20 to "You may also like: Kenya Nyeri 1kg"))
        val r = site("Kawa Hala Przelew Etiopia 250 g", "", "Hala", "", 20 to "Obróbka naturalna, podkreślająca owocowe nuty;", 20 to "Subtelne nuty kwiatowe oraz owocowe, w tym grapefruit i cytryna;", 20 to "Uprawiana na wysokości 1990-2190 m n.p.m.;")
        assertEquals("Natural", r[Process]); assertEquals("Kwiatowe, owocowe, grapefruit, cytryna", r[Taste]); assertEquals("1,990–2,190 m", r[Altitude]); assertEquals("Hala Etiopia", r[Name]); assertEquals("Filter", r[RoastedFor])
        assertEquals("the shop's own name isn't the coffee's", "Kenya Gakuyuini", site("Kenya Gakuyuini – North Pier Coffee", "North Pier Coffee")[Name]); assertEquals("Filter and espresso", site("Kenya", "", "", "", 20 to "Roast: Omni (filter + espresso)")[RoastedFor]); assertNull(site("Kenya", "", "", "", 20 to "Roasted 14.12.2026")[Date])
        assertEquals("several facts in one paragraph", listOf("Nyeri", "SL28, SL34", "Washed"), site("Kenya", "", "", "", 20 to "Region: Nyeri Variety: SL-28, SL-34 Process: Washed").let { listOf(it[Region], it[Variety], it[Process]) }); assertTrue(site("").isEmpty() || site("")[Name].isNullOrBlank())
    }
    @Test fun `a page with its facts side by side, in Polish`() {
        fun at(x: Int, y: Int, s: String): Seen { return Seen(s, x.toFloat(), y.toFloat(), x + s.length * 8f, y + 18f) }
        val strip = listOf("Kraj pochodzenia" to "Kenia", "Region" to "Kirinyaga", "Wysokość uprawy" to "1600 m n.p.m.", "Odmiana botaniczna" to "SL28, SL34", "Obróbka" to "Washed", "Punktacja (Q Score)" to "86.75").flatMapIndexed { i, (k, v) -> listOf(at(50 + i * 180, 160, k), at(80 + i * 180, 180, v)) }
        // a heading over two lines reaches down to the row of values
        val wrapped = strip.map { if (it.text == "Odmiana botaniczna") it.copy(right = it.left + 79, bottom = it.bottom + 14) else if (it.text == "SL28, SL34") it.copy(top = 194f, bottom = 215f) else it }
        assertEquals(listOf("SL28, SL34", "Washed"), l.site(Site("Kenya", lines = wrapped)).associate { it.info to it.value }.let { listOf(it[Variety], it[Process]) })
        val rest = listOf(at(48, 720, "Kenya Kaguyu"), at(48, 820, "250G"), at(48, 900, "69.00PLN"), at(48, 1400, "Każda filiżanka to efekt pracy, w której nie ma miejsca na przypadek."), at(48, 2840, "Profil sensoryczny").copy(bottom = 2867f), at(78, 2895, "Maliny"), at(78, 2928, "Czerwone porzeczki"), at(78, 2962, "Pomarańcze"), at(48, 3030, "Przyznajemy punkty w każdej z nich (poniżej, 0-100)."), at(71, 3273, "Floral 20"), at(215, 3273, "Berry 80"), at(100, 3825, "18g"))
        assertEquals(mapOf(Country to "Kenya", Region to "Kirinyaga", Altitude to "1,600 m", Variety to "SL28, SL34", Process to "Washed", Score to "86.75", Taste to "Maliny, czerwone porzeczki, pomarańcze", Roaster to "HAYB Coffee", Weight to "250", RoastedFor to "Filter", Name to "Kenya Kaguyu"),
            l.site(Site("Kenya Kaguyu", "Palarnia kawy HAYB Coffee Warszawa", lines = strip + rest, host = "haybcoffee.pl", category = "Kawa > Przelewy (Kawy Pod Filtr)")).associate { it.info to it.value })
        assertNull("two sizes on offer", l.site(Site("Kenya", lines = listOf(at(0, 0, "250g"), at(0, 40, "1kg")))).find { it.info == Weight })
    }
    @Test fun `a heading below a heading isn't a value`() { assertNull(read(14 to "PROCESSING", 14 to "TYPOLOGY", 24 to "Bourbon")[Process]); assertEquals("Washed", read(14 to "PROCESSING", 24 to "Fully washed")[Process]) }
    @Test fun `scores`() {
        mapOf("SCA 86.5" to "86.5", "Q-Score: 87,25" to "87.25", "Cupping score:86 / 100 points" to "86", "Wysoka punktacja 85 punktów w skali SCA" to "85", "SCA score 90+" to "90", "Zdobądź 89 punktów" to null, "100% arabica SCA" to null, "SCA member since 1998" to null, "88 g" to null).forEach { (s, v) -> assertEquals(s, v, l.score(s)) }
        assertEquals("88", read(20 to "Score: 88")[Score]); assertNull(read(20 to "Batch 88")[Score])
    }
    @Test fun `decaf`() = assertEquals("Decaf", read(40 to "Colombia Decaf Sugarcane")[Decaf])

    @Test fun `it counts after a few frames, and one misreading changes nothing`() {
        val r = LabelReader(l); val good = bag(60 to "KENYA GAKUYUINI", 20 to "Washed", 20 to "Roasted 12.12.2026", 20 to "250g"); val bad = bag(60 to "KENYA GAKUYU1NI", 20 to "Washed", 20 to "Roasted 12.11.2026", 20 to "260g")
        r.frame(good); assertTrue(r.found.isEmpty()); assertEquals(5, r.showing.size); r.frame(bad); r.frame(good); r.frame(good); assertEquals("2026-12-12", r.found[Date]); assertEquals("250", r.found[Weight]); assertNull(r.found[Name]); repeat(2) { r.frame(good) }; assertEquals("Kenya Gakuyuini", r.found[Name])
        // the back of the bag: more is added, the name stays
        repeat(8) { r.frame(bag(60 to "THE STORY", 20 to "Variety: SL28, SL34", 20 to "Region: Kirinyaga")) }; assertEquals("Kenya Gakuyuini", r.found[Name]); assertEquals("SL28, SL34", r.found[Variety]); assertEquals("250", r.found[Weight]); assertTrue(r.showing.none { it.info == Name })
        r.fix(Name, "GAKUYUINI AA"); repeat(9) { r.frame(good) }; assertEquals("Gakuyuini AA", r.found[Name]); repeat(3) { r.frame(emptyList()) }; assertTrue(r.showing.isNotEmpty()); r.frame(emptyList()); assertTrue(r.showing.isEmpty())
    }
}
