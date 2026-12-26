package com.keendult.pour.test.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

const val DAY = 86_400_000.0
const val CUP_G = 15

/** 로스팅 정도: 키는 웹 저장값 그대로 */
val LEVELS = listOf("약" to "약배전", "약중" to "중약배전", "중" to "중배전", "중강" to "중강배전", "강" to "강배전")
private val REST = mapOf("약" to 14, "약중" to 8, "중" to 7, "중강" to 5, "강" to 4)
private val PEAK = mapOf("약" to 60, "약중" to 50, "중" to 40, "중강" to 30, "강" to 25)
fun restOf(level: String?) = REST[level] ?: 7
fun peakOf(level: String?) = PEAK[level] ?: 40

fun r1(v: Double) = round(v * 10) / 10
/** 18.0 → 18, 18.1 → 18.1 */
fun Double.n(): String = r1(this).let { if (it == floor(it)) it.toLong().toString() else it.g() }
fun today0(now: Long = System.currentTimeMillis()): Long = Calendar.getInstance().run {
    timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); timeInMillis
}
fun md(t: Long): String = SimpleDateFormat("M/d", Locale.US).format(Date(t))

/**
 * 소분한 봉지. k: r 상온, f 냉동, g 선물. at: 담은 날. cut: 담을 때 남은 양에서 뺀 g
 * off: 지금까지 얼려 둔 날수(날짜 세기에서 뺌, 예전 기록엔 없음). iced: 나중에 냉동으로 옮긴 날(없으면 담은 날에 얼림). age: 담거나 옮긴 날의 로스팅 며칠째
 */
data class Pack(val no: Int, val g: Double, val t: Double, val k: String, val at: Long, val age: Int, val cut: Double, val used: Long? = null, val off: Double? = null, val iced: Long? = null) {
    val frozenOn get() = iced ?: at
}
/** 소분을 두는 곳. 보이는 순서 */
val PLACES = listOf("r" to "상온", "f" to "냉동", "g" to "선물")
fun placeName(k: String) = PLACES.find { it.first == k }?.second ?: "냉동"

enum class St { READY, RESTING, OLD, FROZEN, DONE }

