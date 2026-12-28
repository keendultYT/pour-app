package com.keendult.pour.test.label

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.keendult.pour.test.scale.placeOff
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

data class Near(val address: String, val name: String)

/** 프린터 찾기와 연결. 시험에서는 가짜로 바꿈 */
interface Radio {
    val on: Boolean
    fun look(found: (Near) -> Unit, fail: (String) -> Unit)
    fun stop()
    /** 연결되면 주고받는 길, 안 되면 null */
    suspend fun open(address: String): Wire?
    fun close()
}

private val NAME = Regex("(niimbot|b1|b2|b21s?|b3s|d110|m2|n1)([^a-z0-9].*)?", RegexOption.IGNORE_CASE)
fun looksLikeNiimbot(name: String?) = name != null && NAME.matches(name)

@SuppressLint("MissingPermission")   // 부르는 쪽(인쇄 창)이 권한을 먼저 확인
class BleRadio(private val ctx: Context) : Radio {
    private val adapter get() = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var scan: ScanCallback? = null
    private var line: Line? = null
    override val on get() = adapter?.isEnabled == true

    override fun look(found: (Near) -> Unit, fail: (String) -> Unit) {
        if (ctx.placeOff()) { fail("이 폰은 위치가 켜져 있어야 프린터가 보여요. 폰 설정에서 위치를 켜 주세요"); return }
        stop(); val s = adapter?.bluetoothLeScanner ?: return fail("블루투스를 켜 주세요")
        val cb = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) {
                val n = r.scanRecord?.deviceName ?: r.device.name
                if (looksLikeNiimbot(n) || r.scanRecord?.serviceUuids?.any { it.uuid == SERVICE } == true) main.post { if (scan === this) found(Near(r.device.address, n ?: "님봇")) }
            }
            override fun onScanFailed(errorCode: Int) { main.post { fail("프린터 찾기를 시작하지 못했어요 · 블루투스를 껐다 켜 주세요") } }
        }
        scan = cb
        try { s.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb) } catch (_: Exception) { scan = null; fail("블루투스를 켜 주세요") }
    }
    override fun stop() { scan?.let { try { adapter?.bluetoothLeScanner?.stopScan(it) } catch (_: Exception) {} }; scan = null }

    override suspend fun open(address: String): Wire? {
        stop(); close()
        val dev = try { adapter?.getRemoteDevice(address) } catch (_: Exception) { null } ?: return null
        repeat(3) { i ->
            if (i > 0) delay(500)
            val l = Line(); line = l
            if (l.open(dev)) return l
            l.close(); if (line !== l) return null
        }
        return null
    }
    override fun close() { line?.close(); line = null }

    private inner class Line : BluetoothGattCallback(), Wire {
        override val got = Channel<ByteArray>(Channel.UNLIMITED)
        private var gatt: BluetoothGatt? = null
        private var ch: BluetoothGattCharacteristic? = null
        private var room = 20
        @Volatile private var wait: CompletableDeferred<Boolean>? = null

        private suspend fun step(ms: Long, go: () -> Boolean): Boolean {
            val d = CompletableDeferred<Boolean>(); wait = d
            return try { go() } catch (_: Exception) { false } && withTimeoutOrNull(ms) { d.await() } == true
        }
        suspend fun open(dev: BluetoothDevice): Boolean {
            if (!step(12_000) { gatt = dev.connectGatt(ctx, false, this, BluetoothDevice.TRANSPORT_LE); gatt != null }) return false
            val g = gatt ?: return false
            delay(300); step(1200) { g.requestMtu(247) }
            if (!step(10_000) { g.discoverServices() }) return false
            fun ok(c: BluetoothGattCharacteristic) = c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0 && c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0
            val c = g.getService(SERVICE)?.characteristics?.firstOrNull(::ok) ?: g.services.flatMap { it.characteristics }.firstOrNull(::ok) ?: return false
            ch = c; g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
            if (!g.setCharacteristicNotification(c, true)) return false
            val d = c.getDescriptor(CCCD) ?: return true
            return step(3000) {
                if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
                else @Suppress("DEPRECATION") run { d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(d) }
            }
        }
        fun close() { got.close(); wait?.complete(false); gatt?.let { try { it.disconnect(); it.close() } catch (_: Exception) {} }; gatt = null }

        override suspend fun send(b: ByteArray) {
            for (at in b.indices step room) {
                val g = gatt; val c = ch
                if (g == null || c == null) throw PrintFail(Niimbot.LOST)
                val x = b.copyOfRange(at, minOf(b.size, at + room)); delay(10)
                val sent = step(1500) {
                    if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, x, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) == BluetoothStatusCodes.SUCCESS
                    else @Suppress("DEPRECATION") run { c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE; c.value = x; g.writeCharacteristic(c) }
                }
                if (!sent) throw PrintFail(if (got.isClosedForSend) Niimbot.LOST else "프린터로 보내지 못했어요")
            }
        }

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) {
            if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) wait?.complete(true)
            else if (state == BluetoothProfile.STATE_DISCONNECTED) { got.close(); wait?.complete(false) }
        }
        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { if (status == BluetoothGatt.GATT_SUCCESS) room = (mtu - 3).coerceAtLeast(20); wait?.complete(true) }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { wait?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { wait?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { wait?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) { got.trySend(value) }
        @Deprecated("Android 12 이하") @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { if (Build.VERSION.SDK_INT < 33) got.trySend(c.value.clone()) }
    }

    private companion object {
        val SERVICE: UUID = UUID.fromString("e7810a71-73ae-499d-8c15-faa9aef0c3f2")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
