@file:UseSerializers(DaySerializer::class)
package coffee.app.data

import android.content.SharedPreferences
import android.database.SQLException
import androidx.core.content.edit
import androidx.room.withTransaction
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import kotlinx.serialization.json.*
import kotlinx.serialization.*
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.encoding.*
import java.io.File
import java.io.IOException
import java.net.*
import java.time.LocalDate

object DaySerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("Day", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString("$value")
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
/** Everything the app keeps, as one text. The same data always gives the same text. */
@Serializable data class Copy(
    val format: Int = FORMAT, val coffees: List<Coffee>, val purchases: List<Purchase>, val bags: List<BagRow>, val brews: List<BrewRow>, val draws: List<DrawRow>, val profiles: List<ProfileRow>, val words: List<TasteWord>, val settings: List<SettingRow>, val records: List<RecordRow> = emptyList(),
    val people: List<Person> = listOf(Person(Person.FIRST)), val reviews: List<Review> = emptyList(), val opinions: List<Opinion> = emptyList(), /** The copies this one was made from, the newest last. */ val past: List<String> = emptyList(),
) {
    val blank get() = coffees.isEmpty() && brews.isEmpty()
    companion object {
    const val FORMAT = 11
    /** What this version of the app can use. */
    fun read(text: String): Copy = json.decodeFromString(serializer(), text).also { require(it.format in 5..FORMAT) { "another version" } }
} }

suspend fun Db.copy(): Copy = withTransaction { val r = rows(); Copy(coffees = r.coffees().first().sortedBy { it.id }, purchases = r.purchases().first().sortedBy { it.id }, bags = r.bags().first().sortedBy { it.id }, brews = r.brews().first().sortedBy { it.id }, draws = r.draws().sortedWith(compareBy({ it.brewId }, { it.bagId })), profiles = r.profiles().first().sortedBy { it.id }, words = r.words().first().sortedBy { it.id }, settings = r.settings().first().filter { it.name == Repo.SETTINGS }, records = r.records(), people = r.people().first().sortedBy { it.id }, reviews = r.reviews().first(), opinions = r.opinions().first()) }
/** Replaces everything, or nothing if something's wrong with [c]. */
suspend fun Db.restore(c: Copy) = withTransaction { val r = rows()
    r.dropDraws(); r.dropBrews(); r.dropBags(); r.dropPurchases(); r.dropCoffees(); r.dropProfiles(); r.dropWords(); r.dropSetting(Repo.SETTINGS); r.dropPeople()
    c.coffees.forEach { r.add(it) }; c.purchases.forEach { r.add(it) }; c.bags.forEach { r.add(it) }; c.brews.forEach { r.add(it) }; r.add(c.draws); c.records.forEach { r.add(it) }; c.profiles.forEach { r.add(it) }; r.set(c.words); c.settings.forEach { r.set(it) }; c.people.forEach { r.set(it) }; c.reviews.forEach { r.set(it) }; c.opinions.forEach { r.set(it) }
}

sealed interface Sync {
    data object Off : Sync
    data object Looking : Sync
    data class Done(val at: Long) : Sync
    /** Not reachable now. [at]: when it last worked, 0 for never. */
    data class Away(val at: Long) : Sync
    /** The server has something this phone doesn't know. Only the user can say which one counts. */
    data class Ask(val there: About, val coffees: Int, val brews: Int) : Sync
    data class Trouble(val text: String) : Sync
    /** The server wants its secret. [wrong]: it got one, but not that. */
    data class Locked(val wrong: Boolean) : Sync
}

/**
 * Keeps all phones the same through the server, which only has the newest copy of everything. The phone never waits for it.
 * The last copy both had is in a file, and the database says which one that is, so they can't disagree. If both have changed since, [merge] puts them together here.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class Server(private val db: Db, private val repo: Repo, private val kept: SharedPreferences, private val scope: CoroutineScope, private val files: File, private val busy: () -> Boolean = { false }, private val now: () -> Long = System::currentTimeMillis, quiet: Long = 3000, every: Long = 5000) {
    val address = MutableStateFlow(kept.getString("address", "").orEmpty())
    val state = MutableStateFlow<Sync>(if (address.value.isEmpty()) Sync.Off else Sync.Away(kept.getLong("at", 0)))
    /** The model the server asks, empty for none. */
    val model = MutableStateFlow(kept.getString("model", "").orEmpty())
    /** The app the server has, each time it says so. */
    val offered = MutableSharedFlow<Int>(replay = 1, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)
    /** Somebody looks at the app: then what others changed comes at once. */
    val shown = MutableStateFlow(false)
    private val one = Mutex(); private val rows = db.rows()
    init {
        scope.launch { repo.library.filter { it.loaded }.debounce(quiet).collect { sync() } }
        scope.launch { shown.collectLatest { while (it) { look(); delay(every) } } }
    }

    fun connect(text: String) { val a = address(text) ?: return; kept.edit(commit = true) { clear(); putString("address", a) }; address.value = a; state.value = Sync.Looking; scope.launch { sync() } }
    /** What the server asks for before it says anything. */
    fun unlock(secret: String) { val s = secret.trim(); if (s.isEmpty() || s.any { it.code !in 33..126 }) { state.value = Sync.Locked(true); return }; kept.edit(commit = true) { putString("secret", s) }; state.value = Sync.Looking; scope.launch { sync() } }
    fun disconnect() { kept.edit(commit = true) { clear() }; address.value = ""; model.value = ""; state.value = Sync.Off }

    suspend fun sync() = guarded { even(about()) }
    /** Only asks whether there's something new, which is quick. What the user has to look at first is left alone. */
    private suspend fun look() = guarded { val s = state.value; if (s is Sync.Locked || busy()) return@guarded
        // a newer app may be what helps
        if (s is Sync.Trouble) { try { about() } catch (_: IOException) { } catch (_: SerializationException) { }; return@guarded }
        val there = about(); if (s is Sync.Ask) { if (there.rev != s.there.rev) even(there) } else if (s !is Sync.Done || there.rev != marks().firstOrNull()) even(there) }
    private suspend fun even(first: About) { var there = first
        repeat(6) {
            val base = marks().firstOrNull()?.let { known(it) }; val my = mine(base)
            if (there.rev == my.rev) { done(my); return convert() }
            if (there.rev.isEmpty() || there.rev == base?.rev) {
                // if the answer gets lost, it's still known what was sent
                keep(my); mark(listOfNotNull(base?.rev ?: my.rev, my.rev))
                val (code, body) = call("PUT", "/copy", my.text, there.rev)
                when (code) { 200 -> { done(my); return convert() }; 409 -> there = json.decodeFromString<About>(body); else -> throw IOException("$code") }
            } else { if (!join(there, base)) return; there = about() }
        }
    }
    /** Brings what the server has into the phone. False if that can't be done now, or not without asking. */
    private suspend fun join(at: About, base: Kept?): Boolean {
        val (code, body) = call("GET", "/copy"); if (code != 200) throw IOException("$code"); if (withContext(Dispatchers.Default) { hash(body) } != at.rev) return true
        val there = try { withContext(Dispatchers.Default) { Copy.read(body) } } catch (_: IllegalArgumentException) { state.value = Sync.Trouble("This copy is from another version of the app"); return false }
        fun has(rev: String) = rev == at.rev || rev.take(SHORT) in there.past
        val was = marks().getOrNull(1)?.takeIf(::has)?.let { known(it) } ?: base?.takeIf { has(it.rev) }; val new = Kept(body, at.rev, there)
        if (was == null && !db.copy().let { it.blank || it.copy(past = emptyList()) == there.copy(format = Copy.FORMAT, past = emptyList()) }) { ask(at); return false }
        if (busy()) return false
        return take(new) { if (was == null) there else withContext(Dispatchers.Default) { merge(was.copy, it, there) } }
    }
    /** From now on [new] is what both had. All of it or nothing. */
    private suspend fun take(new: Kept, what: suspend (Copy) -> Copy): Boolean { keep(new)
        return try { db.withTransaction { db.restore(what(db.copy())); mark(listOf(new.rev)) }; true } catch (_: SQLException) { state.value = Sync.Trouble("This copy is damaged"); false } }
    /** Prices in another currency. What can't be converted now is tried again with the next sync. */
    private suspend fun convert() { val l = repo.library.value; val home = l.settings.currency
        l.coffees.flatMap { it.purchases }.mapNotNull { b -> b.price?.takeIf { it.inside(home) == null }?.let { b.id to it } }.groupBy { (_, p) -> p.currency to p.day }.forEach { (k, all) ->
            val rate = try { val (code, body) = call("GET", "/rate?from=${k.first}&to=$home&day=${LocalDate.ofEpochDay(k.second)}"); if (code == 200) json.decodeFromString<Rate>(body).rate else null } catch (_: IOException) { return } catch (_: SerializationException) { null }
            if (rate != null) all.forEach { (id, p) -> repo.rate(id, p, home, rate) }
        }
    }
    fun retry() = scope.launch { sync() }
    /** The phone's data counts. The server puts its own away under its date. */
    fun keepPhone() = scope.launch { guarded { val a = state.value as? Sync.Ask ?: return@guarded; val my = mine(null); val (code, body) = call("PUT", "/copy", my.text, a.there.rev)
        when (code) { 200 -> done(my); 409 -> ask(json.decodeFromString<About>(body)); else -> throw IOException("$code") } } }
    /** The server's data counts. What was on the phone is kept in a file. */
    fun takeServer() = scope.launch { guarded { val a = state.value as? Sync.Ask ?: return@guarded
        if (busy()) return@guarded
        val (code, body) = call("GET", "/copy"); if (code != 200) throw IOException("$code"); if (withContext(Dispatchers.Default) { hash(body) } != a.there.rev) return@guarded ask(about())
        val c = try { withContext(Dispatchers.Default) { Copy.read(body) } } catch (_: IllegalArgumentException) { state.value = Sync.Trouble("This copy is from another version of the app"); return@guarded }
        val my = mine(null); withContext(Dispatchers.IO) { File(files, "before-restore.json").writeText(my.text) }
        if (take(Kept(body, a.there.rev, c)) { c }) even(about())
    } }

    private suspend fun guarded(f: suspend () -> Unit) = one.withLock {
        val a = address.value; if (a.isEmpty()) return@withLock
        try { f() } catch (_: Refused) { state.value = Sync.Locked(kept.contains("secret")) } catch (e: SerializationException) { state.value = Sync.Trouble("Not a coffee server") } catch (_: IOException) { state.value = Sync.Away(kept.getLong("at", 0)) }
        if (address.value != a) state.value = if (address.value.isEmpty()) Sync.Off else Sync.Looking
    }
    private class Refused : IOException()
    /** One state of everything, and its name. */
    private class Kept(val text: String, val rev: String, val copy: Copy)
    private var last: Kept? = null
    private suspend fun marks() = rows.setting(MARKS)?.split(' ').orEmpty()
    private suspend fun mark(revs: List<String>) = rows.set(SettingRow(MARKS, revs.joinToString(" ")))
    private fun file(rev: String) = File(files, "$FILE$rev.json")
    private suspend fun known(rev: String): Kept? = last?.takeIf { it.rev == rev } ?: withContext(Dispatchers.IO) { try { val t = file(rev).readText(); if (hash(t) == rev) Kept(t, rev, Copy.read(t)).also { last = it } else null } catch (_: IOException) { null } catch (_: IllegalArgumentException) { null } }
    private suspend fun keep(k: Kept) = withContext(Dispatchers.IO) { val f = file(k.rev); if (!f.exists()) { val t = File(files, "$FILE.new"); t.outputStream().use { it.write(k.text.toByteArray()); it.fd.sync() }; if (!t.renameTo(f)) throw IOException("$f") } }
    /** The library gets long, and the main thread has a screen to draw. */
    private suspend fun mine(base: Kept?): Kept { val c = db.copy(); fun kept(past: List<String>) = c.copy(past = past).let { val t = json.encodeToString(Copy.serializer(), it); Kept(t, hash(t), it) }
        return withContext(Dispatchers.Default) { if (base == null) kept(emptyList()) else if (c.copy(format = base.copy.format, past = base.copy.past) == base.copy) base else kept((base.copy.past + base.rev.take(SHORT)).takeLast(PAST)) } }
    /** The server has this one now, so it's the one both know. */
    private suspend fun done(k: Kept) { if (marks() != listOf(k.rev)) { keep(k); mark(listOf(k.rev)) }; last = k
        withContext(Dispatchers.IO) { files.listFiles { f -> f.name.startsWith(FILE) && f.name != file(k.rev).name }?.forEach { it.delete() } }
        kept.edit { putLong("at", now()) }; state.value = Sync.Done(kept.getLong("at", 0)) }
    private fun ask(there: About) { val l = repo.library.value; state.value = Sync.Ask(there, l.coffees.size, l.all.size) }
    private suspend fun about(): About { val (code, body) = call("GET", "/about"); if (code != 200) throw SerializationException(); return json.decodeFromString<About>(body).also { a -> model.value = a.model; kept.edit { putString("model", a.model) }; offered.tryEmit(a.app) } }
    /** What's known about the app there. Null: it can't say now. */
    suspend fun release(): Release? = try { val (code, body) = call("GET", "/app"); if (code == 200) json.decodeFromString<Release>(body) else null } catch (_: IOException) { null } catch (_: SerializationException) { null }
    /** All of the app, or an IOException. */
    suspend fun download(r: Release, to: java.io.OutputStream, part: (Float) -> Unit) = withContext(Dispatchers.IO) { val c = open("GET", "/app.apk", 20_000)
        try { if (c.responseCode != 200) throw IOException("${c.responseCode}"); val sum = java.security.MessageDigest.getInstance("SHA-256"); val b = ByteArray(1 shl 16); var n = 0L; var told = 0
            c.inputStream.use { while (true) { ensureActive(); val k = it.read(b); if (k < 0) break; n += k; if (n > r.size) throw IOException("too long"); to.write(b, 0, k); sum.update(b, 0, k); val p = (n * 100 / r.size).toInt(); if (p != told) { told = p; part(p / 100f) } } }
            if (n != r.size || sum.digest().toHexString() != r.sha) throw IOException("another file")
        } finally { c.disconnect() } }
    /** Lets the server's model read it. Null: there's no server to ask. */
    suspend fun read(ask: Ask): Answer? { if (address.value.isEmpty()) return null
        return try { val (code, body) = call("POST", "/read", json.encodeToString(Question.serializer(), Model.question(ask)), wait = 90_000); if (code != 200) return Answer(trouble = Answer.FAILED)
            val r = json.decodeFromString<Reply>(body); if (r.trouble.isNotEmpty()) Answer(trouble = r.trouble) else withContext(Dispatchers.Default) { Model.understood(r.text, ask) }?.let { Answer(it) } ?: Answer(trouble = Answer.FAILED) } catch (_: IOException) { Answer(trouble = "Can't reach the server") } catch (_: SerializationException) { Answer(trouble = Answer.FAILED) } }
    private fun open(method: String, path: String, wait: Int) = ((try { URI(address.value + path).toURL() } catch (e: Exception) { throw IOException(e) }).openConnection() as HttpURLConnection).also { c ->
        c.requestMethod = method; kept.getString("secret", null)?.let { c.setRequestProperty("Authorization", "Bearer $it") }; c.connectTimeout = 5000; c.readTimeout = wait; c.useCaches = false; c.instanceFollowRedirects = false }
    private suspend fun call(method: String, path: String, body: String? = null, on: String = "", wait: Int = 20_000): Pair<Int, String> = withContext(Dispatchers.IO) {
        val c = open(method, path, wait)
        try {
            if (body != null) { val b = body.toByteArray(); c.doOutput = true; c.setRequestProperty("Based-On", on); c.setRequestProperty("Content-Type", "application/json"); c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
            val code = c.responseCode; if (code == 401) throw Refused(); code to ((if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty())
        } finally { c.disconnect() }
    }
    companion object {
        private const val MARKS = "synced"; private const val FILE = "synced-"; private const val SHORT = 12; private const val PAST = 2000
        fun hash(s: String) = About.rev(s.toByteArray())
        /** "nas" and "192.168.1.5" get http and the usual port; a full address stays as it is. */
        fun address(text: String): String? { val t = text.trim().trimEnd('/'); if (t.isEmpty() || t.any { it.isWhitespace() }) return null
            val full = if ("://" in t) t else "http://$t"; val u = runCatching { URI(full) }.getOrNull(); if (u?.host == null || u.scheme !in setOf("http", "https") || !u.path.isNullOrEmpty()) return null
            return if (u.port < 0 && "://" !in t) "$full:8420" else full }
    }
}
