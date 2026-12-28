package com.keendult.pour.test.watch

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.bluetooth.BluetoothStatusCodes
import android.os.Looper
import com.keendult.pour.test.scale.placeOff
import android.os.ParcelUuid

data class Seen(val address: String, val name: String, val rssi: Int = 0)

/** 워치와 주고받는 블루투스. 시험에서는 가짜로 바꿈. 부르고 돌아오는 것은 모두 화면 스레드 */
interface Air {
    /** 블루투스가 켜져 있고 권한도 있음 */
    val ready: Boolean
    /** 폰의 위치가 꺼져 있어 찾아도 안 보임 (안드로이드 11까지) */
    val placeOff get() = false
    /** 안 되면 false */
    fun scan(fast: Boolean, found: (Seen) -> Unit): Boolean
    fun hush()
    /** [up] = 한 번에 보낼 수 있는 바이트, [heard] = 워치가 보낸 것 */
    fun join(address: String, up: (Int) -> Unit, heard: (ByteArray) -> Unit, down: () -> Unit)
    /** 하나가 끝난 뒤에 다음 것을 보냄. [sure] = 받았다는 답까지 기다림 */
    fun write(b: ByteArray, sure: Boolean, done: (Boolean) -> Unit)
    fun leave()
}

@SuppressLint("MissingPermission")   // ready에서 확인
class BleAir(private val ctx: Context) : Air {
    private val ui = Handler(Looper.getMainLooper())
    private val adapter get() = ctx.getSystemService(BluetoothManager::class.java)?.adapter
    private var scan: ScanCallback? = null
    private var gatt: BluetoothGatt? = null
    private var out: BluetoothGattCharacteristic? = null
    private var done: ((Boolean) -> Unit)? = null
    private var room = 20

    override val ready get() = com.keendult.pour.test.BLE_PERMS.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } && adapter?.isEnabled == true

    override val placeOff get() = ctx.placeOff()
    override fun scan(fast: Boolean, found: (Seen) -> Unit): Boolean {
        hush(); val s = adapter?.bluetoothLeScanner ?: return false
        val c = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) { ui.post { if (scan === this) found(Seen(r.device.address, r.scanRecord?.deviceName ?: r.device.name.orEmpty(), r.rssi)) } }
        }
        return try {
            s.startScan(listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(Wire.SERVICE)).build()), ScanSettings.Builder().setScanMode(if (fast) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_LOW_POWER).build(), c)
            scan = c; true
        } catch (_: Exception) { false }
    }
    override fun hush() { val c = scan ?: return; scan = null; try { adapter?.bluetoothLeScanner?.stopScan(c) } catch (_: Exception) {} }

    override fun join(address: String, up: (Int) -> Unit, heard: (ByteArray) -> Unit, down: () -> Unit) {
        hush(); leave(); room = 20
        val d = try { adapter?.getRemoteDevice(address) } catch (_: Exception) { null } ?: return down()
        val cb = object : BluetoothGattCallback() {
            private var asked = false
            private fun on(g: BluetoothGatt, f: () -> Unit) { ui.post { if (gatt === g) f() } }
            private fun lost(g: BluetoothGatt) = on(g) { leave(); down() }
            private fun services(g: BluetoothGatt) { if (!asked) { asked = true; if (!g.discoverServices()) lost(g) } }
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, now: Int) {
                if (now == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) on(g) { if (!g.requestMtu(247)) services(g); ui.postDelayed({ if (gatt === g) services(g) }, 1500) } else if (now == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) lost(g)
            }
            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) = on(g) { if (status == BluetoothGatt.GATT_SUCCESS) room = (mtu - 3).coerceIn(20, 244); services(g) }
            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = on(g) {
                val s = g.getService(Wire.SERVICE); out = s?.getCharacteristic(Wire.STATE); val c = s?.getCharacteristic(Wire.CTRL); val x = c?.getDescriptor(Wire.CCCD)
                if (out == null || c == null || x == null || !g.setCharacteristicNotification(c, true)) { leave(); down(); return@on }
                val v = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                val ok = if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(x, v) == BluetoothStatusCodes.SUCCESS else @Suppress("DEPRECATION") run { x.value = v; g.writeDescriptor(x) }
                if (!ok) { leave(); down() }
            }
            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = on(g) { if (status == BluetoothGatt.GATT_SUCCESS) up(room) else { leave(); down() } }
            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = on(g) { val f = done; done = null; f?.invoke(status == BluetoothGatt.GATT_SUCCESS) }
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, v: ByteArray) = on(g) { heard(v) }
            @Deprecated("안드로이드 12까지") override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { if (Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") c.value?.copyOf()?.let { v -> on(g) { heard(v) } } }
        }
        gatt = d.connectGatt(ctx, false, cb, BluetoothDevice.TRANSPORT_LE) ?: return down()
    }

    override fun write(b: ByteArray, sure: Boolean, done: (Boolean) -> Unit) {
        val g = gatt; val c = out; if (g == null || c == null) return done(false)
        this.done = done; val type = if (sure) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        val ok = if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, b, type) == BluetoothStatusCodes.SUCCESS else @Suppress("DEPRECATION") run { c.writeType = type; c.value = b; g.writeCharacteristic(c) }
        if (!ok) { this.done = null; done(false) }
    }
    override fun leave() { val g = gatt ?: return; gatt = null; out = null; done = null; try { g.disconnect(); g.close() } catch (_: Exception) {} }
}
