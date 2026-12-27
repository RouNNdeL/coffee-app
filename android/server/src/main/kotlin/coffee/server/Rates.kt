package coffee.server

import coffee.core.Money
import kotlinx.serialization.json.*
import java.net.URI
import java.net.http.*
import java.time.*
import java.util.concurrent.ConcurrentHashMap

/** What a currency was worth on a day, by the European Central Bank. Asked once for each day. Only the two currencies and the day are sent. */
class Rates(private val url: String = URL, private val today: () -> LocalDate = LocalDate::now) {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(); private val known = ConcurrentHashMap<String, Double>()

    /** Null: there's no such rate. On a day without one it's that of the last day before. */
    fun rate(from: String, to: String, day: String): Double? {
        val d = runCatching { LocalDate.parse(day) }.getOrNull() ?: return null; if (from !in Money.names || to !in Money.names || d.year < 2000) return null; if (from == to) return 1.0
        // the phone's day can already be tomorrow
        val on = minOf(d, today()); val key = "base=$from&quotes=$to&date=$on"; known[key]?.let { return it }
        val r = http.send(HttpRequest.newBuilder(URI("$url?$key&providers=ecb")).timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofString()); if (r.statusCode() != 200) throw java.io.IOException("${r.statusCode()} from the rates")
        val n = runCatching { Json.parseToJsonElement(r.body()).jsonArray.first().jsonObject["rate"]!!.jsonPrimitive.double }.getOrNull()?.takeIf { it > 0 && it.isFinite() } ?: return null
        if (known.size > 2000) known.clear(); known[key] = n; return n
    }
    companion object { const val URL = "https://api.frankfurter.dev/v2/rates" }
}
