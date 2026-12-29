package coffee.app.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.*

/**
 * What two phones changed since [was], the last copy both had. [my] is this phone's, [there] what the server has now.
 * A field changed on one side is taken from there, one changed on both from [my]. What's gone on either side is gone, unless something new belongs to it.
 */
fun merge(was: Copy, my: Copy, there: Copy): Copy {
    fun <T> all(l: (Copy) -> List<T>, key: (T) -> Any, both: (T?, T, T) -> T): List<T> {
        val a = l(was).associateBy(key); val b = l(my).associateBy(key); val c = l(there).associateBy(key)
        return (c.keys + b.keys).mapNotNull { k -> val x = a[k]; val y = b[k]; val z = c[k]
            when { y == null -> z.takeIf { x == null }; z == null -> y.takeIf { x == null }; y == z || z == x -> y; y == x -> z; else -> both(x, y, z) } }
    }
    fun <T> fields(s: KSerializer<T>): (T?, T, T) -> T = { x, y, z -> json.decodeFromJsonElement(s, one(x?.let { json.encodeToJsonElement(s, it) }, json.encodeToJsonElement(s, y), json.encodeToJsonElement(s, z))) }
    /** Both took something off, or added something: both count. */
    fun sum(x: Int?, y: Int, z: Int) = if (x == null) maxOf(y, z) else z + y - x

    // the same word typed on two phones is one word
    val every = all(Copy::words, { it.id }, fields(TasteWord.serializer())); val twins = every.groupBy { it.name.lowercase() }.values.flatMap { l -> val stays = l.minBy { it.id }; l.filter { it !== stays }.map { it.id to stays.id } }.toMap()
    fun List<Long>.known() = map { twins[it] ?: it }.distinct()
    val brews = all(Copy::brews, { it.id }, fields(BrewRow.serializer())).map { b -> b.copy(words = b.words.known()) }; val kept = brews.map { it.id }.toSet()
    val draws = all(Copy::draws, { it.brewId to it.bagId }) { _, y, _ -> y }.filter { it.brewId in kept }
    /** With the ones that are gone but still [needed]. */
    fun <T> List<T>.with(needed: Iterable<Long>, l: (Copy) -> List<T>, id: (T) -> Long): List<T> { val missing = needed.toSet() - map(id).toSet(); return if (missing.isEmpty()) this else this + (l(there) + l(my) + l(was)).filter { id(it) in missing }.distinctBy(id) }
    val bags = all(Copy::bags, { it.id }) { x, y, z -> fields(BagRow.serializer())(x, y, z).copy(usedTenths = sum(x?.usedTenths, y.usedTenths, z.usedTenths).coerceAtLeast(0), lastUsed = maxOf(y.lastUsed, z.lastUsed)) }.with(draws.map { it.bagId }, Copy::bags) { it.id }
    val purchases = all(Copy::purchases, { it.id }) { x, y, z -> fields(Purchase.serializer())(x, y, z).copy(bags = sum(x?.bags, y.bags, z.bags).coerceAtLeast(1)) }.with(bags.map { it.purchaseId }, Copy::purchases) { it.id }
    // a tag is on one bag only: the one it was given to last
    val tags = bags.filter { it.tag != null }.groupBy { it.tag }.values.filter { it.size > 1 }.flatMap { l -> l.sortedByDescending { it.lastUsed }.drop(1) }.map { it.id }.toSet()
    val coffees = all(Copy::coffees, { it.id }, fields(Coffee.serializer())).with(brews.map { it.coffeeId } + purchases.map { it.coffeeId }, Copy::coffees) { it.id }; val here = coffees.map { it.id }.toSet()
    return Copy(
        coffees = coffees,
        purchases = purchases, bags = bags.map { if (it.id in tags) it.copy(tag = null) else it }, brews = brews, draws = draws,
        profiles = all(Copy::profiles, { it.id }, fields(ProfileRow.serializer())).ifEmpty { there.profiles }, words = every.filter { it.id !in twins },
        settings = all(Copy::settings, { it.name }) { x, y, z -> val o = { r: SettingRow -> json.parseToJsonElement(r.value) }; y.copy(value = one(x?.let(o), o(y), o(z)).toString()) },
        records = all(Copy::records, { it.brewId }) { _, y, _ -> y }.filter { it.brewId in kept },
        people = all(Copy::people, { it.id }, fields(Person.serializer())), reviews = all(Copy::reviews, { it.brewId to it.person }, fields(Review.serializer())).filter { it.brewId in kept }.map { it.copy(words = it.words.known()) },
        opinions = all(Copy::opinions, { it.coffeeId to it.person }, fields(Opinion.serializer())).filter { it.coffeeId in here }, past = there.past,
    )
}
/** Field by field: [y] where it differs from [x], everything else from [z]. A field that's missing counts as a change too. */
private fun one(x: JsonElement?, y: JsonElement, z: JsonElement): JsonElement { val a = x?.jsonObject.orEmpty(); val b = y.jsonObject; val c = z.jsonObject
    return JsonObject((c.keys + b.keys).mapNotNull { k -> (if (b[k] != a[k]) b[k] else c[k])?.let { k to it } }.toMap()) }
