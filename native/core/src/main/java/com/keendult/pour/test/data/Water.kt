package com.keendult.pour.test.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * 물 (웹 3.10과 같은 값·같은 식)
 *  - 생수 한 줄 = 수원지(공장) 하나, 값은 제조사·공식 판매처 라벨 범위 그대로
 *  - 경도(탄산칼슘 기준) = 칼슘×2.497 + 마그네슘×4.118, SCA 권장 50~175 (목표 68)
 *  - 농축액 1 g/L = +30 ppm, 1방울 0.065 g. 경도·알칼리도는 측정값으로만
 */
data class Range(val lo: Double, val hi: Double) {
    operator fun plus(o: Range) = Range(lo + o.lo, hi + o.hi)
    operator fun times(k: Double) = Range(lo * k, hi * k)
    fun text() = if (lo.roundToInt() == hi.roundToInt()) "${lo.roundToInt()}" else "${lo.roundToInt()}~${hi.roundToInt()}"
}
private fun r(a: Double, b: Double) = Range(a, b)

data class Bottled(val id: String, val brand: String, val source: String, val ca: Range, val mg: Range, val na: Range, val k: Range, val from: String, val hco3: Double? = null) {
    val hard get() = ca * 2.497 + mg * 4.118
    val ions get() = ca + mg + na + k
}
data class Conc(val id: String, val name: String, val ca: Boolean, val mg: Boolean, val taste: String) {
    val short get() = name.replace(Regex(" \\[.\\]$"), "")
}

const val WATER_DATE = "2026.12.07"
val BOTTLED = listOf(
    Bottled("sd", "제주삼다수", "제주 제주시 조천읍", r(2.5, 4.0), r(1.7, 3.5), r(4.0, 7.2), r(1.5, 3.4), "제주개발공사 공식몰"),
    Bottled("bs", "백산수", "백두산 (중국 지린성)", r(3.0, 5.8), r(2.1, 5.4), r(4.0, 12.0), r(1.4, 5.3), "농심 백산수 공식"),
    Bottled("pc", "강원 평창수", "평창 봉평면 진조리", r(14.05, 18.15), r(2.49, 3.44), r(6.02, 7.21), r(0.65, 0.72), "병 라벨 표기(판매 상세 이미지)"),
    Bottled("oh", "아워홈 지리산수", "산청 시천면", r(15.6, 25.0), r(1.8, 3.0), r(3.4, 5.3), r(0.9, 1.6), "아워홈 스토어 상세"),
    Bottled("mb", "몽베스트", "포천 이동면", r(7.6, 12.2), r(1.2, 1.3), r(5.1, 6.7), r(0.4, 0.7), "몽베스트 공식 브랜드스토어 상세"),
    Bottled("ic", "아이시스", "씨에이치음료 · 청주 미원면", r(11.2, 16.9), r(3.7, 5.4), r(1.3, 2.0), r(0.4, 0.8), "롯데칠성 직영(GS샵) 상세"),
    Bottled("ms1", "맑은샘수", "한국청정음료 · 포천", r(8.1, 13.5), r(1.1, 1.3), r(4.7, 6.7), r(0.4, 0.7), "팔도 공식"),
    Bottled("ms2", "맑은샘수", "포천음료 · 포천", r(21.5, 37.9), r(2.6, 4.7), r(8.4, 11.5), r(0.7, 2.0), "팔도 공식"),
    Bottled("sp1", "스파클", "(주)대정 · 천안 동남구 성남면", r(10.5, 33.2), r(1.9, 14.0), r(8.2, 14.2), r(0.9, 2.7), "스파클 공식 (무기물질 함량)"),
    Bottled("dg", "딥스 그린", "해양심층수 · 속초 · 표기 경도 100", r(5.0, 9.0), r(15.0, 26.0), r(3.0, 11.0), r(4.0, 9.0), "글로벌심층수 공식"),
    Bottled("db", "딥스 블루", "해양심층수 · 속초 · 표기 경도 150", r(6.0, 14.0), r(24.0, 36.0), r(5.0, 16.0), r(7.0, 13.0), "글로벌심층수 공식"),
    Bottled("do", "딥스 골드", "해양심층수 · 속초 · 표기 경도 200", r(10.0, 18.0), r(33.0, 48.0), r(7.0, 22.0), r(10.0, 18.0), "글로벌심층수 공식"),
    Bottled("jy", "제주용암수", "용암해수 · 제주 구좌읍 · 표기 경도 200", r(66.0, 66.0), r(9.0, 9.0), r(10.0, 10.0), r(22.0, 22.0), "병 라벨(2L 칼슘 132·마그네슘 18·나트륨 20·칼륨 44mg)을 1L로 환산"),
    Bottled("ev", "에비앙", "프랑스 에비앙", r(80.0, 80.0), r(26.0, 26.0), r(6.5, 6.5), r(1.0, 1.0), "에비앙 공식", 360.0),
)
val CONCS = listOf(
    Conc("tonik", "TONIK [T]", true, true, "산미 · 밝음 · 쥬시"),
    Conc("konflux", "KONFLUX [K]", true, false, "질감 · 깊이 · 단맛"),
    Conc("ph32", "pH.32do", false, true, "APAX × 32do"),
    Conc("jamm", "JAMM [J]", true, true, "바디 · 단맛 · 크리미"),
    Conc("lylac", "LYLAC [L]", false, true, "꽃향 · 실키 · 긴 여운"),
)
const val Z_MIN = 50.0
const val Z_MAX = 175.0
const val IDEAL = 68.0
const val DKH = 17.85
private const val PPM = 30.0
const val DROP_G = 0.065

