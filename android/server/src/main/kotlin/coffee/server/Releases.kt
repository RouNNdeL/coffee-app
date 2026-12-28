package coffee.server

import coffee.core.Release
import kotlinx.serialization.json.*
import java.io.File
import java.security.*

/** The app for the phones, from a folder server/offer.sh puts it in: the file, what the build says about it, and what's new in news.txt, one thing a line. */
class Releases(private val dir: File?) {
    class Apk(val about: Release, val file: File)
    private var known: Pair<List<Long>, Apk?>? = null
    /** Null: there's none, or it's just being copied. Every phone in use asks for this all the time, so it's only worked out when a file changed. */
    @Synchronized fun now(): Apk? { val told = File(dir ?: return null, "output-metadata.json"); val news = File(dir, "news.txt"); val at = listOf(told.lastModified(), told.length(), news.lastModified(), news.length()); if (known?.first != at) known = at to read(told, news)
        return known!!.second?.takeIf { it.file.length() == it.about.size } }
    private fun read(told: File, news: File) = runCatching { val o = Json.parseToJsonElement(told.readText()).jsonObject["elements"]!!.jsonArray.single().jsonObject; val f = File(dir, File(o["outputFile"]!!.jsonPrimitive.content).name); val sum = MessageDigest.getInstance("SHA-256")
        DigestInputStream(f.inputStream(), sum).use { it.transferTo(java.io.OutputStream.nullOutputStream()) }
        Apk(Release(o["versionCode"]!!.jsonPrimitive.int, o["versionName"]!!.jsonPrimitive.content, if (news.isFile) news.readLines().map { it.trim() }.filter { it.isNotEmpty() } else emptyList(), f.length(), sum.digest().toHexString()), f)
    }.getOrNull()
}
