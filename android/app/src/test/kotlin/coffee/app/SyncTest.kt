package coffee.app

import androidx.room.Room
import coffee.app.data.*
import coffee.server.*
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
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob()); private val store by lazy { Store(dir.newFolder("nas")) }; private var nas = lazy { serve(store, 0, rates = Rates("http://127.0.0.1:${bank.address.port}/")) }; private val dbs = mutableListOf<Db>()
    private var open = false; private val asked = mutableListOf<String>(); private val bank = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { x -> asked += x.requestURI.query; val b = """[{"rate":4.0}]""".toByteArray(); x.sendResponseHeaders(if (open) 200 else 503, b.size.toLong()); x.responseBody.use { it.write(b) } }; start() }
    private inner class Phone(val name: String, var busy: Boolean = false) {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), Db::class.java).allowMainThreadQueries().build().also { dbs += it }; val repo = Repo(db, scope); val files: File = dir.newFolder(name)
        val server = Server(db, repo, RuntimeEnvironment.getApplication().getSharedPreferences(name, 0), scope, files, { busy }, quiet = 60_000)
        suspend fun <T : Sync> wait(what: Class<T>): T { return what.cast(withTimeout(5000) { server.state.first { what.isInstance(it) } })!! }
        suspend fun connect() { repo.prepare(); repo.library.first { it.loaded }; server.connect("127.0.0.1:${nas.value.address.port}") }
        suspend fun coffees(n: Int) { withTimeout(5000) { repo.library.first { it.coffees.size == n } } }
    }
    @After fun close() { runBlocking { scope.coroutineContext.job.cancelAndJoin() }; if (nas.isInitialized()) nas.value.stop(0); dbs.forEach { it.close() }; bank.stop(0) }

    @Test fun `everything comes back on a new phone`() = runBlocking {
        val a = Phone("a"); a.repo.prepare(); Sample.fill(a.db); a.coffees(5); a.connect(); a.wait(Sync.Done::class.java); assertEquals(5, store.about().coffees)
        val b = Phone("b"); b.connect(); val ask = b.wait(Sync.Ask::class.java); assertEquals(5, ask.there.coffees); assertEquals(0, ask.coffees); assertEquals("nothing is taken without asking", 0, b.db.copy().coffees.size)
        b.server.takeServer().join(); assertTrue("${b.server.state.value}", b.server.state.value is Sync.Done); assertEquals(a.db.copy(), b.db.copy()); assertTrue(a.db.copy().brews.size > 20)
        // it goes on from there: new ones don't get an old number
        b.repo.addCoffee(Coffee(name = "New"), 2500, null, null); b.coffees(6); b.server.sync(); assertEquals(6, store.about().coffees); assertEquals(1, store.older().size)
        a.server.sync(); a.wait(Sync.Ask::class.java); assertEquals("nor is anything overwritten", 6, store.about().coffees); assertEquals(5, a.db.copy().coffees.size)
    }
    @Test fun `the phone's data can win, and the server keeps the other`() = runBlocking {
        val a = Phone("a"); a.repo.prepare(); Sample.fill(a.db); a.coffees(5); a.connect(); a.wait(Sync.Done::class.java)
        val b = Phone("b"); b.repo.addCoffee(Coffee(name = "Mine"), 2500, null, null); b.coffees(1); b.connect(); b.wait(Sync.Ask::class.java); b.server.keepPhone().join(); assertTrue(b.server.state.value is Sync.Done); assertEquals(1, store.about().coffees); assertEquals(5, Store.describe(store.older().single().readBytes())!!.coffees)
        // what a phone had before a restore is kept on it
        a.server.sync(); a.wait(Sync.Ask::class.java); a.busy = true; a.server.takeServer().join(); assertEquals("not during a brew", 5, a.db.copy().coffees.size); a.busy = false; a.server.takeServer().join(); assertEquals(1, a.db.copy().coffees.size); assertEquals(5, json.decodeFromString<Copy>(File(a.files, "before-restore.json").readText()).coffees.size)
    }
    @Test fun `away from home, and an empty server`() = runBlocking {
        val a = Phone("a"); a.repo.addCoffee(Coffee(name = "One"), 2500, null, null); a.coffees(1); a.connect(); a.wait(Sync.Done::class.java); val port = nas.value.address.port
        nas.value.stop(0); a.repo.addCoffee(Coffee(name = "Two"), 2500, null, null); a.coffees(2); a.server.sync(); assertTrue((a.server.state.value as Sync.Away).at > 0)
        File(dir.root, "nas/copy.json").delete(); val again = serve(store, port); nas = lazyOf(again); a.server.sync(); assertTrue(a.server.state.value is Sync.Done); assertEquals(2, store.about().coffees)
        a.server.disconnect(); a.server.sync(); assertEquals(Sync.Off, a.server.state.value)
    }
    @Test fun `something else at that address, and a copy from a newer app`() = runBlocking {
        val other = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress(0), 0).apply { createContext("/") { x -> val b = "<html>router</html>".toByteArray(); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.write(b); x.close() }; start() }
        val a = Phone("a"); a.repo.addCoffee(Coffee(name = "One"), 2500, null, null); a.coffees(1); a.server.connect("127.0.0.1:${other.address.port}"); assertEquals("Not a coffee server", a.wait(Sync.Trouble::class.java).text); other.stop(0)
        store.put("""{"format":99,"coffees":[],"brews":[]}""".toByteArray(), ""); a.connect(); a.wait(Sync.Ask::class.java); a.server.takeServer().join(); assertTrue(a.server.state.value is Sync.Trouble); assertEquals(1, a.db.copy().coffees.size)
        store.put("""{"format":5,"coffees":[{"id":1,"name":"A"}],"purchases":[],"bags":[{"id":1,"purchaseId":7,"startTenths":5}],"brews":[],"draws":[],"profiles":[],"words":[],"settings":[]}""".toByteArray(), store.about().rev); a.server.sync(); a.wait(Sync.Ask::class.java); a.server.takeServer().join(); assertEquals("This copy is damaged", (a.server.state.value as Sync.Trouble).text); assertEquals("a broken copy changes nothing", "One", a.db.copy().coffees.single().name)
    }
    @Test fun `a price in euros is converted, and again for another currency`() = runBlocking { open = true
        val a = Phone("a"); a.connect(); a.wait(Sync.Done::class.java); val c = a.repo.addCoffee(Coffee(name = "One"), 2500, null, null, "18.50 EUR")!!; a.coffees(1); a.server.sync()
        suspend fun inside(home: String) = withTimeout(5000) { a.repo.library.first { it.coffee(c)!!.purchase!!.price!!.inside(home) != null }.coffee(c)!!.purchase!!.price!! }
        assertEquals(74.0, inside("PLN").inside("PLN")!!, .001); a.server.sync(); assertEquals("only once", 1, asked.size); assertTrue(a.server.state.value is Sync.Done)
        a.repo.settings { it.copy(currency = "CZK") }; withTimeout(5000) { a.repo.library.first { it.settings.currency == "CZK" } }; a.server.sync(); assertEquals("18.50 EUR", inside("CZK").text); assertTrue("${asked.last()}", "quotes=CZK" in asked.last())
        // no bank, no harm
        bank.stop(0); a.repo.settings { it.copy(currency = "GBP") }; withTimeout(5000) { a.repo.library.first { it.settings.currency == "GBP" } }; a.server.sync(); assertTrue(a.server.state.value is Sync.Done); assertNull(a.repo.library.value.coffee(c)!!.purchase!!.price!!.inside("GBP"))
    }
    @Test fun `a copy from before there were notes still counts`() { val c = Copy.read("""{"format":5,"coffees":[{"id":1,"name":"A"}],"purchases":[],"bags":[],"brews":[],"draws":[],"profiles":[],"words":[],"settings":[]}"""); assertEquals(Coffee(1, "A"), c.coffees.single()) }
    @Test fun addresses() { mapOf("nas" to "http://nas:8420", " 192.168.1.20 " to "http://192.168.1.20:8420", "nas:9000" to "http://nas:9000", "https://coffee.example/" to "https://coffee.example", "http://nas" to "http://nas", "" to null, "my nas" to null, "ftp://nas" to null, "nas/coffee" to null).forEach { (t, a) -> assertEquals(t, a, Server.address(t)) } }
}
