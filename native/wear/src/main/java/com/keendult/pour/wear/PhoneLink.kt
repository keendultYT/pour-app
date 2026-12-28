package com.keendult.pour.wear

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.keendult.pour.test.watch.Wire
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** 폰이 보낸 지금 추출. 숫자는 0x01, 글자는 0x04 (예전 워치 앱 1.8과 같은 약속이라 웹도 그대로 붙음) */
data class Told(
    val phase: Int = 0, val over: Boolean = false, val step: Int = 0, val steps: Int = 0, val weight: Double = 0.0, val target: Int = 0, val time: Double = 0.0, val ring: Float = 0f,
    val haptic: Int = 0, val name: String = "", val hint: String = "", val sub: String = "", val tone: String = "", /** 워치에서 누를 단추 */ val act: String = "", val flow: Double = 0.0,
) {
    /** "다음 12초"에서 남은 초 */
    val left get() = Regex("(\\d+)초").find("$sub $hint")?.groupValues?.get(1)?.toIntOrNull()
    val add get() = Regex("\\+(\\d+)g").find("$sub $hint")?.groupValues?.get(1)?.toIntOrNull()

    fun with(b: ByteArray): Told? {
        fun u(i: Int) = b[i].toInt() and 0xFF
        return when {
            b.size >= 14 && u(0) == 1 -> {
                var w = u(4) or (u(5) shl 8) or (u(6) shl 16); if (w >= 0x800000) w -= 0x1000000
                copy(phase = u(1) and 0x7F, over = u(1) and 0x80 != 0, step = u(2), steps = u(3), weight = w / 10.0, target = u(7) or (u(8) shl 8), time = (u(9) or (u(10) shl 8)) / 10.0, ring = u(11) / 255f, flow = u(12) / 10.0, haptic = u(13))
            }
            b.size > 1 && u(0) == 4 -> String(b, 1, b.size - 1).split('\u001f').let { copy(name = it[0], hint = it.getOrElse(1) { "" }, sub = it.getOrElse(2) { "" }, tone = it.getOrElse(3) { "" }, act = it.getOrElse(4) { "" }, haptic = 0) }
            else -> null
        }
    }

    companion object { const val PREP = 0; const val READY = 1; const val POUR = 2; const val WAIT = 3; const val DRAW = 4; const val DONE = 5; const val COUNT = 6 }
}

data class PhoneState(val on: Boolean = false, val connected: Boolean = false, val told: Told? = null, /** 한 번 붙었다가 끊김 */ val lost: Boolean = false, val error: String? = null)

/** 워치가 신호를 내보내고 폰이 붙음. 폰에 붙는 저울과 같은 방식이라 앱에도 웹에도 됨 */
@SuppressLint("MissingPermission")   // 부르는 쪽(화면)이 권한을 먼저 확인
class PhoneLink(private val ctx: Context) {
    private val ui = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(PhoneState())
    val state = _state.asStateFlow()
    /** 폰이 보낼 때마다 (화면 스레드에서) */
    var onTold: (Told) -> Unit = {}
    /** 더블블룸 폰 앱이 보낸 편지: 설정 · 내 레시피 · 기록 달라는 말 */
    var onMail: (JSONObject) -> Unit = {}
    /** 시험에서는 블루투스 대신 여기로 나감 */
    var wire: ((ByteArray) -> Unit)? = null

    private var server: BluetoothGattServer? = null
    private var ctrl: BluetoothGattCharacteristic? = null
    private var ad: AdvertiseCallback? = null
    private val devices = LinkedHashSet<String>()
    private val listening: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val parts = java.util.concurrent.ConcurrentHashMap<String, ByteArrayOutputStream>()
    private var join = Wire.Join(Wire.DOWN)
    private var peer: BluetoothDevice? = null
    private var room = 20
    private val queue = ArrayDeque<ByteArray>()
    private var sending = false
    private val bm get() = ctx.getSystemService(BluetoothManager::class.java)

