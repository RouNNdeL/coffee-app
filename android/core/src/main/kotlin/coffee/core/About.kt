package coffee.core

import kotlinx.serialization.Serializable

/** What the server has. [rev] names the copy by its content, and is empty when there's none. */
@Serializable data class About(val rev: String = "", val at: Long = 0, val coffees: Int = 0, val brews: Int = 0, /** The model that reads pages and bags. Empty: there's no key for one. */ val model: String = "", /** The [Release.code] of the app it has for the phones. 0: none. */ val app: Int = 0) {
    companion object {
        /** The phone and the server have to get the same one, so there's only this. */
        fun rev(copy: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(copy).toHexString()
    }
}
