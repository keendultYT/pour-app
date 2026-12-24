package com.keendult.pour.test.ailink

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors

/** 연결된 AI. 열쇠는 원래 글자가 아니라 해시만 둠 */
data class Pal(val id: String, val name: String, val place: String, val hash: String, val propose: Boolean, /** 연결할 때의 주소 */ val addr: String, val at: Long)
/** AI가 보낸 제안. 사용자가 저장하기 전에는 원두·레시피에 안 들어감 */
data class Offer(val id: String, /** beans · recipe */ val kind: String, val who: String, val at: Long, val body: JSONObject)
data class Did(val at: Long, val text: String)
/** PC에서 온 연결 요청 */
data class Knock(val id: String, val code: String, val place: String, val from: String, val at: Long)

data class LinkState(
    val on: Boolean = false, /** 열려 있는 주소 (192.168.0.12:8750) */ val addr: String? = null, /** 와이파이에 붙어 있는지 */ val wifi: Boolean = false, val failed: Boolean = false,
    val pals: List<Pal> = emptyList(), val offers: List<Offer> = emptyList(), val did: List<Did> = emptyList(), val knock: Knock? = null,
)

/**
 * AI 연결: 같은 와이파이의 PC에서 쓰는 AI가 원두 · 추출 기록 · 레시피를 읽고 제안을 보냄 (MCP, Streamable HTTP).
 *  - 처음에는 꺼져 있고, 켜도 앱이 화면에 보이는 동안만 열림
 *  - 새 연결은 AI 연결 화면을 보고 있을 때만 받고, 번호를 확인해 승인해야 열쇠를 줌
 *  - 지우기 · 고치기 · 저울이나 프린터를 움직이는 길은 아예 없음
 */
class AiLink(private val file: File, private val desk: Desk, private val now: () -> Long = System::currentTimeMillis) {
    private val lock = Any()
    private val _s = MutableStateFlow(LinkState())
    val state = _s.asStateFlow()
    /** 새 제안이 왔을 때 */
    var onOffer: (Offer) -> Unit = {}

    private val door = Http(::route)
    private val hand = Executors.newSingleThreadExecutor { Thread(it, "ai-link-hand").apply { isDaemon = true } }
    private var home: InetAddress? = null; private var seen = false; private var open: InetAddress? = null
    /** AI 연결 화면을 보고 있음 */
    @Volatile var watching = false; set(v) { field = v; if (!v) answer(null) }
    private var given: Pair<String, String?>? = null   // 요청 id → 열쇠(거절이면 null). 한 번만 줌

    init { hand.execute { load() } }

    // ---------- 켜고 끄기 ----------
    fun turn(on: Boolean) = hand.execute { set { it.copy(on = on, knock = null) }; save(); fit() }
    fun home(a: InetAddress?) = hand.execute { home = a; fit() }
    fun visible(v: Boolean) = hand.execute { seen = v; fit() }
    private fun fit() {
        val want = home.takeIf { _s.value.on && seen }
        if (want != open) {
            door.stop(); open = null
            var ad: String? = null; var bad = false
            if (want != null) try { val p = door.start(want, PORTS); open = want; ad = "${want.hostAddress}:$p" } catch (_: Exception) { bad = true }
            set { it.copy(addr = ad, failed = bad, knock = null) }
        }
        set { it.copy(wifi = home != null) }
    }

