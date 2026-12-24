package com.keendult.pour.test

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.ailink.*
import com.keendult.pour.test.data.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

internal val AI_BEANS = """{"beans":[{"name":"에티오피아 예가체프 게뎁 G1 내추럴","weight_g":220,"price_krw":23000,"origin":"에티오피아","region":"예가체프","process":"내추럴"},{"name":"과테말라 안티구아 SHB 워시드","weight_g":200,"bags":2,"price_krw":32000,"roast_level":"중강배전"}]}"""
internal val AI_RECIPE = """{"name":"예가체프 게뎁 15g","dose_g":15,"temp_c":94,"grind":"C40 24클릭","dripper":"V60","end_min_s":140,"end_max_s":170,"pours":[{"name":"뜸","at_s":0,"total_g":45},{"at_s":40,"total_g":120,"tip":"가운데부터 천천히 부어요"},{"at_s":75,"total_g":180},{"at_s":105,"total_g":240}],"reasons":["에티오피아 내추럴 4잔 중 별점 5점 두 잔이 모두 94℃였어요.","이 원두는 처음이라 비슷한 원두로 짐작한 값이에요."]}"""

/** 진짜 소켓으로 말하는 가짜 PC */
internal class AiPc(private val link: AiLink, private val from: String = "127.0.0.1") {
    constructor(app: PourApp) : this(app.link)
    var token = ""; var pairId = ""; var code = ""
    val addr get() = link.state.value.addr!!
    data class Got(val code: Int, val body: String, val raw: String) { val json get() = JSONObject(body) }
    fun raw(text: String): Got = Socket("127.0.0.1", addr.substringAfter(':').toInt()).use { s ->
        s.soTimeout = 9000; s.getOutputStream().run { write(text.toByteArray()); flush() }
        val r = String(s.getInputStream().readBytes()); Got(r.substringAfter(' ').take(3).toIntOrNull() ?: 0, r.substringAfter("\r\n\r\n", ""), r)
    }
    fun send(path: String, body: String?, vararg h: String, host: String = addr, type: String = "application/json", method: String = if (body == null) "GET" else "POST") =
        raw("$method $path HTTP/1.1\r\nHost: $host\r\n" + h.joinToString("") { "$it\r\n" } + (if (body != null) "Content-Type: $type\r\nContent-Length: ${body.toByteArray().size}\r\n" else "") + "\r\n" + body.orEmpty())
    fun ask() = send("/pair", "{}", "User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64)").also { if (it.code == 200) { pairId = it.json.getString("id"); code = it.json.getString("code") } }
    fun poll() = send("/pair/wait", """{"id":"$pairId"}""").json
    fun pair(answer: () -> Unit) { assertEquals(200, ask().code); answer(); token = poll().getString("token") }
    fun rpc(m: String, params: String = "{}", id: String = "1") = send("/mcp", """{"jsonrpc":"2.0","id":$id,"method":"$m","params":$params}""", "Authorization: Bearer $token", "Accept: application/json, text/event-stream")
    fun hello() = rpc("initialize", """{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"claude-code","version":"2"}}""")
    /** 글과 거절 여부 */
    fun tool(name: String, args: String = "{}") = rpc("tools/call", """{"name":"$name","arguments":$args}""").json.getJSONObject("result").let { it.getJSONArray("content").getJSONObject(0).getString("text") to it.getBoolean("isError") }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h915dp-port-xhdpi")
class AiLinkTest {
    private var time = 1_800_000_000_000L
    private val dir = File(System.getProperty("java.io.tmpdir"), "ai${System.nanoTime()}").apply { mkdirs() }
    private val beans = listOf(Bean("b1", "케냐 AA", roast = 1_799_000_000_000L, left = 120.0, total = 200.0, price = 20000, priceG = 200.0, photo = "비밀사진"), Bean("b2", "다 마신 것"))
    private val rec = recordFrom(JSONObject("""{"id":"h1","date":1799900000000,"name":"테스트","t":150,"w":240,"dose":15,"endKind":"cup","beanId":"b1","beanName":"케냐 AA","tempC":94,"grinder":"C40","setting":"24","memo":"묽음","taste":{"rating":4},"url":"x","steps":[{"name":"뜸","target":45,"at":0,"endW":46}],"samples":[[0,0],[1,2]]}"""))
    private fun link(file: String = "a.json") = AiLink(File(dir, file), Desk({ beans }, { listOf(rec) }, { emptyList() }) { time }) { time }.also { made += it }
    private val made = ArrayList<AiLink>()
    @org.junit.After fun close() { made.forEach { it.visible(false) }; made.forEach { l -> until { l.state.value.addr == null } } }
    private fun until(ok: () -> Boolean) { repeat(400) { if (ok()) return; Thread.sleep(10) }; fail("기다려도 안 됨") }
    private fun AiLink.up(): AiPc { home(InetAddress.getLoopbackAddress()); visible(true); turn(true); until { state.value.addr != null }; return AiPc(this) }