data class Bean(
    val id: String, val name: String = "", val roaster: String = "", val notes: String = "", val origin: String = "", val region: String = "",
    val variety: String = "", val process: String = "", val level: String? = null, val roast: Long? = null,
    val total: Double = 0.0, val left: Double = 0.0, val frozenAt: Long? = null, val frozenDays: Double = 0.0,
    val photo: String? = null, val created: Long = 0, val restSet: Int? = null, val peakSet: Int? = null,
    val packs: List<Pack> = emptyList(), val more: String = "",
    /** 산 가격(원)과 그때의 양(g). 양을 나중에 고쳐도 1g 값이 그대로이게 따로 둠 */
    val price: Int? = null, val priceG: Double = 0.0,
    /** 고점: 로스팅 며칠째에 가장 맛있었는지 */ val top: Int? = null, /** 로스터리 권장 레시피 */ val card: RoastCard? = null,
) {
    /** 1g에 몇 원 */
    val perG get() = price?.let { it / (if (priceG > 0) priceG else total) }?.takeIf { it.isFinite() && it > 0 }
    /** 지금까지 마신 g: 얼려 두거나 담아 둔 봉지는 아직 안 마신 것 */
    val drunk get() = max(0.0, r1(total - left - live().sumOf { it.cut }))
    /** 앞으로 몇 잔. [dose] = 지난번에 넣은 g */
    fun cups(dose: Double?) = floor((left + .05) / (dose ?: CUP_G.toDouble())).toInt()
    val label get() = name.ifEmpty { roast?.let { "${md(it)} 봉투" } ?: "이름 없는 원두" }
    val sub get() = listOf(roaster, notes).filter { it.isNotEmpty() }.joinToString(" · ")
    val rest get() = restSet ?: restOf(level)
    val peak get() = peakSet ?: peakOf(level)
    val levelName get() = LEVELS.find { it.first == level }?.second.orEmpty()
    fun live(k: String? = null) = packs.filter { it.used == null && (k == null || it.k == k) }
    fun pack(no: Int) = packs.find { it.no == no && it.used == null }
    /** 덜어 두지 않은 원두는 없고 상온 소분만 남았을 때, 날짜를 대신 셀 소분 */
    private val roomOnly get() = if (left <= 0) live("r").firstOrNull() else null

    /** 그 소분이 로스팅 며칠째인지. 냉동은 얼린 날에서 멈춤. 로스팅 날짜가 없으면 null */
    fun ageOf(x: Pack, now: Long = System.currentTimeMillis()): Int? {
        val r = roast ?: return null; val end = today0(if (x.k == "f") x.frozenOn else now)
        return if (x.off == null) (if (x.k == "f") x.age else x.age + floor((end - today0(x.at)) / DAY).toInt()) else max(0.0, floor((end - r) / DAY - x.off)).toInt()
    }
    fun readyOf(x: Pack, now: Long = System.currentTimeMillis()): St? = ageOf(x, now)?.let { a -> if (a < rest) St.RESTING else if (a <= peak) St.READY else St.OLD }

    /** 로스팅 며칠째. 냉동해 둔 날은 세지 않음 */
    fun age(now: Long = System.currentTimeMillis()): Int {
        roomOnly?.let { return ageOf(it, now) ?: 0 }
        val t = today0(now).toDouble()
        var a = (t - (roast ?: return 0)) / DAY - frozenDays
        frozenAt?.let { a -= (t - it) / DAY }
        return max(0.0, floor(a)).toInt()
    }

    fun status(now: Long = System.currentTimeMillis()): St = when {
        left <= 0 && roomOnly == null -> if (live("f").isNotEmpty()) St.FROZEN else St.DONE
        left > 0 && frozenAt != null -> St.FROZEN
        roast == null -> St.READY
        age(now) < rest -> St.RESTING
        age(now) <= peak -> St.READY
        else -> St.OLD
    }

    fun days(): String = when (status()) {
        St.DONE -> "다 마심"
        St.FROZEN -> if (left <= 0) "상온엔 없음" else (if (roast == null) "냉동 중" else "${age()}일째에 멈춤")
        St.RESTING -> "디개싱 ${rest - age()}일 뒤"
        St.OLD -> "${age()}일째 · 지남"
        St.READY -> if (roast == null) "날짜 없음" else "${age()}일째"
    }

    fun hit(q: String) = q.isEmpty() || listOf(label, roaster, notes, origin, region, variety, process).any { it.contains(q, true) }

    // ---- 바꾸기 ----
    fun addPack(g: Double, t: Double, k: String, now: Long = System.currentTimeMillis()): Bean {
        val cut = r1(min(left, g))
        return copy(left = r1(left - cut), packs = packs + Pack((packs.maxOfOrNull { it.no } ?: 0) + 1, r1(g), t, k, now, age(now), cut, off = frozenDays + (frozenAt?.let { (today0(now) - it) / DAY } ?: 0.0)))
    }
    fun fixPack(no: Int, g: Double): Bean {
        val x = packs.find { it.no == no } ?: return this
        val back = r1(left + x.cut); val cut = r1(min(back, g))
        return copy(left = r1(back - cut), packs = packs.map { if (it.no == no) it.copy(g = r1(g), cut = cut) else it })
    }
    fun dropPack(no: Int): Bean {
        val x = packs.find { it.no == no } ?: return this
        return copy(left = r1(left + x.cut), packs = packs - x)
    }
    /** 상온 ↔ 냉동. 얼리면 그날에서 날짜가 멈추고, 꺼내면 멈춘 날부터 이어서 셈 */
    fun movePacks(nos: List<Int>, k: String, now: Long = System.currentTimeMillis()) = copy(packs = packs.map { x ->
        if (x.no !in nos || x.k == k || x.used != null) x else {
            val was = x.off ?: if (x.k == "f" && roast != null) (today0(x.frozenOn) - roast) / DAY - x.age else if (roast != null) (today0(x.at) - roast) / DAY - x.age else 0.0
            val off = if (x.k == "f") was + (today0(now) - today0(x.frozenOn)) / DAY else was
            x.copy(k = k, off = off, iced = if (k == "f") now else null).let { it.copy(age = ageOf(it, now) ?: 0) }
        }
    })
    fun usePack(no: Int, at: Long?) = copy(packs = packs.map { if (it.no == no) it.copy(used = at) else it })
    fun freeze(on: Boolean, t: Long = today0()) = when {
        on && frozenAt == null -> copy(frozenAt = t)
        !on && frozenAt != null -> copy(frozenDays = frozenDays + (t - frozenAt) / DAY, frozenAt = null)
        else -> this
    }
}

