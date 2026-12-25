package com.keendult.pour.test.data

import com.keendult.pour.test.BuildConfig
import com.keendult.pour.test.scale.Sample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.ceil

/** 시험 앱의 기록은 베타 자리에만 올림 (진짜 커뮤니티와 섞이지 않게). 플레이에 올리는 앱(-Pplay)만 false */
const val BETA = BuildConfig.BETA

/** 서버가 이유를 알려 준 실패. 인터넷이 안 되면 [code]가 빈 값 */
class NetError(message: String, val code: String = "") : Exception(message)

fun interface Net { suspend fun call(path: String, body: JSONObject?, beta: Boolean): JSONObject }

/** pour-guide worker/worker.js */
class HttpNet(private val base: String = "https://pour-community.keendult.workers.dev", private val log: (String) -> Unit = {}) : Net {
    override suspend fun call(path: String, body: JSONObject?, beta: Boolean): JSONObject = try { ask(path, body, beta) } catch (e: NetError) { log("${path.substringBefore('?')} 실패 ${e.code.ifEmpty { "인터넷" }}"); throw e }
    private suspend fun ask(path: String, body: JSONObject?, beta: Boolean): JSONObject = withContext(Dispatchers.IO) {
        val offline = NetError("인터넷 연결을 확인해 주세요")
        val (code, text) = try {
            val c = URL(base + path + if (beta) (if ('?' in path) "&beta=1" else "?beta=1") else "").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000; c.useCaches = false
                c.readTimeout = if (path.startsWith("/bean-orders")) 90_000 else 20_000   // AI가 긴 캡처를 읽는 동안 기다림
                c.setRequestProperty("Origin", if (beta) "https://beta.keendult.com" else "https://pour.keendult.com")   // 서버는 아는 주소에서 온 것만 받음
                if (body != null) { c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toString().toByteArray()) } }
                c.responseCode to ((if (c.responseCode < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() } ?: "")
            } finally { c.disconnect() }
        } catch (_: java.io.IOException) { throw offline }
        val o = try { JSONObject(text) } catch (_: Exception) { throw if (code < 400) offline else NetError("서버가 잠시 쉬고 있어요. 조금 뒤에 다시 해 주세요", "server") }
        if (code >= 400) throw NetError(o.optString("message").takeIf { it.isNotEmpty() && code < 500 } ?: "서버가 잠시 쉬고 있어요. 조금 뒤에 다시 해 주세요", o.optString("error").ifEmpty { "server" })
        o
    }
}

/** 커뮤니티에 올라온 기록 하나 */
class Entry(val o: JSONObject, val week: String, val beta: Boolean = BETA) {
    private fun s(k: String) = if (o.isNull(k)) "" else o.optString(k).trim()
    private fun d(k: String) = if (o.isNull(k)) null else o.optDouble(k).takeIf { !it.isNaN() }
    val id = s("id"); val at = o.optLong("at"); val name = s("name"); val nick = s("nick"); val tag = s("tag")
    /** 사람을 가리키는 이름 */
    val who = if (tag.isEmpty()) nick else "$nick#$tag"
    val score = if (o.isNull("score")) null else o.optInt("score"); val ranked = o.optBoolean("ranked")
    val t = d("t") ?: 0.0; val w = d("w") ?: 0.0; val dose = d("dose") ?: 0.0; val total = d("total") ?: w
    val samples: List<Sample> by lazy { o.optJSONArray("samples")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.takeIf { it.length() > 1 }?.let { Sample(it.optDouble(0), it.optDouble(1)) } } }.orEmpty() }
    val flavors: List<String> = o.optJSONArray("flavors")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
    val memo = s("memo"); val bean = s("bean"); val roaster = s("roaster"); val origin = s("origin"); val process = s("process"); val rnotes = s("rnotes")
    val grinder = s("grinder"); val setting = s("setting"); val dripper = s("dripper"); val water = s("water"); val temp = d("temp")
    val grind = listOf(grinder, setting).filter { it.isNotEmpty() }.joinToString(" ")
    /** 다시 불러오거나 따라 내릴 때 쓰는 기록 모양 (웹 openRestore와 같음) */
    fun record(): Record = recordFrom(JSONObject().apply {
        put("id", "h$at$id"); put("date", if (o.optLong("brewAt") > 0) o.optLong("brewAt") else at)
        for (k in listOf("name", "dose", "total", "endMin", "endMax", "t", "w", "src", "steps", "samples", "score", "flavors", "memo", "grinder", "setting")) if (!o.isNull(k) && o.get(k) != "") put(k, o.get(k))
        temp?.let { put("tempC", it) }; if (bean.isNotEmpty()) put("beanName", bean); put("restored", true)
        put("shared", JSONObject().put("week", week).put("id", id).put("ranked", ranked).put("score", score ?: JSONObject.NULL).put("beta", beta))
    })
}

