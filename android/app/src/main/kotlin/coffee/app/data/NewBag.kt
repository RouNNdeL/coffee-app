package coffee.app.data

import coffee.core.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** The steps of adding bags. [Same]: this coffee may be there already. */
enum class Add { Scan, Link, Web, Form, Weight, Same, Tag }
/** What's known so far about bags that were just bought. [day]: when it was roasted. */
@Serializable data class NewBag(val coffee: Map<String, String> = emptyMap(), val decaf: Boolean = false, val day: Long? = null, val noDay: Boolean = false, val grams: Int = 0, val same: Long? = null, /** Looked at the ones much alike: it's none of them. */ val other: Boolean = false, val bags: Int = 1, /** Of the bags so far, null for none. */ val tags: List<String?> = emptyList(), val step: Add = Add.Form, val mine: Set<String> = emptySet(), /** Where its notes belong on the flavor wheel. */ val placed: String = "", /** From the shop's page. */ val web: Map<Info, String> = emptyMap(), val link: String? = null, /** The page that was opened in the end. */ val page: String = "", /** "72.50 PLN" */ val price: String = "", /** For a price that isn't typed yet. Empty: the one from the settings. */ val currency: String = "", /** Null: today. */ val bought: Long? = null, val shop: String = "") {
    fun with(found: Map<Info, String>): NewBag { fun open(k: String) = k !in mine
        val g = if (open("grams")) found[Info.Weight]?.toInt() ?: grams else grams
        return copy(price = if (open("price")) found.priceFor(g, web) ?: price else price, placed = found[Info.MainTaste]?.takeIf { TasteGroup.placed(it).isNotEmpty() } ?: placed, coffee = coffee + found.mapNotNull { (i, v) -> KEYS[i]?.takeIf(::open)?.let { it to if (i == Info.MainTaste) Facts.shown(i, v) else v } }, decaf = if (open("decaf")) Info.Decaf in found || decaf else decaf,
            day = if (open("day")) found[Info.Date]?.let { LocalDate.parse(it).toEpochDay() } ?: day else day, grams = g)
    }
    /** The weight was picked. The price of another size is no longer right. */
    fun weighing(g: Int) = copy(grams = g, step = Add.Form, mine = mine + "grams", price = if ("price" in mine) price else mapOf(Info.Price to price).priceFor(g, web).orEmpty())
    fun paidIn(c: String) = if (price.isEmpty()) copy(currency = c) else copy(currency = c, price = "${price.substringBefore(' ')} $c", mine = mine + "price")
    /** For another page: only what was typed stays. */
    fun fresh() = copy(web = emptyMap(), placed = "", coffee = coffee.filterKeys { it in mine }, decaf = decaf && "decaf" in mine, price = if ("price" in mine) price else "")
    /** A roaster that was read is written like before. */
    fun spelled(lib: Library) = if ("roaster" in mine || this["roaster"].isEmpty()) this else copy(coffee = coffee + ("roaster" to lib.roaster(this["roaster"])))
    fun typed(k: String, v: String) = copy(coffee = coffee + (k to v), mine = mine + k)
    operator fun get(k: String) = coffee[k].orEmpty()
    val ready get() = this["name"].isNotBlank() && (day != null || noDay) && grams > 0
    fun toCoffee() = KEYS.entries.fold(Coffee(name = this["name"].trim(), decaf = decaf, placed = TasteGroup.placed(placed))) { c, (i, k) -> if (i == Info.MainTaste && placed.isNotEmpty() && k !in mine) c else c.with(i, this[k]) }
    fun toPurchase() = Purchase(tenths = grams * 10, bags = bags, roasted = day?.let(LocalDate::ofEpochDay), bought = bought?.let(LocalDate::ofEpochDay), shop = shop, website = page).harvested(this["harvest"])
    val facts get() = KEYS.entries.associate { (i, k) -> i to this[k] }.plus(listOfNotNull(placed.ifEmpty { null }?.let { Info.MainTaste to it })).filter { it.key != Info.Name && it.value.isNotEmpty() }
    private val look get() = toCoffee().look(setOf(page) - "")
    /** One with this name that was processed in another way is another coffee: its name says what's different, so nobody mixes them up. */
    private fun apart(lib: Library): NewBag { val how = this["processDetails"].substringBefore(',').inside().ifEmpty { this["process"].lowercase() }; val name = this["name"].trim(); val there = lib.named(name)
        val fits = if (same != null || there == null || how.isEmpty() || plain(how) in plain(name)) true else there.look.processed(look)
        return if (fits == false || fits == null && other) copy(coffee = coffee + ("name" to "$name, $how")) else this }
    /** It's none of the ones it could have been. */
    fun another(lib: Library) = copy(other = true, step = Add.Form).apart(lib)
    /** The coffees this could be, with whether it's sure because of the name. */
    fun known(lib: Library): Pair<List<CoffeeView>, Boolean> = if (same != null) emptyList<CoffeeView>() to false else lib.named(this["name"])?.let { listOf(it) to (other || it.look.processed(look) != null) } ?: ((if (other) emptyList() else lib.like(look).take(4)) to false)
    /** The step before. Null: out of here. [first]: the tags it began with. */
    fun back(first: Int) = when { step == Add.Form && same != null -> copy(same = null, step = Add.Same); step == Add.Form -> null; step == Add.Tag && tags.size > first -> copy(tags = tags.dropLast(1)); else -> copy(step = Add.Form) }
    /** The form is done: maybe it's one that's there already, then the tags. Still on the form if there's nothing more to ask. */
    fun next(lib: Library, nfc: Boolean): NewBag { val x = apart(lib).run { copy(tags = tags.take(bags)) }; return if (x.known(lib).first.isNotEmpty()) x.copy(step = Add.Same) else if (x.tags.size == bags || !nfc) x else x.copy(step = Add.Tag) }
    /** On to the form with all that's [found] by now. First, if it looks like one that was there before, whether it's that one. */
    fun form(found: Map<Info, String>, lib: Library): NewBag { val x = with(found).spelled(lib).apart(lib); return x.copy(step = if (x.known(lib).first.isNotEmpty() && x["name"].isNotEmpty()) Add.Same else Add.Form) }
    companion object { const val MOST = 20
        // the country first, the region is looked up in its list
        val KEYS = listOf(Info.Name, Info.Country, Info.Taste, Info.MainTaste, Info.Process, Info.ProcessDetails, Info.Region, Info.Farm, Info.Variety, Info.Altitude, Info.Harvest, Info.Roaster, Info.RoastedFor, Info.Score).associateWith { i -> i.name.replaceFirstChar(Char::lowercase) }
    }
}
/** Null: another coffee has that name. Otherwise the first of the new bags. */
suspend fun Repo.save(x: NewBag): Bag? {
    val bags = x.same?.let { buy(it, x.toPurchase(), x.price, x.tags, x.facts) }; val id = x.same ?: addCoffee(x.toCoffee(), x.toPurchase(), x.price, x.tags) ?: return null
    return library.map { l -> if (bags != null) l.bag(bags.first()) else l.coffee(id)?.large }.first { it != null }
}
