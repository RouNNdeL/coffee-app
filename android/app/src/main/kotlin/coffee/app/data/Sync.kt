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
) { companion object {
    const val FORMAT = 5
    /** Only what this version of the app wrote. */
    fun read(text: String): Copy = json.decodeFromString(serializer(), text).also { require(it.format == FORMAT) { "another version" } }
} }

suspend fun Db.copy(): Copy = withTransaction { val r = rows(); Copy(coffees = r.coffees().first().sortedBy { it.id }, purchases = r.purchases().first().sortedBy { it.id }, bags = r.bags().first().sortedBy { it.id }, brews = r.brews().first().sortedBy { it.id }, draws = r.draws().sortedWith(compareBy({ it.brewId }, { it.bagId })), profiles = r.profiles().first().sortedBy { it.id }, words = r.words().first().sortedBy { it.id }, settings = r.settings().first().sortedBy { it.name }, records = r.records()) }
/** Replaces everything, or nothing if something's wrong with [c]. */
suspend fun Db.restore(c: Copy) = withTransaction { val r = rows()
    r.dropDraws(); r.dropBrews(); r.dropBags(); r.dropPurchases(); r.dropCoffees(); r.dropProfiles(); r.dropWords(); r.dropSettings()
    c.coffees.forEach { r.add(it) }; c.purchases.forEach { r.add(it) }; c.bags.forEach { r.add(it) }; c.brews.forEach { r.add(it) }; r.add(c.draws); c.records.forEach { r.add(it) }; c.profiles.forEach { r.add(it) }; r.set(c.words); c.settings.forEach { r.set(it) }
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
}

/** Keeps the server's copy the same as the phone's. The phone never waits for it. */
@OptIn(FlowPreview::class)
class Server(private val db: Db, private val repo: Repo, private val kept: SharedPreferences, private val scope: CoroutineScope, private val files: File, private val busy: () -> Boolean = { false }, private val now: () -> Long = System::currentTimeMillis, quiet: Long = 3000) {
    val address = MutableStateFlow(kept.getString("address", "").orEmpty())
    val state = MutableStateFlow<Sync>(if (address.value.isEmpty()) Sync.Off else Sync.Away(kept.getLong("at", 0)))
    /** The model the server asks, empty for none. */
    val model = MutableStateFlow(kept.getString("model", "").orEmpty())
    private val one = Mutex(); private val rev get() = kept.getString("rev", "").orEmpty()
    init { scope.launch { repo.library.filter { it.loaded }.debounce(quiet).collect { sync() } } }

    fun connect(text: String) { val a = address(text) ?: return; kept.edit(commit = true) { clear(); putString("address", a) }; address.value = a; state.value = Sync.Looking; scope.launch { sync() } }
    fun disconnect() { kept.edit(commit = true) { clear() }; address.value = ""; model.value = ""; state.value = Sync.Off }

    suspend fun sync() = guarded {
        val there = about(); val my = mine()
        when (there.rev) { my.rev -> done(my.rev); "", rev -> put(my, there.rev); else -> ask(there) }
        if (state.value is Sync.Done) convert()
    }
    /** Prices in another currency. What can't be converted now is tried again with the next sync. */
    private suspend fun convert() { val l = repo.library.value; val home = l.settings.currency
        l.coffees.flatMap { it.purchases }.mapNotNull { b -> b.price?.takeIf { it.inside(home) == null }?.let { b.id to it } }.groupBy { (_, p) -> p.currency to p.day }.forEach { (k, all) ->
            val rate = try { val (code, body) = call("GET", "/rate?from=${k.first}&to=$home&day=${LocalDate.ofEpochDay(k.second)}"); if (code == 200) json.decodeFromString<Rate>(body).rate else null } catch (_: IOException) { return } catch (_: SerializationException) { null }
            if (rate != null) all.forEach { (id, p) -> repo.rate(id, p, home, rate) }
        }
    }
    fun retry() = scope.launch { sync() }
    /** The phone's data counts. The server puts its own away under its date. */
    fun keepPhone() = scope.launch { guarded { val a = state.value as? Sync.Ask ?: return@guarded; put(mine(), a.there.rev) } }
    /** The server's data counts. What was on the phone is kept in a file. */
    fun takeServer() = scope.launch { guarded { val a = state.value as? Sync.Ask ?: return@guarded
        if (busy()) return@guarded
        val (code, body) = call("GET", "/copy"); if (code != 200) throw IOException("$code"); if (withContext(Dispatchers.Default) { hash(body) } != a.there.rev) return@guarded ask(about())
        val c = try { withContext(Dispatchers.Default) { Copy.read(body) } } catch (_: IllegalArgumentException) { state.value = Sync.Trouble("This copy is from another version of the app"); return@guarded }
        val my = mine(); withContext(Dispatchers.IO) { File(files, "before-restore.json").writeText(my.text) }
        try { db.restore(c) } catch (_: SQLException) { state.value = Sync.Trouble("This copy is damaged"); return@guarded }
        done(a.there.rev)
    } }

