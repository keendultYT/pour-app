package com.keendult.pour.test.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** 카페 도장: 다녀온 카페와 로스터리. 백업 파일의 cafes에 담김. 영수증 사진과 카드 번호는 어디에도 남기지 않음 */

/** 어떻게 찍었는지 */
enum class By(val word: String) { RECEIPT("영수증"), PHOTO("사진"), HAND("직접") }
data class Visit(val t: Long, val menu: String = "", val by: By = By.HAND, val memo: String = "", /** 커피 사진(작게). 영수증은 담지 않음 */ val pic: String? = null)
data class Cafe(val id: String, val name: String, val region: String = "", val place: String = "", val roastery: Boolean = false, val art: String = "", val visits: List<Visit> = emptyList()) {
    val last get() = visits.maxOf { it.t }
    /** 도장에 적는 곳: 서울 성동구, 없으면 지역 */
    val where get() = place.ifEmpty { region }
    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("region", region).put("place", place).put("roastery", roastery).put("art", art).put("visits", JSONArray(visits.map { v -> JSONObject().put("t", v.t).put("menu", v.menu).put("by", v.by.name).put("memo", v.memo).also { o -> v.pic?.let { o.put("pic", it) } } }))
}
fun cafesOf(a: JSONArray?): List<Cafe> = List(a?.length() ?: 0) { a!!.optJSONObject(it) }.mapNotNull { o ->
    if (o == null || o.optString("id").isEmpty() || o.optString("name").isEmpty()) return@mapNotNull null
    val v = o.optJSONArray("visits"); val l = List(v?.length() ?: 0) { v!!.optJSONObject(it) }.filterNotNull().filter { it.optLong("t") > 0 }.map { q -> Visit(q.optLong("t"), q.optString("menu"), By.entries.find { it.name == q.optString("by") } ?: By.HAND, q.optString("memo"), q.optString("pic").ifEmpty { null }) }
    if (l.isEmpty()) null else Cafe(o.optString("id"), o.optString("name"), o.optString("region").takeIf { it in REGION_NAMES }.orEmpty(), o.optString("place"), o.optBoolean("roastery"), o.optString("art").takeIf { it in ARTS }.orEmpty(), l.sortedByDescending { it.t })
}

