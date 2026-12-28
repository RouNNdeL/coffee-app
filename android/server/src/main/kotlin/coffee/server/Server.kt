package coffee.server

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import coffee.core.*
import kotlinx.serialization.json.*
import java.io.File
import java.net.InetSocketAddress
import java.nio.channels.FileChannel
import java.nio.file.*
import java.security.MessageDigest
import java.time.*
import java.util.concurrent.Executors

/**
 * Keeps the phone's data: the newest copy in copy.json, the earlier ones by date in older/.
 * A copy is only replaced by a phone that names the one it knows, so nothing is overwritten unseen.
 */
class Store(private val dir: File, private val now: () -> Instant = Instant::now) {
    private val file = File(dir, "copy.json"); private val older = File(dir, "older").apply { mkdirs() }
    @Synchronized fun copy(): ByteArray? = file.takeIf { it.isFile }?.readBytes()
    /** Every phone in use asks for this every few seconds, so it's only worked out when the file changed. */
    @Synchronized fun about(): About { val at = file.lastModified(); val now = at to file.length(); if (known?.first != now) known = now to (copy()?.let { describe(it)!!.copy(at = at) } ?: About()); return known!!.second }
    private var known: Pair<Pair<Long, Long>, About>? = null

    /** Null if [body] isn't a copy, false if the phone doesn't know the one that's here. */
    @Synchronized fun put(body: ByteArray, basedOn: String): Boolean? {
        describe(body) ?: return null; val old = copy()
        if (old != null) { val rev = About.rev(old); if (rev == About.rev(body)) return true; if (rev != basedOn) return false; keep(old) }
        write(file, body); file.setLastModified(now().toEpochMilli()); known = null; return true
    }
    private fun keep(old: ByteArray) {
        write(File(older, NAME.format(Instant.ofEpochMilli(file.lastModified()).atOffset(ZoneOffset.UTC)) + ".json"), old)
        // the last 20, then one a day for a month, then one a month for good
        val all = older(); val day = NAME.format(now().minus(Duration.ofDays(31)).atOffset(ZoneOffset.UTC)).take(10)
        val stay = all.take(20) + all.filter { it.name.take(10) >= day }.distinctBy { it.name.take(10) } + all.distinctBy { it.name.take(7) }
        (all - stay.toSet()).forEach { it.delete() }
    }
    fun older(): List<File> = older.listFiles { f -> f.name.endsWith(".json") }!!.sortedByDescending { it.name }
    /** Whole or not at all, also when the power goes. */
    private fun write(to: File, b: ByteArray) {
        val t = File(to.parentFile, ".${to.name}.new"); t.writeBytes(b); FileChannel.open(t.toPath(), StandardOpenOption.WRITE).use { it.force(true) }
        Files.move(t.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
    companion object {
        private val NAME = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss-SSS")
        fun describe(b: ByteArray): About? = runCatching { val o = Json.parseToJsonElement(b.decodeToString(throwOnInvalidSequence = true)).jsonObject; o["format"]!!.jsonPrimitive.int; About(About.rev(b), 0, o["coffees"]!!.jsonArray.size, o["brews"]!!.jsonArray.size) }.getOrNull()
    }
}

/** GET /about, GET and PUT /copy, POST /read, GET /rate, GET /app and /app.apk, and a small page for people. All of it only for who knows the [secret]. Null: for everyone, in tests. */
fun serve(store: Store, port: Int, gemini: Gemini = Gemini({ null }), rates: Rates = Rates(), secret: String? = null, releases: Releases = Releases(null)): HttpServer = HttpServer.create(InetSocketAddress(port), 0).apply {
    executor = Executors.newVirtualThreadPerTaskExecutor()
    createContext("/") { x -> val t = System.nanoTime(); var note = ""; try { if (x.requestURI.path == "/health") x.send(200, "text/plain", "ok\n") else if (secret != null && !x.knows(secret)) x.refuse() else answer(store, gemini, rates, releases, x) { note = ", $it" } } catch (e: Exception) { System.err.println("${x.requestMethod} ${x.requestURI.path}: $e"); runCatching { x.send(500, "text/plain", "Something went wrong, see the log\n") } } finally { x.close(); if (x.requestURI.path !in setOf("/about", "/health") || x.responseCode != 200) println(line(store, x, (System.nanoTime() - t) / 1_000_000) + note) } }
    start()
}
/** Who asked for what, and how it went. A refused copy also says what each side has. */
private fun line(store: Store, x: HttpExchange, ms: Long): String { val put = x.requestMethod == "PUT"; val a = if (put) store.about() else null
    val path = x.requestURI.path.filter { !it.isISOControl() }.take(80); val on = x.requestHeaders.getFirst("Based-On").orEmpty().filter { it.isLetterOrDigit() }.take(8)
    return "${x.remoteAddress.address.hostAddress} ${x.requestMethod} $path ${x.responseCode} ${ms}ms" + if (a != null) ", has ${a.coffees} coffees, ${a.brews} brews, ${a.rev.take(8)}" + (if (x.responseCode == 409) ", phone knew ${on.ifEmpty { "none" }}" else "") else "" }
private const val LIMIT = 100L shl 20
/** The app sends it as it is. A browser asks for a name too, which can be anything. */
private fun HttpExchange.knows(secret: String): Boolean { val (how, what) = requestHeaders.getFirst("Authorization").orEmpty().trim().split(' ', limit = 2).let { it[0].lowercase() to it.getOrElse(1) { "" }.trim() }
    val said = when (how) { "bearer" -> what; "basic" -> runCatching { java.util.Base64.getDecoder().decode(what).decodeToString() }.getOrNull()?.substringAfter(':', "").orEmpty(); else -> return false }
    // takes as long for a nearly right one as for a wrong one
    return MessageDigest.isEqual(sha(said), sha(secret)) }
private fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
/** Who guesses has to wait. */
private fun HttpExchange.refuse() { if (requestHeaders.getFirst("Authorization") != null) Thread.sleep(1000); responseHeaders.add("WWW-Authenticate", "Basic realm=\"Coffee\", charset=\"UTF-8\""); send(401, "text/plain", "Needs the secret\n") }
/** What's in [f], if it's long enough not to be guessed. */
fun secret(f: File): String? = f.takeIf { it.isFile }?.readText()?.trim()?.takeIf { s -> s.length >= 16 && s.none { it.isWhitespace() || it.isISOControl() || it.code > 126 } }
private fun answer(store: Store, gemini: Gemini, rates: Rates, releases: Releases, x: HttpExchange, note: (String) -> Unit) {
    val path = x.requestURI.path; val m = x.requestMethod; val about = { Json.encodeToString(About.serializer(), store.about().copy(model = if (gemini.ready) gemini.model else "", app = releases.now()?.about?.code ?: 0)) }
    when {
        m == "GET" && path == "/about" -> x.send(200, "application/json", about())
        m == "GET" && path == "/copy" -> store.copy()?.let { x.send(200, "application/json", it) } ?: x.send(404, "text/plain", "Nothing here yet\n")
        m == "PUT" && path == "/copy" -> {
            val body = x.requestBody.readNBytes((LIMIT + 1).toInt())
            when (if (body.size > LIMIT) null else store.put(body, x.requestHeaders.getFirst("Based-On").orEmpty())) { true -> x.send(200, "application/json", about()); false -> x.send(409, "application/json", about()); null -> x.send(400, "text/plain", "That isn't a copy\n") }
        }
        m == "POST" && path == "/read" -> {
            val ask = x.requestBody.readNBytes(400_001).takeIf { it.size <= 400_000 }?.let { b -> runCatching { Json.decodeFromString<Ask>(b.decodeToString()).also { java.time.LocalDate.parse(it.today) } }.getOrNull() }?.takeIf { it.text.length < 90_000 }
            if (ask == null) x.send(400, "text/plain", "That isn't a page\n") else { val (a, n) = gemini.read(ask); note(n); x.send(200, "application/json", Json.encodeToString(Answer.serializer(), a)) }
        }
        m == "GET" && path == "/rate" -> { val q = x.requestURI.query.orEmpty().split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val r = try { rates.rate(q["from"].orEmpty(), q["to"].orEmpty(), q["day"].orEmpty()) } catch (e: java.io.IOException) { note(e.message ?: e.javaClass.simpleName); return x.send(502, "text/plain", "No rates now\n") }
            if (r == null) x.send(404, "text/plain", "No such rate\n") else x.send(200, "application/json", Json.encodeToString(Rate.serializer(), Rate(r)))
        }
        m == "GET" && path.startsWith("/older/") -> store.older().find { it.name == path.removePrefix("/older/") }?.let { x.send(200, "application/json", it.readBytes()) } ?: x.send(404, "text/plain", "Not here\n")
        m == "GET" && path == "/app" -> releases.now()?.let { x.send(200, "application/json", Json.encodeToString(Release.serializer(), it.about)) } ?: x.send(404, "text/plain", "No app here\n")
        m == "GET" && path == "/app.apk" -> releases.now()?.let { a -> x.responseHeaders.add("Content-Type", "application/vnd.android.package-archive"); x.responseHeaders.add("Content-Disposition", "attachment; filename=\"${a.file.name}\""); a.file.inputStream().use { x.sendResponseHeaders(200, a.about.size); it.transferTo(x.responseBody) }; note(a.about.name) } ?: x.send(404, "text/plain", "No app here\n")
        m == "GET" && path == "/" -> x.send(200, "text/html; charset=utf-8", page(store, releases.now()?.about))
        else -> x.send(404, "text/plain", "Not here\n")
    }
}
private fun HttpExchange.send(code: Int, type: String, body: String) = send(code, type, body.toByteArray())
private fun HttpExchange.send(code: Int, type: String, body: ByteArray) { responseHeaders.add("Content-Type", type); responseHeaders.add("Cache-Control", "no-store"); responseHeaders.add("X-Content-Type-Options", "nosniff"); sendResponseHeaders(code, if (body.isEmpty()) -1 else body.size.toLong()); responseBody.write(body) }
private fun page(store: Store, app: Release?): String { val a = store.about(); val zone = ZoneId.systemDefault(); val f = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy, H:mm", java.util.Locale.UK)
    return """<!doctype html><html lang=en><meta charset=utf-8><meta name=viewport content="width=device-width"><title>Coffee</title><style>body{background:#000;color:#f4f3f1;font:17px/1.5 system-ui;max-width:34rem;margin:2rem auto;padding:0 1.2rem}a{color:inherit}li{margin:.3rem 0}</style><h1>Coffee</h1>""" +
        (if (a.rev.isEmpty()) "<p>Nothing here yet. Enter this address in the app: Settings, Server." else "<p>${a.coffees} coffees, ${a.brews} brews<br>Saved ${f.format(Instant.ofEpochMilli(a.at).atZone(zone))}<p><a href=/copy download=coffee.json>Download</a>") + (if (app == null) "" else "<p><a href=/app.apk>App ${app.name}</a>") +
        store.older().take(60).joinToString("") { "<li><a href=/older/${it.name} download>${it.name.take(10)} ${it.name.substring(11, 16).replace('-', ':')} UTC</a>" }.let { if (it.isEmpty()) "" else "<h2>Earlier</h2><ul>$it</ul>" } + "</html>" }

fun main() {
    // seconds: who starts asking and never ends doesn't hold on to it for good
    System.setProperty("sun.net.httpserver.maxReqTime", "60")
    val dir = File(System.getenv("DATA") ?: "data"); val port = System.getenv("PORT")?.toInt() ?: 8420
    if (!dir.isDirectory && !dir.mkdirs() || !dir.canWrite()) { System.err.println("Can't write to ${dir.absolutePath}"); kotlin.system.exitProcess(1) }
    val lock = File(System.getenv("SECRET_FILE") ?: "secret"); val secret = secret(lock) ?: run { System.err.println("No secret in ${lock.absolutePath}. It has to be alone in that file, at least 16 letters and digits. To make one: openssl rand -hex 16"); kotlin.system.exitProcess(1) }
    val gemini = Gemini(Gemini.fromFile(File(System.getenv("KEY_FILE") ?: "gemini.key")), System.getenv("MODEL")?.ifBlank { null } ?: Gemini.MODEL)
    val s = serve(Store(dir), port, gemini, secret = secret, releases = Releases(File(System.getenv("APP") ?: "app"))); Runtime.getRuntime().addShutdownHook(Thread { s.stop(2) }); println("Coffee server on port $port, data in ${dir.absolutePath}, ${if (gemini.ready) gemini.model else "no Gemini key yet"}")
}
