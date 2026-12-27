package coffee.app

import androidx.core.content.edit
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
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

    override fun onCreate() {
        super.onCreate()
        Channels.create(this)
        val kept = getSharedPreferences("server", MODE_PRIVATE)
        // starting empty it no longer knows the server's copy, so that one isn't replaced without asking
        val db = Repo.open(this) { kept.edit(commit = true) { remove("rev") } }; repo = Repo(db, scope); reminder = Reminder(this)
        val charges = Charges(getSharedPreferences("devices", MODE_PRIVATE))
        scale = Scale(BleWire(this, scope, "TIMEMORE", Dot.SERVICE, listOf(Dot.NOTIFY), true, { repo.library.value.settings.scale }) { a -> repo.settings { it.copy(scale = a) } }, scope, charge = charges.last("scale"))
        thermometer = Thermometer(BleWire(this, scope, Thermo.NAME, Thermo.SERVICE, listOf(Thermo.EVENTS, Thermo.TEMPS), false, { repo.library.value.settings.thermometer }) { a -> repo.settings { it.copy(thermometer = a) } }, scope, charge = charges.last("thermometer"))
        scope.launch { scale.battery.filterNotNull().collect { charges.keep("scale", it) } }; scope.launch { thermometer.battery.filterNotNull().collect { charges.keep("thermometer", it) } }
        splitter = Splitter(repo, scale, scope)
        val bell = Bell(this)
        holder = BrewHolder(repo, scale, thermometer, File(filesDir, "brew.json"), scope,
            onSaved = { row -> reminder.plan(row, repo.library.value.coffee(row.coffeeId)?.coffee?.name.orEmpty(), repo.library.value.settings.reminderMin) },
            onWater = { if (it == Alert.Ready) getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 180, 120, 180), -1)) else bell.once(it == Alert.Boil) }, onUndone = { reminder.cancel(it) })
        tea = TeaHolder(scale, thermometer, getSharedPreferences("tea", MODE_PRIVATE), File(filesDir, "tea.json"), scope, alarm = { TeaReceiver.plan(this, it) }, bell = bell::ring)
        server = Server(db, repo, kept, scope, filesDir, { holder.brew.value != null || splitter.state.value != null })
        scope.launch { repo.prepare(); repo.library.first { it.loaded }; holder.resume() }
        scope.launch { holder.brew.map { it?.live == true }.distinctUntilChanged().filter { it }.collect { keepAlive() } }
        scope.launch { tea.tea.map { it?.start != null }.distinctUntilChanged().filter { it }.collect { keepTea() } }
    }
    /** Android only allows this from an open screen and with the Bluetooth permission, so the activity asks again when it opens. */
    fun keepAlive() {
        if (holder.brew.value?.live == true) serve(BrewService::class.java)
    }
    fun keepTea() { if (tea.tea.value?.start != null) serve(TeaService::class.java) }
    private fun serve(s: Class<*>) { if (BleWire.allowed(this)) try { startForegroundService(Intent(this, s)) } catch (_: IllegalStateException) { } }
}
val Context.app get() = applicationContext as CoffeeApp
