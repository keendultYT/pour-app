package com.keendult.pour.test.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.keendult.pour.test.grind.GrindCore
import com.keendult.pour.test.grind.GrindStats
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** 입자 분석 기록 하나. 웹 기록 모양([raw]) 그대로 들고 있어 모르는 칸도 잃지 않음 */
class Grind(val raw: JSONObject) {
    private fun s(k: String) = if (raw.isNull(k)) "" else raw.optString(k).trim()
    val id = s("id"); val ts = raw.optLong("ts"); val grinder = s("grinder"); val burr = s("burr"); val setting = s("setting")
    val beans = s("beans"); val beanId = s("beanId").ifEmpty { null }; val note = s("note"); val method = s("method"); val merged = raw.optInt("merged")
    val from: List<String> = raw.optJSONArray("mergedFrom")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
    val d: DoubleArray = raw.optJSONArray("d")?.let { a -> DoubleArray(a.length()) { a.optDouble(it) }.filter { it > 0 }.toDoubleArray() } ?: DoubleArray(0)
    val stats: GrindStats = GrindCore.stats(d)
    val number = num(setting)
    val title = listOf(grinder, setting).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "이름 없음" }
    fun with(f: JSONObject.() -> Unit) = Grind(JSONObject(raw.toString()).apply(f))
    fun grind(g: String, set: String) = with { put("grinder", g.trim()); put("setting", set.trim()) }
}

/** 잰 기록 (최근 것부터). 그라인더 숫자 추천이 어디서나 이걸 봄 */
object Measured {
    var all by mutableStateOf<List<Grind>>(emptyList())
    /** 합친 기록이 있으면 그 원본은 빼고 */
    val shown: List<Grind> get() = all.flatMap { it.from }.toSet().let { h -> all.filter { it.id !in h } }
}

fun grindsFrom(a: JSONArray?): List<Grind> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { try { Grind(it) } catch (_: Exception) { null } }?.takeIf { it.id.isNotEmpty() && it.d.isNotEmpty() } }.sortedByDescending { it.ts }

/** 방금 저장한 것과 같은 그라인더·분쇄도로 한 시간 안에 찍은 장 (아직 안 합친 것, 많아야 셋, 오래된 것부터) */
fun together(all: List<Grind>, r: Grind): List<Grind> {
    if (r.grinder.isEmpty() || r.setting.isEmpty()) return listOf(r)
    val used = all.flatMap { it.from }.toSet()
    return all.filter { it.merged == 0 && it.id !in used && it.grinder == r.grinder && it.setting == r.setting && r.ts - it.ts in 0 until 3_600_000 }.sortedByDescending { it.ts }.take(3).reversed()
}
/** 세 장 가운데 나머지 둘과 8% 넘게 다른 한 장: 번호와 차이(%) */
fun oddOne(l: List<Grind>): Pair<Int, Double>? {
    if (l.size != 3) return null
    val v = l.map { it.stats.d50 }
    return v.indices.map { i -> val o = v.filterIndexed { j, _ -> j != i }; Triple(i, (v[i] / o.average() - 1) * 100, abs(o[0] / o[1] - 1) < .08) }.maxBy { abs(it.second) }.takeIf { abs(it.second) > 8 && it.third }?.let { it.first to it.second }
}
/** 여러 장을 하나로: 입자 목록을 이어 붙여 다시 계산. 원본은 남음 */
fun merge(l: List<Grind>, id: String, now: Long): Grind {
    fun same(k: String) = l.map { it.raw.optString(k) }.distinct().singleOrNull().orEmpty()
    return Grind(JSONObject().apply {
        put("id", id); put("ts", now); for (k in listOf("grinder", "burr", "setting", "beans", "beanId")) put(k, same(k)); put("note", "${l.size}장 합침")
        val a = l[0].raw; for (k in listOf("coasterMm", "T", "split", "thumb", "method")) if (a.has(k)) put(k, a.get(k))
        put("umPerPx", Math.round(l.map { it.raw.optDouble("umPerPx", 0.0) }.average() * 100) / 100.0)
        for (k in listOf("nTotal", "nExcl")) put(k, l.sumOf { it.raw.optInt(k) })
        put("d", JSONArray().also { o -> l.forEach { g -> g.d.forEach(o::put) } }); put("merged", l.size); put("mergedFrom", JSONArray(l.map { it.id }))
        put("parts", JSONArray(l.map { g -> val s = g.stats; JSONObject().put("n", s.n).put("d10", s.d10).put("d50", s.d50).put("d90", s.d90).put("fines", s.fines).put("ts", g.ts) }))
    })
}

private val BANDS = listOf(300 to "터키식", 550 to "에스프레소", 800 to "모카포트 · 에어로프레스", 1000 to "핸드드립 고운 편", 1250 to "핸드드립 중간", 1500 to "핸드드립 굵은 편")
/** 굵기 이름 (부피 기준 D50) */
fun coarseness(um: Double) = BANDS.firstOrNull { um < it.first }?.second ?: "프렌치프레스 · 콜드브루"
