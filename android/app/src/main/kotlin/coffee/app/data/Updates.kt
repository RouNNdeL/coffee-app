package coffee.app.data

import android.content.SharedPreferences
import androidx.core.content.edit
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** Gives the phone a new version of the app. */
interface Installer { /** [write] gets where the file goes. If it works, the app is gone before this returns. True: the user said no. */ suspend fun install(size: Long, write: suspend (OutputStream) -> Unit): Boolean }

/** A newer app on the server. [part]: how much of it is here, null if nobody asked for it yet. */
data class NewApp(val release: Release, val part: Float? = null, val trouble: String = "") { val loading get() = part != null && part < 1; val busy get() = part != null }

/** Looks whether the server has a newer app, asks once a day, and installs it. [own]: this version. [pack]: puts away what's on the phone. */
class Updates(private val server: Server, private val own: Int, private val kept: SharedPreferences, private val scope: CoroutineScope, private val installer: Installer, private val pack: suspend () -> Unit, private val today: () -> Long) {
    val state = MutableStateFlow<NewApp?>(null)
    /** Whether to show it now. */
    val asks = MutableStateFlow(false)
    private var job: Job? = null
    init { scope.launch { server.offered.collect { code -> if (job?.isActive == true) return@collect
        if (code <= own) { state.value = null; asks.value = false; return@collect }
        if (state.value?.release?.code != code) state.value = NewApp(server.release()?.takeIf { it.code == code } ?: return@collect)
        if (kept.getString(LATER, "") != later(code)) asks.value = true
    } } }
    private fun later(code: Int) = "$code ${today()}"
    /** Not today. In the settings it stays. */
    fun later() { job?.cancel(); state.update { it?.copy(part = null, trouble = "") }; state.value?.let { u -> kept.edit { putString(LATER, later(u.release.code)) } }; asks.value = false }
    fun ask() { asks.value = state.value != null }
    fun install() { val r = state.value?.release ?: return; if (job?.isActive == true) return; state.value = NewApp(r, 0f)
        job = scope.launch {
            val trouble = try { server.sync(); val no = installer.install(r.size) { out -> server.download(r, out) { p -> state.update { it?.copy(part = p) } }; pack(); kept.edit(commit = true) { putString(TO, r.name) } }; if (no) "" else "Couldn't install it" } catch (_: IOException) { "Couldn't download it" }
            state.value = NewApp(r, trouble = trouble)
        } }
    companion object { private const val LATER = "later"; private const val TO = "to"
        /** The version this phone was just updated to by itself. Only once. */
        fun arrived(kept: SharedPreferences) = kept.getString(TO, null).also { kept.edit { remove(TO) } } }
}

/** Everything on the phone in one file, so it survives an update that can't use the old database. The server's copy would lack what wasn't sent yet. */
class Luggage(private val dir: File, private val db: Db, private val own: Int) {
    @Serializable private class Packed(val copy: String, val settings: List<SettingRow>)
    private val rows = db.rows(); private fun all() = dir.listFiles { f -> f.name.startsWith(NAME) && f.name.endsWith(".json") }.orEmpty().toList()
    suspend fun pack() { val p = Packed(json.encodeToString(Copy.serializer(), db.copy()), rows.settings().first())
        withContext(Dispatchers.IO) { val t = File(dir, "$NAME.new"); t.outputStream().use { it.write(json.encodeToString(Packed.serializer(), p).toByteArray()); it.fd.sync() }; if (!t.renameTo(File(dir, "$NAME$own.json"))) throw IOException("$t") } }
    /** Packed by another version. */
    private val from get() = all().filter { it.name != "$NAME$own.json" }
    val here get() = from.isNotEmpty()
    /** Before anything else uses the database. Only into an empty one: mostly an update leaves everything as it was. */
    suspend fun unpack() { val f = from.maxByOrNull { it.lastModified() } ?: return
        if (rows.profileCount() == 0 && rows.setting(Repo.SETTINGS) == null) try { val p = json.decodeFromString(Packed.serializer(), f.readText()); db.restore(Copy.read(p.copy)); p.settings.forEach { rows.set(it) } }
            // what couldn't be read stays, it's looked at by hand
            catch (_: IllegalArgumentException) { f.renameTo(File(dir, "unread-${f.name}")); return } catch (_: android.database.SQLException) { f.renameTo(File(dir, "unread-${f.name}")); return }
        from.forEach { it.delete() }
    }
    private companion object { const val NAME = "luggage-" }
}