/** 마시기 좋은 순: 좋음 → 디개싱(곧 끝나는 것부터) → 지남 → 날짜 없음 → 냉동 */
fun List<Bean>.byReady() = sortedWith(compareBy<Bean> { rank(it) }.thenBy { if (rank(it) == 1) it.rest - it.age() else -it.age() })
private fun rank(b: Bean) = when (b.status()) { St.READY -> if (b.roast == null) 3 else 0; St.RESTING -> 1; St.OLD -> 2; else -> 4 }

private val OWN = setOf("id", "name", "roaster", "rnotes", "origin", "region", "variety", "process", "level", "roast", "total", "left", "frozenAt", "frozenDays", "photo", "created", "rest", "peak", "packs", "price", "priceG", "top", "card")
private fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k)
private fun JSONObject.lng(k: String) = if (isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }?.toLong()
private fun JSONObject.dbl(k: String) = if (isNull(k)) 0.0 else optDouble(k).let { if (it.isNaN()) 0.0 else it }

fun beanFrom(o: JSONObject): Bean {
    val more = JSONObject()
    for (k in o.keys()) if (k !in OWN) more.put(k, o.get(k))
    val p = o.optJSONArray("packs") ?: JSONArray()
    return Bean(
        o.getString("id"), o.str("name"), o.str("roaster"), o.str("rnotes"), o.str("origin"), o.str("region"), o.str("variety"), o.str("process"),
        o.str("level").ifEmpty { null }, o.lng("roast"), o.dbl("total"), o.dbl("left"), o.lng("frozenAt")?.takeIf { it > 0 }, o.dbl("frozenDays"),
        o.str("photo").ifEmpty { null }, o.lng("created") ?: 0, o.lng("rest")?.toInt()?.takeIf { it > 0 }, o.lng("peak")?.toInt()?.takeIf { it > 0 },
        (0 until p.length()).mapNotNull { i ->
            p.optJSONObject(i)?.let { x -> Pack(x.optInt("no"), x.dbl("g"), x.dbl("t"), x.optString("k", "f"), x.lng("at") ?: 0, x.optInt("age"), x.dbl("cut"), x.lng("used")?.takeIf { it > 0 }, if (x.isNull("off")) null else x.dbl("off"), x.lng("iced")?.takeIf { it > 0 }) }
        },
        if (more.length() == 0) "" else more.toString(),
        o.lng("price")?.toInt()?.takeIf { it > 0 }, o.dbl("priceG"), o.lng("top")?.toInt()?.takeIf { it > 0 }, RoastCard.from(o.optJSONObject("card")),
    )
}

fun Bean.toJson(): JSONObject = (if (more.isEmpty()) JSONObject() else JSONObject(more)).apply {
    put("id", id); put("name", name); put("roaster", roaster); put("origin", origin); put("region", region); put("variety", variety); put("process", process)
    if (notes.isNotEmpty()) put("rnotes", notes)
    level?.let { put("level", it) }; roast?.let { put("roast", it) }
    put("total", total); put("left", left); put("frozenAt", frozenAt ?: JSONObject.NULL); put("frozenDays", frozenDays)
    put("photo", photo ?: JSONObject.NULL); if (created > 0) put("created", created)
    restSet?.let { put("rest", it) }; peakSet?.let { put("peak", it) }; price?.let { put("price", it); put("priceG", priceG) }; top?.let { put("top", it) }; card?.let { put("card", it.json()) }
    if (packs.isNotEmpty()) put("packs", JSONArray().apply {
        packs.forEach { x ->
            put(JSONObject().put("no", x.no).put("g", x.g).put("t", x.t).put("k", x.k).put("at", x.at).put("age", x.age).put("cut", x.cut).apply { x.used?.let { put("used", it) }; x.off?.let { put("off", it) }; x.iced?.let { put("iced", it) } })
        }
    })
}

