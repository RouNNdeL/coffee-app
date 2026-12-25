package coffee.app.nfc

import android.nfc.*
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import coffee.app.data.Library
import coffee.core.*
import java.security.SecureRandom

/** What a scan leads to. */
sealed interface TagAction {
    /** The coffee's page with this bag as the large one, or shown as frozen. */
    data class Show(val bag: Bag) : TagAction
    data class SecondBag(val bag: Bag) : TagAction
    data class Unknown(val tag: String?) : TagAction
}

/** A brew never changes its coffee or bag by a scan, except for a second open bag of the same coffee while the beans are weighed. */
fun route(tag: String?, library: Library, brew: Brew?): TagAction {
    val bag = library.coffees.firstNotNullOfOrNull { c -> c.bags.find { it.tag != null && it.tag == tag } }
    return when {
        bag == null || bag.emptied != null -> TagAction.Unknown(tag)
        brew != null && brew.step == Step.Beans && bag.coffeeId == brew.coffeeId && !bag.isFrozen && bag.id != brew.bagId -> TagAction.SecondBag(bag)
        else -> TagAction.Show(bag)
    }
}

/** The tag holds nothing but a short id. Everything else is in the app. */
object TagIo {
    private const val DOMAIN = "coffee.dial"; private const val TYPE = "bag"
    private const val LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    fun newId(): String = SecureRandom().let { r -> (1..8).map { LETTERS[r.nextInt(LETTERS.length)] }.joinToString("") }

    fun message(id: String) = NdefMessage(NdefRecord.createExternal(DOMAIN, TYPE, id.toByteArray()), NdefRecord.createApplicationRecord(DOMAIN))
    fun id(m: NdefMessage?): String? = m?.records?.firstOrNull { it.tnf == NdefRecord.TNF_EXTERNAL_TYPE && String(it.type).equals("$DOMAIN:$TYPE", true) }
        ?.payload?.let { String(it) }?.takeIf { it.length == 8 && it.all { c -> c in LETTERS } }
    fun read(t: Tag): String? = id(Ndef.get(t)?.cachedNdefMessage)

    /** The tag's id, or a new one written to it. Null if it was taken away too soon or can't be written. */
    fun claim(t: Tag): String? = read(t) ?: runCatching {
        val id = newId(); val m = message(id); val n = Ndef.get(t)
        if (n != null) n.use { it.connect(); if (!it.isWritable || it.maxSize < m.byteArrayLength) return null; it.writeNdefMessage(m) }
        else NdefFormatable.get(t)?.use { it.connect(); it.format(m) } ?: return null
        id
    }.getOrNull()
}