data class Mix(val conc: String, val gl: Double, val unit: String = "d")
data class Tap(val area: String, val plant: String, val hard: Double, val lo: Double, val hi: Double)
data class Filter(val at: Long, val days: Int)
data class Meas(val at: Long, val gh: Double?, val kh: Double?, val tds: Double?, val fd: Int?)

data class Water(
    val id: String, val name: String, val isTap: Boolean = false, val parts: List<Pair<String, Double>> = emptyList(), val cz: List<Mix> = emptyList(),
    val gh: Double? = null, val kh: Double? = null, val tds: Double? = null, val tap: Tap? = null, val filter: Filter? = null, val meas: List<Meas> = emptyList(),
    val created: Long = 0, val more: String = "",
) {
    /** 필터 N일째 */
    fun filterDay(now: Long = System.currentTimeMillis()) = filter?.let { max(1, floor((today0(now) - today0(it.at)) / DAY).toInt() + 1) }
}

private class Part(val name: String, val hard: Range?, val ions: Range, val hco3: Double?, val tap: Water?, val approx: Boolean)

/** 물 하나의 숫자. hard가 null이면 모름 */
class WaterInfo(
    val hard: Range?, val ions: Range, val add: Double, val concs: List<Pair<Conc, Double>>, val approx: Boolean, val isTap: Boolean,
    val gh: Double?, val kh: Double?, val khFrom: String, val tds: Double?, val filterOf: Water?, val partNames: List<Pair<String, Double>>,
) {
    val soft get() = ions.hi <= 30
    /** 막대에 그릴 범위: 측정값이 있으면 그것 */
    val bar get() = gh?.let { Range(it, it) } ?: hard?.let { if (isTap) Range(0.0, it.hi) else it }
    val verdict: String? get() {
        val h = gh?.let { Range(it, it) } ?: hard?.takeIf { !approx && !isTap && concs.isEmpty() } ?: return null
        return when { h.hi < Z_MIN -> "많이 연함"; h.lo > Z_MAX -> "센 물"; h.lo < Z_MIN || h.hi > Z_MAX -> "걸쳐 있음"; else -> "권장 범위" }
    }
    val hardText get() = when {
        gh != null -> "경도 ${gh.roundToInt()}"
        hard == null -> "경도 모름"
        isTap -> "경도 약 ${hard.hi.roundToInt()} 이하"
        else -> "경도 ${if (approx) "약 " else ""}${hard.text()}"
    }
    val hardNote get() = when {
        gh != null -> "측정값"
        hard == null -> if (isTap) "재 보면 여기에 나와요" else "섞은 물을 재 보면 여기에 나와요"
        isTap || approx -> "수돗물 값 기준 · 대략"
        concs.any { it.first.ca || it.first.mg } -> "+ 농축액 (${listOfNotNull("칼슘".takeIf { concs.any { c -> c.first.ca } }, "마그네슘".takeIf { concs.any { c -> c.first.mg } }).joinToString("·")})"
        else -> ""
    }
    val khText get() = kh?.let { "알칼리도 ${(it / DKH).g()} dKH (${it.roundToInt()} mg/L) · $khFrom" } ?: tds?.let { "TDS ${it.roundToInt()} ppm · 측정값" }
}

