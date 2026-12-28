package coffee.core

import org.junit.Assert.*
import org.junit.Test

class SameTest {
    private val p02 = Look("Colombia Pink Bourbon P02", "The Naughty Dog", "Colombia", "Washed", listOf("Pink Bourbon"))
    private fun yes(a: Look, b: Look) { assertTrue("$b", a.like(b)); assertTrue("$a", b.like(a)) }
    private fun no(a: Look, b: Look) { assertFalse("$b", a.like(b)); assertFalse("$a", b.like(a)) }

    @Test fun `another shop writes it differently`() {
        yes(p02, Look("Pink Bourbon P02", "The naughty dog")); yes(p02, Look("PINK BOURBON P02 – Washed", "The Naughty Dog Roastery")); yes(p02, Look("Pink Bourbon P02")); yes(p02, p02.copy(process = "Double washed"))
        yes(Look("Kenya Kaguyu AA", "HAYB"), Look("Kaguyu AA Kenya", "Hayb")); yes(Look("Kenya Kaguyu AA", "HAYB"), Look("HAYB Kenya Kaguyu AA Filter", "Hayb"))
        // more of its name, but only from the same roaster
        yes(Look("Ethiopia Guji Shakiso", "North Pier"), Look("Guji Shakiso Lot 14", "North Pier")); no(Look("Ethiopia Guji Shakiso", "North Pier"), Look("Guji", "")); no(Look("Guji Shakiso", "North Pier"), Look("Guji Shakiso", "Other"))
    }
    @Test fun `something says it's another one`() {
        no(p02, p02.copy(name = "Pink Bourbon P03")); no(p02, p02.copy(country = "Peru")); no(p02, p02.copy(process = "Natural")); no(p02, p02.copy(variety = listOf("Caturra"))); no(Look("Ethiopia"), Look("Ethiopia")); no(Look("Kenya", "A"), Look("Kenya AA", "A"))
    }
    @Test fun `one coffee fermented in several ways is several coffees`() { val site = setOf("https://a.example/set"); fun of(details: String, process: String = "") = Look("The Fermentation Project", "A", process = process, details = details, sites = site)
        val four = listOf("Mechanically demucilaged, no fermentation", "Wild fermentation, 48 h", "Inoculated with Lactobacillus, 48 h", "Inoculated with Saccharomyces yeast, 48 h").map { of(it) }; four.forEach { a -> four.forEach { b -> if (a === b) assertEquals(true, a.processed(b)) else no(a, b) } }
        // the same thing in other words, or only one of them says it
        fun fits(want: Boolean?, a: Look, b: Look) { assertEquals("$a $b", want, a.processed(b)); assertEquals("$b $a", want, b.processed(a)) }
        fits(true, of("Co-fermented with jasmine", "Washed"), of("Jasmine co-ferment")); fits(true, of("Anaerobic, 72 h", "Honey"), of("", "Anaerobic honey")); fits(true, of("Wild fermentation"), of("Wild-fermented for two days")); fits(true, of("", "Washed"), of("Lactic", "Washed")); fits(true, of("Co-fermented"), of("Co-fermented with peach"))
        fits(false, of("Anaerobic", "Washed"), of("Anaerobic", "Natural")); fits(false, of("Co-fermented with jasmine"), of("Co-fermented with peach")); fits(null, of("Anaerobic, co-fermented with jasmine"), of("Anaerobic, co-fermented with peach"))
    }
    @Test fun `the same page`() { val a = p02.copy(sites = setOf("https://a.example/1")); yes(a, Look("Something", sites = setOf("https://a.example/1"))); no(a, Look("Something", sites = setOf("https://a.example/2"))); no(a, Look("Something", country = "Peru", sites = a.sites)) }

    @Test fun `whose page it is`() {
        assertEquals("HAYB", shopOf("https://haybcoffee.pl/produkt/kenya-kaguyu/", "HAYB")); assertEquals("Kofio", shopOf("https://www.kofio.co/coffee/x", "The Naughty Dog")); assertEquals("Coffee Desk", shopOf("https://coffee-desk.pl/x", "")); assertEquals("Name", shopOf("https://shop.name.co.uk/x", ""))
        assertEquals("the way it was called before", "Kofio Berlin", shopOf("https://kofio.co/y", "Kofio", mapOf("kofio.co" to "Kofio Berlin"))); assertEquals("", shopOf("", "HAYB")); assertEquals("", shopOf("nas", "HAYB"))
    }
}