    @Test fun offByDefaultAndOnlyWhileSeen() {
        val l = link(); l.home(InetAddress.getLoopbackAddress()); l.visible(true); Thread.sleep(100); assertNull("처음에는 꺼짐", l.state.value.addr)
        val pc = l.up(); val port = pc.addr.substringAfter(':').toInt(); assertEquals(200, pc.send("/", null).code)
        l.visible(false); until { l.state.value.addr == null }; until { runCatching { Socket("127.0.0.1", port).close() }.isFailure }   // 받던 줄이 깨어나 닫을 때까지 몇 ms 걸릴 수 있음
        l.visible(true); until { l.state.value.addr != null }; l.home(null); until { l.state.value.addr == null && !l.state.value.wifi }
    }

    @Test fun pairing() {
        val l = link(); val pc = l.up()
        assertEquals("화면을 안 보면 안 받음", "closed", pc.ask().json.getString("why")); l.watching = true
        assertEquals(200, pc.ask().code); val k = l.state.value.knock!!; assertEquals(pc.code, k.code); assertEquals("윈도우 PC", k.place); assertEquals("wait", pc.poll().getString("state"))
        l.answer(null); assertEquals("no", pc.poll().getString("state")); assertEquals("한 번만 답함", "late", pc.poll().getString("state")); assertTrue(l.state.value.pals.isEmpty())
        pc.ask(); time += AiLink.WAIT + 1; assertEquals("late", pc.poll().getString("state")); assertNull(l.state.value.knock)
        pc.pair { l.answer(true) }; assertEquals("열쇠도 한 번만", "late", pc.poll().getString("state")); assertEquals(200, pc.hello().code); assertEquals("클로드 코드", l.state.value.pals.single().name)
        until { File(dir, "a.json").run { exists() && "클로드 코드" in readText() } }; assertFalse("열쇠 글자는 파일에 없음", pc.token in File(dir, "a.json").readText())
        pc.ask(); l.watching = false; assertNull("화면을 나가면 거절", l.state.value.knock)
        val again = link(); until { again.state.value.pals.size == 1 }; l.turn(false); until { l.state.value.addr == null }; again.home(InetAddress.getLoopbackAddress()); again.turn(true); again.visible(true); until { again.state.value.addr != null }
        val b = AiPc(again); b.token = pc.token; assertEquals("앱을 껐다 켜도 그대로", 200, b.rpc("ping").code)
        again.cut(again.state.value.pals.single().id); assertEquals("끊으면 바로 막힘", 401, b.rpc("ping").code)
    }

    @Test fun names() { listOf("claude-code" to "클로드 코드", "codex-mcp-client" to "코덱스", "gemini-cli-mcp-client" to "제미나이", "other tool" to "other tool").forEach { assertEquals(it.second, AiLink.nameOf(it.first)) } }