/** 이름이 같고, 로스터리는 같거나 한쪽이 비어 있으면 같은 원두 */
fun Bean.sameAs(n: String, r: String): Boolean {
    fun k(s: String) = s.filterNot { it.isWhitespace() }.lowercase()
    return k(n).isNotEmpty() && k(name) == k(n) && (k(roaster) == k(r) || roaster.isBlank() || r.isBlank())
}
/** 같은 원두를 전에 샀을 때 적어 둔 고점(로스팅 며칠째). 이름이 같고, 로스터리는 같거나 한쪽이 비어 있을 때 */
fun lastTop(beans: List<Bean>, name: String, roaster: String, except: String? = null): Int? = beans.filter { it.id != except && it.top != null && it.sameAs(name, roaster) }.maxByOrNull { it.created }?.top

/** 원두마다 지난번에 넣은 g */
fun doses(records: List<Record>): Map<String, Double> = records.filter { r -> r.beanId != null && (r.dose ?: 0.0) in 5.0..60.0 }.sortedBy { it.date }.associate { it.beanId!! to it.dose!! }
fun won(v: Double) = "%,d원".format(Locale.US, Math.round(v))

// ---------- 봉지 QR ----------
/** 소분을 아직 안 해 본 사람이 라벨과 프린터를 시험해 볼 봉지. 저장하지 않으므로 백업·남은 양에 섞이지 않음 */
const val SAMPLE = "sample"
fun sampleBean(now: Long = System.currentTimeMillis()): Bean = Bean(SAMPLE, "콜롬비아 핑크 버번 (예시)", "예시 로스터리", origin = "콜롬비아", region = "우일라", variety = "핑크 버번", notes = "라즈베리, 베르가못, 꿀", process = "워시드", level = "light", roast = today0(now) - 21 * DAY.toLong(), total = 200.0)
    .let { it.copy(packs = listOf(Pack(1, 18.0, 18.0, "f", now, it.age(now), 18.0))) }
/** 50×80 라벨의 '가장 좋았던 추출' 칸을 채우는 예시 기록. 기록 목록에는 없음 */
fun sampleRecord(now: Long = System.currentTimeMillis()): Record {
    val ps = listOf(0 to 40, 40 to 120, 80 to 200, 120 to 290)
    val o = org.json.JSONObject().put("beanId", SAMPLE).put("tempC", 93).put("steps", org.json.JSONArray().apply { ps.forEachIndexed { i, (t, g) -> put(org.json.JSONObject().put("name", "${i + 1}차").put("at", t).put("target", g)) } })
    return Record(SAMPLE, now - 2 * DAY.toLong(), "V60 네 번 붓기", 170.0, 290.0, 18.0, "", emptyList(), o.toString())
}
/** 봉지를 하나라도 기록했으면(다 썼어도) 예시는 없음 */
fun showSample(beans: List<Bean>) = beans.none { it.packs.isNotEmpty() }

fun packQr(b: Bean, x: Pack) = "POUR1:${b.id}:${x.no}:${x.g.n()}"
sealed interface QrHit { data class Ok(val bean: Bean, val pack: Pack) : QrHit; data class No(val why: String) : QrHit }
/** [used]: 이미 쓴 봉지도 돌려줌 (소분 탭에서 찾아볼 때) */
fun findPack(text: String, beans: List<Bean>, used: Boolean): QrHit {
    val m = Regex("^POUR1:([^:]+):(\\d+):").find(text) ?: return QrHit.No("소분 라벨의 QR이 아니에요")
    if (m.groupValues[1] == SAMPLE) return QrHit.No("예시 라벨이에요 · QR이 잘 읽혀요")
    val b = beans.find { it.id == m.groupValues[1] } ?: return QrHit.No("이 폰에 없는 원두예요 · 다른 기기에서 담았다면 백업을 먼저 불러와 주세요")
    val no = m.groupValues[2].toIntOrNull() ?: return QrHit.No("소분 라벨의 QR이 아니에요")
    val x = b.packs.find { it.no == no } ?: return QrHit.No("${no}번 소분은 기록이 지워졌어요")
    if (x.used != null && !used) return QrHit.No("이미 쓴 소분이에요 · ${x.no}번 · ${md(x.used)}")
    return QrHit.Ok(b, x)
}

