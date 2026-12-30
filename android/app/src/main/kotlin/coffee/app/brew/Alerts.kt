package coffee.app.brew

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.edit
import coffee.app.*
import coffee.app.R
import coffee.app.data.BrewRow
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Keeps the app alive while a brew runs, and after it while the thermometer may be in the coffee, with one quiet line in the notifications: the water's temperature while that's what it waits for. */
@OptIn(FlowPreview::class)
class BrewService : Service() {
    private val scope = MainScope()
    override fun onBind(i: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        val holder = app.holder; val cools = app.cooling.cooling
        fun line() = cools.value?.takeIf { holder.brew.value?.busy != true }?.let { coolingNote(this, it, app.drinkAt) } ?: brewNote(this, holder.brew.value, holder.ringing.value)
        fun needed() = holder.brew.value?.busy == true || cools.value != null
        ServiceCompat.startForeground(this, ID, line(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        scope.launch {
            combine(holder.brew, holder.ringing, cools) { b, boils, c -> b?.takeIf { it.busy }?.let { listOf(it.coffee, it.label(System.currentTimeMillis()), it.notice(boils), boils) } ?: c?.let { listOf(it.hot, it.now) } }.distinctUntilChanged().sample(1000).collect {
                // the brew is over a moment before the thermometer is waited for
                if (!needed()) delay(1000)
                if (!needed()) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } else getSystemService(NotificationManager::class.java).notify(ID, line())
            }
        }
    }
    override fun onStartCommand(i: Intent?, flags: Int, id: Int) = START_STICKY
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    companion object { const val ID = 1 }
}

/** Waiting for the water it's the temperature, otherwise the step. */
fun brewNote(c: Context, b: Brew?, boils: Boolean): Notification {
    val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).setAction(MainActivity.BREW), PendingIntent.FLAG_IMMUTABLE)
    b?.notice(boils)?.let { return liveNote(c, Channels.BREW, R.drawable.ic_bean, it, open, NotificationCompat.CATEGORY_PROGRESS, taps = if (boils) listOf(DISMISS) else emptyList()) }
    return NotificationCompat.Builder(c, Channels.BREW).setSmallIcon(R.drawable.ic_bean).setOngoing(true).setOnlyAlertOnce(true).setContentTitle(b?.label(System.currentTimeMillis()) ?: c.getString(R.string.app_name)).setContentText(b?.coffee).setContentIntent(open).build()
}

/** In the coffee it's the temperature. Before that only that the thermometer is still on, and that doesn't go to the top of the screen. */
fun coolingNote(c: Context, x: Cooling, target: Int): Notification {
    val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).setAction(MainActivity.BREW), PendingIntent.FLAG_IMMUTABLE); val end = "Finish" to TeaReceiver.COOLED
    x.notice(target)?.let { return liveNote(c, Channels.BREW, R.drawable.ic_bean, it, open, NotificationCompat.CATEGORY_PROGRESS, taps = listOf(end)) }
    return NotificationCompat.Builder(c, Channels.BREW).setSmallIcon(R.drawable.ic_bean).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setContentTitle("Thermometer").setContentText(x.now?.let { "$it °C" } ?: "Not connected").setContentIntent(open).addAction(tapped(c, end)).build()
}
/** Stays for a while after the beeps, in case nobody heard them. */
fun cooledNote(c: Context, target: Int): Notification = NotificationCompat.Builder(c, Channels.COOLED).setSmallIcon(R.drawable.ic_bean).setAutoCancel(true).setTimeoutAfter(10 * 60_000L).setCategory(NotificationCompat.CATEGORY_ALARM)
    .setContentTitle("Coffee is ready").setContentText("$target °C").setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).setAction(MainActivity.BREW), PendingIntent.FLAG_IMMUTABLE)).build()
const val COOLED_NOTE = 5