    // ---------- 폰에서 하는 일 ----------
    /** 연결 요청에 답함. [propose]가 null이면 거절 */
    fun answer(propose: Boolean?) = synchronized(lock) {
        val k = _s.value.knock ?: return@synchronized
        if (propose == null) { given = k.id to null; set { it.copy(knock = null) }; return@synchronized }
        val t = "pour_" + word(32); given = k.id to t
        set { it.copy(knock = null, pals = it.pals + Pal(word(9), "AI", k.place, sha(t), propose, it.addr.orEmpty(), now())) }
        note("${k.place} 연결"); keep()
    }
    fun propose(id: String, on: Boolean) = edit { s -> s.copy(pals = s.pals.map { if (it.id == id) it.copy(propose = on) else it }) }
    fun cut(id: String) { val p = _s.value.pals.find { it.id == id } ?: return; edit { s -> s.copy(pals = s.pals - p) }; note("${p.name} 연결을 끊음"); keep() }
    /** 제안을 저장했거나 버림 */
    fun done(o: Offer, saved: Boolean) { edit { s -> s.copy(offers = s.offers.filter { it.id != o.id }) }; note((if (o.kind == "beans") "원두 제안" else "레시피 제안") + if (saved) "을 저장함" else "을 버림"); keep() }

    // ---------- PC에서 온 것 ----------
    private fun route(r: Req): Res {
        val me = _s.value.addr ?: return Res(403)
        // 다른 사이트가 이름만 바꿔 이 주소로 보내는 것(DNS 바꿔치기)과 다른 사이트의 스크립트를 막음
        if (r.headers["host"] != me || r.headers["origin"].let { it != null && it != "http://$me" }) return Res(403)
        return when (r.path) {
            "/" -> if (r.method == "GET") Res(200, PAGE, "text/html", mapOf("Content-Security-Policy" to "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'", "Referrer-Policy" to "no-referrer")) else Res(405)
            "/pair" -> if (r.method == "POST") knock(r) else Res(405)
            "/pair/wait" -> if (r.method == "POST") waiting(r) else Res(405)
            "/mcp" -> if (r.method == "POST") talk(r) else Res(405, more = mapOf("Allow" to "POST"))
            else -> Res(404)
        }
    }

    private fun json(code: Int, f: JSONObject.() -> Unit) = Res(code, JSONObject().apply(f).toString())
    private fun parse(s: String) = try { JSONObject(s) } catch (_: JSONException) { null }

    private fun knock(r: Req): Res = synchronized(lock) {
        // 폼으로는 만들 수 없는 형식만 받음: 다른 사이트가 몰래 누르게 하지 못함
        if (r.headers["content-type"]?.startsWith("application/json") != true) return Res(403)
        if (!watching) return json(409) { put("why", "closed") }
        val old = _s.value.knock?.takeIf { now() - it.at < WAIT }
        if (old != null && old.from != r.from) return json(409) { put("why", "busy") }
        if (_s.value.pals.size >= 5) return json(409) { put("why", "full") }
        val k = Knock(word(16), "%06d".format(java.util.Locale.US, RND.nextInt(1_000_000)), placeOf(r.headers["user-agent"].orEmpty()), r.from, now())
        given = null; set { it.copy(knock = k) }
        json(200) { put("id", k.id); put("code", k.code) }
    }

    private fun waiting(r: Req): Res = synchronized(lock) {
        val id = parse(r.body)?.optString("id").orEmpty(); val g = given
        if (g != null && g.first == id) { given = null; return json(200) { put("state", if (g.second == null) "no" else "ok"); g.second?.let { put("token", it) } } }
        val k = _s.value.knock
        if (k?.id == id) { if (now() - k.at < WAIT) return json(200) { put("state", "wait") }; set { it.copy(knock = null) } }
        json(200) { put("state", "late") }
    }

