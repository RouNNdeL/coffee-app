package coffee.core

import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.roundToInt

object Money {
    /** The ones the European Central Bank has rates for. The first few are where most coffee comes from here. */
    val near = mapOf("PLN" to "Polish złoty", "EUR" to "Euro", "CZK" to "Czech koruna", "GBP" to "British pound", "USD" to "US dollar", "DKK" to "Danish krone", "SEK" to "Swedish krona", "NOK" to "Norwegian krone", "CHF" to "Swiss franc")
    val names = near + mapOf("AUD" to "Australian dollar", "BRL" to "Brazilian real", "CAD" to "Canadian dollar", "CNY" to "Chinese yuan", "HKD" to "Hong Kong dollar", "HUF" to "Hungarian forint", "ISK" to "Icelandic króna", "INR" to "Indian rupee", "IDR" to "Indonesian rupiah", "ILS" to "Israeli shekel", "JPY" to "Japanese yen", "MYR" to "Malaysian ringgit",
        "MXN" to "Mexican peso", "NZD" to "New Zealand dollar", "PHP" to "Philippine peso", "RON" to "Romanian leu", "SGD" to "Singapore dollar", "ZAR" to "South African rand", "KRW" to "South Korean won", "THB" to "Thai baht", "TRY" to "Turkish lira")
    private val SIGNS = mapOf("PLN" to "zł", "EUR" to "€", "GBP" to "£", "CZK" to "Kč", "USD" to "$")
    fun sign(currency: String) = SIGNS[currency] ?: currency

    /** While typing: a part of its name, how its code starts, or its sign. */
    fun finds(currency: String, typed: String): Boolean { val p = plain(typed.trim()); return p.isEmpty() || p in plain(names.getValue(currency)) || currency.lowercase().startsWith(p) || p == plain(sign(currency)) }

    private val AMOUNT = Regex("\\d[\\d .,'’\u00a0\u202f]*"); private const val MOST = 100_000_000L
    /** The hundredths in "18,50", "1 250.00" or "1.250". */
    fun cents(s: String): Int? { val t = AMOUNT.find(s)?.value?.filter { it.isDigit() || it == '.' || it == ',' }?.trimEnd('.', ',') ?: return null
        val at = t.indexOfLast { !it.isDigit() }; val part = if (at >= 0 && t.length - at - 1 in 1..2) t.substring(at + 1) else ""
        val whole = (if (part.isEmpty()) t else t.take(at)).filter(Char::isDigit).ifEmpty { "0" }; if (whole.length > 9) return null
        return (whole.toLong() * 100 + part.padEnd(2, '0').toInt()).takeIf { it in 1..<MOST }?.toInt()
    }
    private fun currency(s: String) = Regex("(?<![A-Za-z])[A-Za-z]{3}(?![A-Za-z])").findAll(s).map { it.value.uppercase() }.firstOrNull { it in names } ?: SIGNS.entries.firstOrNull { it.value.lowercase() in s.lowercase() }?.key
    /** "18.50 EUR", however it was written. Null without a currency. */
    fun read(s: String): String? { val c = currency(s) ?: return null; return "${amount(cents(s) ?: return null)} $c" }
    fun amount(cents: Int) = "${cents / 100}" + if (cents % 100 == 0) "" else "." + "${cents % 100}".padStart(2, '0')
}

/** What was paid, in hundredths of the [currency] it was paid in. [rate]: how much of [to] one of those was worth on [day], once that's known. */
@Serializable data class Price(val cents: Int, val currency: String, val day: Long, val to: String = "", val rate: Double = 0.0) {
    val text get() = "${Money.amount(cents)} $currency"
    /** Null: it isn't converted to [home] yet. */
    fun inside(home: String): Double? = when (home) { currency -> cents / 100.0; to -> cents / 100.0 * rate; else -> null }
    /** "288 zł/kg". What's not converted yet is in the currency it was paid in. */
    fun perKg(tenths: Int, home: String): String { val a = inside(home); return "${((a ?: (cents / 100.0)) / tenths * 10_000).roundToInt()} ${Money.sign(if (a == null) currency else home)}/kg" }
    /** Another amount in the same currency is worth the same. */
    fun with(text: String, today: LocalDate): Price? = of(text, today)?.let { if (it.currency == currency) copy(cents = it.cents) else it }
    companion object { fun of(text: String, today: LocalDate): Price? = Money.read(text)?.let { Price(Money.cents(it)!!, it.substringAfter(' '), today.toEpochDay()) } }
}
/** What one of a currency was worth in another. */
@Serializable data class Rate(val rate: Double)

/** The price that was found, for a bag of [grams]. A shop's price is for the size on its [page]: for another one it says nothing. */
fun Map<Info, String>.priceFor(grams: Int, page: Map<Info, String>): String? = this[Info.Price]?.takeIf { val sold = page[Info.Weight]?.toIntOrNull(); sold == null || grams == 0 || sold == grams }
