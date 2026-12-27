package coffee.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class MoneyTest {
    private val day = LocalDate.of(2026, 12, 27)

    @Test fun `prices however they're written`() = mapOf("72,00 zł" to "72 PLN", "72.5 PLN" to "72.50 PLN", "€18.50" to "18.50 EUR", "18,50 EUR" to "18.50 EUR", "1 250,00 Kč" to "1250 CZK", "1,250.50 USD" to "1250.50 USD", "1.250 HUF" to "1250 HUF", "£9.95" to "9.95 GBP", "0.05 EUR" to "0.05 EUR", "7, PLN" to "7 PLN", "140 SEK" to "140 SEK",
        "72" to null, "zł" to null, "0 PLN" to null, "" to null, "99999999999 PLN" to null, "12 XYZ" to null).forEach { (s, v) -> assertEquals(s, v, Money.read(s)) }
    @Test fun `finding a currency while typing`() { fun found(s: String) = Money.names.keys.filter { Money.finds(it, s) }
        listOf("zloty", "Złoty", "pln", "zł", " pl ").forEach { assertEquals(it, listOf("PLN"), found(it)) }; assertEquals(listOf("CZK"), found("kč")); assertEquals(listOf("GBP"), found("£")); assertEquals(listOf("EUR"), found("€")); assertEquals(listOf("USD"), found("$")); assertEquals(listOf("CZK", "DKK", "SEK", "NOK", "ISK").toSet(), (found("kron") + found("korun")).toSet()); assertEquals(Money.names.keys.toList(), found(" ")); assertEquals(emptyList<String>(), found("xyz")) }
    @Test fun `converted at the rate of its day, and only then`() {
        val p = Price.of("18.50 EUR", day)!!; assertNull(p.inside("PLN")); assertEquals("74 €/kg", p.perKg(2500, "PLN")); val c = p.copy(to = "PLN", rate = 4.4243)
        assertEquals(81.85, c.inside("PLN")!!, .01); assertEquals("327 zł/kg", c.perKg(2500, "PLN")); assertNull("another currency was picked", c.inside("CZK")); assertEquals(18.5, c.inside("EUR")!!, 0.0); assertEquals("288 zł/kg", Price.of("72 PLN", day)!!.perKg(2500, "PLN"))
    }
    @Test fun `correcting the amount keeps the rate, another currency doesn't`() { val c = Price(1850, "EUR", day.toEpochDay(), "PLN", 4.4); assertEquals(4.4, c.with("19 EUR", day.plusDays(3))!!.rate, 0.0); assertEquals(Price(8000, "PLN", day.toEpochDay()), c.with("80 PLN", day)); assertNull(c.with("", day)) }
    @Test fun `a shop's price is for the size it sells`() { val page = mapOf(Info.Weight to "250", Info.Price to "72 PLN"); assertEquals("72 PLN", page.priceFor(250, page)); assertEquals("72 PLN", page.priceFor(0, page)); assertNull(page.priceFor(1000, page)); assertEquals("72 PLN", page.priceFor(1000, mapOf(Info.Price to "72 PLN"))) }
    @Test fun `the model can't make one up`() { fun got(value: String, quote: String, line: String) = checked(mapOf(Info.Price to Told(value, quote)), Ask.of(day, Site("https://a.example", lines = listOf(line)), emptyList()))[Info.Price]
        assertEquals("72 PLN", got("72.00 PLN", "72,00 zł", "Cena: 72,00 zł")); assertEquals("18.50 EUR", got("18.5 EUR", "€18.50", "Now €18.50")); assertEquals("18.50 EUR", got("18.50 EUR", "€18.5", "Now €18.5")); assertEquals("1250 CZK", got("1250 CZK", "1 250 Kč", "1 250 Kč")); assertNull(got("64 PLN", "72,00 zł", "Cena: 72,00 zł")); assertNull(got("72", "72,00 zł", "Cena: 72,00 zł"))
        assertNull("two numbers that have nothing to do with each other", got("75.17 PLN", "75 zł", "75 zł, 17 g")); assertEquals("75.17 PLN", got("75.17 PLN", "75.17", "250 g \"price\":\"75.17\",\"priceCurrency\":\"PLN\"")) }
}
