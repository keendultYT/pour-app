package com.keendult.pour.test.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** [target] = 그때까지 부은 무게(누적). [at]이 null이면 정한 시각 없이 물이 빠지면 붓는 푸어 */
data class Pour(
    val name: String, val target: Double, val at: Double?, val targetMax: Double? = null,
    val tip: String = "", val after: String = "", val lead: Double = 5.0, val swirl: Boolean = false,
) {
    val top get() = targetMax ?: target
    /** 목표에서 벗어난 g (모자라면 −, 넘치면 +) */
    fun off(w: Double) = if (w < target) w - target else if (w > top) w - top else 0.0
    /** 글에 적힌 붓는 빠르기(초당 g). 안 적혀 있으면 null */
    val rate by lazy { Regex("초당 (\\d+(?:\\.\\d+)?)(?:~(\\d+(?:\\.\\d+)?))?g").find(tip)?.let { m -> val a = m.groupValues[1].toDouble(); (a + (m.groupValues[2].toDoubleOrNull() ?: a)) / 2 } }
    val goal get() = if (targetMax != null) "${target.n()}~${targetMax.n()}g" else "${target.n()}g"
}

/** 드리퍼를 뺀 뒤 서버에 바로 붓는 물. total이면 컵에 담긴 양이 그만큼 되게 */
data class Bypass(val min: Double, val max: Double, val total: Double? = null) {
    val text get() = if (total != null) "총 ${total.n()}g이 되게" else if (min == max) "+${min.n()}g" else "+${min.n()}~${max.n()}g"
}

data class Recipe(
    val id: String, val name: String, val by: String, val tag: String, val dripper: String, val dose: Double, val temp: String,
    val prep: String, val drawNote: String, val endMin: Double?, val endMax: Double?, val pours: List<Pour>,
    val bypass: Bypass? = null, val ice: Double = 0.0, /** 리버스: 진짜 물 양 (목표 무게에 원두가 들어 있음) */ val water: Double? = null,
    val grindNote: String = "", val cut: Boolean = false, val ratio: Boolean = false, val raw: String = "",
    /** 원래 양. 원두 g를 바꿔 내릴 때도 기록에 남김 */
    val baseDose: Double = dose, val baseTotal: Double = pours.last().target,
) {
    val total get() = pours.last().target
    val own get() = id.startsWith("c")
    val mine get() = own || ratio || tag == "내 레시피"
    val free get() = pours.any { it.at == null }
    /** 순서·숨김·즐겨찾기를 적는 이름 (웹 rKey) */
    val key get() = if (ratio) "ratio" else if (own) id else "n:$name"
    /** 부을 물 */
    val pourWater get() = water ?: total
    /** 저울 무게에 섞여 있는 원두 */
    val beansIn get() = if (water != null) dose else 0.0
    /** 레시피가 권하는 굵기(µm) */
    val grindUm: Pair<Double, Double>? by lazy { if (raw.isEmpty()) null else JSONObject(raw).optJSONObject("grindUm")?.let { it.optDouble("min") to it.optDouble("max") }?.takeIf { it.first > 0 && it.second > 0 } }
    /** 이만큼 내려오면 컵을 빼라는 레시피의 커피액 (부터, 까지) */
    val cupTarget: Pair<Double, Double>? by lazy { if (!cut || raw.isEmpty()) null else JSONObject(raw).optJSONObject("cupTarget")?.let { o -> o.optDouble("min", 0.0).takeIf { it > 0 }?.let { it to o.optDouble("max", it) } } }
    val end get() = if (endMin != null && endMax != null) if (endMin == endMax) clock(endMin) else "${clock(endMin)}~${clock(endMax)}" else ""
    val tempText get() = if ("미기재" in temp) "" else temp
    val dripperText get() = if ("미기재" in dripper) "" else dripper

    /** 비율은 그대로 두고 원두 양만 */
    fun of(d: Double): Recipe {
        if (d <= 0 || abs(d - dose) < 0.05) return this
        val k = d / dose
        fun r(v: Double) = Math.round(v * k).toDouble()
        return copy(
            dose = Math.round(d * 10) / 10.0, pours = pours.map { it.copy(target = r(it.target), targetMax = it.targetMax?.let(::r)) }, ice = r(ice), water = water?.let(::r),
            bypass = bypass?.let { b -> if (b.total != null) Bypass(0.0, 0.0, r(b.total)) else Bypass(r(b.min), r(b.max)) },
        )
    }
    val scaled get() = abs(dose - baseDose) >= 0.05

    /** 목록에서 같은 드리퍼끼리 모으는 묶음 (웹 dripGroup) */
    val group: String by lazy {
        when {
            ratio -> "비율"
            tag == "특수" -> "특수"
            cut -> "듀얼 모드"
            tag == "대회" && WIN.containsMatchIn(name) -> "우승"
            HIFLUX.containsMatchIn(name) -> "HIFLUX"
            name.startsWith("정인성 기본 스페셜티") -> "V60"
            else -> DRIP.firstOrNull { it.second.containsMatchIn(dripper) }?.first ?: OTHER
        }
    }
    fun matches(q: String) = q.trim().let { s -> listOf(name, by, dripper, temp, tag).any { it.contains(s, ignoreCase = true) } }

    companion object {
        private val WIN = Regex("(^|[^준])우승")
        private val HIFLUX = Regex("하이플럭스|hiflux", RegexOption.IGNORE_CASE)
        private const val OTHER = "도구 무관 · 기타"
        private val DRIP = listOf(
            "V60" to "v60|무겐", "UFO" to "ufo", "스위치 · 네오" to "스위치|네오", "오리가미" to "오리가미", "오레아" to "오레아", "플랫바텀" to "플랫바텀|솔로|ct62|클라리멘토|crystal|vector",
            "Mavo" to "mavo", "Pinn" to "pinn", "맨틀" to "맨틀", "신로이" to "신로이|sinloy",
        ).map { (k, v) -> k to Regex(v, RegexOption.IGNORE_CASE) }
        val GROUPS = listOf("비율", "V60", "UFO", "스위치 · 네오", "오리가미", "오레아", "플랫바텀", "HIFLUX", "Mavo", "Pinn", "맨틀", "신로이", OTHER, "듀얼 모드", "우승", "특수")
        const val RINSE = "뜨거운 물로 필터를 린싱하면서 드리퍼도 데우고, 린싱한 물은 버려요."
    }
}