    fun start() {
        if (server != null) return
        val a = bm?.adapter
        if (a == null || !a.isEnabled) { _state.value = PhoneState(error = "블루투스를 켜 주세요"); return }
        if (a.bluetoothLeAdvertiser == null) { _state.value = PhoneState(error = "이 워치는 폰에 연결할 수 없어요"); return }
        val s = bm?.openGattServer(ctx, cb) ?: run { _state.value = PhoneState(error = "블루투스를 껐다 켜 주세요"); return }
        server = s; _state.value = PhoneState(on = true)
        s.addService(BluetoothGattService(Wire.SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
            addCharacteristic(BluetoothGattCharacteristic(Wire.STATE, BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE or BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_WRITE or BluetoothGattCharacteristic.PERMISSION_READ))
            addCharacteristic(BluetoothGattCharacteristic(Wire.CTRL, BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ).also {
                it.addDescriptor(BluetoothGattDescriptor(Wire.CCCD, BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE)); ctrl = it
            })
        })   // 끝나면 onServiceAdded에서 신호를 내보냄
    }

    fun stop() {
        quiet(); try { server?.close() } catch (_: Exception) {}
        server = null; ctrl = null; devices.clear(); listening.clear(); parts.clear(); clean(); _state.value = PhoneState()
    }

    private fun clean() { peer = null; room = 20; queue.clear(); sending = false; join = Wire.Join(Wire.DOWN) }
    /** 폰이 쉬는 중: 보여 주던 것을 지움 */
    fun rest() = _state.update { it.copy(told = null, lost = false) }
    fun mail(o: JSONObject) {
        val l = Wire.frames(o, room, Wire.UP); wire?.let { w -> l.forEach(w); return }
        if (peer == null) return; queue += l; if (!sending) next()
    }
    /** 하나가 나간 뒤에 다음 조각 (onNotificationSent) */
    private fun next() { val d = peer; val b = queue.removeFirstOrNull(); sending = d != null && b != null; if (d != null && b != null && !send(d, b)) { sending = false; queue.clear() } }

    private fun quiet() { try { ad?.let { bm?.adapter?.bluetoothLeAdvertiser?.stopAdvertising(it) } } catch (_: Exception) {}; ad = null }

