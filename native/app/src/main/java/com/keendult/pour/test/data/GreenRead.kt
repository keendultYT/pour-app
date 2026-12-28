package com.keendult.pour.test.data

import java.util.regex.Pattern

/** 생두 판매 글에서 읽은 것. 글에 적힌 것만 채우고 짐작하지 않음. 로스팅 게임 beans.js의 parse와 같은 규칙 (GreenTest가 맞춰 봄) */
data class GreenText(
    val name: String = "", val region: String = "", val variety: String = "", val process: String = "", val alt: String = "", val density: Int? = null, val moisture: Double? = null,
    val harvest: String = "", val notes: String = "", val stock: Double? = null, val price: Int? = null,
) { val empty get() = this == GreenText() }

val PROCESSES = listOf("워시드", "내추럴", "허니", "무산소 발효", "웻헐", "디카페인")
private val LABELS = linkedMapOf(
    "name" to "제품명|상품명|생두명|커피명|품명|이름|product|name", "country" to "원산지|생산국|국가|country|origin", "region" to "생산\\s?지역|산지|지역|region", "farm" to "농장명?|워싱\\s?스테이션|조합|farm|producer|station",
    "variety" to "품종|varietal|variety|cultivar", "process" to "가공\\s?방식|가공\\s?방법|가공법|가공|프로세스|processing|process", "alt" to "재배\\s?고도|고도|해발|altitude|elevation", "density" to "밀도|density",
    "moisture" to "수분\\s?함량|수분율|수분|moisture(?:\\s?content)?", "harvest" to "수확\\s?시기|수확\\s?연도|수확기|수확|크롭|harvest|crop",
    "notes" to "컵\\s?노트|테이스팅\\s?노트|향미\\s?노트|향미|플레이버|노트|cup(?:ping)?\\s?notes?|tasting\\s?notes?|flavou?rs?|notes?", "stock" to "중량|용량|무게|수량|재고|weight|quantity",
    "price" to "판매\\s?가격|판매가|가격|price", "other" to "등급|스크린|grade|screen|포장|유통기한|원두\\s?상태",
)
private fun re(s: String, f: Int = Pattern.CASE_INSENSITIVE) = Pattern.compile(s, f).toRegex()
private val ALL = LABELS.values.joinToString("|") { "(?:$it)" }
private val MARK = re("(^|[\\n,/|·•\\-\\s\\[(])($ALL)\\s*([\\])]?\\s*[:：=]|\\t|\\|)|^[ \\t•·\\-*]*($ALL)(?:[ \\t]+(?=\\S)|[ \\t]*$)", Pattern.CASE_INSENSITIVE or Pattern.MULTILINE)
private val ONLY = LABELS.map { (k, v) -> k to re("^(?:$v)$") }; private val LEAD = re("^(?:${LABELS.values.joinToString("|")})(\\s|$)")
private val EDGES = Regex("^[\\s|:：\\-]+|[\\s|,/·]+$")
fun greenClean(s: String?) = s.orEmpty().replace(Regex("[<>&\"'`]"), "").replace(Regex("\\s+"), " ").trim()
private fun num(s: String) = s.replace(",", "").toDoubleOrNull() ?: Double.NaN
private fun Double.trim() = if (this % 1.0 == 0.0) toLong().toString() else toString()

private fun pairs(text: String): Map<String, String> {
    val out = HashMap<String, String>(); val hits = MARK.findAll(text).toList()
    hits.forEachIndexed { i, m ->
        val word = (m.groups[2] ?: m.groups[4])!!.value.lowercase(); val key = ONLY.firstOrNull { it.second.matches(word) }?.first; val stop = hits.getOrNull(i + 1)?.let { it.range.first + it.groups[1]?.value.orEmpty().length } ?: text.length
        val from = m.range.last + 1; val first = if (from >= stop) null else text.substring(from, stop).split('\n').map { EDGES.replace(it, "") }.firstOrNull { it.isNotEmpty() }
        if (key != null && first != null && key !in out) out[key] = first
    }
    return out
}
private val WAYS = listOf("디카페인" to "디카페인|decaf", "무산소 발효" to "무산소|애너로빅|anaerobic|카보닉|carbonic", "웻헐" to "웻\\s?헐|wet.?hull|길링|giling", "허니" to "허니|honey|펄프드|pulped", "내추럴" to "내추럴|네추럴|natural|건식", "워시드" to "워시드|워시트|washed|수세|습식").map { it.first to re(it.second) }
private fun wayOf(s: String) = WAYS.firstOrNull { it.second.containsMatchIn(s) }?.first.orEmpty()
private val SPAN = Regex("([\\d,]{3,6})\\s*m?\\s*[~\\-–—]\\s*([\\d,]{3,6})"); private val SPAN_M = re("([\\d,]{3,6})\\s*m?\\s*[~\\-–—]\\s*([\\d,]{3,6})\\s*(?:masl|m(?![A-Za-z0-9_])|미터)"); private val HIGH = re("(?:^|\\s)([\\d,]{4,6})\\s*(?:masl|m(?![A-Za-z0-9_])|미터)")
private val KG = re("(\\d+(?:\\.\\d+)?)\\s*(kg|g|킬로|그램)(?!\\s?/)")
private fun kg(v: String?) = KG.find(v.orEmpty())?.let { num(it.groupValues[1]) * if (Regex("^k|킬로", RegexOption.IGNORE_CASE).containsMatchIn(it.groupValues[2])) 1000 else 1 } ?: 0.0

