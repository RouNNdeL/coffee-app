package coffee.server

import coffee.core.About
import kotlinx.serialization.json.Json
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import java.net.URI
import java.net.http.*
import java.time.*

class ServerTest {
    @get:Rule val dir = TemporaryFolder()
    private var now = Instant.parse("2026-12-26T10:00:00Z")
    private fun copy(n: Int) = """{"format":1,"coffees":[${(1..n).joinToString { """{"id":$it}""" }}],"brews":[]}""".toByteArray()

    @Test fun `only a phone that knows the copy may replace it`() { val s = Store(dir.root) { now }
        assertEquals(About(), s.about()); assertEquals(true, s.put(copy(1), "")); val first = s.about(); assertEquals(1, first.coffees); assertEquals(now.toEpochMilli(), first.at)
        assertEquals("an empty phone", false, s.put(copy(0), "")); assertEquals("one that's behind", false, s.put(copy(3), "abc")); assertArrayEquals(copy(1), s.copy())
        assertEquals("sent twice, the answer got lost", true, s.put(copy(1), "")); assertTrue(s.older().isEmpty())
        now += Duration.ofMinutes(1); assertEquals(true, s.put(copy(2), first.rev)); assertArrayEquals(copy(2), s.copy()); assertArrayEquals(copy(1), s.older().single().readBytes())
        listOf("", "{}", "[]", "not json", """{"format":1,"coffees":[]""").forEach { assertNull(it, s.put(it.toByteArray(), s.about().rev)) }; assertArrayEquals(copy(2), s.copy())
        assertArrayEquals("after a restart", copy(2), Store(dir.root).copy())
    }
    @Test fun `earlier copies thin out, but never disappear`() { val s = Store(dir.root) { now }
        repeat(400) { i -> now += Duration.ofHours(12); assertEquals(true, s.put(copy(i % 40 + 1), s.about().rev)) }
        val names = s.older().map { it.name }; val months = names.map { it.take(7) }.distinct()
        assertEquals("every month since the start", listOf("2027-07", "2027-06", "2027-05", "2027-04", "2027-03", "2027-02", "2027-01", "2026-12"), months); assertTrue("${names.size}", names.size in 40..60); assertTrue(names.take(20).zipWithNext().all { (a, b) -> a > b })
    }
    @Test fun `over the network`() {
        val s = serve(Store(dir.root) { now }, 0); val c = HttpClient.newHttpClient(); val at = "http://127.0.0.1:${s.address.port}"
        fun ask(p: String, f: HttpRequest.Builder.() -> Unit = {}): HttpResponse<String> { return c.send(HttpRequest.newBuilder(URI(at + p)).apply(f).build(), HttpResponse.BodyHandlers.ofString()) }
        fun put(b: ByteArray, on: String): HttpResponse<String> { return ask("/copy") { PUT(HttpRequest.BodyPublishers.ofByteArray(b)); header("Based-On", on) } }
        try {
            assertEquals(404, ask("/copy").statusCode()); assertTrue(ask("/").body().contains("Nothing here yet")); val r = put(copy(2), ""); assertEquals(200, r.statusCode()); val a = Json.decodeFromString<About>(r.body()); assertEquals(2, a.coffees); assertEquals(a, Json.decodeFromString<About>(ask("/about").body()))
            put(copy(5), "x").run { assertEquals(409, statusCode()); assertEquals(a, Json.decodeFromString<About>(body())) }; assertEquals(400, put("hello".toByteArray(), a.rev).statusCode()); assertEquals(200, put(copy(3), a.rev).statusCode()); assertEquals(String(copy(3)), ask("/copy").body())
            assertTrue(ask("/").body().contains("3 coffees")); val old = dir.root.resolve("older").list()!!.single(); assertEquals(String(copy(2)), ask("/older/$old").body())
            listOf("/older/..%2Fcopy.json", "/older/", "/nothing").forEach { assertEquals(it, 404, ask(it).statusCode()) }; assertEquals(404, ask("/copy") { DELETE() }.statusCode())
        } finally { s.stop(0) }
    }
}
