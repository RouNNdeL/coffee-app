package coffee.app.brew

import coffee.app.ble.*
import coffee.app.data.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

/**
 * The one brew that can run. It belongs to the process, not to a screen, and is written to disk,
 * so it goes on when the app is left, locked or closed by Android.
 */
class BrewHolder(
    private val repo: Repo, private val scale: Scale, private val thermo: Thermometer, private val file: File,
    private val scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis,
    private val onSaved: (BrewRow) -> Unit = {}, private val onReady: () -> Unit = {}, private val onUndone: () -> Unit = {},
) {
    private val _brew = MutableStateFlow<Brew?>(null)
    val brew: StateFlow<Brew?> = _brew
    /** The brew just saved: shown in the summary and in the "How was it?" strip until rated or put away. */
    val last = MutableStateFlow<BrewRow?>(null)
    /** A bag with next to nothing left after the brew. */
    val askEmpty = MutableStateFlow<Bag?>(null)
    private var tracker: PourTracker? = null
    private var arming = false
    /** The scale was told to wait for the first pour. Stays true over a lost connection, because the scale goes on by itself. */
    private var armed = false
    private var armTried = 0L
    private var written = 0L
    private val saving = kotlinx.coroutines.sync.Mutex()

    init {
        runCatching { json.decodeFromString<Brew>(file.readText()) }.getOrNull()?.let { b ->
            _brew.value = b
            armed = b.step == Step.Pour
            if (armed) tracker = PourTracker(b.profile, b.pourDose, b.track ?: Track()).also { it.lost(now()) }
        }
        scope.launch { scale.events.collect { (at, e) -> event(at, e) } }
        scope.launch { thermo.readings.collect(::temperature) }
        scope.launch { scale.link.collect { l -> if (l != Link.On) lost() } }
        scope.launch { while (true) { delay(250); tick() } }
    }

    // from the devices

    private fun event(at: Long, e: DotEvent) {
        val b = _brew.value ?: return
        if (scale.link.value != Link.On) return // a last reading can arrive just after the connection broke
        when (e) {
            is DotEvent.Weight -> if (!scale.busy) {
                if (b.step != Step.Pour) { if (b.step in MEASURING) set(b.scale(e.tenths, e.flowTenths), quiet = true) }
                else { val again = tracker?.weight(at, e.tenths) == true; pour(b.scale(e.tenths, e.flowTenths)); if (again || tracker?.track?.phase == Phase.Armed && !armed) arm() }
            }
            is DotEvent.Mode -> if (b.step == Step.Pour && e.mode == 2 && !scale.busy) {
                if (e.pushed) tracker?.stage(at, e.stage, e.finalTenths)
                else if (e.stage in 3..4 && armed) tracker?.startedAlready(at, scale.weight.value.timer)
                else if (e.stage != 2 && tracker?.track?.phase == Phase.Armed) armed = false
                pour(b)
            }
            is DotEvent.Battery -> {}
        }
    }

    private fun temperature(t: Int?) {
        val b = _brew.value ?: return
        if (b.step == Step.Done || b.step == Step.Start) return
        val was = b.kettle.state(b.target)
        val n = if (t == null) (if (b.probe) b.thermometer(null) else return) else b.thermometer(t)
        set(n, quiet = true)
        if (n.step in listOf(Step.Heat, Step.Ground) && n.kettle.state(n.target) == Heat.Ready && was != Heat.Ready && was != Heat.Under) onReady()
    }
    private fun lost() { val b = _brew.value ?: return; if (b.step == Step.Pour) { tracker?.lost(now()); pour(b) } }
    private fun tick() { val b = _brew.value ?: return; val t = tracker ?: return; if (b.step == Step.Pour) { t.tick(now()); if (t.track != b.track) pour(b) } }

    private fun pour(b: Brew) {
        val t = tracker ?: return
        set(b.pouring(t.track), quiet = b.track?.phase == t.track.phase && b.track?.starts?.size == t.track.starts.size)
        if (t.track.phase == Phase.Ended) end(b.pouring(t.track).done(t.track))
    }

    private fun arm() {
        val b = _brew.value ?: return; val t = tracker ?: return
        if (arming || b.step != Step.Pour || t.track.phase == Phase.Running && t.seconds(now()) > 15 || now() - armTried < 1500) return
        arming = true; armTried = now()
        scope.launch {
            try {
                armed = false; t.reset(); set(b.copy(hold = Hold(), track = t.track))
                val ok = scale.arm(b.pourDose)
                if (tracker === t) armed = ok else scale.rest()
            }
            finally { arming = false }
        }
    }

    // from the person

    /** A new brew of this coffee, set up like its last one. False while another one runs. */
    fun open(coffeeId: Long): Boolean {
        val b = _brew.value
        if (b?.live == true) return b.coffeeId == coffeeId
        val l = repo.library.value; val c = l.coffee(coffeeId) ?: return false; val bag = c.large ?: return false; val s = l.start(coffeeId) ?: return false
        last.value = null; askEmpty.value = null
        set(Brew(coffeeId, c.coffee.name, bag.id, s.brewer, s.grinder, l.profiles.first { it.id == s.profileId }, s.grind, s.strength, s.target,
            l.settings.extraG, best(l, coffeeId, s.brewer, s.grinder), s.grindFrom, s.firstBrew, l.settings.lastMix).thermometer(thermo.temp.value).let { if (thermo.temp.value == null) it.noThermometer() else it })
        scale.connect(); thermo.connect()
        return true
    }
    private fun best(l: Library, coffee: Long, b: Brewer, g: Grinder) = bestGrinds(l.past().filter { it.coffeeId == coffee && it.brewer == b && it.grinder == g })

    fun gear(brewer: Brewer? = null, grinder: Grinder? = null) = change { b ->
        val l = repo.library.value; val s = l.start(b.coffeeId, brewer ?: b.brewer, grinder ?: b.grinder) ?: return@change b
        val p = if (brewer != null) l.profiles.find { it.id == s.profileId } ?: b.profile else b.profile
        b.copy(brewer = s.brewer, grinder = s.grinder, grind = s.grind, grindFrom = s.grindFrom, best = best(l, b.coffeeId, s.brewer, s.grinder),
            // pour-over profiles don't fit the other brewers
            profile = if (s.brewer.pourOver || p.free) p else l.profiles.find { it.free } ?: Profile(0, emptyList()))
    }
    fun profile(p: Profile) = change { it.copy(profile = p) }
    fun grind(n: Int) = change { it.copy(grind = n.coerceIn(it.grinder.scale.range)) }
    fun strength(by: Int) = change { it.copy(strength = (it.strength + by).coerceIn(Water.strengths)) }
    fun target(by: Int) = change { it.copy(target = (it.target + by).coerceIn(80, 100)) }

    fun tare() { scope.launch { val b = _brew.value ?: return@launch; if (b.canTare && scale.tare()) change { if (it.step == b.step) it.tare() else it } } }
    /** One step back, at any time. A finished brew leaves the history again, and its beans go back into the bag. */
    fun back() {
        val b = _brew.value ?: return; val n = b.back(); if (n === b) return
        if (b.step == Step.Done) return undo(b.savedId!!)
        set(n)
        if (b.step == Step.Pour) { tracker = null; armed = false; scope.launch { scale.rest() } }
    }
    private fun undo(id: Long) {
        scope.launch {
            saving.lock()
            try {
                val b = _brew.value?.takeIf { it.savedId == id } ?: return@launch
                repo.delete(id, true); last.value = null; askEmpty.value = null; set(b.back()); onUndone()
            } finally { saving.unlock() }
            scale.connect(); thermo.connect()
        }
    }
    fun next() {
        val b = _brew.value ?: return
        if (b.step == Step.Pour) { if (b.track?.phase == Phase.Running) { tracker?.finish(now()); pour(b) } else if (scale.link.value != Link.On) scale.connect(); return }
        if (b.step in MEASURING && scale.link.value != Link.On) return scale.connect()
        val n = b.next(); if (n === b) return
        if (n.step == Step.Pour) { tracker = PourTracker(n.profile, n.pourDose); armed = false; armTried = 0; set(n.copy(track = tracker!!.track)); arm() } else set(n)
    }
    /** A second open bag of the same coffee, scanned while the beans are weighed. */
    fun secondBag(bag: Long) = change { it.secondBag(bag) }

    fun stop(beansUsed: Boolean) { val b = _brew.value ?: return; clear(); scope.launch { if (beansUsed) repo.use(b); scale.rest(); release() } }
    /** The start screen was left and nothing had been weighed yet. */
    fun leave() { if (_brew.value?.live != true) { clear(); release() } }
    private fun clear() { _brew.value = null; tracker = null; armed = false; file.delete() }
    private fun release() { scope.launch { delay(60_000); if (_brew.value == null) { scale.disconnect(); thermo.disconnect() } } }

    private fun end(b: Brew) {
        set(b)
        scope.launch {
            saving.lock()
            try {
                if (_brew.value?.savedId != null || _brew.value?.step != Step.Done) return@launch
                val row = repo.save(b); _brew.value?.let { set(it.copy(savedId = row.id)) }; last.value = row; tracker = null; armed = false
                val bag = repo.library.first { l -> l.brews.any { it.id == row.id } }.coffee(b.coffeeId)?.bags?.find { it.id == b.bagId }
                askEmpty.value = bag?.takeIf { it.emptied == null && it.leftTenths < ASK_EMPTY }
                onSaved(row)
            } finally { saving.unlock() }
            scale.rest(); release()
        }
    }
    /** The summary was closed. */
    fun closeSummary() { if (_brew.value?.savedId != null) { clear(); release() } }
    fun answerEmpty(yes: Boolean) { val bag = askEmpty.value ?: return; askEmpty.value = null; if (yes) scope.launch { repo.empty(bag.id) } }

    private fun change(f: (Brew) -> Brew) { _brew.value?.let { set(f(it)) } }
    /** [quiet]: only a new reading, so writing to disk once a second is enough. */
    private fun set(b: Brew, quiet: Boolean = false) {
        _brew.value = b
        val t = now(); if (quiet && t - written < 1000) return
        written = t
        if (b.live || b.step == Step.Done) runCatching { val tmp = File(file.path + ".new"); tmp.writeText(json.encodeToString(Brew.serializer(), b)); tmp.renameTo(file) }
    }

    /** After a restart a finished brew that wasn't saved yet is saved now. */
    fun resume() {
        val b = _brew.value ?: return
        if (b.step == Step.Done) { if (b.savedId == null) end(b) else clear() } else { scale.connect(); thermo.connect() }
    }
    companion object { val MEASURING = setOf(Step.Beans, Step.Purge, Step.Concentrate, Step.Distilled, Step.Ground) }
}
