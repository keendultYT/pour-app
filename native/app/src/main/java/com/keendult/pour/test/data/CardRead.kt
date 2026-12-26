package com.keendult.pour.test.data

/** 로스터리 카드에서 읽은 것과, 숫자를 찾은 자리 */
class CardSeen(val card: RoastCard, val hits: List<Glimpse>)

private const val G = "\\s*(?:g|그램|ml|㎖|cc)(?![a-z])"
private const val TIME = "(\\d{1,2})\\s*[:：]\\s*(\\d{2})(?!\\d)|(\\d{1,2})\\s*분(?:\\s*(\\d{1,2})\\s*초)?|(?<!\\d)(\\d{1,3})\\s*초"
private const val LONG = "(?!\\s*(?:동안|간|씩))"
private val I = RegexOption.IGNORE_CASE
private val DOSE = Regex("(?:원두|커피|도징|dose|coffee|beans?)[^\\d]{0,14}(\\d{1,2}(?:\\.\\d)?)$G", I)
private val WATER = Regex("(?:물|추출수|water)(?!\\s*(?:온도|temp))[^\\d]{0,14}(\\d{2,4})$G", I)
private val RATIO = Regex("(?:비율|ratio)[^\\d]{0,8}1\\s*[:：]\\s*(\\d{1,2}(?:\\.\\d)?)", I)
private val TEMP = Regex("(\\d{2,3})(?:\\s*[~\\-–]\\s*(\\d{2,3}))?\\s*(?:℃|°\\s*c?|도(?![가-힣])|c(?![a-z]))", I)
private val GRIND = Regex("(?:분쇄도?(?!\\s*(?:[로를을]|후|한|하|해))|그라인딩|grind(?:er|ing)?(?:\\s*size)?)\\s*[:：]?\\s*(.+)$", I)
private val DRIP = Regex("(?:드리퍼(?![에를을])|추출\\s*도구|dripper|brewer)\\s*[:：]?\\s*(.+)$", I)
private val END = Regex("추출\\s*시간|총\\s*시간|마무리|종료|끝|빠지|빠질|total\\s*time|brew\\s*time|드로우\\s*다운|draw\\s*down", I)
private val CLOCK = Regex("(?:$TIME)$LONG"); private val GRAM = Regex("(\\d{2,4})$G", I)
private val SUM = Regex("총|합계|전체|total", I); private val STEP = Regex("뜸|블루밍|블룸|bloom|푸어|pour|\\d\\s*차|\\d\\s*번째|(?:^|\\s)(?:1st|2nd|3rd|[4-6]th)", I); private val BLOOM = Regex("뜸|블루밍|블룸|bloom", I)

/** 2분~3분, 2:00-3:00, 2~3분 */
private val SPAN = Regex("(\\d{1,2})(?:\\s*[:：]\\s*(\\d{2})|\\s*분(?:\\s*(\\d{1,2})\\s*초)?)?\\s*[~\\-–—]\\s*(\\d{1,2})(?:\\s*[:：]\\s*(\\d{2})|\\s*분(?:\\s*(\\d{1,2})\\s*초)?)")
private fun MatchResult.at(i: Int) = groupValues.let { v -> v[i].toInt() * 60.0 + (v[i + 1].toIntOrNull() ?: v[i + 2].toIntOrNull() ?: 0) }
private fun MatchResult.span() = at(1) to at(4)
/** 문장으로 적은 붓기. 원두를 담거나 갈아 넣는 줄은 아님 */
private val POURS = Regex("부어|부으|붓|따라|따르"); private val DRY = Regex("분쇄|담아|담고|갈아"); private val ZERO = Regex("시작과|시작하(?:며|면서|자)|동시에")
/** 다 내린 뒤 타는 물과 얼음, 필터를 적시는 물은 붓는 양이 아님 */
private val AFTER = Regex("희석|가수|얼음|린싱|헹|bypass|dilut|rins", I); private val YIELD = Regex("추출\\s*(?:양|량)[^\\d]{0,14}(\\d{2,4})$G", I)
private val ITEM = Regex("^\\s*(?:\\d{1,2}\\s*[.)](?!\\d)|[#•●▪※*])")
/** '3. … 10초 동안 / 40ml를 부어 줍니다'처럼 다음 줄로 넘어간 문장을 하나로 */
private fun items(l: List<List<Glimpse>>): List<List<Glimpse>> {
    val out = ArrayList<List<Glimpse>>(); var on = false; var last: Glimpse? = null
    for (r in l) {
        val a = r.first(); val p = last; val head = ITEM.containsMatchIn(a.text)
        if (on && !head && p != null && a.y - p.y < 2 * maxOf(a.h, p.h)) out[out.size - 1] = out.last() + r else { out.add(r); on = head }
        last = a
    }
    return out
}