class Week(o: JSONObject, beta: Boolean = BETA) {
    val week: String = o.optString("week"); val to = o.optLong("to"); val prev: String = o.optString("prevWeek")
    val recipe = o.optJSONObject("challenge")?.optString("recipe")?.ifEmpty { null }
    val note = o.optJSONObject("challenge")?.let { if (it.isNull("note")) "" else it.optString("note") }.orEmpty()
    val prevRecipe = o.optJSONObject("prevChallenge")?.optString("recipe")?.ifEmpty { null }
    val entries = o.optJSONArray("entries").list(week, beta)
    val winner = o.optJSONObject("prevWinner")?.let { Entry(it, prev, beta) }
    /** 순위: 사람마다 가장 높은 기록 하나 */
    val ranks = entries.filter { it.ranked && it.score != null }.sortedWith(compareByDescending<Entry> { it.score }.thenBy { it.at }).distinctBy { it.who }
    val free = entries.filter { !it.ranked }.sortedByDescending { it.at }
    fun left(now: Long) = ceil((to - now) / 86_400_000.0).toInt().let { if (it <= 1) "오늘까지" else "${it}일 남음" }
    private fun JSONArray?.list(w: String, beta: Boolean) = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }.map { Entry(it, w, beta) }.filter { it.id.isNotEmpty() }
}

/** 커뮤니티에서 쓰는 내 이름과 보지 않기로 한 사람. 웹과 같은 자리(flags)에 두어 백업으로 같이 옮겨짐 */
data class Me(val nick: String = "", val tag: String = "", val fixed: Boolean = false, val hidden: Set<String> = emptySet(), val seen: String = "") {
    val who get() = "$nick#$tag"
    companion object {
        fun from(o: JSONObject): Me { val f = o.optJSONObject("flags") ?: return Me(); val h = f.optJSONArray("cmHide")
            return Me(f.optString("nick"), f.optString("tag"), f.optBoolean("nickFixed") && f.optString("nick").isNotEmpty(), h?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() }.orEmpty(), f.optString("cmSeen")) }
        private val A = listOf("산미좋은", "달달한", "느긋한", "부지런한", "졸린", "들뜬", "진지한", "수줍은", "용감한", "다정한", "새침한", "꼼꼼한", "향긋한", "깔끔한", "묵직한", "상큼한", "고소한", "쌉싸름한", "잠깬", "뜸들이는", "낙차큰", "물줄기고운", "스월하는", "과추출된", "미분많은", "크레마없는", "가늘게붓는", "원두고르는")
        private val B = listOf("게이샤", "버번", "카투라", "파카마라", "시다모", "예가체프", "구지", "하라즈", "드리퍼", "케틀", "서버", "필터", "그라인더", "저울", "로스터", "바리스타", "홈카페러", "원두콩", "커피빈", "라떼", "에스프레소", "콜드브루", "아메리카노", "핸드드립", "멜로드립", "뜸", "블룸", "크레마")
        fun random() = A.random() + B.random()
    }
}

// ---------- 올린 기록 ----------
/** 올린 곳. 내릴 열쇠는 따로 보관하므로 폰에서 기록을 지워도 내릴 수 있음 */
data class Shared(val week: String, val id: String, val beta: Boolean, val listed: Boolean) { val url get() = pageOf(id, beta) }
fun pageOf(id: String, beta: Boolean) = "https://${if (beta) "beta" else "pour"}.keendult.com/r/$id"
val Record.shared: Shared? get() = more.takeIf { it.isNotEmpty() }?.let { JSONObject(it).optJSONObject("shared") }?.let { s -> if (s.optString("id").isEmpty() || s.optString("week").isEmpty()) null else Shared(s.optString("week"), s.optString("id"), s.optBoolean("beta"), !s.optBoolean("unl")) }
/** 커뮤니티에 공유한 기록의 주소 */
val Record.url get() = shared?.url
/** 서버가 받는 기록인지: 레시피로 저울을 써서 내린 것 */
val Record.sharable get() = !fromBook && !demo && !broken && seconds in 5.0..1200.0 && (dose ?: 0.0) in 1.0..100.0 && water in 5.0..2000.0 && samples.size > 9 && more.isNotEmpty() && steps.isNotEmpty()
/** 체험 저울로 내린 것 */
val Record.demo get() = more.isNotEmpty() && JSONObject(more).optBoolean("demo")

