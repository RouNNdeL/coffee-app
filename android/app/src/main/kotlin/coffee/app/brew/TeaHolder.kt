package coffee.app.brew

import android.content.SharedPreferences
import androidx.core.content.edit
import coffee.app.ble.*
import coffee.app.data.json
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The scale by itself, and a cup of tea on it. Only a running clock is written down, so it survives the app being closed by Android. */
class TeaHolder(
    private val scale: Scale, private val thermo: Thermometer, private val kept: SharedPreferences, private val file: File, private val scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis,
    /** When it has to wake the phone, null: not at all. */ private val alarm: (Long?) -> Unit = {}, private val bell: (Boolean) -> Unit = {},
    onWater: (Alert) -> Unit = {}, /** [Alert.Boil] rings until this. */ onQuiet: () -> Unit = {},
) {
    private val _tea = MutableStateFlow(read())
    /** Null: plain weighing. */
    val tea: StateFlow<Tea?> = _tea
    /** What's on the scale, whoever uses it. */
    val hold = MutableStateFlow(Hold())
    /** Tea was tapped with something on the scale that isn't leaves: it's tared as soon as it's steady. */
    private var clear = false
    private val water = KettleBell(now, onWater, onQuiet)
    /** The water boils. */
    val ringing get() = water.ringing

    init {
        scope.launch { scale.events.collect { (at, e) -> if (e is DotEvent.Weight && !scale.busy && scale.link.value == Link.On) weight(at, e.tenths) } }
        scope.launch { scale.link.collect { if (it != Link.On) { hold.value = Hold(); change { alone() } } } }
        scope.launch { thermo.readings.collect(::warm) }
        // it needs both devices, whatever page is open
        scope.launch { tea.map { it?.busy == true }.distinctUntilChanged().collect { needs(BUSY, it) } }
        scope.launch { tea.map { t -> t?.takeIf { it.waiting }?.let { it.step to it.target } }.distinctUntilChanged().collectLatest { if (it != null) { delay(FORGOTTEN); finish() } } }
        scope.launch { tea.map { t -> t?.end?.takeIf { !t.due } }.distinctUntilChanged().collectLatest { end -> alarm(end); if (end != null) { delay(end - now()); up() } } }
        scope.launch { tea.map { it?.due == true }.distinctUntilChanged().collectLatest { if (it) try { bell(true); delay(RINGS) } finally { bell(false) } } }
    }
    private fun read() = runCatching { json.decodeFromString<Tea>(file.readText()) }.getOrNull()?.alone()?.takeIf { it.left(now()) > -RINGS.inWholeSeconds }

    private fun weight(at: Long, t: Int) {
        hold.update { it.read(t) }
        if (clear) hold.value.let { h -> if (h.last.size == 5 && h.last.max() - h.last.min() <= 3) { clear = false; if (t > NOT_LEAVES || t < -10) tare() } }
        change { read(at, t) }
    }
    private fun warm(t: Int?) { val o = _tea.value ?: return; val n = o.warm(t, now()); if (n === o) return; set(n); water.read(o.kettle, n.kettle, n.target, true) }
    /** Time is up. The alarm says so too, whichever is first. */
    fun up() { if ((_tea.value ?: return).left(now()) <= .05) change { up() } }

    fun tare() { scope.launch { zero { tared(now()) } } }
    private suspend fun zero(then: Tea.() -> Tea) { if (scale.tare()) { hold.value = Hold(); change(then) } }
    fun open() { if (_tea.value != null) return; set(Tea(kept.getInt(TIME, 180)).run { copy(target = kept.getInt(TARGET, target)) }.warm(thermo.temp.value, now())); clear = true }
    fun next() {
        val t = _tea.value?.takeIf { it.step == TeaStep.Leaves } ?: return; val g = hold.value.now + t.removed
        clear = false; set(t.next(g)); scope.launch { zero { tared(now(), g) } }
    }
    fun start() = change { start(now()) }
    fun again() { val t = _tea.value ?: return; set(t.again()); tare() }
    fun back() { clear = false; set((_tea.value ?: return).back()) }
    fun finish() { clear = false; set(null) }
    fun time(by: Int) { change { time(by, now()) }; _tea.value?.let { t -> kept.edit { putInt(TIME, t.chosen) } } }
    fun target(by: Int) { change { target(by) }; _tea.value?.let { t -> kept.edit { putInt(TARGET, t.target) } } }
    fun dismiss() = water.dismiss()
    /** A coffee or a split wants the scale: a clock that runs goes on, anything else is over. */
    fun giveWay() { val t = _tea.value ?: return; if (t.start != null) set(t.alone()) else finish() }

    /** The page is there: it needs both devices. */
    fun shown(yes: Boolean) = needs(this, yes)
    private fun needs(who: Any, yes: Boolean) = listOf(scale.need, thermo.need).forEach { if (yes) it.hold(who) else it.letGo(who) }

    private fun change(f: Tea.() -> Tea) { val t = _tea.value ?: return; val n = t.f(); if (n != t) set(n) }
    private fun set(n: Tea?) {
        val old = _tea.value; _tea.value = n
        // whoever goes on has heard it
        if (n?.step != old?.step || n?.start != null) water.dismiss()
        if (n?.start == null) { if (old?.start != null) file.delete() } else if (old?.end != n.end || old?.step != n.step || old.due != n.due) runCatching { file.writeText(json.encodeToString(Tea.serializer(), n)) }
    }
    private companion object { const val TIME = "time"; const val TARGET = "target"; const val BUSY = "tea"; const val NOT_LEAVES = 300; /** Then it gives up. */ val RINGS = 5.minutes; /** Nobody pours this water any more. */ val FORGOTTEN = 1.hours }
}
