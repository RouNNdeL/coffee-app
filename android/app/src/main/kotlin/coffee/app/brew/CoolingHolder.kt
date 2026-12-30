package coffee.app.brew

import coffee.app.ble.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Keeps the thermometer after a brew, in case it's put into the coffee, and says when that has cooled down. Nothing of it is saved. [elsewhere]: the thermometer is needed for something else. */
class CoolingHolder(private val thermo: Thermometer, brew: Flow<Brew?>, elsewhere: Flow<Boolean>, private val target: () -> Int, scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis, private val onReady: (Int) -> Unit) {
    private val _cooling = MutableStateFlow<Cooling?>(null)
    val cooling: StateFlow<Cooling?> = _cooling

    init {
        scope.launch { var was: Step? = null
            brew.collect { b -> if (b?.step == Step.Done) { if (was != null && was != Step.Done && thermo.link.value == Link.On) start(b.kettle.air) } else if (b != null) finish(); was = b?.step }
        }
        scope.launch { elsewhere.collect { if (it) finish() } }
        scope.launch { thermo.readings.collect { t -> _cooling.update { it?.read(t, now()) }; val at = target(); if (_cooling.value?.ready(at) == true) { finish(); onReady(at) } } }
        scope.launch { _cooling.map { it != null }.distinctUntilChanged().collectLatest { on -> while (on) { delay(1000); if (_cooling.value?.over(now()) == true) finish() } } }
    }
    /** [low]: how cold it got since it was taken out of the kettle. */
    private fun start(low: Int?) { thermo.need.hold(this); _cooling.value = Cooling(now(), low = low).read(thermo.temp.value, now()) }
    fun finish() { if (_cooling.getAndUpdate { null } != null) thermo.need.letGo(this) }
}
