package coffee.core

/** What earlier brews say about the next one. [strength] and [target] are what was wanted, not what was measured. */
data class Past(
    val coffeeId: Long, val coffee: String, val at: Long, val brewer: Brewer, val grinder: Grinder, val profileId: Long,
    val grind: Int, val strength: Int, val target: Int, val rating: Rating? = null,
)

/** [grindFrom]: the other coffee this grind comes from, if this one has none of its own. */
data class Start(
    val brewer: Brewer, val grinder: Grinder, val profileId: Long, val grind: Int, val grindFrom: String?,
    val strength: Int, val target: Int, val firstBrew: Boolean,
)

/** [past] newest first. [brewer] and [grinder] are set once one was picked by hand. */
fun startFor(coffeeId: Long, past: List<Past>, brewers: List<Brewer>, grinders: List<Grinder>, profiles: List<Long>,
             brewer: Brewer? = null, grinder: Grinder? = null): Start? {
    val own = past.filter { it.coffeeId == coffeeId }
    val base = own.firstOrNull() ?: past.firstOrNull()
    val b = brewer ?: base?.brewer?.takeIf { it in brewers } ?: brewers.firstOrNull() ?: return null
    val g = grinder ?: base?.grinder?.takeIf { it in grinders } ?: grinders.firstOrNull() ?: return null
    val like = own.firstOrNull { it.brewer == b && it.grinder == g } ?: past.firstOrNull { it.brewer == b && it.grinder == g }
        ?: past.firstOrNull { it.grinder == g }
    val p = (if (brewer == null) base else null)?.takeIf { it.brewer == b } ?: past.firstOrNull { it.brewer == b }
    return Start(
        b, g, p?.profileId?.takeIf { it in profiles } ?: profiles.first(),
        like?.grind ?: g.scale.start, like?.coffee?.takeIf { like.coffeeId != coffeeId },
        base?.strength ?: 100, base?.target ?: 93, own.isEmpty(),
    )
}

/** The grinds with the most Great brews for this coffee, brewer and grinder. Several on a tie, none without a Great one. */
fun bestGrinds(brews: List<Past>): Set<Int> {
    val n = brews.filter { it.rating == Rating.Great }.groupingBy { it.grind }.eachCount()
    val top = n.values.maxOrNull() ?: return emptySet()
    return n.filterValues { it == top }.keys
}
