package coffee.app

import android.app.Activity
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.nfc.*
import android.os.Bundle
import android.provider.Settings
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.lifecycle.*
import coffee.app.brew.*
import coffee.app.ble.BleWire
import coffee.app.nfc.*
import coffee.core.link
import coffee.app.ui.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    internal val tags = TagDesk(); private var nav: Nav? = null; private val waiting = mutableListOf<Page>()
    private val adapter by lazy { NfcAdapter.getDefaultAdapter(this) }
    private val bluetooth = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { turnOnBluetooth() }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        dress(Look.of(app.looks.name.value)); lifecycleScope.launch { app.looks.name.drop(1).map(Look::of).collect { dress(it); splashScreen.setSplashScreenTheme(it.start) } }
        val k = Kitchen(app.repo, app.holder, app.scale, app.thermometer, app.splitter, app.tea, app.server, app.scope, tags = tags, looks = app.looks, updates = app.updates, ready = ::ready, nfc = { adapter?.isEnabled }, turnOnNfc = { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }, camera = { camera() })
        if (saved == null) read(intent)
        // tea that doesn't need them any more, while the app wasn't on the screen
        lifecycleScope.launch { app.tea.tea.map { it?.busy == true }.distinctUntilChanged().drop(1).collect { if (!it && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) rest() } }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { tags.waits.collect { if (it) readTags() } } }
        setContent { val n = rememberSaveable(saver = Nav.Saver) { Nav() }; nav = n; androidx.compose.runtime.LaunchedEffect(n) { waiting.forEach(n::go); waiting.clear() }; Shell(k, n) }
    }
    /** What's around the pages: the signs in the phone's bars, and what's seen before the first page is there. */
    private fun dress(l: Look) { val c = l.colors; val bar = if (c.light) SystemBarStyle.light(0, 0) else SystemBarStyle.dark(0); enableEdgeToEdge(bar, bar); window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(c.black.toArgb())) }
    /** Asks for the camera when a coffee is added. Without it, the coffee is typed in. */
    @androidx.compose.runtime.Composable private fun camera(): (@androidx.compose.runtime.Composable ((List<coffee.core.Seen>, String?) -> Unit) -> Unit)? {
        val here = androidx.compose.runtime.remember { packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
        val ok = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
        val ask = androidx.activity.compose.rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok.value = it }
        androidx.compose.runtime.LaunchedEffect(Unit) { if (here && !ok.value) ask.launch(android.Manifest.permission.CAMERA) }
        return if (here && ok.value) { see -> Viewfinder(see) } else null
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); read(i) }
    private fun go(p: Page) { nav?.go(p) ?: waiting.add(p) }

    /** From a tag that opened the app, the running brew's line, or the reminder. */
    private fun read(i: Intent) {
        when (i.action) {
            NfcAdapter.ACTION_NDEF_DISCOVERED -> tags.send(Scan(TagIo.id(androidx.core.content.IntentCompat.getParcelableArrayExtra(i, NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)?.firstOrNull() as NdefMessage?), false))
            Intent.ACTION_SEND -> link(i.getStringExtra(Intent.EXTRA_TEXT))?.let { go(Page.New(link = it)) }
            BREW -> if (app.holder.brew.value?.busy == true) go(Page.Flow)
            TEA -> go(Page.Scale)
            RATE -> { app.holder.putAway(); go(Page.Brew(i.getLongExtra(Reminder.ID, 0), true)) }
        }
    }

    override fun onResume() {
        super.onResume(); app.keepAlive(); app.keepTea(); readTags()
        ContextCompat.registerReceiver(this, nfcOn, IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED)
    }
    /**
     * While the app is open it reads tags itself, so Android doesn't open it once more, or its own page for a blank one.
     * Android drops this without a word while NFC is starting, or as long as it doesn't count the app as being in front (setReaderMode in its NfcService).
     * That can be the case right after opening it, so it's asked again whenever that has changed, and when a tag is needed.
     */
    private fun readTags() {
        adapter?.enableReaderMode(this, { t -> val mine = tags.wanted; tags.send(Scan(if (mine) TagIo.claim(t) else TagIo.read(t), mine)) }, NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V, null)
    }
    private val nfcOn = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (i.getIntExtra(NfcAdapter.EXTRA_ADAPTER_STATE, 0) == NfcAdapter.STATE_ON) readTags() } }
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has && lifecycle.currentState == Lifecycle.State.RESUMED) readTags() }
    override fun onPause() { super.onPause(); unregisterReceiver(nfcOn); adapter?.disableReaderMode(this) }
    /** Nothing keeps the scale awake when the app isn't in use. */
    override fun onStop() { super.onStop(); app.server.shown.value = false; if (!isChangingConfigurations) rest() }
    private fun rest() { if (app.holder.brew.value?.busy != true && app.tea.tea.value?.busy != true) { app.scale.disconnect(); app.thermometer.disconnect() } }
    override fun onStart() { super.onStart(); app.server.shown.value = true; app.server.retry(); app.scale.need.resume(); app.thermometer.need.resume() }

    private fun ready() {
        val need = (BleWire.PERMISSIONS + /* before that nobody is asked */ if (android.os.Build.VERSION.SDK_INT >= 33) listOf(android.Manifest.permission.POST_NOTIFICATIONS) else emptyList()).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) permissions.launch(need.toTypedArray()) else turnOnBluetooth()
    }
    private fun turnOnBluetooth() {
        if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        if (getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == false) bluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)); app.keepAlive()
    }
    companion object { const val BREW = "coffee.BREW"; const val TEA = "coffee.TEA"; const val RATE = "coffee.OPEN_RATING" }
}