private fun JSONObject.num(k: String) = if (isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }
private fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k)

/** 못 쓰는 모양이면 null */
fun recipeFrom(o: JSONObject): Recipe? {
    val a = o.optJSONArray("pours") ?: return null
    val pours = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { p ->
        Pour(
            p.str("name"), p.num("target") ?: return null, p.num("at")?.takeIf { !p.optBoolean("free") && it < 9999 }, p.num("targetMax"),
            p.str("tip"), p.str("after"), p.num("lead") ?: 5.0, p.optBoolean("swirl"),
        )
    }
    val dose = o.num("dose") ?: return null
    if (pours.isEmpty() || dose <= 0 || o.str("name").isEmpty()) return null
    val b = o.optJSONObject("bypass")
    val lo = o.num("endMin"); val hi = o.num("endMax")
    return Recipe(
        o.str("id"), o.str("name"), o.str("by"), o.str("tag"), o.str("dripper"), dose, o.str("temp"), o.str("prep"), o.str("drawNote"),
        lo.takeIf { hi != null }, hi.takeIf { lo != null }, pours,
        b?.let { Bypass(it.num("min") ?: 0.0, it.num("max") ?: 0.0, it.num("total")) }, o.num("ice") ?: 0.0, o.num("water"), o.str("grindNote"), o.has("cupTarget"), raw = o.toString(),
    )
}

/** 내 레시피로 저장할 모양. 이 앱이 안 쓰는 항목은 [Recipe.raw]에 있던 그대로 */
fun Recipe.toJson(): JSONObject = (if (raw.isEmpty()) JSONObject() else JSONObject(raw)).also { o ->
    o.put("id", id).put("name", name).put("by", by).put("dripper", dripper).put("dose", dose).put("temp", temp).put("prep", prep).put("drawNote", drawNote)
    o.put("endMin", endMin ?: JSONObject.NULL).put("endMax", endMax ?: JSONObject.NULL).put("ice", ice)
    if (water != null) o.put("water", water) else o.remove("water")
    if (bypass != null) o.put("bypass", if (bypass.total != null) JSONObject().put("total", bypass.total) else JSONObject().put("min", bypass.min).put("max", bypass.max)) else o.remove("bypass")
    o.put("pours", JSONArray().apply {
        pours.forEach { p ->
            put(JSONObject().put("name", p.name).put("target", p.target).put("at", p.at ?: 9999).put("tip", p.tip).put("after", p.after).apply {
                if (p.at == null) put("free", true); if (p.targetMax != null) put("targetMax", p.targetMax); if (p.lead != 5.0) put("lead", p.lead); if (p.swirl) put("swirl", true)
            })
        }
    })
    if (free) o.put("noScore", true) else o.remove("noScore")
}

