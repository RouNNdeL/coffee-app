package coffee.core

/** Brews of one coffee in a row, within one month. */
data class Run<T>(val month: Int, val coffee: Long, val brews: List<T>)

/**
 * Newest day first. Within a day the brews of one coffee stay together, even when going back and forth between two.
 * A coffee that was also there the day before or after goes next to it, so its line carries on.
 * [list] is newest first; [day] counts days, [month] is any number that differs per month.
 */
fun <T> timeline(list: List<T>, day: (T) -> Long, month: (T) -> Int, coffee: (T) -> Long): List<Run<T>> {
    val days = list.groupBy(day).toSortedMap(reverseOrder()).values.toList(); val out = mutableListOf<T>(); var last: Long? = null
    days.forEachIndexed { i, d ->
        val older = days.getOrNull(i + 1).orEmpty().map(coffee).toSet(); var g = d.map(coffee).distinct()
        if (last in g) g = listOf(last!!) + (g - last)
        if (g.size > 1 && g.last() !in older) { val k = g.indices.lastOrNull { it > 0 && g[it] in older }; if (k != null) g = g - g[k] + g[k] }
        g.forEach { c -> out += d.filter { coffee(it) == c } }
        last = g.last()
    }
    val runs = mutableListOf<Run<T>>()
    out.forEach { x -> val p = runs.lastOrNull(); if (p != null && p.month == month(x) && p.coffee == coffee(x)) runs[runs.lastIndex] = p.copy(brews = p.brews + x) else runs += Run(month(x), coffee(x), listOf(x)) }
    return runs
}
