package coffee.core

/** What a taste word looks like, for the looks that have pictures. The card's colour is the coffee's [TasteGroup]. */
enum class TastePicture { Chocolate, Hazelnut, CinnamonRoll, Tea, Leaf, Lavender, Rose, Jasmine, Honey, Caramel, BrownSugar, Vanilla, Grapefruit, Lime, Lemon, Orange, Blackcurrant, Blueberry, Raspberry, Strawberry, Cherry, Plum, Grapes, WhiteGrapes, Peach, Mango, Lychee, Banana, Melon, Pineapple, Apple, Pear, Candy, Juice,
    /** Every word that isn't known. */ Bean;
    companion object {
        // in this order: "jasmine tea" is a tea, "orange blossom" a flower, "hazelnut chocolate" a chocolate
        private val WORDS = listOf(
            CinnamonRoll to "cinnamon|cynamon|\\bbuns?\\b|pastry|drożdż",
            Chocolate to "chocolat|czekolad|cocoa|cacao|kakao|fondant|fudge|brownie|pralin",
            Hazelnut to "nut|orzech|almond|migda|pecan|pekan|marzipan|marcepan|pistac",
            Tea to "\\bteas?\\b|herbat|earl gr[ea]y|rooibos|matcha",
            Lavender to "lavender|lawend|violet|fioł|\\blilac",
            Rose to "\\broses?\\b|\\bróż|hibis",
            Jasmine to "jasmin|jaśmin|blossom|flower|floral|\\bkwiat|bergamot",
            Leaf to "sage|szałwi|verbena|werben|herb|zioł|\\bmint|mięt|basil|bazyli|lemongrass",
            Honey to "honey\\b|mi[oó]d",
            Caramel to "caramel|karmel|toffee|butterscotch|krówk",
            Candy to "gumm|candy|candies|cukierk|żelk|bubble ?gum|guma",
            BrownSugar to "sugar|cukier|cukr|molass|melas|panela|syrup|syrop",
            Vanilla to "vanil|wanili|cream|śmietan",
            Grapefruit to "grapefruit|grejpfrut|pomelo|blood orange",
            Lime to "\\blimes?\\b|limonk|limet",
            Lemon to "lemon|cytryn|citrus|cytrus|yuzu",
            Orange to "orange|pomara|tangerin|mandar|clementin|klementyn",
            Raspberry to "raspberr|malin|red fruit|red berr|czerwone owoce|red ?currant|cranberr|żurawin",
            Blackcurrant to "currant|porzecz|blackberr|jeżyn|forest|leśn|dark fruit",
            Blueberry to "blueberr|jagod|borówk|bilberr",
            Strawberry to "strawberr|truskawk|poziomk|\\bjam|dżem|konfitur",
            Cherry to "cherr|wiśni|czereśni",
            Plum to "plum|śliwk|prune",
            WhiteGrapes to "white grape|green grape|(białe|zielone) winogron|white wine",
            Grapes to "grape|winogron|raisin|rodzyn|wine|\\bwin[oa]\\b",
            Peach to "peach|brzoskwin|apricot|morel|nectarin|nektaryn|yellow fruit|stone fruit",
            Mango to "mango|papaya|papaj", Lychee to "lychee|litchi|liczi|guava|guaw|dragon", Banana to "banan", Melon to "melon|arbuz",
            Pineapple to "pineapple|ananas|tropic|passion|marakuj", Apple to "apple|jabłk|quince|pigw", Pear to "\\bpears?\\b|gruszk", Juice to "juic|soczyst|\\bsok|fruit|owoc",
        ).map { (p, w) -> p to Regex(w, RegexOption.IGNORE_CASE) }
        private val known = java.util.concurrent.ConcurrentHashMap<String, TastePicture>()
        /** Remembered: the same few words are asked for again with every page. */
        fun of(word: String) = known.getOrPut(word) { WORDS.firstOrNull { (_, r) -> r.containsMatchIn(word) }?.first ?: Bean }
    }
}