/** 저장해도 되는지. 괜찮으면 null */
fun Recipe.problem(): String? {
    if (name.isBlank()) return "이름을 적어 주세요"
    if (dose <= 0) return "원두 g을 적어 주세요"
    var g = 0.0; var t = 0.0
    pours.forEachIndexed { i, p ->
        if (p.target <= g) return if (i == 0) "첫 푸어의 g을 적어 주세요" else "${i + 1}번째 푸어는 앞 푸어(${g.n()}g)보다 커야 해요"
        if (p.at != null) { if (p.at < t) return "${i + 1}번째 푸어 시작이 앞 푸어보다 빨라요"; t = p.at }
        g = p.target
    }
    if (endMin != null && endMax != null && endMax < endMin) return "끝나는 시간의 뒤쪽이 앞쪽보다 빨라요"
    return null
}

/** 비율 레시피 하나: 푸어마다 원두의 몇 배까지 부을지 (웹 flags.ratioR) */
data class Ratio(
    val dose: Double = 12.0, val x: List<Double> = STYLES.getValue("보통"), val at: List<Double?> = listOf(0.0, 35.0, 65.0, 95.0),
    val endMin: Double = 150.0, val endMax: Double = 180.0, val temp: Double = 93.0,
) {
    val style get() = STYLES.entries.firstOrNull { it.value == x }?.key

    fun set(i: Int, v: Double): Ratio {
        val lo = if (i > 0) x[i - 1] + .5 else .5
        val hi = if (i < x.lastIndex) x[i + 1] - .5 else 30.0
        return copy(x = x.toMutableList().also { it[i] = (Math.round(v * 2) / 2.0).coerceIn(lo, max(lo, hi)) })
    }
    fun time(i: Int, v: Double?): Ratio {
        if (i == 0) return this
        val lo = (at.take(i).filterNotNull().lastOrNull() ?: 0.0) + 5
        val hi = (at.drop(i + 1).filterNotNull().firstOrNull() ?: 905.0) - 5
        return copy(at = at.toMutableList().also { it[i] = v?.coerceIn(lo, max(lo, hi)) })
    }
    fun styled(name: String): Ratio {
        val v = STYLES.getValue(name)
        if (x.size == v.size) return copy(x = v)
        val f = v.last() / x.last(); var prev = 0.0
        return copy(x = x.mapIndexed { i, a -> (if (i == 0) a else Math.round(a * f * 2) / 2.0).coerceAtLeast(prev + .5).also { prev = it } })
    }
    fun add() = copy(x = x + min(33.0, x.last() + 3), at = at + at.last()?.plus(30), endMin = endMin + 30, endMax = endMax + 30)
    fun drop() = if (x.size <= 2) this else copy(x = x.dropLast(1), at = at.dropLast(1))

    fun recipe(d: Double = dose): Recipe {
        val g = x.map { Math.round(d * it).toDouble() }
        val pours = x.mapIndexed { i, a ->
            Pour(
                if (i == 0) "뜸" else if (i == x.lastIndex) "마지막 푸어" else "${i}차 푸어", g[i], at.getOrNull(i),
                tip = if (i == 0) "${g[0].n()}g(원두 ×${a.n()})을 가운데부터 천천히 부어 원두 전체를 고르게 적셔요."
                else "${(g[i] - g[i - 1]).n()}g을 부어 총 ${g[i].n()}g(원두 ×${a.n()})을 맞춰요. 가운데에서 바깥으로 작은 원을 그리며 부어요.",
            )
        }
        return Recipe(
            "ratio", "비율 레시피 · ${d.n()}g", "내 레시피 · 원두 배수로 적기", "비율", "", d, "${temp.n()}℃",
            "원두 ${d.n()}g, 물 ${temp.n()}℃. 푸어마다 원두 몇 배까지 부을지(누적)로 적어 둔 레시피예요. 원두 g를 바꾸면 g가 따라가요.", "", endMin, endMax, pours, ratio = true,
        )
    }

    fun toJson(): JSONObject = JSONObject().put("dose", dose).put("x", JSONArray(x)).put("at", JSONArray().apply { at.forEach { put(it ?: JSONObject.NULL) } }).put("endMin", endMin).put("endMax", endMax).put("temp", temp)

    companion object {
        val STYLES = linkedMapOf("산뜻" to listOf(2.5, 7.0, 11.0, 17.0), "보통" to listOf(2.5, 6.5, 10.5, 16.0), "진하게" to listOf(2.5, 6.0, 10.0, 15.0))
        fun from(o: JSONObject?): Ratio {
            val d = Ratio(); val x = o?.optJSONArray("x") ?: return d
            if (x.length() < 2) return d
            val a = o.optJSONArray("at")?.takeIf { it.length() == x.length() }
            return Ratio(
                o.num("dose") ?: d.dose, List(x.length()) { x.optDouble(it, 1.0) }, List(x.length()) { i -> if (a == null) i * 30.0 else if (a.isNull(i)) null else a.optDouble(i, 0.0) },
                o.num("endMin") ?: d.endMin, o.num("endMax") ?: d.endMax, o.num("temp") ?: d.temp,
            )
        }
    }
}

