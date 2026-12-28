package com.keendult.pour.test.roasting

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
import com.keendult.pour.test.scale.Link
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** 로스터와 말하는 통로. 진짜([RoasterLink])와 연습용([FakeRoaster])이 같은 모양 */
interface Wire {
    val link: Link; val label: String; val fail: String
    val demo: Boolean get() = false
    /** 초. 연습에서는 빨리 흐름 */
    val clock: Double
    var got: (Reading) -> Unit
    fun connect(); fun close()
    fun ready(plan: RoastPlan)
    fun heat(v: Int); fun fan(v: Int)
}

/** 로스터 블루투스. 볶는 중([keep])에 끊기면 스스로 다시 붙음. 화력과 팬은 마지막 값만 보내고, 화력 끄기를 가장 먼저 보냄 */
@SuppressLint("MissingPermission")   // 부르는 쪽(화면)이 권한을 먼저 확인
class RoasterLink(private val ctx: Context, private val scope: CoroutineScope, private val log: (String) -> Unit, private val keep: () -> Boolean) : Wire {
    override var link = Link.OFF; private set
    override var fail = ""; private set
    private var kind: RoasterKind = ROASTERS[0]
    override val label get() = kind.label
    override val clock get() = SystemClock.elapsedRealtime() / 1000.0
    override var got: (Reading) -> Unit = {}
    private val adapter get() = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private var gatt: BluetoothGatt? = null; private var job: Job? = null; private var talk: Job? = null
    private var opened: CompletableDeferred<Boolean>? = null; private var services: CompletableDeferred<Boolean>? = null; private var done: CompletableDeferred<Boolean>? = null
    private var address: String? = null; private val lines = Lines(); private var heardAt = 0.0
    private var heat: Int? = null; private var fan: Int? = null; private val words = ArrayDeque<String>()

