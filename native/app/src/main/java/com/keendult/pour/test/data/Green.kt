package com.keendult.pour.test.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

private fun JSONObject.text(k: String) = if (isNull(k)) "" else optString(k)
private fun JSONObject.num(k: String) = if (isNull(k)) null else optDouble(k).takeIf { it.isFinite() }
private fun JSONArray?.list() = this?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()

/** 등록한 생두. [o]는 로스팅 화면(웹)과 같은 모양이고, 여기서 모르는 칸도 그대로 지님 */
class GreenBean(val o: JSONObject) {
    val id = o.text("id"); val name = o.text("name"); val process = o.text("process"); val region = o.text("region"); val variety = o.text("variety"); val alt = o.text("alt")
    val density = o.num("density"); val moisture = o.num("moisture"); val harvest = o.text("harvest"); val notes = o.text("notes"); val photo = o.text("photo").ifEmpty { null }
    /** 남은 g. 안 적었으면 null */ val stock = o.num("stock")
    /** 1kg 값 */ val price = o.num("price")?.takeIf { it > 0 }
}

/** 로스팅 계획. [sum]은 웹이 계산해 적어 둔 것: 모두, 크랙(실제로 짐작한 것과 목표), 150℃까지의 초와 크랙 뒤 ℃ */
class RoastPlan(val o: JSONObject) {
    class Sum(o: JSONObject) { val name = o.text("n"); val all = o.optInt("all"); val fc = o.optInt("fc"); val c = o.optInt("c"); val y = o.optInt("y"); val rise = o.optDouble("rise", 0.0) }
    val id = o.text("id"); val bean = o.text("bean"); val no = o.optInt("no"); val lv = o.optInt("lv"); val g = o.optDouble("g", 100.0); val base = o.optBoolean("base"); /** 이 계획을 고쳐서 만듦 */ val from = o.text("from")
    val sum = o.optJSONObject("sum")?.let(::Sum)
    /** 앱의 로스팅 정도 (LEVELS). 웹의 APPLV와 같은 순서 */
    val level get() = listOf("약중", "약중", "중", "중강", "강", "약").getOrNull(lv)
}

/** 실제로 볶은 기록 */
class Roast(val o: JSONObject) {
    /** 초, 원두 ℃, ROR, 화력, 팬, 계획 ℃ */
    class Row(val t: Int, val bt: Double, val ror: Double, val heat: Int, val fan: Int, val goal: Double?)
    val id = o.text("id"); val plan = o.text("plan"); val bean = o.text("bean"); val at = o.optLong("at"); val demo = o.optInt("demo") != 0 || o.optBoolean("demo")
    val rows by lazy { o.optJSONArray("rows").let { a -> (0 until (a?.length() ?: 0)).mapNotNull { i -> a!!.optJSONArray(i)?.takeIf { it.length() >= 5 }?.let { q -> Row(q.optInt(0), q.optDouble(1, 0.0), q.optDouble(2, 0.0), q.optInt(3), q.optInt(4), q.optDouble(5).takeIf { it.isFinite() }) } } } }
    private val fc = o.optJSONArray("fc"); private val stop = o.optJSONArray("end")
    val crack = fc?.optInt(0); val crackBt = fc?.optDouble(1) ?: 0.0; val byHand = fc?.optBoolean(2) ?: false
    val end = stop?.optInt(0) ?: 0; val endBt = stop?.optDouble(1, 0.0) ?: 0.0
    val sum = o.optJSONObject("sum")?.let(RoastPlan::Sum)
    val y = o.optInt("y").takeIf { it > 0 } ?: sum?.y ?: 0
    /** 0 풋내 · 1 딱 좋음 · 2 구운 맛 */ val taste = if (o.isNull("taste")) null else o.optInt("taste")
    val memo = o.text("memo"); val due = o.optLong("due"); val out = o.num("out")?.takeIf { it > 0 }; val shelf = o.text("shelf").ifEmpty { null }; val review = o.text("review")
    val rise get() = if (crack == null) null else endBt - crackBt
    val dtr get() = if (crack == null || end <= 0) null else 100.0 * (end - crack) / end
    fun waits(now: Long = System.currentTimeMillis()) = taste == null && due > 0 && today0(now) < due
    fun ripe(now: Long = System.currentTimeMillis()) = taste == null && !waits(now)
}
val ROAST_TASTES = listOf("풋내가 나요", "딱 좋아요", "구운 맛이 나요")

