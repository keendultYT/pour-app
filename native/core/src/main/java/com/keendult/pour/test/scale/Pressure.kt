package com.keendult.pour.test.scale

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
import android.os.Build
import android.os.SystemClock
import androidx.core.content.edit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** 부쿠 압력센서(Espresso Monitor)의 말. 부쿠가 공개한 규격: github.com/BooKooCode/OpenSource · espresso_monitor/protocols.md */
object Gauge {
    val SERVICE: UUID = uuid16(0x0fff); val WRITE: UUID = uuid16(0xff01); val NOTIFY: UUID = uuid16(0xff02)
    val START = byteArrayOf(0x02, 0x0c, 0x01, 0, 0, 0, 0x0f)
    val STOP = byteArrayOf(0x02, 0x0c, 0x00, 0, 0, 0, 0x0e)

    data class Press(val bar: Double, val battery: Int?)

    /** 02 1B 00 00 [압력 두 바이트, 0.01bar] [배터리 %] 00 00 00 */
    fun read(b: ByteArray): Press? {
        if (b.size < 7 || b[0] != 0x02.toByte() || b[1] != 0x1b.toByte()) return null
        val bar = ((b[4].toInt() and 0xff shl 8) or (b[5].toInt() and 0xff)) / 100.0
        if (bar > 30) return null
        return Press(bar, (b[6].toInt() and 0xff).takeIf { it in 0..100 })
    }

    /** 이름은 BOOKOO_EM…, 부쿠 저울은 BOOKOO_SC… */
    fun isGauge(name: String?, services: Collection<UUID> = emptyList()) = name.orEmpty().lowercase().let { "bookoo_em" in it || "bookoo em" in it } || SERVICE in services
}

data class GaugeState(val link: Link = Link.OFF, val battery: Int? = null, val demo: Boolean = false)

/**
 * 압력센서 연결. 저울과 따로 붙음.
 * 저울을 찾기([heard])와 여기의 찾기([tend]) 중 먼저 본 쪽으로 붙음. 에쏘 칸을 연 동안([want])에만 찾고 붙음: 브루잉 중에 센서를 켜도 모른 체함. 내리는 중에는 저울 신호를 방해하지 않게 쉼
 */
@SuppressLint("MissingPermission")   // 부르는 쪽(화면)이 권한을 먼저 확인
class PressureLink(private val ctx: Context) {
    var log: (String) -> Unit = {}
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = ctx.getSharedPreferences("scale", Context.MODE_PRIVATE)
    private val adapter get() = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private val _state = MutableStateFlow(GaugeState())
    val state = _state.asStateFlow()

    /** 지금 압력(bar) */
    var bar = 0.0; private set
    private var gotAt = 0L
    val isOn get() = _state.value.link == Link.ON
    /** 신호가 2.5초 안에 왔는지 */
    val live get() = isOn && SystemClock.elapsedRealtime() - gotAt < 2500

    private var active = false
    private var byUser = false
    private var skipTo = 0L
    private var gatt: BluetoothGatt? = null
    private var session: Job? = null
    private var opened: CompletableDeferred<Boolean>? = null
    private var services: CompletableDeferred<Boolean>? = null
    private var done: CompletableDeferred<Boolean>? = null

    private var wanted = false
    /** 에쏘 칸이 열리면 찾고, 나가면 끊음 */
    fun want(on: Boolean) {
        if (on == wanted) return
        wanted = on; byUser = false; skipTo = 0; lookAt = 0
        if (!on) { look(false); if (_state.value.link != Link.OFF) { disconnect(); byUser = false } }
    }

    fun wake() { active = true; byUser = false; skipTo = 0 }
    fun rest() { active = false; look(false) }