    @Test fun strangersAreRefused() {
        val l = link(); val pc = l.up(); l.watching = true
        assertEquals(401, pc.rpc("tools/list").code); pc.token = ""; assertEquals(401, pc.rpc("tools/list").code)
        assertEquals("다른 이름으로 온 것", 403, pc.send("/", null, host = "evil.example:8750").code); assertEquals("다른 사이트의 스크립트", 403, pc.send("/pair", "{}", "Origin: http://evil.example").code); assertEquals(403, pc.send("/pair", "{}", "Origin: null").code)
        assertEquals("폼으로 몰래 누르기", 403, pc.send("/pair", "{}", type = "text/plain").code); assertNull(l.state.value.knock)
        assertEquals(200, pc.send("/pair", "{}", "Origin: http://${pc.addr}").code)
        assertEquals(405, pc.send("/mcp", null).code); assertEquals(404, pc.send("/data/records.json", null).code); assertEquals(404, pc.send("/../records.json", null).code)
        assertEquals(413, pc.raw("POST /mcp HTTP/1.1\r\nHost: ${pc.addr}\r\nContent-Length: 9999999\r\n\r\n").code); assertEquals(400, pc.raw("POST /mcp HTTP/1.1\r\nHost: ${pc.addr}\r\nContent-Length: -1\r\n\r\n").code)
        assertEquals(431, pc.raw("GET / HTTP/1.1\r\nX: ${"a".repeat(16500)}").code); assertEquals(411, pc.raw("POST /mcp HTTP/1.1\r\nHost: ${pc.addr}\r\nTransfer-Encoding: chunked\r\n\r\n").code); assertEquals(400, pc.raw("hi\r\n\r\n").code)
        // 말없이 붙어만 있는 연결이 많아도 다시 받음
        val idle = List(12) { runCatching { Socket("127.0.0.1", pc.addr.substringAfter(':').toInt()) }.getOrNull() }; Thread.sleep(100); idle.forEach { it?.close() }; Thread.sleep(200); assertEquals(200, pc.send("/", null).code)
    }

    @Test fun reading() {
        val l = link(); val pc = l.up(); l.watching = true; pc.pair { l.answer(false) }
        val i = pc.hello().json.getJSONObject("result"); assertEquals("2025-06-18", i.getString("protocolVersion")); assertTrue(i.getJSONObject("capabilities").has("tools"))
        assertEquals(202, pc.send("/mcp", """{"jsonrpc":"2.0","method":"notifications/initialized"}""", "Authorization: Bearer ${pc.token}").code)
        val t = pc.rpc("tools/list", id = "\"글자 id\"").json; assertEquals("글자 id", t.getString("id")); assertEquals(5, t.getJSONObject("result").getJSONArray("tools").length())
        val b = pc.tool("list_beans").first; assertTrue("케냐 AA" in b && "다 마신 것" !in b); assertFalse("사진은 안 나감", "비밀사진" in b); assertTrue("다 마신 것" in pc.tool("list_beans", """{"include_finished":true}""").first)
        val r = JSONObject(pc.tool("list_records").first).getJSONArray("records").getJSONObject(0); assertEquals(94, r.getInt("temp_c")); assertEquals("묽음", r.getString("memo")); assertEquals(4, r.getInt("rating_of_5")); assertEquals(46, r.getJSONArray("pours").getJSONObject(0).getInt("real_g"))
        assertEquals(0, JSONObject(pc.tool("list_records", """{"bean_id":"없음"}""").first).getInt("total")); assertTrue(pc.tool("list_records", """{"limit":"많이"}""").second)
        pc.tool("propose_beans", AI_BEANS).let { assertTrue("제안을 끄면 막힘", it.second && "제안 받기" in it.first) }; assertTrue(l.state.value.offers.isEmpty())
        assertEquals(-32602, pc.rpc("tools/call", """{"name":"delete_all"}""").json.getJSONObject("error").getInt("code")); assertEquals(-32601, pc.rpc("resources/list").json.getJSONObject("error").getInt("code")); assertEquals(-32700, pc.send("/mcp", "{", "Authorization: Bearer ${pc.token}").json.getJSONObject("error").getInt("code"))
    }