class GreenBook(val beans: List<GreenBean> = emptyList(), val plans: List<RoastPlan> = emptyList(), val roasts: List<Roast> = emptyList()) {
    fun bean(id: String?) = beans.find { it.id == id }
    fun plan(id: String?) = plans.find { it.id == id }
    fun roast(id: String?) = roasts.find { it.id == id }
    fun plansOf(bean: String) = plans.filter { it.bean == bean }.sortedByDescending { it.no }
    /** 실제로 볶은 것만, 새것부터. 연습용 로스터로 한 것은 뺌 */
    fun roastsOf(bean: String) = roasts.filter { it.bean == bean && !it.demo }.sortedByDescending { it.at }
    fun lastReal() = roasts.filter { !it.demo }.maxByOrNull { it.at }
    /** 이 계획을 고쳐 두고 아직 안 볶은 것 */
    fun fixed(p: RoastPlan) = plans.filter { it.from == p.id && last(it) == null }.maxByOrNull { it.no }
    fun base(bean: String) = plans.find { it.bean == bean && it.base }
    fun last(p: RoastPlan) = roasts.filter { it.plan == p.id && !it.demo }.maxByOrNull { it.at }
    /** 내 원두의 이 봉지를 볶은 기록 */
    fun from(shelfBean: String) = roasts.find { it.shelf == shelfBean }
    /** 다음에 볶을 만한 계획: 기준, 없으면 고쳐 두고 안 볶은 것, 없으면 가장 새것 */
    fun next(bean: String) = base(bean) ?: plansOf(bean).let { l -> l.find { last(it) == null } ?: l.firstOrNull() }
    /** 지금까지 있던 양: 남은 것 + 볶은 것 */
    fun whole(b: GreenBean) = (b.stock ?: 0.0) + roastsOf(b.id).sumOf { plan(it.plan)?.g ?: 0.0 }
    /** 볶은 뒤 1g에 든 값. 줄어든 무게까지. 볶은 뒤 무게를 하나도 안 적었으면 null */
    fun perG(b: GreenBean): Double? {
        val l = roastsOf(b.id).mapNotNull { r -> val g = plan(r.plan)?.g; if (g == null || r.out == null) null else g to r.out }
        return b.price?.takeIf { l.isNotEmpty() }?.let { it / 1000 * l.sumOf { x -> x.first } / l.sumOf { x -> x.second } }
    }
}

/** 직접 볶아 넣은 원두인지: 로스팅 기록의 번호를 그대로 씀 */
val Bean.own get() = id.startsWith("rst")

/**
 * 생두와 실제 로스팅. 로스팅 화면(웹)과 앱 화면이 같은 파일을 봄. 0.95까지는 웹뷰 안에만 있어서 한 번 옮겨 옴 ([move]).
 * 웹이 부를 때는 화면 스레드가 아니므로 모두 잠그고 함.
 */
class Green(private val file: File) {
    constructor(ctx: Context) : this(File(ctx.filesDir, "green.json"))

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _book = MutableStateFlow(GreenBook()); val book = _book.asStateFlow()
    private val _ready = MutableStateFlow(false); val ready = _ready.asStateFlow()
    private var loaded = false
    private var was = false
    private val pen = Any()

    @Synchronized private fun open() {
        if (loaded) return
        val o = if (!file.exists()) JSONObject() else try { JSONObject(file.readText()) } catch (_: Exception) { file.copyTo(File(file.path + ".broken"), overwrite = true); JSONObject() }
        was = o.optBoolean("moved"); _book.value = bookOf(o); loaded = true; _ready.value = true
    }
    suspend fun load() = withContext(Dispatchers.IO) { open() }

