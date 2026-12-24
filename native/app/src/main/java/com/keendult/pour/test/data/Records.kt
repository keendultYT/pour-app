package com.keendult.pour.test.data

import android.content.Context
import com.keendult.pour.test.scale.Finished
import com.keendult.pour.test.scale.Gap
import com.keendult.pour.test.scale.gaps
import com.keendult.pour.test.scale.gapsJson
import com.keendult.pour.test.scale.Sample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class Use(val id: String, val g: Double, val pack: Int = 0)

data class Record(
    val id: String, val date: Long, val name: String, val seconds: Double, val water: Double,
    val dose: Double?, val endKind: String, val samples: List<Sample>,
    /** 웹에서 온 나머지 항목(원두·분쇄도·단계·맛 …)을 JSON 그대로. 아직 안 쓰는 것도 잃지 않게 */
    val more: String = "",
) {
    private val x by lazy { if (more.isEmpty()) JSONObject() else JSONObject(more) }
    private fun s(k: String) = if (x.isNull(k)) null else x.optString(k).trim().ifEmpty { null }
    /** 부은 물 (리버스 레시피는 저울 무게에 원두가 들어 있음) */
    val poured get() = (water - x.optDouble("beansIn", 0.0).let { if (it.isNaN()) 0.0 else it }).coerceAtLeast(0.0)
    val fromBook get() = x.optString("src") == "book"
    val bean get() = s("beanName")
    val beanId get() = s("beanId")
    val waterId get() = x.optJSONObject("water")?.optString("id")?.ifEmpty { null }
    val waterName get() = x.optJSONObject("water")?.optString("name")?.ifEmpty { null }
    /** 이 기록이 원두에서 뺀 것 */
    val uses: List<Use> get() = x.optJSONArray("beanUse")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { Use(it.optString("id"), it.optDouble("g", 0.0), it.optInt("pack")) } }.orEmpty()
    val temp get() = if (x.isNull("tempC")) null else x.optDouble("tempC").takeIf { !it.isNaN() }
    val score get() = if (x.isNull("score")) null else x.optInt("score")
    val bypass get() = x.optDouble("bypass", 0.0).let { if (it.isNaN()) 0.0 else it }
    val span: Pair<Double, Double>? get() = if (x.isNull("endMin") || x.isNull("endMax")) null else x.optDouble("endMin") to x.optDouble("endMax")
    val steps: List<Step> get() = x.optJSONArray("steps")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty().filter { it.optDouble("target", 0.0) > 0 }.map { o ->
        fun d(k: String) = if (o.isNull(k)) null else o.optDouble(k).takeIf { !it.isNaN() }
        Step(o.optString("name"), o.optDouble("target"), d("targetMax"), if (o.optBoolean("free")) null else d("at")?.takeIf { it < 9999 }, d("startT"), d("endT"), d("endW"))
    }
    /** 푸어 (시각 초 또는 null, 누적 g) */
    val pours: List<Pair<Double?, Double>> get() = x.optJSONArray("steps")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
        .filter { it.optDouble("target", 0.0) > 0 }.map { (if (it.isNull("at") || it.optBoolean("free")) null else it.optDouble("at")) to it.optDouble("target") }
    /** 커뮤니티에 공유한 기록의 주소 */
    val url get() = shared?.url
    fun with(f: JSONObject.() -> Unit) = copy(more = base().apply(f).toString())
    private fun d(k: String) = if (x.isNull(k)) null else x.optDouble(k).takeIf { !it.isNaN() }
    val grinder get() = s("grinder")
    val grindId get() = s("grindId")
    val setting get() = s("setting")
    val grindUm get() = d("grindUm")?.takeIf { it > 0 }
    val tempC get() = d("tempC")
    val tds get() = d("tds")?.takeIf { it > 0 }
    val tdsOff get() = x.optBoolean("tdsOff") || x.optInt("tdsOff") > 0
    val immersed get() = x.optInt("imm") > 0 || x.optBoolean("imm")
    /** 드리퍼에 넣은 가루를 쟀으면 그것, 아니면 계량한 원두 */
    val realDose get() = d("grounds")?.takeIf { it > 0 } ?: dose ?: 0.0
    val bev get() = x.optJSONObject("bev")?.optDouble("g")?.takeIf { !it.isNaN() && it > 0 }
    val bevGuess get() = x.optJSONObject("bev")?.optBoolean("est", true) ?: true
    val ppm get() = x.optJSONObject("water")?.optDouble("ppm", 0.0)?.takeIf { !it.isNaN() } ?: 0.0
    val acid get() = x.optJSONObject("taste")?.optString("acid")?.ifEmpty { null }
    val body get() = x.optJSONObject("taste")?.optString("body")?.ifEmpty { null }
    val flavors: List<String> get() = x.optJSONArray("flavors")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
    val baseDose get() = d("baseDose")
    // ---------- 듀얼 저울 · 따라 내리기 ----------
    /** 커피액 곡선 */
    val cs: List<Sample> by lazy { x.optJSONArray("cs")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.takeIf { it.length() > 1 }?.let { Sample(it.optDouble(0), it.optDouble(1)) } } }.orEmpty() }
    val beansIn get() = d("beansIn") ?: 0.0
    val dual get() = x.optInt("dual") > 0
    /** 앱이 꺼져 재지 못한 구간 · 꺼진 데까지만 저장한 것. 점수와 커뮤니티 등록에서 빠짐 */
    val gaps: List<Gap> by lazy { x.optJSONArray("gaps").gaps() }
    val halted get() = x.optBoolean("halted")
    val broken get() = halted || gaps.isNotEmpty()
    val bevCup get() = x.optJSONObject("bev")?.optBoolean("cup") == true
    val ret get() = d("ret")
    val cupTg get() = d("cupTg")
    val hitT get() = d("tgHitT")
    val openT get() = d("openT")
    /** 저울 화면에서 내린 기록 */
    val fromScale get() = more.isEmpty() || x.optString("src") == "scale" || x.optString("via") == "scm"
    val rid get() = s("rid")
    /** 따라 내린 기록의 이름과 비슷한 정도 */
    val follow: Pair<String, Int>? get() = x.optJSONObject("follow")?.let { it.optString("name") to it.optInt("score") }
    fun ghost() = if (samples.size < 3) null else com.keendult.pour.test.scale.Ghost(id, name, rid, seconds, water, com.keendult.pour.test.scale.monotone(com.keendult.pour.test.scale.smooth(samples)))
    internal fun extra(k: String): JSONObject? = x.optJSONObject(k)
    /** 체험 저울로 내렸으면 표시해 둠: 커뮤니티에 올리거나 실력에 넣지 않음 */
    fun tried(demo: Boolean) = if (demo) with { put("demo", true) } else this
    /** 저장하기 전에 레시피를 붙임 (웹 scSave) */
    fun attach(r: Recipe) = with {
        put("rid", r.id); put("total", r.total); put("endMin", r.endMin ?: JSONObject.NULL); put("endMax", r.endMax ?: JSONObject.NULL); put("beansIn", r.beansIn)
    }.copy(name = r.name)
    /** 어떻게 끝났는지 */
    val ending: String get() = listOfNotNull(
        when (endKind) { "dripper" -> "드리퍼를 빼서 끝났어요"; "cup" -> "컵을 빼서 끝났어요"; "all" -> "서버째 빼서 끝났어요"; else -> null },
        hitT?.let { "목표 커피액 ${(cupTg ?: 0.0).n()}g은 ${clock(it)}에 닿았어요" },
        openT?.let { "밸브를 ${clock(it)}에 열었어요" + if (immersed) " · 다 붓고 열어서 수율은 부은 물 기준이에요" else "" },
    ).joinToString(" · ")
    /** 듀얼 저울: 목표 커피액에서 컵을 일찍 뺐으면 시간으로 판단하지 않음 */
    val atCup get() = span.let { it != null && seconds > 0 && seconds < it.first - 10 && (endKind == "cup" || !x.isNull("tgHitT")) }
    /** 마지막 푸어 앞과 뒤의 물 */
    val split: Double? get() { val l = steps; if (l.size < 3) return null; val a = l[l.size - 2].let { it.endW ?: it.target }; val b = l.last().let { it.endW ?: it.target }; val f = a - (water - poured); return if (f > 0 && b > a) f / (b - a) else null }
    fun taste(k: String, v: Any?) = with { val t = optJSONObject("taste") ?: JSONObject(); if (v == null) t.remove(k) else t.put(k, v); if (t.length() == 0) remove("taste") else put("taste", t) }
    fun grind(g: String, set: String, um: Int?) = with {
        listOf("grinder", "setting", "grindUm", "grindId").forEach(::remove)
        if (g.isNotBlank() || set.isNotBlank()) { put("grinder", g.trim()); put("setting", set.trim()); if (um != null) put("grindUm", um) }
    }
    fun temp(v: Double?) = with { remove("tempSrc"); if (v == null) remove("tempC") else put("tempC", if (v == Math.floor(v)) v.toLong() else v) }
    fun note(fl: List<String>, m: String) = with { if (fl.isEmpty()) remove("flavors") else put("flavors", JSONArray(fl)); if (m.isBlank()) remove("memo") else put("memo", m.trim()) }
    fun tds(v: Double?) = with { if (v == null) { remove("tds"); remove("tdsOff") } else put("tds", v) }
    fun withBean(b: Bean?, use: List<Use>) = with {
        listOf("beanId", "beanName", "beanUse").forEach(::remove)
        if (b != null) { put("beanId", b.id); put("beanName", b.label); put("beanUse", JSONArray().apply { use.forEach { u -> put(JSONObject().put("id", u.id).put("g", u.g).apply { if (u.pack > 0) put("pack", u.pack) }) } }) }
    }
    fun withWater(w: Water?, all: List<Water>) = with { if (w == null) remove("water") else put("water", w.snap(all)) }
    internal fun base() = if (more.isEmpty()) JSONObject().put("src", "scale").put("noScore", true).put("steps", JSONArray()) else JSONObject(more)
    val memo get() = s("memo")
    val rating get() = x.optJSONObject("taste")?.optInt("rating") ?: 0
    /** 상세에 보여 줄 줄들 */
    val facts: List<Pair<String, String>> get() = buildList {
        bean?.let { add("원두" to it) }
        listOfNotNull(s("grinder"), s("setting")).joinToString(" ").ifEmpty { null }?.let { add("분쇄도" to it) }
        x.optJSONObject("water")?.optString("name")?.ifEmpty { null }?.let { add("물" to it) }
        if (!x.isNull("tempC")) add("물 온도" to "${x.optDouble("tempC").g().removeSuffix(".0")}℃")
        if (bypass > 0) add("더한 물" to "${bypass.n()}g")
        if (rating > 0) add("평가" to "$rating / 5")
        if (!x.isNull("tds") && x.optDouble("tds") > 0) add("TDS" to "%.2f%%".format(Locale.US, x.optDouble("tds")))
        memo?.let { add("메모" to it) }
    }
}

