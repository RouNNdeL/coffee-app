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
    @After fun close() { scope.cancel(); db.close() }

    private fun run(f: suspend () -> Unit) = runBlocking { repo.prepare(); f() }
    private suspend fun lib(until: (Library) -> Boolean = { true }) = withTimeout(5000) { repo.library.first { it.loaded && until(it) } }
    private suspend fun kenya(start: Int = 2500, tag: String? = null) = repo.addCoffee(Coffee(name = "Kenya Kiambu"), start, LocalDate.of(2026, 12, 14), tag)!!
    private suspend fun bagOf(c: Long) = lib { it.coffee(c)?.large != null }.coffee(c)!!.large!!

    private fun brew(c: Long, bag: Long, parts: List<Part> = listOf(Part(bag, 155)), kettle: Int? = 90) =
        Brew(c, "Kenya Kiambu", bag, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 16, 60, 93, step = Step.Done, parts = parts, weighed = parts.sumOf { it.tenths }, dose = parts.sumOf { it.tenths } - 5,
            mixed = Mixed(2350, 63), kettleAt = kettle, track = Track(phase = Phase.Ended, t0 = 1, starts = listOf(0.0, 35.0), stops = listOf(9.0, 45.0), totals = listOf(46.0, 90.0), ended = Ended(120.0, 900, false)))

    @Test fun `what an older app saved is still there`() = runBlocking {
        val c = RuntimeEnvironment.getApplication(); val f = c.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        // built from the description of the first version
        val v1 = org.json.JSONObject(java.io.File("schemas/coffee.app.data.Db/1.json").readText()).getJSONObject("database"); android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(f, null).use { d ->
            v1.getJSONArray("entities").let { e -> (0 until e.length()).map(e::getJSONObject) }.forEach { e -> val t = e.getString("tableName"); d.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", t)); e.optJSONArray("indices")?.let { x -> (0 until x.length()).forEach { d.execSQL(x.getJSONObject(it).getString("createSql").replace("\${TABLE_NAME}", t)) } } }
            v1.getJSONArray("setupQueries").let { q -> (0 until q.length()).forEach { d.execSQL(q.getString(it)) } }; d.version = 1
            d.execSQL("insert into Coffee(id,name,taste,process,country,region,farm,variety,altitude,harvest,roaster,roastedFor,decaf) values(4,'Kenya','Maliny, czerwone porzeczki','myta','Kenia','Kirinyaga','Kaguyu','SL-28, sl 34','1700–1900 m n.p.m.','październik 2025','HAYB','Przelew',1)"); d.execSQL("insert into Coffee(id,name,taste,process,country,region,farm,variety,altitude,harvest,roaster,roastedFor,decaf) values(5,'Brazil','','','','','','','','','','',0)"); d.execSQL("insert into BagRow(id,coffeeId,startTenths,usedTenths,roasted,lastUsed) values(2,4,2500,300,20000,5)") }
        val now = Room.databaseBuilder(c, Db::class.java, "old.db").addMigrations(StructuredFacts).allowMainThreadQueries().build(); try { val x = now.copy(); assertEquals(listOf(KENYA, Coffee(5, "Brazil")), x.coffees); assertEquals(6, now.rows().add(Coffee(name = "New", website = "https://a.example/new"))); assertEquals("https://a.example/new", now.rows().coffee(6)!!.website); assertEquals(2200, x.bags.single().bag().leftTenths) } finally { now.close(); c.deleteDatabase("old.db") }
    }
    private val KENYA = Coffee(4, "Kenya", listOf("maliny", "czerwone porzeczki"), "Washed", "Kenya", "Kirinyaga", "Kaguyu", listOf("SL28", "SL34"), 1700, 1900, "Oct 2025", "HAYB", "Filter", true)
    @Test fun `a copy an older app made can be restored`() = runBlocking {
        val old = """{"format":1,"coffees":[{"id":4,"name":"Kenya","taste":"Maliny, czerwone porzeczki","process":"myta","country":"Kenia","region":"Kirinyaga","farm":"Kaguyu","variety":"SL-28, sl 34","altitude":"1700–1900 m n.p.m.","harvest":"październik 2025","roaster":"HAYB","roastedFor":"Przelew","decaf":true,"score":""}],"bags":[],"brews":[],"draws":[],"profiles":[],"settings":[]}"""
        val c = Copy.read(old); assertEquals(listOf(KENYA), c.coffees); assertEquals(Copy.FORMAT, c.format); assertEquals(c, Copy.read(json.encodeToString(Copy.serializer(), c))); listOf("[]", "{}", "{\"format\":1}", "x").forEach { try { Copy.read(it); fail(it) } catch (_: IllegalArgumentException) { } }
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
        repo.delete(one.id, false); assertEquals(2190, lib { it.brews.size == 1 }.bag(b)!!.leftTenths); assertEquals(0, repo.drawn(one.id))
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

    @Test fun `splitting keeps the roast date, and age stands still in the freezer`() = run {
        val c = kenya(); val a = bagOf(c).id; val s = repo.split(a, 503, "T1")!!
        assertEquals(1997, lib { it.bag(s) != null && it.bag(a)!!.usedTenths > 0 }.bag(a)!!.leftTenths)
        day = LocalDate.of(2027, 1, 20)
        assertEquals(12, repo.library.value.bag(s)!!.ageDays(day)); assertEquals(a, repo.library.value.coffee(c)!!.large!!.id)
        repo.takeOut(s); day = LocalDate.of(2027, 1, 22)
        val v = lib { it.bag(s)?.thawed != null }.coffee(c)!!
        assertEquals(14, v.large!!.ageDays(day)); assertEquals(s, v.large!!.id); assertTrue(repo.save(brew(c, s)).wasFrozen)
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

    @Test fun `settings from before the subtitles have the usual ones`() {
        val s = json.decodeFromString(Settings.serializer(), """{"words":["Sour","Cherry"]}"""); assertEquals("like lemon", s.hints["Sour"]); assertNull(s.hints["Cherry"])
        val none = s.copy(hints = emptyMap()); assertEquals(none, json.decodeFromString(Settings.serializer(), json.encodeToString(Settings.serializer(), none)))
    }
    @Test fun `settings are kept`() = run {
        repo.settings { it.copy(extraG = 20, reminderMin = null, grinders = listOf(Grinder.K6)) }
        lib { it.settings.extraG == 20 }.settings.run { assertNull(reminderMin); assertEquals(listOf(Grinder.K6), grinders) }
    }
}