/** "Pour, 1:12", "Heat and grind, 96 °C": for the strip and the notification. */
fun Brew.label(at: Long): String = step.title + when (step) {
    Step.Heat -> kettle.now?.takeIf { probe }?.let { ", $it °C" }
    Step.Pour -> track?.takeIf { it.phase == Phase.Running }?.let { ", " + clock((at - it.t0) / 1000.0) }
    else -> null
}.orEmpty()

object Channels {
    const val BREW = "brew"; const val RATE = "rate"; const val TEA = "tea"; const val TEA_UP = "tea up"; const val UPDATE = "update"; const val COOLED = "cooled"
    fun create(c: Context) = c.getSystemService(NotificationManager::class.java).run { deleteNotificationChannel("ready"); createNotificationChannels(listOf(
        NotificationChannel(BREW, "Running brew", NotificationManager.IMPORTANCE_LOW), NotificationChannel(RATE, "How was it?", NotificationManager.IMPORTANCE_DEFAULT), NotificationChannel(UPDATE, "Updates", NotificationManager.IMPORTANCE_DEFAULT),
        // the bell beeps by itself
        NotificationChannel(TEA, "Tea", NotificationManager.IMPORTANCE_LOW), NotificationChannel(TEA_UP, "Tea is ready", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) }, NotificationChannel(COOLED, "Coffee has cooled down", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })) }
}

/** "How was it?" some minutes after a brew, with the three ratings as buttons. Only the newest brew has one coming. */
class Reminder(private val c: Context) {
    private val kept = c.getSharedPreferences("reminder", 0); private val notes get() = c.getSystemService(NotificationManager::class.java)
    private fun intent(brew: Long, coffee: String) = PendingIntent.getBroadcast(c, 0, Intent(c, ReminderReceiver::class.java).setAction(SHOW).putExtra(ID, brew).putExtra(COFFEE, coffee), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun plan(b: BrewRow, coffee: String, minutes: Int?) { if (minutes == null) return; kept.edit { putLong(ID, b.id) }; c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, b.at + minutes * 60_000L, intent(b.id, coffee)) }
    /** This brew is rated or gone. Another one's reminder stays. */
    fun cancel(brew: Long) {
        if (kept.getLong(ID, 0) == brew) c.getSystemService(AlarmManager::class.java).cancel(intent(0, ""))
        if (notes.activeNotifications.any { it.id == NOTE && it.notification.extras.getLong(ID) == brew }) notes.cancel(NOTE)
    }
    fun show(brew: Long, coffee: String) {
        val b = NotificationCompat.Builder(c, Channels.RATE).setSmallIcon(R.drawable.ic_bean).setContentTitle("How was it?").setContentText(coffee).setAutoCancel(true).addExtras(Bundle().apply { putLong(ID, brew) })
            .setContentIntent(PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java).setAction(MainActivity.RATE).putExtra(ID, brew), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        Rating.entries.forEach { r -> b.addAction(0, r.name, PendingIntent.getBroadcast(c, 10 + r.ordinal, Intent(c, ReminderReceiver::class.java).setAction(RATE).putExtra(ID, brew).putExtra(RATING, r.name), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) }
        runCatching { notes.notify(NOTE, b.build()) }
    }
    companion object { const val SHOW = "coffee.SHOW"; const val RATE = "coffee.RATE"; const val ID = "brew"; const val COFFEE = "coffee"; const val RATING = "rating"; const val NOTE = 2 }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getLongExtra(Reminder.ID, 0); val app = c.app
        if (i.action == Reminder.SHOW) { app.reminder.show(id, i.getStringExtra(Reminder.COFFEE).orEmpty()); return }
        if (i.action != Reminder.RATE) return
        val r = Rating.entries.find { it.name == i.getStringExtra(Reminder.RATING) } ?: return
        val wait = goAsync()
        app.scope.launch { try { app.holder.rate(id, r, away = true) } finally { wait.finish() } }
    }
}