/** 이름이 같은지 볼 때: 띄어쓰기와 기호, 대소문자는 안 봄 */
fun plainName(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
/** 같은 가게: 이름이 같고, 지역은 둘 다 적었을 때만 비교 */
fun List<Cafe>.same(name: String, region: String) = filter { plainName(it.name) == plainName(name) && (region.isEmpty() || it.region.isEmpty() || it.region == region) }.let { l -> l.find { it.region == region } ?: l.firstOrNull() }

// ---------- 도장 그림 ----------
/** 도장 그림의 이름. 그리는 코드는 ui/CafeStamp.kt */
val ARTS = listOf("cup", "drip", "kettle", "bean", "drum", "hill", "wave", "moon", "sun", "star", "flower", "tree", "leaf", "house", "clock", "book", "cat")
/** 이름에 이런 말이 있으면 그 그림 */
private val HINTS = listOf(
    "moon" to "달빛|달밤|보름달|초승달|문라이트|moon|night|나이트", "wave" to "파도|바다|해변|오션|물결|서핑|wave|ocean|\\bsea\\b|surf", "hill" to "언덕|고개|마운틴|봉우리|산장|mountain|hill|peak",
    "tree" to "숲|나무|솔밭|소나무|포레스트|forest|tree|wood", "leaf" to "잎|정원|가든|garden|leaf|그린|green", "flower" to "꽃|플라워|flower|블룸|bloom|blossom", "sun" to "햇살|햇빛|태양|아침|선샤인|sunny|sunrise|\\bsun\\b|morning",
    "star" to "별|스타|star", "house" to "집|하우스|house|home", "clock" to "시간|오전|오후|clock|타임|time", "book" to "책|서점|book|library", "cat" to "고양이|냥|\\bcat\\b", "kettle" to "주전자|케틀|kettle", "bean" to "콩|원두|bean",
).map { (k, v) -> k to Regex(v, RegexOption.IGNORE_CASE) }
private val PLAIN = listOf("cup", "drip", "kettle", "bean"); private val ROAST = Regex("로스터|로스팅|로스터리|roast", RegexOption.IGNORE_CASE)
fun roasts(name: String) = ROAST.containsMatchIn(name)
/** 이름으로 정해지는 그림. 같은 이름이면 늘 같음 */
fun artOf(name: String): String = HINTS.firstOrNull { it.second.containsMatchIn(name) }?.first ?: (if (roasts(name)) PLAIN + "drum" else PLAIN).let { l -> l[plainName(name).fold(7) { a, c -> (a * 31 + c.code) and 0xFFFFFF } % l.size] }

// ---------- 체인점 ----------
/** 도장판에 모으지 않는 체인점 (이름에 스페셜티를 내건 곳도). 띄어쓰기 없이 */
private val CHAINS = listOf(
    "스타벅스", "starbucks", "이디야", "ediya", "투썸플레이스", "twosome", "메가커피", "메가mgc", "megacoffee", "컴포즈커피", "compose", "빽다방", "할리스", "hollys", "커피빈", "coffeebean", "엔제리너스", "angelinus", "파스쿠찌", "파스쿠치", "pascucci",
    "탐앤탐스", "tomntoms", "폴바셋", "paulbassett", "더벤티", "theventi", "매머드", "mammoth", "카페베네", "caffebene", "드롭탑", "바나프레소", "banapresso", "하삼동커피", "커피에반하다", "셀렉토", "selecto", "커피베이", "감성커피", "토프레소", "텐퍼센트", "10percent", "백억커피", "벌크커피", "더리터", "달콤커피", "빈스빈스", "파리바게뜨", "뚜레쥬르", "던킨", "맥도날드",
)
fun isChain(name: String) = plainName(name).let { n -> CHAINS.any { it in n } }

// ---------- 지역 ----------
val REGION_NAMES = listOf("서울", "경기", "인천", "강원", "충북", "충남", "대전", "세종", "전북", "전남", "광주", "경북", "경남", "대구", "부산", "울산", "제주")
private val LONG = mapOf("강원" to "강원특별자치도|강원도", "충북" to "충청북도", "충남" to "충청남도", "전북" to "전북특별자치도|전라북도", "전남" to "전라남도", "경북" to "경상북도", "경남" to "경상남도", "경기" to "경기도", "제주" to "제주특별자치도|제주도", "세종" to "세종특별자치시|세종시", "서울" to "서울특별시|서울시", "인천" to "인천광역시|인천시", "대전" to "대전광역시|대전시", "광주" to "광주광역시", "대구" to "대구광역시|대구시", "부산" to "부산광역시|부산시", "울산" to "울산광역시|울산시")
/** 주소 줄에서 지역과 시·군·구. '경기 광주시'처럼 겹치면 앞의 것. 못 찾으면 null */
fun placeOf(s: String): Pair<String, String>? = REGION_NAMES.mapNotNull { k -> Regex("(?:${LONG[k]}|$k)\\s*([가-힣]{1,5}[시군구])(?![가-힣])").find(s)?.let { Triple(it.range.first, k, it.groupValues[1]) } }.minByOrNull { it.first }?.let { it.second to "${it.second} ${it.third}" }
    ?: REGION_NAMES.firstOrNull { k -> Regex("^[^가-힣A-Za-z0-9]*(?:주소\\s*:?\\s*)?(?:${LONG[k]})").containsMatchIn(s) }?.let { it to "" }

// ---------- 영수증 ----------
/** 사진에서 읽은 글자 한 줄과 자리 */
data class Glimpse(val text: String, val x: Float, val y: Float, val h: Float, val w: Float = 0f)
/** 영수증에서 찾은 것. 못 찾은 것은 빈 채로 */
data class Slip(val name: String = "", val region: String = "", val place: String = "", val t: Long? = null, val menu: List<String> = emptyList(), val beans: List<String> = emptyList())

/** 이름과 가격이 따로 읽혀도 같은 높이면 한 줄로 */
fun rowsOf(l: List<Glimpse>): List<String> = linesOf(l).map { r -> r.joinToString("  ") { it.text.trim() } }.filter { it.isNotBlank() }
fun linesOf(l: List<Glimpse>): List<List<Glimpse>> {
    val rows = ArrayList<MutableList<Glimpse>>()
    for (s in l.sortedBy { it.y + it.h / 2 }) { val r = rows.lastOrNull(); val a = r?.first(); if (a != null && kotlin.math.abs((a.y + a.h / 2) - (s.y + s.h / 2)) < minOf(a.h, s.h) * .55f) r.add(s) else rows.add(mutableListOf(s)) }
    return rows.map { r -> r.sortedBy { it.x } }
}
private val DAY = Regex("(20\\d{2})\\s*[-./년]\\s*(\\d{1,2})\\s*[-./월]\\s*(\\d{1,2})(?:\\D{1,12}?(\\d{1,2})\\s*:\\s*(\\d{2}))?"); private val SHORT = Regex("(?<!\\d)(\\d{2})[-./](\\d{2})[-./](\\d{2})(?!\\d)(?:\\D{1,12}?(\\d{1,2})\\s*:\\s*(\\d{2}))?")
/** 영수증의 날짜. 내일 뒤나 없는 날은 안 씀 */
fun dayIn(rows: List<String>, now: Long): Long? {
    for (r in listOf(DAY, SHORT)) for (s in rows) for (m in r.findAll(s)) {
        val g = m.groupValues; val y = g[1].toInt().let { if (it < 100) 2000 + it else it }; val hh = g[4].toIntOrNull()?.takeIf { it < 24 } ?: 12; val mm = g[5].toIntOrNull()?.takeIf { it < 60 } ?: 0
        val t = try { Calendar.getInstance().run { isLenient = false; clear(); set(y, g[2].toInt() - 1, g[3].toInt(), hh, mm); timeInMillis } } catch (_: Exception) { continue }
        if (y >= 2015 && t < today0(now) + 86_400_000L) return minOf(t, now)
    }
    return null
}
// \W는 폰과 시험 환경에서 한글을 다르게 봐서 쓰지 않음
private val NAMED = Regex("^[^가-힣A-Za-z0-9]*(?:상\\s*호\\s*명?|매\\s*장\\s*명?|가\\s*맹\\s*점\\s*명?|점\\s*포\\s*명?|업\\s*체\\s*명?|판\\s*매\\s*처)\\s*[:：\\]]?\\s+(.+)$|^[^가-힣A-Za-z0-9]*(?:상\\s*호\\s*명?|매장명|가맹점명?|점포명|업체명|판매처)\\s*[:：\\]]\\s*(.+)$")
private val NOT_NAME = Regex("영\\s*수\\s*증|매출|전표|승인|신용|카드|주문|번호|고객|전화|주소|대표|사업자|거래|일시|날짜|테이블|포스|결제|합계|금액|상품|메뉴|수량|단가|감사|환영|어서|교환|환불|재발행|대기|포장|매장\\s*식사|receipt|order|\\btel\\b|\\bpos\\b|welcome|thank|https?|www|@|\\d{2,4}-\\d{3,4}-\\d{4}|\\d{3}-\\d{2}-\\d{5}", RegexOption.IGNORE_CASE)
private val ADDRESS = Regex("[가-힣]+(?:시|도|구|군)\\s+[가-힣]+(?:구|군|동|읍|면|로|길)|[가-힣\\d]+(?:로|길)\\s*\\d+")
private fun shop(s: String) = s.replace(Regex("\\(주\\)|㈜|주식회사|\\(유\\)"), " ").split(Regex("\\s{2,}|사업자|대표|\\bTEL\\b|☎", RegexOption.IGNORE_CASE)).first { true }.trim(' ', '*', '-', '=', '[', ']', '<', '>', ':', '#', '·', '.', '|').take(30)
private fun nameIn(rows: List<String>): String {
    rows.forEach { s -> NAMED.find(s)?.let { m -> shop(m.groupValues[1].ifEmpty { m.groupValues[2] }.replace(Regex("^\\s*[:：]\\s*"), "")).takeIf { it.count(Char::isLetter) >= 2 }?.let { return it } } }
    return rows.take(8).firstNotNullOfOrNull { s -> shop(s).takeIf { it.count(Char::isLetter) >= 2 && !NOT_NAME.containsMatchIn(s) && !ADDRESS.containsMatchIn(s) && placeOf(s) == null && PRICED.find(s) == null && DAY.find(s) == null } }.orEmpty()
}
/** 이름 … (단가) (수량) 금액 */
private val PRICED = Regex("^[^가-힣A-Za-z0-9]*(.*?[가-힣A-Za-z)].*?)\\s+(?:[\\d,]+\\s+){0,2}(\\d{1,3}(?:,\\d{3})+|\\d{4,6}|0)\\s*원?\\s*$")
private val NOT_ITEM = Regex("합\\s*계|부\\s*가\\s*세|과\\s*세|면\\s*세|공\\s*급|받\\s*을|받\\s*은|결\\s*제|카\\s*드|승\\s*인|할\\s*인|포인트|적립|현\\s*금|거\\s*스\\s*름|총\\s|총액|소\\s*계|잔\\s*액|할\\s*부|금\\s*액|가맹|번\\s*호|쿠폰|봉투|vat|total|tax|주문|전화|사업자|대표|일시|테이블", RegexOption.IGNORE_CASE)
/** 곁들인 선택: 메뉴로 안 셈 */
private val EXTRA = Regex("^[^가-힣A-Za-z0-9]*(?:샷\\s*추가|사이즈|hot|ice|iced|따뜻|차갑|시럽|얼음|테이크아웃|포장|텀블러|\\+)|추가$", RegexOption.IGNORE_CASE)
private val WEIGHT = Regex("\\d+\\s*(?:g|kg|그램)(?![a-z])", RegexOption.IGNORE_CASE)
fun readSlip(l: List<Glimpse>, now: Long): Slip {
    val rows = rowsOf(l); val at = rows.firstNotNullOfOrNull(::placeOf); val name = nameIn(rows)
    val items = rows.filter { !NOT_ITEM.containsMatchIn(it) && placeOf(it) == null && DAY.find(it) == null }.mapNotNull { PRICED.find(it)?.groupValues?.get(1)?.trim(' ', '*', '-', '·', '.', '|')?.replace(Regex("\\s{2,}"), " ") }.filter { it.count(Char::isLetter) >= 2 && plainName(it) != plainName(name) && !EXTRA.containsMatchIn(it) }.map { it.take(40) }.distinct().take(8)
    val (beans, menu) = items.partition { WEIGHT.containsMatchIn(it) || "원두" in it }
    return Slip(name, at?.first.orEmpty(), at?.second.orEmpty(), dayIn(rows, now), menu, beans)
}
