package com.keendult.pour.test.data

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

// 웹 index.html의 분쇄도 추천·예상 TDS와 같은 계산 (web-brew.json으로 맞춰 봄)

val ACID = listOf("sour" to "신맛", "bal" to "균형", "bitter" to "쓴맛·떫음")
val BODY = listOf("thin" to "묽음", "ok" to "적당", "heavy" to "무거움")
const val BASE_UM = 1150

private fun same(a: String?, b: String?) = !a.isNullOrBlank() && a.trim().equals(b?.trim(), true)
internal fun num(s: String?) = s?.trim()?.let { Regex("^-?\\d*\\.?\\d+").find(it)?.value?.toDoubleOrNull() }
fun setText(v: Double): String = java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** 끝난 시간이 목표보다 이르면 −1, 늦으면 1, 맞거나 모르면 0 */
val Record.early: Int get() { val (a, b) = span ?: return 0; return if (seconds <= 0 || atCup || halted) 0 else if (seconds < a - 10) -1 else if (seconds > b + 10) 1 else 0 }

/** 최근에 쓴 순서 */
fun grinders(l: List<Record>) = (l.mapNotNull { r -> r.grinder?.let { r.date to it } } + Measured.all.filter { it.grinder.isNotEmpty() }.map { it.ts to it.grinder }).sortedByDescending { it.first }.map { it.second }.distinctBy { it.lowercase() }

/** 그라인더 숫자 ↔ µm(부피 기준). 입자 분석 기록에서, 없으면 추출 기록에 적힌 µm에서 */
class Calib(l: List<Record>, val grinder: String, measured: List<Grind> = Measured.shown) {
    val pts = (measured.filter { same(it.grinder, grinder) && it.number != null }.map { it.number!! to it.stats.d50 }.ifEmpty { l.filter { same(it.grinder, grinder) && it.grindUm != null && num(it.setting) != null }.map { num(it.setting)!! to it.grindUm!! } })
        .groupBy { it.first }.map { (k, v) -> k to v.map { it.second }.average() }.sortedBy { it.first }
    private val dec = min(2, pts.maxOfOrNull { setText(it.first).substringAfter('.', "").length } ?: 0)
    private fun rd(v: Double) = 10.0.pow(dec).let { Math.round(v * it) / it }
    /** 한 단계 곱게 갈 때 숫자가 느는지(1) 주는지(−1) */
    private val mill = Mills.find(grinder)
    fun text(v: Double) = mill?.takeIf { it.fits(v) }?.text(v) ?: setText(v)
    private val finer = if (pts.size >= 2 && pts.last().second < pts.first().second) 1 else -1
    /** 24.5처럼 반 칸을 쓰면 반 칸을 살림 (웹은 정수로 반올림) */
    fun next(x: Double, dir: Int) = if (dir == 0) x else if (mill != null && mill.fits(x)) mill.move(x, dir) else (if (dir < 0) x + finer else x - finer).let { if (x == Math.floor(x)) rd(it) else it }
    fun um(set: String?): Int? {
        val x = num(set) ?: return null
        pts.find { it.first == x }?.let { return Math.round(it.second).toInt() }
        if (pts.size < 2) return null
        val i = pts.indexOfFirst { it.first > x }.let { if (it < 0) pts.lastIndex else max(1, it) }
        val (a, b) = pts[i - 1] to pts[i]
        return Math.round(a.second + (b.second - a.second) * (x - a.first) / (b.first - a.first)).toInt()
    }
    fun set(um: Double): Double? {
        var best: Pair<Double, Double>? = null
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]; if (a.second == b.second) continue
            val t = (um - a.second) / (b.second - a.second); val x = a.first + t * (b.first - a.first)
            if (t in 0.0..1.0) return rd(x)
            if (best == null || abs(t - .5) < best.second) best = x to abs(t - .5)
        }
        return best?.let { rd(it.first) }
    }
}

data class Advice(val dir: Int, val time: Int, val tip: String)