    private fun talk(r: Req): Res {
        val t = r.headers["authorization"]?.takeIf { it.startsWith("Bearer ", true) }?.drop(7)?.trim().orEmpty(); val h = sha(t).toByteArray()
        val pal = _s.value.pals.find { MessageDigest.isEqual(it.hash.toByteArray(), h) } ?: return Res(401)
        val q = parse(r.body) ?: return rpc(null) { put("error", err(-32700, "Parse error")) }
        val id = q.opt("id"); if (id == null || id == JSONObject.NULL) return Res(202)   // 알림에는 답하지 않음
        val p = q.optJSONObject("params") ?: JSONObject()
        return when (q.optString("method")) {
            "initialize" -> {
                val name = nameOf(p.optJSONObject("clientInfo")?.optString("name").orEmpty())
                edit { s -> s.copy(pals = s.pals.map { if (it.id == pal.id) it.copy(name = name, at = now()) else it }) }
                rpc(id) {
                    put("result", JSONObject().put("protocolVersion", p.optString("protocolVersion").takeIf { it in VERSIONS } ?: VERSIONS[0])
                        .put("capabilities", JSONObject().put("tools", JSONObject())).put("serverInfo", JSONObject().put("name", "pour").put("title", "더블블룸").put("version", com.keendult.pour.test.BuildConfig.VERSION_NAME)).put("instructions", GUIDE))
                }
            }
            "ping" -> rpc(id) { put("result", JSONObject()) }
            "tools/list" -> rpc(id) { put("result", JSONObject().put("tools", Tools.list)) }
            "tools/call" -> {
                val out = try { call(pal, p.optString("name"), p.optJSONObject("arguments") ?: JSONObject()) } catch (e: Refuse) { e } ?: return rpc(id) { put("error", err(-32602, "Unknown tool")) }
                val bad = out is Refuse
                rpc(id) { put("result", JSONObject().put("content", JSONArray().put(JSONObject().put("type", "text").put("text", if (out is Refuse) out.message else out.toString()))).put("isError", bad)) }
            }
            else -> rpc(id) { put("error", err(-32601, "Method not found")) }
        }
    }
    private fun rpc(id: Any?, f: JSONObject.() -> Unit) = json(200) { put("jsonrpc", "2.0"); put("id", id ?: JSONObject.NULL); f() }
    private fun err(c: Int, m: String) = JSONObject().put("code", c).put("message", m)

    /** 모르는 도구면 null */
    private fun call(pal: Pal, name: String, a: JSONObject): Any? {
        val who = pal.name
        fun offer(kind: String, body: () -> JSONObject): JSONObject {
            if (_s.value.pals.find { it.id == pal.id }?.propose != true) { note("$who · 제안을 막음"); keep(); throw Refuse("폰의 더블블룸에서 '제안 받기'가 꺼져 있어 보내지 못했어요. 읽기만 할 수 있어요. 사용자에게 설정 → AI 연결에서 켜 달라고 알려 주세요.") }
            val o = Offer(word(9), kind, who, now(), body())
            synchronized(lock) { if (_s.value.offers.size >= 20) throw Refuse("확인하지 않은 제안이 20개라 더 받을 수 없어요. 사용자가 폰에서 먼저 확인해야 해요."); set { it.copy(offers = listOf(o) + it.offers) } }
            note("$who · ${if (kind == "beans") "원두" else "레시피"} 제안"); keep(); onOffer(o)
            return JSONObject().put("sent", true).put("next", "폰의 더블블룸에서 사용자가 확인하고 저장해야 들어가요. 저장됐다고 말하지 마세요.")
        }
        val out: JSONObject = when (name) {
            "list_beans" -> desk.beans(a).also { note("$who · 원두 ${it.optJSONArray("beans")?.length()}개 읽음") }
            "list_records" -> desk.records(a).also { note("$who · 기록 ${it.optJSONArray("records")?.length()}개 읽음") }
            "list_recipes" -> desk.recipes(a).also { note("$who · 레시피 ${it.optJSONArray("recipes")?.length()}개 읽음") }
            "propose_beans" -> offer("beans") { desk.checkBeans(a) }
            "propose_recipe" -> offer("recipe") { desk.checkRecipe(a) }
            else -> return null
        }
        edit { s -> s.copy(pals = s.pals.map { if (it.id == pal.id) it.copy(at = now()) else it }) }
        return out
    }

