package coffee.app.brew

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.*
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import coffee.app.*
import coffee.app.R
import coffee.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*

/**
 * Asks Samsung's One UI to treat a live notification like any other Android phone does. Not documented by Samsung, so an update may end it; then the notification is still there, only not in the Now Bar.
 *
 * One UI had the Now Bar before Android had live notifications (Android 16). It has a list of its own of apps that may use it, and ignores `setRequestPromotedOngoing` from all others.
 * With this extra it skips the list, as long as the notification meets Android's own conditions. Other phones don't know the key.
 * Never add `android.ongoingActivityNoti.style` as well: that one is for the apps on the list, and undoes this.
 *
 * Without it: Developer options, "Live notifications for all apps", on every phone.
 *
 * Sources:
 * - found in One UI 8.5's SystemUI, and tried on One UI 8.5 and 9 (8.0 doesn't show any): https://github.com/tigerduck-app/tigerduck-app-android/pull/126
 * - another app that does the same: https://github.com/UsefGamal/tafra/pull/364
 * - the list and the developer option: https://github.com/static-var/vlr-gg/issues/418, https://github.com/home-assistant/android/issues/6559
 * - Android's conditions: https://developer.android.com/develop/ui/views/notifications/live-update
 */
const val SAMSUNG_LIVE = "android.ongoingActivityNoti.automation"

/** Something that goes on: one number and a few words. Android may show it in the status bar, and Samsung in the Now Bar. [taps]: what a button says, and what [TeaReceiver] does then. */
fun liveNote(c: Context, channel: String, icon: Int, n: Notice, open: PendingIntent, category: String, loud: Boolean = false, taps: List<Pair<String, String>> = emptyList()): Notification =
    NotificationCompat.Builder(c, channel).setSmallIcon(icon).setOngoing(true).setOnlyAlertOnce(!loud).setRequestPromotedOngoing(true).setShowWhen(false).setCategory(category).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .addExtras(Bundle().apply { putBoolean(SAMSUNG_LIVE, true) }).setContentTitle(n.title).setContentText(n.text.ifEmpty { null }).setShortCriticalText(n.short).setContentIntent(open)
        .apply { taps.forEach { (name, what) -> addAction(0, name, PendingIntent.getBroadcast(c, 0, Intent(c, TeaReceiver::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE)) } }.build()
/** While the water boils. */
val DISMISS = "Dismiss" to TeaReceiver.DISMISS

fun teaNote(c: Context, t: Tea, at: Long, boils: Boolean = false) = liveNote(c, if (t.due) Channels.TEA_UP else Channels.TEA, R.drawable.ic_leaf, t.notice(at, boils),
    PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java).setAction(MainActivity.TEA), PendingIntent.FLAG_IMMUTABLE),
    if (t.due) NotificationCompat.CATEGORY_ALARM else if (t.start != null) NotificationCompat.CATEGORY_STOPWATCH else NotificationCompat.CATEGORY_PROGRESS, t.due,
    if (t.start != null) listOf("Finish" to TeaReceiver.FINISH) else if (boils) listOf(DISMISS) else emptyList())

