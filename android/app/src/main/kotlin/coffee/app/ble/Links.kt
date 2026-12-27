package coffee.app.ble

import android.content.SharedPreferences
import androidx.core.content.edit
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

enum class Link { Off, Connecting, On }

/** Bytes to and from one device. The real one is [BleWire]; tests use made-up ones. */
interface Wire {
    val link: StateFlow<Link>
    /** Android's number for why the connection broke last, 8 for one that timed out. */
    val reason: Int? get() = null
    /** Characteristic and bytes. */
    val data: SharedFlow<Pair<String, ByteArray>>
    /** Keeps trying until [stop]. */
    fun start(); fun stop()
    suspend fun write(characteristic: String, bytes: ByteArray): Boolean
}

/** How full a battery was, and when that was last heard. */
data class Charge(val percent: Int, val at: Long)
/** The last known charge of each device. It belongs to this phone, so it isn't part of what the server keeps. */
class Charges(private val kept: SharedPreferences) {
    fun last(device: String) = kept.getInt(device, -1).takeIf { it >= 0 }?.let { Charge(it, kept.getLong("$device at", 0)) }
    fun keep(device: String, c: Charge) = kept.edit { putInt(device, c.percent); putLong("$device at", c.at) }
}
/** The thermometer says it every few seconds: the same again only counts after a minute. */
private fun MutableStateFlow<Charge?>.heard(percent: Int, now: Long) { val c = value; if (c == null || c.percent != percent || now - c.at >= 60_000) value = Charge(percent, now) }

/** Keeps a device connected for as long as something needs it, and a minute longer: the next brew or bag often comes soon. */
class Need(private val wire: Wire, private val scope: CoroutineScope) {
    private val by = mutableSetOf<Any>(); private var end: Job? = null
    @Synchronized fun hold(who: Any) { by += who; start() }
    @Synchronized fun letGo(who: Any) { if (by.remove(who) && by.isEmpty()) end = scope.launch { delay(60_000); wire.stop() } }
    /** By hand: it stays until it's stopped by hand, or needed and let go. */
    @Synchronized fun start() { end?.cancel(); wire.start() }
    @Synchronized fun stop() { end?.cancel(); wire.stop() }
    /** The app is on the screen again. */
    @Synchronized fun resume() { if (by.isNotEmpty()) wire.start() }
}

/** The Timemore Dot. Every byte that goes to it passes [send], which only lets known, harmless commands through. */
class Scale(private val wire: Wire, private val scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis, charge: Charge? = null) {
    val link get() = wire.link
    val reason get() = wire.reason
    val need = Need(wire, scope)
    /** The last one known, also while it's not connected. */
    val battery = MutableStateFlow(charge)
    val weight = MutableStateFlow(DotEvent.Weight(0, 0, 0))
    private val _events = MutableSharedFlow<Pair<Long, DotEvent>>(extraBufferCapacity = 256)
    val events: SharedFlow<Pair<Long, DotEvent>> = _events
    private val acks = MutableSharedFlow<DotFrame>(extraBufferCapacity = 64)
    private val one = Mutex()
    /** Between the start of a tare and the 0 on the scale, readings mean nothing. */
    @Volatile var busy = false; private set
    @Volatile var stage = 0; private set

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { wire.data.collect { (c, b) -> if (c == Dot.NOTIFY) Dot.parse(b).forEach { take(it) } } }
        scope.launch { link.collect { if (it == Link.On) { read(Dot.BATTERY); read(Dot.MODE) } } }
    }
    private fun take(f: DotFrame) {
        if (f.op != Dot.PUSH) acks.tryEmit(f)
        val e = f.event() ?: return
        when (e) {
            is DotEvent.Weight -> weight.value = e
            is DotEvent.Battery -> battery.heard(e.percent, now())
            is DotEvent.Mode -> stage = if (e.mode == 2) e.stage else 0
        }
        _events.tryEmit(now() to e)
    }

    fun connect() = need.start()
    fun disconnect() = need.stop()

    /** One command at a time, each waits for its answer. A read is tried twice, a write only once. */
    suspend fun send(frame: ByteArray): Boolean {
        require(Dot.allowed(frame)) { "not on the list of safe commands" }
        val f = Dot.parse(frame).single()
        return one.withLock {
            repeat(if (f.op == Dot.READ) 2 else 1) {
                val answer = withTimeoutOrNull(1500) {
                    acks.onSubscription { if (!wire.write(Dot.WRITE, frame)) emit(DotFrame(f.op, f.cmd, byteArrayOf(0))) }
                        .first { it.op == f.op && it.cmd == f.cmd }
                }
                if (answer != null) return@withLock f.op == Dot.READ || answer.payload.firstOrNull()?.toInt() == 1
            }
            false
        }
    }
    private suspend fun read(cmd: Int) = send(Dot.read(cmd))

    private suspend fun zero(): Boolean = send(Dot.tare()) && withTimeoutOrNull(1500) { weight.first { abs(it.tenths) < 10 } } != null
    suspend fun tare(): Boolean = quietly { zero() }

    /** Gets the scale ready for a pour: it then notices the first water and the lift by itself. */
    suspend fun arm(doseTenths: Int): Boolean = quietly {
        send(Dot.mode(0)) && send(Dot.timerReset()) && zero() && send(Dot.dose(doseTenths.coerceIn(10, 1000))) && run {
            delay(500); abs(weight.value.tenths) < 10 || zero()
        } && send(Dot.mode(2))
    }
    /** Back to plain weighing after a pour. */
    suspend fun rest() = quietly { stage < 2 || send(Dot.mode(0)) && send(Dot.mode(1)) && send(Dot.clearDose()) && send(Dot.timerReset()) }

    private suspend fun quietly(f: suspend () -> Boolean): Boolean {
        if (busy || link.value != Link.On) return false
        busy = true
        return try { f() } finally { busy = false }
    }
}

/** The Deiss thermometer: one probe in the kettle. */
class Thermometer(private val wire: Wire, scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis, charge: Charge? = null) {
    val link get() = wire.link
    val reason get() = wire.reason
    val need = Need(wire, scope)
    /** The last one known, also while it's not connected. */
    val battery = MutableStateFlow(charge)
    /** Null: not connected, or no probe plugged in. */
    val temp = MutableStateFlow<Int?>(null)
    /** Counts readings, because the same temperature twice is news too. */
    val readings = MutableSharedFlow<Int?>(extraBufferCapacity = 16)

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            wire.data.collect { (c, b) ->
                if (c == core.TEMPS) { val t = core.temps(b).firstOrNull { it != null }; temp.value = t; readings.tryEmit(t) }
                if (c == core.EVENTS) core.batteryPercent(b)?.let { battery.heard(it, now()) }
            }
        }
        scope.launch {
            link.collectLatest { l ->
                if (l != Link.On) { temp.value = null; readings.tryEmit(null); return@collectLatest }
                core.setup().forEach { wire.write(core.WRITE, it); delay(200) }
                while (true) { wire.write(core.WRITE, core.battery()); delay(10_000) }
            }
        }
    }
    fun connect() = need.start()
    fun disconnect() = need.stop()
    private companion object { val core = coffee.core.Thermo }
}
