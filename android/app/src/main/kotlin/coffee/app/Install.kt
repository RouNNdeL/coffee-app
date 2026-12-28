package coffee.app

import android.app.*
import android.content.*
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import coffee.app.brew.Channels
import coffee.app.data.*
import kotlinx.coroutines.*
import java.io.*

/** Hands the file to Android, which checks that it's signed with the same key as this one. */
class PhoneInstaller(private val c: Context) : Installer {
    override suspend fun install(size: Long, write: suspend (OutputStream) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val all = c.packageManager.packageInstaller; all.mySessions.forEach { s -> runCatching { all.abandonSession(s.sessionId) } }
        val id = all.createSession(SessionParams(SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(c.packageName); setSize(size); setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED) }); val done = CompletableDeferred<Int>(); waiting = done
        try { all.openSession(id).use { s -> s.openWrite("app", 0, size).use { write(it); s.fsync(it) }
            s.commit(PendingIntent.getBroadcast(c, id, Intent(c, InstallReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender) }
            done.await() == PackageInstaller.STATUS_FAILURE_ABORTED
        } catch (e: Exception) { runCatching { all.abandonSession(id) }; throw e }
    }
    companion object { @Volatile internal var waiting: CompletableDeferred<Int>? = null }
}
/** How the installing goes, and once it's done, in the new version: it can't open itself. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) { Updates.arrived(c.app.updating)?.let { arrived(c, it) }; return }
        val how = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (how == PackageInstaller.STATUS_PENDING_USER_ACTION) IntentCompat.getParcelableExtra(i, Intent.EXTRA_INTENT, Intent::class.java)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        else PhoneInstaller.waiting?.complete(how)
    }
    private fun arrived(c: Context, name: String) { runCatching { c.getSystemService(NotificationManager::class.java).notify(ID, NotificationCompat.Builder(c, Channels.UPDATE).setSmallIcon(R.drawable.ic_bean).setContentTitle("Updated to $name").setContentText("Tap to open").setAutoCancel(true)
        .setContentIntent(PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PendingIntent.FLAG_IMMUTABLE)).build()) } }
    private companion object { const val ID = 5 }
}