/** 다이얼을 아는 그라인더로 아직 맛이 좋았던 적이 없으면, 맛을 보고 한 칸씩 찾아감. -1 곱게, 1 굵게 */
private fun Record.seek(all: List<Record>, on: Boolean): Int {
    if (!on || halted || early != 0 || acid != "sour" && acid != "bitter") return 0
    val m = Mills.find(grinder) ?: return 0; if (num(setting)?.let(m::fits) != true) return 0
    if (all.any { it.id != id && it.acid == "bal" && Mills.find(it.grinder) === m }) return 0
    return if (acid == "sour") -1 else 1
}
/** 끝난 시간과 맛으로 다음에 바꿀 것 */
fun Record.advice(all: List<Record>? = null): Advice {
    val go = seek(all.orEmpty(), all != null)
    val tm = early; var dir = tm; var tip = ""
    fun up() = tempC?.let { "${it.n()}℃ → ${min(100.0, it + 2).n()}~${min(100.0, it + 3).n()}℃" } ?: "2~3℃"
    fun dn() = tempC?.let { "${it.n()}℃ → ${(it - 3).n()}~${(it - 2).n()}℃" } ?: "2~3℃"
    when {
        go != 0 -> dir = go
        acid == "sour" && tm == 0 -> tip = "분쇄도는 그대로, 온도를 ${up()}로 올리거나 물을 조금 늘려 보세요."
        acid == "bitter" && tm == 0 -> tip = "분쇄도는 그대로, 온도를 ${dn()}로 낮추거나 물을 조금 줄여 보세요."
        acid == "bitter" && tm == -1 -> { dir = 0; tip = "빨리 빠졌는데 쓰다면 물길이 났을 수 있어요. 분쇄도는 그대로, 물줄기를 부드럽게 해 보세요." }
        acid == "sour" && tm == 1 -> tip = "늦게 빠졌는데 시다면 미분이 막았을 수 있어요."
    }
    if (body == "thin") tip += (if (tip.isEmpty()) "" else " ") + "묽었다면 원두를 0.5~1g 늘려 보세요."
    else if (body == "heavy") tip += (if (tip.isEmpty()) "" else " ") + "무거웠다면 원두를 조금 줄여 보세요."
    return Advice(dir, tm, tip)
}

/** 결과 화면의 한 줄 */
fun Record.nextText(all: List<Record>): String {
    val a = advice(all); val x = num(setting)
    if (halted || span == null && acid == null && body == null) return ""   // 다 내리지 않은 것으로는 다음 분쇄도를 말하지 않음
    val word = if (a.dir < 0) "곱게" else "굵게"
    val t = if (a.dir != 0 && x != null) "다음엔 ${Calib(all, grinder.orEmpty()).let { it.text(it.next(x, a.dir)) }} (한 단계 $word)" else if (a.dir != 0) "다음엔 한 단계 $word"
        else if (a.time == 0 && a.tip.isEmpty() && (acid == "bal" || acid == null && body == null && rating == 0)) (if (x != null) "다음에도 ${Calib(all, grinder.orEmpty()).text(x)} 그대로" else "지금 분쇄도 그대로") else ""
    return listOf(t, a.tip).filter { it.isNotEmpty() }.joinToString(" · ")
}
/** 다시 내릴 때 넣어 둘 분쇄도 */
fun Record.nextSetting(all: List<Record>): String? { val x = num(setting) ?: return setting; return Calib(all, grinder.orEmpty()).let { it.text(it.next(x, advice(all).dir)) } }

/** [set] 추천 숫자(또는 지난번에 적은 말), [um] 추천 굵기 */
data class GrindRec(val set: String? = null, val um: Int? = null, val why: String = "", val note: Boolean = false)

private val Record.rank get() = rating * 100.0 + (if (early == 0) 50 else 0) + (score ?: 0) / 10.0

