package coffee.core

/** What a coffee mainly tastes of: a group of the SCA's Coffee Taster's Flavor Wheel (2016), named as it is there. Its inner ring, with the four parts of Fruity instead of Fruity. Each has its own colour on the first page. [notes]: what the wheel has in it, for the model. */
enum class TasteGroup(val title: String, val notes: String) {
    Floral("Floral", "black tea, chamomile, rose, jasmine"),
    Berry("Berry", "blackberry, raspberry, blueberry, strawberry"),
    DriedFruit("Dried fruit", "raisin, prune"),
    OtherFruit("Other fruit", "coconut, cherry, pomegranate, pineapple, grape, apple, peach, pear"),
    Citrus("Citrus fruit", "grapefruit, orange, lemon, lime"),
    Sour("Sour/Fermented", "sour aromatics, acetic, butyric, isovaleric, citric and malic acid, winey, whiskey, fermented, overripe"),
    Green("Green/Vegetative", "olive oil, raw, under-ripe, peapod, fresh, dark green, vegetative, hay-like, herb-like, beany"),
    Roasted("Roasted", "pipe tobacco, tobacco, acrid, ashy, smoky, brown roast, grain, malt"),
    Spices("Spices", "pungent, pepper, anise, nutmeg, cinnamon, clove"),
    Nutty("Nutty/Cocoa", "peanuts, hazelnut, almond, chocolate, dark chocolate"),
    Sweet("Sweet", "molasses, maple syrup, caramelized, honey, vanilla, overall sweet, sweet aromatics"),
    Other("Other", "stale, cardboard, papery, woody, musty, animalic, bitter, salty, medicinal, petroleum, skunky, rubber");
    companion object {
        val titles = entries.map { it.title }
        /** As they stand around the wheel, from the top. */
        val ring = (entries - Other).let { it.take(7) + Other + it.drop(7) }
        /** The one most notes are in. If it's a tie, the one that comes first. */
        fun most(groups: Collection<TasteGroup>) = groups.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        /** "peach: Other fruit, jasmine: Floral" */
        fun placed(text: String) = text.split(',').mapNotNull { x -> val note = x.substringBeforeLast(':', "").trim().lowercase(); of(x.substringAfterLast(':'))?.takeIf { note.isNotEmpty() }?.let { note to it } }.toMap()
        fun placing(notes: Map<String, TasteGroup>) = notes.entries.joinToString { (note, g) -> "$note: ${g.title}" }
        fun of(title: String) = plain(title.trim()).let { t -> entries.find { plain(it.title) == t } }
    }
}