/** 레시피북: 기본 레시피 + 내 레시피 + 비율 레시피와 순서·숨김·즐겨찾기 */
data class Book(
    val lib: List<Recipe> = emptyList(), val own: List<Recipe> = emptyList(), val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(), val fav: Set<String> = emptySet(), val ratio: Ratio = Ratio(),
    /** 내가 정한 목표 커피액 */ val coffee: Map<String, Double> = emptyMap(),
) {
    fun band(r: Recipe): Pair<Double, Double>? = coffee[r.key]?.let { it to it } ?: r.cupTarget
    val all by lazy { own + lib + ratio.recipe() }
    /** 숨긴 것을 빼고 정한 순서대로. 새로 만든 내 레시피는 맨 위, 새 기본 레시피는 맨 아래 (웹 orderedRecipes) */
    val shown by lazy {
        val a = all.filter { it.key !in hidden }
        if (order.isEmpty()) a else {
            val pos = order.withIndex().associate { it.value to it.index }
            val (known, new) = a.partition { it.key in pos }
            new.filter { it.own } + known.sortedBy { pos[it.key] } + new.filter { !it.own }
        }
    }
    val away by lazy { all.filter { it.key in hidden } }
    fun find(id: String) = all.find { it.id == id }
    /** 드리퍼 묶음 순서로 */
    fun grouped(l: List<Recipe>) = l.groupBy { it.group }.toList().sortedBy { Recipe.GROUPS.indexOf(it.first) }.map { it.second }

    companion object {
        private val RENAMED = mapOf("n:더 네오 브루 · 20g" to "n:테츠 10푸어 · 20g")
        fun library(ctx: Context) = JSONArray(ctx.assets.open("recipes.json").use { it.readBytes().decodeToString() }).let { a -> (0 until a.length()).mapNotNull { recipeFrom(a.getJSONObject(it)) } }
        fun keys(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }.map { RENAMED[it] ?: it }.distinct()
        fun from(o: JSONObject, lib: List<Recipe>): Book {
            val f = o.optJSONObject("flags"); val r = o.optJSONArray("recipes")
            return Book(
                lib, if (r == null) emptyList() else (0 until r.length()).mapNotNull { i -> r.optJSONObject(i)?.let(::recipeFrom) }, keys(o.optJSONArray("order")),
                keys(o.optJSONArray("hidden")).toSet(), keys(f?.optJSONArray("fav")).toSet(), Ratio.from(f?.optJSONObject("ratioR")),
                f?.optJSONObject("cupTg")?.let { t -> t.keys().asSequence().associate { (RENAMED[it] ?: it) to t.optDouble(it, 0.0) }.filterValues { it > 0 } }.orEmpty(),
            )
        }
    }
}