// ---------- 상품명 나누기 (웹 parseBeanTitle) ----------
data class Title(val name: String, val roaster: String?, val origin: String?, val region: String?, val variety: String?, val process: String?, val level: String?, val weight: Int?)

private val ORIGINS = listOf("에티오피아|ethiopia", "케냐|kenya", "콜롬비아|colombia", "파나마|panama", "과테말라|guatemala", "코스타\\s?리카|costa\\s?rica", "엘\\s?살바도르|el\\s?salvador", "온두라스|honduras", "브라질|brazil", "르완다|rwanda", "부룬디|burundi", "인도네시아|indonesia", "예멘|yemen", "페루|peru", "볼리비아|bolivia", "니카라과|nicaragua", "멕시코|mexico", "에콰도르|ecuador", "탄자니아|tanzania", "우간다|uganda", "중국|윈난|yunnan", "베트남|vietnam|viet\\s?nam", "태국|타이랜드|thailand")
private val ORIGIN_NAMES = listOf("에티오피아", "케냐", "콜롬비아", "파나마", "과테말라", "코스타리카", "엘살바도르", "온두라스", "브라질", "르완다", "부룬디", "인도네시아", "예멘", "페루", "볼리비아", "니카라과", "멕시코", "에콰도르", "탄자니아", "우간다", "중국", "베트남", "태국")
private val REGIONS = listOf("시다마 봄베", "예가체프", "예가체페", "구지", "시다마", "시다모", "함벨라", "봄베", "게뎁", "우라가", "벤사", "아리차", "첼벨레사", "반코", "하라르", "짐마", "리무", "후일라", "나리뇨", "카우카", "톨리마", "안티오키아", "보케테", "볼칸", "안티구아", "우에우에테낭고", "아카테낭고", "타라주", "웨스트 밸리", "니에리", "키리냐가", "엠부", "키암부", "무랑가", "세하도", "술라웨시", "토라자", "아체", "가요", "만델링", "카하마르카", "쿠스코", "치아파스", "나야리트", "달랏", "치앙라이", "치앙마이", "도이창")
private val VARIETIES = listOf("핑크 버번", "레드 버번", "옐로 버번", "게이샤", "게샤", "geisha", "gesha", "시드라", "sidra", "74158", "74110", "74112", "74165", "버번", "티피카", "카투라", "카투아이", "SL28", "SL34", "파카마라", "루이루", "바티안", "에어룸", "히어룸", "수단 루메", "유제니오이데스", "마라고지페", "쿠르메", "월섬", "자바", "카스티요")
private val PROCESSES = listOf("무산소|애너로빅|애나에로빅|anaerobic" to "무산소", "카보닉|carbonic" to "카보닉 마세레이션", "더블\\s?퍼먼|double\\s?ferm" to "더블 퍼먼테이션", "인퓨즈|infused" to "인퓨즈드", "써모\\s?쇼크|thermal\\s?shock" to "써모쇼크", "세미\\s?워시드|semi[-\\s]?washed" to "세미워시드", "워시드|washed|수세식" to "워시드", "내추럴|내츄럴|natural" to "내추럴", "허니|honey" to "허니", "웻\\s?헐|wet[-\\s]?hull" to "웻헐")
/** 산지를 적지 않아도 지역으로 아는 나라. 다른 말에 섞이기 쉬운 '가요'는 뺌 */
private val REGION_LAND = listOf(
    "시다마|시다모|예가체프|예가체페|구지|함벨라|봄베|게뎁|우라가|벤사|아리차|첼벨레사|첼베사|하라르|짐마|리무" to "에티오피아", "니에리|키리냐가|엠부|키암부|무랑가" to "케냐",
    "후일라|우일라|나리뇨|카우카|톨리마|안티오키아" to "콜롬비아", "보케테|볼칸" to "파나마", "안티구아|우에우에테낭고|아카테낭고" to "과테말라", "타라주|따라주|웨스트 밸리" to "코스타리카",
    "세하도" to "브라질", "술라웨시|토라자|아체|만델링|수마트라" to "인도네시아", "카하마르카|쿠스코" to "페루", "치아파스|나야리트" to "멕시코", "달랏" to "베트남", "치앙라이|치앙마이|도이창" to "태국",
).map { it.first.rx() to it.second }
/** 글에 나온 나라 모두 */
fun landsIn(s: String): List<String> = if (s.isBlank()) emptyList() else ORIGINS.indices.filter { ORIGINS[it].rx().containsMatchIn(s) }.map { ORIGIN_NAMES[it] }
fun landsOf(region: String): List<String> = REGION_LAND.filter { it.first.containsMatchIn(region) }.map { it.second }
fun processesIn(s: String): List<String> = PROCESSES.filter { it.first.rx().containsMatchIn(s) }.map { it.second }.let { l -> if ("세미워시드" in l) l - "워시드" else l }
private val ROASTS = listOf("중약배전|약중배전|미디엄\\s?라이트|medium\\s?light" to "약중", "중강배전|미디엄\\s?다크|medium\\s?dark" to "중강", "약배전|라이트\\s?로스트|light\\s?roast|필터\\s?(?:용|로스팅|로스트)" to "약", "중배전|미디엄|medium" to "중", "강배전|다크|dark|에스프레소\\s?(?:용|로스팅)" to "강")
private fun String.rx() = Regex(this, RegexOption.IGNORE_CASE)

