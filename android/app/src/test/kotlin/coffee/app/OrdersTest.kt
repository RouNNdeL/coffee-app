package coffee.app

import coffee.app.data.*
import coffee.core.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class OrdersTest {
    private fun d(day: Int, month: Int = 12): LocalDate = LocalDate.of(2026, month, day)
    private fun p(id: Long, bought: LocalDate?, shop: String = "", roasted: LocalDate? = null, price: Price? = null, bags: Int = 1, tenths: Int = 2500) = Purchase(id, id, tenths, bags, roasted, bought, price, shop)
    private fun zl(x: Int) = Price(x * 100, "PLN", 0)

    @Test fun `one shop on one day is one order`() {
        val o = listOf(p(1, d(3), "Kofio"), p(2, d(20), "Kofio"), p(3, d(3), "Kofio"), p(4, d(3), "HAYB"), p(5, null), p(6, null, "Kofio", d(5)), p(7, d(3))).orders()
        assertEquals(listOf(d(20), d(5), d(3), d(3), d(3), null), o.map { it.day })
        assertEquals(listOf(listOf(2L), listOf(6L), listOf(7L), listOf(4L), listOf(3L, 1L), listOf(5L)), o.map { x -> x.items.map { it.id } }); assertEquals(listOf("Kofio", "Kofio", "", "HAYB", "Kofio", ""), o.map { it.shop })
    }
    @Test fun `every bag is paid for`() {
        val l = listOf(p(1, d(1), price = zl(70), bags = 2), p(2, d(1), price = zl(100), tenths = 5000), p(3, d(1)))
        assertEquals(240.0, l.paid("PLN")!!, .001); assertEquals(12500, l.tenths); assertEquals("the one without a price isn't in the average", 240.0, l.perKg("PLN")!!, .001)
    }
    @Test fun `what isn't converted yet isn't added up`() {
        val eur = Price(1000, "EUR", 0); assertNull(listOf(p(1, d(1), price = eur)).paid("PLN")); assertNull(listOf(p(1, d(1), price = eur)).perKg("PLN")); assertNull(emptyList<Purchase>().paid("PLN"))
        assertEquals(50.0, listOf(p(1, d(1), price = eur), p(2, d(1), price = zl(50))).paid("PLN")!!, .001); assertEquals(43.0, listOf(p(1, d(1), price = eur.copy(to = "PLN", rate = 4.3))).paid("PLN")!!, .001)
    }
}