    private suspend fun guarded(f: suspend () -> Unit) = one.withLock {
        val a = address.value; if (a.isEmpty()) return@withLock
        try { f() } catch (e: SerializationException) { state.value = Sync.Trouble("Not a coffee server") } catch (_: IOException) { state.value = Sync.Away(kept.getLong("at", 0)) }
        if (address.value != a) state.value = if (address.value.isEmpty()) Sync.Off else Sync.Looking
    }
    private class Mine(val text: String, val rev: String)
    /** The library gets long, and the main thread has a screen to draw. */
    private suspend fun mine() = withContext(Dispatchers.Default) { json.encodeToString(Copy.serializer(), db.copy()).let { Mine(it, hash(it)) } }
    /** Losing [rev] would bring up the question which data counts, so it's on the disk before going on. */
    private suspend fun done(r: String) { val a = address.value; if (r != rev) withContext(Dispatchers.IO) { if (address.value == a) kept.edit(commit = true) { putString("rev", r) } }; kept.edit { putLong("at", now()) }; state.value = Sync.Done(kept.getLong("at", 0)) }
    private fun ask(there: About) { val l = repo.library.value; state.value = Sync.Ask(there, l.coffees.size, l.brews.size) }
    private suspend fun about(): About { val (code, body) = call("GET", "/about"); if (code != 200) throw SerializationException(); return json.decodeFromString<About>(body).also { a -> model.value = a.model; kept.edit { putString("model", a.model) } } }
    /** Lets the server's model read it. Null: there's no server to ask. */
    suspend fun read(ask: Ask): Answer? { if (address.value.isEmpty()) return null
        return try { val (code, body) = call("POST", "/read", json.encodeToString(Ask.serializer(), ask), wait = 90_000); if (code == 200) json.decodeFromString<Answer>(body) else Answer(trouble = Answer.FAILED) } catch (_: IOException) { Answer(trouble = "Can't reach the server") } catch (_: SerializationException) { Answer(trouble = Answer.FAILED) } }
    private suspend fun put(my: Mine, on: String) { val (code, body) = call("PUT", "/copy", my.text, on); when (code) { 200 -> done(my.rev); 409 -> ask(json.decodeFromString<About>(body)); else -> throw IOException("$code") } }
    private suspend fun call(method: String, path: String, body: String? = null, on: String = "", wait: Int = 20_000): Pair<Int, String> = withContext(Dispatchers.IO) {
        val c = (try { URI(address.value + path).toURL() } catch (e: Exception) { throw IOException(e) }).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method; c.connectTimeout = 5000; c.readTimeout = wait; c.useCaches = false; c.instanceFollowRedirects = false
            if (body != null) { val b = body.toByteArray(); c.doOutput = true; c.setRequestProperty("Based-On", on); c.setRequestProperty("Content-Type", "application/json"); c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
            val code = c.responseCode; code to ((if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty())
        } finally { c.disconnect() }
    }
    companion object {
        fun hash(s: String) = About.rev(s.toByteArray())
        /** "nas" and "192.168.1.5" get http and the usual port; a full address stays as it is. */
        fun address(text: String): String? { val t = text.trim().trimEnd('/'); if (t.isEmpty() || t.any { it.isWhitespace() }) return null
            val full = if ("://" in t) t else "http://$t"; val u = runCatching { URI(full) }.getOrNull(); if (u?.host == null || u.scheme !in setOf("http", "https") || !u.path.isNullOrEmpty()) return null
            return if (u.port < 0 && "://" !in t) "$full:8420" else full }
    }
}
