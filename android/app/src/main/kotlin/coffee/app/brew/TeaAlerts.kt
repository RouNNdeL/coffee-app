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

/** The running clock in the notifications. The system counts it down by itself, and may show it in the status bar and the Now Bar. */
fun teaNote(c: Context, t: Tea): Notification {
    fun tap(what: String) = PendingIntent.getBroadcast(c, 0, Intent(c, TeaReceiver::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE)
    val b = NotificationCompat.Builder(c, if (t.due) Channels.TEA_UP else Channels.TEA).setSmallIcon(R.drawable.ic_leaf).setOngoing(true).setOnlyAlertOnce(!t.due).setRequestPromotedOngoing(true)
        .setContentTitle(if (t.due) "Tea is ready" else "Tea").setCategory(if (t.due) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STOPWATCH).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setContentIntent(PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java).setAction(MainActivity.TEA), PendingIntent.FLAG_IMMUTABLE)).addAction(0, "Finish", tap(TeaReceiver.FINISH))
    if (t.due) b.setShortCriticalText("Ready").setShowWhen(false) else b.setShowWhen(true).setWhen(t.end ?: 0).setUsesChronometer(true).setChronometerCountDown(true)
    return b.build()
}

/** Keeps the app alive while tea steeps, so it can beep. */
class TeaService : Service() {
    private val scope = MainScope()
    override fun onBind(i: Intent?) = null
    override fun onCreate() {
        super.onCreate(); val tea = app.tea.tea
        ServiceCompat.startForeground(this, ID, teaNote(this, tea.value ?: Tea()), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        scope.launch { tea.map { t -> t?.takeIf { it.start != null } }.distinctUntilChanged { a, b -> a?.end == b?.end && a?.due == b?.due }.collect { t ->
            if (t == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } else getSystemService(NotificationManager::class.java).notify(ID, teaNote(this@TeaService, t))
        } }
    }
    override fun onStartCommand(i: Intent?, flags: Int, id: Int) = START_STICKY
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    companion object { const val ID = 3 }
}

class TeaReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { when (i.action) { UP -> { c.app.tea.up(); c.app.keepTea() }; FINISH -> c.app.tea.finish() } }
    companion object {
        const val UP = "coffee.TEA_UP"; const val FINISH = "coffee.TEA_FINISH"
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
