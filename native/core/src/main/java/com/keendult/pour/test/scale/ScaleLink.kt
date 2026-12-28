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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

data class Found(val address: String, val name: String, val rssi: Int, val known: Boolean)

enum class Link { OFF, CONNECTING, ON }

data class ScaleState(
    val link: Link = Link.OFF,
    val label: String = "",
    val battery: Int? = null,
    val demo: Boolean = false,
    val searching: Boolean = false,
    /** 폰의 위치가 꺼져 있어 찾아도 안 보임 (안드로이드 11까지) */
    val placeOff: Boolean = false,
    val found: List<Found> = emptyList(),
    val message: String? = null,
    /** 컵 저울 (화면에 넘길 때만 채움) */
    val mug: ScaleState? = null,
    /** 기억한 저울을 지운 횟수. 저장소만 바뀌면 화면이 모르므로 같이 바꿈 */
    val forgot: Int = 0,
)

/** 저울 찾기 · 연결 · 무게 받기. 화면과 따로 살아 있어서 접고 펴도 연결이 그대로 */
@SuppressLint("MissingPermission")   // 부르는 쪽(화면)이 권한을 먼저 확인
class ScaleLink(private val ctx: Context, /** 서버 밑에 하나 더 두는 컵 저울. 저절로 연결하지 않음 */ private val cup: Boolean = false) {
    /** 같이 쓰는 다른 저울. 같은 기기를 두 번 연결하지 않게 */
    var other: ScaleLink? = null
    /** 연결했거나 연결 중인 기기 */
    val address get() = if (_state.value.demo) "demo" else if (_state.value.link == Link.OFF && !retrying) "" else target
    /** 같이 쓰는 압력센서 */
    var gauge: PressureLink? = null
    /** 앱 사용 로그에 적는 곳 */
    var log: (String) -> Unit = {}
    /** 의견 보내기용: 저울이 보낸 최근 30초 신호와 주변에서 보인 이름. 폰에 저장하지 않음 */
    private val packets = ArrayDeque<Pair<Long, ByteArray>>()
    private val heard = LinkedHashMap<String, String>()
    fun signals(): String {
        val now = SystemClock.elapsedRealtime()
        fun part(l: ScaleLink, t: String) = if (l.packets.isEmpty()) "" else "$t ${l.kind ?: ""}\n" + l.packets.toList().joinToString("\n") { (at, b) -> "-%.1f초 %s".format((now - at) / 1000.0, b.joinToString(" ") { "%02x".format(it) }) }
        val near = (heard + other?.heard.orEmpty()).values.distinct()
        return listOf(if (near.isEmpty()) "주변에 보인 이름 없음" else "주변에 보인 이름\n" + near.joinToString("\n"), part(this, "저울"), other?.let { part(it, "컵 저울") }.orEmpty()).filter { it.isNotEmpty() }.joinToString("\n\n").take(36_000)
    }
    private var name = ""
    private var retrying = false
    /** 영점을 보낸 시각(초) */
    var taredAt = -9.0; private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = ctx.getSharedPreferences("scale", Context.MODE_PRIVATE)
    private val adapter get() = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val _state = MutableStateFlow(ScaleState())
    val state = _state.asStateFlow()

    /** 가장 최근 무게(g). 화면은 [state] 대신 이걸 자주 읽음 */
    var raw = 0.0; private set
    /** 저울이 보낸 유량(g/s). 안 보내는 저울이면 null */
    var sentFlow: Double? = null; private set
    /** 마지막 무게를 받은 시각(초) */
    val rawAt get() = gotAt / 1000.0
    private var gotAt = 0L
    private var gotCount = 0

    private var gatt: BluetoothGatt? = null
    private var kind: Kind? = null
    private var cmd: BluetoothGattCharacteristic? = null
    private var session: Job? = null
    private var scanStop: Job? = null
    private var picking = false
    private var byUser = false
    private var target = ""
    private val seen = LinkedHashMap<String, Found>()
    private val io = Mutex()

    val isConnected get() = _state.value.link == Link.ON
    val bluetoothOn get() = adapter?.isEnabled == true

    /** 계속 무게를 보내 주는 저울이 2.5초 넘게 조용하면 신호가 끊긴 것으로 봄 */
    val live: Boolean
        get() = isConnected && gotCount > 0 && (kind !in STREAMING || SystemClock.elapsedRealtime() - gotAt < 2500)

