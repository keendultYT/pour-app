package com.keendult.pour.test.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

const val CUP_L = "ABCDEF"
const val CUP_LANE = 120                      // 가장 늦게 붓는 시각(초)
/** 점수 칸 (웹 CP_SC). 6.00~10.00을 0.25씩 */
val CUP_SCORES = listOf("fa" to "향", "flavor" to "향미", "after" to "여운", "acid" to "산미", "body" to "바디", "balance" to "밸런스", "overall" to "종합")
/** 컵마다 체크하는 칸 (웹 CP_CK) */
val CUP_CHECKS = listOf("uni" to "균일성", "clean" to "클린컵", "sweet" to "단맛")
val CUP_LIKES = listOf("good" to "좋아요", "ok" to "보통", "bad" to "별로")

/** 샘플마다 지금 어디인지 (분). 웹 CP_ST */
enum class CupStage(val from: Double, val to: Double, val title: String) {
    POUR(-1e9, 0.0, "붓기 전"), CRUST(0.0, 3.0, "젖은 향"), BREAK(3.0, 5.0, "브레이크"), SKIM(5.0, 8.0, "걷어내기"),
    TASTE(8.0, 10.0, "맛보기"), COOL(10.0, 20.0, "식으며"), END(20.0, 1e9, "마무리");
    companion object { fun at(min: Double) = entries.first { min < it.to } }
}

data class Sample(
    val name: String = "", val beanId: String? = null, val grinder: String = "", val setting: String = "",
    val scores: Map<String, Double> = emptyMap(), val acidI: String = "", val bodyI: String = "",
    val checks: Map<String, List<Boolean>> = emptyMap(), val def: Int = 0, val like: String = "", val flavors: List<String> = emptyList(), val memo: String = "",
) {
    val grind get() = listOf(grinder, setting).filter { it.isNotEmpty() }.joinToString(" ")
    fun label(i: Int) = name.ifEmpty { "샘플 ${CUP_L[i]}" }
    fun check(k: String, c: Int) = checks[k]?.getOrNull(c) ?: true
    fun toggle(k: String, c: Int, cups: Int) = copy(checks = checks + (k to List(max(cups, checks[k]?.size ?: 0)) { if (it == c) !check(k, it) else check(k, it) }))
    /** 처음 누르면 가운데(7.50)에서 시작 */
    fun step(k: String, up: Boolean) = copy(scores = scores + (k to (scores[k]?.let { (it + if (up) .25 else -.25).coerceIn(6.0, 10.0) } ?: if (up) 7.5 else 7.25)))
    fun checkScore(k: String, cups: Int) = 10.0 * (0 until cups).count { check(k, it) } / cups
    fun total(cups: Int) = Math.round((scores.values.sum() + CUP_CHECKS.sumOf { checkScore(it.first, cups) } - def) * 100) / 100.0
    val left get() = CUP_SCORES.count { it.first !in scores }
}

