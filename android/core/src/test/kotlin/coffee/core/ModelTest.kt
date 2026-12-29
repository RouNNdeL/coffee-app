package coffee.core

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ModelTest {
    private val ask = Ask.of(LocalDate.of(2026, 12, 26), Site("https://a.example/k", "a.example", "Kenya Kaguyu", "HAYB Coffee", listOf("Region", "Kirinyaga", "SL28, Kaguyu Dwarf")), listOf("Roasted 14.12.2026"))

    @Test fun `the question has the text, and the lists to choose from`() { val q = Model.question(ask)
        listOf("Kirinyaga", "Roasted 14.12.2026", "HAYB Coffee", "Today is 2026-12-26").forEach { assertTrue(it, it in q.input) }; assertTrue(Facts.varieties.all { it in q.system })
        val fields = q.schema["properties"]!!.jsonObject; assertEquals((Info.entries - Info.MainTaste).map { it.name }.toSet(), fields.keys); assertEquals(fields.keys.toList(), q.schema["required"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("it chooses from the app's list", listOf("") + TasteGroup.titles, fields["Taste"]!!.jsonObject["properties"]!!.jsonObject["value"]!!.jsonObject["items"]!!.jsonObject["properties"]!!.jsonObject["group"]!!.jsonObject["enum"]!!.jsonArray.map { it.jsonPrimitive.content })
        // the server takes 400000 bytes
        val long = Model.question(Ask.of(LocalDate.of(2026, 12, 26), Site("https://a.example", "a.example", "x".repeat(900), "ż".repeat(9000), List(9000) { "żółć 咖啡" }), List(500) { "ż".repeat(900) })); val size = Json.encodeToString(Question.serializer(), long).toByteArray().size; assertTrue("$size", size < 300_000)
    }
    @Test fun `a roaster from before keeps its name`() { val q = ask.copy(roasters = listOf("HAYB", "North Pier")); assertTrue("<known-roasters>\nHAYB\nNorth Pier\n</known-roasters>" in Model.question(q).input); assertFalse("known-roasters" in Model.question(ask).input)
        assertEquals(mapOf(Info.Roaster to "HAYB"), Model.understood("""{"Roaster":{"quote":"HAYB Coffee","value":"HAYB"}}""", q))
        assertEquals("one it only knows isn't on this bag", emptyMap<Info, String>(), Model.understood("""{"Roaster":{"quote":"North Pier","value":"North Pier"}}""", q))
    }
    @Test fun `keeps what's in the text`() {
        fun told(vararg t: Pair<String, String>) = JsonObject(mapOf(*t).mapValues { JsonObject(mapOf("quote" to JsonPrimitive(it.value), "value" to JsonPrimitive(it.value))) }).toString()
        assertEquals(mapOf(Info.Name to "Kenya Kaguyu", Info.Region to "Kirinyaga", Info.Variety to "SL28"), Model.understood(told("Name" to "Kenya Kaguyu", "Region" to "Kirinyaga", "Farm" to "Somewhere else", "Taste" to "", "Variety" to "SL28, Kaguyu Dwarf", "Extra" to "x"), ask))
        assertEquals(emptyMap<Info, String>(), Model.understood("{}", ask)); listOf("", "[]", "Sorry, I can't", """{"Name":""").forEach { assertNull(it, Model.understood(it, ask)) }
    }
    @Test fun `every tasting note comes with its group`() { val q = ask.copy(page = listOf("Brzoskwinia, jaśmin i róża")); fun taste(value: String) = Model.understood("""{"Taste":{"quote":"Brzoskwinia, jaśmin i róża","value":$value}}""", q)
        assertEquals(mapOf(Info.Taste to "Peach, jasmine, rose, tea", Info.MainTaste to "peach: Other fruit, jasmine: Floral, rose: Floral"), taste("""[{"note":"peach","group":"Other fruit"},{"note":"jasmine and rose","group":"Floral"},{"note":"tea","group":""}]"""))
        assertEquals(emptyMap<Info, String>(), taste("[]"))
    }
    @Test fun `a list of numbers is a range`() { fun metres(value: String, page: String) = Model.understood("""{"Altitude":{"quote":"$page","value":$value}}""", ask.copy(page = listOf(page)))!![Info.Altitude]
        assertEquals("1850-1960", metres("[1850, 1960]", "1,850–1,960 m a.s.l.")); assertEquals("1850-1960", metres("[1960, 1850]", "1,850–1,960 m a.s.l.")); assertEquals("1700", metres("[1700]", "1700 m")); assertEquals("1700", metres("[1700, 1700]", "1700 m")); assertNull(metres("[]", "1700 m")); assertNull("made up", metres("[1850, 2300]", "1850 m"))
    }
}