fun Double.g(): String = String.format(Locale.US, "%.1f", this)
fun clock(t: Double): String = t.toInt().coerceAtLeast(0).let { "%d:%02d".format(Locale.US, it / 60, it % 60) }

/** 웹 앱 기록(DB.history)과 같은 이름을 써서 나중에 백업 파일로 서로 옮길 수 있게 함 */
fun Record.toJson(): JSONObject = base()
    .put("id", id).put("date", date).put("name", name).put("t", if (seconds > 0) seconds else JSONObject.NULL).put("w", water)
    .put("dose", dose ?: JSONObject.NULL).put("endKind", endKind)
    .put("samples", JSONArray().apply { samples.forEach { put(JSONArray().put(it.t).put(it.w)) } })

fun recordFrom(o: JSONObject): Record {
    val s = o.optJSONArray("samples") ?: JSONArray()
    fun num(k: String) = if (o.isNull(k)) null else o.optDouble(k).takeIf { !it.isNaN() }
    val more = JSONObject()
    for (k in o.keys()) if (k !in OWN) more.put(k, o.get(k))
    // 이 앱이 만든 기록이면 덧붙일 게 없음
    val plain = more.length() == 3 && more.optString("src") == "scale" && more.optBoolean("noScore") && more.optJSONArray("steps")?.length() == 0
    return Record(
        o.getString("id"), o.getLong("date"), o.optString("name").ifEmpty { "저울 추출" }, num("t") ?: 0.0, num("w") ?: num("total") ?: 0.0,
        num("dose"), if (o.isNull("endKind")) "" else o.optString("endKind"),
        (0 until s.length()).mapNotNull { i -> s.optJSONArray(i)?.takeIf { it.length() > 1 }?.let { Sample(it.getDouble(0), it.getDouble(1)) } },
        if (plain) "" else more.toString(),
    )
}