/** 한 번의 커핑. 웹 DB.cupNow · DB.cuppings와 같은 모양으로 저장 */
data class Cupping(
    val id: String, val at: Long, val cups: Int = 1, val water: Int = 150, val off: List<Int> = listOf(0), val step: String = SETUP, val samples: List<Sample> = listOf(Sample()),
    val t0: Long? = null, val dry0: Long? = null, val pro: Boolean = true, /** 저울로 재는 중인 것: dose 가루 · water 물 */ val sc: String? = null, /** 재는 잔 번호 */ val k: Int = 0,
    val g: List<List<Double?>> = emptyList(), val wa: List<List<Double?>> = emptyList(), val pt: List<List<Double?>> = emptyList(), val saved: Long? = null,
) {
    /** 원두 g. SCA 1 : 18.2 */
    val dose get() = water * 8.25 / 150
    val slot get() = k / cups to k % cups
    val slots get() = samples.size * cups
    val endMin get() = 25 + (off.maxOrNull() ?: 0) / 60.0
    val date get() = t0 ?: at
    fun min(i: Int, now: Double) = now - (off.getOrNull(i) ?: 0) / 60.0
    fun edit(i: Int, f: (Sample) -> Sample) = copy(samples = samples.mapIndexed { j, x -> if (j == i) f(x) else x })
    fun cell(f: String, i: Int, c: Int) = grid(f).getOrNull(i)?.getOrNull(c)
    fun grid(f: String) = when (f) { "g" -> g; "wa" -> wa; else -> pt }
    fun put(f: String, i: Int, c: Int, v: Double?): Cupping {
        val a = List(samples.size) { x -> List(cups) { y -> if (x == i && y == c) v else cell(f, x, y) } }
        return when (f) { "g" -> copy(g = a); "wa" -> copy(wa = a); else -> copy(pt = a) }
    }

    /** 간격이 고르면 그 간격 */
    val gap: Int? get() { val s = if (off.size > 1) off[1] - off[0] else 0; return s.takeIf { off.withIndex().all { (i, v) -> v == min(CUP_LANE, i * s) } } }
    fun spread(s: Int) = copy(off = List(samples.size) { min(CUP_LANE, it * s) })
    private val auto get() = gap == autoGap(samples.size, cups)
    fun cups(n: Int) = copy(cups = n.coerceIn(1, 5)).let { if (auto) it.spread(autoGap(samples.size, it.cups)) else it }
    fun add(x: Sample): Cupping = if (samples.size >= CUP_L.length) this else copy(samples = samples + x).let { n -> if (auto) n.spread(autoGap(n.samples.size, cups)) else n.copy(off = off + min(CUP_LANE, off.size * (off.getOrElse(1) { 30 } - off[0]))) }
    fun drop(i: Int): Cupping = if (samples.size < 2) this else copy(samples = samples.filterIndexed { j, _ -> j != i }).let { n -> if (auto) n.spread(autoGap(n.samples.size, cups)) else n.copy(off = off.filterIndexed { j, _ -> j != i }.let { o -> o.map { it - o.min() } }) }

    /** 점수나 평가를 하나라도 적었는지. 안 적은 샘플은 체크 칸 기본값(30점)만 있어서 점수도 순위도 보이지 않음 */
    fun rated(i: Int) = samples[i].let { if (pro) it.scores.isNotEmpty() else CUP_LIKES.any { (k, _) -> k == it.like } }
    private fun worth(i: Int) = if (!rated(i)) -1e9 else if (pro) samples[i].total(cups) else 3.0 - CUP_LIKES.indexOfFirst { it.first == samples[i].like }
    /** 좋았던 순서. 안 적은 샘플은 맨 뒤 */
    fun rank(): List<Int> = samples.indices.sortedByDescending(::worth)
    /** 몇 위인지. 같으면 같은 순위, 안 적었으면 null */
    fun place(i: Int): Int? = if (!rated(i)) null else 1 + samples.indices.count { worth(it) > worth(i) }
    /** 원두가 모두 같으면 그라인더로 부름 */
    val byGrinder get() = samples.size > 1 && samples.all { it.name == samples[0].name } && samples.any { it.grind != samples[0].grind }
    fun short(i: Int) = samples[i].let { if (byGrinder) it.grind.ifEmpty { "분쇄도 안 적음" } else it.label(i) }

    companion object { const val SETUP = "setup"; const val DOSE = "dose"; const val DRY = "dry"; const val RUN = "run"; const val RESULT = "result" }
}

/** 혼자 할 때 할 일들과 걸리는 시간(초, 한 잔). 웹 CP_ACT */
data class CupJob(val t: Int, val i: Int, val name: String, val d: Int)
private val JOBS = listOf(Triple(0, "물 붓기", 20), Triple(180, "브레이크", 15), Triple(300, "걷어내기", 10), Triple(480, "맛보기", 10))
fun cupJobs(off: List<Int>, cups: Int) = off.flatMapIndexed { i, o -> JOBS.map { (t, n, d) -> CupJob(o + t, i, n, d * cups) } }.sortedWith(compareBy({ it.t }, { it.i }))
/** 겹쳐서 가장 많이 밀리는 시간과 겹친 두 일 */
fun cupDelay(off: List<Int>, cups: Int): Pair<Int, Pair<CupJob, CupJob>?> {
    val e = cupJobs(off, cups); var free = -1_000_000; var most = 0; var at: Pair<CupJob, CupJob>? = null
    e.forEachIndexed { j, x ->
        val st = max(x.t, free)
        if (st - x.t > most) { most = st - x.t; at = (e.take(j).lastOrNull { it.t + it.d > x.t && it.i != x.i } ?: e[j - 1]) to x }
        free = st + x.d
    }
    return most to at
}
/** 겹치지 않는 가장 짧은 간격 */
fun autoGap(n: Int, cups: Int): Int = if (n < 2) 0 else (30..120 step 5).minBy { g -> cupDelay(List(n) { min(CUP_LANE, it * g) }, cups).first }

