package com.keendult.pour.test

import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanResult
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.keendult.pour.test.scale.Gatt
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.ScaleLink
import com.keendult.pour.test.scale.uuid16
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.UUID
import java.util.concurrent.TimeUnit

/** 0.53에 넣은 저울: 가짜 저울에 붙어 맞는 통로를 고르고, 무게를 읽고, 인사와 영점을 보내는지 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class NewScaleLinkTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val adapter = ctx.getSystemService(BluetoothManager::class.java).adapter
    private fun pass(ms: Long) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun join(name: String, svc: UUID, n: UUID, w: UUID, frame: String, want: Double, label: String, zero: Boolean) {
        shadowOf(adapter).setEnabled(true); ctx.getSharedPreferences("scale", 0).edit().clear().commit()
        val mac = "AA:BB:CC:DD:EE:%02X".format(name.hashCode() and 0xff); val dev = adapter.getRemoteDevice(mac); shadowOf(dev).setName(name)
        val l = ScaleLink(ctx); l.wake(); pass(1000)
        @Suppress("DEPRECATION") shadowOf(adapter.bluetoothLeScanner).scanCallbacks.first().onScanResult(1, ScanResult(dev, null, -40, 0L)); pass(3000)
        assertEquals(name, Link.CONNECTING, l.state.value.link)
        val g = shadowOf(dev).bluetoothGatts.last(); val sh = shadowOf(g)
        val all = BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
        val s = BluetoothGattService(svc, 0); val nc = BluetoothGattCharacteristic(n, all, 17); s.addCharacteristic(nc); s.addCharacteristic(BluetoothGattCharacteristic(w, all, 17))
        sh.addDiscoverableService(s); sh.allowCharacteristicNotification(nc); sh.notifyConnection(mac); repeat(200) { pass(100) }
        assertEquals(name, Link.ON, l.state.value.link); assertEquals(label, l.state.value.label)
        sh.gattCallback.onCharacteristicChanged(g, nc, hex(frame)); pass(50)
        assertEquals(name, want, l.raw, 0.001); assertEquals(name, zero, l.tare()); l.disconnect(); l.stopScan(); pass(100)
    }

    @Test fun duo() = join("Timemore Scale", Gatt.DUO, Gatt.DUO_N, Gatt.DUO_W, "1097420000bb370000", 1426.7, "Black Mirror Duo", true)
    @Test fun eclair() = join("ECLAIR-1", Gatt.ECLAIR, Gatt.ECLAIR_N, Gatt.ECLAIR_W, "57681100000000000079", 4.456, "Eclair", true)
    @Test fun bru() = join("WeighMyBru", Gatt.BRU, Gatt.BRU_N, Gatt.BRU_W, "00004841", 12.5, "WeighMyBru", true)
    @Test fun my() = join("blackcoffee", Gatt.MYSCALE, uuid16(0xffb2), uuid16(0xffb1), "ac40800000dcdcdcdcdcdcdc77db0a72bafde965", -56.54, "MyScale", false)
    @Test fun umbra() = join("UMBRA-1", Gatt.UMBRA, Gatt.UMBRA_N, Gatt.UMBRA_W, "efdd0c08050000875101009056", 3464.1, "Umbra", true)
    /** 닷에 체중계 번호가 같이 있어도 예전처럼 타임모어로 */
    @Test fun dotStays() { assertTrue("timemore scale" !in "TIMEMORE_Dot".lowercase()); join("TIMEMORE_Dot", Gatt.FFF0, uuid16(0xfff1), uuid16(0xfff2), "a55a030100080000007b000000000000", 12.3, "Dot", true) }
}
