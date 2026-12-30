package coffee.app.data

import coffee.core.*
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** Everything that can be set, for whoever this phone belongs to. It's kept in three places: [Shared] by all, on the [Person], and on the [Phone]. */
data class Settings(
    val brewers: List<Brewer> = listOf(Brewer.V60, Brewer.Deep27), val grinders: List<Grinder> = listOf(Grinder.Ode2, Grinder.C3Esp),
    val extraG: Int = 10, val reminderMin: Int? = 10,
    val scale: String? = null, val thermometer: String? = null,
    /** Strength of the water mixed last. */
    val lastMix: Int? = null,
    /** Pages move when they change. */
    val motion: Boolean = true,
    /** What costs are shown in. */
    val currency: String = "PLN",
    /** A month costs what everyone drank, or only the own brews. */
    val everyone: Boolean = true,
    /** How warm coffee is when it's ready to drink. */
    val drink: Int = 60,
) {
    constructor(s: Shared, p: Person, f: Phone) : this(s.brewers, s.grinders, s.extraG, p.reminderMin, f.scale, f.thermometer, s.lastMix, p.motion, s.currency, p.everyone, f.drink)
    val shared get() = Shared(brewers, grinders, extraG, lastMix, currency)
}
@Serializable data class Shared(val brewers: List<Brewer> = listOf(Brewer.V60, Brewer.Deep27), val grinders: List<Grinder> = listOf(Grinder.Ode2, Grinder.C3Esp), val extraG: Int = 10, val lastMix: Int? = null, val currency: String = "PLN")
/** Never leaves the phone: whose it is, once that was asked, when it says that coffee has cooled down, and where it found the scale and the thermometer. */
@Serializable data class Phone(val me: Long? = null, /** A coffee that ran out here, to ask about. */ val asks: Long? = null, val scale: String? = null, val thermometer: String? = null, val drink: Int = 60)

/** This brew the way [who] knows it, with their own rating. Null if they had nothing to do with it. */
fun BrewRow.seenBy(who: Long, reviews: List<Review>): BrewRow? = if (by == who) this else reviews.find { it.person == who }?.let { copy(rating = it.rating, words = it.words, note = it.note) }

/** Grams. */
private const val LOW = 20
/** One coffee with everything that belongs to it. [large]: the open bag used or tapped last. */
data class CoffeeView(val coffee: Coffee, val bags: List<Bag>, /** The ones of whoever looks at it. */ val brews: List<BrewRow>, /** The newest first. */ val purchases: List<Purchase> = emptyList(), /** Everyone's. */ val all: List<BrewRow> = brews, /** Would [Library.who] buy it again? */ val again: Again? = null) {
    val open = bags.filter { it.emptied == null && !it.isFrozen }.sortedByDescending { it.lastUsed }
    val frozen = bags.filter { it.emptied == null && it.isFrozen }
    val large get() = open.firstOrNull()
    /** What it mainly tastes of. */
    val group get() = coffee.main
    /** How much of the large bag is left, up to 1. */
    val level get() = large?.let { if (it.startTenths > 0) (it.leftTenths.toFloat() / it.startTenths).coerceIn(0f, 1f) else 0f }
    /** The large bag is nearly empty: hardly enough for one more brew. */
    val low get() = large.let { it != null && it.shownLeft < LOW }
    val others get() = open.drop(1)
    /** Out of the freezer and not empty yet, by the scale. */
    val filled get() = open.filter { it.leftTenths > 0 }
    /** The day the last bag was emptied. Null: there's still some, or never was. */
    val finished get() = if (archived) bags.mapNotNull { it.emptied }.maxOrNull() else null
    val last get() = brews.firstOrNull()
    val leftTenths get() = (open + frozen).sumOf { it.leftTenths.coerceAtLeast(0) }
    val totalG get() = wholeGrams(leftTenths)
    val count get() = open.size + frozen.size
    /** The bag emptied last, for undoing it. */
    val lastEmptied get() = bags.filter { it.emptied != null }.maxByOrNull { it.lastUsed }
    val latestGreat get() = brews.firstOrNull { it.rating == Rating.Great }
    val archived get() = open.isEmpty() && frozen.isEmpty()
    /** The bag this coffee is about: the large one, or while it's only in the freezer the oldest there. */
    val main get() = large ?: frozen.minByOrNull { it.id }
    /** The purchase the coffee's page is about: the one its bag is from. */
    val purchase get() = (main ?: bags.maxByOrNull { it.id })?.let { b -> purchases.find { it.id == b.purchase } }
    val look get() = coffee.look(purchases.map { it.website }.filter { it.isNotEmpty() }.toSet())
}

