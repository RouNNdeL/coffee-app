package coffee.app.nfc

import kotlinx.coroutines.flow.*

/** A tag held to the phone. [mine]: a page was waiting for it, so a blank one got an id. No id: it couldn't be read or written. */
data class Scan(val id: String?, val mine: Boolean)
class TagDesk {
    /** A page is waiting for one. */ val waits = MutableStateFlow(false); var wanted by waits::value
    val scans = MutableSharedFlow<Scan>(extraBufferCapacity = 8); private var first: Scan? = null
    /** A tag can open the app: then it's here before anything listens, and waits. */
    @Synchronized fun send(s: Scan) { if (scans.subscriptionCount.value == 0 && !s.mine) first = s else scans.tryEmit(s) }
    @Synchronized private fun waiting() = first.also { first = null }
    /** The ones no page was waiting for. */
    val others: Flow<Scan> = scans.onSubscription { waiting()?.let { emit(it) } }.filter { !it.mine }
}
