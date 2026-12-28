package com.keendult.pour.test

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.CUP_L
import com.keendult.pour.test.data.CupStage
import com.keendult.pour.test.data.Cupping
import com.keendult.pour.test.data.Sample
import com.keendult.pour.test.data.autoGap
import com.keendult.pour.test.data.cuppingFrom
import com.keendult.pour.test.data.toJson
import com.keendult.pour.test.scale.CupScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 떠오르는 창. [i] = 샘플 번호 */
data class CupSheet(val kind: String, val i: Int = 0)
data class CupWeight(val value: Double = 0.0, val filling: Boolean = false, val alive: Boolean = false)

/** 커핑. 진행 중인 것은 파일에 바로 적어 앱이 꺼져도 이어짐. 시간은 폰 시계로 재서 나갔다 와도 맞음 */
class CuppingViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private val file = File(app.filesDir, "cupping.json")
    private val disk = Mutex()
    val flavors get() = pour.flavors

    /** 준비 중이거나 진행 중인 커핑. null = 아직 읽는 중 */
    var now by mutableStateOf<Cupping?>(null); private set
    var saved by mutableStateOf<List<Cupping>>(emptyList()); private set
    /** 진행 화면이 열려 있음 */
    var open by mutableStateOf(false); private set
    var history by mutableStateOf(false)
    /** 열어 본 지난 커핑 */
    var view by mutableStateOf<String?>(null)
    var sheet by mutableStateOf<CupSheet?>(null); private set
    var from by mutableStateOf<Rect?>(null); private set
    var weight by mutableStateOf(CupWeight()); private set
    /** 화면을 다시 그릴 시각 (1/4초마다) */
    var clock by mutableLongStateOf(wall()); private set
    var buzz by mutableIntStateOf(0); private set
    /** 손으로 고른 샘플. -1 = 시간에 따라 저절로 */
    var picked by mutableIntStateOf(-1); private set
    /** 단계 줄을 눌러 미리 보는 단계. 다음 단계가 되면 풀림 */
    var peek by mutableStateOf<CupStage?>(null); private set

    private var session = Any()
    private var seen: List<CupStage> = emptyList()
    private val meter = CupScale(::touched, ::done)
    private var demoKey: Any? = null

    init {
        viewModelScope.launch {
            val c = kotlinx.coroutines.withContext(Dispatchers.IO) { try { cuppingFrom(JSONObject(file.readText())) } catch (_: Exception) { null } }
            if (now == null) now = c ?: fresh()
        }
        viewModelScope.launch { pour.backup.load(); pour.backup.rev.collect { read() } }
    }
    private suspend fun read() { saved = pour.backup.book { o -> (o.optJSONArray("cuppings") ?: JSONArray()).let { a -> List(a.length()) { a.optJSONObject(it) }.filterNotNull().mapNotNull(::cuppingFrom) } }.sortedByDescending { it.date } }

    private fun blank() = Sample(grinder = prefs.getString("grinder", "").orEmpty())
    private fun fresh(): Cupping {
        val n = prefs.getInt("cupCups", 1); val t = wall()
        return Cupping("c$t", t, n, prefs.getInt("cupWater", 150), samples = List(3) { blank() }, pro = prefs.getBoolean("cupPro", true)).spread(autoGap(3, n))
    }
    fun set(f: (Cupping) -> Cupping) { val c = now ?: return; val n = f(c); if (n != c) { now = n; keep(n) } }
    private fun keep(c: Cupping?) {
        IO.launch { disk.withLock { if (c != null && c !== now && now != null) return@withLock; if (c == null) file.delete() else { val tmp = File(file.path + ".tmp"); tmp.writeText(c.toJson().toString()); if (!tmp.renameTo(file)) { tmp.copyTo(file, true); tmp.delete() } } } }
    }
    fun say(s: String) = pour.scale.say(s)

    // ---------- 준비 ----------
    fun show(s: CupSheet, at: Rect?) { from = at; sheet = s }
    fun closeSheet() { sheet = null }
    fun add() = set { it.add(blank().copy(grinder = it.samples.last().grinder)) }
    fun drop(i: Int) { sheet = null; set { it.drop(i) } }
    fun bean(i: Int, id: String?) = set { it.edit(i) { x -> x.copy(beanId = id, name = pour.shelf.bean(id)?.label?.take(40) ?: if (x.beanId != null) "" else x.name) } }
    /** 직접 볶은 원두들을 나란히. 하던 커핑이 있으면 그대로 두고 false */
    fun line(ids: List<String>): Boolean {
        val c = now ?: return false; if (c.step != Cupping.SETUP) return false
        val l = ids.mapNotNull { pour.shelf.bean(it) }.take(CUP_L.length); if (l.isEmpty()) return false
        history = false; view = null; val g = c.samples.first(); val n = fresh(); set { n.copy(samples = l.map { b -> Sample(b.label.take(40), b.id, g.grinder, g.setting) }).spread(autoGap(l.size, n.cups)) }; return true
    }
    fun name(i: Int, s: String) = set { it.edit(i) { x -> if (s.take(40) == x.name) x else x.copy(name = s.take(40), beanId = null) } }
    fun grind(i: Int, g: String, s: String) { set { it.edit(i) { x -> x.copy(grinder = g.trim(), setting = s.trim()) } }; if (g.isNotBlank()) prefs.edit { putString("grinder", g.trim()) } }

    fun start() {
        prefs.edit { putInt("cupCups", now?.cups ?: 1); putInt("cupWater", now?.water ?: 150); putBoolean("cupPro", now?.pro ?: true) }
        val t = wall()
        set { val c = it.copy(at = t, t0 = null, g = emptyList(), wa = emptyList(), pt = emptyList(), k = 0); if (pour.scale.isConnected) c.copy(step = Cupping.DOSE, sc = "dose", dry0 = null) else c.copy(step = Cupping.DRY, sc = null, dry0 = t) }
        resume()
    }
    /** 진행 중인 커핑 화면 열기 */
    fun resume() {
        val mine = Any(); session = mine; open = true; pour.brewing = true; picked = -1; peek = null; seen = emptyList(); meter.reset(); demoKey = null; step()
        viewModelScope.launch { while (session === mine) { step(); delay(33) } }
    }
    /** 화면만 닫음. 커핑은 이어짐 */
    fun leave() { session = Any(); open = false; sheet = null; pour.brewing = false; pour.scale.demoAs(f = null) }
    override fun onCleared() { if (open) { pour.brewing = false; pour.scale.demoAs(f = null) } }
    fun discard() { leave(); val f = fresh().let { f -> now?.let { f.copy(cups = it.cups, water = it.water, pro = it.pro, samples = it.samples.map { x -> Sample(x.name, x.beanId, x.grinder, x.setting) }, off = it.off) } ?: f }; now = f; keep(f); say("이번 커핑을 버렸어요") }

    // ---------- 진행 ----------
    fun pour() { startClock(false) }
    private fun startClock(auto: Boolean) {
        val t = wall(); set { it.copy(step = Cupping.RUN, t0 = t, sc = if (auto) it.sc else null) }; seen = emptyList(); buzz++
        say(if (auto) "물이 닿아 시작했어요" else "시작했어요")
    }
    fun minutes(c: Cupping, at: Long = clock) = c.t0?.let { minOf(c.endMin, (at - it) / 60000.0) } ?: -1.0
    fun stages(c: Cupping) = minutes(c).let { m -> c.samples.indices.map { if (c.t0 == null) CupStage.POUR else CupStage.at(c.min(it, m)) } }
    fun pick(i: Int) { picked = i }
    fun peek(s: CupStage?) { peek = s; picked = -1 }

    private fun step() {
        val c = now ?: return; val t = wall(); val link = pour.scale; val live = link.live && link.isConnected
        if (t - clock >= 250 || t < clock) clock = t
        demo(c)
        if (c.sc != null) {
            if (live) meter.tick(SystemClock.elapsedRealtime() / 1000.0, link.raw, target(c), c.sc == "dose") else meter.lost()
            val w = CupWeight(meter.value, meter.filling, live); if (w != weight) weight = w
        }
        if (c.t0 != null && c.step == Cupping.RUN) {
            val s = stages(c)
            if (seen.size == s.size) s.forEachIndexed { i, x -> if (x != seen[i] && x > seen[i]) { peek = null; buzz++; say("${CUP_L[i]} ${if (x == CupStage.CRUST) "물 붓기" else x.title}"); if (picked == i) picked = -1 } }
            seen = s
        }
    }
    fun target(c: Cupping) = if (c.sc == "dose") c.dose else c.water.toDouble()
    private fun demo(c: Cupping) {
        if (!pour.scale.state.value.demo) { demoKey = null; return }
        val key = c.sc to c.k; if (key == demoKey) return; demoKey = key
        val wait = if (c.sc != "water") 1.0 else if (c.t0 == null) 5.0 else if (c.slot.second > 0) .6 else maxOf(.6, (c.off.getOrElse(c.slot.first) { 0 } - 2.6) - (wall() - c.t0) / 1000.0)
        val g = target(c) + listOf(.1, -.1, .2)[c.k % 3]
        pour.scale.demoAs { if (c.sc == null) 0.0 else CupScale.demo(it, g, wait) }
    }
    /** 잔에 물이 처음 닿음. 첫 물이면 시간이 시작됨 */
    private fun touched() {
        var c = now ?: return; if (c.sc != "water") return; val (i, n) = c.slot; if (c.cell("pt", i, n) != null) return
        if (c.t0 == null) { startClock(true); c = now!! }
        val sec = Math.round((wall() - c.t0!!) / 100.0) / 10.0
        set { x -> x.put("pt", i, n, sec).let { if (n == 0) it.copy(off = it.off.mapIndexed { j, o -> if (j == i) Math.round(sec).toInt() else o }) else it } }
    }
    private fun done(g: Double) { val c = now ?: return; val (i, n) = c.slot; val f = c.sc ?: return; buzz++; set { it.put(if (f == "dose") "g" else "wa", i, n, g) }; advance() }
    private fun advance() {
        val c = now ?: return; val last = c.k + 1 >= c.slots
        if (!last) { set { it.copy(k = it.k + 1) }; return }
        if (c.sc == "dose") { set { it.copy(step = Cupping.DRY, sc = "water", k = 0, dry0 = wall()) }; say("가루를 다 담았어요") }
        else { set { if (it.t0 == null) it.copy(sc = null, step = Cupping.RUN, t0 = wall()) else it.copy(sc = null) }; say("다 부었어요") }
    }
    /** 담는 중이면 이 잔을 처음부터, 아니면 앞 잔으로 */
    fun previous() {
        val c = now ?: return; val f = if (c.sc == "dose") "g" else "wa"
        if (meter.filling) { meter.again(); if (f == "wa") set { it.put("pt", it.slot.first, it.slot.second, null) }; return }
        if (c.k == 0) return
        set { x -> x.copy(k = x.k - 1).let { val (i, n) = it.slot; it.put(f, i, n, null).let { y -> if (f == "wa") y.put("pt", i, n, null) else y } } }; meter.reset()
    }
    fun zero() { meter.zero(); buzz++ }
    /** 지금 무게로 다음 잔. 담은 게 없으면 건너뜀 */
    fun next() { val v = meter.take(); if (v != null) { meter.here(); done(v) } else { meter.reset(); advance() } }
    fun noScale() { meter.reset(); set { if (it.step == Cupping.DOSE) it.copy(step = Cupping.DRY, dry0 = wall(), sc = null) else it.copy(sc = null) } }
    fun cell(f: String, i: Int, n: Int, v: Double?) = set { it.put(f, i, n, v) }

    // ---------- 결과 ----------
    fun result() { meter.reset(); set { it.copy(step = Cupping.RESULT, sc = null) } }
    fun fix() { peek = null; picked = -1; set { it.copy(step = if (it.t0 != null) Cupping.RUN else Cupping.DRY) } }
    fun save() {
        val c = now ?: return; val o = c.copy(step = "saved", saved = wall())
        leave(); val f = fresh(); now = f; keep(f); history = true; view = null
        viewModelScope.launch { pour.backup.edit { b -> val a = b.optJSONArray("cuppings") ?: JSONArray(); b.put("cuppings", JSONArray().apply { put(o.toJson()); for (i in 0 until a.length()) put(a.get(i)) }) }; say("커핑 기록을 저장했어요") }
    }
    fun delete(id: String) {
        view = null
        viewModelScope.launch {
            pour.backup.edit { b ->
                val a = b.optJSONArray("cuppings") ?: JSONArray(); b.put("cuppings", JSONArray((0 until a.length()).map { a.get(it) }.filter { (it as? JSONObject)?.optString("id") != id }))
                val g = b.optJSONObject("gone") ?: JSONObject().also { b.put("gone", it) }; (g.optJSONArray("c") ?: JSONArray().also { g.put("c", it) }).put(id)
            }
            say("커핑 기록을 지웠어요")
        }
    }
    companion object {
        private val IO = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
        /** 폰 시계 (시험에서 바꿔 끼움) */
        internal var wall: () -> Long = System::currentTimeMillis
    }
}
