package coffee.app.data

import coffee.core.*
import java.time.*

// what the app says of brews: which day, which fit, what they cost and what changing one means

val BrewRow.date: LocalDate get() = dayOf(at)
/** Not rated, and older than yesterday: it can still be rated, but doesn't ask for it any more. */
fun BrewRow.letGo(today: LocalDate) = rating == null && date < today.minusDays(1)
val BrewRow.grindText get() = grinder.scale.text(grind)

data class Filters(val ratings: Set<Rating> = emptySet(), val brewers: Set<Brewer> = emptySet(), val grinders: Set<Grinder> = emptySet(), val countries: Set<String> = emptySet()) {
    fun fits(b: BrewRow, country: String) = (ratings.isEmpty() || b.rating in ratings) && (brewers.isEmpty() || b.brewer in brewers) && (grinders.isEmpty() || b.grinder in grinders) && (countries.isEmpty() || country in countries)
    val any get() = brewers.isNotEmpty() || grinders.isNotEmpty() || countries.isNotEmpty()
}
/** In it or out of it. */
fun <X> Set<X>.flip(x: X) = if (x in this) this - x else this + x
/** The brews that fit. */
fun Library.hits(f: Filters, l: List<BrewRow> = brews) = l.filter { f.fits(it, coffee(it.coffeeId)?.coffee?.country.orEmpty()) }
/** What the coffee for these brews of one month cost, for everyone who drank it unless only the own ones count. Null: nobody knows. */
fun Library.monthCost(f: Filters): (List<BrewRow>) -> Double? { if (!settings.everyone) return this::cost
    val own = brews.associateBy { it.id }; val months = hits(f, all.map { own[it.id] ?: it }).groupBy { YearMonth.from(it.date) }; return { l -> cost(months[YearMonth.from(l[0].date)].orEmpty()) } }

// it was made with something else than noted

/** [before]: the profile it had while it was still a pour over. It comes back with one. */
fun BrewRow.madeIn(b: Brewer, profiles: List<Profile>, before: Profile?) = copy(brewer = b, profile = if (b.pourOver && !brewer.pourOver && before != null) before else if (profile.fits(b)) profile else profiles.fitting(b))
/** [n]: the setting it had on it. Null: the usual one for this coffee. */
fun BrewRow.ground(g: Grinder, n: Int?, lib: Library) = if (g == grinder) this else copy(grinder = g, grind = n ?: lib.start(coffeeId, brewer, g)?.grind ?: g.scale.start)
/** One step at a time. What isn't known yet begins at what was wanted. */
fun BrewRow.turned(by: Int) = copy(grind = (grind + by).coerceIn(grinder.scale.range))
fun BrewRow.mixed(by: Int) = copy(mixed = ((mixed ?: strength) + by).coerceIn(Water.noted))
fun BrewRow.heated(by: Int) = copy(kettle = ((kettle ?: target) + by).coerceIn(Water.degrees))
