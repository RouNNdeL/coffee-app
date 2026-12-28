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
    @Test fun `the app for the phones`() { val app = dir.newFolder("app"); val key = "correct-horse-battery"; val s = serve(Store(dir.newFolder("d")), 0, secret = key, releases = Releases(app)); val c = HttpClient.newHttpClient()
        fun get(path: String, k: String? = key) = c.send(HttpRequest.newBuilder(URI("http://127.0.0.1:${s.address.port}$path")).apply { if (k != null) header("Authorization", "Bearer $k") }.build(), HttpResponse.BodyHandlers.ofByteArray())
        fun about() = Json.decodeFromString<About>(get("/about").body().decodeToString())
        fun offer(code: Int, b: ByteArray) { java.io.File(app, "c-$code.apk").writeBytes(b); java.io.File(app, "output-metadata.json").writeText("""{"elements":[{"versionCode":$code,"versionName":"0.$code.0","outputFile":"../c-$code.apk"}]}""") }
        try { assertEquals(0, about().app); assertEquals(404, get("/app").statusCode()); assertEquals(404, get("/app.apk").statusCode())
            val b = ByteArray(300_000) { (it * 7).toByte() }; java.io.File(app, "news.txt").writeText("A wheel\n\n Updates \n"); offer(58, b); assertEquals(58, about().app)
            assertEquals(coffee.core.Release(58, "0.58.0", listOf("A wheel", "Updates"), 300_000, About.rev(b)), Json.decodeFromString<coffee.core.Release>(get("/app").body().decodeToString())); assertArrayEquals(b, get("/app.apk").body()); assertTrue("App 0.58.0" in get("/").body().decodeToString())
            listOf("/app", "/app.apk").forEach { assertEquals(401, get(it, null).statusCode()) }
            offer(159, b + 1); assertEquals(159, about().app); assertEquals(300_001, get("/app.apk").body().size); java.io.File(app, "c-159.apk").writeBytes(b); assertEquals("half copied", 0, about().app); java.io.File(app, "output-metadata.json").writeText("{"); assertEquals(0, about().app)
        } finally { s.stop(0) } }
    @Test fun `nothing without the secret`() { val key = "correct-horse-battery"; Store(dir.root).put(copy(2), ""); val s = serve(Store(dir.root), 0, secret = key); val c = HttpClient.newHttpClient()
        fun ask(p: String, says: String?, f: HttpRequest.Builder.() -> Unit = {}): HttpResponse<String> = c.send(HttpRequest.newBuilder(URI("http://127.0.0.1:${s.address.port}$p")).apply(f).apply { if (says != null) header("Authorization", says) }.build(), HttpResponse.BodyHandlers.ofString())
        fun basic(t: String) = "Basic " + java.util.Base64.getEncoder().encodeToString(t.toByteArray())
        val older = dir.root.resolve("copy.json").readBytes()
        try { listOf("/", "/about", "/copy", "/older/x", "/rate?from=EUR&to=PLN&day=2026-12-01", "/nothing").forEach { p -> ask(p, null).run { assertEquals(p, 401, statusCode()); assertFalse(body().contains("coffees")); assertTrue(headers().firstValue("WWW-Authenticate").get().startsWith("Basic")) } }
            listOf("Bearer", "Bearer ", "Bearer $key ".dropLast(2), "Bearer ${key}x", "Bearer ${key.uppercase()}", key, "Basic $key", "Basic !!", basic(key), basic("kris:"), basic("kris:nope")).map { h -> kotlin.concurrent.thread { assertEquals(h, 401, ask("/about", h).statusCode()) } }.forEach { it.join() }
            assertEquals(401, ask("/copy", "Bearer nope") { PUT(HttpRequest.BodyPublishers.ofByteArray(copy(9))) }.statusCode()); assertArrayEquals(older, Store(dir.root).copy())
            assertEquals(200, ask("/about", "Bearer $key").statusCode()); assertEquals(200, ask("/copy", "bearer $key").statusCode()); assertTrue("a browser", ask("/", basic("anyone:$key")).body().contains("2 coffees")); assertEquals("ok\n", ask("/health", null).body())
        } finally { s.stop(0) } }
    @Test fun `a secret that's any good`() { val f = dir.newFile(); fun of(s: String) = secret(f.apply { writeText(s) })
        assertEquals("0123456789abcdef", of("0123456789abcdef\n")); listOf("", "short", "0123456789 abcdef", "żółć0123456789abcdef").forEach { assertNull(it, of(it)) }; assertNull(secret(dir.root)); assertNull(secret(dir.root.resolve("none"))) }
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
