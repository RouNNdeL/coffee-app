package coffee.app.data

import coffee.core.*
import java.time.LocalDate

/** What was filled in by reading the bag or a website, so it can be undone. */
class Filled(val facts: Set<Info> = emptySet(), val website: Boolean = false) {
    /** What was changed by hand since isn't undone any more. */
    fun without(old: Coffee, new: Coffee) = Filled(facts.filter { it !in Info.COFFEE || new.fact(it) == old.fact(it) }.toSet(), website)
    fun undo(c: Coffee) = facts.fold(if (Info.MainTaste in facts) c.copy(placed = emptyMap()) else c) { x, i -> x.with(i, "") }
    fun undo(p: Purchase) = p.copy(roasted = p.roasted.takeIf { Info.Date !in facts }, price = p.price.takeIf { Info.Price !in facts }, harvest = if (Info.Harvest in facts) "" else p.harvest, website = if (website) "" else p.website)
}
/** The coffee and its [purchase] with what was missing. [purchase] null: nothing to change there. */
class FilledIn(val coffee: Coffee, val purchase: ((Purchase) -> Purchase)?, val filled: Filled)

/** What's there already stays. [web]: what a website said, [bag]: what's on the bag itself, [found]: both. [page]: the website's address. [before]: what was filled in earlier. */
fun fillIn(c: Coffee, paid: Purchase?, found: Map<Info, String>, web: Map<Info, String>, bag: Map<Info, String>, page: String?, before: Filled?, today: LocalDate): FilledIn {
    val n = c.filled(found); val new = Info.entries.filter { c.fact(it).isEmpty() && n.fact(it).isNotEmpty() }.toMutableSet(); var site = false; val changes = mutableListOf<(Purchase) -> Purchase>()
    if (paid != null) { fun open(i: Info, empty: Boolean) = empty && i !in before?.facts.orEmpty()
        // the shop's page says when what it sells now was roasted, that needn't be what was bought back then
        val d = found[Info.Date]?.let(LocalDate::parse)?.takeIf { bag[Info.Date] != null || page == null || paid.bought != null && it <= paid.bought }; val h = found[Info.Harvest]; val cost = found.priceFor(wholeGrams(paid.tenths), web); val url = page?.let(::kept).orEmpty()
        if (d != null && open(Info.Date, paid.roasted == null)) { new += Info.Date; changes += { it.copy(roasted = d) } }; if (h != null && open(Info.Harvest, paid.harvest.isEmpty())) { new += Info.Harvest; changes += { it.harvested(h) } }
        if (cost != null && open(Info.Price, paid.price == null)) { new += Info.Price; changes += { it.priced(cost, today) } }; if (url.isNotEmpty() && paid.website.isEmpty()) { site = true; changes += { it.copy(website = url) } }
    }
    return FilledIn(n, if (changes.isEmpty()) null else ({ p -> changes.fold(p) { x, f -> f(x) } }), Filled(before?.facts.orEmpty() + new, before?.website == true || site))
}
