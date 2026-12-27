package coffee.app.data

import android.content.SharedPreferences
import coffee.app.ui.Look
import kotlinx.coroutines.flow.*

/** Which look this phone has. It's kept beside the library and not in it, so it's never in what is shared with the server or other phones. */
class Looks(private val kept: SharedPreferences? = null, first: Look = Look.Plain) {
    private val now = MutableStateFlow(kept?.getString(KEY, null).let { n -> Look.entries.find { it.name == n } } ?: first)
    val look: StateFlow<Look> = now.asStateFlow()
    fun set(l: Look) { now.value = l; kept?.edit()?.putString(KEY, l.name)?.apply() }
    private companion object { const val KEY = "look" }
}