    override fun connect() {
        if (link != Link.OFF) return
        if (adapter?.isEnabled != true) { fail = "blue"; return }
        link = Link.CONNECTING; fail = ""; job?.cancel()
        job = scope.launch {
            val a = find(); if (a == null) { fail = "none"; link = Link.OFF; log("로스터를 못 찾음"); return@launch }
            address = a; if (!attach(a, 3)) { fail = "open"; link = Link.OFF; log("로스터 연결 못 함") }
        }
    }
    private suspend fun find(): String? {
        val seen = CompletableDeferred<Pair<String, RoasterKind>>(); val s = adapter?.bluetoothLeScanner ?: return null
        val cb = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) { val n = r.scanRecord?.deviceName ?: r.device.name; ROASTERS.find { it.isMine(n) }?.let { seen.complete(r.device.address to it) } }
        }
        return try {
            s.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb)
            try { withTimeoutOrNull(12_000) { seen.await() } } finally { s.stopScan(cb) }?.let { kind = it.second; it.first }
        } catch (_: SecurityException) { null } catch (_: IllegalStateException) { null }
    }
    private suspend fun attach(a: String, tries: Int): Boolean {
        repeat(tries) { i ->
            if (i > 0) delay(600)
            if (open(a)) { link = Link.ON; heardAt = clock; log("로스터 연결됨"); words.addAll(kind.hello); chat(); return true }
            shut()
        }
        return false
    }
    private suspend fun open(a: String): Boolean {
        val dev = try { adapter?.getRemoteDevice(a) } catch (_: IllegalArgumentException) { null } ?: return false
        lines.clear(); val o = CompletableDeferred<Boolean>().also { opened = it }
        gatt = try { dev.connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE) } catch (_: SecurityException) { null }
        if (withTimeoutOrNull(10_000) { o.await() } != true) return false
        val g = gatt ?: return false; delay(300)
        val s = CompletableDeferred<Boolean>().also { services = it }
        if (!g.discoverServices() || withTimeoutOrNull(10_000) { s.await() } != true) return false
        val sv = g.getService(kind.service) ?: return false; val n = sv.getCharacteristic(kind.notify) ?: return false
        if (sv.getCharacteristic(kind.write) == null || !g.setCharacteristicNotification(n, true)) return false
        val d = n.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")) ?: return true
        return wait(3000) {
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") run { d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(d) }
        }
    }

    /** 한 번에 하나씩 보냄. 못 보낸 화력·팬은 남겨 두었다 다시 */
    private fun chat() {
        talk?.cancel()
        talk = scope.launch {
            var asked = 0.0
            while (isActive && link == Link.ON) {
                val h = heat; val f = fan
                when {
                    h == 0 -> if (say(kind.heat(0)) && heat == 0) heat = null
                    f != null -> if (say(kind.fan(f)) && fan == f) fan = null
                    h != null -> if (say(kind.heat(h)) && heat == h) heat = null
                    words.isNotEmpty() -> { if (say(words.first())) words.removeFirst() }
                    clock - heardAt > 1.5 && clock - asked > 1 -> { asked = clock; say(kind.poll) }
                    else -> delay(60)
                }
                delay(40)
            }
        }
    }
    private suspend fun say(line: String): Boolean {
        val g = gatt ?: return false; val c = g.getService(kind.service)?.getCharacteristic(kind.write) ?: return false; val b = (line + "\n").toByteArray()
        return wait(1500) {
            if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, b, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") run { c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; c.value = b; g.writeCharacteristic(c) }
        }
    }
    private suspend fun wait(ms: Long, start: () -> Boolean): Boolean {
        val p = CompletableDeferred<Boolean>().also { done = it }
        return try { start() && withTimeoutOrNull(ms) { p.await() } == true } catch (_: SecurityException) { false }
    }
    override fun ready(plan: RoastPlan) { words.addAll(kind.ready) }
    override fun heat(v: Int) { heat = v }
    override fun fan(v: Int) { fan = v }

    override fun close() { job?.cancel(); job = null; address = null; if (link == Link.ON) log("로스터 연결 끊음"); shut(); link = Link.OFF; fail = "" }
    private fun shut() { talk?.cancel(); val g = gatt; gatt = null; done?.complete(false); try { g?.disconnect(); g?.close() } catch (_: SecurityException) {} }
    private fun broke() {
        log("로스터 연결 끊김"); shut(); link = Link.OFF; val a = address
        if (a != null && keep()) { link = Link.CONNECTING; job?.cancel(); job = scope.launch { while (isActive && keep()) { if (attach(a, 1)) return@launch; delay(700) }; link = Link.OFF; fail = "open" } }
        else fail = "cut"
    }

    private val callback = object : BluetoothGattCallback() {
        private fun on(g: BluetoothGatt, f: () -> Unit) { scope.launch { if (g === gatt) f() } }
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) = on(g) {
            if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) opened?.complete(true)
            else if (link == Link.ON) broke() else { opened?.complete(false); services?.complete(false); done?.complete(false) }
        }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = on(g) { services?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = on(g) { done?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = on(g) { done?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, v: ByteArray) { val b = v.copyOf(); on(g) { hear(b) } }
        @Deprecated("API 32 이하")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { if (Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") c.value?.copyOf()?.let { b -> on(g) { hear(b) } } }
    }
    /** 밀려 있던 신호가 한꺼번에 오면 마지막 것만 쓰도록 줄마다 넘김 (조절기가 같은 초는 한 번만 씀) */
    private fun hear(b: ByteArray) { for (l in lines.feed(b)) kind.read(l)?.let { heardAt = clock; got(it) } }
}

/** 로스터 없이 해 보기. 계획과 조금 다르게 데워지는 가짜 Buu를 [speed]배로 돌림 */
class FakeRoaster(private val scope: CoroutineScope, private val speed: Int = 8) : Wire {
    override var link = Link.OFF; private set
    override val label = "연습용 Buu"; override val fail = ""; override val demo = true
    override var got: (Reading) -> Unit = {}
    override var clock = 100.0; private set
    private var s: HeatState? = null; private var heat = 0; private var fan = 0; private var job: Job? = null
    override fun connect() { link = Link.ON; job?.cancel(); job = scope.launch { while (isActive) { tick(); delay(1000L / speed) } } }
    override fun close() { job?.cancel(); link = Link.OFF }
    override fun ready(plan: RoastPlan) { val p = plan.spec; s = HeatState(p.copy(hA = p.hA * .95, wpp = p.wpp * 1.03, tau = p.tau * 1.05), ROOM, plan.g, ROOM + 5, ROOM, ROOM, .108) }
    override fun heat(v: Int) { heat = v }
    override fun fan(v: Int) { fan = v }
    /** 1초 */
    fun tick() { clock += 1; val m = s; repeat(4) { m?.step(heat.toDouble(), fan.toDouble()) }; got(Reading(r(m?.air ?: ROOM), r(m?.probe ?: ROOM), heat, fan)) }
    private fun r(v: Double) = Math.round(v * 100) / 100.0
    private companion object { const val ROOM = 26.0 }
}
