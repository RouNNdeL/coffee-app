package coffee.core

import org.junit.Assert.*
import org.junit.Test

class TasteTest {
    private fun of(vararg t: String) = TasteGroup.of(t.toList())
    @Test fun `every group, in English and Polish`() {
        mapOf(TasteGroup.Chocolate to "Dark Chocolate,Mleczna Czekolada,Masło Orzechowe,hazelnut,kakao", TasteGroup.Flowers to "Jasmine,Jaśmin,Jasmine Tea,Cherry Blossom,Hibiskus,Floral", TasteGroup.Tea to "Black Tea,Sage,herbata",
            TasteGroup.Caramel to "Caramel,Brązowy Cukier,Miód wielokwiatowy,Cinnamon Roll,Sugar Cane", TasteGroup.Citrus to "Limonka,Grapefruit,Sweet Lemon,pomarańcza,Lime", TasteGroup.DarkFruit to "Blackcurrant,Red Plum,Jagody,Red Grapes,blueberries",
            TasteGroup.RedFruit to "Raspberries,Cherry,Red Fruits,Strawberry,Jammy", TasteGroup.Other to "Mango,Gummy Bears,Pear,Banana,Honeydew melon,Steamed rice").forEach { (g, l) -> l.split(',').forEach { assertEquals(it, g, of(it)) } }
    }
    @Test fun `the first taste decides`() { assertEquals(TasteGroup.DarkFruit, of("Jagody", "pomarańcza", "kakao")); assertEquals(TasteGroup.Citrus, of("", "Lemon")) }
    @Test fun `no taste, no group`() { assertNull(of()); assertNull(of(" ")) }
}