private fun MatchResult.sec(): Double = groupValues.let { v -> if (v[1].isNotEmpty()) v[1].toInt() * 60.0 + v[2].toInt() else if (v[3].isNotEmpty()) v[3].toInt() * 60.0 + (v[4].toIntOrNull() ?: 0) else v[5].toDouble() }
private fun tidy(s: String) = s.replace(Regex("\\s{2,}"), " ").trim(' ', ':', '-', '·', '|', '.').take(40)

/** 카드·상품 페이지 사진에서 레시피 읽기. 확실하지 않은 것은 비워 둠 */
fun readCard(l: List<Glimpse>): CardSeen {
    var dose: Double? = null; var water: Double? = null; var ratio: Double? = null; var temp = ""; var grind = ""; var drip = ""; var end: Double? = null; var till: Double? = null; var out: Double? = null
    val steps = ArrayList<Triple<Double?, Double, Boolean>>(); val hits = ArrayList<Glimpse>()
    for (row in items(linesOf(l))) {
        val s = row.joinToString("  ") { it.text.trim() }; var hit = false
        val g = GRAM.findAll(s).toList(); val c = CLOCK.find(s); val sum = SUM.containsMatchIn(s); val after = AFTER.containsMatchIn(s); val told = POURS.containsMatchIn(s) && !DRY.containsMatchIn(s)
        // 붓는 줄: 시각이나 차수가 있고 g이 있는 줄
        if (g.isNotEmpty() && !sum && !after && !END.containsMatchIn(s) && (told || STEP.containsMatchIn(s) || c != null && c.range.first < g[0].range.first)) {
            val v = g.last().groupValues[1].toDouble()
            // 시각이 g보다 뒤에 있으면 붓는 때가 아니라 기다리는 시간일 수 있어 안 씀
            if (v <= 1500) { steps.add(Triple(c?.takeIf { it.range.first < g[0].range.first }?.sec() ?: if (ZERO.containsMatchIn(s)) 0.0 else null, v, BLOOM.containsMatchIn(s))); hit = true }
        } else {
            if (dose == null) DOSE.find(s)?.let { m -> m.groupValues[1].toDouble().takeIf { it in 5.0..60.0 }?.let { dose = it; hit = true } }
            if (out == null) YIELD.find(s)?.let { out = it.groupValues[1].toDouble() }
            if (water == null && !after) WATER.find(s)?.let { m -> m.groupValues[1].toDouble().takeIf { it in 50.0..1500.0 }?.let { water = it; hit = true } }
            if (end == null && END.containsMatchIn(s)) SPAN.find(s)?.span()?.takeIf { (a, b) -> a in 30.0..1200.0 && b > a && b <= 1200 }?.let { (a, b) -> end = a; till = b; hit = true }
            if (end == null && c != null && END.containsMatchIn(s)) c.sec().takeIf { it in 30.0..1200.0 }?.let { end = it; hit = true }
        }
        if (ratio == null) RATIO.find(s)?.let { m -> m.groupValues[1].toDouble().takeIf { it in 8.0..22.0 }?.let { ratio = it; hit = true } }
        if (temp.isEmpty()) TEMP.find(s)?.let { m -> val a = m.groupValues[1].toInt(); val b = m.groupValues[2].toIntOrNull(); if (a in 70..100 && (b == null || b in a..100)) { temp = if (b == null) "$a℃" else "$a~$b℃"; hit = true } }
        if (grind.isEmpty()) GRIND.find(s)?.let { m -> tidy(m.groupValues[1]).takeIf { it.any(Char::isLetterOrDigit) }?.let { grind = it; hit = true } }
        if (drip.isEmpty()) DRIP.find(s)?.let { m -> tidy(m.groupValues[1]).takeIf { it.any(Char::isLetterOrDigit) }?.let { drip = it; hit = true } }
        if (hit) hits.addAll(row)
    }
    if (water == null && dose != null && ratio != null) water = Math.round(dose!! * ratio!!).toDouble()
    fun near(a: Double, b: Double) = kotlin.math.abs(a - b) <= b * .05
    // 누적으로 적은 카드와 한 번에 붓는 양으로 적은 카드
    val gs = steps.map { it.second }; val up = gs.zipWithNext().all { (a, b) -> b > a }; val all = gs.sum(); val w = water ?: out?.takeIf { near(all, it) }
    val each = gs.size > 1 && (!up || w != null && !near(gs.last(), w) && near(all, w))
    var run = 0.0; val ts = steps.mapIndexed { i, x -> if (i == 0) 0.0 else x.first }
    val real = ts.filterNotNull().zipWithNext().all { (a, b) -> b > a }
    val pours = steps.mapIndexed { i, x -> run += x.second; (if (i == 0) 0.0 else ts[i].takeIf { real }) to if (each) run else x.second }
    return CardSeen(RoastCard(dose = dose, water = water ?: pours.lastOrNull()?.second, temp = temp, grind = grind, drip = drip, end = end, till = till, pours = pours), hits)
}