    // ---------- 찾기 ----------
    private var looking = false
    private var lookAt = 0L
    private val scan = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) { scope.launch { val n = r.scanRecord?.deviceName ?: r.device.name; if (Gauge.isGauge(n, r.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty())) heard(r.device.address) } }
        override fun onScanFailed(errorCode: Int) { scope.launch { log("찾기 거절 $errorCode"); looking = false; lookAt = SystemClock.elapsedRealtime() + 30_000 } }
    }
    /** 자주 불러도 됨. [free] = 저울에 연결하는 중이 아님 */
    fun tend(free: Boolean, busy: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val want = active && wanted && !byUser && !busy && free && _state.value.link == Link.OFF && now >= skipTo
        if (want == looking || want && now < lookAt) return
        if (want && adapter?.isEnabled != true) return
        look(want)
    }
    private fun look(on: Boolean) {
        if (on == looking) return
        val s = adapter?.bluetoothLeScanner
        try {
            // 폰은 30초에 다섯 번까지만 찾기를 받아 줌 → 다시 시작은 띄엄띄엄
            if (on) { if (s == null) return; lookAt = SystemClock.elapsedRealtime() + 12_000; s.startScan(null, ScanSettings.Builder().setScanMode(if (prefs.contains("gauge")) ScanSettings.SCAN_MODE_BALANCED else ScanSettings.SCAN_MODE_LOW_POWER).build(), scan) }
            else s?.stopScan(scan)
            looking = on
        } catch (_: Exception) { looking = false; lookAt = SystemClock.elapsedRealtime() + 30_000 }
    }

    /** 센서가 보임 → 바로 붙음 */
    fun heard(address: String) {
        if (!active || !wanted || byUser || _state.value.link != Link.OFF || SystemClock.elapsedRealtime() < skipTo) return
        connect(address)
    }

    // ---------- 연결 ----------
    private fun connect(address: String) {
        if (_state.value.demo) stopDemo()
        look(false); session?.cancel(); close()
        _state.value = GaugeState(Link.CONNECTING); log("연결 시도")
        session = scope.launch {
            var ok = false
            for (i in 0 until 3) { if (i > 0) delay(600); if (open(address)) { ok = true; break }; close() }
            if (!ok) { log("연결 못 함"); skipTo = SystemClock.elapsedRealtime() + 10_000; close(); _state.value = GaugeState(); return@launch }
            prefs.edit { putString("gauge", address) }
            gotAt = SystemClock.elapsedRealtime(); log("연결됨"); _state.value = _state.value.copy(link = Link.ON)
            delay(3000); if (isActive && isOn && !live) { log("압력 신호 없음 · 다시 시작 명령"); write(Gauge.START) }
        }
    }

    private suspend fun open(address: String): Boolean {
        val dev = try { adapter?.getRemoteDevice(address) } catch (_: Exception) { null } ?: return false
        val o = CompletableDeferred<Boolean>().also { opened = it }
        gatt = dev.connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE)
        if (withTimeoutOrNull(12_000) { o.await() } != true) return false
        val g = gatt ?: return false
        delay(300)
        val s = CompletableDeferred<Boolean>().also { services = it }
        if (!g.discoverServices() || withTimeoutOrNull(10_000) { s.await() } != true) return false
        val n = g.getService(Gauge.SERVICE)?.getCharacteristic(Gauge.NOTIFY) ?: return false
        if (!g.setCharacteristicNotification(n, true)) return false
        val d = n.getDescriptor(uuid16(0x2902))
        val on = d == null || await(3000) {
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") run { d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(d) }
        }
        if (!on) return false
        delay(200); write(Gauge.START)
        return true
    }

    private suspend fun write(b: ByteArray): Boolean {
        val g = gatt ?: return false; val c = g.getService(Gauge.SERVICE)?.getCharacteristic(Gauge.WRITE) ?: return false
        val t = if (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        return await(1500) {
            if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, b, t) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") run { c.writeType = t; c.value = b; g.writeCharacteristic(c) }
        }
    }
    private suspend fun await(ms: Long, start: () -> Boolean): Boolean {
        val p = CompletableDeferred<Boolean>().also { done = it }
        return try { start() && withTimeoutOrNull(ms) { p.await() } == true } catch (_: SecurityException) { false }
    }

    fun disconnect() {
        byUser = true
        if (_state.value.demo) { stopDemo(); return }
        if (isOn) log("연결 끊음")
        session?.cancel(); val g = gatt
        if (isOn && g != null) scope.launch { withTimeoutOrNull(800) { write(Gauge.STOP) }; if (gatt === g) close() } else close()
        _state.value = GaugeState()
    }
    private fun close() { val g = gatt; gatt = null; bar = 0.0; done?.complete(false); try { g?.disconnect(); g?.close() } catch (_: Exception) {} }

    private val callback = object : BluetoothGattCallback() {
        private fun on(g: BluetoothGatt, f: () -> Unit) { scope.launch { if (g === gatt) f() } }
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) = on(g) {
            if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) opened?.complete(true)
            else if (isOn) { log("연결 끊김"); session?.cancel(); close(); _state.value = GaugeState() }
            else { opened?.complete(false); services?.complete(false); done?.complete(false) }
        }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = on(g) { services?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = on(g) { done?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = on(g) { done?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, v: ByteArray) { val b = v.copyOf(); on(g) { got(b) } }
        @Deprecated("API 32 이하")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { if (Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") c.value?.copyOf()?.let { b -> on(g) { got(b) } } }
    }
    private fun got(b: ByteArray) {
        val p = Gauge.read(b) ?: return
        bar = p.bar; gotAt = SystemClock.elapsedRealtime()
        if (p.battery != null && p.battery != _state.value.battery) _state.value = _state.value.copy(battery = p.battery)
    }

    // ---------- 센서 없이 체험 ----------
    private var demo: Job? = null
    private var demoFrom = 0L
    /** 체험 한 샷이 시작된 뒤 흐른 시간(초) */
    val demoTime get() = (SystemClock.elapsedRealtime() - demoFrom) / 1000.0
    fun startDemo() {
        session?.cancel(); look(false); close(); demo?.cancel()
        _state.value = GaugeState(Link.ON, demo = true); again()
        demo = scope.launch { while (isActive) { gotAt = SystemClock.elapsedRealtime(); bar = DemoShot.bar(demoTime); delay(50) } }
    }
    /** 다음 체험 샷을 처음부터 */
    fun again(skip: Double = 0.0) { demoFrom = SystemClock.elapsedRealtime() - (skip * 1000).toLong() }
    /** 체험 한 샷이 끝나면 시작을 누를 때까지 쉼 */
    fun pause() { demoFrom = Long.MAX_VALUE / 2 }
    private fun stopDemo() { demo?.cancel(); demo = null; bar = 0.0; byUser = false; _state.value = GaugeState() }
}

/** 체험용 한 샷: 5초 뒤 레버를 눌러 2bar로 뜸, 8bar까지 올렸다가 5bar로 줄이고 38초에 놓음 */
object DemoShot {
    private const val WAIT = 5.0
    private val PRESS = listOf(0.0 to 0.0, 2.0 to 2.1, 8.0 to 2.2, 12.0 to 8.4, 20.0 to 7.9, 31.0 to 5.2, 33.0 to 4.6, 35.0 to 0.0)
    private val DRIP = listOf(0.0 to 0.0, 9.0 to 0.0, 13.0 to 1.1, 22.0 to 1.5, 32.0 to 1.8, 35.0 to .25, 37.0 to 0.0)
    private fun at(l: List<Pair<Double, Double>>, t: Double): Double {
        if (t <= l.first().first) return l.first().second
        for (i in 1 until l.size) if (t <= l[i].first) { val (a, x) = l[i - 1]; val (b, y) = l[i]; val k = (t - a) / (b - a); return x + (y - x) * k * k * (3 - 2 * k) }
        return l.last().second
    }
    fun bar(t: Double) = at(PRESS, t - WAIT)
    private val cups = DoubleArray(400).also { var w = 0.0; for (i in it.indices) { w += at(DRIP, i * .1) * .1; it[i] = w } }
    /** 컵에 떨어진 커피(g). 모두 [out] 언저리 */
    fun cup(t: Double, out: Double): Double { val i = (t - WAIT) * 10; if (i <= 0) return 0.0; val a = i.toInt().coerceAtMost(398); val k = (i - a).coerceIn(0.0, 1.0); return (cups[a] + (cups[a + 1] - cups[a]) * k) / cups.last() * (out + .4) }
}
