package coffee.app.brew

import coffee.core.*
import kotlinx.coroutines.flow.*

/** The beeps for the water, of a brew or of tea. The boil rings until it's over or somebody says so, the others are heard once. */
class KettleBell(private val now: () -> Long, private val onWater: (Alert) -> Unit, private val onQuiet: () -> Unit) {
    private val _ringing = MutableStateFlow(false)
    /** The water boils. */
    val ringing: StateFlow<Boolean> = _ringing
    private var since = 0L

    /** [listening]: somebody waits for this water. */
    fun read(was: Kettle, k: Kettle, target: Int, listening: Boolean) {
        if (_ringing.value && (!k.boils(now()) || now() - since > RINGS)) dismiss()
        if (listening) k.alert(was, target)?.let { if (it == Alert.Boil) { _ringing.value = true; since = now() }; onWater(it) }
    }
    fun dismiss() { if (_ringing.value) { _ringing.value = false; onQuiet() } }
    private companion object { /** Then it gives up. */ const val RINGS = 5 * 60_000L }
}