    fun say(m: String) { if (cup) other?.say(m) else _state.update { it.copy(message = m) } }
    fun messageShown() = _state.update { it.copy(message = null) }

    // ---------- 기억한 저울 ----------
    fun known(): Map<String, String> =
        prefs.all.filterKeys { it.startsWith("dev:") }.map { it.key.substring(4) to (it.value as? String).orEmpty() }.toMap()

    fun forget(address: String) {
        prefs.edit { remove("dev:$address") }
        if (address in seen) gone[address] = SystemClock.elapsedRealtime() // 켜진 채로 지웠을 때만, 껐다 켤 때까지 다시 붙지 않음
        if (target == address) disconnect()
        seen[address]?.let { seen[address] = it.copy(known = false) }
        _state.update { it.copy(forgot = it.forgot + 1) }
        publish()
    }

    // ---------- 찾기 ----------
    private val scanCb = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) { scope.launch { onFound(r) } }
        override fun onScanFailed(errorCode: Int) { scope.launch { log("찾기 거절 $errorCode"); missed() } }
    }
    private var misses = 0
    private var again: Job? = null

    /** 폰이 찾기를 받아 주지 않음(오류 2 등은 폰 블루투스 쪽 사정). 간격을 늘려 가며 다시 해 보고, 사람이 고르는 중에 거듭 안 될 때만 알림 */
    private fun missed() {
        val pick = picking; val wait = longArrayOf(2000, 5000, 10_000, 20_000, 30_000)[misses.coerceAtMost(4)]; misses++
        stopScan()
        if (pick && misses == 3) say("블루투스 찾기를 시작하지 못하고 있어요 · 블루투스를 껐다 켜 주세요")
        again = scope.launch { delay(wait); again = null; if (picking) startScan(60_000) else if (active) autoConnect() }
    }

    /** 켜진 채로 지운 저울 → 마지막으로 보인 때. 15초 넘게 안 보이면 껐다 켠 것으로 보고 다시 붙음 */
    private val gone = HashMap<String, Long>()
    private fun stillGone(a: String): Boolean {
        val t = gone[a] ?: return false; val now = SystemClock.elapsedRealtime()
        if (now - t > 15_000) { gone -= a; return false }
        gone[a] = now; return true
    }
    /** 0.24까지는 지운 저울을 영영 막았음('no:'). 켜면 누구 저울이든 바로 붙어야 해서 없앰 (2026-12-23 사용자) */
    init { prefs.all.keys.filter { it.startsWith("no:") }.let { k -> if (k.isNotEmpty()) prefs.edit { k.forEach(::remove) } } }

    private fun onFound(r: ScanResult) {
        misses = 0
        val addr = r.device.address
        val left = stillGone(addr)
        r.scanRecord?.let { s -> s.deviceName }.let { it ?: r.device.name }?.takeIf { it.isNotBlank() }?.let { n -> if (addr in heard || heard.size < 60) heard[addr] = "${n.take(40)} (${r.rssi})" + r.scanRecord?.serviceUuids?.joinToString("") { " " + it.uuid.toString().removeSuffix("-0000-1000-8000-00805f9b34fb") }.orEmpty() }
        val known = known()
        val name = r.scanRecord?.deviceName ?: r.device.name ?: known[addr]
        val isKnown = addr in known || cup && prefs.contains("cup:$addr")
        if (addr == other?.address) return
        // 압력센서는 저울이 아님: 센서 쪽에 알려 줌
        if (Gauge.isGauge(name, r.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty())) { (gauge ?: other?.gauge)?.heard(addr); return }
        if (!isKnown && !looksLikeScale(name, r.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty())) return
        if (!picking) {
            if (_state.value.link != Link.OFF) return
            if (isKnown) { connect(addr, name.orEmpty(), quiet = true); return }
            // 처음 보는 저울: 이름이 저울인 것만 모아 두고, 기억한 저울이 안 보이면 가장 가까운(신호가 센) 것에 붙음
            if (cup || left || (skip[addr] ?: 0L) > SystemClock.elapsedRealtime() || !surelyScale(name, r.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty())) return
            near[addr] = Found(addr, name.orEmpty(), r.rssi, false)
            if (nearest?.isActive != true) nearest = scope.launch {
                delay(NEAR_MS); val best = near.values.maxByOrNull { it.rssi }; near.clear()
                if (best != null && !picking && searching() && _state.value.link == Link.OFF) connect(best.address, best.name, quiet = true)
            }
            return
        }
        seen[addr] = Found(addr, name?.ifEmpty { null } ?: addr, r.rssi, isKnown)
        publish()
    }

    private val near = LinkedHashMap<String, Found>()
    private var nearest: Job? = null
    /** 저절로 붙으려다 안 된 처음 보는 저울 → 다시 해 볼 시각. 연결을 놓친 것은 10초 뒤, 지원하지 않는 것은 앱을 다시 열 때 */
    private val skip = HashMap<String, Long>()
    private fun searching() = scanStop != null

    private fun publish() = _state.update { it.copy(found = seen.values.toList()) }

    /** 저울 고르기: 주변 저울을 목록으로 */
    fun startPicking() {
        picking = true; misses = 0; seen.clear()
        _state.update { it.copy(found = emptyList()) }
        startScan(60_000)
    }

    fun stopPicking() { picking = false; stopScan() }

    /** 저울이 켜져 있으면 저절로 연결. 기억한 저울이 먼저, 없으면 처음 보는 저울도 (2026-12-22 사용자) */
    /** 앱이 화면에 보이는 동안. 이때는 저울이 켜질 때까지 계속 찾음 */
    var active = false
    /** 처음 1분은 빠르게, 그 뒤로는 배터리를 아끼며 찾음 */
    private var calm = false
    fun wake() { active = true; byUser = false; skip.clear(); gone.clear(); calm = false; misses = 0; gauge?.wake(); autoConnect() }
    /** 화면에서 내려가면 찾기를 멈춤 (연결된 저울은 그대로) */
    fun rest() { active = false; gauge?.rest(); if (!picking) stopScan() }

    fun autoConnect() {
        if (cup || byUser || picking || _state.value.demo || _state.value.link != Link.OFF || !bluetoothOn) return
        startScan(60_000)
    }

    /** 찾는 동안 위치를 켜면 바로 새로 찾음 */
    private var place: Job? = null
    private fun waitPlace() {
        if (place != null) return
        place = scope.launch {
            while ((searching() || picking) && ctx.placeOff()) delay(1000)
            place = null
            if ((searching() || picking) && !ctx.placeOff()) { stopScan(); startScan(60_000) }
        }
    }

    private fun startScan(ms: Long) {
        val s = adapter?.bluetoothLeScanner ?: return
        again?.cancel(); again = null
        if (scanStop == null) {
            val set = ScanSettings.Builder().setScanMode(if (calm && !picking) ScanSettings.SCAN_MODE_BALANCED else ScanSettings.SCAN_MODE_LOW_LATENCY).build()
            try { s.startScan(null, set, scanCb) } catch (_: Exception) { say("블루투스를 켜 주세요"); return }
        }
        scanStop?.cancel()
        val off = ctx.placeOff(); _state.update { it.copy(searching = true, placeOff = off) }
        scanStop = scope.launch { delay(ms); scanStop = null; val more = active && !picking; stopScan(); if (more) { calm = true; autoConnect() } }
        if (off) waitPlace()   // 찾기를 시작한 뒤에 불러야 바로 끝나지 않음
    }

    fun stopScan() {
        scanStop?.cancel(); scanStop = null; again?.cancel(); again = null
        try { adapter?.bluetoothLeScanner?.stopScan(scanCb) } catch (_: Exception) {}
        _state.update { it.copy(searching = false) }
    }

    // ---------- 연결 ----------
    private var opened: CompletableDeferred<Boolean>? = null
    private var mtu: CompletableDeferred<Unit>? = null
    private var services: CompletableDeferred<Boolean>? = null
    private var pending: CompletableDeferred<Boolean>? = null

    fun connect(address: String, name: String, quiet: Boolean = false) {
        if (address == other?.address) { if (!quiet) say(if (cup) "아래 저울로 연결된 저울이에요 · 컵 밑 저울을 골라 주세요" else "컵 저울로 연결된 저울이에요"); return }
        if (_state.value.demo) stopDemo()
        stopPicking()
        session?.cancel(); closeGatt()
        byUser = false; retrying = false; target = address; this.name = name; log("연결 시도 $name")
        _state.update { it.copy(link = Link.CONNECTING, label = scaleShown(name).ifEmpty { "저울" }, battery = null) }
        session = scope.launch {
            var ok = false
            for (i in 0 until 3) {
                if (i > 0) delay(600)
                if (open(address)) { ok = true; break }
                closeGatt()
            }
            if (!ok) log("연결 못 함 $name")
            if (!ok && quiet) { if (address !in known()) skip[address] = SystemClock.elapsedRealtime() + 10_000; fail(null); delay(3000); autoConnect(); return@launch } // 저절로 붙다가 놓치면 다시 찾음
            if (!ok) { fail("연결하지 못했어요 · 저울이 켜져 있는지 봐 주세요"); return@launch }
            val err = setup(name)
            if (err != null) log("$err · " + gatt?.services?.joinToString(" ") { it.uuid.toString().take(8) }.orEmpty())
            if (err != null && quiet && address !in known()) { skip[address] = if (err.startsWith("지원하지")) Long.MAX_VALUE else SystemClock.elapsedRealtime() + 10_000; fail(null); delay(1000); autoConnect(); return@launch }
            if (err != null) { fail(err); return@launch }
            val first = quiet && address !in known()
            prefs.edit { putString(if (cup) "cup:$address" else "dev:$address", name) }; gone -= address
            _state.update { it.copy(link = Link.ON, label = scaleLabel(name, kind!!)) }; log("연결됨 $name · $kind")
            if (cup) say("컵 저울 ${_state.value.label} 연결됨") else if (first) say("${_state.value.label} 연결됨 · 다른 저울이면 오른쪽 위를 눌러 바꿔요")
            keepTalking()
        }
    }

    private fun fail(m: String?) {
        closeGatt()
        _state.update { it.copy(link = Link.OFF, label = "") }
        m?.let(::say)
    }

    private suspend fun open(address: String): Boolean {
        val dev = try { adapter?.getRemoteDevice(address) } catch (_: Exception) { null } ?: return false
        val wait = CompletableDeferred<Boolean>().also { opened = it }
        gatt = dev.connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE)
        if (withTimeoutOrNull(12_000) { wait.await() } != true) return false
        val g = gatt ?: return false
        delay(300)
        // 신호 크기를 키운 뒤 서비스 찾기 (기본 23이면 타임모어 닷 무게가 밀렸음 · 지금 앱 0.10과 같음)
        val m = CompletableDeferred<Unit>().also { mtu = it }
        if (g.requestMtu(247)) withTimeoutOrNull(1200) { m.await() }
        val s = CompletableDeferred<Boolean>().also { services = it }
        if (!g.discoverServices()) return false
        return withTimeoutOrNull(10_000) { s.await() } == true
    }

    /** 저울 종류 확인 → 무게 알림 켜기 → 시작 명령. 문제가 있으면 안내 글 */
    private suspend fun setup(name: String): String? {
        val g = gatt ?: return "연결이 끊겼어요"
        fun ch(s: UUID, c: UUID) = g.getService(s)?.getCharacteristic(c)
        fun has(s: UUID) = g.getService(s) != null
        val low = name.lowercase()
        val (k, notify, write) = when {
            // 통로 번호를 다른 기기도 쓰는 것은 이름까지 맞아야 함
            has(Gatt.DUO) && "timemore scale" in low -> Triple(Kind.DUO, ch(Gatt.DUO, Gatt.DUO_N), ch(Gatt.DUO, Gatt.DUO_W))
            has(Gatt.BRU) && "weighmybru" in low -> Triple(Kind.WEIGHMYBRU, ch(Gatt.BRU, Gatt.BRU_N), ch(Gatt.BRU, Gatt.BRU_W))
            has(Gatt.MYSCALE) && ("blackcoffee" in low || "my_scale" in low) -> Triple(Kind.MYSCALE, ch(Gatt.MYSCALE, uuid16(0xffb2)), ch(Gatt.MYSCALE, uuid16(0xffb1)))
            has(Gatt.ECLAIR) -> Triple(Kind.ECLAIR, ch(Gatt.ECLAIR, Gatt.ECLAIR_N), ch(Gatt.ECLAIR, Gatt.ECLAIR_W))
            has(Gatt.UMBRA) && ch(Gatt.UMBRA, Gatt.UMBRA_N) != null && "umbra" in low -> Triple(Kind.UMBRA, ch(Gatt.UMBRA, Gatt.UMBRA_N), ch(Gatt.UMBRA, Gatt.UMBRA_W))
            has(Gatt.BOOKOO) -> Triple(Kind.BOOKOO, ch(Gatt.BOOKOO, uuid16(0xff11)), ch(Gatt.BOOKOO, uuid16(0xff12)))
            has(Gatt.DIFLUID) || has(Gatt.DIFLUID_TI) -> {
                val s = if (has(Gatt.DIFLUID)) Gatt.DIFLUID else Gatt.DIFLUID_TI
                ch(s, uuid16(0xaa01)).let { Triple(Kind.DIFLUID, it, it) }
            }
            has(Gatt.ACAIA) -> Triple(Kind.ACAIA, ch(Gatt.ACAIA, Gatt.ACAIA_N), ch(Gatt.ACAIA, Gatt.ACAIA_W))
            has(Gatt.ACAIA_OLD) -> ch(Gatt.ACAIA_OLD, Gatt.ACAIA_OLD_C).let { Triple(Kind.ACAIA, it, it) }
            has(Gatt.FELICITA) -> ch(Gatt.FELICITA, uuid16(0xffe1)).let { Triple(Kind.FELICITA, it, it) }
            has(Gatt.JIMMY) -> Triple(Kind.JIMMY, ch(Gatt.JIMMY, Gatt.JIMMY_N), ch(Gatt.JIMMY, Gatt.JIMMY_W))
            ch(Gatt.FFF0, uuid16(0xfff4)) != null && (isManta(name) || ch(Gatt.FFF0, uuid16(0x36f5)) == null && ch(Gatt.FFF0, uuid16(0xfff1)) != null) ->
                Triple(Kind.MANTA, ch(Gatt.FFF0, uuid16(0xfff4)), ch(Gatt.FFF0, uuid16(0xfff1)))
            ch(Gatt.FFF0, uuid16(0xfff4)) != null -> Triple(Kind.DECENT, ch(Gatt.FFF0, uuid16(0xfff4)), ch(Gatt.FFF0, uuid16(0x36f5)))
            has(Gatt.FFF0) -> Triple(Kind.TIMEMORE, ch(Gatt.FFF0, uuid16(0xfff1)), ch(Gatt.FFF0, uuid16(0xfff2)))
            else -> return "지원하지 않는 저울이에요"
        }
        if (notify == null) return "지원하지 않는 저울이에요"
        kind = k; cmd = write; gotCount = 0; raw = 0.0; sentFlow = null
        g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
        if (!enableNotify(g, notify)) return "무게 신호를 켜지 못했어요 · 다시 연결해 주세요"
        val label = scaleLabel(name, k)
        when (k) {
            Kind.TIMEMORE -> if (label != "Eureka" && label != "Varia") {
                delay(400); send(Protocol.timemore(3, 6, 0))
                delay(200); send(Protocol.timemore(3, 8, 1, 0))
                delay(100); send(Protocol.timemore(2, 5))
            }
            Kind.DIFLUID -> { delay(300); send(Protocol.difluidCmd(3, 5)); delay(100); send(Protocol.difluidCmd(1, 0, 1)) } // 저울이 스스로 계속 보내게 (공식 규격)
            Kind.ACAIA -> { delay(300); send(Protocol.acaiaIdent); delay(300); send(Protocol.acaiaNotify) }
            Kind.DECENT -> { delay(300); send(Protocol.decentStart) }
            else -> Protocol.hello(k).forEach { delay(300); send(it, notify.takeIf { k == Kind.DUO }) }
        }
        return null
    }

    /** 무게를 달라고 해야 주는 저울 · 살아 있다고 알려야 하는 저울 */
    private suspend fun keepTalking() {
        scope.launch {
            val g = gatt
            delay(5000)
            if (g != null && g === gatt && isConnected && gotCount == 0) say("${_state.value.label}에 연결됐지만 무게를 못 읽었어요")
        }
        var n = 0
        val ask = Asker(gotCount)
        while (scope.isActive) {
            when (kind) {
                // 스스로 넉넉히 보내면 묻지 않고, 아니면 0.1초마다 물어봄
                Kind.DIFLUID -> {
                    val t = SystemClock.elapsedRealtime(); n++; val q = ask.next(gotCount)
                    if (n % 100 == 0) send(Protocol.difluidCmd(3, 5)) else if (q) send(Protocol.difluidCmd(3, 0))
                    delay((100 - (SystemClock.elapsedRealtime() - t)).coerceIn(10, 100))
                }
                Kind.ACAIA -> { delay(3000); send(Protocol.acaiaBeat) }
                else -> {
                    val k = kind ?: return; val l = Protocol.beat(k); if (l.isEmpty()) return
                    delay(2000); val at = if (k == Kind.DUO) gatt?.getService(Gatt.DUO)?.getCharacteristic(Gatt.DUO_N) else null
                    if (k == kind) l.forEach { send(it, at) }
                }
            }
        }
    }

    private suspend fun enableNotify(g: BluetoothGatt, c: BluetoothGattCharacteristic): Boolean = io.withLock {
        if (!g.setCharacteristicNotification(c, true)) return@withLock false
        val d = c.getDescriptor(CCCD) ?: return@withLock true
        val v = if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        await(3000) {
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, v) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") run { d.value = v; g.writeDescriptor(d) }
        }
    }

    /** 블루투스는 한 번에 하나씩만 쓸 수 있음. 저울이 답을 안 해도 1.5초 뒤엔 다음으로 */
    private suspend fun send(b: ByteArray, to: BluetoothGattCharacteristic? = null): Boolean = io.withLock {
        val g = gatt ?: return@withLock false
        val c = to ?: cmd ?: return@withLock false
        val canResp = c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0
        val canNo = c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0
        val t = if (kind in ANSWERS && canResp || !canNo) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        await(1500) {
            if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, b, t) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") run { c.writeType = t; c.value = b; g.writeCharacteristic(c) }
        }
    }

    private suspend fun await(ms: Long, start: () -> Boolean): Boolean {
        val p = CompletableDeferred<Boolean>().also { pending = it }
        val ok = try { start() } catch (_: Exception) { false }
        val r = ok && withTimeoutOrNull(ms) { p.await() } == true
        if (pending === p) pending = null
        return r
    }

    /** 저울이 영점 명령을 받을 수 있으면 보내고 true */
    fun tare(): Boolean {
        taredAt = SystemClock.elapsedRealtime() / 1000.0
        if (_state.value.demo) { demoZero(); return true }
        val k = kind ?: return false
        val cs = Protocol.tare(k, _state.value.label)
        if (cs.isEmpty() || cmd == null) return false
        scope.launch { cs.forEachIndexed { i, c -> if (i > 0) delay(200); send(c) } }
        return true
    }

    fun disconnect() {
        if (_state.value.link != Link.OFF) log("연결 끊음")
        byUser = true; retrying = false
        // 듀얼에서 아래 저울만 끊으면 컵 저울은 남겨 두고, 추출 중이 아니면 [promote]로 한 대 모드가 됨
        if (!cup && _state.value.demo) other?.disconnect()
        if (_state.value.demo) { stopDemo(); return }
        session?.cancel()
        try { gatt?.disconnect() } catch (_: Exception) {}
        closeGatt()
        _state.update { it.copy(link = Link.OFF, label = "", battery = null) }
    }

    private fun closeGatt() {
        val g = gatt; gatt = null; cmd = null; kind = null; pending?.complete(false); pending = null
        try { g?.close() } catch (_: Exception) {}
    }

    private fun onLost() {
        val label = _state.value.label; log("연결 끊김 $label")
        session?.cancel(); closeGatt()
        _state.update { it.copy(link = Link.OFF, label = "", battery = null) }
        if (byUser) return
        if (cup) { say("컵 저울 연결이 끊겼어요 · 다시 연결하는 중"); retry() }
        else { say("$label 연결이 끊겼어요 · 다시 찾는 중"); autoConnect() }
    }

    /** 쓰는 중에 끊긴 컵 저울: 5초 간격으로 6번까지 */
    private fun retry() {
        retrying = true
        session = scope.launch {
            for (i in 0 until 6) {
                if (i > 0) delay(5000)
                if (target == other?.address) break
                if (open(target) && setup(name) == null) {
                    retrying = false
                    _state.update { it.copy(link = Link.ON, label = scaleLabel(name, kind!!)) }
                    keepTalking(); return@launch
                }
                closeGatt()
            }
            retrying = false
            say("컵 저울에 다시 연결하지 못했어요 · 저울 이름을 눌러 다시 연결해 주세요")
        }
    }

    /** 아래 저울이 없어지고 컵 저울만 남음 → 남은 저울을 아래 저울로 삼아 한 대로 재는 모드로 (2026-12-23 사용자) */
    fun promote(): Boolean {
        val o = other ?: return false
        if (cup || picking || o.picking || _state.value.link != Link.OFF || !o.isConnected || _state.value.demo || o._state.value.demo) return false
        stopScan(); session?.cancel(); o.session?.cancel(); closeGatt(); byUser = false; retrying = false; o.retrying = false
        gatt = o.gatt; kind = o.kind; cmd = o.cmd; raw = o.raw; gotAt = o.gotAt; gotCount = o.gotCount; target = o.target; name = o.name
        val was = o._state.value
        sentFlow = null; o.sentFlow = null; o.gatt = null; o.kind = null; o.cmd = null; o.raw = 0.0; o.gotAt = 0; o.gotCount = 0; o.target = ""; o.name = ""; o._state.value = ScaleState()
        _state.update { it.copy(link = Link.ON, label = was.label, battery = was.battery) }
        prefs.edit { putString("dev:$target", name) }
        session = scope.launch { keepTalking() }
        say("${was.label} 한 대로 측정해요")
        return true
    }

    /** 반대로 골랐을 때: 연결은 그대로 두고 맡은 일만 바꿈 */
    fun swap(): Boolean {
        val o = other ?: return false
        if (!isConnected || !o.isConnected || _state.value.demo) return false
        session?.cancel(); o.session?.cancel()
        gatt = o.gatt.also { o.gatt = gatt }; kind = o.kind.also { o.kind = kind }; cmd = o.cmd.also { o.cmd = cmd }
        sentFlow = null; o.sentFlow = null; raw = o.raw.also { o.raw = raw }; gotAt = o.gotAt.also { o.gotAt = gotAt }; gotCount = o.gotCount.also { o.gotCount = gotCount }
        target = o.target.also { o.target = target }; name = o.name.also { o.name = name }
        val a = _state.value; val b = o._state.value
        _state.value = a.copy(label = b.label, battery = b.battery); o._state.value = b.copy(label = a.label, battery = a.battery)
        for (l in listOf(this, o)) { prefs.edit { putString(if (l.cup) "cup:${l.target}" else "dev:${l.target}", l.name) }; l.session = scope.launch { l.keepTalking() } }
        return true
    }
    /** 역할을 바꾼 뒤에도 신호가 제 저울로 가게 */
    private fun owner(g: BluetoothGatt) = if (g === gatt) this else other?.takeIf { g === it.gatt }

    private fun onBytes(g: BluetoothGatt, v: ByteArray) {
        val copy = v.copyOf()
        scope.launch {
            val o = owner(g); val k = o?.kind ?: return@launch
            val r = Protocol.parse(k, copy); val now = SystemClock.elapsedRealtime()
            o.packets += now to copy; while (o.packets.size > 400 || now - o.packets.first().first > 30_000) o.packets.removeFirst()
            r.weight?.let { o.raw = it; o.sentFlow = r.flow; o.gotCount++; o.gotAt = SystemClock.elapsedRealtime() }
            r.battery?.let { b -> if (o._state.value.battery != b) o._state.update { it.copy(battery = b) } }
        }
    }

    private val callback = object : BluetoothGattCallback() {
        private fun on(g: BluetoothGatt, f: ScaleLink.() -> Unit) { scope.launch { owner(g)?.f() } }

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) = on(g) {
            if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) opened?.complete(true)
            else if (_state.value.link == Link.ON) onLost()
            else { opened?.complete(false); services?.complete(false); pending?.complete(false) }
        }

        override fun onMtuChanged(g: BluetoothGatt, m: Int, status: Int) = on(g) { mtu?.complete(Unit) }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = on(g) { services?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = on(g) { pending?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = on(g) { pending?.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, v: ByteArray) = onBytes(g, v)

        @Deprecated("API 32 이하")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") c.value?.let { onBytes(g, it) }
        }
    }

    // ---------- 저울 없이 체험 ----------
    private var demo: Job? = null
    private var demoBase = 0.0
    private var demoFrom = 0.0
    /** 체험 저울이 흉내 낼 무게. 없으면 추출 */
    private var demoShape: ((Double) -> Double)? = null
    /** [keep]이면 잡아 둔 영점을 그대로 두고 흉내만 바꿈 */
    fun demoAs(keep: Boolean = false, f: ((Double) -> Double)?) { demoShape = f; demoFrom = SystemClock.elapsedRealtime() / 1000.0; if (!keep) demoBase = 0.0 }

    fun startDemo() {
        if (!cup) other?.disconnect()
        disconnect(); byUser = false; dripped = 0.0; dripTop = 0.0
        raw = 0.0; demoBase = 0.0; demoFrom = 0.0; gotCount = 1; kind = null; sentFlow = null
        _state.update { it.copy(link = Link.ON, label = if (cup) "체험 컵" else "체험 저울", demo = true, battery = null) }
        demo = scope.launch {
            val t0 = SystemClock.elapsedRealtime()
            while (isActive) { gotAt = SystemClock.elapsedRealtime(); val x = gotAt / 1000.0 - maxOf(t0 / 1000.0, demoFrom); raw = if (cup) drip(other?.raw ?: 0.0) else (demoShape?.invoke(x) ?: demoWeight(x)) - demoBase; delay(100) }
        }
    }

    private fun demoZero() { if (cup) { dripped = 0.0; dripTop = 0.0 } else demoBase += raw; raw = 0.0 }

    /** 체험 컵 저울: 아래 저울에 부은 물에서 가루가 머금은 만큼(30g) 빼고 천천히 떨어짐 */
    private var dripped = 0.0
    private var dripTop = 0.0
    private var dripZero = 0
    private fun drip(poured: Double): Double {
        if (poured < 1) { if (++dripZero > 10) { dripTop = 0.0; dripped = 0.0 } } else dripZero = 0
        dripTop = maxOf(dripTop, poured)
        dripped += maxOf(0.0, dripTop - 30 - dripped) * .009
        return dripped
    }

    private fun stopDemo() {
        demo?.cancel(); demo = null; raw = 0.0; gotCount = 0
        _state.update { it.copy(link = Link.OFF, label = "", demo = false) }
    }

    companion object {
        private val CCCD: UUID = uuid16(0x2902)
        /** 처음 보는 저울에 붙기 전에 기억한 저울을 기다리는 시간 */
        private const val NEAR_MS = 2500L
        /** 받았다는 답이 오는 쓰기로 보냄 */
        private val ANSWERS = setOf(Kind.BOOKOO, Kind.DUO, Kind.ECLAIR)
        private val STREAMING = setOf(Kind.BOOKOO, Kind.DIFLUID, Kind.TIMEMORE)

        /** 체험용 무게: 4초 뒤부터 다섯 번 나눠 250g을 붓고, 다 빠지면 드리퍼를 듦. 그다음 처음부터 */
        /** 소분 흉내: 트레이(120g)를 올리고, 담고, 들었다 다시 올리기를 9초마다 */
        fun demoPortion(time: Double, target: Double): Double {
            val x = time % 9; val g = target + listOf(.1, -.1, .2, 0.0)[(time / 9).toInt() % 4]
            return when { x < 1 -> 0.0; x < 2.2 -> 120.0; x < 5 -> 120 + g * (x - 2.2) / 2.8; x < 7.6 -> 120 + g; else -> 0.0 }
        }
        fun demoWeight(time: Double): Double {
            val t = time % 175.0 - 4
            if (t < 0) return 0.0
            val pours = listOf(0.0 to 45.0, 40.0 to 50.0, 65.0 to 55.0, 90.0 to 50.0, 112.0 to 50.0)
            var w = 0.0
            for ((at, g) in pours) w += (g * ((t - at) / 10.0)).coerceIn(0.0, g)
            return if (t > 158) 0.0 else w + if (w > 0) 0.05 * kotlin.math.sin(t * 7) else 0.0
        }
    }
}

/**
 * 0.1초마다 불러 무게를 물어볼지 정함. 1초마다 (온 것 − 물은 것)이 7번 이상이면 저울이 스스로 보내는 것이라 묻지 않고,
 * 스스로 오는 게 7번보다 적으면 다시 물음 (0.26은 '0.09초 조용하면'이라, 스스로 안 보내는 저울은 여전히 초당 5번이었음)
 */
class Asker(private var got: Int) {
    private var k = 0; private var asked = 0; private var auto = false
    fun next(now: Int): Boolean {
        if (++k % 10 == 0) { auto = now - got - asked >= 7; got = now; asked = 0 }
        if (!auto) asked++
        return !auto
    }
}
