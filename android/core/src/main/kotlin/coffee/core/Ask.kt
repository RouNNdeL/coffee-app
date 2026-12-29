package coffee.core

import kotlinx.serialization.json.*
import java.time.LocalDate

/** What an opened web page says, as plain text. [about] is what it tells search engines. */
data class Site(val url: String, val host: String = "", val title: String = "", val about: String = "", val lines: List<String> = emptyList())

/** From what read-page.js answers. */
fun site(answer: String?): Site? = runCatching {
    val o = Json.parseToJsonElement(Json.parseToJsonElement(answer!!).jsonPrimitive.content).jsonObject; fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull.orEmpty()
    Site(s("url"), s("host"), s("title"), s("about"), o["lines"]!!.jsonArray.map { it.jsonPrimitive.content })
}.getOrNull()
/** The first web address in a text, always over https. */
fun link(s: String?): String? = Regex("(?i)\\b(?:https?://)?((?:[a-z0-9-]+\\.)+[a-z]{2,}(?::\\d+)?(?:[/?#][^\\s]*)?)").find(s.orEmpty())?.takeIf { it.value.startsWith("http", true) || '/' in it.value || it.value.startsWith("www.", true) || it.value.length == s!!.trim().length }?.let { "https://" + it.groupValues[1] }

/** An address worth keeping: without what only says where the visitor came from. */
fun kept(url: String): String { val u = url.substringBefore('#'); val q = u.substringAfter('?', "").split('&').filter { it.isNotEmpty() && !Regex("(?i)(utm_\\w*|fbclid|gclid|gad_\\w*|gbraid|wbraid|msclkid|srsltid|igshid|mc_[ce]id|_ga|_gl)(=.*)?").matches(it) }; return u.substringBefore('?') + if (q.isEmpty()) "" else q.joinToString("&", "?") }

/** Only whose page it is, the whole address is long. */
fun host(link: String) = link.substringAfter("://").substringBefore('/').lowercase().removePrefix("www.")

/** What the phone saw of a coffee, for the model to read: the shop's page, the bag, or both. */
data class Ask(val today: String, val title: String = "", val site: String = "", val about: String = "", val page: List<String> = emptyList(), val bag: List<String> = emptyList(), /** The ones the library has. */ val roasters: List<String> = emptyList()) {
    val text get() = (listOf(title, site, about) + page + bag).joinToString("\n")
    companion object {
        private const val MOST = 40_000
        fun of(today: LocalDate, site: Site?, bag: List<String>, roasters: List<String> = emptyList()): Ask { var room = MOST; return Ask("$today", site?.title.orEmpty().take(300), site?.host.orEmpty().take(200), site?.about.orEmpty().take(6000), site?.lines.orEmpty().takeWhile { room -= it.length; room > 0 }, bag.take(150).map { it.take(200) }, roasters.take(200).map { it.take(80) }) }
    }
}
/** [found] is empty when nothing was; [trouble] says why there's no answer. */
data class Answer(val found: Map<Info, String> = emptyMap(), val trouble: String = "") { companion object { const val FAILED = "Couldn't read it" } }

/** What the model says about one fact. [quote]: the words of the text it goes by, in the text's own language. */
data class Told(val value: String, val quote: String)
/** A model can make things up. Only what fits its field and goes by words that are really there gets through. */
fun checked(told: Map<Info, Told>, ask: Ask): Map<Info, String> {
    val today = LocalDate.parse(ask.today); val from = Seen2(ask.text); val country = told[Info.Country]?.let { Facts.country(it.value) }.orEmpty()
    return told.mapNotNull { (i, t) ->
        val v = Facts.fix(i, t.value, country)?.takeIf { it.length <= when (i) { Info.Taste, Info.Variety, Info.ProcessDetails -> 160; Info.MainTaste -> 500; else -> 80 } } ?: return@mapNotNull null
        val known = if (i == Info.Roaster) ask.roasters.find { plain(it) == plain(v) } else null
        val fits = from.holds(t.quote) && when (i) { Info.Date -> LocalDate.parse(v).let { it <= today && it > today.minusYears(2) && said(it, t.quote, today) }; Info.Score -> v.split('.').all { it in from.numbers }; Info.Price -> Money.cents(v) in from.amounts
            Info.Altitude -> Facts.metres(v).all { m -> "$m" in from.numbers || from.numbers.any { n -> n.length in 4..5 && Facts.near(m, n.toInt()) } }; else -> true }
        if (fits) i to (known ?: v) else null
    }.toMap()
}
/** The words name this day, or how long ago it was: "every Tuesday" doesn't. */
private fun said(day: LocalDate, quote: String, today: LocalDate) = Regex("\\d+").findAll(quote).mapNotNull { it.value.toIntOrNull() }.any { it == day.dayOfMonth || today.minusDays(it.toLong()) == day }
private class Seen2(private val text: String) {
    private val words = Label.words(text).toSet(); val numbers = Regex("\\d+").findAll(text.replace(Regex("(?<=\\d)[ .,'\u00a0](?=\\d{3}\\b)"), "") + " " + text).map { it.value }.toSet()
    /** What could be a price, in hundredths. */
    val amounts by lazy { AMOUNT.findAll(text).mapNotNull { Money.cents(it.value) }.toSet() }
    fun holds(quote: String): Boolean { val w = Label.words(quote); return w.isNotEmpty() && w.count { it in words } >= w.size * .8 }
    private companion object { val AMOUNT = Regex("(?<!\\d)(?:\\d{1,3}(?:[ .,'’\u00a0\u202f]\\d{3})+|\\d+)(?:[.,]\\d{1,2})?(?!\\d)") }
}