/** Keeps the app alive while tea waits for its water, so both devices stay connected, and while it steeps, so it can beep. */
@OptIn(ExperimentalCoroutinesApi::class)
class TeaService : Service() {
    private val scope = MainScope()
    /** The time left is written here, second by second, so the phone has to stay awake for it. */
    private val awake by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "coffee:tea").apply { setReferenceCounted(false) } }
    override fun onBind(i: Intent?) = null
    override fun onCreate() {
        super.onCreate(); val holder = app.tea; val now = System::currentTimeMillis; val notes = getSystemService(NotificationManager::class.java)
        ServiceCompat.startForeground(this, ID, teaNote(this, holder.tea.value ?: Tea(), now(), holder.ringing.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        scope.launch { holder.tea.map { t -> t?.takeIf { it.start != null && !it.due }?.end }.distinctUntilChanged().collect { end -> if (end != null) awake.acquire(max(0, end - now()) + 10_000) else rest() } }
        // the scale says something ten times a second, the notification only what's new
        scope.launch { combine(holder.tea, holder.ringing, ::Pair).transformLatest { (t, boils) ->
            if (t?.live != true) { emit(null); return@transformLatest }
            while (true) { emit(Triple(t, boils, t.notice(now(), boils))); if (t.start == null || t.due) break; delay((t.left(now()).mod(1.0) * 1000).toLong() + 20) }
        }.distinctUntilChanged { a, b -> a?.third == b?.third && a?.second == b?.second && (a == null) == (b == null) }.collect { x ->
            if (x == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } else notes.notify(ID, teaNote(this@TeaService, x.first, now(), x.second))
        } }
    }
    private fun rest() { if (awake.isHeld) awake.release() }
    override fun onStartCommand(i: Intent?, flags: Int, id: Int) = START_STICKY
    override fun onDestroy() { scope.cancel(); rest(); super.onDestroy() }
    companion object { const val ID = 3 }
}

class TeaReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { when (i.action) { UP -> { c.app.tea.up(); c.app.keepTea() }; FINISH -> c.app.tea.finish(); DISMISS -> { c.app.tea.dismiss(); c.app.holder.dismiss() } } }
    companion object {
        const val UP = "coffee.TEA_UP"; const val FINISH = "coffee.TEA_FINISH"; /** Of tea or of a brew. */ const val DISMISS = "coffee.DISMISS"
        /** Wakes the phone at [at], or doesn't any more. */
        fun plan(c: Context, at: Long?) {
            val go = PendingIntent.getBroadcast(c, 0, Intent(c, TeaReceiver::class.java).setAction(UP), PendingIntent.FLAG_IMMUTABLE); val alarms = c.getSystemService(AlarmManager::class.java)
            if (at == null) alarms.cancel(go) else if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, go) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, go)
        }
    }
}

/** Two short beeps, over and over, as loud as an alarm: also when the phone is on silent. */
class Bell(private val c: Context) {
    private var sound: AudioTrack? = null
    fun ring(on: Boolean) { stop(); if (on) shaking(beeps(), true, 0, 130, 90, 130, 750) }
    /** Long beeps, until [stop]. */
    fun boil() { stop(); shaking(beep(), true, 0, 600, 400) }
    fun water(a: Alert) = when (a) { Alert.Boil -> boil(); Alert.Near -> once(2); Alert.Ready -> once(3) }
    /** Once: [n] short beeps. */
    fun once(n: Int) { stop(); shaking(beeps(n, .1), false, *LongArray(2 * n) { if (it == 0) 0 else if (it % 2 == 1) 130 else 90 }) }
    fun stop() { sound?.runCatching { stop(); release() }; sound = null; c.getSystemService(Vibrator::class.java)?.cancel() }
    private fun shaking(pcm: ShortArray, again: Boolean, vararg shake: Long) { c.getSystemService(Vibrator::class.java)?.alarm(VibrationEffect.createWaveform(shake, if (again) 0 else -1)); play(pcm, again) }
    private fun play(pcm: ShortArray, again: Boolean) {
        sound = runCatching {
            AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build().apply { write(pcm, 0, pcm.size); if (again) setLoopPoints(0, pcm.size, -1); play() }
        }.getOrNull()
    }
    companion object {
        private const val RATE = 44100
        private fun tone(s: Double, x: Double, length: Double) = if (x < 0 || x > length) 0.toShort() else (sin(2 * PI * 1760 * s) * min(1.0, min(x, length - x) / .005) * 22000).toInt().toShort()
        /** A long one and a pause, a second together. */
        fun beep() = ShortArray(RATE) { i -> val s = i.toDouble() / RATE; tone(s, s, .6) }
        /** Beep, beep, and [quiet] seconds after them. The ends are soft, or they would click. */
        fun beeps(n: Int = 2, quiet: Double = .75) = ShortArray((RATE * (n * .22 - .09 + quiet)).roundToInt()) { i -> val s = i.toDouble() / RATE; tone(s, s - .22 * min(n - 1, (s / .22).toInt()), .13) }
    }
}
/** Like an alarm: also when touch feedback is off. */
private fun Vibrator.alarm(e: VibrationEffect) = if (Build.VERSION.SDK_INT >= 33) vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)) else @Suppress("DEPRECATION") vibrate(e, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
