package coffee.app

import androidx.room.Room
import coffee.app.data.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.*
import java.io.*

/** A new version from the real server, up to where Android would take over. */
@RunWith(RobolectricTestRunner::class)
class UpdateTest {
    @get:Rule val dir = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob()); private val dbs = mutableListOf<Db>(); private val app by lazy { dir.newFolder("app") }
    private val started = lazy { Nas(File(dir.root, "nas"), app = app) }; private val nas get() = started.value; private var day = 1L; private val file = ByteArray(200_000) { (it * 3).toByte() }
    private fun db() = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), Db::class.java).allowMainThreadQueries().build().also { dbs += it }
    private fun offer(code: Int) { File(app, "c$code.apk").writeBytes(file); File(app, "news.txt").writeText("A wheel"); File(app, "output-metadata.json").writeText("""{"elements":[{"versionCode":$code,"versionName":"0.$code.0","outputFile":"c$code.apk"}]}""") }
    private fun kept(n: String) = RuntimeEnvironment.getApplication().getSharedPreferences(n, 0)
    private inner class Phone(name: String) { val db = db(); val repo = Repo(db, scope); val files: File = dir.newFolder(name); val server = Server(db, repo, kept(name), scope, files, quiet = 60_000); val got = mutableListOf<ByteArray>(); var no = false; val luggage = Luggage(files, db, 58)
        val updates = Updates(server, 58, kept("$name-update"), scope, object : Installer { override suspend fun install(size: Long, write: suspend (OutputStream) -> Unit): Boolean { val o = ByteArrayOutputStream(); write(o); got += o.toByteArray(); return no } }, luggage::pack) { day }
        suspend fun connect() { repo.prepare(); repo.library.first { it.loaded }; server.connect(nas); wait { server.state.value.let { it !is Sync.Looking && it !is Sync.Locked } } } }
    private suspend fun wait(f: () -> Boolean) = withTimeout(5000) { while (!f()) delay(10) }
    @After fun close() { runBlocking { scope.coroutineContext.job.cancelAndJoin() }; if (started.isInitialized()) nas.close(); dbs.forEach { it.close() } }

    @Test fun `asks once a day, and installs what the server has`() = runBlocking { offer(58); val a = Phone("a"); a.connect(); delay(100); assertNull("it has that one", a.updates.state.value); val u = a.updates
        offer(59); a.server.sync(); wait { u.asks.value }; assertEquals("0.59.0" to listOf("A wheel"), u.state.value!!.release.let { it.name to it.news })
        u.later(); a.server.sync(); delay(100); assertFalse("not again today", u.asks.value); assertEquals("in the settings it stays", 59, u.state.value!!.release.code); u.ask(); assertTrue(u.asks.value); u.later()
        day++; a.server.sync(); wait { u.asks.value }; a.no = true; u.install(); wait { a.got.size == 1 && !u.state.value!!.busy }; assertArrayEquals(file, a.got.single()); assertEquals("the user said no", "", u.state.value!!.trouble); assertTrue(File(a.files, "luggage-58.json").isFile)
        assertEquals("0.59.0", Updates.arrived(kept("a-update"))); assertNull("only once", Updates.arrived(kept("a-update")))
        offer(60); u.later(); a.server.sync(); wait { u.state.value!!.release.code == 60 }; assertTrue("another one is asked for again", u.asks.value)
    }
    @Test fun `a file that isn't the right one is never installed`() = runBlocking { offer(59); val a = Phone("a"); a.connect(); wait { a.updates.asks.value }; File(app, "c59.apk").writeBytes(file.reversedArray()); a.updates.install(); wait { a.updates.state.value!!.trouble.isNotEmpty() }; assertEquals("Couldn't download it", a.updates.state.value!!.trouble); assertTrue(a.got.isEmpty()) }
    @Test fun `offered too when the copy is from a newer app`() = runBlocking { nas.put("""{"format":99,"coffees":[],"brews":[]}"""); val a = Phone("a"); a.connect(); assertTrue(a.server.state.value is Sync.Trouble); a.server.shown.value = true; delay(100); offer(59); wait2 { a.updates.asks.value }; assertTrue(a.server.state.value is Sync.Trouble) }
    private suspend fun wait2(f: () -> Boolean) = withTimeout(9000) { while (!f()) delay(20) }
    @Test fun `everything is there after an update that empties the app`() = runBlocking { val a = Phone("a"); a.repo.prepare(); Sample.fill(a.db); a.repo.belongsTo("Ola"); a.connect(); wait { a.server.state.value is Sync.Done }; val sent = nas.about()
        a.repo.addCoffee(Coffee(name = "Not sent yet"), 2500, null, null); a.luggage.pack(); val was = a.db.copy(); a.server.disconnect()
        // the new version finds an empty database
        val b = db(); val l = Luggage(a.files, b, 59); assertTrue(l.here); l.unpack(); assertEquals(was, b.copy()); assertFalse(l.here); val r = Repo(b, scope); r.prepare(); assertEquals("Ola", withTimeout(5000) { r.library.first { it.loaded && it.coffees.size == 6 } }.let { it.name(it.who) })
        val s = Server(b, r, kept("again"), scope, a.files, quiet = 60_000); s.connect(nas); wait { s.state.value.let { it !is Sync.Looking && it !is Sync.Locked } }; assertTrue("nothing to ask", s.state.value is Sync.Done); assertEquals(sent.coffees + 1, nas.about().coffees)
    }
    @Test fun `an update that leaves the database alone changes nothing`() = runBlocking { val a = Phone("a"); a.repo.prepare(); Sample.fill(a.db); assertFalse(a.luggage.here); a.luggage.pack(); assertFalse("packed, but not updated", a.luggage.here); a.repo.addCoffee(Coffee(name = "Later"), 2500, null, null); val was = a.db.copy(); val l = Luggage(a.files, a.db, 59); l.unpack(); assertEquals(was, a.db.copy()); assertFalse(l.here) }
    @Test fun `what can't be read is kept`() = runBlocking { val a = Phone("a"); File(a.files, "luggage-57.json").writeText("{"); a.luggage.unpack(); assertFalse(a.luggage.here); assertTrue(File(a.files, "unread-luggage-57.json").isFile); a.repo.prepare() }
}