fun List<Opinion>?.by(who: Long) = this?.find { it.person == who }?.again

/** Everything in the app at one moment, as [who] sees it. It's one household's coffee, so it all fits in memory. */
data class Library(val coffees: List<CoffeeView> = emptyList(), /** Made by [who], or joined. */ val brews: List<BrewRow> = emptyList(), val profiles: List<Profile> = emptyList(), val settings: Settings = Settings(), /** In their order, the archived ones too. */ val words: List<TasteWord> = emptyList(), private val draws: Map<Long, List<DrawRow>> = emptyMap(), val loaded: Boolean = false,
    /** Everyone's brews, rated by who made them. */ val all: List<BrewRow> = brews, private val reviews: Map<Long, List<Review>> = emptyMap(), private val opinions: Map<Long, List<Opinion>> = emptyMap(), /** The coffee that ran out on this phone, until it was asked about. */ val asks: Long? = null, val people: List<Person> = emptyList(), val who: Long = Person.FIRST, /** Nobody said yet whose phone this is. */ val nobody: Boolean = true) {
    private val byId = coffees.associateBy { it.coffee.id }
    fun coffee(id: Long) = byId[id]
    fun person(id: Long) = people.find { it.id == id }
    fun name(id: Long) = person(id)?.name.orEmpty()
    /** The others in the household, whoever brewed last first. */
    val others get() = people.filter { it.id != who && it.name.isNotEmpty() }.let { l -> val last = all.groupBy { it.by }.mapValues { (_, b) -> b.maxOf { it.at } }; l.sortedWith(compareByDescending<Person> { last[it.id] ?: 0 }.thenBy { it.name }) }
    fun seenBy(p: Long): Library { val b = brewsOf(p); val by = b.groupBy { it.coffeeId }; return copy(coffees = coffees.map { it.copy(brews = by[it.coffee.id].orEmpty(), again = opinions[it.coffee.id].by(p)) }, brews = b, who = p) }
    private fun brewsOf(p: Long) = all.mapNotNull { it.seenBy(p, reviews[it.id].orEmpty()) }
    /** What everyone but [but] thinks of this brew, who made it first. */
    fun opinions(brew: Long, but: Long): List<Review> { val b = all.find { it.id == brew } ?: return emptyList(); return (listOfNotNull(b.rating?.let { Review(b.id, b.by, it, b.words, b.note) }) + reviews[brew].orEmpty()).filter { it.person != but } }
    fun bag(id: Long) = coffees.firstNotNullOfOrNull { c -> c.bags.find { it.id == id } }
    /** The ones that could be the same coffee as [l], the one used last first. */
    fun like(l: Look) = coffees.filter { it.look.like(l) }.sortedByDescending(::used)
    val purchases by lazy { coffees.flatMap { it.purchases } }
    /** Where coffee was bought, the usual shops first. */
    val shops get() = purchases.map { it.shop }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    /** The roaster as it's written on the coffees from before. */
    fun roaster(name: String) = roasters.find { plain(it) == plain(name.trim()) } ?: name
    /** Whose page it is, called the way it was the last time. Only to suggest it: the coffee can be from somewhere else. */
    fun shop(url: String, roaster: String) = if (url.isEmpty()) "" else shopOf(url, roaster, purchases.sortedBy { it.id }.filter { it.shop.isNotEmpty() && it.website.isNotEmpty() }.associate { host(it.website) to it.shop })
    fun named(name: String) = coffees.find { it.coffee.name.equals(name.trim(), true) }
    private fun used(c: CoffeeView) = maxOf(c.brews.firstOrNull()?.at ?: 0, c.bags.maxOfOrNull { it.lastUsed } ?: 0)
    val roasters get() = had(Info.Roaster, "")
    /** What the coffees have there, the most used first. Every roaster, of the rest a few. */
    fun had(i: Info, country: String): List<String> = coffees.filter { i != Info.Region || country.isEmpty() || it.coffee.country == country }.flatMap { v -> if (i == Info.Variety) v.coffee.variety else listOf(v.coffee.fact(i)) }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.let { if (i == Info.Roaster) it else it.take(8) }
    val open get() = coffees.filter { it.open.isNotEmpty() }.sortedByDescending(::used)
    val frozenOnly get() = coffees.filter { it.open.isEmpty() && it.frozen.isNotEmpty() }.sortedByDescending(::used)
    /** The coffee brewed last, large on the first page. Without any brews it's the one used last. */
    val latest get() = (open + frozenOnly).let { l -> l.filter { it.brews.isNotEmpty() }.maxByOrNull { it.brews.first().at } ?: l.firstOrNull() }
    /** The coffee to ask about now: it ran out, and the [last] brew was drunk, so that one has its rating or was put away. */
    fun ranOut(last: BrewRow?) = asks?.let(::coffee)?.takeIf { it.archived && it.again == null && (last == null || last.rating != null) }
    /** All the coffee there is. */
    val leftTenths get() = coffees.sumOf { it.leftTenths }
    val archive get() = coffees.filter { it.archived && it.bags.isNotEmpty() }.sortedByDescending { c -> c.bags.maxOf { it.emptied ?: LocalDate.MIN } }

    private val bought by lazy { coffees.flatMap { v -> val p = v.purchases.associateBy { it.id }; v.bags.mapNotNull { b -> p[b.purchase]?.let { b.id to it } } }.toMap() }
    /** How much there was of each purchase. If more was drunk than bought, the roaster had put in more. */
    private val whole by lazy { val drunk = draws.values.flatten().groupBy { bought[it.bagId]?.id }.mapValues { (_, l) -> l.sumOf { it.tenths } }; purchases.associate { it.id to maxOf(it.tenths * it.bags, drunk[it.id] ?: 0) } }
    /** The brews made from this purchase, or from two and mostly from this one. */
    fun brewsOf(p: Purchase) = coffee(p.coffeeId)?.all.orEmpty().filter { b -> draws[b.id]?.maxByOrNull { it.tenths }?.let { bought[it.bagId]?.id } == p.id }
    /** What the beans of these brews cost, for the ones with a known price. Null if that's none of them. */
    fun cost(l: List<BrewRow>): Double? = l.flatMap { draws[it.id].orEmpty() }.mapNotNull { d -> val p = bought[d.bagId]; val all = whole[p?.id] ?: 0; p?.price?.inside(settings.currency)?.takeIf { all > 0 }?.let { it * p.bags * d.tenths / all } }.takeIf { it.isNotEmpty() }?.sum()

    fun past() = brews.past()
    /** To pick from for this brewer. The one [now] is there even if it isn't in the settings any more. */
    fun choices(b: Brewer, now: Profile) = (if (profiles.any { it.id == now.id }) profiles else profiles + now).filter { it.fits(b) }
    private fun List<BrewRow>.past() = mapNotNull { b -> byId[b.coffeeId]?.let { Past(b.coffeeId, it.coffee.name, b.at, b.brewer, b.grinder, b.profile.id, b.grind, b.strength, b.target, b.rating) } }
    /** From the own brews. For a coffee that has none, from what others made of it. */
    fun start(coffeeId: Long, brewer: Brewer? = null, grinder: Grinder? = null) =
        startFor(coffeeId, brews.filter { it.by == who }.let { own -> if (own.any { it.coffeeId == coffeeId }) own else own + coffee(coffeeId)?.all.orEmpty() }.past(), settings.brewers, settings.grinders, profiles, brewer, grinder)
}
