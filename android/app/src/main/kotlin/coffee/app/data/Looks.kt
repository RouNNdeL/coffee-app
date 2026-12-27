package coffee.app.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.*

/** Which look this phone has, by its name. It's kept beside the library and not in it, so it's never in what is shared with the server or other phones. */
class Looks(private val kept: SharedPreferences? = null) {
    private val now = MutableStateFlow(kept?.getString(KEY, null))
    /** Null: none was chosen. */
    val name: StateFlow<String?> = now.asStateFlow()
    fun set(l: String) { now.value = l; kept?.edit()?.putString(KEY, l)?.apply() }
    private companion object { const val KEY = "look" }
}
