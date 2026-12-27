package coffee.core

import org.junit.Assert.*
import org.junit.Test
import coffee.core.TastePicture.*

class TastePictureTest {
    /** Every word the library had when this was made. */
    private val library = mapOf(
        Caramel to "caramel", Raspberry to "raspberry, raspberries, red fruits, cranberries", Lemon to "citrus, cytryna, sweet citrus fruits, sweet lemon", Lime to "limonka", Blueberry to "jagody, blueberries, jagoda",
        Jasmine to "jasmine, jaśmin, orange blossom, flowers, coffee flower, floral", Vanilla to "vanilla", TastePicture.Tea to "black tea, jasmine tea, earl grey, green tea", Honey to "honey, miód wielokwiatowy", CinnamonRoll to "cinnamon bun, cinnamon roll",
        Chocolate to "chocolate fudge, mleczna czekolada, cocoa, kakao, chocolate fondant, dark chocolate, chocolate milkshake", Plum to "red plums, red plum", BrownSugar to "brązowy cukier, sugar cane", Rose to "hibiskus, roses",
        Hazelnut to "masło orzechowe, roasted nuts", Peach to "morela, peach, yellow fruits, white peach, apricot, dried apricot", Mango to "mango", Cherry to "cherry, cherries", Banana to "banana", Leaf to "sage, verbena", Lychee to "guava, lychee",
        Orange to "orange, pomarańcza, orange wine, tangerine", Melon to "melon", WhiteGrapes to "white grape", Grapes to "red grapes", Pineapple to "tropical fruits", Strawberry to "strawberry, jammy", Blackcurrant to "blackberry, blackcurrant, forest fruits",
        Juice to "juicy, fruity", Pear to "pear", Candy to "gummy bears", Apple to "red apple", Lavender to "lavender")
    @Test fun `every word of the library has its picture`() = library.forEach { (p, l) -> l.split(", ").forEach { assertEquals(it, p, TastePicture.of(it)) } }
    @Test fun `any other word is a bean`() = listOf("", "smooth", "teak", "Coffee", "clean cup").forEach { assertEquals(it, Bean, TastePicture.of(it)) }
    @Test fun `capitals don't matter`() = assertEquals(Grapefruit, TastePicture.of("Pink GRAPEFRUIT"))
}
