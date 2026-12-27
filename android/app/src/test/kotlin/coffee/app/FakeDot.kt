package coffee.app

import coffee.app.ble.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Behaves like the real scale as far as it's documented: answers, pour-over stages, ten readings a second. */
class FakeDot(private val scope: CoroutineScope, private val now: () -> Long) : Wire {
    override val link = MutableStateFlow(Link.Off)
    override val data = MutableSharedFlow<Pair<String, ByteArray>>(extraBufferCapacity = 256)
    val written = mutableListOf<DotFrame>()
    /** Grams on the plate. */
    var load = 0.0
    override var reason: Int? = null
    var inRange = true; var deaf = false
    private var zero = 0.0; var mode = 1; var stage = 0; private var t0 = 0L; private var top = 0.0
    private var job: Job? = null

    override fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (true) {
                if (inRange && link.value != Link.On) { delay(300); link.value = Link.On }
                if (!inRange && link.value == Link.On) link.value = Link.Connecting
                delay(100); live()
            }
        }
    }
    override fun stop() { job?.cancel(); job = null; link.value = Link.Off }

    private fun say(op: Int, cmd: Int, vararg p: Int) { if (link.value == Link.On) data.tryEmit(Dot.NOTIFY to Dot.frame(op, cmd, ByteArray(p.size) { p[it].toByte() })) }
    private fun i32(v: Int) = intArrayOf(v shr 24, v shr 16, v shr 8, v)
    private fun go(s: Int, final: Int = 0) { stage = s; say(Dot.PUSH, Dot.MODE, mode, s, *i32(final)) }
    private val g get() = load - zero

    private fun live() {
        if (mode == 2) {
            if (stage == 2 && g >= .5) { t0 = now(); top = g; go(3) }
            if (stage == 3 && now() - t0 >= 40_000) go(4)
            if (stage in 3..4) { if (g < top - 15 && now() - t0 > 40_000) go(5, Math.round(top * 10).toInt()) else top = maxOf(top, g) }
        }
        val timer = if (stage in 3..4) ((now() - t0) / 1000).toInt() else 0
        val w = i32(Math.round(g * 10).toInt()); say(Dot.PUSH, Dot.WEIGHT, *w, 0, 0, timer shr 8, timer)
    }

    override suspend fun write(characteristic: String, bytes: ByteArray): Boolean {
        check(characteristic == Dot.WRITE && Dot.allowed(bytes)) { "would never be sent" }
        val f = Dot.parse(bytes).single(); written += f
        if (link.value != Link.On) return false
        if (deaf) return true
        delay(40)
        if (f.op == Dot.READ) { if (f.cmd == Dot.MODE) say(Dot.READ, Dot.MODE, mode, stage) else say(Dot.READ, f.cmd, 0, 80); return true }
        say(Dot.WRITE_OP, f.cmd, 1)
        when (f.cmd) {
            Dot.TARE -> scope.launch { delay(250); zero = load }
            Dot.MODE -> { mode = 2; go(f.payload[1].toInt()) }
        }
        return true
    }
}
class FakeThermo : Wire {
    override val link = MutableStateFlow(Link.Off)
    override val data = MutableSharedFlow<Pair<String, ByteArray>>(extraBufferCapacity = 256)
    var there = false
    override fun start() { if (there) link.value = Link.On }
    override fun stop() { link.value = Link.Off }
    override suspend fun write(characteristic: String, bytes: ByteArray) = true
    fun temp(t: Int?) { val v = t ?: 0xFFF6; data.tryEmit(Thermo.TEMPS to ByteArray(12) { i -> (if (i > 1) (if (i % 2 == 0) 0xF6 else 0xFF) else if (i == 0) v and 255 else v shr 8).toByte() }) }
}