/** 무게를 뺀 자리에 남은 쉼표와 빈 괄호를 지움: '블렌드(, 필터추천)' → '블렌드(필터추천)' */
private fun unhole(s: String) = s.replace(Regex("\\(\\s*[,·/]\\s*"), "(").replace(Regex("\\s*[,·/]\\s*\\)"), ")").replace(Regex("\\(\\s*\\)"), "").replace(Regex("\\s*,(\\s*,)+"), ",").replace(Regex("\\s{2,}"), " ").replace(Regex("^[\\s,·/]+|[\\s,·/]+$"), "")
fun parseTitle(s: String): Title {
    val gram = "(\\d{2,4})\\s*(?:g|그램)(?![a-z])".rx()
    var left = s
    val regions = REGIONS.filter { r -> (r in left).also { if (it) left = left.replace(r, " ") } }
    left = s
    val vs = VARIETIES.filter { v -> val x = v.replace(" ", "\\s?").rx(); x.containsMatchIn(left).also { if (it) left = x.replaceFirst(left, " ") } }
        .map { when (it) { "geisha", "gesha", "게샤" -> "게이샤"; "sidra" -> "시드라"; else -> it } }.distinct()
    val ps = processesIn(s)
    return Title(
        s.replace(Regex("\\[[^\\]]*\\]"), "").replace(gram, "").let(::unhole),
        Regex("^\\s*\\[([^\\]]{1,20})\\]").find(s)?.groupValues?.get(1)?.trim(),
        ORIGINS.indexOfFirst { it.rx().containsMatchIn(s) }.takeIf { it >= 0 }?.let { ORIGIN_NAMES[it] },
        regions.joinToString(" ").ifEmpty { null }, vs.joinToString(", ").ifEmpty { null }, ps.joinToString(" ").ifEmpty { null },
        ROASTS.find { it.first.rx().containsMatchIn(s) }?.second, gram.find(s)?.groupValues?.get(1)?.toIntOrNull(),
    )
}
/** 쉼표나 빗금으로 적은 노트를 ' · '로 */
fun tidyNotes(s: String) = s.trim().split(Regex("\\s*[·,，、/|]\\s*")).filter { it.isNotEmpty() }.joinToString(" · ")