    // ---------- 저장 ----------
    private inline fun set(f: (LinkState) -> LinkState) = synchronized(lock) { _s.value = f(_s.value) }
    private fun edit(f: (LinkState) -> LinkState) { set(f); keep() }
    private fun note(t: String) = set { it.copy(did = (listOf(Did(now(), t)) + it.did.filterIndexed { i, d -> i > 0 || d.text != t || now() - d.at > 60_000 }).take(20)) }
    private fun keep() { hand.execute { save() } }
    private fun load() {
        val o = try { if (file.exists()) JSONObject(file.readText()) else return } catch (_: Exception) { return }
        fun <T> l(k: String, f: (JSONObject) -> T) = o.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map(f) }.orEmpty()
        set {
            it.copy(o.optBoolean("on"), pals = l("pals") { x -> Pal(x.optString("id"), x.optString("name"), x.optString("place"), x.optString("hash"), x.optBoolean("propose"), x.optString("addr"), x.optLong("at")) },
                offers = l("offers") { x -> Offer(x.optString("id"), x.optString("kind"), x.optString("who"), x.optLong("at"), x.optJSONObject("body") ?: JSONObject()) }, did = l("did") { x -> Did(x.optLong("at"), x.optString("text")) })
        }
    }
    private fun save() {
        val s = _s.value
        val o = JSONObject().put("on", s.on)
            .put("pals", JSONArray(s.pals.map { JSONObject().put("id", it.id).put("name", it.name).put("place", it.place).put("hash", it.hash).put("propose", it.propose).put("addr", it.addr).put("at", it.at) }))
            .put("offers", JSONArray(s.offers.map { JSONObject().put("id", it.id).put("kind", it.kind).put("who", it.who).put("at", it.at).put("body", it.body) }))
            .put("did", JSONArray(s.did.map { JSONObject().put("at", it.at).put("text", it.text) }))
        try { val t = File(file.path + ".tmp"); t.writeText(o.toString()); if (!t.renameTo(file)) { t.copyTo(file, true); t.delete() } } catch (_: java.io.IOException) { }
    }

    companion object {
        val PORTS = listOf(8750, 8751, 8752, 8753); const val WAIT = 120_000L
        private val VERSIONS = listOf("2025-06-18", "2025-11-25", "2025-03-26", "2024-11-05")
        private val RND = SecureRandom()
        private fun word(n: Int) = ByteArray(n).also(RND::nextBytes).let { java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        private fun sha(t: String) = MessageDigest.getInstance("SHA-256").digest(t.toByteArray()).joinToString("") { "%02x".format(it) }
        fun placeOf(ua: String) = when { "Windows" in ua -> "윈도우 PC"; "Android" in ua || "iPhone" in ua -> "다른 폰"; "Mac" in ua -> "맥"; "Linux" in ua || "CrOS" in ua -> "리눅스 PC"; else -> "이름 모를 기기" }
        fun nameOf(n: String) = when { n.startsWith("claude-code", true) -> "클로드 코드"; "claude" in n.lowercase() -> "클로드"; "muse" in n.lowercase() -> "뮤즈"; "codex" in n.lowercase() -> "코덱스"; "gemini" in n.lowercase() -> "제미나이"; else -> n.filter { it.isLetterOrDigit() || it in " -_." }.trim().take(24).ifEmpty { "AI" } }
        private val GUIDE = """
            더블블룸 (Double Bloom, formerly Pour) is a hand-drip coffee app on the user's phone. You can read their beans, brew records and recipes, and send proposals.
            Proposals are NOT saved until the user reviews them on the phone, so say you sent them, never that you registered them. Nothing can be deleted or edited from here.
            Beans: skip items that are not coffee beans. Never use an order, payment or delivery date as the roast date; leave roast_date out unless it is stated. If the bag weight is unknown, ask the user instead of guessing.
            Recipes: read list_records first and base reasons on what the records actually show; say so plainly when there is little to go on. pours[].total_g is the cumulative water weight on the scale. Reply in the user's language; write names and reasons in Korean unless the user writes in another language.
        """.trimIndent()
    }
}
/** AI에게 그대로 돌려줄 거절 까닭 */
class Refuse(m: String) : Exception(m)
