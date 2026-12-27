package coffee.app.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * One Bluetooth device, found by name the first time and by address after that.
 * Reconnects by itself for as long as it's wanted. Never pairs and never touches another service.
 */
@SuppressLint("MissingPermission") // checked in [allowed] before every use
class BleWire(
    private val context: Context, private val scope: CoroutineScope, private val name: String,
    private val service: String, private val notify: List<String>,
    /** Ask for the shortest wait between two readings, for what's watched live. */ private val fast: Boolean,
    private val address: () -> String?, private val found: suspend (String) -> Unit,
) : Wire {
    private val _link = MutableStateFlow(Link.Off)
    override val link: StateFlow<Link> = _link
    @Volatile override var reason: Int? = null; private set
    private val _data = MutableSharedFlow<Pair<String, ByteArray>>(extraBufferCapacity = 256)
    override val data: SharedFlow<Pair<String, ByteArray>> = _data
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var job: Job? = null
    private var session: Session? = null
    private val writing = Mutex()

    override fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            // not there for a minute: it's probably not coming, so look less hard
            var misses = 0
            try {
                while (isActive) {
                    if (!allowed(context) || adapter?.isEnabled != true) { _link.value = Link.Off; delay(1000); continue }
                    _link.value = Link.Connecting
                    val device = address()?.let { adapter?.getRemoteDevice(it) } ?: scan(misses < 3)?.also { found(it.address) }
                    if (device != null) { val s = Session(device); session = s; try { s.run { _link.value = Link.On } } finally { session = null; s.close() } }
                    _link.value = Link.Connecting
                    if (device == null) misses++ else misses = 0
                    delay(if (misses < 3) 800 else 5000)
                }
            } finally { _link.value = Link.Off }
        }
    }
    override fun stop() { job?.cancel(); job = null }

    override suspend fun write(characteristic: String, bytes: ByteArray): Boolean = writing.withLock { session?.write(UUID.fromString(characteristic), bytes) ?: false }

    private suspend fun scan(hard: Boolean): BluetoothDevice? {
        val scanner = adapter?.bluetoothLeScanner ?: return null
        val hit = CompletableDeferred<BluetoothDevice>()
        val cb = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) { if ((r.scanRecord?.deviceName ?: r.device.name)?.startsWith(name, true) == true) hit.complete(r.device) }
        }
        return try {
            scanner.startScan(null, ScanSettings.Builder().setScanMode(if (hard) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_BALANCED).build(), cb)
            withTimeoutOrNull(20_000) { hit.await() }
        } catch (_: SecurityException) { null } finally { runCatching { scanner.stopScan(cb) } }
    }

    private inner class Session(private val device: BluetoothDevice) {
        private val steps = Channel<Int>(Channel.UNLIMITED)
        private val gone = CompletableDeferred<Unit>()
        private var gatt: BluetoothGatt? = null
        private val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) {
                if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) steps.trySend(status)
                else if (state == BluetoothProfile.STATE_DISCONNECTED) { reason = status; gone.complete(Unit); steps.close() }
            }
            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { steps.trySend(status) }
            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { steps.trySend(status) }
            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { steps.trySend(status) }
            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { steps.trySend(status) }
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) { _data.tryEmit(c.uuid.toString() to value) }
            /** Android 12 only calls this one. Newer ones only the other. */
            @Suppress("DEPRECATION") @Deprecated("Until Android 12") override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { c.value?.let { _data.tryEmit(c.uuid.toString() to it.copyOf()) } }
        }
        private suspend fun step(ms: Long = 5000) = withTimeoutOrNull(ms) { steps.receiveCatching().getOrNull() }

        /** Connects, calls [ready] and stays until the device is gone. */
        suspend fun run(ready: () -> Unit) {
            val g = device.connectGatt(context, false, cb, BluetoothDevice.TRANSPORT_LE).also { gatt = it }
            if (step(15_000) != BluetoothGatt.GATT_SUCCESS) return
            if (g.requestMtu(247)) step()
            if (!g.discoverServices() || step(10_000) != BluetoothGatt.GATT_SUCCESS) return
            val s = g.getService(UUID.fromString(service)) ?: return
            for (n in notify) {
                val c = s.getCharacteristic(UUID.fromString(n)) ?: return
                g.setCharacteristicNotification(c, true)
                val d = c.getDescriptor(CCCD) ?: return
                val on = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION") val ok = if (NEW) g.writeDescriptor(d, on) == BluetoothStatusCodes.SUCCESS else { d.value = on; g.writeDescriptor(d) }
                if (!ok || step() != BluetoothGatt.GATT_SUCCESS) return
            }
            if (fast) g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
            ready()
            gone.await()
        }
        suspend fun write(uuid: UUID, bytes: ByteArray): Boolean {
            val g = gatt ?: return false; val c = g.getService(UUID.fromString(service))?.getCharacteristic(uuid) ?: return false
            val type = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            @Suppress("DEPRECATION") val ok = if (NEW) g.writeCharacteristic(c, bytes, type) == BluetoothStatusCodes.SUCCESS else { c.writeType = type; c.value = bytes; g.writeCharacteristic(c) }
            return ok && step(1000) == BluetoothGatt.GATT_SUCCESS
        }
        fun close() { runCatching { gatt?.disconnect() }; runCatching { gatt?.close() }; gatt = null }
    }

    companion object {
        /** From Android 13 on what's written goes along with the call. */
        @get:androidx.annotation.ChecksSdkIntAtLeast(api = 33) private val NEW get() = android.os.Build.VERSION.SDK_INT >= 33
        val PERMISSIONS = listOf(android.Manifest.permission.BLUETOOTH_SCAN, android.Manifest.permission.BLUETOOTH_CONNECT)
        fun allowed(c: Context) = PERMISSIONS.all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
