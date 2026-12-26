package coffee.core

import kotlinx.serialization.Serializable
import java.time.LocalDate

/** What an opened web page says, as plain text. [about] is what it tells search engines. */
data class Site(val url: String, val host: String = "", val title: String = "", val about: String = "", val lines: List<String> = emptyList())

/** What the phone saw of a coffee, for the model to read: the shop's page, the bag, or both. */
@Serializable data class Ask(val today: String, val title: String = "", val site: String = "", val about: String = "", val page: List<String> = emptyList(), val bag: List<String> = emptyList()) {
    val text get() = (listOf(title, site, about) + page + bag).joinToString("\n")
    companion object {
        private const val MOST = 40_000
        fun of(today: LocalDate, site: Site?, bag: List<String>): Ask { var room = MOST; return Ask("$today", site?.title.orEmpty().take(300), site?.host.orEmpty().take(200), site?.about.orEmpty().take(6000), site?.lines.orEmpty().takeWhile { room -= it.length; room > 0 }, bag.take(150).map { it.take(200) }) }
    }
}
/** [found] is empty when nothing was; [trouble] says why there's no answer. */
@Serializable data class Answer(val found: Map<Info, String> = emptyMap(), val trouble: String = "")

/** A model can make things up. Only what fits its field and stands in the text gets through. */
fun checked(told: Map<Info, String>, ask: Ask): Map<Info, String> {
    val today = LocalDate.parse(ask.today); val seen = Label.words(ask.text).toSet(); val starts = seen.filter { it.length >= 4 }.map { it.take(4) }.toSet(); val numbers = Regex("\\d+").findAll(ask.text.replace(Regex("(?<=\\d)[ .,'\u00a0](?=\\d{3}\\b)"), "")).map { it.value }.toSet()
    fun written(v: String, share: Double): Boolean { val w = Label.words(v).filter { it.length > 2 }; return w.isEmpty() || w.count { it in seen || it.length >= 4 && it.take(4) in starts } >= w.size * share }
    fun counted(v: String) = Regex("\\d+").findAll(v.replace(",", "")).all { it.value in numbers }
    return told.mapValues { it.value.replace(Regex("\\s+"), " ").trim() }.filter { (i, v) -> v.isNotEmpty() && v.length <= (if (i == Info.Taste) 140 else 80) && when (i) {
        Info.Date -> runCatching { LocalDate.parse(v) }.getOrNull()?.let { it <= today && it > today.minusYears(2) } == true && ask.bag.isNotEmpty()
        Info.Weight -> v.toIntOrNull() in 50..3000; Info.Score -> v.toDoubleOrNull()?.let { it in 75.0..99.9 } == true && Regex("\\d+").findAll(v).all { it.value in Regex("\\d+").findAll(ask.text).map { m -> m.value } }
        Info.Altitude -> counted(v); Info.Name, Info.Taste, Info.Region, Info.Farm, Info.Variety -> written(v, .5)
        Info.Decaf, Info.Country, Info.Process, Info.RoastedFor, Info.Harvest, Info.Roaster -> true
    } }.mapValues { (i, v) -> when (i) { Info.Altitude -> Label(today).altitude(v) ?: v; Info.Taste -> Label.tidyList(v); else -> v } } // written alike, whatever the site does
}