/** 같이 올릴 원두 정보와 추출 조건 (웹 shareInfo) */
class ShareInfo(r: Record, b: Bean?, dripper: String) {
    val bean = linkedMapOf("bean" to (b?.label ?: r.bean.orEmpty()), "roaster" to b?.roaster.orEmpty(), "origin" to b?.origin.orEmpty(), "process" to b?.process.orEmpty(), "rnotes" to b?.notes.orEmpty()).filterValues { it.isNotEmpty() }
    val brew: Map<String, Any> = linkedMapOf<String, Any?>("temp" to r.tempC, "grinder" to r.grinder, "setting" to r.setting, "dripper" to dripper.ifEmpty { null }, "water" to r.waterName).filterValues { it != null }.mapValues { it.value!! }
    val beanText = listOf("bean", "roaster", "origin", "process").mapNotNull { bean[it] }.joinToString(" · ")
    val brewText = listOfNotNull(r.tempC?.let { "${it.n()}℃" }, listOfNotNull(r.grinder, r.setting).joinToString(" ").ifEmpty { null }, dripper.ifEmpty { null }, r.waterName).joinToString(" · ")
}

// ---------- 그라인더 ----------
class GrindShare(val id: String, val who: String, val grinder: String, val key: String, val setting: String, val d50: Double) { val number = num(setting) }
fun grindShares(o: JSONObject): List<GrindShare> = o.optJSONArray("entries")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
    .map { GrindShare(it.optString("id"), it.optString("nick") + "#" + it.optString("tag"), it.optString("grinder"), it.optString("gkey").ifEmpty { grindKey(it.optString("grinder")) }, it.optString("setting"), it.optDouble("d50", 0.0)) }.filter { it.d50 > 0 && it.key.isNotEmpty() }
/** '코만단테 C40' = '코만단테c40' (서버 gkeyOf) */
fun grindKey(s: String) = s.lowercase().replace(Regex("[\\s\\-_.·()\\[\\]/]+"), "")

/** 같은 그라인더를 쓰는 사람들이 [um] 크기를 몇 번으로 가는지. 잰 점이 모자라 알 수 없으면 [lo]가 null */
class MillGroup(val name: String, val key: String, val people: Int, val count: Int, val lo: Double?, val hi: Double?) {
    val range get() = if (lo == null || hi == null) "아직 몰라요" else if (setText(lo) == setText(hi)) "${setText(lo)}번" else "${setText(lo)}~${setText(hi)}번"
}
fun millGroups(all: List<GrindShare>, um: Double): List<MillGroup> = all.groupBy { it.key }.map { (k, l) ->
    val pts = l.filter { it.number != null }
    val slope = slopeOf(pts)
    val at = if (slope == null) emptyList() else pts.groupBy { it.who }.values.map { p ->
        // 그 사람의 점 가운데 그 크기에 가장 가까운 것에서 기울기만큼 옮김
        val x = p.minBy { kotlin.math.abs(it.d50 - um) }; Math.round((x.number!! + (um - x.d50) / slope) * 2) / 2.0
    }.filter { it >= 0 }
    MillGroup(l.groupingBy { it.grinder }.eachCount().maxBy { it.value }.key, k, l.map { it.who }.distinct().size, l.size, at.minOrNull(), at.maxOrNull())
}.sortedWith(compareByDescending<MillGroup> { it.people }.thenByDescending { it.count })

/** 분쇄도 1에 µm가 얼마나 달라지는지: 두 점씩 이은 기울기의 가운데 값 (웹 gcFit) */
private fun slopeOf(l: List<GrindShare>): Double? {
    val v = buildList { for (i in l.indices) for (j in i + 1 until l.size) if (l[i].number != l[j].number) add((l[j].d50 - l[i].d50) / (l[j].number!! - l[i].number!!)) }.sorted()
    return v.getOrNull(v.size / 2)?.takeIf { kotlin.math.abs(it) > 1 }
}
/** 다른 사람이 적은 분쇄도가 대략 몇 µm인지 */
fun sizeOf(all: List<GrindShare>, grinder: String, setting: String): Double? {
    val x = num(setting) ?: return null; val l = all.filter { it.key == grindKey(grinder) && it.number != null }
    val near = l.filter { it.number == x }.map { it.d50 }.sorted(); if (near.isNotEmpty()) return near[near.size / 2]
    val s = slopeOf(l) ?: return null; val p = l.minBy { kotlin.math.abs(it.number!! - x) }
    return (p.d50 + s * (x - p.number!!)).takeIf { it in 200.0..2500.0 }
}
