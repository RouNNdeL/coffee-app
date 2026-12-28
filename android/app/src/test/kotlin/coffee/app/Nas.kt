package coffee.app

import coffee.app.data.Server
import coffee.app.data.json
import coffee.core.About
import java.io.File
import java.net.URI
import java.net.http.*
import java.util.concurrent.TimeUnit

/** The real server, as its own program like on the NAS. Its data stays in [dir] when it stops. */
class Nas(private val dir: File, port: Int = 0, app: File = File(dir, "app"), model: String? = null, bank: String? = null) : AutoCloseable {
    private val process: Process; val port: Int; val address get() = "127.0.0.1:$port"; private val http = HttpClient.newHttpClient()
    init {
        dir.mkdirs(); val secret = File(dir, "secret").apply { writeText(SECRET) }; val key = File(dir, "llm.key").apply { if (model != null) writeText("key") }
        process = ProcessBuilder(System.getProperty("coffee.server")).redirectErrorStream(true).apply { environment() += mapOf("DATA" to "$dir", "APP" to "$app", "PORT" to "$port", "SECRET_FILE" to "$secret", "LLM_KEY_FILE" to "$key", "LLM_URL" to model.orEmpty(), "RATES_URL" to bank.orEmpty()) }.start()
        val said = process.inputStream.bufferedReader(); val first = said.readLine(); this.port = Regex("Listening on port (\\d+)").find(first.orEmpty())?.groupValues?.get(1)?.toInt() ?: error("The server says: $first")
        // it stops if nobody listens
        Thread { runCatching { said.forEachLine { } } }.apply { isDaemon = true }.start()
    }
    fun about(): About = json.decodeFromString(ask("/about") { })
    fun copy() = ask("/copy") { }
    /** As another phone would. */
    fun put(copy: String, on: String = about().rev) { ask("/copy") { PUT(HttpRequest.BodyPublishers.ofString(copy)).header("Based-On", on) } }
    fun older() = File(dir, "older").listFiles()!!.sortedByDescending { it.name }
    fun forget() { File(dir, "copy.json").delete() }
    private fun ask(path: String, f: HttpRequest.Builder.() -> Unit): String { val r = http.send(HttpRequest.newBuilder(URI("http://$address$path")).header("Authorization", "Bearer $SECRET").apply(f).build(), HttpResponse.BodyHandlers.ofString()); check(r.statusCode() == 200) { "$path: ${r.statusCode()} ${r.body()}" }; return r.body() }
    override fun close() { process.destroy(); if (!process.waitFor(10, TimeUnit.SECONDS)) process.destroyForcibly() }
    companion object { const val SECRET = "correct-horse-battery" }
}
/** Connected, and it knows the secret. */
fun Server.connect(nas: Nas) { connect(nas.address); unlock(Nas.SECRET) }