// ---------- 저장 (웹과 같은 이름) ----------
private fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k)
private fun JSONObject.num(k: String) = if (isNull(k)) null else optDouble(k).takeIf { it.isFinite() }
private fun JSONObject.long(k: String) = num(k)?.toLong()
private fun <T> JSONArray?.list(f: (JSONArray, Int) -> T) = if (this == null) emptyList() else List(length()) { f(this, it) }

fun Sample.toJson(cups: Int) = JSONObject().apply {
    put("name", name); put("beanId", beanId ?: JSONObject.NULL); put("grinder", grinder); put("setting", setting)
    CUP_SCORES.forEach { (k, _) -> put(k, scores[k] ?: JSONObject.NULL) }
    put("acidI", acidI); put("bodyI", bodyI)
    CUP_CHECKS.forEach { (k, _) -> put(k, JSONArray(List(cups) { if (check(k, it)) 1 else 0 })) }
    put("def", def); put("like", like); put("flavors", JSONArray(flavors)); put("memo", memo)
}
fun Cupping.toJson() = JSONObject().apply {
    put("id", id); put("at", at); put("cups", cups); put("water", water); put("off", JSONArray(off)); put("step", step); put("t0", t0 ?: JSONObject.NULL); put("dry0", dry0 ?: JSONObject.NULL)
    put("samples", JSONArray(samples.map { it.toJson(cups) })); put("pro", pro); put("sc", sc ?: JSONObject.NULL); put("k", k)
    listOf("g" to g, "wa" to wa, "pt" to pt).forEach { (n, a) -> put(n, if (a.isEmpty()) JSONObject.NULL else JSONArray(a.map { r -> JSONArray(r.map { it ?: JSONObject.NULL }) })) }
    saved?.let { put("saved", it) }
}
/** 모양이 다르면 null */
fun cuppingFrom(o: JSONObject): Cupping? {
    val list = o.optJSONArray("samples").list { a, i -> a.optJSONObject(i) }.filterNotNull().take(CUP_L.length); val cups = o.optInt("cups")
    if (list.isEmpty() || cups !in 1..5 || o.str("id").isEmpty()) return null
    fun grid(k: String) = o.optJSONArray(k).list { a, i -> a.optJSONArray(i).list { b, j -> if (b.isNull(j)) null else b.optDouble(j).takeIf { it.isFinite() } } }
    val off = o.optJSONArray("off").list { a, i -> a.optInt(i) }
    return Cupping(
        o.str("id"), o.optLong("at"), cups, o.optInt("water", 150), List(list.size) { off.getOrElse(it) { 0 } }, o.str("step").ifEmpty { Cupping.SETUP },
        list.map { x ->
            Sample(
                x.str("name"), x.str("beanId").ifEmpty { null }, x.str("grinder"), x.str("setting"), CUP_SCORES.mapNotNull { (k, _) -> x.num(k)?.let { k to it } }.toMap(), x.str("acidI"), x.str("bodyI"),
                CUP_CHECKS.associate { (k, _) -> k to x.optJSONArray(k).list { a, i -> a.optInt(i, if (a.optBoolean(i)) 1 else 0) != 0 } }, x.optInt("def"), x.str("like"), x.optJSONArray("flavors").list { a, i -> a.optString(i) }, x.str("memo"),
            )
        },
        o.long("t0"), o.long("dry0"), o.optBoolean("pro", true), o.str("sc").ifEmpty { null }, o.optInt("k"), grid("g"), grid("wa"), grid("pt"), o.long("saved"),
    )
}
/** 같은 샘플에서 가루가 가운데 값과 0.3g 넘게 다르면 그 차이 */
fun Cupping.oddDose(i: Int, c: Int): Double? {
    val l = g.getOrNull(i).orEmpty().filterNotNull().sorted(); val v = cell("g", i, c) ?: return null
    return (v - l[(l.size - 1) / 2]).takeIf { abs(it) > .3 }
}
