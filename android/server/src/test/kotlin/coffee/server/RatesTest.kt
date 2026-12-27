package coffee.server

import coffee.core.Rate
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import org.junit.*
import org.junit.Assert.*
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.*
import java.time.LocalDate

class RatesTest {
    private val asked = mutableListOf<String>(); private var code = 200; private var body = """[{"date":"2026-12-24","base":"EUR","quote":"PLN","rate":4.4243}]"""
    private val bank = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { x -> asked += x.requestURI.query; val a = body.toByteArray(); x.sendResponseHeaders(code, a.size.toLong()); x.responseBody.use { it.write(a) } }; start() }
    private val rates = Rates("http://127.0.0.1:${bank.address.port}/") { LocalDate.of(2026, 12, 27) }
    @After fun close() = bank.stop(0)

    @Test fun `asks once for a day, and never for one to come`() {
        repeat(2) { assertEquals(4.4243, rates.rate("EUR", "PLN", "2026-12-26")!!, 0.0) }; assertEquals(listOf("base=EUR&quotes=PLN&date=2026-12-26&providers=ecb"), asked); rates.rate("EUR", "PLN", "2026-12-28"); assertTrue(asked.last(), "date=2026-12-27" in asked.last())
        assertEquals(1.0, rates.rate("PLN", "PLN", "2026-12-26")!!, 0.0); listOf(Triple("XXX", "PLN", "2026-12-26"), Triple("EUR", "PLN&x=1", "2026-12-26"), Triple("EUR", "PLN", "soon"), Triple("EUR", "PLN", "1999-01-01")).forEach { (a, b, d) -> assertNull(rates.rate(a, b, d)) }; assertEquals(2, asked.size)
    }
    @Test fun `over the network`() {
        val dir = kotlin.io.path.createTempDirectory().toFile(); val s = serve(Store(dir), 0, rates = rates); val c = HttpClient.newHttpClient(); fun get(q: String): HttpResponse<String> = c.send(HttpRequest.newBuilder(URI("http://127.0.0.1:${s.address.port}/rate$q")).build(), HttpResponse.BodyHandlers.ofString())
        try {
            assertEquals(4.4243, Json.decodeFromString<Rate>(get("?from=EUR&to=PLN&day=2026-12-26").body()).rate, 0.0); assertEquals(404, get("").statusCode()); assertEquals(404, get("?from=EUR&to=ABC&day=2026-12-26").statusCode())
            body = "[]"; assertEquals("a rate that isn't there", 404, get("?from=CZK&to=PLN&day=2026-12-26").statusCode()); code = 500; assertEquals("tried again later", 502, get("?from=GBP&to=PLN&day=2026-12-26").statusCode())
        } finally { s.stop(0); dir.deleteRecursively() }
    }
}
