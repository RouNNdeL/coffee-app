package coffee.app

import androidx.room.Room
import coffee.app.data.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class RepoTest {
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), Db::class.java).allowMainThreadQueries().build()
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var day = LocalDate.of(2026, 12, 26)
    private var tick = 0L
    private val repo = Repo(db, scope) { day.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + tick++ * 1000 }
    @After fun close() { runBlocking { scope.coroutineContext.job.cancelAndJoin() }; db.close() }

    private fun run(f: suspend () -> Unit) = runBlocking { repo.prepare(); f() }
    /** What's in the database now. The app's own library comes from several queries, so right after a change it can be half new for a moment: it has to end up the same. */
    private suspend fun lib(until: (Library) -> Boolean = { true }) = withTimeout(5000) {
        val once = CoroutineScope(Dispatchers.Default + Job()); val l = try { Repo(db, once).library.first { it.loaded } } finally { once.coroutineContext.job.cancelAndJoin() }
        repo.library.first { it == l }; assertTrue(until(l)); l
    }
    private suspend fun kenya(start: Int = 2500, tag: String? = null) = repo.addCoffee(Coffee(name = "Kenya Kiambu"), start, LocalDate.of(2026, 12, 14), tag)!!
    private suspend fun bagOf(c: Long) = lib { it.coffee(c)?.large != null }.coffee(c)!!.large!!

    private fun brew(c: Long, bag: Long, parts: List<Part> = listOf(Part(bag, 155)), kettle: Int? = 90) =
        Brew(c, "Kenya Kiambu", bag, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 16, 60, 93, step = Step.Done, parts = parts, weighed = parts.sumOf { it.tenths }, dose = parts.sumOf { it.tenths } - 5,
            mixed = Mixed(2350, 63), kettleAt = kettle, track = Track(phase = Phase.Ended, t0 = 1, starts = listOf(0.0, 35.0), stops = listOf(9.0, 45.0), totals = listOf(46.0, 90.0), ended = Ended(120.0, 900, false)))

    @Test fun `what another version saved is gone`() = runBlocking {
        val c = RuntimeEnvironment.getApplication(); android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(c.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }, null).use { it.execSQL("create table Coffee(id integer primary key, name text)"); it.execSQL("insert into Coffee values(1, 'Kenya')"); it.version = 4 }
        repeat(2) { val now = Repo.open(c, "old.db"); try { if (it == 0) assertEquals(0, now.copy().coffees.size) else assertEquals("Brazil", now.copy().coffees.single().name); if (it == 0) now.rows().add(Coffee(name = "Brazil")) } finally { now.close() } }
        c.deleteDatabase("old.db"); Unit
    }
    @Test fun `only a copy from this version is read`() { val c = Copy(coffees = listOf(Coffee(4, "Kenya")), purchases = listOf(Purchase(2, 4, 2500, 3, day, shop = "Kofio")), bags = emptyList(), brews = emptyList(), draws = emptyList(), profiles = emptyList(), words = TasteWord.PRESETS, settings = emptyList()); val s = json.encodeToString(Copy.serializer(), c); assertEquals(c, Copy.read(s))
        listOf("[]", "{}", "{\"format\":1}", "x", s.replace("\"format\":${Copy.FORMAT}", "\"format\":4"), s.replace("\"format\":${Copy.FORMAT}", "\"format\":${Copy.FORMAT + 1}")).forEach { try { Copy.read(it); fail(it) } catch (_: IllegalArgumentException) { } }
    }
    @Test fun `someone else's brews, and joining one`() = run { repo.prepare(); val c = kenya(); val b = bagOf(c).id; val own = repo.save(brew(c, b)); repo.rate(own.id, Rating.OK); repo.belongsTo("Ola"); repo.belongsTo("Maja")
        val m = lib { it.name(it.who) == "Maja" }; assertEquals("what was there is the first one's", 0, m.brews.size); assertEquals(1, m.others.size); assertEquals(1, m.all.size)
        assertEquals("never brewed it: from the other one's", 90 + 3, m.start(c)!!.target)
        val hers = repo.save(brew(c, b, kettle = 80)); repo.join(hers.id, Rating.Bad, emptyList(), ""); assertTrue("not one's own", lib { it.brews.size == 1 }.opinions(hers.id, 0).isEmpty())
        repo.join(own.id, Rating.Great, listOf(1), "mm"); val j = lib { it.brews.size == 2 }; j.brews.first { it.id == own.id }.let { assertEquals(Rating.Great, it.rating); assertEquals(listOf(1L), it.words); assertEquals(1L, it.by) }
        assertEquals("the one who made it keeps theirs", Rating.OK, j.all.first { it.id == own.id }.rating); assertEquals(listOf(Rating.OK), j.opinions(own.id, j.who).map { it.rating })
        repo.rate(own.id, Rating.Bad); repo.word(own.id, "Soapy"); repo.taste(own.id, lib { l -> l.brews.any { it.rating == Rating.Bad && it.words.size == 2 } }.brews.first { it.id == own.id }.words, "no"); assertEquals("no", lib { l -> l.brews.any { it.note == "no" } }.opinions(own.id, 1).single().note)
        val ola = lib().seenBy(1); assertEquals(listOf(own.id), ola.brews.map { it.id }); assertEquals(Rating.OK, ola.brews[0].rating); assertEquals(1, ola.coffee(c)!!.brews.size)
        repo.settings { it.copy(motion = false, everyone = false) }; repo.belongsTo(1); assertTrue(lib { it.who == 1L }.settings.motion); repo.belongsTo("maja"); assertFalse(lib { it.who != 1L }.settings.motion); assertEquals(2, lib().people.size)
        repo.rename("Maya"); lib { it.name(it.who) == "Maya" }; repo.leave(own.id); assertEquals(listOf(hers.id), lib { it.brews.size == 1 }.brews.map { it.id }); assertEquals(2, lib().all.size); repo.deleteCoffee(c); lib { it.all.isEmpty() }; Unit
    }
    @Test fun `numbers go up`() { val l = List(1000) { Ids.next(5) } + Ids.next(6); assertEquals(l.sorted(), l); assertEquals(l.size, l.toSet().size) }
    @Test fun `a month costs what was drunk`() = run {
        val c = repo.addCoffee(Coffee(name = "Kenya"), 2500, null, null, "72 PLN")!!; val large = bagOf(c); val buy = large.purchase; assertEquals(7200, lib().paid(large.id).price!!.cents); val small = repo.split(large.id, 500, null)!!; val again = repo.split(small, 100, null)!!; repo.takeOut(small)
        val free = repo.addBag(c, 2000, null, null); val a = repo.save(brew(c, large.id)); val b = repo.save(brew(c, small)); val x = repo.save(brew(c, free))
        fun Library.of(vararg l: BrewRow) = cost(l.toList())
        var l = lib { it.brews.size == 3 && it.of(a, b) != null }; val v = l.coffee(c)!!; assertEquals("small ones are from the same purchase", listOf(buy, buy), listOf(small, again).map { id -> v.bags.first { it.id == id }.purchase }); assertEquals(2, v.purchases.size)
        assertEquals(2 * 15.5 / 250 * 72, l.of(a, b)!!, .001); assertEquals("without a price it isn't counted", l.of(a, b)!!, l.of(a, b, x)!!, .0); assertNull(l.of(x))
        // paid in euros: nothing until it's converted
        repo.price(buy, "18.50 EUR"); l = lib { it.paid(large.id).price?.currency == "EUR" }; assertNull(l.of(a, b)); val p = l.paid(large.id).price!!
        repo.rate(buy, p.copy(currency = "CZK"), "PLN", .17); repo.rate(buy, p, "PLN", 4.0); l = lib { it.of(a) != null }; assertEquals(15.5 / 250 * 74, l.of(a)!!, .001)
        repo.settings { it.copy(currency = "CZK") }; assertNull(lib { it.settings.currency == "CZK" }.of(a)); repo.price(buy, ""); assertNull(lib { it.paid(large.id).price == null }.of(a))
    }
    @Test fun `a bag never costs more than was paid`() = run { val c = repo.addCoffee(Coffee(name = "Kenya"), 300, null, null, "30 PLN")!!; val bag = bagOf(c).id; val l = List(2) { repo.save(brew(c, bag)) }; assertEquals("it had 31 g in it", 30.0, lib { it.brews.size == 2 && it.bag(bag)!!.usedTenths == 310 && it.cost(l) != null }.cost(l)!!, .001) }
    @Test fun `several bags of one purchase`() = run {
        val c = repo.addCoffee(Coffee(name = "Kenya"), Purchase(tenths = 2500, bags = 3, roasted = day), "72 PLN", listOf("T1", null, "T3"))!!; val v = lib { it.coffee(c)?.count == 3 }.coffee(c)!!; val p = v.purchases.single()
        assertEquals(listOf("T1", null, "T3"), v.bags.sortedBy { it.id }.map { it.tag }); assertEquals("the first is used first", "T1", v.large!!.tag); assertEquals("added today, so bought today", day, p.bought)
        val r = repo.save(brew(c, v.large!!.id)); assertEquals("the price is for one bag", 15.5 / 250 * 72, lib { it.brews.isNotEmpty() && it.cost(listOf(r)) != null }.cost(listOf(r))!!, .001)
        // weighed wrongly: all of them, but not one that was split off
        val small = repo.split(v.large!!.id, 500, null)!!; repo.weigh(p.id, 2000); val w = lib { it.coffee(c)!!.purchases.single().tenths == 2000 && it.bag(v.large!!.id)!!.startTenths == 2000 }; assertEquals(listOf(2000, 2000, 2000, 500), w.coffee(c)!!.bags.sortedBy { it.id }.map { it.startTenths }); assertEquals(500, w.bag(small)!!.startTenths)
        // bought on another day, which has another exchange rate
        repo.price(p.id, "18 EUR"); val e = lib { it.paid(small).price?.currency == "EUR" }.paid(small).price!!; repo.rate(p.id, e, "PLN", 4.0); lib { it.paid(small).price!!.inside("PLN") != null }
        repo.purchase(p.id) { it.on(day.minusDays(9)) }; lib { it.paid(small).bought == day.minusDays(9) }.paid(small).price!!.run { assertNull(inside("PLN")); assertEquals(p.bought!!.toEpochDay() - 9, this.day) }
    }
    @Test fun `bought again, somewhere else`() = run {
        val c = repo.addCoffee(Coffee(name = "Kenya", process = "Washed", roaster = "North Pier"), 2500, day, null)!!; day = day.plusDays(30)
        repo.buy(c, Purchase(tenths = 10000, shop = "Kofio", harvest = "Oct 2026"), found = mapOf(Info.Process to "Natural", Info.Country to "Kenya", Info.Region to "Nyeri", Info.Name to "Other")); val v = lib { it.coffee(c)?.count == 2 && it.coffee(c)!!.coffee.region.isNotEmpty() }.coffee(c)!!
        assertEquals("only what was missing", Coffee(c, "Kenya", process = "Washed", country = "Kenya", region = "Nyeri", roaster = "North Pier"), v.coffee); assertEquals("the newest first", listOf("Kofio", ""), v.purchases.map { it.shop }); assertEquals(30, v.bags.minBy { it.id }.ageDays(day))
    }
    @Test fun `the number of bags was wrong`() = run {
        val c = repo.addCoffee(Coffee(name = "Kenya"), Purchase(tenths = 2500, bags = 3), tags = listOf("A", null, "C"))!!; val v = lib { it.coffee(c)?.count == 3 }.coffee(c)!!; val p = v.purchase!!.id; val (a, b, d) = v.bags.sortedBy { it.id }.map { it.id }
        repo.count(p, -1); assertEquals("the one without a tag goes first", listOf(a, d), lib { it.coffee(c)!!.count == 2 }.coffee(c)!!.bags.map { it.id }.sorted()); assertEquals(null, repo.bag(b))
        // one that's open, or being brewed from, stays
        repo.split(a, 500, null); repo.count(p, -1, inUse = d); assertEquals(2, lib { it.coffee(c)!!.count == 3 }.coffee(c)!!.purchase!!.bags); repo.count(p, -1); assertEquals(1, lib { it.coffee(c)!!.count == 2 }.coffee(c)!!.purchase!!.bags); repo.count(p, -1); repo.count(p, 1)
        assertEquals(2, lib { it.coffee(c)!!.count == 3 }.coffee(c)!!.purchase!!.bags)
    }
    @Test fun `a purchase goes with its bags, and with its brews only if that's wanted`() = run {
        val c = repo.addCoffee(Coffee(name = "Kenya"), Purchase(tenths = 2500), "72 PLN", listOf("A"))!!; val first = lib { it.coffee(c)?.count == 1 }.coffee(c)!!.large!!; repo.buy(c, Purchase(tenths = 2500), "80 PLN"); val second = lib { it.coffee(c)!!.count == 2 }.coffee(c)!!.bags.first { it.id != first.id }
        val a = repo.save(brew(c, first.id)); val b = repo.save(brew(c, second.id)); val l = lib { it.brews.size == 2 && it.cost(listOf(a)) != null && it.cost(listOf(b)) != null }; fun its(p: Long) = l.brewsOf(l.coffee(c)!!.purchases.first { it.id == p }).map { it.id }
        assertEquals(listOf(a.id), its(first.purchase)); assertEquals(listOf(b.id), its(second.purchase))
        repo.deletePurchase(first.purchase, emptyList()); val kept = lib { it.coffee(c)!!.purchases.size == 1 && it.coffee(c)!!.bags.size == 1 }; assertEquals(2, kept.brews.size); assertNull("nobody knows what it cost", lib { it.cost(listOf(a)) == null }.cost(listOf(a))); assertNull("its tag is free", repo.tag("A"))
        repo.deletePurchase(second.purchase, listOf(b.id)); assertEquals(listOf(a.id), lib { it.brews.size == 1 }.brews.map { it.id }); repo.deleteCoffee(c); lib { it.coffees.isEmpty() && it.brews.isEmpty() }; assertEquals(emptyList<DrawRow>(), db.rows().draws())
    }
    @Test fun `a roaster is written like before`() = run { repo.addCoffee(Coffee(name = "Kenya", roaster = "The Naughty Dog"), Purchase(tenths = 2500)); val l = lib { it.coffees.size == 1 }; assertEquals("The Naughty Dog", l.roaster("the naughty dog ")); assertEquals("HAYB", l.roaster("HAYB")) }
    @Test fun `two entries that are one coffee`() = run {
        val a = repo.addCoffee(Coffee(name = "Colombia Pink Bourbon P02", roaster = "The Naughty Dog", process = "Washed"), 2500, day, "T1")!!; val b = repo.addCoffee(Coffee(name = "Pink Bourbon P02", roaster = "The naughty dog", process = "Natural", farm = "El Mirador", taste = listOf("plum")), 2000, day, "T2")!!
        val l = lib { it.coffees.size == 2 }; assertEquals("washed isn't natural", listOf(a), l.like(l.coffee(a)!!.look).map { it.coffee.id })
        repo.save(brew(a, repo.tag("T1")!!.id)); repo.save(brew(b, repo.tag("T2")!!.id)); repo.merge(b, a); val v = lib { it.coffees.size == 1 && it.coffees[0].run { brews.size == 2 && count == 2 && purchases.size == 2 } }.coffees.single()
        assertEquals(Coffee(b, "Pink Bourbon P02", listOf("plum"), "Natural", farm = "El Mirador", roaster = "The naughty dog"), v.coffee); assertEquals(2, v.brews.size); assertEquals(2, v.purchases.size); assertEquals(b, repo.tag("T1")!!.coffeeId); repo.merge(b, b); repo.merge(b, 99); assertEquals(1, lib().coffees.size)
    }
    @Test fun `notes of two that become one are both kept`() = run {
        val a = repo.addCoffee(Coffee(name = "A", note = "Finer than usual"), 2500, day, null)!!; val b = repo.addCoffee(Coffee(name = "B", note = "Better after three weeks"), 2500, day, null)!!; val c = repo.addCoffee(Coffee(name = "C"), 2500, day, null)!!
        lib { it.coffees.size == 3 }; repo.merge(b, a); assertEquals("Better after three weeks\nFiner than usual", lib { it.coffees.size == 2 }.coffee(b)!!.coffee.note); repo.merge(c, b); assertEquals("Better after three weeks\nFiner than usual", lib { it.coffees.size == 1 }.coffee(c)!!.coffee.note)
    }
    @Test fun `beans from two bags are as old as the older ones`() = run {
        val c = kenya(); val young = bagOf(c); val old = repo.addBag(c, 2500, LocalDate.of(2026, 11, 20), null)
        assertEquals(36, repo.save(brew(c, young.id, listOf(Part(young.id, 120), Part(old, 35)))).ageDays)
        assertEquals(12, repo.save(brew(c, young.id, listOf(Part(young.id, 20), Part(repo.addBag(c, 2500, null, null), 135)))).ageDays)
    }
    @Test fun `a brew takes its beans off the bag and is saved once`() = run {
        val c = kenya(); val b = bagOf(c); val r = repo.save(brew(c, b.id)); repo.save(brew(c, b.id).copy(savedId = r.id))
        val l = lib { it.brews.isNotEmpty() && it.bag(b.id)!!.usedTenths > 0 }
        assertEquals(1, l.brews.size); assertEquals(2345, l.bag(b.id)!!.leftTenths)
        l.brews[0].run { assertEquals(12, ageDays); assertFalse(wasFrozen); assertEquals(150, dose); assertEquals(5, purge); assertEquals(listOf(460, 900), pours.map { it.tenths }) }
    }

    @Test fun `the next brew starts from what was wanted, not from what was measured`() = run {
        val c = kenya(); repo.save(brew(c, bagOf(c).id)); val s = lib { it.brews.isNotEmpty() && it.settings.lastMix != null }
        assertEquals(93, s.start(c)!!.target); assertEquals(60, s.start(c)!!.strength); assertEquals(63, s.settings.lastMix); assertEquals(90, s.brews[0].kettle)
    }

    @Test fun `no thermometer is saved as not measured`() = run { val c = kenya(); assertNull(repo.save(brew(c, bagOf(c).id, kettle = null)).kettle) }

    @Test fun `two bags in one dose, the first one is finished and can come back`() = run {
        val c = kenya(180); val a = bagOf(c).id; val b = repo.addBag(c, 2500, day, null)
        repo.save(brew(c, b, listOf(Part(a, 90), Part(b, 65))))
        val v = lib { it.bag(a)?.emptied != null }.coffee(c)!!
        assertEquals(b, v.large!!.id); assertEquals(2435, v.large!!.leftTenths); assertEquals(a, v.lastEmptied!!.id)
        repo.undoEmpty(a); assertEquals(90, lib { it.bag(a)?.emptied == null }.bag(a)!!.leftTenths)
    }

    @Test fun `a deleted brew gives its beans back, or not`() = run {
        val c = kenya(); val b = bagOf(c).id; val one = repo.save(brew(c, b)); val two = repo.save(brew(c, b)); assertEquals(155, repo.drawn(one.id))
        repo.delete(one.id, false); assertEquals(2190, lib { l -> l.brews.map { it.id } == listOf(two.id) }.bag(b)!!.leftTenths); assertEquals(0, repo.drawn(one.id))
        repo.delete(two.id, true); assertEquals(2345, lib { it.brews.isEmpty() && it.bag(b)!!.usedTenths == 155 }.bag(b)!!.leftTenths); repo.delete(two.id, true)
        // the last of a bag, marked as empty afterwards: with the beans back it's open again. An earlier brew doesn't open it.
        val first = repo.save(brew(c, b)); val last = repo.save(brew(c, b)); repo.empty(b); lib { it.bag(b)!!.emptied != null }
        repo.delete(first.id, true); assertNotNull(lib { it.brews.size == 1 && it.bag(b)!!.usedTenths == 310 }.bag(b)!!.emptied); repo.delete(last.id, true); lib { it.brews.isEmpty() && it.bag(b)!!.emptied == null }
        // one that used up its bag
        val d = repo.addCoffee(Coffee(name = "Brazil"), 150, null, null)!!; val small = bagOf(d).id; val other = repo.addBag(d, 2500, null, null); val r = repo.save(brew(d, other, listOf(Part(small, 150), Part(other, 30))))
        lib { it.bag(small)!!.emptied != null }; repo.delete(r.id, true); lib { it.bag(small)!!.run { emptied == null && leftTenths == 150 } && it.bag(other)!!.leftTenths == 2500 }
    }

    @Test fun `a corrected brew counts for the next one`() = run {
        val c = kenya(); val b = bagOf(c).id; val old = repo.save(brew(c, b)); val new = repo.save(brew(c, b))
        repo.correct(new.id) { it.copy(grinder = Grinder.C3Esp, grind = 40, mixed = 80) }; lib { l -> l.settings.lastMix == 80 && l.brews.any { it.mixed == 80 } }.start(c)!!.run { assertEquals(Grinder.C3Esp, grinder); assertEquals(40, grind); assertEquals(60, strength) }
        repo.correct(old.id) { it.copy(mixed = 50) }; assertEquals(80, lib { l -> l.brews.any { it.mixed == 50 } }.settings.lastMix); repo.correct(99) { it.copy(mixed = 1) }
    }

    @Test fun `a whole bag goes into the freezer, on another day too`() = run {
        val c = kenya(); val a = bagOf(c); repo.takeOut(a.id); assertNull("it was never in", repo.bag(a.id)!!.thawed)
        repo.freeze(a.id); assertEquals(day, repo.bag(a.id)!!.frozen); lib { it.coffee(c)!!.run { large == null && frozen.size == 1 } }
        val x = LocalDate.of(2026, 12, 20); repo.frozen(a.id, x); assertEquals(6, repo.bag(a.id)!!.ageDays(day)); assertEquals(6, repo.bag(a.id)!!.coldDays(day))
        // it's still what was bought
        repo.weigh(a.purchase, 2400); assertEquals(2400, repo.bag(a.id)!!.startTenths)
        repo.takeOut(a.id); assertEquals(day, repo.bag(a.id)!!.thawed); repo.thawed(a.id, x.plusDays(2)); assertEquals(10, repo.bag(a.id)!!.ageDays(day))
        repo.freeze(a.id); assertEquals("never frozen again", x, repo.bag(a.id)!!.frozen); assertFalse(repo.bag(a.id)!!.isFrozen)
        repo.thawed(a.id, null); assertTrue("back in", repo.bag(a.id)!!.isFrozen); repo.thawed(a.id, day)
        repo.frozen(a.id, null); repo.bag(a.id)!!.run { assertFalse(wasFrozen); assertNull(thawed); assertTrue(canSplit) }; repo.thawed(a.id, day); assertNull(repo.bag(a.id)!!.thawed)
        repo.freeze(a.id); repo.empty(a.id); lib { it.coffee(c)!!.archived }; repo.undoEmpty(a.id); lib { it.coffee(c)!!.frozen.size == 1 }
    }
    @Test fun `the grams in a bag were wrong`() = run {
        val c = kenya(); val a = bagOf(c).id; val b = repo.save(brew(c, a))
        suspend fun left() = repo.bag(a)!!.leftTenths
        assertEquals(2345, left())
        repo.left(a, 2000); assertEquals(2000, left()); assertEquals(2500, repo.bag(a)!!.startTenths); repo.delete(b.id, true); assertEquals("its beans are back on top", 2155, left())
        // more than there was at first. The brews are still counted
        val d = repo.save(brew(c, a)); repo.left(a, 3000); assertEquals(3000, left()); repo.delete(d.id, true); assertEquals(3155, left()); repo.left(a, 0); assertEquals(0, left()); assertNull(repo.bag(a)!!.emptied)
    }
    @Test fun `a frozen bag is split and stays frozen`() = run {
        val c = kenya(); val a = bagOf(c).id; val x = LocalDate.of(2026, 12, 20); repo.freeze(a); repo.frozen(a, x); val s = repo.split(a, 500, "T1")!!
        assertEquals(x, repo.bag(s)!!.frozen); assertEquals(500, repo.bag(s)!!.leftTenths); repo.bag(a)!!.run { assertTrue(isFrozen); assertEquals(x, frozen); assertEquals(2000, leftTenths); assertEquals(6, ageDays(day)) }; assertEquals(6, repo.bag(s)!!.ageDays(day))
    }
    @Test fun `splitting keeps the roast date, and age stands still in the freezer`() = run {
        val c = kenya(); val a = bagOf(c).id; val s = repo.split(a, 503, "T1")!!
        assertEquals(1997, lib { it.bag(s) != null && it.bag(a)!!.usedTenths > 0 }.bag(a)!!.leftTenths)
        day = LocalDate.of(2027, 1, 20)
        assertEquals(12, repo.library.value.bag(s)!!.ageDays(day)); assertEquals(a, repo.library.value.coffee(c)!!.large!!.id)
        repo.takeOut(s); day = LocalDate.of(2027, 1, 22)
        val v = lib { it.bag(s)?.thawed != null }.coffee(c)!!
        assertEquals(14, v.large!!.ageDays(day)); assertEquals(s, v.large!!.id); assertTrue(repo.save(brew(c, s)).wasFrozen)
    }

    @Test fun `whether a coffee would be bought again is asked once, when it runs out`() = run {
        val c = kenya(); val a = bagOf(c).id; val b = repo.addBag(c, 2500, day, null); val two = lib { it.coffee(c)!!.bags.size == 2 }.coffee(c)!!.bags.map { it.id }
        repo.empty(two[0]); assertNull("there's more", lib { it.coffee(c)!!.open.size == 1 }.asks); repo.empty(two[1]); val l = lib { it.asks == c && it.coffee(c)!!.archived }; val drunk = brew(c, a).let { repo.save(it) }; assertNull("first how the last brew was", l.ranOut(drunk)); assertEquals(c, l.ranOut(drunk.copy(rating = Rating.Bad))!!.coffee.id); assertEquals(c, l.ranOut(null)!!.coffee.id); repo.asked(); assertNull(lib { it.asks == null }.coffee(c)!!.again)
        repo.again(c, Again.Maybe); lib { it.coffee(c)!!.again == Again.Maybe }; repo.undoEmpty(two[1]); repo.empty(two[1]); assertNull("it has an answer", lib { it.coffee(c)!!.archived }.asks); repo.again(c, null); lib { it.coffee(c)!!.again == null }
    }
    @Test fun `without bags a coffee is in the archive, a new bag brings it back with its brews`() = run {
        val c = kenya(tag = "T1"); val a = bagOf(c).id; repo.rate(repo.save(brew(c, a)).id, Rating.Great); repo.empty(a)
        lib { it.archive.size == 1 && it.open.isEmpty() }
        repo.addBag(c, 2500, day, "T1")
        val l = lib { it.open.size == 1 }
        assertTrue(l.archive.isEmpty()); assertEquals(Rating.Great, l.open[0].latestGreat!!.rating); assertNull(l.bag(a)!!.tag); assertEquals(l.open[0].large!!.id, repo.tag("T1")!!.id)
    }

    @Test fun `names are only used once`() = run {
        val c = kenya(); assertNull(repo.addCoffee(Coffee(name = "kenya kiambu"), 2500, day, null))
        val d = repo.addCoffee(Coffee(name = "Brazil"), 2500, day, null)!!
        assertFalse(repo.edit(Coffee(d, "Kenya Kiambu"))); assertFalse(repo.edit(Coffee(d, " "))); assertTrue(repo.edit(Coffee(c, "Kenya Kiambu", taste = listOf("plum"))))
    }

    @Test fun `deleting a profile leaves old brews as they were`() = run {
        val c = kenya(); repo.save(brew(c, bagOf(c).id)); val p = repo.saveProfile(Profile(0, listOf(Pour(3.0, 45), Pour(15.0, 75))))
        val q = repo.saveProfile(Profile(0, listOf(Pour(3.0, 30), Pour(15.0, 90)))); assertNotEquals(p, q)
        assertNotNull(repo.deleteProfile(1)); val l = lib { it.brews.isNotEmpty() && it.profiles.none { p -> p.id == 1L } && it.profiles.size == 3 }
        assertEquals("3x 6x 15x", l.brews[0].profile.name)
        repo.saveProfile(Profile.defaults[0]); assertEquals(4, lib { it.profiles.size == 4 }.profiles.size)
    }

    @Test fun `only what's missing is filled in`() {
        val c = Coffee(1, "Kenya", process = "Washed", country = "Kenya"); val found = mapOf(coffee.core.Info.Name to "Other", coffee.core.Info.Process to "Natural", coffee.core.Info.Country to "Kenya", coffee.core.Info.Region to "Kirinyaga", coffee.core.Info.Score to "87.5")
        assertEquals(c.copy(region = "Kirinyaga", score = 87.5), c.filled(found)); assertEquals("a region of another country", c.copy(score = 87.5), c.filled(found + (coffee.core.Info.Country to "Peru"))); assertEquals("Kirinyaga", Coffee(1, "K").filled(found).region)
    }
    @Test fun `words are never lost`() = run {
        assertEquals(TasteWord.PRESETS, lib { it.words.isNotEmpty() }.words); repo.words { l -> l.take(1).map { it.copy(name = "Acidic") } }; assertEquals(listOf("Acidic", "Bitter", "Dry", "Weak", "Strong", "Flat"), lib { it.words[0].name == "Acidic" }.words.map { it.name })
    }
    @Test fun `settings are kept`() = run {
        repo.settings { it.copy(extraG = 20, reminderMin = null, grinders = listOf(Grinder.K6)) }
        lib { it.settings.extraG == 20 && it.settings.reminderMin == null }.settings.run { assertNull(reminderMin); assertEquals(listOf(Grinder.K6), grinders) }
    }
}
