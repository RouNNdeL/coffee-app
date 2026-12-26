package coffee.core

/** What a coffee mainly tastes of. Each group has its own colour on the first page. */
enum class TasteGroup { Chocolate, Flowers, Tea, Caramel, Citrus, DarkFruit, RedFruit, Other;
    companion object {
        // in this order: "grapefruit" is citrus and not a grape, "cherry blossom" is a flower and not a cherry
        private val WORDS = listOf(
            Chocolate to "chocolat|czekolad|cocoa|cacao|kakao|nut|orzech|almond|migda|pralin|fondant",
            Flowers to "jasmin|jaśmin|blossom|flower|floral|\\bkwiat|hibisk|hibiscus|bergamot|rose\\b|róż|lavender|lawend",
            Tea to "\\btea|herbat|sage|szałwi|verbena|herb|mint|mięt",
            Caramel to "caramel|karmel|toffee|sugar|cukier|honey\\b|miód|vanilla|wanili|cinnamon|cynamon|bun\\b|\\broll|syrup|syrop",
            Citrus to "lemon|cytryn|\\blim|citrus|cytrus|orange|pomara|grapefruit|grejpfrut|mandarin|mandaryn|tangerine",
            DarkFruit to "currant|porzecz|plum|śliwk|blueberr|blackberr|jagod|jeżyn|grape|winogron|raisin|rodzyn",
            RedFruit to "raspberr|malin|strawberr|truskawk|cherr|wiśni|czereśni|cranberr|żurawin|red fruit|red berr|czerwone owoce|\\bjam",
        ).map { (g, w) -> g to Regex(w, RegexOption.IGNORE_CASE) }
        /** The first taste decides, it's the main one on the bag. Null: no taste is known. */
        fun of(tastes: List<String>): TasteGroup? = tastes.firstOrNull { it.isNotBlank() }?.let { t -> WORDS.firstOrNull { (_, r) -> r.containsMatchIn(t) }?.first ?: Other }
    }
}