    @Test fun offersAreChecked() {
        val l = link(); val pc = l.up(); l.watching = true; pc.pair { l.answer(true) }; pc.hello()
        fun no(tool: String, args: String, why: String) = pc.tool(tool, args).let { assertTrue("$args → ${it.first}", it.second && why in it.first) }
        no("propose_beans", "{}", "beans"); no("propose_beans", """{"beans":[{"name":"무게 모름"}]}""", "물어봐"); no("propose_beans", """{"beans":[{"name":"가","weight_g":200,"roast_date":"2099-01-01"}]}""", "로스팅 날짜"); no("propose_beans", """{"beans":[{"name":"가","weight_g":200,"roast_date":"2026-02-31"}]}""", "모양"); no("propose_beans", """{"beans":[{"name":"가","weight_g":200,"roast_level":"아주 셈"}]}""", "roast_level")
        no("propose_recipe", AI_RECIPE.replace("\"total_g\":180", "\"total_g\":90"), "커야"); no("propose_recipe", AI_RECIPE.replace("\"dose_g\":15", "\"dose_g\":3"), "배예요"); no("propose_recipe", AI_RECIPE.replace("\"temp_c\":94", "\"temp_c\":940"), "사이"); no("propose_recipe", AI_RECIPE.replace(Regex("\"reasons\":.*\\]"), "\"reasons\":[]"), "reasons")
        assertTrue(l.state.value.offers.isEmpty())
        assertFalse(pc.tool("propose_beans", AI_BEANS).second); assertFalse(pc.tool("propose_recipe", AI_RECIPE).second); val (rc, bn) = l.state.value.offers
        val b = bn.beans(time); assertEquals(400.0, b[1].left, 0.0); assertEquals(80.0, b[1].perG!!, .01); assertEquals("중강", b[1].level); assertNull(b[0].roast); assertNotEquals(b[0].id, b[1].id)
        val r = rc.recipe("c9")!!; assertNull(r.problem()); assertEquals("C40 24클릭", r.grindNote); assertEquals("94℃", r.temp); assertEquals(240.0, r.total, 0.0); assertTrue(r.own); assertEquals(r.pours, recipeFrom(r.toJson())!!.pours)
        repeat(18) { pc.tool("propose_recipe", AI_RECIPE) }; no("propose_recipe", AI_RECIPE, "20개")
    }

    /** 다른 AI 프로그램을 손으로 붙여 볼 때: AI_HOLD=파일 이면 주소와 열쇠를 적어 두고, 파일이 지워질 때까지 서버를 켜 둠 */
    @Test fun hold() {
        val f = File(System.getenv("AI_HOLD") ?: run { assumeTrue(false); return }); val l = link(); val pc = l.up(); l.watching = true; pc.pair { l.answer(true) }; f.writeText("${pc.addr}\n${pc.token}\n")
        val end = System.nanoTime() + 300_000_000_000L; while (f.exists() && System.nanoTime() < end) Thread.sleep(300); println("HOLD ${l.state.value.pals.map { it.name }} ${l.state.value.did.map { it.text }}")
    }