fun greenText(input: String): GreenText {
    val text = input.replace("\r", "").replace('\u00a0', ' '); val p = pairs(text)
    val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    val titled = lines.find { Regex("[가-힣A-Za-z]{2}").containsMatchIn(it) && it.length <= 60 && !Regex("[:：\\t|]").containsMatchIn(it) && !LEAD.containsMatchIn(it) }
    val name = greenClean((p["name"] ?: titled.orEmpty()).replace(Regex("\\[[^\\]]*\\]"), " ").replace(re("해발.*$|[\\d,]{4,}\\s*원.*$|(?<![A-Za-z0-9_])\\d+(?:\\.\\d+)?\\s*(?:kg|g)(?![A-Za-z0-9_])"), " ")).take(40)
    var region = greenClean(listOfNotNull(p["country"], p["region"], p["farm"]).distinct().joinToString(" ")).take(50); var variety = greenClean(p["variety"]).take(40)
    var alt = ""; val span = SPAN.find(p["alt"].orEmpty()) ?: SPAN_M.find(text)
    if (span != null && num(span.groupValues[2]) <= 3000) alt = num(span.groupValues[1]).trim() + "~" + num(span.groupValues[2]).trim() + "m"
    else (Regex("([\\d,]{3,6})").find(p["alt"].orEmpty()) ?: HIGH.find(text))?.let { val v = num(it.groupValues[1]); if (v in 300.0..3000.0) alt = v.trim() + "m" }
    val moisture = Regex("(\\d+(?:\\.\\d+)?)").find(p["moisture"].orEmpty())?.let { num(it.groupValues[1]) }?.takeIf { it in 5.0..18.0 }
    val density = (Regex("([\\d,]+(?:\\.\\d+)?)").find(p["density"].orEmpty()) ?: re("([\\d,]+(?:\\.\\d+)?)\\s*(?:g\\s?/\\s?(?:l|ml|cc)|kg\\s?/\\s?m)").find(text))?.let { var d = num(it.groupValues[1]); if (d > .4 && d < 1.2) d *= 1000; d }?.takeIf { it in 500.0..950.0 }?.let { Math.round(it).toInt() }
    var crop = p["harvest"]
    text.split('\n').map { it.split('|').map(::greenClean) }.find { it.size == 4 && Regex("20\\d\\d").matches(it[2]) }?.let { r -> if (variety.isEmpty()) variety = r[0].take(40); if (region.isEmpty()) region = r[1]; if (crop == null) crop = r[2] }
    val notes = p["notes"]?.split(Regex("[/,、·•&]|\\s-\\s"))?.map(::greenClean)?.filter { it.isNotEmpty() && it.length < 20 }?.take(5)?.joinToString(", ").orEmpty()
    val bag = listOf(kg(p["stock"]), kg(p["name"]), kg(text.replace(re("[\\d.,]+\\s*g\\s?/\\s?(?:l|ml|cc)"), ""))).firstOrNull { it > 0 } ?: 0.0
    val won = Regex("([\\d,]{4,})").find(p["price"].orEmpty()) ?: Regex("([\\d,]{4,})\\s*원").find(text)
    val price = won?.let { m -> val per = kg(p["price"].orEmpty().replaceFirst(m.groupValues[1], "")).takeIf { it > 0 } ?: bag.takeIf { it > 0 } ?: 1000.0; num(m.groupValues[1]).takeIf { it.isFinite() }?.let { Math.round(it / per * 1000).toInt() } }
    return GreenText(name, region, variety, wayOf(p["process"].orEmpty()).ifEmpty { wayOf(text) }, alt, density, moisture, greenClean(crop).take(20), notes, bag.takeIf { it in 50.0..70000.0 }, price)
}

/** 사진에서 읽은 글자 조각을 줄로: 같은 높이에 있는 것은 한 줄로 이어 '이름 [탭] 값'이 되게 */
fun glimpseLines(l: List<Glimpse>): String {
    val rows = ArrayList<MutableList<Glimpse>>()
    l.sortedBy { it.y + it.h / 2 }.forEach { g -> val r = rows.lastOrNull()?.takeIf { r -> r[0].let { kotlin.math.abs((it.y + it.h / 2) - (g.y + g.h / 2)) < minOf(it.h, g.h) * .6f } }; if (r != null) r += g else rows += mutableListOf(g) }
    return rows.joinToString("\n") { r -> r.sortedBy { it.x }.joinToString("\t") { it.text.trim() } }
}
