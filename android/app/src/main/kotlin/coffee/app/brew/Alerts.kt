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

/** Keeps the app alive while a brew runs, with one quiet line in the notifications. */
@OptIn(FlowPreview::class)
class BrewService : Service() {
    private val scope = MainScope()
    override fun onBind(i: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        val holder = app.holder
        ServiceCompat.startForeground(this, ID, line(holder.brew.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        scope.launch {
            holder.brew.map { b -> b?.takeIf { it.live }?.let { it.coffee to it.label(System.currentTimeMillis()) } }.distinctUntilChanged().sample(1000).collect {
                if (holder.brew.value?.live != true) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } else getSystemService(NotificationManager::class.java).notify(ID, line(holder.brew.value))
            }
        }
    }
    override fun onStartCommand(i: Intent?, flags: Int, id: Int) = START_STICKY
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    private fun line(b: Brew?) = NotificationCompat.Builder(this, Channels.BREW).setSmallIcon(R.drawable.ic_bean).setOngoing(true).setOnlyAlertOnce(true)
        .setContentTitle(b?.label(System.currentTimeMillis()) ?: getString(R.string.app_name)).setContentText(b?.coffee)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).setAction(MainActivity.BREW), PendingIntent.FLAG_IMMUTABLE)).build()
    companion object { const val ID = 1 }
}

/** "Pour, 1:12", "Heat and grind, 96 °C": for the strip and the notification. */
fun Brew.label(at: Long): String = step.title + when (step) {
    Step.Heat -> kettle.now?.takeIf { probe }?.let { ", $it °C" }
    Step.Pour -> track?.takeIf { it.phase == Phase.Running }?.let { ", " + clock((at - it.t0) / 1000.0) }
    else -> null
}.orEmpty()

object Channels {
    const val BREW = "brew"; const val RATE = "rate"; const val TEA = "tea"; const val TEA_UP = "tea up"; const val UPDATE = "update"
    fun create(c: Context) = c.getSystemService(NotificationManager::class.java).run { deleteNotificationChannel("ready"); createNotificationChannels(listOf(
        NotificationChannel(BREW, "Running brew", NotificationManager.IMPORTANCE_LOW), NotificationChannel(RATE, "How was it?", NotificationManager.IMPORTANCE_DEFAULT), NotificationChannel(UPDATE, "Updates", NotificationManager.IMPORTANCE_DEFAULT),
        // the bell beeps by itself
        NotificationChannel(TEA, "Tea timer", NotificationManager.IMPORTANCE_LOW), NotificationChannel(TEA_UP, "Tea is ready", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })) }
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
