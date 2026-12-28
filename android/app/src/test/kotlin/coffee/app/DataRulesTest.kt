package coffee.app

import coffee.app.data.*
import coffee.core.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Rules about what's kept, without any page. */
class DataRulesTest {
    private val day = LocalDate.of(2026, 12, 26); private val url = "https://a.example/kenya?utm_source=x"
    private val kenya = Coffee(1, "Kenya", process = "Washed"); private val paid = Purchase(5, 1, 2500, bought = day.minusDays(5))

    @Test fun `reading fills only what's missing, and can be undone`() {
        val web = mapOf(Info.Process to "Natural", Info.Country to "Kenya", Info.Date to "2026-12-20", Info.Harvest to "Oct 2025", Info.Price to "18.50 EUR", Info.Weight to "250")
        val x = fillIn(kenya, paid, web, web, emptyMap(), url, null, day); assertEquals("what's there stays", "Washed", x.coffee.process); assertEquals("Kenya", x.coffee.country)
        val p = x.purchase!!(paid); assertEquals(day.minusDays(6), p.roasted); assertEquals("Oct 2025", p.harvest); assertEquals(1850, p.price!!.cents); assertEquals("https://a.example/kenya", p.website)
        assertEquals(setOf(Info.Country, Info.Date, Info.Harvest, Info.Price), x.filled.facts); assertTrue(x.filled.website); assertEquals(kenya, x.filled.undo(x.coffee)); assertEquals(paid, x.filled.undo(p))
        assertEquals("changed by hand: it stays", "Rwanda", x.filled.without(x.coffee, x.coffee.copy(country = "Rwanda")).undo(x.coffee.copy(country = "Rwanda")).country)
    }
    @Test fun `the main taste is filled in like the rest`() { val web = mapOf(Info.Taste to "Peach, jasmine", Info.MainTaste to "Floral"); val x = fillIn(kenya, null, web, web, emptyMap(), url, null, day); assertEquals(TasteGroup.Floral, x.coffee.wheel); assertEquals(kenya, x.filled.undo(x.coffee))
        assertEquals("chosen by hand: it stays", TasteGroup.Green, fillIn(kenya.copy(wheel = TasteGroup.Green), null, web, web, emptyMap(), url, null, day).coffee.wheel); assertEquals(TasteGroup.Floral, NewBag().with(web).toCoffee().wheel); assertEquals(TasteGroup.Green, NewBag().typed("mainTaste", "Green/Vegetative").with(web).toCoffee().wheel) }
    @Test fun `every note has its place on the wheel`() { val web = mapOf(Info.Taste to "Peach, jasmine, rose", Info.MainTaste to "peach: Other fruit, jasmine: Floral, rose: Floral"); val x = fillIn(kenya, null, web, web, emptyMap(), url, null, day); val c = x.coffee
        assertNull("nobody picked it", c.wheel); assertEquals(TasteGroup.Floral, c.main); assertEquals(listOf(TasteGroup.OtherFruit, TasteGroup.Floral, TasteGroup.Floral), c.notes.map { it.second }); assertEquals(setOf(TasteGroup.OtherFruit, TasteGroup.Floral), c.lit); assertEquals(kenya, x.filled.undo(c))
        assertEquals("it goes by the notes", TasteGroup.OtherFruit, c.with(Info.Taste, "peach, jasmine").main); val own = c.with(Info.MainTaste, "Berry"); assertEquals(TasteGroup.Berry, own.main); assertEquals("picked by hand it's lit too", c.lit + TasteGroup.Berry, own.lit); assertEquals("cleared: by the notes again", c, own.with(Info.MainTaste, "")); assertEquals("the same as the notes say", c, c.with(Info.MainTaste, "Floral"))
        assertEquals("picked before, the notes are placed anyway", TasteGroup.Green to c.placed, fillIn(kenya.copy(wheel = TasteGroup.Green), null, web, web, emptyMap(), url, null, day).coffee.let { it.wheel to it.placed })
        val n = NewBag().with(web); assertEquals("Floral", n["mainTaste"]); assertEquals(c.placed to null, n.toCoffee().let { it.placed to it.wheel }); assertEquals("another taste, another main one", TasteGroup.OtherFruit, n.typed("taste", "peach").toCoffee().main); assertEquals(c.placed to TasteGroup.Green, n.typed("mainTaste", "Green/Vegetative").toCoffee().let { it.placed to it.wheel }); assertEquals("", n.fresh().placed); assertEquals(c.placed, kenya.filled(n.facts).placed) }
    @Test fun `the shop's roast date can be of a later roast`() {
        val late = mapOf(Info.Date to "2026-12-24"); assertNull(fillIn(kenya, paid, late, late, emptyMap(), url, null, day).purchase!!(paid).roasted); assertNull("nobody knows when it was bought", fillIn(kenya, paid.copy(bought = null), late, late, emptyMap(), url, null, day).purchase!!(paid).roasted)
        assertEquals("on the bag it's right", LocalDate.of(2026, 12, 24), fillIn(kenya, paid, late, emptyMap(), late, null, null, day).purchase!!(paid).roasted); assertNull("nothing new", fillIn(kenya, null, late, late, emptyMap(), url, null, day).purchase)
    }
    @Test fun `correcting what a brew was made with`() {
        val pours = Profile.defaults[0]; val free = Profile.defaults[1]; val b = BrewRow(1, 1, 0, Brewer.V60, Grinder.Ode2, 15, pours, 150, 5, null, 60, null, false, 93, null, 120.0, 2240, false, emptyList(), null, false)
        val aero = b.madeIn(Brewer.Aeropress, Profile.defaults, pours); assertEquals(free, aero.profile); assertEquals("back again", b, aero.madeIn(Brewer.V60, Profile.defaults, pours)); assertEquals(pours, b.madeIn(Brewer.Deep27, Profile.defaults, null).profile)
        assertEquals(b, b.ground(Grinder.Ode2, 40, Library())); assertEquals(18, b.ground(Grinder.C3Esp, 18, Library()).grind); assertEquals(Grinder.C40.scale.start, b.ground(Grinder.C40, null, Library()).grind)
        assertEquals("starts at what was wanted", 60, b.mixed(0).mixed); assertEquals(200, b.mixed(500).mixed); assertEquals(93, b.heated(0).kettle); assertEquals(100, b.heated(50).kettle); assertEquals(Grinder.Ode2.scale.range.last, b.turned(999).grind)
    }
    @Test fun `the same name, processed in another way`() { val name = "The Fermentation Project"; fun lib(vararg c: Coffee) = Library(c.map { CoffeeView(it, emptyList(), emptyList()) })
        fun read(details: String, process: String = "", n: String = name) = mapOf(Info.Name to n, Info.Process to process, Info.ProcessDetails to details).filterValues { it.isNotEmpty() }
        val control = Coffee(1, name, processDetails = "Mechanically demucilaged, no fermentation"); val wild = Coffee(2, "$name, wild fermentation", processDetails = "Wild fermentation, 48 h"); val both = lib(control, wild)
        NewBag().form(read("Inoculated with Lactobacillus, 48 h"), both).let { assertEquals("its own coffee", "$name, inoculated with Lactobacillus", it["name"]); assertEquals(Add.Form, it.step); assertEquals("only once", it["name"], it.next(both, false)["name"]) }
        NewBag().form(read("Wild fermentation, 48 h"), both).let { assertEquals("this one is there already", wild.name, it["name"]); assertEquals(Add.Same, it.step); assertEquals(listOf(2L) to true, it.known(both).let { (l, sure) -> l.map { x -> x.coffee.id } to sure }) }
        NewBag().form(read(""), both).let { assertEquals("nobody says how: by the name, like before", name, it["name"]); assertTrue(it.known(both).second) }
        assertEquals("typed", "$name, wild fermentation", NewBag(mapOf("name" to name), day = 1, grams = 40).typed("processDetails", "Wild fermentation").next(lib(control), false)["name"]); assertEquals("$name, natural", NewBag().form(read("", "Natural"), lib(Coffee(1, name, process = "Washed")))["name"])
        // something in common: it's asked, and if it's another one it gets its own name
        val peach = lib(Coffee(1, name, processDetails = "Anaerobic, co-fermented with peach")); NewBag().form(read("Co-fermented with jasmine, anaerobic"), peach).let { assertEquals(name, it["name"]); assertEquals(Add.Same, it.step); assertFalse(it.known(peach).second); val o = it.another(peach); assertEquals("$name, co-fermented with jasmine", o["name"]); assertTrue(o.known(peach).first.isEmpty()) }
    }
    @Test fun `the steps of adding a bag`() {
        val n = NewBag(mapOf("name" to "Kenya"), day = 1, grams = 250); assertTrue(n.ready); val none = Library(); val one = Library(listOf(CoffeeView(kenya, emptyList(), emptyList())))
        assertEquals(Add.Tag, n.next(none, true).step); assertEquals("this phone can't read tags", Add.Form, n.next(none, false).step); assertEquals("it may be the one that's there", Add.Same, n.next(one, true).step); assertEquals(Add.Form, n.copy(tags = listOf("A", "B")).next(none, true).step); assertEquals(1, n.copy(tags = listOf("A", "B")).next(none, true).tags.size)
        assertNull(n.back(0)); assertEquals(Add.Same, n.copy(same = 1).back(0)!!.step); val t = n.copy(step = Add.Tag, bags = 3, tags = listOf("A", null)); assertEquals(listOf("A"), t.back(1)!!.tags); assertEquals(Add.Form, t.back(2)!!.step); assertEquals(Add.Form, n.copy(step = Add.Weight).back(0)!!.step)
        assertEquals(Add.Same, NewBag().form(mapOf(Info.Name to "Kenya"), one).step); assertEquals(Add.Form, NewBag().form(mapOf(Info.Name to "Peru Cajamarca"), one).step)
    }
    @Test fun `words to choose from`() { val l = listOf(TasteWord(1, "Sour", archived = true), TasteWord(2, "Dry"), TasteWord(3, "Flat", archived = true)); assertEquals(listOf(2L), l.offered(emptyList()).map { it.id }); assertEquals("archived ones last", listOf(2L, 1L), l.offered(listOf(1)).map { it.id }) }
    @Test fun `an order's total`() {
        fun p(price: Price?) = Purchase(tenths = 2500, bags = 2, price = price)
        val z = Price(5000, "PLN", 0)
        assertEquals(200.0, Order(day, "", listOf(p(z), p(z))).total("PLN")!!, 0.0); assertNull("one thing is its own total", Order(day, "", listOf(p(z))).total("PLN")); assertNull("not every price is known", Order(day, "", listOf(p(z), p(null))).total("PLN")) }
}