private val OWN = setOf("id", "date", "name", "t", "w", "dose", "endKind", "samples")

/** 저울 없이 책처럼 보고 내린 기록 (웹 bkSave와 같은 모양) */
fun bookRecord(r: Recipe, now: Long, seconds: Double?, acid: String?): Record = recordFrom(JSONObject().apply {
    put("id", "h$now"); put("date", now); put("rid", r.id); put("name", r.name); put("dose", r.dose); put("total", r.total); put("endMin", r.endMin ?: JSONObject.NULL); put("endMax", r.endMax ?: JSONObject.NULL)
    put("t", seconds ?: JSONObject.NULL); put("w", r.total); put("beansIn", r.beansIn); put("bypass", 0); put("bev", JSONObject.NULL); put("endKind", "book"); put("src", "book"); put("noScore", true); put("score", JSONObject.NULL)
    put("steps", JSONArray(r.pours.map { p -> JSONObject().put("name", p.name).put("target", p.target).put("at", p.at ?: JSONObject.NULL).apply { p.targetMax?.let { put("targetMax", it) } } }))
    if (acid != null) put("taste", JSONObject().put("acid", acid))
})

/** [book] = 레시피북에서 준비부터 내린 것 */
fun Finished.toRecord(now: Long, dose: Double?, book: Boolean = false): Record {
    val step = (samples.size + 449) / 450
    val thin = if (step > 1) samples.filterIndexed { i, _ -> i % step == 0 || i == samples.lastIndex } else samples
    fun r1(v: Double) = Math.round(v * 10) / 10.0
    val r = recipe
    fun JSONObject.two() {
        dual?.let { u ->
            val k = (u.cs.size + 449) / 450; val l = if (k > 1) u.cs.filterIndexed { i, _ -> i % k == 0 || i == u.cs.lastIndex } else u.cs
            put("bev", JSONObject().put("g", r1(cup ?: 0.0)).put("est", false).put("cup", true)); put("dual", 1)
            put("cs", JSONArray().apply { l.forEach { put(JSONArray().put(r1(it.t)).put(r1(it.w))) } })
            u.ret?.let { put("ret", it) }; u.target?.let { put("cupTg", it) }; u.hitT?.let { put("tgHitT", r1(it)) }; u.openT?.let { put("openT", r1(it)) }; if (u.immersed) put("imm", 1)
        }
        if (gaps.isNotEmpty()) put("gaps", gaps.gapsJson()); if (halted) put("halted", true)
        ghost?.let { g -> follow?.let { put("follow", JSONObject().put("of", g.id).put("name", g.name).put("score", it)) } }
    }
    // 레시피로 내린 기록은 웹 makeRecord와 같은 항목
    val more = if (r == null) (if (dual == null && follow == null && !broken) "" else JSONObject().put("src", "scale").put("noScore", true).put("steps", JSONArray()).apply { two() }.toString()) else JSONObject().apply {
        fun JSONObject.num1(k: String, v: Double?) = put(k, v?.let(::r1) ?: JSONObject.NULL)
        put("rid", r.id); put("total", r.total); num1("endMin", r.endMin); num1("endMax", r.endMax)
        put("beansIn", r.beansIn); put("bypass", bypass); put("bev", if (cup == null) JSONObject.NULL else JSONObject().put("g", r1(cup)).put("est", !cupReal))
        put("src", "dot"); if (!book) put("via", "scm"); put("baseDose", r.baseDose); put("baseTotal", r.baseTotal)
        if (grounds != null) put("grounds", if (dose != null && !book) dose else grounds)
        put("steps", JSONArray().apply {
            steps.forEach { s -> put(JSONObject().put("name", s.name).put("target", s.target).apply { if (s.targetMax != null) put("targetMax", s.targetMax); num1("at", s.at); num1("endW", s.endW); num1("startT", s.startT); num1("endT", s.endT) }) }
        })
        if (r.free || broken) put("noScore", true)
        put("score", score ?: JSONObject.NULL); two()
    }.toString()
    return Record("h$now", now, r?.name ?: "저울 추출", r1(seconds), r1(water), dose ?: r?.dose, kind, thin.map { Sample(r1(it.t), r1(it.w)) }, more)
}

