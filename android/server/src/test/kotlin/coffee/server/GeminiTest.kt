package coffee.server

import coffee.core.*
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.Assert.*
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.*
import java.time.LocalDate

class GeminiTest {
    private val answers = ArrayDeque<Pair<Int, String>>(); private val got = mutableListOf<JsonObject>(); private val keys = mutableListOf<String?>()
    private val google = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { x -> keys += x.requestHeaders.getFirst("x-goog-api-key"); got += Json.parseToJsonElement(x.requestBody.readBytes().decodeToString()).jsonObject; val (c, b) = answers.removeFirst(); val a = b.toByteArray(); x.sendResponseHeaders(c, a.size.toLong()); x.responseBody.use { it.write(a) } }; start() }
    private var time = 0L; private val url = "http://127.0.0.1:${google.address.port}/"; private var key: String? = "secret\n"; private val g = Gemini({ key }, url = url, pause = 1, now = { time })
    private val ask = Ask.of(LocalDate.of(2026, 12, 26), Site("https://a.example/k", "a.example", "Kenya Kaguyu", "HAYB Coffee", listOf("Region", "Kirinyaga", "SL28, Kaguyu Dwarf")), listOf("Roasted 14.12.2026"))
    @After fun close() = google.stop(0)
    private fun fine(vararg t: Pair<String, String>) = 200 to buildJsonObject { put("status", "completed"); putJsonArray("steps") { addJsonObject { put("type", "thought") }; addJsonObject { put("type", "model_output"); putJsonArray("content") { addJsonObject { put("type", "text"); put("text", "${JsonObject(mapOf(*t).mapValues { JsonObject(mapOf("quote" to JsonPrimitive(it.value), "value" to JsonPrimitive(it.value))) })}") } } } }; putJsonObject("usage") { put("total_input_tokens", 900) } }.toString()
    private fun wrong(status: Int, code: String) = status to """{"error":{"code":"$code","message":"No"}}"""

    @Test fun `asks once and keeps what's in the text`() {
        answers += fine("Name" to "Kenya Kaguyu", "Region" to "Kirinyaga", "Farm" to "Somewhere else", "Taste" to "", "Variety" to "SL28, Kaguyu Dwarf", "Extra" to "x"); val (a, note) = g.read(ask)
        assertEquals(mapOf(Info.Name to "Kenya Kaguyu", Info.Region to "Kirinyaga", Info.Variety to "SL28"), a.found); assertEquals("", a.trouble); assertTrue(note, "Farm Somewhere" in note && "900" in note && "not on the list: Kaguyu Dwarf" in note && "secret" !in note)
        val b = got.single(); assertEquals("secret", keys.single()); assertEquals("gemini-3-flash-preview", b["model"]!!.jsonPrimitive.content); assertEquals("nothing is kept at Google's for later", false, b["store"]!!.jsonPrimitive.boolean); assertTrue(b["input"]!!.jsonPrimitive.content.let { "Kirinyaga" in it && "Roasted 14.12.2026" in it && "HAYB Coffee" in it })
        val schema = b["response_format"]!!.jsonObject["schema"]!!.jsonObject["properties"]!!.jsonObject; assertEquals("it chooses from the app's list", listOf("") + TasteGroup.titles, schema["Taste"]!!.jsonObject["properties"]!!.jsonObject["value"]!!.jsonObject["items"]!!.jsonObject["properties"]!!.jsonObject["group"]!!.jsonObject["enum"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals((Info.entries - Info.MainTaste).map { it.name }.toSet(), b["response_format"]!!.jsonObject["schema"]!!.jsonObject["properties"]!!.jsonObject.keys)
    }
    @Test fun `every tasting note comes with its group`() {
        fun taste(value: String) { answers += 200 to buildJsonObject { put("status", "completed"); putJsonArray("steps") { addJsonObject { put("type", "model_output"); putJsonArray("content") { addJsonObject { put("type", "text"); put("text", """{"Taste":{"quote":"Brzoskwinia, jaśmin i róża","value":$value}}""") } } } } }.toString() }; val q = ask.copy(page = listOf("Brzoskwinia, jaśmin i róża"))
        taste("""[{"note":"peach","group":"Other fruit"},{"note":"jasmine and rose","group":"Floral"},{"note":"tea","group":""}]"""); assertEquals(mapOf(Info.Taste to "Peach, jasmine, rose, tea", Info.MainTaste to "peach: Other fruit, jasmine: Floral, rose: Floral"), g.read(q).first.found)
        taste("[]"); assertTrue(g.read(q).first.found.isEmpty())
    }
    @Test fun `a list of numbers is a range`() {
        fun metres(value: String, page: String): String? { answers += 200 to buildJsonObject { put("status", "completed"); putJsonArray("steps") { addJsonObject { put("type", "model_output"); putJsonArray("content") { addJsonObject { put("type", "text"); put("text", """{"Altitude":{"quote":"$page","value":$value}}""") } } } } }.toString(); return g.read(ask.copy(page = listOf(page))).first.found[Info.Altitude] }
        assertEquals("1850-1960", metres("[1850, 1960]", "1,850–1,960 m a.s.l.")); assertEquals("1850-1960", metres("[1960, 1850]", "1,850–1,960 m a.s.l.")); assertEquals("1700", metres("[1700]", "1700 m")); assertEquals("1700", metres("[1700, 1700]", "1700 m")); assertNull(metres("[]", "1700 m")); assertNull("made up", metres("[1850, 2300]", "1850 m"))
    }
    @Test fun `tries again when Google is busy, but not when the day's limit is used up`() {
        answers += wrong(503, "service_unavailable"); answers += fine("Name" to "Kenya Kaguyu"); assertEquals(1, g.read(ask).first.found.size); assertEquals(2, got.size)
        answers += wrong(429, "quota_exceeded"); assertEquals("Daily limit reached, works again tomorrow", g.read(ask).first.trouble); assertEquals(3, got.size)
        answers += 429 to """{"error":{"code":"too_many_requests","message":"Rate limit exceeded. Please retry in 38s or upgrade"}}"""; assertEquals("Try again in 38 s", g.read(ask).first.trouble); answers += wrong(429, "rate_limit_exceeded"); assertEquals("Try again in a minute", g.read(ask).first.trouble); assertEquals("asking again would only use it up", 5, got.size)
        answers += 429 to """{"error":{"code":"too_many_requests","message":"Rate limit exceeded for model gemini-3-flash (limit: 20 requests per day on Free Tier). Please retry in 21h16m16s or upgrade"}}"""; assertEquals("Daily limit reached, works again in 22 h", g.read(ask).first.trouble)
        answers += wrong(401, "authentication"); assertEquals(Answer.FAILED, g.read(ask).first.trouble); answers += 200 to """{"status":"incomplete","steps":[]}"""; assertEquals(Answer.FAILED, g.read(ask).first.trouble)
    }
    @Test fun `without a key nothing is sent, and the key can't be used up`() {
        key = null; assertFalse(g.ready); assertEquals(Answer.FAILED, g.read(ask).first.trouble); key = "k"; assertTrue(g.ready)
        repeat(Gemini.HOURLY) { answers += fine(); g.read(ask) }; assertEquals("Try again later", g.read(ask).first.trouble); time += 3_600_001; answers += fine(); assertEquals("", g.read(ask).first.trouble); assertEquals(Gemini.HOURLY + 1, got.size)
    }
    @Test fun `over the network`() {
        val dir = kotlin.io.path.createTempDirectory().toFile(); val s = serve(Store(dir), 0, g); val c = HttpClient.newHttpClient(); fun send(p: String, b: String? = null): HttpResponse<String> { return c.send(HttpRequest.newBuilder(URI("http://127.0.0.1:${s.address.port}$p")).apply { if (b != null) POST(HttpRequest.BodyPublishers.ofString(b)) }.build(), HttpResponse.BodyHandlers.ofString()) }
        try {
            assertEquals("gemini-3-flash-preview", Json.decodeFromString<About>(send("/about").body()).model); answers += fine("Name" to "Kenya Kaguyu"); val r = send("/read", Json.encodeToString(Ask.serializer(), ask)); assertEquals(200, r.statusCode()); assertEquals("Kenya Kaguyu", Json.decodeFromString<Answer>(r.body()).found[Info.Name])
            listOf("", "{}", "hello", """{"today":"soon"}""", "x".repeat(400_001)).forEach { assertEquals(400, send("/read", it).statusCode()) }; assertEquals(1, got.size)
        } finally { s.stop(0); dir.deleteRecursively() }
    }
}
