package coffee.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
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
    private fun List<SettingRow>.shared() = find { it.name == SETTINGS }?.let { json.decodeFromString<Shared>(it.value) } ?: Shared()
    private fun List<SettingRow>.phone() = find { it.name == PHONE }?.let { json.decodeFromString<Phone>(it.value) } ?: Phone()
    private val Phone.who get() = me ?: Person.FIRST
    private suspend fun phone() = rows.settings().first().phone()
    private suspend fun set(p: Phone) = rows.set(SettingRow(PHONE, json.encodeToString(Phone.serializer(), p)))
    private fun id() = Ids.next(now())
    /** For something that's saved later. */
    fun newId() = id()

    val library: StateFlow<Library> = combine(rows.coffees(), rows.bagged(), rows.brews().combine(rows.reviews()) { b, r -> b to r.groupBy { it.brewId } }, rows.profiles(), rows.settings().combine(rows.people()) { s, p -> s to p }) { c, g, (all, reviews), p, (s, people) ->
        val phone = s.phone(); val who = phone.who; val b = all.mapNotNull { it.seenBy(who, reviews[it.id].orEmpty()) }; val everyone = all.groupBy { it.coffeeId }
        val bought = g.groupBy { it.purchase.coffeeId }; val brews = b.groupBy { it.coffeeId }
        Library(c.map { x -> val l = bought[x.id].orEmpty(); CoffeeView(x, l.flatMap { p -> p.bags.map { it.bag(p.purchase) } }.sortedBy { it.id }, brews[x.id].orEmpty(), l.map { it.purchase }.sortedWith(NEWEST), everyone[x.id].orEmpty()) }, b,
            p.map { Profile(it.id, it.pours) }, Settings(s.shared(), people.find { it.id == who } ?: Person(who), phone), loaded = true, all = all, reviews = reviews, people = people, who = who, asks = phone.asks, nobody = people.none { it.id == phone.me && it.name.isNotEmpty() })
    }.combine(rows.opinions()) { l, o -> val by = o.groupBy { it.coffeeId }; l.copy(coffees = l.coffees.map { it.copy(again = by[it.coffee.id].by(l.who)) }, opinions = by) }.combine(rows.words()) { l, w -> l.copy(words = w) }.combine(rows.drawn()) { l, d -> l.copy(draws = d.groupBy { it.brewId }) }.stateIn(scope, SharingStarted.Eagerly, Library())

    /** Everything, and everything replaced. */
    suspend fun copy() = db.copy()
    suspend fun replace(c: Copy) = db.restore(c)

    /** The profiles and taste words the app starts with. Only on the very first start: deleted ones stay deleted. */
    suspend fun prepare() = db.withTransaction {
        if (rows.people().first().isEmpty()) rows.set(Person(Person.FIRST))
        if (rows.profileCount() == 0 && rows.setting(SETTINGS) == null) {
            Profile.defaults.forEachIndexed { i, p -> rows.add(ProfileRow(p.id, p.pours, i)) }
            rows.set(SettingRow(SETTINGS, json.encodeToString(Shared.serializer(), Shared())))
            if (rows.words().first().isEmpty()) rows.set(TasteWord.PRESETS)
        }
    }

    suspend fun settings(change: (Settings) -> Settings) = db.withTransaction {
        val s = rows.settings().first(); val f = s.phone(); val p = rows.people().first().find { it.id == f.who } ?: Person(f.who); val old = Settings(s.shared(), p, f); val n = change(old)
        if (n.shared != old.shared) rows.set(SettingRow(SETTINGS, json.encodeToString(Shared.serializer(), n.shared)))
        rows.set(p.copy(motion = n.motion, reminderMin = n.reminderMin, everyone = n.everyone)); set(f.copy(scale = n.scale, thermometer = n.thermometer, drink = n.drink))
    }

    // people

    /** This phone belongs to someone who's known already. */
    suspend fun belongsTo(person: Long) = db.withTransaction { set(phone().copy(me = person)) }
    /** Or to someone new. Until anyone has a name, all there is belongs to the first one. */
    suspend fun belongsTo(name: String) = db.withTransaction { val l = rows.people().first(); val n = name.trim(); val old = l.find { it.name.equals(n, true) }
        val p = old ?: (l.find { it.name.isEmpty() } ?: Person(id())).copy(name = n).also { rows.set(it) }; set(phone().copy(me = p.id)) }
    suspend fun rename(name: String) = db.withTransaction { val id = phone().who; rows.people().first().find { it.id == id }?.let { if (name.isNotBlank()) rows.set(it.copy(name = name.trim())) }; Unit }
    /** Someone else's brew that was had too. From now on it's among the own ones. */
    suspend fun join(brewId: Long, r: Rating, words: List<Long>, note: String) = db.withTransaction { val b = rows.brew(brewId); val me = phone().who; if (b != null && b.by != me) rows.set(Review(brewId, me, r, words, note)) }
    suspend fun leave(brewId: Long) = db.withTransaction { rows.dropReview(brewId, phone().who) }

    // coffees and bags

    /** A new coffee and what was bought of it. Null if there's one of that name already. */
    suspend fun addCoffee(c: Coffee, p: Purchase, price: String = "", tags: List<String?> = emptyList()): Long? = db.withTransaction {
        if (rows.named(c.name) != null) null else rows.add(c.copy(id = id())).also { buy(it, p, price, tags) }
    }
    /** Every bag gets its tag, in their order. [found]: what's known about the coffee now, for what was missing. Returns the bags. */
    suspend fun buy(coffeeId: Long, p: Purchase, price: String = "", tags: List<String?> = emptyList(), found: Map<Info, String> = emptyMap()): List<Long> = db.withTransaction {
        val id = rows.add(p.copy(id = id(), coffeeId = coffeeId, bought = p.bought ?: today()).priced(price, today())); val at = now()
        rows.coffee(coffeeId)?.let { c -> val n = c.filled(found); if (n != c) rows.set(n) }
        // the first one is used first
        List(p.bags) { i -> val tag = tags.getOrNull(i); freeTag(tag); rows.add(BagRow(id(), id, startTenths = p.tenths, tag = tag, lastUsed = at - i)) }
    }
    suspend fun purchase(id: Long, change: (Purchase) -> Purchase) = db.withTransaction { rows.purchase(id)?.let { rows.set(change(it)) }; Unit }
    /** [text]: "18.50 EUR", or empty for none. */
    suspend fun price(id: Long, text: String) = purchase(id) { it.priced(text, today()) }
    /** What the currency it was paid in was worth in [to]. Not if the price has changed since. */
    suspend fun rate(id: Long, p: Price, to: String, rate: Double) = purchase(id) { x -> val now = x.price; if (now?.currency == p.currency && now.day == p.day) x.copy(price = now.copy(to = to, rate = rate)) else x }
    /** The weight of its bags was wrong. The small ones were split off by the scale, theirs is right. */
    suspend fun weigh(id: Long, tenths: Int) = db.withTransaction { rows.purchase(id)?.let { p -> rows.set(p.copy(tenths = tenths)); rows.bags().first().filter { it.purchaseId == id && it.startTenths == p.tenths }.forEach { rows.set(it.copy(startTenths = tenths)) } }; Unit }
    /** It was one bag more, or one less: a closed one goes then, better one without a tag. Not [inUse]. */
    suspend fun count(id: Long, by: Int, inUse: Long? = null) = db.withTransaction { rows.purchase(id)?.let { p ->
        if (by > 0) { rows.set(p.copy(bags = p.bags + 1)); rows.add(BagRow(id(), id, p.tenths)) }
        else if (p.bags > 1) rows.bags().first().filter { it.purchaseId == id && it.bag(p).spare(inUse) }.maxWithOrNull(compareBy({ it.tag == null }, { it.id }))?.let { rows.dropBag(it.id); rows.set(p.copy(bags = p.bags - 1)) }
    }; Unit }
    /** With its bags. [brews] go too. The others stay, but nobody knows any more what their beans cost. */
    suspend fun deletePurchase(id: Long, brews: List<Long>) = db.withTransaction { brews.forEach { rows.dropBrew(it) }; rows.dropPurchase(id) }
    /** With everything that belongs to it. */
    suspend fun deleteCoffee(id: Long) = rows.dropCoffee(id)
    /** Two that are the same: all purchases, bags and brews of [other] belong to [id] now, and what was only known there is kept. */
    suspend fun merge(id: Long, other: Long) = db.withTransaction {
        val a = rows.coffee(id); val b = rows.coffee(other); if (a == null || b == null || id == other) return@withTransaction
        rows.movePurchases(other, id); rows.moveBrews(other, id)
        val said = rows.opinions().first(); said.filter { o -> o.coffeeId == other && said.none { it.coffeeId == id && it.person == o.person } }.forEach { rows.set(it.copy(coffeeId = id)) }; rows.dropCoffee(other)
        rows.set(a.copy(placed = b.placed + a.placed).filled(Info.COFFEE.associateWith(b::fact).filterValues { it.isNotEmpty() }).copy(note = listOf(a.note, b.note).filter { it.isNotEmpty() }.distinct().joinToString("\n")))
    }
    /** False if another coffee has that name. */
    suspend fun edit(c: Coffee): Boolean = db.withTransaction {
        val other = rows.named(c.name)
        if (c.name.isBlank() || other != null && other.id != c.id) false else { rows.set(c); true }
    }
    suspend fun pick(bagId: Long) = bag(bagId) { it.copy(lastUsed = now()) }
    suspend fun takeOut(bagId: Long) = bag(bagId) { if (it.frozen != null && it.thawed == null) it.copy(thawed = today(), lastUsed = now()) else it }
    /** Today, and only once: what was taken out isn't frozen again. */
    suspend fun freeze(bagId: Long) = bag(bagId) { if (it.frozen == null && it.emptied == null) it.copy(frozen = today()) else it }
    /** It went into the freezer on another day, or never did. */
    suspend fun frozen(bagId: Long, day: LocalDate?) = bag(bagId) { it.copy(frozen = day, thawed = if (day == null) null else it.thawed) }
    /** It was taken out on another day, or it's still in there. */
    suspend fun thawed(bagId: Long, day: LocalDate?) = bag(bagId) { if (it.frozen != null) it.copy(thawed = day) else it }
    /** There's this much in it, whatever was counted. More than it ever had: then it had more at first. */
    suspend fun left(bagId: Long, tenths: Int) = bag(bagId) { if (tenths <= it.startTenths) it.copy(usedTenths = it.startTenths - tenths) else it.copy(startTenths = tenths + it.usedTenths.coerceAtLeast(0)) }
    suspend fun empty(bagId: Long) = db.withTransaction { bag(bagId) { it.copy(emptied = today(), lastUsed = now()) }; bag(bagId)?.let { ranOut(it.coffeeId) }; Unit }
    /** If that was the last of it, it's asked about once. */
    private suspend fun ranOut(coffee: Long) { val p = phone(); if (rows.full(coffee) == 0 && rows.opinions().first().none { it.coffeeId == coffee && it.person == p.who }) set(p.copy(asks = coffee)) }
    suspend fun asked() = db.withTransaction { set(phone().copy(asks = null)) }
    /** Whether whoever has this phone would buy it again. Null: they don't say. */
    suspend fun again(coffee: Long, a: Again?) = db.withTransaction { val me = phone().who; if (a == null) rows.dropOpinion(coffee, me) else if (rows.coffee(coffee) != null) rows.set(Opinion(coffee, me, a)); if (phone().asks == coffee) asked() }
    suspend fun undoEmpty(bagId: Long) = bag(bagId) { it.copy(emptied = null, lastUsed = now()) }
    suspend fun tag(tag: String) = rows.tagged(tag)?.whole()
    /** The bag this tag is still on, with coffee in it. Not [own], which may have it. */
    suspend fun taken(tag: String, own: Long? = null) = tag(tag)?.takeIf { it.id != own && it.emptied == null && it.leftTenths > 0 }
    suspend fun bag(id: Long) = rows.bag(id)?.whole()
    private suspend fun BagRow.whole() = rows.purchase(purchaseId)?.let(::bag)

    /** One small bag for the freezer, filled from [fromBag]. Which bag is the large one doesn't change. From a frozen bag, it has been in there as long. */
    suspend fun split(fromBag: Long, tenths: Int, tag: String?): Long? = db.withTransaction {
        val b = rows.bag(fromBag) ?: return@withTransaction null
        freeTag(tag); rows.set(b.copy(usedTenths = b.usedTenths + tenths))
        rows.add(BagRow(id(), b.purchaseId, tenths, frozen = b.frozen ?: today(), tag = tag))
    }
    /** Gives a bag this tag, or takes its tag off. */
    suspend fun retag(bagId: Long, tag: String?) = db.withTransaction { freeTag(tag); rows.bag(bagId)?.let { rows.set(it.copy(tag = tag)) }; Unit }
    /** Tags are used again: the bag that had this one lets go of it. */
    private suspend fun freeTag(tag: String?) { if (tag != null) rows.tagged(tag)?.let { rows.set(it.copy(tag = null)) } }
    private suspend fun bag(id: Long, change: (BagRow) -> BagRow) = db.withTransaction { rows.bag(id)?.let { rows.set(change(it)) }; Unit }

    // brews

    /** Saves a finished brew and takes its beans off the bags. Saving it twice does nothing. */
    suspend fun save(b: Brew, record: Record? = null): BrewRow = db.withTransaction {
        b.savedId?.let { rows.brew(it) }?.let { return@withTransaction it }
        val at = now(); val e = b.track?.ended ?: Ended(0.0, 0, false); val used = take(b, at)
        val bags = used.sortedByDescending { it.tenths }.mapNotNull { bag(it.bagId) }
        // from two bags: the older one counts
        val main = bags.maxByOrNull { it.ageDays(today(at)) ?: -1 }
        val row = BrewRow(
            id = id(), by = phone().who, coffeeId = b.coffeeId, at = at, brewer = b.brewer, grinder = b.grinder, grind = b.grind, profile = b.profile,
            dose = b.dose ?: 0, purge = b.purge, ground = b.ground, strength = b.strength, mixed = b.mixed?.strength, leftover = b.mixed?.leftover == true,
            target = b.target, kettle = b.kettleAt, seconds = e.seconds, tenths = e.tenths, atLeast = e.atLeast,
            pours = PourTracker(b.profile, b.pourDose, b.track ?: Track()).poured, ageDays = main?.ageDays(today(at)), wasFrozen = main?.wasFrozen == true,
        )
        val id = rows.add(row); rows.add(used.map { DrawRow(id, it.bagId, it.tenths, it.finished) }); record?.let { rows.add(RecordRow(id, it)) }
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
        val parts = b.used(); val left = parts.map { it.first }.distinct().associateWith { bag(it)?.leftTenths ?: 0 }
        return draws(parts, left).filter { rows.bag(it.bagId) != null }.onEachIndexed { i, d ->
            val r = rows.bag(d.bagId)!!
            rows.set(r.copy(usedTenths = r.usedTenths + d.tenths, lastUsed = at + i, emptied = if (d.finished) today(at) else r.emptied))
        }.also { l -> if (l.any { it.finished }) ranOut(b.coffeeId) }
    }
    suspend fun rate(brewId: Long, r: Rating?) = brew(brewId) { it.copy(rating = r) }
    suspend fun taste(brewId: Long, words: List<Long>, note: String) = brew(brewId) { it.copy(words = words, note = note) }

    // taste words

    /** Changes and adds. One that's missing in what [change] gives back stays as it was. */
    suspend fun words(change: (List<TasteWord>) -> List<TasteWord>) = db.withTransaction { val old = rows.words().first(); rows.set(change(old).filter { it !in old }) }
    /** A word typed on a brew. It's new, or one there is already, out of the archive again if it was there. */
    suspend fun word(brewId: Long, name: String) = db.withTransaction { val w = word(name); brew(brewId) { if (w in it.words) it else it.copy(words = it.words + w) } }
    suspend fun word(name: String): Long = db.withTransaction { val all = rows.words().first(); val old = all.named(name)
        val w = when { old == null -> TasteWord(id(), name.trim(), position = all.next()); old.archived -> old.copy(archived = false, position = all.next()); else -> old }
        if (w != old) rows.set(listOf(w)); w.id
    }
    private fun List<TasteWord>.next() = (maxOfOrNull { it.position } ?: -1) + 1
    /** What's thought of a brew: on it for who made it, beside it for who joined. */
    private suspend fun brew(id: Long, change: (BrewRow) -> BrewRow) = db.withTransaction { val me = phone().who; val b = rows.brew(id)
        if (b?.by == me) rows.set(change(b)) else { val n = b?.seenBy(me, listOfNotNull(rows.review(id, me)))?.let(change); n?.rating?.let { rows.set(Review(id, me, it, n.words, n.note)) } } }

    // profiles

    suspend fun saveProfile(p: Profile): Long = db.withTransaction {
        val l = rows.profiles().first(); val old = l.find { it.id == p.id }
        if (old != null) { rows.set(old.copy(pours = p.pours)); p.id } else rows.add(ProfileRow(if (p.id == 0L) id() else p.id, p.pours, (l.maxOfOrNull { it.position } ?: -1) + 1))
    }
    /** Old brews keep their own copy. The last profile can't go. What's returned puts it back where it was. */
    suspend fun deleteProfile(id: Long): ProfileRow? = db.withTransaction { if (rows.profileCount() < 2) null else rows.profile(id)?.also { rows.dropProfile(id) } }
    suspend fun restore(p: ProfileRow) = db.withTransaction { if (rows.profile(p.id) == null) rows.add(p) }

    companion object {
        const val SETTINGS = "settings"; private const val PHONE = "phone"
        private val NEWEST = compareByDescending<Purchase> { it.bought ?: it.roasted ?: LocalDate.MIN }.thenByDescending { it.id }
        /** Made by another version of the app, it starts empty. */
        fun open(context: Context, name: String = "coffee.db") = Room.databaseBuilder(context, Db::class.java, name).fallbackToDestructiveMigration(true).build()
    }
}
