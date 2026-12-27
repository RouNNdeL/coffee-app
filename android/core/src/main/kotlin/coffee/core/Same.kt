package coffee.core

/** What tells one coffee from another. [sites]: the pages it was bought on. */
data class Look(val name: String, val roaster: String = "", val country: String = "", val process: String = "", val variety: List<String> = emptyList(), val sites: Set<String> = emptySet()) {
    /** The words that are its own, without those many coffees have. */
    private val own by lazy { val r = Label.words(roaster).toSet(); Label.words(name).filter { it !in COMMON && it !in r && Facts.country(it) == null }.toSet() }
    private val who by lazy { flat(roaster) }

    /**
     * Whether it could be the same coffee, maybe from another shop, where it's called and described a little differently.
     * It's only ever asked: one roaster can have two that are much alike.
     */
    fun like(o: Look): Boolean {
        if (country.isNotEmpty() && o.country.isNotEmpty() && country != o.country || variety.isNotEmpty() && o.variety.isNotEmpty() && variety.none { it in o.variety }) return false
        // one shop says "Natural", another one "Anaerobic natural"
        val p = Label.words(process).toSet(); val q = Label.words(o.process).toSet(); if (p.isNotEmpty() && q.isNotEmpty() && !p.containsAll(q) && !q.containsAll(p)) return false
        if (sites.any { it in o.sites }) return true
        if (own.isEmpty() || o.own.isEmpty() || who.isNotEmpty() && o.who.isNotEmpty() && who !in o.who && o.who !in who) return false
        val m = own.numbers(); val n = o.own.numbers(); if (m.isNotEmpty() && n.isNotEmpty() && m.none { it in n }) return false
        return own == o.own || who.isNotEmpty() && o.who.isNotEmpty() && (own.containsAll(o.own) || o.own.containsAll(own))
    }
    private fun Set<String>.numbers() = filter { w -> w.any(Char::isDigit) }
    private companion object {
        val COMMON = (Facts.countries + Facts.processes + Facts.roasts).flatMap { Label.words(it) }.toSet() + "coffee kawa ziarnista specialty special edition limited lot the of and de del la el los las da do finca fazenda farm estate station microlot micro nano".split(' ')
    }
}
private fun flat(s: String) = plain(s).filter(Char::isLetterOrDigit)

/** Whose page [url] is: [known] by its host from the last time, the [roaster] itself, or what the address says. */
fun shopOf(url: String, roaster: String, known: Map<String, String> = emptyMap()): String {
    val h = host(url).substringBefore(':'); if ('.' !in h) return ""
    known[h]?.let { return it }
    val r = flat(roaster); if (r.length > 2 && r in flat(h)) return roaster.trim()
    // "shop.name.co.uk" is Name
    val parts = h.split('.').dropLast(1).let { l -> if (l.size > 1 && l.last() in setOf("co", "com", "net", "org")) l.dropLast(1) else l }
    return parts.last().split('-').filter { it.isNotEmpty() }.joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
}