fun grindRec(r: Recipe, grinder: String, bean: String, all: List<Record>): GrindRec {
    val hist = all.filter { !it.halted && it.name == r.name && !it.setting.isNullOrEmpty() && it.beanId == bean }.sortedByDescending { it.date }
    val mine = hist.filter { same(it.grinder, grinder) }
    val c = Calib(all, grinder)
    if (mine.isNotEmpty()) {
        val last = mine[0]; val x = num(last.setting); val a = last.advice(all)
        var why: String; val set: String
        if (x == null) { set = last.setting!!; why = "지난번 분쇄도 ${last.setting}로 내렸어요." } else {
            set = c.text(c.next(x, a.dir))
            val taste = ACID.find { it.first == last.acid }?.let { " · " + it.second }.orEmpty()
            why = "지난번 ${c.text(x)} · ${clock(last.seconds)}$taste${if (a.time < 0) " (빨리 끝남)" else if (a.time > 0) " (늦게 끝남)" else ""}. " +
                (if (a.dir != 0) "한 단계 ${if (a.dir < 0) "곱게" else "굵게"} 가요." else "분쇄도는 그대로 가요.") + (if (a.tip.isEmpty()) "" else " " + a.tip.removePrefix("분쇄도는 그대로, "))
        }
        val best = mine.maxBy { it.rank }
        if (best !== last && best.rank > last.rank && best.setting != set) why += " (가장 좋았던 기록: ${best.setting}${if (best.rating > 0) " · 평가 ${best.rating}" else ""} · ${clock(best.seconds)})"
        return GrindRec(set, c.um(set), why)
    }
    if (r.grindNote.isNotEmpty()) return GrindRec(why = r.grindNote, note = true)
    val other = hist.firstOrNull { it.early == 0 && it.grindUm != null }
    val (um, why) = when {
        other != null -> Math.round(other.grindUm!!).toInt() to "${other.grinder} ${other.setting}(약 ${other.grindUm!!.n()}µm) 기록이 목표 시간 안에 끝났던 기록을 이 그라인더로 바꾼 값이에요."
        r.grindUm != null -> Math.round((r.grindUm!!.first + r.grindUm!!.second) / 2).toInt() to "레시피 권장 ${r.grindUm!!.first.n()}~${r.grindUm!!.second.n()}µm 가운데 값이에요."
        else -> BASE_UM to "레시피에 권장값이 없어 ${BASE_UM}µm로 잡았어요."
    }
    val s = c.set(um.toDouble())
    return GrindRec(s?.let(c::text), if (s != null) c.um(setText(s)) ?: um else um, why + if (s == null) " 이 그라인더 숫자로 바꾸려면 입자 분석으로 측정한 기록이 두 개 필요해요." else "")
}
/** 다른 그라인더로 더 좋았던 기록 */
fun betterGrinder(r: Recipe, grinder: String, bean: String, all: List<Record>): Record? {
    fun rk(h: Record) = h.rating * 100 + if (h.early == 0) 50 else 0
    val hs = all.filter { !it.halted && it.name == r.name && it.grinder != null && !it.setting.isNullOrEmpty() && it.beanId == bean }
    val cur = hs.filter { same(it.grinder, grinder) }.maxOfOrNull(::rk) ?: -1
    return hs.filter { !same(it.grinder, grinder) && rk(it) >= 50 }.maxByOrNull(::rk)?.takeIf { rk(it) > cur }
}

// ---------- 예상 농도 ----------
private val ROAST = mapOf("약" to 1.0, "약중" to 1.01, "중" to 1.02, "중강" to 1.035, "강" to 1.05)
/** '90~92℃ → 70℃' → 91 (처음 온도) */
fun tempOf(s: String): Double? {
    val m = Regex("(\\d{2,3})(?:\\s*[~\\-–]\\s*(\\d{2,3}))?").find(s) ?: return null
    val a = m.groupValues[1].toInt(); val b = m.groupValues[2].toIntOrNull() ?: a
    return if (a >= 60 && b <= 100) Math.round((a + b) / 2.0).toDouble() else null
}

/** 예상에 쓰는 값들. 내린 기록이나 준비 화면에서 만듦 */
data class Cup(
    val name: String, val dose: Double, /** 부은 물 */ val water: Double, val bev: Double? = null, val bypass: Double = 0.0, val tds: Double? = null, val immersed: Boolean = false,
    val um: Double? = null, val temp: Double? = null, val level: String? = null, val waterId: String? = null, val ppm: Double = 0.0, val time: Double? = null, val span: Pair<Double, Double>? = null,
)
data class Tds(val tds: Double, val ey: Double, /** 재서 적은 TDS의 수율 */ val measured: Double?, /** 비율과 조건만 본 예상 */ val plain: Double, val times: Int, val k: Double, val same: Boolean, val factors: String, val lo: Double, val hi: Double)

