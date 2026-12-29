package coffee.app.data

import android.content.ContentResolver
import android.database.SQLException
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.serialization.SerializationException
import java.io.IOException

/** Everything in a file the user picked, and back from one. It's the same text the server gets, without its address or secret. All of these say how it went. */
class Backup(private val repo: Repo, private val files: ContentResolver) {
    suspend fun save(to: Uri): String = withContext(Dispatchers.IO) {
        try { val text = json.encodeToString(Copy.serializer(), repo.copy()); (files.openOutputStream(to, "wt") ?: throw IOException()).use { it.write(text.toByteArray()) }; "Backup saved" }
        catch (_: IOException) { FAILED } catch (_: SecurityException) { FAILED }
    }
    /** Only reads it. The user sees what's in it first. */
    suspend fun read(from: Uri, trouble: (String) -> Unit): Copy? = withContext(Dispatchers.IO) {
        try { Copy.read((files.openInputStream(from) ?: throw IOException()).use { it.readBytes() }.decodeToString()) }
        catch (_: IOException) { trouble("Can't read this file"); null } catch (_: SecurityException) { trouble("Can't read this file"); null }
        catch (_: SerializationException) { trouble("This isn't a coffee backup"); null } catch (_: IllegalArgumentException) { trouble("This backup is from another version of the app"); null }
    }
    /** All of it, or nothing. The server and the other phones get it like any other change. */
    suspend fun bring(c: Copy): String = try { repo.replace(c); "Backup imported" } catch (_: SQLException) { "This backup is damaged" }
    private companion object { const val FAILED = "Couldn't save the backup" }
}