    // ---------- 로스팅 화면(웹)이 부름 ----------
    fun kept(k: String): String { open(); val b = _book.value; return when (k) { "beans" -> beans(b).toString(); "real" -> real(b).toString(); else -> "" } }
    fun keep(k: String, json: String): Boolean {
        open()
        try { synchronized(this) { val b = _book.value; _book.value = when (k) {
            "beans" -> GreenBook(JSONArray(json).list().map(::GreenBean), b.plans, b.roasts)
            "real" -> JSONObject(json).let { o -> GreenBook(b.beans, o.optJSONArray("plans").list().map(::RoastPlan), o.optJSONArray("roasts").list().map(::Roast)) }
            else -> return false
        } }; write(); return true } catch (_: org.json.JSONException) { return false } catch (_: IOException) { return false }
    }
    /** 웹뷰 안에 있던 것을 다 옮겼는지 */
    fun moved(): Boolean { open(); return was }
    /** 웹뷰 안에 있던 것 받기. 이미 여기 있는 것은 그대로 둠 */
    fun move(beans: String, real: String) {
        open(); if (was) return
        val l = try { JSONArray(beans) } catch (_: org.json.JSONException) { JSONArray() }
        val r = try { JSONObject(real) } catch (_: org.json.JSONException) { JSONObject() }
        synchronized(this) { _book.value = join(_book.value, bookOf(r.put("beans", l)), false); was = true }
        try { write() } catch (_: IOException) { was = false }   // 다음에 다시
    }

    // ---------- 앱 화면이 부름 ----------
    private fun set(f: (GreenBook) -> GreenBook) { open(); synchronized(this) { _book.value = f(_book.value) }; scope.launch { try { write() } catch (_: IOException) {} } }
    fun put(o: JSONObject) = set { b -> val n = GreenBean(o); GreenBook(if (b.bean(n.id) == null) listOf(n) + b.beans else b.beans.map { if (it.id == n.id) n else it }, b.plans, b.roasts) }
    /** 생두와 그 계획, 기록까지 */
    fun remove(bean: String) = set { b -> GreenBook(b.beans.filter { it.id != bean }, b.plans.filter { it.bean != bean }, b.roasts.filter { it.bean != bean }) }
    fun edit(roast: String, f: JSONObject.() -> Unit) = set { b -> GreenBook(b.beans, b.plans, b.roasts.map { if (it.id == roast) Roast(copy(it.o).apply(f)) else it }) }
    fun removeRoast(id: String) = set { b -> GreenBook(b.beans, b.plans, b.roasts.filter { it.id != id }) }
    fun setBase(plan: String) = set { b -> val bean = b.plan(plan)?.bean; GreenBook(b.beans, b.plans.map { if (it.bean == bean) RoastPlan(copy(it.o).put("base", it.id == plan)) else it }, b.roasts) }

    // ---------- 백업 ----------
    fun into(o: JSONObject) { open(); val b = _book.value; if (b.beans.isNotEmpty() || b.plans.isNotEmpty() || b.roasts.isNotEmpty()) o.put("green", real(b).put("beans", beans(b))) }
    /** [replace] 같은 것은 백업 쪽으로. 이 앱에만 있는 것은 지우지 않음 */
    fun merge(o: JSONObject, replace: Boolean) { open(); synchronized(this) { _book.value = join(_book.value, bookOf(o), replace) }; write() }

    private fun write() = synchronized(pen) {
        val t = synchronized(this) { val b = _book.value; real(b).put("beans", beans(b)).put("moved", was).toString() }
        val tmp = File(file.path + ".tmp"); tmp.writeText(t); if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
    }
    private fun copy(o: JSONObject) = JSONObject(o.toString())
    private fun beans(b: GreenBook) = JSONArray(b.beans.map { it.o })
    private fun real(b: GreenBook) = JSONObject().put("plans", JSONArray(b.plans.map { it.o })).put("roasts", JSONArray(b.roasts.map { it.o }))
    private fun bookOf(o: JSONObject) = GreenBook(o.optJSONArray("beans").list().map(::GreenBean), o.optJSONArray("plans").list().map(::RoastPlan), o.optJSONArray("roasts").list().map(::Roast))
    private fun join(a: GreenBook, b: GreenBook, replace: Boolean): GreenBook {
        fun <T> one(x: List<T>, y: List<T>, id: (T) -> String): List<T> { val m = LinkedHashMap<String, T>(); x.forEach { m[id(it)] = it }; y.forEach { val k = id(it); if (k.isNotEmpty() && (replace || k !in m)) m[k] = it }; return m.values.toList() }
        val plans = one(a.plans, b.plans) { it.id }; val seen = HashSet<String>()
        // 기준 계획은 생두마다 하나
        return GreenBook(one(a.beans, b.beans) { it.id }, plans.map { if (it.base && !seen.add(it.bean)) RoastPlan(copy(it.o).put("base", false)) else it }, one(a.roasts, b.roasts) { it.id })
    }
}
