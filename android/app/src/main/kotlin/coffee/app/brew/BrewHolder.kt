package coffee.app.brew

import coffee.app.ble.*
import coffee.app.data.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * The one brew that can run. It belongs to the process, not to a screen, and is written to disk,
 * so it goes on when the app is left, locked or closed by Android.
 */
class BrewHolder(
    private val repo: Repo, private val scale: Scale, private val thermo: Thermometer, private val file: File,
    private val scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis,
    private val onSaved: (BrewRow) -> Unit = {}, onWater: (Alert) -> Unit = {}, /** [Alert.Boil] rings until this. */ onQuiet: () -> Unit = {}, /** Rated or gone: nothing has to ask for it any more. */ private val onSettled: (Long) -> Unit = {},
) {
    private val _brew = MutableStateFlow<Brew?>(null)
    val brew: StateFlow<Brew?> = _brew
    /** The brew just saved: shown in the summary and in the "How was it?" strip until rated or put away. */
    private val _last = MutableStateFlow<BrewRow?>(null)
    val last: StateFlow<BrewRow?> = _last
    /** A bag with next to nothing left after the brew. */
    val askEmpty = MutableStateFlow<Bag?>(null)
    private val bell = KettleBell(now, onWater, onQuiet)
    val ringing get() = bell.ringing
    private var tracker: PourTracker? = null
    private var recorder: Recorder? = null; private val recorded = File(file.path + ".record"); private var keptAt = 0L
    private var arming = false
    /** The scale was told to wait for the first pour. Stays true over a lost connection, because the scale goes on by itself. */
    private var armed = false
    private var armTried = 0L
    private var written = 0L
    private val saving = Mutex()

    init {
        runCatching { json.decodeFromString<Brew>(file.readText()) }.getOrNull()?.let { b ->
            _brew.value = b
            val old = runCatching { json.decodeFromString<Record>(recorded.readText()) }.getOrNull(); recorder = Recorder(old?.start ?: now(), old); mark("restart, ${b.step}")
            armed = b.step == Step.Pour
            if (armed) tracker = PourTracker(b.course, b.pourDose, b.track ?: Track()).also { it.lost(now()) }
        }
        scope.launch { scale.events.collect { (at, e) -> event(at, e) } }
        // begun, and then forgotten before anything was weighed
        scope.launch { _brew.map { it?.busy == true && !it.live }.distinctUntilChanged().collectLatest { if (it) { delay(FORGOTTEN); leave() } } }
        scope.launch { thermo.readings.collect(::temperature) }
        scope.launch { scale.link.collect { l -> if (l != Link.On) lost() } }
        scope.launch { scale.link.collect { link("scale", it, scale.reason) } }; scope.launch { thermo.link.collect { link("thermometer", it, thermo.reason) } }
        scope.launch { scale.events.collect { (at, e) -> if (e is DotEvent.Weight) recording?.weight(at, e.tenths, _brew.value?.step == Step.Pour) } }
        scope.launch { thermo.readings.collect { t -> if (t != null) recording?.temperature(now(), t) } }
        scope.launch { _brew.map { it?.step == Step.Pour }.distinctUntilChanged().collectLatest { if (it) while (true) { delay(250); tick() } } }
    }

    // the record

    private val recording get() = recorder.takeIf { _brew.value.let { it != null && it.step != Step.Done } }
    private fun mark(what: String, at: Long = now()) { recording?.mark(at, what) }
    /** A restart shouldn't lose it. */
    private fun keep() { val r = recorder ?: return; if (_brew.value?.live != true) return; keptAt = now(); runCatching { recorded.writeText(json.encodeToString(Record.serializer(), r.record())) } }
    private fun link(what: String, l: Link, reason: Int?) { mark("$what " + when (l) { Link.On -> "on"; Link.Off -> "off"; Link.Connecting -> "looking" + reason?.let { ", $it" }.orEmpty() }); keep() }

    // from the devices

    private fun event(at: Long, e: DotEvent) {
        val b = _brew.value ?: return
        if (scale.link.value != Link.On) return // a last reading can arrive just after the connection broke
        when (e) {
            is DotEvent.Weight -> if (!scale.busy) {
                if (b.step != Step.Pour) { if (b.step.weighs) set(b.scale(e.tenths, e.flowTenths), quiet = true) }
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
        val n = if (t == null) (if (b.probe) b.thermometer(null, now()) else return) else b.thermometer(t, now())
        set(n, quiet = true)
        bell.read(b.kettle, n.kettle, n.target, n.step in listOf(Step.Heat, Step.Ground))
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
                val ok = scale.arm(b.pourDose); mark(if (ok) "ready for water" else "not ready for water")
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
        _last.value = null; askEmpty.value = null
        val n = Brew(coffeeId, c.coffee.name, bag.id, s.brewer, s.grinder, s.profile, s.grind, s.strength, s.target, l.settings.extraG, best(l, coffeeId, s.brewer, s.grinder), l.settings.lastMix)
        recorder = Recorder(now()); set(thermo.temp.value?.let { n.thermometer(it, now()) } ?: n); link("scale", scale.link.value, null); link("thermometer", thermo.link.value, null); hold()
        return true
    }
    private fun best(l: Library, coffee: Long, b: Brewer, g: Grinder) = bestGrinds(l.past().filter { it.coffeeId == coffee && it.brewer == b && it.grinder == g })

    fun gear(brewer: Brewer? = null, grinder: Grinder? = null) = change { b ->
        val l = repo.library.value; val s = l.start(b.coffeeId, brewer ?: b.brewer, grinder ?: b.grinder) ?: return@change b
        b.copy(brewer = s.brewer, grinder = s.grinder, grind = s.grind, best = best(l, b.coffeeId, s.brewer, s.grinder), profile = if (brewer != null) s.profile else b.profile)
    }
    /** Also while the water runs: what was poured stays, and the targets are the new ones. */
    fun profile(p: Profile) {
        val b = _brew.value ?: return; val t = tracker
        if (b.step != Step.Pour || t == null) return change { it.copy(profile = p) }
        if (p == b.profile) return
        t.follow(p); mark("profile ${p.name}"); set(b.copy(profile = p, plan = t.plan.takeIf { it != p }, track = t.track))
    }
    fun grind(n: Int) = change { it.copy(grind = n.coerceIn(it.grinder.scale.range)) }
    fun strength(by: Int) = change { it.copy(strength = (it.strength + by).coerceIn(Water.strengths)) }
    fun target(by: Int) = change { it.copy(target = (it.target + by).coerceIn(Water.targets)) }

    fun dismiss() = bell.dismiss()
    fun tare() { scope.launch { val b = _brew.value ?: return@launch; if (b.canTare && scale.tare().also { mark(if (it) "tare" else "tare failed") }) change { if (it.step == b.step) it.tare() else it } } }
    /** One step back, at any time. A finished brew leaves the history again, and its beans go back into the bag. */
    fun back() {
        val b = _brew.value ?: return; val n = b.back(); if (n === b) return
        if (b.step == Step.Done) return undo(b.savedId!!)
        dismiss(); set(n)
        if (b.step == Step.Pour) { tracker = null; armed = false; scope.launch { scale.rest() } }
    }
    private fun undo(id: Long) {
        scope.launch {
            saving.withLock {
                val b = _brew.value?.takeIf { it.savedId == id } ?: return@launch
                repo.delete(id, true); _last.value = null; askEmpty.value = null; set(b.back()); onSettled(id)
            }
            hold()
        }
    }
    fun next() {
        val b = _brew.value ?: return
        if (b.step == Step.Pour) { if (b.track?.phase == Phase.Running) { tracker?.finish(now()); pour(b) } else if (scale.link.value != Link.On) scale.connect(); return }
        if (b.step.weighs && scale.link.value != Link.On) return scale.connect()
        val n = b.next(); if (n === b) return
        dismiss()
        if (n.step == Step.Pour) { tracker = PourTracker(n.profile, n.pourDose); armed = false; armTried = 0; set(n.copy(track = tracker!!.track)); arm() } else set(n)
    }
    /** A second open bag of the same coffee, scanned while the beans are weighed. */
    fun secondBag(bag: Long) = change { it.secondBag(bag) }

    fun stop(beansUsed: Boolean) { val b = _brew.value ?: return; clear(); scope.launch { if (beansUsed) repo.use(b); scale.rest(); release() } }
    /** The start screen was left before anything was weighed, or the summary. A brew that runs goes on. */
    fun leave() { val b = _brew.value ?: return; if (b.live) return
        // finished a moment ago: it's saved first
        if (b.step == Step.Done && b.savedId == null) scope.launch { saving.withLock { if (_brew.value?.step == Step.Done) clear() } } else { clear(); release() }
    }
    private fun clear() { dismiss(); _brew.value = null; tracker = null; recorder = null; armed = false; file.delete(); recorded.delete() }
    private fun hold() { scale.need.hold(this); thermo.need.hold(this) }
    /** Not if the next brew has begun by now. */
    private fun release() { if (_brew.value.let { it == null || it.step == Step.Done }) { scale.need.letGo(this); thermo.need.letGo(this) } }

    private fun end(b: Brew) {
        set(b)
        scope.launch {
            saving.withLock {
                if (_brew.value?.savedId != null || _brew.value?.step != Step.Done) return@launch
                val row = repo.save(b, recorder?.record()); _brew.value?.let { set(it.copy(savedId = row.id)) }; _last.value = row; tracker = null; armed = false
                askEmpty.value = repo.bag(b.bagId)?.takeIf { it.emptied == null && it.maybeEmpty }
                onSaved(row)
            }
            scale.rest(); release()
        }
    }
    /** Rated on its page, in the strip or from the reminder. [away]: the strip needn't show it any more. */
    suspend fun rate(id: Long, r: Rating, away: Boolean = false) { _last.update { if (it?.id != id) it else if (away) null else it.copy(rating = r) }; repo.rate(id, r); onSettled(id) }
    fun putAway() { _last.value = null }
    /** They're deleted, or not among the own ones any more. */
    fun forget(gone: List<BrewRow>) { if (gone.any { it.id == last.value?.id }) putAway(); gone.filter { it.rating == null }.forEach { onSettled(it.id) } }
    /** Two coffees are one now, and the last brew was maybe of the one that's gone. */
    suspend fun merge(stays: Long, goes: Long) { repo.merge(stays, goes); _last.update { if (it?.coffeeId == goes) it.copy(coffeeId = stays) else it } }

    fun answerEmpty(yes: Boolean) { val bag = askEmpty.value ?: return; askEmpty.value = null; if (yes) scope.launch { repo.empty(bag.id) } }

    private fun change(f: (Brew) -> Brew) { val b = _brew.value ?: return; val n = f(b); if (n != b) set(n) }
    /** [quiet]: only a new reading, so writing to disk once a second is enough. */
    private fun set(b: Brew, quiet: Boolean = false) {
        val was = _brew.value; _brew.value = b
        if (b.step != was?.step) recorder?.mark(now(), b.step.name)
        if (b.track?.phase == Phase.Running && was?.track?.phase != Phase.Running) mark("first water", b.track!!.t0)
        val t = now(); if (!quiet || t - keptAt >= 10_000) keep()
        if (quiet && t - written < 1000) return
        written = t
        if (b.live || b.step == Step.Done) runCatching { val tmp = File(file.path + ".new"); tmp.writeText(json.encodeToString(Brew.serializer(), b)); tmp.renameTo(file) }
    }

    /** After a restart a finished brew that wasn't saved yet is saved now. */
    fun resume() {
        val b = _brew.value ?: return
        if (b.step == Step.Done) { if (b.savedId == null) end(b) else clear() } else hold()
    }
    private companion object { const val FORGOTTEN = 60 * 60_000L }
}
