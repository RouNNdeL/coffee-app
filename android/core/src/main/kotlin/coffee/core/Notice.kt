package coffee.core

import kotlin.math.ceil
import kotlin.math.max

/** What a notification says: a number, and in a few words what it is. [short]: for the top of the screen, which has room for 7 signs. */
data class Notice(val title: String, val text: String, val short: String?)

/** The water isn't poured yet. [boils]: it rings. */
fun Kettle.notice(target: Int, boils: Boolean): Notice {
    val t = now ?: return Notice("Water", "Thermometer not connected", null)
    return Notice("$t °C", if (boils) "Water is boiling" else if (state(target) == Heat.Ready) "Water is ready" else "Water, target $target °C", "$t °C")
}
/** Only the steps that wait for the water, and only with a thermometer. */
fun Brew.notice(boils: Boolean) = if (probe && step in listOf(Step.Heat, Step.Ground)) kettle.notice(target, boils) else null
fun Tea.notice(at: Long, boils: Boolean) = when {
    due -> Notice("Tea is ready", "", "Ready")
    start != null -> clock(ceil(max(0.0, left(at)))).let { Notice("$it left", "Tea", it) }
    else -> kettle.notice(target, boils)
}
