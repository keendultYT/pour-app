package com.keendult.pour.test.data

import org.json.JSONArray

/** 시작 분쇄도 자료 한 줄. [from] 어디 자료인지, [lo]~[hi] 핸드드립 범위, [at] 시작할 곳 */
data class Start(val from: String, val lo: Double, val hi: Double, val at: Double)

/** 다이얼 숫자를 아는 그라인더. 숫자가 클수록 굵음. [step] 맛을 보고 옮기는 한 칸, [tail] 다이얼 숫자 뒤에 늘 붙는 것 */
data class Mill(val name: String, val unit: String, val step: Double, val starts: List<Start>, val tail: String = "") {
    val brand get() = name.substringBefore(' ')
    val low get() = maxOf(0.0, r2(starts.minOf { it.lo } - 4 * step))
    val high get() = r2(starts.maxOf { it.hi } + 4 * step)
    /** 같은 눈금으로 적은 숫자인지. 다른 방식(예: 클릭 수)으로 적었으면 한 칸을 알 수 없음 */
    fun fits(v: Double) = v in maxOf(0.0, low - 6 * step)..high + 6 * step
    fun text(v: Double) = if (tail.isEmpty()) setText(v) else String.format(java.util.Locale.US, "%.1f", v) + tail
    fun say(v: Double) = text(v) + unit
    fun span(s: Start) = if (s.lo == s.hi) say(s.lo) else "${text(s.lo)}~${say(s.hi)}"
    fun move(v: Double, dir: Int) = r2(v + dir * step).coerceIn(low, high)
}
private fun r2(v: Double) = Math.round(v * 100) / 100.0
private fun key(s: String) = s.lowercase().filter { !it.isWhitespace() && it != '-' }

/** 그라인더 제조사가 설명서나 홈페이지에 적어 둔 핸드드립 분쇄도 (2026-12-26에 원문 확인). 시작할 곳은 제조사가 하나로 정한 것이 있으면 그것, 없으면 범위 가운데 */
private fun made() = listOf(
    // comandantegrinder.com/pages/faq
    maker("코만단테 C40", "클릭", 1.0, 18.0, 35.0, 26.0),
    // KINGrinder K4·K6 설명서
    maker("킨그라인더 K4", "클릭", 5.0, 80.0, 100.0, 90.0), maker("킨그라인더 K6", "클릭", 5.0, 80.0, 100.0, 90.0),
    // Encore ESP 설명서 v1.0: Hario V60
    maker("바라짜 앙코르 ESP", "", 1.0, 25.0, 25.0, 25.0),
    // timemore.com 설명서 모음
    maker("타임모어 S3", "", .5, 5.0, 8.0, 6.5), maker("타임모어 C3 Pro", "클릭", 1.0, 13.0, 16.0, 14.0), maker("타임모어 C3 Max Pro", "클릭", 1.0, 13.0, 16.0, 14.0),
    maker("타임모어 체스넛 ESP", "클릭", 2.0, 35.0, 50.0, 42.0), maker("타임모어 체스넛 X", "클릭", 1.0, 13.0, 16.0, 15.0),
    maker("타임모어 064", "", .5, 5.0, 12.0, 8.5), maker("타임모어 064S", "", .5, 8.0, 13.0, 10.5), maker("타임모어 078", "", .5, 4.0, 12.0, 8.0), maker("타임모어 078S", "", .5, 12.0, 16.0, 14.0),
    // 1zpresso.coffee/grind-setting
    maker("1Zpresso K-Ultra", "", .2, 8.0, 9.0, 8.4), maker("1Zpresso K-Max", "", .2, 8.0, 9.0, 8.4), maker("1Zpresso K-Plus", "", .2, 8.0, 9.0, 8.4), maker("1Zpresso K-Pro", "", .2, 8.0, 9.0, 8.4),
    maker("1Zpresso ZP6 Special", "", .2, 4.0, 5.0, 4.4), maker("1Zpresso J-Ultra", "바퀴", .1, 2.7, 3.3, 3.0), maker("1Zpresso J-Max", "클릭", 10.0, 240.0, 300.0, 270.0), maker("1Zpresso JX-Pro", "바퀴", .1, 3.2, 4.4, 3.8),
    maker("1Zpresso X-Ultra", "클릭", 5.0, 120.0, 160.0, 140.0), maker("1Zpresso X-Pro", "클릭", 5.0, 120.0, 160.0, 140.0), maker("1Zpresso Q", "바퀴", .1, 1.8, 3.2, 2.5),
)
const val MAKER = "제조사 안내"
private fun maker(name: String, unit: String, step: Double, lo: Double, hi: Double, at: Double) = Mill(name, unit, step, listOf(Start(MAKER, lo, hi, at)))

object Mills {
    @Volatile var all: List<Mill> = made(); private set
    /** 앱에 같이 넣은 다른 자료(있을 때만)를 앞에 붙임. 저장소에는 없고, 플레이에 올리는 앱에도 안 들어감 */
    fun more(json: String?) {
        val base = made(); if (json == null) { all = base; return }
        val a = JSONArray(json); val add = (0 until a.length()).map { a.getJSONObject(it) }.map { o -> Mill(o.getString("name"), o.getString("unit"), o.getDouble("step"), listOf(Start(o.getString("from"), o.getDouble("lo"), o.getDouble("hi"), o.getDouble("at"))), o.optString("tail")) }
        all = (add + base).groupBy { it.name }.values.map { l -> l[0].copy(starts = l.flatMap { it.starts }) }.sortedBy { it.name }
    }
    fun find(name: String?): Mill? = if (name.isNullOrBlank()) null else key(name).let { k -> all.find { key(it.name) == k } }
}

/** 이 그라인더를 처음 쓰거나 아직 이 원두·레시피 기록이 없을 때의 분쇄도. 추천할 게 없거나 [old]가 더 나으면 null */
fun startRec(m: Mill, r: Recipe, bean: String?, old: GrindRec?, all: List<Record>): GrindRec? {
    if (r.grindNote.isNotEmpty() || r.grindUm?.let { (it.first + it.second) / 2 !in 1000.0..1350.0 } == true) return null   // 핸드드립 보통 굵기가 아닌 레시피
    if (old?.set != null) return null
    val s = m.starts[0]
    val mine = all.filter { h -> !h.halted && Mills.find(h.grinder) === m && num(h.setting)?.let(m::fits) == true }.sortedByDescending { it.date }
    mine.firstOrNull { it.acid == "bal" }?.let { return GrindRec(it.setting, why = "이 그라인더로 맛이 좋았던 설정이에요.") }
    val last = mine.firstOrNull() ?: return GrindRec(m.text(s.at), why = "${s.from} 핸드드립 범위 ${m.span(s)}에서 시작해 봐요.")
    val x = num(last.setting)!!; val d = last.advice(all).dir
    return if (d == 0) GrindRec(last.setting, why = "지난번에 쓴 설정이에요.") else GrindRec(m.text(m.move(x, d)), why = "지난번 ${m.say(x)}${ACID.find { it.first == last.acid }?.let { " · " + it.second }.orEmpty()}. 한 칸 ${if (d < 0) "곱게" else "굵게"} 가요.")
}