    private fun shout(name: Boolean = true) {
        val v = bm?.adapter?.bluetoothLeAdvertiser ?: return
        quiet()
        val c = object : AdvertiseCallback() {
            override fun onStartFailure(e: Int) {
                if (name && e == ADVERTISE_FAILED_DATA_TOO_LARGE) ui.post { shout(false) }
                else if (e != ADVERTISE_FAILED_ALREADY_STARTED) _state.update { it.copy(error = "폰에게 보이지 못했어요 · 블루투스를 껐다 켜 주세요") }
            }
        }
        ad = c
        v.startAdvertising(
            AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY).setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).setConnectable(true).setTimeout(0).build(),
            AdvertiseData.Builder().setIncludeDeviceName(false).addServiceUuid(ParcelUuid(Wire.SERVICE)).build(), AdvertiseData.Builder().setIncludeDeviceName(name).build(), c,
        )
    }

    /** 시험에서는 블루투스 없이 바로 부름 */
    fun hear(v: ByteArray) {
        if (v.size > 1 && v[0].toInt() == Wire.DOWN) { join.add(v)?.let(onMail); return }
        val t = (_state.value.told ?: Told()).with(v) ?: return
        _state.update { it.copy(told = t, lost = false) }; onTold(t)
    }
    fun linked(on: Boolean) = _state.update { if (on) it.copy(connected = true, lost = false, error = null) else it.copy(connected = false, lost = it.told != null && it.told.phase != Told.DONE) }

    private fun got(d: BluetoothDevice, v: ByteArray) {
        if (v.isEmpty()) return
        if (v[0].toInt() == 3) { val o = v.copyOf(); o[0] = 0x83.toByte(); send(d, o) } else ui.post { if (v[0].toInt() == Wire.DOWN) peer = d; hear(v) }
    }

    private fun send(d: BluetoothDevice, v: ByteArray): Boolean {
        val c = ctrl ?: return false; val s = server ?: return false
        if (d.address !in listening) return false
        return if (Build.VERSION.SDK_INT >= 33) s.notifyCharacteristicChanged(d, c, false, v) == android.bluetooth.BluetoothStatusCodes.SUCCESS else @Suppress("DEPRECATION") run { c.value = v; s.notifyCharacteristicChanged(d, c, false) }
    }

    private val cb = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, s: BluetoothGattService?) { ui.post { if (status == BluetoothGatt.GATT_SUCCESS) shout() else _state.update { it.copy(error = "블루투스를 껐다 켜 주세요") } } }
        override fun onConnectionStateChange(d: BluetoothDevice, status: Int, now: Int) { ui.post {
            if (server == null) return@post
            if (now == BluetoothProfile.STATE_CONNECTED) devices += d.address
            else if (now == BluetoothProfile.STATE_DISCONNECTED) { devices -= d.address; listening -= d.address; parts -= d.address; if (d == peer) clean(); if (devices.isEmpty()) { linked(false); shout() } }   // 끊기면 폰이 다시 찾을 수 있게
        } }
        override fun onMtuChanged(d: BluetoothDevice, mtu: Int) { ui.post { room = (mtu - 3).coerceIn(20, 244) } }
        override fun onNotificationSent(d: BluetoothDevice, status: Int) { ui.post { if (d == peer && sending) next() } }
        override fun onCharacteristicReadRequest(d: BluetoothDevice, id: Int, offset: Int, c: BluetoothGattCharacteristic) {
            ui.post { linked(true) }   // 폰이 버전을 읽으면 진짜 폰임. 워치에 늘 붙어 있는 다른 연결은 읽지 않음
            val v = "pour-watch v0 · 앱 ${BuildConfig.VERSION_NAME}".toByteArray()
            server?.sendResponse(d, id, BluetoothGatt.GATT_SUCCESS, offset, if (offset < v.size) v.copyOfRange(offset, v.size) else ByteArray(0))
        }
        override fun onCharacteristicWriteRequest(d: BluetoothDevice, id: Int, c: BluetoothGattCharacteristic, prepared: Boolean, answer: Boolean, offset: Int, value: ByteArray?) {
            val v = value ?: ByteArray(0)
            if (prepared) { parts.getOrPut(d.address) { ByteArrayOutputStream() }.write(v); if (answer) server?.sendResponse(d, id, BluetoothGatt.GATT_SUCCESS, offset, v); return }
            if (answer) server?.sendResponse(d, id, BluetoothGatt.GATT_SUCCESS, 0, null)
            if (c.uuid == Wire.STATE) { if (!_state.value.connected) ui.post { linked(true) }; got(d, v) }
        }
        override fun onExecuteWrite(d: BluetoothDevice, id: Int, run: Boolean) {
            val b = parts.remove(d.address); server?.sendResponse(d, id, BluetoothGatt.GATT_SUCCESS, 0, null); if (run && b != null) got(d, b.toByteArray())
        }
        override fun onDescriptorWriteRequest(d: BluetoothDevice, id: Int, x: BluetoothGattDescriptor, prepared: Boolean, answer: Boolean, offset: Int, value: ByteArray?) {
            if (x.uuid == Wire.CCCD) { if (value?.firstOrNull()?.toInt() == 1) listening += d.address else listening -= d.address }
            if (answer) server?.sendResponse(d, id, BluetoothGatt.GATT_SUCCESS, 0, null)
        }
        override fun onDescriptorReadRequest(d: BluetoothDevice, id: Int, offset: Int, x: BluetoothGattDescriptor) {
            server?.sendResponse(d, id, BluetoothGatt.GATT_SUCCESS, 0, if (d.address in listening) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE)
        }
    }

}