fun Water.info(all: List<Water>): WaterInfo {
    val cs = cz.mapNotNull { m -> CONCS.find { it.id == m.conc }?.takeIf { m.gl > 0 }?.let { it to m.gl } }
    val add = cs.sumOf { it.second } * PPM
    if (isTap) return WaterInfo(tap?.takeIf { it.hard > 0 }?.let { Range(it.lo, it.hi) }, Range(0.0, 0.0), add, cs, false, true, gh, kh, "측정값", tds, this, emptyList())
    val ps = parts.filter { it.second > 0 }.mapNotNull { (id, p) ->
        val q = if (id.startsWith("t:")) all.find { it.isTap && it.id == id.drop(2) }?.let { w ->
            val i = w.info(all); Part(w.name, i.gh?.let { Range(it, it) } ?: i.hard, Range(0.0, 0.0), null, w, i.gh == null)
        } else BOTTLED.find { it.id == id }?.let { Part(it.brand, it.hard, it.ions, it.hco3, null, false) }
        q?.let { it to p }
    }
    val sum = ps.sumOf { it.second }.takeIf { it > 0 } ?: 1.0
    var h = Range(0.0, 0.0); var io = Range(0.0, 0.0)
    ps.forEach { (q, p) -> q.hard?.let { h += it * (p / sum) }; io += q.ions * (p / sum) }
    val known = ps.isNotEmpty() && ps.all { it.first.hard != null }
    var k = kh; var from = "측정값"
    if (k == null && cs.isEmpty() && ps.isNotEmpty() && ps.all { it.first.hco3 != null }) { k = ps.sumOf { it.first.hco3!! * .82 * it.second / sum }; from = "공식 중탄산" }
    return WaterInfo(h.takeIf { known }, io, add, cs, ps.any { it.first.approx && it.first.hard != null }, false, gh, k, from, null, ps.firstNotNullOfOrNull { it.first.tap }, ps.map { it.first.name to it.second })
}

fun Water.mixText(i: WaterInfo): String {
    val c = i.concs.joinToString(" · ") { "${it.first.short} ${it.second.g()} g/L" }
    val a = when {
        isTap -> "정수기·수돗물" + (tap?.let { t -> " · ${t.plant.ifEmpty { t.area.ifEmpty { "수돗물" } }} ${t.hard.roundToInt()} 기준" } ?: "")
        i.partNames.size > 1 -> i.partNames.joinToString(" · ") { "${it.first} ${it.second.roundToInt()}%" }
        c.isNotEmpty() -> i.partNames.firstOrNull()?.first.orEmpty()
        else -> BOTTLED.find { it.id == parts.firstOrNull()?.first }?.source ?: i.partNames.firstOrNull()?.first.orEmpty()
    }
    return listOf(a, c).filter { it.isNotEmpty() }.joinToString(" + ")
}

/** 원두에 권하는 경도 (출발점) */
fun hardFor(b: Bean): Range =
    if (b.level == "중강" || b.level == "강" || Regex("내추럴|natural|무산소|anaerob|허니|honey|발효|ferment", RegexOption.IGNORE_CASE).containsMatchIn(b.process)) Range(80.0, 130.0) else Range(50.0, 90.0)

/** 두세 가지 물의 비율을 목표 68에 가장 가깝게 */
fun bestParts(ids: List<String>, all: List<Water>): List<Double> {
    if (ids.size < 2) return ids.map { 100.0 }
    val step = if (ids.size > 2) 5 else 1
    var best = listOf<Double>(); var bd = Double.MAX_VALUE
    for (a in 0..100 step step) for (b in 0..100 - a step step) {
        val c = 100 - a - b
        if (ids.size < 3 && c > 0) continue
        val p = listOf(a, b, c).take(ids.size).map { it.toDouble() }
        val h = Water("", "", parts = ids.zip(p)).info(all).hard ?: continue
        val d = abs((h.lo + h.hi) / 2 - IDEAL)
        if (d < bd - 1e-9) { bd = d; best = p }
    }
    return best.ifEmpty { ids.map { 100.0 / ids.size } }
}

/** 기록에 남기는 물 사본 (웹 waterSnap과 같은 모양) */
fun Water.snap(all: List<Water>): JSONObject {
    val i = info(all); val o = JSONObject().put("id", id).put("name", name)
    if (isTap) o.put("kind", "tap")
    o.put("parts", JSONArray().apply { if (!isTap) parts.forEach { put(JSONArray().put(it.first).put(it.second)) } })
    if (cz.isNotEmpty()) o.put("cz", JSONArray().apply { cz.forEach { put(JSONArray().put(it.conc).put(it.gl)) } })
    fun rr(v: Double) = v.roundToInt()
    if (isTap) {
        i.gh?.let { o.put("h", JSONArray().put(rr(it)).put(rr(it))).put("gh", it) } ?: i.hard?.let { o.put("th", rr(it.hi)) }
        i.tds?.let { o.put("tds", rr(it)) }
        if (i.tds != null || i.add > 0) o.put("ppm", rr(i.tds ?: i.add))
    } else {
        if (i.hard != null || i.gh != null) (i.hard ?: Range(0.0, 0.0)).let { o.put("h", JSONArray().put(rr(it.lo)).put(rr(it.hi))) }
        if (i.approx && i.gh == null) o.put("approx", 1)
        i.gh?.let { o.put("gh", it) }
        o.put("ppm", rr(i.ions.hi + i.add))
    }
    i.kh?.let { o.put("kh", r1(it)) }
    i.filterOf?.filterDay()?.let { o.put("fd", it) }
    return o
}

