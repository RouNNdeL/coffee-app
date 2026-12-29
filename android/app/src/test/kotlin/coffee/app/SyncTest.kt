package coffee.app

import androidx.room.Room
import coffee.app.brew.*
import coffee.app.data.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** Phones against the real server. */
@RunWith(RobolectricTestRunner::class)
class SyncTest {
    @get:Rule val dir = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob()); private fun nas(port: Int = 0) = Nas(File(dir.root, "nas"), port, bank = "http://127.0.0.1:${bank.address.port}/"); private var started = lazy { nas() }; private val nas get() = started.value; private val dbs = mutableListOf<Db>()
    private var open = false; private val asked = mutableListOf<String>(); private val bank = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { x -> asked += x.requestURI.query; val b = """[{"rate":4.0}]""".toByteArray(); x.sendResponseHeaders(if (open) 200 else 503, b.size.toLong()); x.responseBody.use { it.write(b) } }; start() }
    private inner class Phone(val name: String, var busy: Boolean = false) {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), Db::class.java).allowMainThreadQueries().build().also { dbs += it }; val repo = Repo(db, scope); val files: File = dir.newFolder(name)
        val server = Server(db, repo, RuntimeEnvironment.getApplication().getSharedPreferences(name, 0), scope, files, { busy }, quiet = 60_000)
        suspend fun <T : Sync> wait(what: Class<T>): T { return what.cast(withTimeout(5000) { server.state.first { what.isInstance(it) } })!! }
        suspend fun connect() { repo.prepare(); repo.library.first { it.loaded }; server.connect(nas) }
        suspend fun coffees(n: Int) { withTimeout(5000) { repo.library.first { it.coffees.size == n } } }
    }
    @After fun close() { runBlocking { scope.coroutineContext.job.cancelAndJoin() }; if (started.isInitialized()) nas.close(); dbs.forEach { it.close() }; bank.stop(0) }

    @Test fun `everything comes back on a new phone`() = runBlocking {
        val a = Phone("a"); a.repo.prepare(); Sample.fill(a.db); a.coffees(5); a.connect(); a.wait(Sync.Done::class.java); assertEquals(5, nas.about().coffees)
        val b = Phone("b"); b.connect(); b.wait(Sync.Done::class.java); assertEquals("an empty phone has nothing to ask about", a.db.copy(), b.db.copy()); assertTrue(a.db.copy().brews.size > 20); assertEquals("and changes nothing", 0, nas.older().size)
        // it goes on from there: new ones don't get an old number
        b.repo.addCoffee(Coffee(name = "New"), 2500, null, null); b.coffees(6); b.server.sync(); assertEquals(6, nas.about().coffees); assertEquals(1, nas.older().size)
        a.server.sync(); assertTrue(a.server.state.value is Sync.Done); assertEquals(b.db.copy(), a.db.copy()); assertEquals("nothing new to save", 1, nas.older().size)
    }
    @Test fun `both say for themselves whether they'd buy it again`() = runBlocking {
        val a = Phone("a"); a.repo.prepare(); Sample.fill(a.db); a.coffees(5); a.repo.belongsTo("Kris"); a.connect(); a.wait(Sync.Done::class.java); val b = Phone("b"); b.connect(); b.wait(Sync.Done::class.java); b.repo.belongsTo("Ola")
        a.repo.again(1, Again.Yes); b.repo.again(1, Again.No); b.repo.again(2, Again.Maybe); a.server.sync(); b.server.sync(); a.server.sync(); assertEquals(a.db.copy(), b.db.copy()); assertEquals(3, a.db.copy().opinions.size)
        withTimeout(5000) { a.repo.library.first { it.coffee(1)!!.again == Again.Yes && it.coffee(2)!!.again == null }; b.repo.library.first { it.coffee(1)!!.again == Again.No && it.coffee(2)!!.again == Again.Maybe } }
        // gone with its coffee, even if the other one just said something about it
        a.repo.deleteCoffee(2); b.repo.again(2, Again.Yes); a.server.sync(); b.server.sync(); assertEquals(b.db.copy().coffees.map { it.id }.toSet(), b.db.copy().run { (coffees.map { it.id } + opinions.map { it.coffeeId }).toSet() })
    }
    @Test fun `an imported backup goes to the server and the other phones`() = runBlocking {
        val a = Phone("a"); a.repo.prepare(); Sample.fill(a.db); a.coffees(5); a.connect(); a.wait(Sync.Done::class.java); val b = Phone("b"); b.connect(); b.wait(Sync.Done::class.java); val was = a.repo.copy()
        b.repo.deleteCoffee(1); b.repo.addCoffee(Coffee(name = "Later"), 2500, null, null); b.server.sync(); a.server.sync(); assertEquals(b.db.copy(), a.db.copy()); assertNotEquals(was, a.db.copy())
        a.repo.replace(was); a.server.sync(); b.server.sync(); assertTrue(b.server.state.value is Sync.Done); assertEquals(was, a.db.copy()); assertEquals(was, b.db.copy())
    }
    @Test fun `the phone's data can win, and the server keeps the other`() = runBlocking {
        val a = Phone("a"); a.repo.prepare(); Sample.fill(a.db); a.coffees(5); a.connect(); a.wait(Sync.Done::class.java)
        val b = Phone("b"); b.repo.addCoffee(Coffee(name = "Mine"), 2500, null, null); b.coffees(1); b.connect(); b.wait(Sync.Ask::class.java); b.server.keepPhone().join(); assertTrue(b.server.state.value is Sync.Done); assertEquals(1, nas.about().coffees); assertEquals(5, json.decodeFromString<Copy>(nas.older().single().readText()).coffees.size)
        // what a phone had before a restore is kept on it
        a.server.sync(); a.wait(Sync.Ask::class.java); a.busy = true; a.server.takeServer().join(); assertEquals("not during a brew", 5, a.db.copy().coffees.size); a.busy = false; a.server.takeServer().join(); assertEquals(1, a.db.copy().coffees.size); assertEquals(5, json.decodeFromString<Copy>(File(a.files, "before-restore.json").readText()).coffees.size)
    }
    @Test fun `a server with a secret`() = runBlocking { val a = Phone("a"); a.repo.addCoffee(Coffee(name = "One"), 2500, null, null); a.coffees(1); a.server.connect(nas.address); assertEquals(Sync.Locked(false), a.wait(Sync.Locked::class.java))
        a.server.unlock("not this one"); assertEquals(Sync.Locked(true), withTimeout(5000) { a.server.state.first { it == Sync.Locked(true) } }); a.server.unlock("nor-this-one"); withTimeout(5000) { a.server.state.first { it == Sync.Looking }; a.server.state.first { it == Sync.Locked(true) } }; assertEquals(0, nas.about().coffees)
        a.server.unlock(" correct-horse-battery "); a.wait(Sync.Done::class.java); assertEquals(1, nas.about().coffees); assertNotNull(a.server.read(Ask("2026-12-27", page = listOf("x"))))
        // another server never hears the first one's secret
        a.server.disconnect(); a.server.connect(nas.address); assertEquals(Sync.Locked(false), a.wait(Sync.Locked::class.java)) }
    @Test fun `away from home, and an empty server`() = runBlocking {
        val a = Phone("a"); a.repo.addCoffee(Coffee(name = "One"), 2500, null, null); a.coffees(1); a.connect(); a.wait(Sync.Done::class.java); val port = nas.port
        nas.close(); a.repo.addCoffee(Coffee(name = "Two"), 2500, null, null); a.coffees(2); a.server.sync(); assertTrue((a.server.state.value as Sync.Away).at > 0)
        nas.forget(); started = lazyOf(nas(port)); a.server.sync(); assertTrue(a.server.state.value is Sync.Done); assertEquals(2, nas.about().coffees)
        a.server.disconnect(); a.server.sync(); assertEquals(Sync.Off, a.server.state.value)
    }
    @Test fun `something else at that address, and a copy from a newer app`() = runBlocking {
        val other = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress(0), 0).apply { createContext("/") { x -> val b = "<html>router</html>".toByteArray(); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.write(b); x.close() }; start() }
        val a = Phone("a"); a.repo.addCoffee(Coffee(name = "One"), 2500, null, null); a.coffees(1); a.server.connect("127.0.0.1:${other.address.port}"); assertEquals("Not a coffee server", a.wait(Sync.Trouble::class.java).text); other.stop(0)
        nas.put("""{"format":99,"coffees":[],"brews":[]}"""); a.connect(); assertEquals("This copy is from another version of the app", a.wait(Sync.Trouble::class.java).text); assertEquals(1, a.db.copy().coffees.size)
        nas.put("""{"format":5,"coffees":[{"id":1,"name":"A"}],"purchases":[],"bags":[{"id":1,"purchaseId":7,"startTenths":5}],"brews":[],"draws":[],"profiles":[],"words":[],"settings":[]}"""); a.server.sync(); a.wait(Sync.Ask::class.java); a.server.takeServer().join(); assertEquals("This copy is damaged", (a.server.state.value as Sync.Trouble).text); assertEquals("a broken copy changes nothing", "One", a.db.copy().coffees.single().name)
    }
    @Test fun `a price in euros is converted, and again for another currency`() = runBlocking { open = true
        val a = Phone("a"); a.connect(); a.wait(Sync.Done::class.java); val c = a.repo.addCoffee(Coffee(name = "One"), 2500, null, null, "18.50 EUR")!!; a.coffees(1); a.server.sync()
        suspend fun inside(home: String) = withTimeout(5000) { a.repo.library.first { it.coffee(c)!!.purchase!!.price!!.inside(home) != null }.coffee(c)!!.purchase!!.price!! }
        assertEquals(74.0, inside("PLN").inside("PLN")!!, .001); a.server.sync(); assertEquals("only once", 1, asked.size); assertTrue(a.server.state.value is Sync.Done)
        a.repo.settings { it.copy(currency = "CZK") }; withTimeout(5000) { a.repo.library.first { it.settings.currency == "CZK" } }; a.server.sync(); assertEquals("18.50 EUR", inside("CZK").text); assertTrue("${asked.last()}", "quotes=CZK" in asked.last())
        // no bank, no harm
        bank.stop(0); a.repo.settings { it.copy(currency = "GBP") }; withTimeout(5000) { a.repo.library.first { it.settings.currency == "GBP" } }; a.server.sync(); assertTrue(a.server.state.value is Sync.Done); assertNull(a.repo.library.value.coffee(c)!!.purchase!!.price!!.inside("GBP"))
    }
    /** Two phones that both have the sample. */
    private suspend fun two(): Pair<Phone, Phone> { val a = Phone("a"); a.repo.prepare(); Sample.fill(a.db); a.coffees(5); a.connect(); a.wait(Sync.Done::class.java); a.repo.belongsTo("Ola"); a.server.sync()
        val b = Phone("b"); b.connect(); b.wait(Sync.Done::class.java); b.coffees(5); b.repo.belongsTo("Maja"); b.server.sync(); a.server.sync(); assertEquals(b.db.copy(), a.db.copy()); return a to b }
    /** Everything has gone around, and both have the same. */
    private suspend fun same(a: Phone, b: Phone): Copy { a.server.sync(); b.server.sync(); a.server.sync(); assertTrue("${a.server.state.value}", a.server.state.value is Sync.Done); assertTrue("${b.server.state.value}", b.server.state.value is Sync.Done); val c = a.db.copy(); assertEquals(c, b.db.copy()); return c }
    private fun brew(bag: BagRow, coffee: Long, tenths: Int) = Brew(coffee, "", bag.id, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 16, 60, 93, step = Step.Done, parts = listOf(Part(bag.id, tenths)), weighed = tenths, dose = tenths, track = Track(phase = Phase.Ended, t0 = 1, ended = Ended(120.0, 900, false)))

    @Test fun `what both changed while apart comes together`() = runBlocking { val (a, b) = two(); val c = a.db.copy(); val p = c.purchases.first { it.coffeeId == 1L }; val bag = c.bags.first { it.purchaseId == p.id && it.emptied == null }
        assertEquals(listOf("Ola", "Maja"), c.people.map { it.name }); assertEquals("what was there belongs to the first one", setOf(1L), c.brews.map { it.by }.toSet())
        // from the same bag, a coffee each, and two things about the same one
        val x = a.repo.save(brew(bag, 1, 150)); val y = b.repo.save(brew(bag, 1, 180)); a.repo.addCoffee(Coffee(name = "From a"), 2500, null, null); b.repo.addCoffee(Coffee(name = "From b"), 2500, null, null)
        val one = c.coffees.first { it.id == 1L }; a.repo.edit(one.copy(roaster = "A")); b.repo.edit(one.copy(note = "B", roaster = "B")); a.repo.join(y.id, Rating.Bad, emptyList(), "not there yet")
        a.repo.settings { it.copy(extraG = 20) }; b.repo.settings { it.copy(currency = "CZK", motion = false) }
        val n = same(a, b); assertEquals("both amounts are gone", bag.usedTenths + 330, n.bags.first { it.id == bag.id }.usedTenths); assertTrue(n.brews.map { it.id }.containsAll(listOf(x.id, y.id))); assertEquals(listOf("From a", "From b"), n.coffees.map { it.name }.takeLast(2).sorted())
        n.coffees.first { it.id == 1L }.let { assertEquals("the later one", "B", it.roaster); assertEquals("B", it.note) }; assertTrue("a brew it never had can't be joined", n.reviews.isEmpty())
        val l = withTimeout(5000) { a.repo.library.first { it.settings.currency == "CZK" } }; assertEquals(20, l.settings.extraG); assertTrue("that's only for Maja", l.settings.motion); assertFalse(b.repo.library.value.settings.motion)
        // joined, then thrown away by who made it
        a.repo.join(y.id, Rating.Great, listOf(1), "good"); assertEquals(Rating.Great, same(a, b).reviews.single().rating); b.repo.delete(y.id, true); a.repo.taste(y.id, listOf(2), "still good"); same(a, b).let { m -> assertTrue(m.reviews.isEmpty()); assertTrue(m.brews.none { it.id == y.id }); assertEquals(bag.usedTenths + 150, m.bags.first { it.id == bag.id }.usedTenths) }
    }
    @Test fun `what's thrown away on one phone and used on the other stays`() = runBlocking { val (a, b) = two(); val c = a.db.copy(); val p = c.purchases.first { it.coffeeId == 1L }; val bag = c.bags.first { it.purchaseId == p.id && it.emptied == null }
        a.repo.deleteCoffee(1); a.repo.deleteCoffee(4); val y = b.repo.save(brew(bag, 1, 180)); val n = same(a, b)
        assertTrue(n.coffees.any { it.id == 1L }); assertTrue(n.coffees.none { it.id == 4L }); assertEquals("the old ones are gone", listOf(y.id), n.brews.filter { it.coffeeId == 1L }.map { it.id })
    }
    @Test fun `one tag, one word and one bag more or less on two phones`() = runBlocking { val (a, b) = two(); val c = a.db.copy(); val free = c.bags.filter { it.tag == null }.take(2); val brews = c.brews.take(2).map { it.id }
        a.repo.retag(free[0].id, "T9"); b.repo.retag(free[1].id, "T9"); a.repo.word(brews[0], "Soapy"); b.repo.word(b.repo.save(brew(free[1], 1, 100)).id, "soapy")
        val n = same(a, b); assertEquals(1, n.bags.count { it.tag == "T9" }); val w = n.words.single { it.name.equals("soapy", true) }; assertEquals(2, n.brews.count { w.id in it.words })
    }
    @Test fun `an answer that got lost counts nothing twice`() = runBlocking { val (a, b) = two(); val c = a.db.copy(); val p = c.purchases.first { it.coffeeId == 1L }; val bag = c.bags.first { it.purchaseId == p.id && it.emptied == null }; fun used(x: Copy) = x.bags.first { it.id == bag.id }.usedTenths - bag.usedTenths
        // the server takes it, but the phone never hears of it
        val port = nas.port; nas.close(); var lose = true; val real = nas(); started = lazyOf(real); val between = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress(port), 0).apply { createContext("/") { x ->
            val r = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI("http://${real.address}${x.requestURI}")).method(x.requestMethod, java.net.http.HttpRequest.BodyPublishers.ofByteArray(x.requestBody.readBytes())).apply { listOf("Based-On", "Authorization").forEach { h -> x.requestHeaders.getFirst(h)?.let { header(h, it) } } }.build(), java.net.http.HttpResponse.BodyHandlers.ofByteArray())
            if (x.requestMethod == "PUT" && lose) { lose = false; x.close() } else { x.sendResponseHeaders(r.statusCode(), r.body().size.toLong()); x.responseBody.use { it.write(r.body()) } } }; start() }
        try { a.repo.save(brew(bag, 1, 150)); a.server.sync(); assertTrue("${a.server.state.value}", a.server.state.value is Sync.Away); assertEquals(150, used(json.decodeFromString(real.copy())))
            b.repo.save(brew(bag, 1, 100)); b.server.sync(); a.repo.save(brew(bag, 1, 10)); assertEquals(260, used(same(a, b)))
        } finally { between.stop(0) }
    }
    @Test fun `not while brewing, and what's new comes while the app is open`() = runBlocking { val (a, b) = two(); b.repo.addCoffee(Coffee(name = "New"), 2500, null, null); b.server.sync(); a.busy = true; a.server.sync(); assertEquals(5, a.db.copy().coffees.size); a.busy = false
        a.server.shown.value = true; a.coffees(6); a.server.shown.value = false }
    @Test fun `a new empty server gets all of it, and both go on`() = runBlocking { val (a, b) = two(); nas.forget(); a.server.disconnect(); a.server.connect(nas); a.wait(Sync.Done::class.java); b.repo.addCoffee(Coffee(name = "New"), 2500, null, null); assertEquals(6, same(a, b).coffees.size) }
    @Test fun `a copy from before there were people belongs to the first one`() = runBlocking { val a = Phone("a"); a.repo.prepare(); Sample.fill(a.db); a.coffees(5); val c = a.db.copy(); val old = kotlinx.serialization.json.JsonObject(json.encodeToJsonElement(Copy.serializer(), c).let { it as kotlinx.serialization.json.JsonObject } - setOf("people", "reviews", "past") + ("format" to kotlinx.serialization.json.JsonPrimitive(5))).toString()
        nas.put(old); val b = Phone("b"); b.connect(); b.wait(Sync.Done::class.java); assertEquals(c, b.db.copy()); b.repo.belongsTo("Ola"); assertEquals(c.brews.size, withTimeout(5000) { b.repo.library.first { it.name(it.who) == "Ola" } }.brews.size); b.server.sync(); assertEquals(Copy.FORMAT, Copy.read(nas.copy()).format) }
    @Test fun `a copy from before there were notes still counts`() { val c = Copy.read("""{"format":5,"coffees":[{"id":1,"name":"A"}],"purchases":[],"bags":[],"brews":[],"draws":[],"profiles":[],"words":[],"settings":[]}"""); assertEquals(Coffee(1, "A"), c.coffees.single()) }
    @Test fun addresses() { mapOf("nas" to "http://nas:8420", " 192.168.1.20 " to "http://192.168.1.20:8420", "nas:9000" to "http://nas:9000", "https://coffee.example/" to "https://coffee.example", "http://nas" to "http://nas", "" to null, "my nas" to null, "ftp://nas" to null, "nas/coffee" to null).forEach { (t, a) -> assertEquals(t, a, Server.address(t)) } }
}
