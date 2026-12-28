package coffee.core

import kotlinx.serialization.Serializable

/** A version of the app the server has. [code] counts up with every one, [name] is what people see: "0.13.0". [sha] names the file by its content, like [About.rev]. */
@Serializable data class Release(val code: Int, val name: String, val news: List<String> = emptyList(), val size: Long = 0, val sha: String = "")