/** 실제로 부은 결과 한 줄 */
data class Step(val name: String, val target: Double, val targetMax: Double?, val at: Double?, val startT: Double?, val endT: Double?, val endW: Double?) {
    val off get() = endW?.let { if (it < target) it - target else if (it > (targetMax ?: target)) it - (targetMax ?: target) else 0.0 }
    /** ±5g 안 */
    val hit get() = off?.let { abs(it) <= 5 }
    val late get() = if (at != null && startT != null) startT - at else null
}

/** 100점: 목표 g 40 · 타이밍 30 · 고른 유량 20 · 끝난 시간 10. 없는 항목은 빼고 셈 (웹 scoreOf) */
fun scoreOf(steps: List<Step>, samples: List<com.keendult.pour.test.scale.Sample>, t: Double, endMin: Double?, endMax: Double?): Int? =
    partsOf(steps, samples, t, endMin, endMax)?.let { l -> Math.round(l.sumOf { it.max * it.got } / l.sumOf { it.max } * 100).toInt() }

/** 점수의 한 항목. [got] = 0~1 */
class Mark(val name: String, val max: Double, val got: Double)

/** 항목마다 몇 점인지. 모두 더하면 [score]가 되게 나눔 */
fun Record.points(): List<Pair<String, Int>>? {
    val sc = score ?: return null; val l = partsOf(steps, samples, seconds, span?.first, span?.second) ?: return null
    val sum = l.sumOf { it.max }; val v = l.map { it.max * it.got / sum * 100 }; val n = v.map { it.toInt() }.toIntArray(); val rest = sc - n.sum()
    if (rest !in 0..l.size) return l.mapIndexed { i, p -> p.name to n[i] }
    v.indices.sortedByDescending { v[it] - n[it] }.take(rest).forEach { n[it]++ }
    return l.mapIndexed { i, p -> p.name to n[i] }
}

fun partsOf(steps: List<Step>, samples: List<com.keendult.pour.test.scale.Sample>, t: Double, endMin: Double?, endMax: Double?): List<Mark>? {
    if (steps.isEmpty() || steps.any { it.at == null }) return null
    val parts = ArrayList<Mark>()
    parts += Mark("목표 g", 40.0, steps.sumOf { s -> s.off?.let { max(0.0, 1 - max(0.0, abs(it) - 5) / 9) } ?: 0.0 } / steps.size)
    val tm = steps.drop(1)
    if (tm.isNotEmpty()) parts += Mark("타이밍", 30.0, tm.sumOf { s -> s.late?.let { max(0.0, 1 - max(0.0, abs(it) - 3) / 12) } ?: 0.0 } / tm.size)
    if (samples.size > 4 && steps.any { it.endT != null }) {
        val fl = flows(samples); val even = steps.mapNotNull { evenOf(it, samples, fl) }
        if (even.isNotEmpty()) parts += Mark("고른 유량", 20.0, even.average())
    }
    if (endMin != null && endMax != null) parts += Mark("끝난 시간", 10.0, max(0.0, 1 - (if (t < endMin) endMin - t else if (t > endMax) t - endMax else 0.0) / 30))
    return parts
}
private fun flows(samples: List<com.keendult.pour.test.scale.Sample>): List<Double> { var j = 0; return samples.mapIndexed { i, p -> while (j < i && p.t - samples[j].t >= 1 && p.t - samples[j + 1].t >= 1) j++; val dt = p.t - samples[j].t; if (dt > 0) max(0.0, (p.w - samples[j].w) / dt) else 0.0 } }
/** 푸어 하나의 물줄기가 얼마나 골랐는지 0~1. 너무 짧으면 null */
fun evenOf(s: Step, samples: List<com.keendult.pour.test.scale.Sample>, fl: List<Double> = flows(samples)): Double? {
    if (s.startT == null || s.endT == null || s.endT - s.startT < 3) return null
    val v = samples.indices.filter { samples[it].t > s.startT + 1 && samples[it].t < s.endT - .5 }.map { fl[it] }
    if (v.size < 3) return null
    val m = v.average(); if (m < .5) return null
    return max(0.0, 1 - sqrt(v.sumOf { (it - m) * (it - m) } / v.size) / m / .6)
}
