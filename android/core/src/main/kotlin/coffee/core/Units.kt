package coffee.core

import kotlin.math.abs
import kotlin.math.roundToInt

/** Weights are whole tenths of a gram everywhere. "15.0", "-3.2" */
fun grams(tenths: Int): String = (if (tenths < 0) "−" else "") + abs(tenths) / 10 + "." + abs(tenths) % 10
fun wholeGrams(tenths: Int): Int = (tenths / 10.0).roundToInt()
/** "2:15" */
fun clock(seconds: Double): String = seconds.coerceAtLeast(0.0).toInt().let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }

/** How a grinder counts. A setting is a whole number of clicks; [text] is what its dial says. */
enum class GrindScale(val range: IntRange, val start: Int, val major: Int) {
    Ode(3..35, 16, 3), C3Esp(20..80, 41, 6), C40(8..45, 24, 5), KUltra(30..110, 75, 5), Encore(1..40, 22, 5), K6(30..180, 90, 5);

    fun text(n: Int): String = when (this) {
        Ode -> "${n / 3}.${n % 3}"
        C3Esp -> "${n / 30}.${n % 30 / 3}.${n % 3}"
        KUltra -> "${n / 10}.${n % 10}"
        else -> "$n"
    }
}

enum class Grinder(val title: String, val scale: GrindScale) {
    Ode2("Fellow Ode Gen 2", GrindScale.Ode), C3Esp("Timemore C3 ESP", GrindScale.C3Esp),
    C40("Comandante C40 MK4 Nitro Blade", GrindScale.C40), KUltra("1Zpresso K-Ultra", GrindScale.KUltra),
    Encore("Baratza Encore ESP", GrindScale.Encore), K6("Kingrinder K6", GrindScale.K6),
}

/** Pour-over profiles only fit pour-over brewers; the others are for later. */
enum class Brewer(val title: String, val pourOver: Boolean) {
    V60("Hario V60 02", true), Deep27("Cafec Deep 27", true), Aeropress("Aeropress", false),
    FrenchPress("French press", false), Moka("Moka pot", false),
}

enum class Rating { Bad, OK, Great }
/** Would I buy this coffee again? */
enum class Again { Yes, Maybe, No }