/** 가루 1g이 머금는 물: 다 빠질 때까지 잰 듀얼 기록 최근 5개의 가운데 값, 없으면 2.0 (웹 absK) */
fun absorbOf(all: List<Record>): Double {
    val v = all.filter { it.dual }.mapNotNull { it.ret }.filter { it > 1 && it < 3.2 }.take(5).sorted()
    return if (v.isEmpty()) 2.0 else v[v.size / 2].coerceIn(1.5, 2.6)
}

class Records(private val file: File) {
    constructor(ctx: Context) : this(File(ctx.filesDir, "records.json"))

    private val lock = Mutex()
    private val _list = MutableStateFlow<List<Record>>(emptyList())
    val list = _list.asStateFlow()
    private var loaded = false

    suspend fun load() = lock.withLock { loadLocked() }

    suspend fun add(r: Record) = lock.withLock { loadLocked(); save(listOf(r) + _list.value) }
    suspend fun edit(id: String, f: (Record) -> Record) = lock.withLock { loadLocked(); save(_list.value.map { if (it.id == id) f(it) else it }) }
    suspend fun remove(id: String) = lock.withLock { loadLocked(); save(_list.value.filter { it.id != id }) }

    /** 같은 id는 [replace]면 새 것으로, 아니면 있던 것을 그대로. 새로 들어온 개수를 돌려줌 */
    suspend fun merge(more: List<Record>, replace: Boolean): Int = lock.withLock {
        loadLocked()
        val all = LinkedHashMap<String, Record>()
        _list.value.forEach { all[it.id] = it }
        val fresh = more.map { it.id }.toSet().count { it !in all }
        more.forEach { if (replace || it.id !in all) all[it.id] = it }
        save(all.values.sortedByDescending { it.date })
        fresh
    }

    private suspend fun loadLocked() {
        if (loaded) return
        _list.value = withContext(Dispatchers.IO) {
            if (!file.exists()) emptyList()
            else try {
                val a = JSONArray(file.readText()); List(a.length()) { recordFrom(a.getJSONObject(it)) }
            } catch (_: Exception) {
                file.copyTo(File(file.path + ".broken"), overwrite = true)   // 못 읽어도 원본은 남겨 둠
                emptyList()
            }
        }
        loaded = true
    }

    private suspend fun save(l: List<Record>) {
        withContext(Dispatchers.IO) {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(JSONArray().apply { l.forEach { put(it.toJson()) } }.toString())
            if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
        }
        _list.value = l
    }
}
