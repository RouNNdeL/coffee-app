package coffee.app.data

import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.LocalDate

/** What the model is doing with this coffee. */
data class Reading(val on: Boolean = false, val trouble: String = "")
/** Reads about one coffee: the bag's lines on the phone, and by the server's model websites, and bags too when there's one to ask. */
class Reads(private val server: Server, private val day: LocalDate, lib: Library, private val io: CoroutineScope) {
    val reader = LabelReader(Label(day, lib.coffees.map { it.coffee.name }, lib.coffees.map { it.coffee.roaster }.distinct()))
    private val now = MutableStateFlow(Reading()); val reading: StateFlow<Reading> = now
    /** The website read last. */
    var site: Site? = null; private set
    private var asked = ""
    /** The answer comes when it comes, also after going on. The same is only asked once, unless there was trouble. */
    fun ask(page: Site?, got: (Map<Info, String>) -> Unit) {
        site = page; val lines = reader.texts.takeIf { it.size >= 3 }.orEmpty(); val key = "${page?.url} ${lines.isNotEmpty()}"
        if (asked == key || page == null && (lines.isEmpty() || server.model.value.isEmpty())) return; asked = key
        io.launch {
            now.value = Reading(true); val a = server.read(Ask.of(day, page, lines)); if (asked != key) return@launch
            val done = Reading(trouble = if (a == null) "Connect your server in Settings to read websites" else a.trouble.ifEmpty { if (a.found.isEmpty() && page != null) "Nothing found on this page" else "" }); now.value = done; if (done.trouble.isNotEmpty()) asked = ""
            if (a != null && a.found.isNotEmpty()) got(a.found)
        }
    }
    /** What's still being read doesn't matter any more. */
    fun stop() { asked = "" }
}