    /** 이 컴퓨터에 있는 진짜 클로드 코드로 연결 (AI_CLI=1일 때만) */
    @Test fun realClaudeCode() {
        assumeTrue(System.getenv("AI_CLI") != null)
        val l = link(); val pc = l.up(); l.watching = true; pc.pair { l.answer(true) }; val home = File(dir, "home").apply { mkdirs() }
        fun run(vararg a: String): String { val p = ProcessBuilder(*a).directory(home).redirectErrorStream(true).apply { environment()["HOME"] = home.path; environment()["CLAUDE_CONFIG_DIR"] = home.path; environment()["NO_PROXY"] = "127.0.0.1" }.start(); p.outputStream.close(); val o = p.inputStream.bufferedReader().readText(); p.waitFor(); return o }
        println("CLI " + run("claude", "mcp", "add", "--transport", "http", "-s", "user", "pour", "http://${pc.addr}/mcp", "--header", "Authorization: Bearer ${pc.token}").replace(pc.token, "***").take(400))
        val o = run("claude", "mcp", "list"); println("CLI " + o.replace(pc.token, "***").replace("\n", " / ").take(600)); println("CLI 이름 ${l.state.value.pals.map { it.name }}"); assertEquals("클로드 코드", l.state.value.pals.single().name)
    }
}

/** 화면에서 끝까지: 켜기 → 번호 확인 → 제안 → 저장 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h915dp-port-xhdpi")
class AiLinkAppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = androidx.lifecycle.ViewModelProvider(rule.activity)[T::class.java]
    private val ai get() = of<LinkViewModel>(); private val app get() = ai.getApplication<PourApp>()
    private fun pass(s: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((s * 20).toInt()) { rule.mainClock.advanceTimeBy(50); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS) }; Thread.sleep(40); ShadowLooper.idleMainLooper(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(50) }
    private fun until(ok: () -> Boolean) { repeat(300) { if (ok()) { pass(.6); return }; pass(.1) }; fail("기다려도 안 됨") }
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(1.0) }
    private fun shot(n: String) { rule.onRoot().captureRoboImage("build/shots/ai_$n.png") }
    private fun seen(s: String) = assertTrue(s, rule.onAllNodesWithText(s, substring = true).fetchSemanticsNodes().isNotEmpty())

    @Test fun wholeWay() {
        rule.mainClock.autoAdvance = false; pass(.5); val rc = of<RecipeViewModel>(); until { rc.ready && app.shelf.ready.value }
        tap(hasContentDescription("설정")); shot("0"); tap(hasText("AI 연결")); shot("hub"); seen("앱에서 조언 받기"); seen("아직 연결 안 했어요"); tap(hasText("PC 연결하기")); shot("1"); app.link.home(InetAddress.getLoopbackAddress())
        rule.onAllNodes(hasText("같은 와이파이의 AI 허용")).onLast().performSemanticsAction(SemanticsActions.OnClick); until { ai.state.addr != null }; seen(ai.state.addr!!); shot("2")
        val pc = AiPc(app); app.link.watching.let(::assertTrue); pc.ask(); until { ai.state.knock != null }; seen(pc.code.take(3) + " " + pc.code.drop(3)); seen("AI를 만든 회사로 전송돼요"); shot("3")
        tap(hasText("동의하고 연결")); pc.token = pc.poll().getString("token"); pc.hello(); pc.tool("list_records"); pc.tool("propose_beans", AI_BEANS); pc.tool("propose_recipe", AI_RECIPE); until { ai.state.offers.size == 2 }; shot("4")
        val n = app.shelf.beans.value.size; tap(hasText("AI가 보낸 제안 2개")); shot("5"); tap(hasText("새 원두 2개", substring = true)); shot("6"); assertEquals("보기만 해서는 안 들어감", n, app.shelf.beans.value.size)
        tap(hasText("원두 저장하기")); assertEquals(n + 2, app.shelf.beans.value.size); assertEquals(1, ai.state.offers.size); seen("원두를 저장했어요")
        tap(hasText("새 레시피", substring = true)); shot("7"); tap(hasText("내 레시피로 저장")); until { rc.book.own.any { it.name == "예가체프 게뎁 15g" } }; assertEquals(0, ai.state.offers.size); shot("8")
        pc.tool("propose_recipe", AI_RECIPE); until { ai.state.offers.size == 1 }; tap(hasText("새 레시피", substring = true)); val own = rc.book.own.size; tap(hasText("버리기")); assertEquals(own, rc.book.own.size); assertEquals(0, ai.state.offers.size)
        assertTrue("저장한 레시피를 다시 읽음", "예가체프 게뎁 15g" in pc.tool("list_recipes").first)
        ai.back(); pass(.5); pc.ask(); until { ai.state.knock != null }; rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; pass(.6); assertEquals("뒤로가기는 거절", "no", pc.poll().getString("state"))
        tap(hasText("연결 끊기")); assertEquals(401, pc.rpc("ping").code); app.link.turn(false)
        app.trail.text().let { t -> assertFalse("로그에 원두 이름이 없음", "예가체프" in t) }
    }
}
