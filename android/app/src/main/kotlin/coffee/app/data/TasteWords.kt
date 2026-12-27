package coffee.app.data

import androidx.room.*
import kotlinx.serialization.Serializable

/** A word for how a brew tasted. Brews keep its [id], so a new name counts for all of them. It's never deleted: an [archived] one just isn't offered any more. */
@Serializable @Entity data class TasteWord(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, /** What stands below it. */ val hint: String = "", val position: Int = 0, val archived: Boolean = false) {
    companion object {
        /** What the app starts with. */
        val PRESETS = listOf("Sour" to "like lemon", "Bitter" to "like burnt toast", "Dry" to "like strong tea", "Weak" to "watery", "Strong" to "too intense", "Flat" to "little flavour").mapIndexed { i, (w, h) -> TasteWord(i + 1L, w, h, i) }
    }
}
/** To choose from. An archived one only if it's one of [kept]. */
fun List<TasteWord>.offered(kept: List<Long>) = filter { !it.archived || it.id in kept }.sortedBy { it.archived }
fun List<TasteWord>.named(name: String) = find { it.name.equals(name.trim(), true) }
