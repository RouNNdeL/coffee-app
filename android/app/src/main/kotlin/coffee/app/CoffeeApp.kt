package coffee.app

import android.app.Application
import android.content.Context
import android.content.Intent
import coffee.app.ble.*
import coffee.app.brew.*
import coffee.app.data.*
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

class CoffeeApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var repo: Repo; private set
    lateinit var scale: Scale; private set
    lateinit var thermometer: Thermometer; private set
    lateinit var holder: BrewHolder; private set
    lateinit var reminder: Reminder; private set
    lateinit var splitter: Splitter; private set
    lateinit var server: Server; private set
    lateinit var tea: TeaHolder; private set
    lateinit var looks: Looks; private set
    lateinit var updates: Updates; private set
    lateinit var cooling: CoolingHolder; private set
    val drinkAt get() = repo.library.value.settings.drink
    val updating by lazy { getSharedPreferences("update", MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()
        Channels.create(this); looks = Looks(getSharedPreferences("look", MODE_PRIVATE))
        val kept = getSharedPreferences("server", MODE_PRIVATE)
        val db = Repo.open(this)
        // once after an update, and before anything else looks at the database
        val luggage = Luggage(filesDir, db, BuildConfig.VERSION_CODE); if (luggage.here) runBlocking { luggage.unpack() }
        repo = Repo(db, scope); reminder = Reminder(this)
        val charges = Charges(getSharedPreferences("devices", MODE_PRIVATE))
        scale = Scale(BleWire(this, scope, "TIMEMORE", Dot.SERVICE, listOf(Dot.NOTIFY), true, { repo.library.value.settings.scale }) { a -> repo.settings { it.copy(scale = a) } }, scope, charge = charges.last("scale"))
        thermometer = Thermometer(BleWire(this, scope, Thermo.NAME, Thermo.SERVICE, listOf(Thermo.EVENTS, Thermo.TEMPS), false, { repo.library.value.settings.thermometer }) { a -> repo.settings { it.copy(thermometer = a) } }, scope, charge = charges.last("thermometer"))
        scope.launch { scale.battery.filterNotNull().collect { charges.keep("scale", it) } }; scope.launch { thermometer.battery.filterNotNull().collect { charges.keep("thermometer", it) } }
        splitter = Splitter(repo, scale, scope)
        val bell = Bell(this)
        holder = BrewHolder(repo, scale, thermometer, File(filesDir, "brew.json"), scope,
            onSaved = { row -> reminder.plan(row, repo.library.value.coffee(row.coffeeId)?.coffee?.name.orEmpty(), repo.library.value.settings.reminderMin) },
            onWater = bell::water, onQuiet = bell::stop, onSettled = { reminder.cancel(it) })
        tea = TeaHolder(scale, thermometer, getSharedPreferences("tea", MODE_PRIVATE), File(filesDir, "tea.json"), scope, alarm = { TeaReceiver.plan(this, it) }, bell = bell::ring, onWater = bell::water, onQuiet = bell::stop)
        val notes = getSystemService(android.app.NotificationManager::class.java)
        cooling = CoolingHolder(thermometer, holder.brew, tea.tea.map { it?.waiting == true }, { drinkAt }, scope) { bell.water(coffee.core.Alert.Ready); runCatching { notes.notify(COOLED_NOTE, cooledNote(this, it)) } }
        server = Server(db, repo, kept, scope, filesDir, { holder.brew.value != null || splitter.state.value != null })
        updates = Updates(server, BuildConfig.VERSION_CODE, updating, scope, PhoneInstaller(this), luggage::pack) { java.time.LocalDate.now().toEpochDay() }
        scope.launch { repo.prepare(); repo.library.first { it.loaded }; holder.resume() }
        scope.launch { combine(holder.brew, cooling.cooling) { b, c -> b?.busy == true || c != null }.distinctUntilChanged().filter { it }.collect { keepAlive() } }
        scope.launch { tea.tea.map { it?.live == true }.distinctUntilChanged().filter { it }.collect { keepTea() } }
    }
    /** Android only allows this from an open screen and with the Bluetooth permission, so the activity asks again when it opens. */
    fun keepAlive() {
        if (holder.brew.value?.busy == true || cooling.cooling.value != null) serve(BrewService::class.java)
    }
    fun keepTea() { if (tea.tea.value?.live == true) serve(TeaService::class.java) }
    private fun serve(s: Class<*>) { if (BleWire.allowed(this)) try { startForegroundService(Intent(this, s)) } catch (_: IllegalStateException) { } }
}
val Context.app get() = applicationContext as CoffeeApp
