package coffee.app

import coffee.app.data.*
import coffee.core.*
import kotlinx.coroutines.flow.first
import java.time.*

fun bag(tenths: Int, roasted: LocalDate?) = Purchase(tenths = tenths, roasted = roasted)
suspend fun Repo.addCoffee(c: Coffee, tenths: Int, roasted: LocalDate?, tag: String?, price: String = "") = addCoffee(c, bag(tenths, roasted), price, listOf(tag))
suspend fun Repo.addBag(c: Long, tenths: Int, roasted: LocalDate?, tag: String?) = buy(c, bag(tenths, roasted), tags = listOf(tag)).single()
/** What the bag was bought in. */
fun Library.paid(bag: Long) = coffees.firstNotNullOf { v -> v.bags.find { it.id == bag }?.let { b -> v.purchases.first { it.id == b.purchase } } }

/** Lifelike data: long names, several bags, months of brews. */
object Sample {
    val today: LocalDate = LocalDate.of(2026, 12, 26)
    val now = today.atTime(15, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val p = Profile.defaults[0].copy(id = 1)
    suspend fun fill(db: Db) { val r = db.rows()
        val kenya = r.add(Coffee(name = "Kenya Kiambu Gititu Peaberry", taste = listOf("blackcurrant", "grapefruit", "brown sugar"), placed = mapOf("blackcurrant" to TasteGroup.Berry, "grapefruit" to TasteGroup.Citrus, "brown sugar" to TasteGroup.Sweet), process = "Washed", country = "Kenya", region = "Kiambu", farm = "Gititu factory", variety = listOf("SL28", "Ruiru 11"), altitude = 1700, altitudeTo = 1900, score = 87.5, roaster = "A roaster", roastedFor = "Filter"))
        val ethiopia = r.add(Coffee(name = "Ethiopia Guji Shakiso Natural Anaerobic", taste = listOf("strawberry", "jasmine"), wheel = TasteGroup.Floral, placed = mapOf("strawberry" to TasteGroup.Berry, "jasmine" to TasteGroup.Floral), process = "Natural", processDetails = "Anaerobic", country = "Ethiopia"))
        val colombia = r.add(Coffee(name = "Colombia Huila", process = "Washed", country = "Colombia", decaf = true))
        val brazil = r.add(Coffee(name = "Brazil Fazenda Santa Inês Yellow Bourbon", taste = listOf("hazelnut", "milk chocolate"), wheel = TasteGroup.Nutty, process = "Pulped natural", country = "Brazil"))
        val rwanda = r.add(Coffee(name = "Rwanda Nyamasheke", process = "Washed", country = "Rwanda"))
        val words0 = TasteWord.PRESETS + listOf("Sweet", "Juicy", "Floral").mapIndexed { i, w -> TasteWord(7L + i, w, position = 6 + i, archived = true) }; r.set(words0)
        fun d(back: Long) = today.minusDays(back)
        fun paid(cents: Int, currency: String, back: Long) = Price(cents, currency, d(back).toEpochDay())
        r.add(Purchase(1, kenya, 2500, 1, d(14), d(12), paid(7200, "PLN", 12), "Kofio", "Oct 2025")); r.add(Purchase(2, kenya, 2500, 1, d(40), d(37), paid(6900, "PLN", 37), "A roaster"))
        r.add(Purchase(3, ethiopia, 10000, 1, d(5), d(3), paid(6450, "EUR", 3))); r.add(Purchase(4, colombia, 2000)); r.add(Purchase(5, brazil, 3105, 1, d(60))); r.add(Purchase(6, rwanda, 2500, 1, d(300), d(290), paid(4800, "PLN", 290)))
        r.add(BagRow(1, 1, 2500, 1020, tag = "KENYAAAA", lastUsed = 90)); r.add(BagRow(2, 2, 500, 310, d(30), d(3), lastUsed = 50)); listOf(503, 498, 511).forEachIndexed { i, g -> r.add(BagRow(3L + i, 1, g, 0, d(6), tag = if (i == 0) "FROZENAA" else null)) }
        r.add(BagRow(6, 3, 10000, 40, tag = "GUJIAAAA", lastUsed = 80)); r.add(BagRow(7, 4, 2000, 1890, lastUsed = 60)); (0..5).forEach { r.add(BagRow(8L + it, 5, 500 + it * 7, 0, d(50))) }
        r.add(BagRow(20, 6, 2500, 2500, emptied = d(200), lastUsed = 10))
        var id = 1L
        suspend fun brew(c: Long, back: Long, hour: Int, grind: Int, rating: Rating?, vararg words: String, brewer: Brewer = Brewer.V60, grinder: Grinder = Grinder.Ode2, mixed: Int? = 62) = r.add(BrewRow(id++, c, d(back).atTime(hour, 12).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), brewer, grinder, grind,
            if (brewer.pourOver) p else Profile(3, emptyList()), 150, 5, 148, 60, mixed, false, 280, if (mixed == null) null else 92, 128.0, 2241, false, if (brewer.pourOver) listOf(Poured(0.0, 9.0, 452), Poured(35.0, 46.0, 903), Poured(66.0, 98.0, 2241)) else emptyList(), 12, c == kenya && back < 4, rating, words.map { w -> words0.named(w)!!.id }, if (id == 4L) "Let it cool a little first, it opens up a lot." else ""))
        listOf(0L, 0L, 1L, 1L, 2L, 3L, 5L, 6L, 8L, 9L, 11L, 12L, 13L, 14L).forEachIndexed { i, b -> brew(kenya, b, 14 - i % 2 * 5, 15 + i % 3, listOf(Rating.Great, Rating.OK, Rating.Great, Rating.Bad, null)[i % 5].let { if (i == 0) Rating.OK else it }, *(if (i % 2 == 0) arrayOf("Sweet", "Juicy") else arrayOf("Sour"))) }
        repeat(9) { brew(kenya, 15L + it, 9, 16, if (it % 3 == 0) Rating.Great else Rating.OK) }
        brew(ethiopia, 0, 11, 42, Rating.Great, "Floral", brewer = Brewer.Deep27, grinder = Grinder.C3Esp); brew(ethiopia, 1, 11, 18, Rating.Bad, "Dry", "Bitter")
        brew(colombia, 2, 20, 14, Rating.OK, brewer = Brewer.Aeropress, mixed = null); brew(rwanda, 210, 9, 16, Rating.OK); brew(rwanda, 360, 9, 16, Rating.Great, "Sweet")
        // the bags' numbers already have these in them. They know nothing of the fifth.
        r.add(r.brews().first().filter { it.id != 5L }.map { b -> DrawRow(b.id, mapOf(kenya to 1L, ethiopia to 6L, colombia to 7L, rwanda to 20L).getValue(b.coffeeId), b.dose + b.purge, false) })
    }
}
