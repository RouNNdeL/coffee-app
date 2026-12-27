package coffee.core

/** What a coffee mainly tastes of: one of these, chosen by whoever reads all its notes, the model or a person. Each has its own colour on the first page. [covers]: what belongs to it. */
enum class TasteGroup(val title: String, val covers: String) {
    Chocolate("Chocolate and nuts", "chocolate, cocoa, nuts, praline"),
    Flowers("Flowers", "jasmine, rose, hibiscus, orange blossom, floral"),
    Tea("Tea and herbs", "black or green tea, earl grey, mint, sage"),
    Caramel("Caramel and sweets", "caramel, honey, brown sugar, vanilla, pastry with cinnamon"),
    Citrus("Citrus", "lemon, lime, orange, grapefruit, mandarin"),
    DarkFruit("Dark fruit", "blackcurrant, blueberry, blackberry, plum, dark grapes, raisins"),
    RedFruit("Red fruit", "raspberry, strawberry, cherry, cranberry, redcurrant"),
    Other("Other", "every other fruit, like peach, apple, mango or melon, and whatever fits nowhere else");
    companion object {
        val titles = entries.map { it.title }
        fun of(title: String) = plain(title.trim()).let { t -> entries.find { plain(it.title) == t } }
    }
}
