package coffee.app

import android.bluetooth.*
import coffee.app.ble.*
import coffee.core.Dot
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import java.util.UUID

/** The real Bluetooth code against a pretend scale. Android 12 has other calls for it than later ones. */
@RunWith(RobolectricTestRunner::class)
// not CoffeeApp: it opens its database in the background, and before Android 15 Robolectric unpacks its files only then, maybe while the next test does the same
@Config(application = android.app.Application::class)
class BleWireTest {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob()); @After fun close() { scope.cancel() }

    @Suppress("DEPRECATION") @Test @Config(sdk = [31, 35]) fun `it connects, hears the scale and writes to it`() = runBlocking {
        val c = RuntimeEnvironment.getApplication(); Shadows.shadowOf(c).grantPermissions(*BleWire.PERMISSIONS.toTypedArray()); val adapter = c.getSystemService(BluetoothManager::class.java).adapter; Shadows.shadowOf(adapter).setEnabled(true)
        val address = "00:11:22:33:44:55"; val device = Shadows.shadowOf(adapter.getRemoteDevice(address))
        val service = BluetoothGattService(UUID.fromString(Dot.SERVICE), 0); val notify = BluetoothGattCharacteristic(UUID.fromString(Dot.NOTIFY), BluetoothGattCharacteristic.PROPERTY_NOTIFY, 1); val write = BluetoothGattCharacteristic(UUID.fromString(Dot.WRITE), BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE, 16)
        val switch = BluetoothGattDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"), 16); notify.addDescriptor(switch); service.addCharacteristic(notify); service.addCharacteristic(write)
        val wire = BleWire(c, scope, "TIMEMORE", Dot.SERVICE, listOf(Dot.NOTIFY), true, { address }) {}; wire.start()
        val gatt = withTimeout(5000) { while (device.bluetoothGatts.isEmpty()) delay(10); device.bluetoothGatts.first() }; val g = Shadows.shadowOf(gatt); g.addDiscoverableService(service); g.allowCharacteristicNotification(notify)
        g.notifyConnection(address); g.gattCallback.onConnectionStateChange(gatt, BluetoothGatt.GATT_SUCCESS, BluetoothProfile.STATE_CONNECTED)
        withTimeout(5000) { wire.link.first { it == Link.On } }
        val got = scope.async(start = CoroutineStart.UNDISPATCHED) { wire.data.first() }; val reading = byteArrayOf(1, 2, 3)
        // each Android only ever calls its own
        if (android.os.Build.VERSION.SDK_INT >= 33) g.gattCallback.onCharacteristicChanged(gatt, notify, reading) else { notify.value = reading; g.gattCallback.onCharacteristicChanged(gatt, notify) }
        val (from, bytes) = withTimeout(5000) { got.await() }; assertEquals(Dot.NOTIFY, from); assertArrayEquals(reading, bytes)
        assertTrue(wire.write(Dot.WRITE, byteArrayOf(9, 8))); assertArrayEquals(byteArrayOf(9, 8), g.latestWrittenBytes); wire.stop()
    }
    @Test @Config(sdk = [31]) fun `the beeps shake the phone on Android 12 too`() { val c = RuntimeEnvironment.getApplication(); val bell = coffee.app.brew.Bell(c); bell.once(3); val v = Shadows.shadowOf(c.getSystemService(android.os.Vibrator::class.java)); assertTrue(v.isVibrating); bell.ring(true); assertTrue(v.isVibrating); bell.ring(false); assertFalse(v.isVibrating); bell.boil(); assertTrue(v.isVibrating); bell.stop(); assertFalse(v.isVibrating) }
}
