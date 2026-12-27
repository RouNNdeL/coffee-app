package coffee.app.data

import java.time.LocalDate

/** What was bought in one shop on one day. */
data class Order(val day: LocalDate?, val shop: String, val items: List<Purchase>) {
    /** Only of several things, and if every price is known. */
    fun total(home: String) = items.takeIf { l -> l.size > 1 && l.all { it.price?.inside(home) != null } }?.paid(home)
}

/** When it was bought, or if nobody knows that, when it was roasted. */
val Purchase.at get() = bought ?: roasted
/** The newest first, the ones without any date last. */
fun List<Purchase>.orders(): List<Order> = sortedWith(compareByDescending<Purchase> { it.at ?: LocalDate.MIN }.thenByDescending { it.id })
    .groupBy { it.at to it.shop }.map { (k, l) -> Order(k.first, k.second, l) }

val List<Purchase>.tenths get() = sumOf { it.tenths * it.bags }
/** What they cost in [home], as far as it's known. */
fun List<Purchase>.paid(home: String): Double? = mapNotNull { p -> p.price?.inside(home)?.times(p.bags) }.takeIf { it.isNotEmpty() }?.sum()
/** For a kilogram, of the ones with a known price. */
fun List<Purchase>.perKg(home: String): Double? { val l = filter { it.tenths > 0 && it.price?.inside(home) != null }; return l.paid(home)?.let { it / l.tenths * 10_000 } }
