package com.keendult.pour

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.widget.ArrayAdapter
import org.json.JSONArray
import org.json.JSONObject
import java.util.IdentityHashMap
import java.util.UUID

/** 웹 화면의 navigator.bluetooth 요청을 안드로이드 BLE로 처리 */
@SuppressLint("MissingPermission")
class Ble(private val act: MainActivity) {
    private val main = Handler(Looper.getMainLooper())
    private val prefs = act.getSharedPreferences("ble", Context.MODE_PRIVATE)
    private val adapter: BluetoothAdapter?
        get() = (act.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private val conns = HashMap<String, Conn>()

    fun handle(id: Int, m: String, a: JSONObject): Boolean {
        when (m) {
            "avail" -> act.ok(id, adapter?.isEnabled == true)
            "devices" -> act.ok(id, JSONArray().apply { allowed().forEach { (k, v) -> put(devJson(k, v)) } })
                .also { if (allowed().isNotEmpty()) act.dbg("기억한 기기 ${allowed().size}개") }
            "request" -> ready(id) { request(id, a) }
            "connect" -> ready(id) { conn(a.getString("d")).connect(id) }
            "disconnect" -> { conns[a.getString("d")]?.disconnect(); act.ok(id) }
            "services" -> withConn(id, a) { it.services(id, a.optStr("u")) }
            "chars" -> withConn(id, a) { it.chars(id, a.getString("s"), a.optStr("u")) }
            "notify" -> withConn(id, a) { it.notify(id, a.getString("k"), a.getBoolean("on")) }
            "read" -> withConn(id, a) { it.read(id, a.getString("k")) }
            "write" -> withConn(id, a) {
                it.write(id, a.getString("k"), Base64.decode(a.getString("b"), Base64.DEFAULT), a.optBoolean("r", true))
            }
            "watch" -> {
                val d = a.getString("d")
                if (a.getBoolean("on")) ready(id) {
                    watched[d] = 0L; updateScan(); act.ok(id)
                    act.dbg("${nameFor(d)} 신호 찾는 중")
                    // 3초 안에 신호가 안 잡혀도 저장한 주소로 연결해 보게 함
                    main.postDelayed({
                        if (watched[d] == 0L && watched.size == 1) { watched[d] = SystemClock.elapsedRealtime(); act.dbg("신호 없음 · 바로 연결 시도"); act.send(JSONObject().put("ev", "adv").put("d", d).put("rssi", 0)) }
                    }, 3000)
                }
                else { watched.remove(d); updateScan(); act.ok(id) }
            }
            "forget" -> {
                val d = a.getString("d"); conns.remove(d)?.disconnect()
                prefs.edit().remove("dev:$d").apply(); act.ok(id)
            }
            else -> return false
        }
        return true
    }

    private fun JSONObject.optStr(k: String): String? = if (isNull(k)) null else optString(k, "").ifEmpty { null }

    private fun withConn(id: Int, a: JSONObject, f: (Conn) -> Unit) {
        val c = conns[a.getString("d")]
        if (c == null || !c.connected) act.fail(id, "NetworkError", "GATT Server is disconnected.") else f(c)
    }

    private fun conn(addr: String) = conns.getOrPut(addr) { Conn(addr) }

    private fun allowed(): Map<String, String> =
        prefs.all.filterKeys { it.startsWith("dev:") }.map { it.key.substring(4) to (it.value as? String ?: "") }.toMap()

    private fun nameFor(addr: String) = prefs.getString("dev:$addr", null)?.ifEmpty { null } ?: addr

    private fun devJson(addr: String, name: String?) =
        JSONObject().put("id", addr).put("name", if (name.isNullOrEmpty()) JSONObject.NULL else name)

    /** 권한·블루투스 켜짐 확인 뒤 실행 */
    private fun ready(id: Int, f: () -> Unit) {
        act.withBlePerms { granted ->
            when {
                !granted -> act.fail(id, "NotAllowedError", "블루투스 권한이 없어요")
                adapter == null -> act.fail(id, "NotFoundError", "블루투스가 없는 기기예요")
                adapter?.isEnabled != true -> { act.askBtOn(); act.fail(id, "NotFoundError", "블루투스를 켜 주세요") }
                else -> f()
            }
        }
    }

    // ---------- 찾기 (고르기 창 · 신호 기다리기) ----------
    private val watched = HashMap<String, Long>()
    private var chooser: ((ScanResult) -> Unit)? = null
    private var scanning = false
    private val scanCb = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) {
            main.post { onScan(r) }
        }
        override fun onBatchScanResults(rs: MutableList<ScanResult>) { main.post { rs.forEach { onScan(it) } } }
    }

    private fun onScan(r: ScanResult) {
        chooser?.invoke(r)
        val addr = r.device.address
        val last = watched[addr] ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - last < 1000) return
        if (last == 0L) act.dbg("${nameFor(addr)} 신호 잡힘 · 연결 중")
        watched[addr] = now
        act.send(JSONObject().put("ev", "adv").put("d", addr).put("rssi", r.rssi))
    }

    private fun updateScan() {
        val need = chooser != null || watched.isNotEmpty()
        val sc = adapter?.bluetoothLeScanner ?: return
        try {
            // 0.8: 다른 기기(저울)와 연결돼 있으면 절전 검색 — 빠른 검색은 연결된 저울의 무게 신호를 늦춤. 고르기 창은 늘 빠르게
            val mode = if (chooser == null && conns.values.any { it.connected }) ScanSettings.SCAN_MODE_LOW_POWER else ScanSettings.SCAN_MODE_LOW_LATENCY
            if (need && scanning && mode != scanMode) { try { sc.stopScan(scanCb) } catch (_: Exception) {}; scanning = false }
            if (need && !scanning) {
                sc.startScan(null, ScanSettings.Builder().setScanMode(mode).build(), scanCb)
                scanning = true; scanMode = mode
            } else if (!need && scanning) {
                sc.stopScan(scanCb); scanning = false
            }
        } catch (_: Exception) { scanning = false }
    }

    private var scanMode = -99

    fun pause() { if (scanning) { try { adapter?.bluetoothLeScanner?.stopScan(scanCb) } catch (_: Exception) {}; scanning = false } }
    fun resume() { updateScan() }

    private fun nameOf(r: ScanResult): String? = r.scanRecord?.deviceName ?: try { r.device.name } catch (_: Exception) { null }

    private fun matches(r: ScanResult, f: JSONArray, all: Boolean): Boolean {
        if (all) return true
        val name = nameOf(r)
        val uu = r.scanRecord?.serviceUuids?.map { it.uuid.toString().lowercase() } ?: emptyList()
        for (i in 0 until f.length()) {
            val x = f.getJSONObject(i)
            val svcs = x.optJSONArray("services") ?: JSONArray()
            var ok = true
            for (j in 0 until svcs.length()) if (svcs.getString(j) !in uu) ok = false
            val np = x.optStr("namePrefix"); if (np != null && (name == null || !name.startsWith(np))) ok = false
            val nm = x.optStr("name"); if (nm != null && name != nm) ok = false
            if (svcs.length() == 0 && np == null && nm == null) ok = false
            if (ok) return true
        }
        return false
    }

    private fun request(id: Int, a: JSONObject) {
        val f = a.optJSONArray("f") ?: JSONArray()
        val all = a.optBoolean("all")
        val found = LinkedHashMap<String, Pair<String, Int>>()
        val labels = ArrayList<String>()
        val list = ArrayAdapter(act, android.R.layout.simple_list_item_1, labels)
        var done = false
        lateinit var dlg: AlertDialog
        fun finish() { chooser = null; updateScan() }
        dlg = AlertDialog.Builder(act)
            .setTitle("기기 고르기 · 찾는 중…")
            .setAdapter(list) { _, which ->
                val addr = found.keys.elementAt(which)
                val name = found[addr]!!.first
                done = true; finish()
                prefs.edit().putString("dev:$addr", name).apply()
                act.ok(id, devJson(addr, name))
            }
            .setNegativeButton("취소") { _, _ -> }
            .setOnDismissListener {
                if (!done) { done = true; finish(); act.fail(id, "NotFoundError", "User cancelled the requestDevice() chooser.") }
            }
            .create()
        chooser = { r ->
            if (matches(r, f, all)) {
                val addr = r.device.address
                val name = nameOf(r) ?: ""
                if (!(all && name.isEmpty())) {
                    val isNew = addr !in found
                    found[addr] = (name.ifEmpty { found[addr]?.first ?: "" }) to r.rssi
                    labels.clear()
                    found.forEach { (k, v) -> labels.add((v.first.ifEmpty { k }) + "   " + v.second + " dBm") }
                    list.notifyDataSetChanged()
                    if (isNew) dlg.setTitle("기기 고르기")
                }
            }
        }
        updateScan()
        dlg.show()
    }

    // ---------- 연결 ----------
    private class Op(val id: Int, val run: (BluetoothGatt) -> Boolean)

    inner class Conn(val addr: String) : BluetoothGattCallback() {
        var gatt: BluetoothGatt? = null
        var connected = false
        private var connId: Int? = null
        private var tries = 0
        private val svcs = HashMap<String, BluetoothGattService>()
        private val chs = HashMap<String, BluetoothGattCharacteristic>()
        private val keyOf = IdentityHashMap<BluetoothGattCharacteristic, String>()
        private val q = ArrayDeque<Op>()
        private var cur: Op? = null

        fun connect(id: Int) {
            if (connected && gatt != null) { act.ok(id); return }
            connId?.let { act.fail(it, "NetworkError", "새 연결 요청") }
            connId = id
            tries = 0
            open()
            main.postDelayed({ if (connId == id) { act.fail(id, "NetworkError", "연결 시간이 지났어요"); connId = null; drop(false) } }, 15000)
        }

        private fun open() {
            try { gatt?.close() } catch (_: Exception) {}
            gatt = adapter!!.getRemoteDevice(addr).connectGatt(act, false, this, BluetoothDevice.TRANSPORT_LE)
        }

        fun disconnect() {
            val g = gatt ?: return
            try { g.disconnect() } catch (_: Exception) {}
            drop(true)
        }

        private fun drop(event: Boolean) {
            val was = connected
            connected = false
            connId?.let { act.fail(it, "NetworkError", "연결하지 못했어요") }; connId = null
            cur?.let { act.fail(it.id, "NetworkError", "연결이 끊겼어요") }; cur = null
            while (q.isNotEmpty()) act.fail(q.removeFirst().id, "NetworkError", "연결이 끊겼어요")
            try { gatt?.close() } catch (_: Exception) {}
            gatt = null; svcs.clear(); chs.clear(); keyOf.clear()
            if (was && event) act.send(JSONObject().put("ev", "disc").put("d", addr))
            if (was) updateScan()   // 0.8: 연결이 없어지면 다시 빠른 검색
        }

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) {
            main.post {
                if (g !== gatt) return@post
                if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    // 0.10: 공식 타임모어 앱처럼 신호 크기(MTU)를 키운 뒤 서비스 찾기 (기본 23이면 닷 무게가 0.5~5초 밀렸음)
                    mtuDone = false
                    main.postDelayed({
                        if (g !== gatt) return@postDelayed
                        val ok = try { g.requestMtu(247) } catch (_: Exception) { false }
                        if (!ok) discover(g, 0) else main.postDelayed({ discover(g, 0) }, 1200)
                    }, 300)
                } else if (connId != null && !connected && tries < 2) {
                    tries++
                    act.dbg("연결 실패(오류 $status) · 다시 시도")
                    try { g.close() } catch (_: Exception) {}
                    gatt = null
                    main.postDelayed({ if (connId != null && gatt == null) open() }, 600)
                } else {
                    if (connId != null) act.dbg("연결 실패(오류 $status)") else if (connected) act.dbg("${nameFor(addr)} 연결 끊김")
                    drop(true)
                }
            }
        }

        private var mtuDone = false
        private fun discover(g: BluetoothGatt, mtu: Int) {
            if (g !== gatt || mtuDone) return
            mtuDone = true
            act.send(JSONObject().put("ev", "mtu").put("d", addr).put("v", mtu))
            try { g.discoverServices() } catch (_: Exception) { drop(true) }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            main.post { discover(g, if (status == BluetoothGatt.GATT_SUCCESS) mtu else 0) }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            main.post {
                if (g !== gatt) return@post
                if (status != BluetoothGatt.GATT_SUCCESS) { drop(true); return@post }
                svcs.clear(); chs.clear(); keyOf.clear()
                g.services.forEachIndexed { i, s ->
                    svcs["s$i"] = s
                    s.characteristics.forEachIndexed { j, c -> val k = "c${i}_$j"; chs[k] = c; keyOf[c] = k }
                }
                connected = true
                act.dbg("${nameFor(addr)} 연결됨")
                // 0.8: Pour 워치(c0ffee01 서비스)는 보통 속도, 저울만 빠른 연결 — 둘 다 빠르면 저울 무게가 밀림
                val isWatch = g.services.any { it.uuid.toString().startsWith("c0ffee01") }
                try { g.requestConnectionPriority(if (isWatch) BluetoothGatt.CONNECTION_PRIORITY_BALANCED else BluetoothGatt.CONNECTION_PRIORITY_HIGH) } catch (_: Exception) {}
                connId?.let { act.ok(it) }; connId = null
                updateScan()
            }
        }

        fun services(id: Int, u: String?) {
            val arr = JSONArray()
            svcs.entries.sortedBy { it.key.substring(1).toInt() }.forEach { (k, s) ->
                if (s.type == BluetoothGattService.SERVICE_TYPE_PRIMARY && (u == null || s.uuid.toString() == u))
                    arr.put(JSONObject().put("k", k).put("u", s.uuid.toString()))
            }
            act.ok(id, arr)
        }

        fun chars(id: Int, sk: String, u: String?) {
            val s = svcs[sk] ?: return act.fail(id, "InvalidStateError", "서비스가 없어요")
            val arr = JSONArray()
            s.characteristics.forEach { c ->
                if (u != null && c.uuid.toString() != u) return@forEach
                val p = c.properties
                arr.put(JSONObject().put("k", keyOf[c]).put("u", c.uuid.toString()).put("p", JSONObject()
                    .put("read", p and BluetoothGattCharacteristic.PROPERTY_READ != 0)
                    .put("write", p and BluetoothGattCharacteristic.PROPERTY_WRITE != 0)
                    .put("wnr", p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0)
                    .put("notify", p and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0)
                    .put("indicate", p and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0)))
            }
            act.ok(id, arr)
        }

        private fun ch(id: Int, k: String): BluetoothGattCharacteristic? =
            chs[k] ?: run { act.fail(id, "InvalidStateError", "특성이 없어요"); null }

        fun notify(id: Int, k: String, on: Boolean) {
            val c = ch(id, k) ?: return
            enqueue(Op(id) { g ->
                if (!g.setCharacteristicNotification(c, on)) return@Op false
                val d = c.getDescriptor(CCCD)
                if (d == null) { main.post { done(null) }; return@Op true }
                val v = when {
                    !on -> BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                    c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0 -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    else -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                }
                if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, v) == BluetoothStatusCodes.SUCCESS
                else @Suppress("DEPRECATION") run { d.value = v; g.writeDescriptor(d) }
            })
        }

        fun read(id: Int, k: String) {
            val c = ch(id, k) ?: return
            enqueue(Op(id) { g -> g.readCharacteristic(c) })
        }

        fun write(id: Int, k: String, v: ByteArray, resp: Boolean) {
            val c = ch(id, k) ?: return
            val t = if (resp) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            enqueue(Op(id) { g ->
                if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, v, t) == BluetoothStatusCodes.SUCCESS
                else @Suppress("DEPRECATION") run { c.writeType = t; c.value = v; g.writeCharacteristic(c) }
            })
        }

        private fun enqueue(op: Op) { q.addLast(op); next() }

        private fun next() {
            if (cur != null) return
            val op = q.removeFirstOrNull() ?: return
            val g = gatt
            if (g == null || !connected) { act.fail(op.id, "NetworkError", "GATT Server is disconnected."); next(); return }
            cur = op
            val started = try { op.run(g) } catch (_: Exception) { false }
            if (!started) { cur = null; act.fail(op.id, "NetworkError", "GATT operation failed"); main.post { next() }; return }
            main.postDelayed({ if (cur === op) done("시간이 지났어요") }, 5000)
        }

        private fun done(error: String?, v: Any? = null) {
            val op = cur ?: return
            cur = null
            if (error == null) act.ok(op.id, v) else act.fail(op.id, "NetworkError", error)
            next()
        }

        private fun st(status: Int) = if (status == BluetoothGatt.GATT_SUCCESS) null else "GATT 오류 $status"

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            main.post { if (g === gatt) done(st(status)) }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            main.post { if (g === gatt) done(st(status)) }
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, v: ByteArray, status: Int) {
            main.post { if (g === gatt) done(st(status), b64(v)) }
        }

        @Deprecated("API 32 이하")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT >= 33) return
            @Suppress("DEPRECATION") val v = c.value ?: ByteArray(0)
            main.post { if (g === gatt) done(st(status), b64(v)) }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, v: ByteArray) {
            changed(g, c, v)
        }

        @Deprecated("API 32 이하")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= 33) return
            @Suppress("DEPRECATION") changed(g, c, c.value ?: ByteArray(0))
        }

        private fun changed(g: BluetoothGatt, c: BluetoothGattCharacteristic, v: ByteArray) {
            val copy = v.copyOf()
            main.post {
                if (g !== gatt) return@post
                val k = keyOf[c] ?: return@post
                act.send(JSONObject().put("ev", "val").put("d", addr).put("k", k).put("b", b64(copy)))
            }
        }
    }

    fun closeAll() { conns.values.forEach { it.disconnect() }; pause() }

    companion object {
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        fun b64(v: ByteArray): String = Base64.encodeToString(v, Base64.NO_WRAP)
    }
}
