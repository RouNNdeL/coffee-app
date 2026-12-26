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
import coffee.app.brew.*
import coffee.app.ble.BleWire
import coffee.app.nfc.TagIo
import coffee.app.ui.*

class MainActivity : ComponentActivity() {
    private val tags = TagDesk(); private var nav: Nav? = null; private val waiting = mutableListOf<Page>()
    private val adapter by lazy { NfcAdapter.getDefaultAdapter(this) }
    private val bluetooth = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { turnOnBluetooth() }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        val k = Kitchen(app.repo, app.holder, app.scale, app.thermometer, app.splitter, app.server, app.scope, tags = tags, ready = ::ready, nfc = { adapter?.isEnabled }, turnOnNfc = { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }, camera = { camera() }, rated = { app.reminder.cancel() })
        if (saved == null) read(intent)
        setContent { val n = rememberSaveable(saver = Nav.Saver) { Nav() }; nav = n; androidx.compose.runtime.LaunchedEffect(n) { waiting.forEach(n::go); waiting.clear() }; Shell(k, n) }
    }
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
            NfcAdapter.ACTION_NDEF_DISCOVERED -> tags.later(TagIo.id(i.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)?.firstOrNull()))
            Intent.ACTION_SEND -> link(i.getStringExtra(Intent.EXTRA_TEXT))?.let { go(Page.New(link = it)) }
            BREW -> if (app.holder.brew.value?.live == true) go(Page.Flow)
            RATE -> { app.holder.last.value = null; go(Page.Brew(i.getLongExtra(Reminder.ID, 0), true)) }
        }
    }
    private fun TagDesk.later(id: String?) { window.decorView.post { scans.tryEmit(Scan(id, false)) } }

    override fun onResume() {
        super.onResume(); app.keepAlive()
        // while the app is open it reads tags itself, so Android doesn't open it once more
        adapter?.enableReaderMode(this, { t -> val mine = tags.wanted; tags.scans.tryEmit(Scan(if (mine) TagIo.claim(t) else TagIo.read(t), mine)) }, NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V, null)
    }
    override fun onPause() { super.onPause(); adapter?.disableReaderMode(this) }
    /** Nothing keeps the scale awake when the app isn't in use. */
    override fun onStop() { super.onStop(); if (!isChangingConfigurations && app.holder.brew.value?.live != true) { app.scale.disconnect(); app.thermometer.disconnect() } }
    override fun onStart() { super.onStart(); app.server.retry(); if (app.holder.brew.value != null) { app.scale.connect(); app.thermometer.connect() } else if (app.splitter.state.value != null) app.scale.connect() }

    private fun ready() {
        val need = (BleWire.PERMISSIONS + android.Manifest.permission.POST_NOTIFICATIONS).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) permissions.launch(need.toTypedArray()) else turnOnBluetooth()
    }
    private fun turnOnBluetooth() {
        if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        if (getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == false) bluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)); app.keepAlive()
    }
    companion object { const val BREW = "coffee.BREW"; const val RATE = "coffee.OPEN_RATING" }
}
