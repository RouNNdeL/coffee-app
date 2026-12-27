package coffee.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.sqlite.SQLiteConnection
import coffee.core.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

fun dayOf(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()

/** Everything that's kept. All changes go through here. */
class Repo(private val db: Db, scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis) {
    private val rows = db.rows()
    private fun today(at: Long = now()) = dayOf(at)
    private fun List<SettingRow>.settings() = find { it.name == SETTINGS }?.let { json.decodeFromString<Settings>(it.value) } ?: Settings()

    val library: StateFlow<Library> = combine(rows.coffees(), rows.bags(), rows.brews(), rows.profiles(), rows.settings()) { c, g, b, p, s ->
        val bags = g.groupBy { it.coffeeId }; val brews = b.groupBy { it.coffeeId }
        Library(c.map { CoffeeView(it, bags[it.id].orEmpty().map(BagRow::bag), brews[it.id].orEmpty()) }, b,
            p.map { Profile(it.id, it.pours) }, s.settings(), loaded = true)
    }.combine(rows.words()) { l, w -> l.copy(words = w) }.combine(rows.drawn()) { l, d -> l.copy(draws = d.groupBy { it.brewId }) }.stateIn(scope, SharingStarted.Eagerly, Library())

    /** The profiles and taste words the app starts with. Only on the very first start: deleted ones stay deleted. */
    suspend fun prepare() = db.withTransaction {
        if (rows.profileCount() == 0 && rows.settings().first().isEmpty()) {
            Profile.defaults.forEachIndexed { i, p -> rows.add(ProfileRow(p.id, p.pours, i)) }
            rows.set(SettingRow(SETTINGS, json.encodeToString(Settings.serializer(), Settings())))
            if (rows.words().first().isEmpty()) rows.set(TasteWord.PRESETS)
        }
    }

    suspend fun settings(change: (Settings) -> Settings) = db.withTransaction {
        rows.set(SettingRow(SETTINGS, json.encodeToString(Settings.serializer(), change(rows.settings().first().settings()))))
    }

    // coffees and bags

    /** A new coffee with its first bag. Null if there's one of that name already. */
    suspend fun addCoffee(c: Coffee, startTenths: Int, roasted: LocalDate?, tag: String?, price: String = ""): Long? = db.withTransaction {
        if (rows.named(c.name) != null) null else rows.add(c.copy(id = 0)).also { addBag(it, startTenths, roasted, tag, price) }
    }
    suspend fun addBag(coffeeId: Long, startTenths: Int, roasted: LocalDate?, tag: String?, price: String = ""): Long = db.withTransaction {
        freeTag(tag); rows.add(BagRow(coffeeId = coffeeId, startTenths = startTenths, roasted = roasted, tag = tag, lastUsed = now(), price = Price.of(price, today())))
    }
    /** The page a coffee was read from. A newer one takes its place. */
    suspend fun website(coffeeId: Long, url: String) = db.withTransaction { rows.coffee(coffeeId)?.let { rows.set(it.copy(website = url)) } }
    /** False if another coffee has that name. */
    suspend fun edit(c: Coffee): Boolean = db.withTransaction {
        val other = rows.named(c.name)
        if (c.name.isBlank() || other != null && other.id != c.id) false else { rows.set(c); true }
    }
    suspend fun roasted(bagId: Long, day: LocalDate?) = bag(bagId) { it.copy(roasted = day) }
    /** [text]: "18.50 EUR", or empty for none. */
    suspend fun price(bagId: Long, text: String) = bag(bagId) { b -> b.copy(price = b.price?.with(text, today()) ?: Price.of(text, today())) }
    /** What the currency it was paid in was worth in [to]. Not if the price has changed since. */
    suspend fun rate(bagId: Long, p: Price, to: String, rate: Double) = bag(bagId) { b -> if (b.price?.currency == p.currency && b.price.day == p.day) b.copy(price = b.price.copy(to = to, rate = rate)) else b }
    suspend fun pick(bagId: Long) = bag(bagId) { it.copy(lastUsed = now()) }
    suspend fun takeOut(bagId: Long) = bag(bagId) { if (it.frozen != null && it.thawed == null) it.copy(thawed = today(), lastUsed = now()) else it }
    suspend fun empty(bagId: Long) = bag(bagId) { it.copy(emptied = today(), lastUsed = now()) }
    suspend fun undoEmpty(bagId: Long) = bag(bagId) { it.copy(emptied = null, lastUsed = now()) }
    suspend fun tag(tag: String) = rows.tagged(tag)?.bag()
    suspend fun bag(id: Long) = rows.bag(id)?.bag()

    /** One small bag for the freezer, filled from [fromBag]. Which bag is the large one doesn't change. */
    suspend fun split(fromBag: Long, tenths: Int, tag: String?): Long? = db.withTransaction {
        val b = rows.bag(fromBag) ?: return@withTransaction null
        freeTag(tag); rows.set(b.copy(usedTenths = b.usedTenths + tenths))
        rows.add(BagRow(coffeeId = b.coffeeId, startTenths = tenths, roasted = b.roasted, frozen = today(), tag = tag, source = b.source ?: b.id))
    }
    /** Tags are used again: the bag that had this one lets go of it. */
    private suspend fun freeTag(tag: String?) { if (tag != null) rows.tagged(tag)?.let { rows.set(it.copy(tag = null)) } }
    private suspend fun bag(id: Long, change: (BagRow) -> BagRow) = db.withTransaction { rows.bag(id)?.let { rows.set(change(it)) }; Unit }

    // brews

    /** Saves a finished brew and takes its beans off the bags. Saving it twice does nothing. */
    suspend fun save(b: Brew): BrewRow = db.withTransaction {
        b.savedId?.let { rows.brew(it) }?.let { return@withTransaction it }
        val at = now(); val e = b.track?.ended ?: Ended(0.0, 0, false); val used = take(b, at)
        val bags = used.sortedByDescending { it.tenths }.mapNotNull { rows.bag(it.bagId)?.bag() }
        // from two bags: the older one counts
        val main = bags.maxByOrNull { it.ageDays(today(at)) ?: -1 }
        val row = BrewRow(
            coffeeId = b.coffeeId, at = at, brewer = b.brewer, grinder = b.grinder, grind = b.grind, profile = b.profile,
            dose = b.dose ?: 0, purge = b.purge, ground = b.ground, strength = b.strength, mixed = b.mixed?.strength, leftover = b.mixed?.leftover == true,
            target = b.target, kettle = b.kettleAt, seconds = e.seconds, tenths = e.tenths, atLeast = e.atLeast,
            pours = PourTracker(b.profile, b.pourDose, b.track ?: Track()).poured, ageDays = main?.ageDays(today(at)), wasFrozen = main?.wasFrozen == true,
        )
        val id = rows.add(row); rows.add(used.map { DrawRow(id, it.bagId, it.tenths, it.finished) })
        b.mixed?.let { m -> settings { it.copy(lastMix = m.strength) } }
        row.copy(id = id)
    }
    /** Removes a brew. [back]: its beans are in the bags again, and a bag that was used up by it, or not used since, isn't empty any more. */
    suspend fun delete(brewId: Long, back: Boolean) = db.withTransaction {
        if (back) { val all = rows.draws(); rows.draws(brewId).forEach { d -> rows.bag(d.bagId)?.let { r ->
            val open = d.finished || all.none { it.bagId == d.bagId && it.brewId > brewId }
            rows.set(r.copy(usedTenths = (r.usedTenths - d.tenths).coerceAtLeast(0), emptied = if (open) null else r.emptied))
        } } }
        rows.dropDraws(brewId); rows.dropBrew(brewId)
    }
    /** The beans it took off the bags. */
    suspend fun drawn(brewId: Long) = rows.draws(brewId).sumOf { it.tenths }
    /** Something was noted wrongly. If it was the last water mixed, "same water" follows. */
    suspend fun correct(brewId: Long, change: (BrewRow) -> BrewRow) = db.withTransaction {
        val old = rows.brew(brewId) ?: return@withTransaction; val new = change(old); rows.set(new)
        if (new.mixed != null && new.mixed != old.mixed && rows.mixedLast() == brewId) settings { it.copy(lastMix = new.mixed) }
    }
    /** Stopped, but the beans are used. */
    suspend fun use(b: Brew) = db.withTransaction { take(b, now()); Unit }
    private suspend fun take(b: Brew, at: Long): List<Draw> {
        val parts = b.used(); val left = parts.map { it.first }.distinct().associateWith { rows.bag(it)?.bag()?.leftTenths ?: 0 }
        return draws(parts, left).filter { rows.bag(it.bagId) != null }.onEachIndexed { i, d ->
            val r = rows.bag(d.bagId)!!
            rows.set(r.copy(usedTenths = r.usedTenths + d.tenths, lastUsed = at + i, emptied = if (d.finished) today(at) else r.emptied))
        }
    }
    suspend fun rate(brewId: Long, r: Rating?) = brew(brewId) { it.copy(rating = r) }
    suspend fun taste(brewId: Long, words: List<Long>, note: String) = brew(brewId) { it.copy(words = words, note = note) }

    // taste words

    /** Changes and adds. One that's missing in what [change] gives back stays as it was. */
    suspend fun words(change: (List<TasteWord>) -> List<TasteWord>) = db.withTransaction { val old = rows.words().first(); rows.set(change(old).filter { it !in old }) }
    /** A word typed on a brew. It's new, or one there is already, out of the archive again if it was there. */
    suspend fun word(brewId: Long, name: String) = db.withTransaction { val all = rows.words().first(); val old = all.named(name)
        val w = when { old == null -> TasteWord((all.maxOfOrNull { it.id } ?: 0) + 1, name.trim(), position = all.next()); old.archived -> old.copy(archived = false, position = all.next()); else -> old }
        if (w != old) rows.set(listOf(w)); brew(brewId) { if (w.id in it.words) it else it.copy(words = it.words + w.id) }
    }
    private fun List<TasteWord>.next() = (maxOfOrNull { it.position } ?: -1) + 1
    private suspend fun brew(id: Long, change: (BrewRow) -> BrewRow) = db.withTransaction { rows.brew(id)?.let { rows.set(change(it)) }; Unit }

    // profiles

    suspend fun saveProfile(p: Profile): Long = db.withTransaction {
        val l = rows.profiles().first(); val old = l.find { it.id == p.id }
        if (old != null) { rows.set(old.copy(pours = p.pours)); p.id } else rows.add(ProfileRow(p.id, p.pours, (l.maxOfOrNull { it.position } ?: -1) + 1))
    }
    /** Old brews keep their own copy. The last profile can't go. What's returned puts it back where it was. */
    suspend fun deleteProfile(id: Long): ProfileRow? = db.withTransaction { if (rows.profileCount() < 2) null else rows.profile(id)?.also { rows.dropProfile(id) } }
    suspend fun restore(p: ProfileRow) = db.withTransaction { if (rows.profile(p.id) == null) rows.add(p) }

    companion object {
        private const val SETTINGS = "settings"
        /** [reset]: it was made by another version of the app and starts empty. */
        fun open(context: Context, name: String = "coffee.db", reset: () -> Unit) = Room.databaseBuilder(context, Db::class.java, name).fallbackToDestructiveMigration(true)
            .addCallback(object : RoomDatabase.Callback() { override fun onDestructiveMigration(connection: SQLiteConnection) = reset() }).build()
    }
}