private val OWN = setOf("id", "name", "kind", "parts", "cz", "gh", "kh", "tds", "filt", "meas", "created")
private fun JSONObject.pos(k: String) = if (isNull(k)) null else optDouble(k).takeIf { it > 0 }

fun waterFrom(o: JSONObject): Water {
    val more = JSONObject()
    for (k in o.keys()) if (k !in OWN) more.put(k, o.get(k))
    fun <T> arr(k: String, f: (JSONArray, Int) -> T?): List<T> = (o.optJSONArray(k) ?: JSONArray()).let { a -> (0 until a.length()).mapNotNull { f(a, it) } }
    val t = o.optJSONObject("tap")
    return Water(
        o.getString("id"), o.optString("name").ifEmpty { "물" }, o.optString("kind") == "tap",
        arr("parts") { a, i -> a.optJSONArray(i)?.let { it.optString(0) to it.optDouble(1, 0.0) } },
        arr("cz") { a, i -> a.optJSONArray(i)?.let { Mix(it.optString(0), it.optDouble(1, 0.0), it.optString(2, "d").ifEmpty { "d" }) } },
        o.pos("gh"), o.pos("kh"), o.pos("tds"),
        t?.pos("h")?.let { h -> Tap(t.optString("g"), t.optString("n").let { if (it.isEmpty()) "" else it.removeSuffix("정수장").trim() + " 정수장" }, h, t.pos("lo") ?: h, t.pos("hi") ?: h) },
        o.optJSONObject("filt")?.let { f -> f.pos("at")?.let { Filter(it.toLong(), f.optInt("days", 28).coerceAtLeast(1)) } },
        arr("meas") { a, i -> a.optJSONObject(i)?.let { Meas(it.optLong("at"), it.pos("gh"), it.pos("kh"), it.pos("tds"), it.pos("fd")?.toInt()) } },
        o.pos("created")?.toLong() ?: 0, if (more.length() == 0) "" else more.toString(),
    )
}

fun Water.toJson(): JSONObject = (if (more.isEmpty()) JSONObject() else JSONObject(more)).apply {
    put("id", id); put("name", name); if (isTap) put("kind", "tap")
    put("parts", JSONArray().apply { parts.forEach { put(JSONArray().put(it.first).put(it.second)) } })
    if (cz.isNotEmpty() || created > 0) put("cz", JSONArray().apply { cz.forEach { put(JSONArray().put(it.conc).put(it.gl).put(it.unit)) } })
    gh?.let { put("gh", it) }; kh?.let { put("kh", it) }; tds?.let { put("tds", it) }
    filter?.let { put("filt", JSONObject().put("at", it.at).put("days", it.days)) }
    if (meas.isNotEmpty() || isTap) put("meas", JSONArray().apply {
        meas.forEach { m -> put(JSONObject().put("at", m.at).apply { m.gh?.let { put("gh", it) }; m.kh?.let { put("kh", it) }; m.tds?.let { put("tds", it) }; m.fd?.let { put("fd", it) } }) }
    })
    if (created > 0) put("created", created)
}

/** 오늘 잰 값을 적음: 정수기·수돗물은 날짜별로 쌓이고 가장 최근 값이 지금 값 */
fun Water.measured(gh: Double?, kh: Double?, tds: Double?, now: Long = System.currentTimeMillis()): Water {
    if (!isTap) return copy(gh = gh?.let(::r1), kh = kh?.let(::r1))
    val old = meas.filter { today0(it.at) != today0(now) }
    val l = (if (gh != null || kh != null || tds != null) listOf(Meas(now, gh?.let(::r1), kh?.let(::r1), tds, filterDay(now))) + old else old).sortedByDescending { it.at }.take(60)
    return copy(meas = l, gh = l.firstNotNullOfOrNull { it.gh }, kh = l.firstNotNullOfOrNull { it.kh }, tds = l.firstNotNullOfOrNull { it.tds })
}
