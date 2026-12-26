package coffee.app.brew

import coffee.app.ble.*
import coffee.app.data.Repo
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Small bags being filled from [bag]. [now]: the scale's reading, [shown]: what's in the small bag, also while it's [off] the scale. [made]: grams in the ones that are done. Each is saved right away, because its tag is written then. */
data class SplitState(val bag: Bag, val phase: Fill = Fill.Wait, val shown: Int = 0, val canSave: Boolean = false, val now: Int = 0, val off: Boolean = false, val made: List<Int> = emptyList()) {
    val left get() = bag.leftTenths - made.sum() - if (phase == Fill.Fill || phase == Fill.Scan) shown else 0
}

class Splitter(private val repo: Repo, private val scale: Scale, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<SplitState?>(null)
    val state: StateFlow<SplitState?> = _state
    private var fill = Filling(); private var job: Job? = null

    fun start(bag: Bag) {
        fill = Filling(); _state.value = SplitState(bag); scale.connect(); job?.cancel()
        job = scope.launch { scale.events.collect { (_, e) -> if (e is DotEvent.Weight && !scale.busy && scale.link.value == Link.On) { if (fill.read(e.tenths)) { show(); launch { fill.tared(scale.tare()); show() } } else show() } } }
    }
    private fun show() { _state.update { it?.copy(phase = fill.phase, shown = fill.shown, now = fill.now, off = fill.off, canSave = fill.canSave && scale.link.value == Link.On) } }
    fun tare() { if (_state.value == null || job == null || scale.busy || scale.link.value != Link.On) return; fill.tare(); show(); scope.launch { fill.tared(scale.tare()); show() } }
    /** Saves what's in the bag, with its tag or without. */
    fun save(tag: String?) {
        val s = _state.value ?: return; if (!fill.canSave || scale.link.value != Link.On) return
        val g = fill.saved(); _state.value = s.copy(phase = fill.phase, shown = g, now = g, off = false, canSave = false, made = s.made + g)
        scope.launch { repo.split(s.bag.id, g, tag) }
    }
    fun stop() { job?.cancel(); job = null; _state.value = null }
    fun pause() { job?.cancel(); job = null }
}