class TdsModel(private val all: List<Record>, private val recipe: (String) -> Recipe?, private val level: (String?) -> String?) {
    private class Y(val cup: Double, val ey: Double, val tds: Double, val m: Double?)
    fun of(r: Record) = Cup(r.name, r.realDose, r.poured, r.bev, r.bypass, r.tds, r.immersed, r.grindUm, r.tempC, level(r.beanId), r.waterId, r.ppm, r.seconds.takeIf { it > 0 && !r.fromBook }, r.span)
    private fun yield(c: Cup): Y? {
        if (c.dose <= 0 || c.water <= 0) return null
        val bev = c.bev?.takeIf { it > 0 } ?: max(1.0, c.water - c.dose * 2)
        val ey = 23 * (1 - exp(-.10 * bev / c.dose)); val cup = bev + c.bypass
        return Y(cup, ey, ey * c.dose / cup, c.tds?.let { if (c.immersed && c.bypass == 0.0) it / (100 - it) * c.water / c.dose * 100 else it * cup / c.dose })
    }
    private fun factors(c: Cup): List<Triple<String, Double, String>> = buildList {
        val rc = recipe(c.name)
        c.um?.let { add(Triple("분쇄도", ((rc?.grindUm?.let { g -> (g.first + g.second) / 2 } ?: BASE_UM.toDouble()) / it).pow(.3).coerceIn(.88, 1.12), "≈${Math.round(it)}µm")) }
        c.temp?.let { add(Triple("물 온도", (1 + .005 * (it - (rc?.let { r -> tempOf(r.temp) } ?: 92.0))).coerceIn(.95, 1.05), "${it.n()}℃")) }
        ROAST[c.level]?.let { x -> add(Triple("로스팅", x, LEVELS.first { it.first == c.level }.second)) }
        if (c.time != null && c.span != null) add(Triple("시간", (c.time / ((c.span.first + c.span.second) / 2)).pow(.15).coerceIn(.93, 1.07), clock(c.time)))
    }
    private fun List<Triple<String, Double, String>>.f() = fold(1.0) { a, x -> a * x.second }

    fun est(c: Cup, id: String? = null): Tds? {
        val y = yield(c) ?: return null; val fs = factors(c); val f = fs.f()
        val known = all.filter { it.id != id && !it.halted && it.tds != null && !it.tdsOff && !it.immersed }.mapNotNull { h -> val q = of(h); yield(q)?.let { Triple(h, it.m!! / (it.ey * factors(q).f()), 0) } }
            .filter { it.second in .8..1.25 }.sortedByDescending { it.first.date }
        val sw = if (c.waterId != null) known.filter { it.first.waterId == c.waterId } else emptyList()
        val pool = if (sw.size >= 2) sw else known
        val same = pool.filter { it.first.name == c.name }; val use = (if (same.size >= 2) same else pool).take(10)
        val k = if (use.isEmpty()) 1.0 else com.keendult.pour.test.scale.median(use.map { it.second })
        val wa = if (c.ppm > 0 && !(use.isNotEmpty() && sw.size >= 2)) c.ppm / 1e4 else 0.0
        val t = y.tds * f * k + wa
        val rel = (if (use.isNotEmpty()) max(.025, .07 / sqrt(use.size.toDouble())) else .07) + if (c.um != null) 0.0 else .03
        val txt = fs.joinToString(" · ") { (n, x, v) -> val d = Math.round((x - 1) * 100); "$n $v ${if (d > 0) "+$d" else if (d < 0) "$d" else "±0"}%" }
        return Tds(t, y.ey * f * k, y.m, y.tds * f + wa, use.size, k, same.size >= 2, txt, t * (1 - rel), t * (1 + rel))
    }
}
