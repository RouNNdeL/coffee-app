package coffee.app.data

import coffee.core.*
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable data class Settings(
    val brewers: List<Brewer> = listOf(Brewer.V60, Brewer.Deep27), val grinders: List<Grinder> = listOf(Grinder.Ode2, Grinder.C3Esp),
    val extraG: Int = 10, val reminderMin: Int? = 10,
    val scale: String? = null, val thermometer: String? = null,
    /** Strength of the water mixed last. */
    val lastMix: Int? = null,
    /** Pages move when they change. */
    val motion: Boolean = true,
    /** What costs are shown in. */
    val currency: String = "PLN",
)

/** One coffee with everything that belongs to it. [large]: the open bag used or tapped last. */
data class CoffeeView(val coffee: Coffee, val bags: List<Bag>, val brews: List<BrewRow>, /** The newest first. */ val purchases: List<Purchase> = emptyList()) {
    val open = bags.filter { it.emptied == null && !it.isFrozen }.sortedByDescending { it.lastUsed }
    val frozen = bags.filter { it.emptied == null && it.isFrozen }
    val large get() = open.firstOrNull()
    val others get() = open.drop(1)
    val totalG get() = wholeGrams((open + frozen).sumOf { it.leftTenths.coerceAtLeast(0) })
    val count get() = open.size + frozen.size
    /** The bag emptied last, for undoing it. */
    val lastEmptied get() = bags.filter { it.emptied != null }.maxByOrNull { it.lastUsed }
    val latestGreat get() = brews.firstOrNull { it.rating == Rating.Great }
    val archived get() = open.isEmpty() && frozen.isEmpty()
    /** The bag this coffee is about: the large one, or while it's only in the freezer the oldest there. */
    val main get() = large ?: frozen.minByOrNull { it.id }
    /** The purchase the coffee's page is about: the one its bag is from. */
    val purchase get() = (main ?: bags.maxByOrNull { it.id })?.let { b -> purchases.find { it.id == b.purchase } }
    val look get() = Look(coffee.name, coffee.roaster, coffee.country, coffee.process, coffee.variety, purchases.map { it.website }.filter { it.isNotEmpty() }.toSet())
}

/** Everything in the app at one moment. It's one person's coffee, so it all fits in memory. */
data class Library(val coffees: List<CoffeeView> = emptyList(), val brews: List<BrewRow> = emptyList(), val profiles: List<Profile> = emptyList(), val settings: Settings = Settings(), /** In their order, the archived ones too. */ val words: List<TasteWord> = emptyList(), private val draws: Map<Long, List<DrawRow>> = emptyMap(), val loaded: Boolean = false) {
    private val byId = coffees.associateBy { it.coffee.id }
    fun coffee(id: Long) = byId[id]
    fun bag(id: Long) = coffees.firstNotNullOfOrNull { c -> c.bags.find { it.id == id } }
    /** The ones that could be the same coffee as [l], the one used last first. */
    fun like(l: Look) = coffees.filter { it.look.like(l) }.sortedByDescending(::used)
    private val purchases get() = coffees.flatMap { it.purchases }
    /** Where coffee was bought, the usual shops first. */
    val shops get() = purchases.map { it.shop }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    /** The roaster as it's written on the coffees from before. */
    fun roaster(name: String) = coffees.map { it.coffee.roaster }.filter { plain(it) == plain(name.trim()) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: name
    /** Whose page it is, called the way it was the last time. Only to suggest it: the coffee can be from somewhere else. */
    fun shop(url: String, roaster: String) = if (url.isEmpty()) "" else shopOf(url, roaster, purchases.sortedBy { it.id }.filter { it.shop.isNotEmpty() && it.website.isNotEmpty() }.associate { host(it.website) to it.shop })
    fun named(name: String) = coffees.find { it.coffee.name.equals(name.trim(), true) }
    private fun used(c: CoffeeView) = maxOf(c.brews.firstOrNull()?.at ?: 0, c.bags.maxOfOrNull { it.lastUsed } ?: 0)
    val open get() = coffees.filter { it.open.isNotEmpty() }.sortedByDescending(::used)
    val frozenOnly get() = coffees.filter { it.open.isEmpty() && it.frozen.isNotEmpty() }.sortedByDescending(::used)
    /** The coffee brewed last, large on the first page. Without any brews it's the one used last. */
    val latest get() = (open + frozenOnly).let { l -> l.filter { it.brews.isNotEmpty() }.maxByOrNull { it.brews.first().at } ?: l.firstOrNull() }
    val archive get() = coffees.filter { it.archived && it.bags.isNotEmpty() }.sortedByDescending { c -> c.bags.maxOf { it.emptied ?: LocalDate.MIN } }

    private val bought by lazy { coffees.flatMap { v -> val p = v.purchases.associateBy { it.id }; v.bags.mapNotNull { b -> p[b.purchase]?.let { b.id to it } } }.toMap() }
    /** How much there was of each purchase. If more was drunk than bought, the roaster had put in more. */
    private val whole by lazy { val drunk = draws.values.flatten().groupBy { bought[it.bagId]?.id }.mapValues { (_, l) -> l.sumOf { it.tenths } }; purchases.associate { it.id to maxOf(it.tenths * it.bags, drunk[it.id] ?: 0) } }
    /** The brews made from this purchase, or from two and mostly from this one. */
    fun brewsOf(p: Purchase) = coffee(p.coffeeId)?.brews.orEmpty().filter { b -> draws[b.id]?.maxByOrNull { it.tenths }?.let { bought[it.bagId]?.id } == p.id }
    /** What the beans of these brews cost, for the ones with a known price. Null if that's none of them. */
    fun cost(l: List<BrewRow>): Double? = l.flatMap { draws[it.id].orEmpty() }.mapNotNull { d -> val p = bought[d.bagId]; val all = whole[p?.id] ?: 0; p?.price?.inside(settings.currency)?.takeIf { all > 0 }?.let { it * p.bags * d.tenths / all } }.takeIf { it.isNotEmpty() }?.sum()

    fun past() = brews.mapNotNull { b -> byId[b.coffeeId]?.let { Past(b.coffeeId, it.coffee.name, b.at, b.brewer, b.grinder, b.profile.id, b.grind, b.strength, b.target, b.rating) } }
    fun start(coffeeId: Long, brewer: Brewer? = null, grinder: Grinder? = null) =
        startFor(coffeeId, past(), settings.brewers, settings.grinders, profiles, brewer, grinder)
}
