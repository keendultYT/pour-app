package com.keendult.pour.test

import com.keendult.pour.test.ui.askLine
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.ailink.*
import com.keendult.pour.test.data.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

internal val TIP = """{"head":"조금 곱게 갈고 온도를 살짝 올려 보세요","changes":[{"what":"grind","to":"23클릭","why":"1분 40초에 끝나 물이 빨리 빠졌어요."},{"what":"temp","to":95,"why":"신맛이 튀어서 조금 더 녹여 내요."}],"answer":"단맛은 두 번째 물을 천천히 부으면 더 나와요."}"""

/** 진짜 소켓으로 답하는 가짜 AI */
internal class FakeAi : AutoCloseable {
    data class Ask(val path: String, val head: Map<String, String>, val body: String)
    private val s = ServerSocket(0, 20, InetAddress.getLoopbackAddress()); val asks = java.util.Collections.synchronizedList(ArrayList<Ask>())
    val base = "http://127.0.0.1:${s.localPort}/v1"; val port get() = s.localPort
    @Volatile var models = """{"object":"list","data":[{"id":"gemma3:27b"},{"id":"qwen3:8b"},{"id":"nomic-embed-text"}]}"""
    @Volatile var say = TIP; @Volatile var code = 200; @Volatile var extra = ""; @Volatile var hold = 0L; @Volatile var gone = 0
    @Volatile var wrap: (String) -> String = { JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("role", "assistant").put("content", it)))).toString() }
    private val door = thread(isDaemon = true) { while (!s.isClosed) { val c = try { s.accept() } catch (_: Exception) { break }; thread(isDaemon = true) { try { c.use {
        val i = c.getInputStream().buffered(); fun line(): String { val b = StringBuilder(); while (true) { val x = i.read(); if (x < 0 || x == 10) break; if (x != 13) b.append(x.toChar()) }; return b.toString() }
        val path = line().split(' ').getOrElse(1) { "" }; val h = HashMap<String, String>(); while (true) { val l = line(); if (l.isEmpty()) break; h[l.substringBefore(':').lowercase()] = l.substringAfter(':').trim() }
        val body = i.readNBytes(h["content-length"]?.toInt() ?: 0).decodeToString(); asks += Ask(path, h, body)
        if (hold > 0 && body.isNotEmpty()) { c.soTimeout = hold.toInt(); try { if (i.read() < 0) gone++ } catch (_: java.net.SocketTimeoutException) { } }
        val out = (if ("/models" in path) models else if (code == 200) wrap(say) else say).toByteArray()
        c.getOutputStream().run { write("HTTP/1.1 $code X\r\n${extra}Content-Type: application/json\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(out); flush() }
    } } catch (_: Exception) { } } } }
    /** 받던 줄이 끝날 때까지 기다려야 다음 연결이 확실히 거절됨 */
    override fun close() { s.close(); door.join(3000) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class AdviceTest {
    private val made = ArrayList<FakeAi>(); private fun ai() = FakeAi().also { made += it }
    @After fun close() = made.forEach { it.close() }
    private val log = ArrayList<String>(); private val call = AiCaller { log += it }
    private fun failure(f: suspend () -> Unit): AiFail { try { runBlocking { f() } } catch (e: AiFail) { return e }; throw AssertionError("실패해야 함") }
    private val rec = recordFrom(JSONObject("""{"id":"h1","date":1799900000000,"name":"테스트 15g","t":100,"w":240,"dose":15,"endKind":"cup","beanId":"b1","beanName":"케냐 AA","tempC":93,"grinder":"C40","setting":"24클릭","memo":"비밀메모","taste":{"acid":"sour"},"steps":[{"name":"뜸","target":45,"at":0,"endW":46},{"name":"2차","target":240,"at":40,"endW":240}]}"""))
    private val base get() = rec.base(emptyList())!!

    @Test fun addresses() {
        assertEquals(listOf("http://192.168.0.10:11434/v1", "http://192.168.0.10:1234/v1"), places(AiKind.PC, " 192.168.0.10 "))
        assertEquals(listOf("http://192.168.0.10:8080/v1"), places(AiKind.PC, "192.168.0.10:8080/")); assertEquals(listOf("http://pc.local:1234/v1"), places(AiKind.PC, "http://pc.local:1234/v1/chat/completions"))
        assertEquals(listOf("https://openrouter.ai/api/v1"), places(AiKind.OTHER, "openrouter.ai/api/v1"))
        listOf("", "ftp://a", "http://", "http://a b", "https://me:pw@x.com", "https://x.com?a=1").forEach { a -> assertTrue(a, runCatching { places(AiKind.OTHER, a) }.exceptionOrNull() is AiFail) }
        fun ip(s: String) = InetAddress.getByName(s).nearby()
        listOf("127.0.0.1", "192.168.0.3", "10.1.2.3", "172.20.0.1", "169.254.1.1", "100.100.1.1", "fd00::1", "fe80::1").forEach { assertTrue(it, ip(it)) }
        listOf("8.8.8.8", "172.32.0.1", "100.128.0.1", "2001:4860:4860::8888").forEach { assertFalse(it, ip(it)) }
        assertTrue("https" in failure { call.models(MyAi(AiKind.OTHER, "http://8.8.8.8/v1", "", "k")) }.message!!)
    }

    @Test fun threeShapes() = runBlocking {
        val s = ai(); val pc = MyAi(AiKind.PC, s.base, "qwen3:8b")
        assertEquals("임베딩 모델은 뺌", listOf("gemma3:27b", "qwen3:8b"), call.models(pc).map { it.first }); assertNull(s.asks.last().head["authorization"])
        s.say = "<think>음 {아니}</think>\n$TIP"; assertEquals(TIP, call.ask(pc, "규칙", "질문")); s.asks.last().let { a -> assertEquals("/v1/chat/completions", a.path); val o = JSONObject(a.body); assertEquals("qwen3:8b", o.getString("model")); assertEquals("system", o.getJSONArray("messages").getJSONObject(0).getString("role")); assertFalse("temperature" in a.body || "max_tokens" in a.body) }
        val gpt = MyAi(AiKind.GPT, s.base, "", "sk-1"); s.models = """{"data":[{"id":"gpt-5","created":1},{"id":"gpt-6","created":9},{"id":"gpt-6-audio","created":10},{"id":"text-embedding-3","created":11},{"id":"o4-mini","created":3},{"id":"dall-e-3","created":4}]}"""
        assertEquals(listOf("gpt-6", "o4-mini", "gpt-5"), call.models(gpt).map { it.first }); assertEquals("Bearer sk-1", s.asks.last().head["authorization"])
        s.models = """{"data":[{"id":"models/gemini-2.5-pro"},{"id":"models/gemini-3.5-flash"},{"id":"models/gemini-3.5-flash-image"},{"id":"models/gemini-embedding-001"},{"id":"models/gemma-3"}]}"""
        assertEquals(listOf("models/gemini-3.5-flash" to "gemini-3.5-flash", "models/gemini-2.5-pro" to "gemini-2.5-pro"), call.models(MyAi(AiKind.GEMINI, s.base, "", "g")))
        val cl = MyAi(AiKind.CLAUDE, s.base, "m1", "ck"); s.models = """{"data":[{"id":"m1","display_name":"이름 1"}]}"""; assertEquals(listOf("m1" to "이름 1"), call.models(cl))
        s.wrap = { JSONObject().put("stop_reason", "end_turn").put("content", JSONArray().put(JSONObject().put("type", "thinking").put("thinking", "")).put(JSONObject().put("type", "text").put("text", it))).toString() }; s.say = TIP
        assertEquals(TIP, call.ask(cl, "규칙", "질문")); s.asks.last().let { a -> assertEquals("/v1/messages", a.path); assertEquals("ck", a.head["x-api-key"]); assertEquals("2026-10-21", a.head["anthropic-version"]); assertNull(a.head["authorization"]); assertEquals("규칙", JSONObject(a.body).getString("system")); assertFalse("temperature" in a.body) }
        s.wrap = { """{"stop_reason":"refusal","content":[]}""" }; assertTrue("답하지 않았" in failure { call.ask(cl, "", "") }.message!!)
    }

    @Test fun failures() {
        val s = ai(); val g = MyAi(AiKind.GEMINI, s.base, "m", "비밀키"); val pc = MyAi(AiKind.PC, s.base, "m")
        fun said(code: Int, body: String, a: MyAi = g): String { s.code = code; s.say = body; return failure { call.ask(a, "", "") }.message!! }
        assertTrue("제미나이는 틀린 키에 400", "API 키가" in said(400, """{"error":{"code":400,"message":"Please pass a valid API key","status":"INVALID_ARGUMENT"}}"""))
        val auth = """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""; val c = MyAi(AiKind.CLAUDE, s.base, "m", "sk-ant-oat01-x")
        said(403, auth, c).let { assertTrue(it, "sk-ant-api로 시작" in it && it.endsWith("(403 authentication_error)")) }; assertTrue("맞지 않거나" in said(401, auth, c.copy(key = "sk-ant-api03-x")))
        said(400, """{"type":"error","error":{"type":"invalid_request_error","message":"Your credit balance is too low to access the Anthropic API."}}""", c).let { assertTrue(it, "요금" in it && "(400 invalid_request_error)" in it) }
        assertTrue("API 키가" in said(401, "{}")); assertTrue("요금" in said(429, """{"error":{"code":"insufficient_quota","message":"x"}}""")); assertTrue("조금 뒤" in said(429, "{}")); assertTrue("조금 뒤" in said(503, "x")); assertTrue("모델" in said(404, """{"error":{"message":"model not found"}}""", pc))
        s.extra = "Location: http://127.0.0.1:1/\r\n"; assertTrue("다른 곳" in said(302, "")); s.extra = ""
        s.code = 200; s.wrap = { "<html>" }; assertTrue("AI가 없는" in failure { call.ask(pc, "", "") }.message!!); s.wrap = { """{"choices":[{"message":{"content":null}}]}""" }; assertTrue("비워" in failure { call.ask(pc, "", "") }.message!!)
        s.models = """{"data":[]}"""; assertTrue("모델이 없어요" in failure { call.models(pc) }.message!!); s.close(); val f = failure { call.ask(pc, "", "") }; assertTrue(f.away); assertTrue("닿지 않아요" in f.message!!)
        assertFalse("키는 로그에 없음", "비밀키" in log.joinToString() || "비밀키" in g.toString())
    }

    @Test fun stopping() = runBlocking {
        val s = ai(); s.hold = 8000; val j = launch(Dispatchers.Default) { call.ask(MyAi(AiKind.PC, s.base, "m"), "", "") }; repeat(200) { if (s.asks.isEmpty()) delay(10) }; assertEquals(1, s.asks.size)
        val t = System.nanoTime(); j.cancelAndJoin(); assertTrue("바로 멈춤", System.nanoTime() - t < 1_000_000_000); repeat(300) { if (s.gone == 0) delay(10) }; assertEquals("연결도 끊음", 1, s.gone)
    }

    @Test fun keyFile() {
        val f = File(System.getProperty("java.io.tmpdir"), "my${System.nanoTime()}.json"); val flip = object : Locker { override fun seal(b: ByteArray) = b.reversedArray(); override fun open(b: ByteArray) = b.reversedArray() }
        val a = MyAi(AiKind.GPT, "https://x/v1", "m", "sk-secret"); MyAiFile(f, flip).run { assertNull(read()); write(a); assertEquals(a, read()) }; assertFalse("sk-secret" in f.readText())
        assertNull("못 열면 다시 연결", MyAiFile(f, object : Locker { override fun seal(b: ByteArray) = b; override fun open(b: ByteArray): ByteArray = throw java.security.InvalidKeyException() }).read()); MyAiFile(f, flip).write(null); assertFalse(f.exists())
    }

    @Test fun whatIsSent() {
        val old = rec.copy(id = "h0", date = rec.date - 86_400_000L); val bean = Bean("b1", "케냐 AA", price = 20000, photo = "비밀사진", notes = "비밀노트", process = "워시드", roast = rec.date - 9 * 86_400_000L)
        val l = brief(rec, base, bean, listOf(rec, old, old.with { put("beanId", "b2") }.copy(id = "z"), old.tried(true).copy(id = "d"))); val t = l.joinToString("\n")
        listOf("테스트 15g", "93℃", "C40 24클릭", "1:40", "신맛", "케냐 AA", "워시드", "로스팅 9일째", "46g").forEach { assertTrue("$it 가 있음\n$t", it in t) }
        assertFalse("메모·사진·가격은 없음", "비밀" in t || "20000" in t || "20,000" in t); assertEquals(1, l.count { it.startsWith("같은 원두 ") })
        assertTrue("안 고름" in brief(rec.taste("acid", null), base, null, emptyList()).joinToString()); assertTrue("단맛은?" in counselAsk(l, "단맛은?")); assertFalse("- pours" in counselRule(rec, null))
    }

    private fun of(t: String, r: Record = rec, b: Recipe? = r.base(emptyList())) = counselOf(t, r, b, "ChatGPT", 5L)
    private fun ch(vararg c: String) = """{"head":"요약","changes":[${c.joinToString(",")}]}"""
    @Test fun answers() {
        val c = of("```json\n$TIP\n```")!!; assertEquals(listOf("grind", "temp"), c.changes.map { it.what }); assertEquals("24클릭" to "23클릭", c.changes[0].let { it.from to it.to }); assertEquals("93℃" to "95℃", c.changes[1].let { it.from to it.to }); assertTrue("단맛" in c.answer)
        assertEquals("기록에 적었다 다시 읽어도 같음", c, rec.with(c).counsel); assertNull(rec.counsel); assertNull(rec.with(c).with(null).counsel)
        assertEquals(emptyList<Change>(), of(ch())!!.changes)
        listOf("그냥 글이에요", "{}", """{"head":"","changes":[]}""", ch("""{"what":"temp","to":200,"why":"a"}"""), ch("""{"what":"dose","to":90,"why":"a"}"""), ch("""{"what":"grind","to":"24클릭","why":"a"}"""), ch("""{"what":"pours","to":[{"at_s":0,"total_g":100},{"at_s":30,"total_g":60}],"why":"a"}"""),
            ch("""{"what":"pours","to":[{"at_s":0,"total_g":45},{"at_s":40,"total_g":2400}],"why":"a"}"""), ch("""{"what":"pours","to":[{"at_s":60,"total_g":45},{"at_s":40,"total_g":240}],"why":"a"}""")).forEach { assertNull(it, of(it)) }
        assertEquals("맞는 것만", listOf("temp"), of(ch("""{"what":"temp","to":"90도","why":"a"}""", """{"what":"cup","to":1,"why":"b"}"""))!!.changes.map { it.what })
        assertEquals("요약\n\n200: a", plain(ch("""{"what":"temp","to":200,"why":"a"}"""))); assertEquals("그냥 글", plain("**그냥 글**"))
    }

    @Test fun nextRecipe() {
        val book = Recipe("lib1", "테스트 15g", "바리스타", "", "V60", 15.0, "92℃", "예열", "", 150.0, 180.0, listOf(Pour("뜸", 45.0, 0.0, tip = "젓기"), Pour("2차", 240.0, 40.0)))
        val r = rec.with { put("rid", "lib1") }; val b = r.base(listOf(book))!!; val c = of(TIP, r, b)!!; val x = c.recipe(r, b, "c1", listOf("테스트 15g · AI 조언"))!!
        assertEquals("테스트 15g · AI 조언 2", x.name); assertTrue(x.own && x.mine); assertEquals("95℃", x.temp); assertTrue("C40 23클릭" in x.toJson().toString()); assertEquals("V60", x.dripper); assertEquals("젓기", x.pours[0].tip); assertEquals(listOf(45.0, 240.0), x.pours.map { it.target }); assertNull(x.problem())
        val p = of(ch("""{"what":"pours","to":[{"at_s":0,"total_g":45},{"at_s":35,"total_g":130},{"at_s":70,"total_g":240}],"why":"a"}"""), r, b)!!; assertEquals("0:00 45g · 0:35 130g · 1:10 240g", p.changes[0].to); assertEquals(listOf(0.0, 35.0, 70.0), p.recipe(r, b, "c2", emptyList())!!.pours.map { it.at })
        val d = of(ch("""{"what":"dose","to":16,"why":"a"}"""), r, b)!!.recipe(r, b, "c3", emptyList())!!; assertEquals(16.0, d.dose, 0.0); assertEquals("물은 그대로", 240.0, d.total, 0.0)
        assertNotNull("책에 없어도 기록의 단계로", of(TIP)!!.recipe(rec, base, "c4", emptyList()))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h915dp-port-xhdpi")
class AdviceAppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = androidx.lifecycle.ViewModelProvider(rule.activity)[T::class.java]
    private val vm get() = of<AdviceViewModel>(); private val app get() = vm.getApplication<QuietApp>()
    private fun pass(s: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((s * 20).toInt()) { rule.mainClock.advanceTimeBy(50); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS) }; Thread.sleep(40); ShadowLooper.idleMainLooper(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(50) }
    private fun until(ok: () -> Boolean) { repeat(300) { if (ok()) { pass(.6); return }; pass(.1) }; fail("기다려도 안 됨") }
    private fun tap(s: String) = tap(hasText(s, substring = true))
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(1.0) }
    private fun type(label: String, s: String) { rule.onAllNodes(hasContentDescription(label) and hasSetTextAction()).onLast().performTextReplacement(s); pass(.3) }
    private fun shot(n: String) { rule.onRoot().captureRoboImage("build/shots/adv_$n.png") }
    private fun has(s: String) = rule.onAllNodesWithText(s, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun seen(s: String) = assertTrue(s, has(s))
    private fun back() { rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; pass(1.0) }

    @Test fun wholeWay() = FakeAi().use { s ->
        rule.mainClock.autoAdvance = false; pass(.5); val rc = of<RecipeViewModel>(); until { rc.ready && app.shelf.ready.value }
        runBlocking { app.records.load(); app.records.list.value.forEach { app.records.remove(it.id) }; app.records.add(recordFrom(JSONObject("""{"id":"q1","via":"scm","date":1799900000000,"name":"테스트 15g","t":100,"w":240,"dose":15,"endKind":"cup","beanName":"비밀원두","tempC":93,"grinder":"C40","setting":"24클릭","steps":[{"name":"뜸","target":45,"at":0,"endW":46},{"name":"2차","target":240,"at":40,"endW":240}]}"""))) }
        fun rec() = app.records.list.value.first { it.id == "q1" }
        app.ai = s.base; pass(1.0); shot("a")
        tap("기록"); tap("테스트 15g"); seen("내 AI를 연결해 물어봐요"); rule.onAllNodes(hasText("AI 조언 받기") and hasClickAction()).onLast().let { rule.mainClock.autoAdvance = true; it.performScrollTo(); rule.mainClock.autoAdvance = false }; pass(.5); shot("0"); tap("AI 조언 받기"); shot("1"); seen("더블블룸 서버는 거치지 않아요")
        // 내 PC: 주소와 포트를 직접 적음
        tap("Ollama · LM Studio"); shot("2"); seen("Expose Ollama to the network"); tap("주소 직접 넣기"); type("PC의 와이파이 주소", "127.0.0.1:${s.port}"); tap("연결 확인"); until { vm.models.isNotEmpty() }; tap("qwen3:8b"); shot("3"); tap("이 AI로 정하기"); seen("맛을 아직 안 골랐어요"); tap("보내는 것"); seen("사진, 닉네임, 메모는"); shot("4")
        assertTrue("고르기만 해서는 기록이 안 나감", s.asks.none { "비밀원두" in it.body })
        s.hold = 9000; tap("조언 받기"); until { vm.waiting && s.asks.any { "비밀원두" in it.body } }; shot("5"); tap("그만두기"); assertTrue(vm.asking); until { s.gone > 0 }; s.hold = 0
        tap("조언 받기"); until { vm.page == AdvicePage.Show }; seen("조금 곱게 갈고"); seen("23클릭"); shot("6"); assertNotNull(rec().counsel)
        val sent = JSONObject(s.asks.last().body).getJSONArray("messages").getJSONObject(1).getString("content"); brief(rec(), rec().base(rc.book.all), null, app.records.list.value).forEach { assertTrue("보여 준 글 그대로 보냄: $it", it in sent) }
        tap("다음 레시피로 저장"); until { rc.book.own.any { it.name == "테스트 15g · AI 조언" } }; until { rec().counsel!!.saved != null }; seen("저장했어요"); back(); assertNull(vm.page); seen("AI 조언 보기"); tap("AI 조언 보기"); seen("23클릭")
        // 이상한 답 알리기: 채워 두기만 하고 보내지는 않음
        tap("이상한 답 알리기"); val fb = of<FeedbackViewModel>(); assertTrue(fb.text.startsWith("AI 조언이 이상해요.") && "23클릭" in fb.text); shot("7"); fb.close(); pass(1.0)
        // 레시피로 못 바꾸는 답
        s.say = "물을 조금 천천히 부어 보세요."; tap("다시 묻기"); tap("조언 받기"); until { vm.raw != null }; seen("글만 보여 드려요"); assertFalse(has("다음 레시피로 저장")); shot("8"); assertNotNull("앞의 조언은 남음", rec().counsel)
        // PC가 꺼짐 → 다시 켜짐
        s.close(); tap("다시 묻기"); tap("조언 받기"); until { vm.fail != null }; seen("같은 와이파이인지"); shot("9"); tap("연결 설정"); seen("PC에서 한 번만"); assertTrue(":${s.port}" in vm.addr); back(); back(); assertTrue(vm.asking); vm.shut(); pass(1.0)
        // API 키로 바꿈
        FakeAi().use { g -> app.ai = g.base; g.models = """{"data":[{"id":"gpt-6","created":3}]}"""; vm.begin(); pass(1.0); assertNull("창에서 바꾸기", vm.page); tap("다른 AI로 바꾸기"); seen("지금 쓰는 AI"); shot("10"); tap("ChatGPT API"); type("API 키", " sk-test-비밀 "); tap("연결 확인"); seen("API 키를 다시 확인해 주세요"); type("API 키", " sk-test-\u200bsecret\n"); tap("연결 확인"); until { vm.models.isNotEmpty() }; shot("11"); assertTrue("키는 가려서", rule.onAllNodes(hasContentDescription("API 키") and hasSetTextAction()).onLast().fetchSemanticsNode().config.let { androidx.compose.ui.semantics.SemanticsProperties.Password in it && "sk-" !in it[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text }); tap("이 AI로 정하기"); tap("조언 받기"); until { vm.page == AdvicePage.Show && rec().counsel!!.who == "ChatGPT" }; assertEquals("Bearer sk-test-secret", g.asks.last().head["authorization"]) }
        val f = File(app.noBackupFilesDir, "myai.json"); until { f.exists() && "GPT" in f.readText() }; assertFalse("파일에 키가 그대로 없음", "sk-test-secret" in f.readText()); assertEquals("sk-test-secret", app.myAi.read()!!.key)
        assertFalse("내 백업에 키가 없음", "sk-test" in rec().more || app.filesDir.walk().filter { it.isFile }.any { "sk-test" in it.readText() }); app.trail.text().let { t -> assertFalse("로그에 키·원두·답이 없음", "sk-test" in t || "비밀원두" in t || "23클릭" in t) }
        tap("다시 묻기"); tap("다른 AI로 바꾸기"); tap("연결 지우기"); until { !f.exists() }; assertNull(vm.ai)
    }

    /** 설정에서 AI 정하기: 와이파이에서 내 PC를 찾음 */
    @Test fun fromSettings() = FakeAi().use { s ->
        rule.mainClock.autoAdvance = false; pass(.5); until { of<RecipeViewModel>().ready && app.shelf.ready.value }; val ln = of<LinkViewModel>()
        tap(hasContentDescription("설정")); seen("조언 받기, PC의 AI와 함께 보기"); tap("AI 연결"); tap("AI 정하기"); shot("s1"); tap("Ollama · LM Studio"); app.home = null; tap("내 PC 찾기"); seen("와이파이에 연결한 뒤")
        app.home = java.net.InetAddress.getByName("127.0.0.2"); tap("다시 찾기"); until { !vm.busy }; seen("Ollama를 찾지 못했어요"); shot("s2"); tap("LM Studio"); seen("Serve on Local Network"); assertFalse(has("찾지 못했어요")); shot("s3")
        app.pcPorts = 9 to s.port; tap("내 PC 찾기"); until { vm.models.isNotEmpty() }; assertTrue("찾을 때는 기록을 안 보냄", s.asks.all { it.body.isEmpty() && it.path in listOf("", "/v1/models") }); tap("qwen3:8b"); tap("이 AI로 정하기")
        assertNull(vm.page); assertFalse("묻는 창은 안 뜸", vm.asking); assertEquals(LinkPage.Hub, ln.page); seen("내 PC의 AI"); seen("qwen3:8b"); shot("s4"); tap("바꾸기"); seen("지금 쓰는 AI"); back(); assertNull(vm.page); assertEquals(LinkPage.Hub, ln.page); back(); assertNull(ln.page)
        // 두 대면 고르게 하고, 키를 달라면 칸을 보여 줌. 저장한 키는 다른 PC로 안 감
        java.net.ServerSocket(s.port, 5, java.net.InetAddress.getByName("127.0.0.3")).use { app.pcPorts = s.port to s.port; vm.choose(); pass(1.0); tap("Ollama · LM Studio"); tap("내 PC 찾기"); until { vm.found.size == 2 }; seen("내 PC를 골라 주세요"); shot("s5"); s.code = 200; tap("127.0.0.1"); until { vm.models.isNotEmpty() } }
        vm.key("sk-old"); vm.take("127.0.0.1:${s.port + 0}"); pass(.3); until { !vm.busy }; assertEquals("같은 PC면 그대로", "sk-old", vm.key); vm.take("127.0.0.4:${s.port}"); assertEquals("", vm.key); vm.close(); vm.forget(); pass(1.0)
    }

    /** PC의 AI만 연결돼 있으면 거기에 물을 말을 알려 주고, 온 제안을 그 자리에서 보여 줌 */
    @Test fun onlyPc() {
        rule.mainClock.autoAdvance = false; pass(.5); until { of<RecipeViewModel>().ready && app.shelf.ready.value }; val ln = of<LinkViewModel>()
        runBlocking { app.records.load(); app.records.add(recordFrom(JSONObject("""{"id":"q2","via":"scm","date":1799900000000,"name":"테스트 15g","t":100,"w":240,"dose":15,"endKind":"cup"}"""))) }
        app.link.home(InetAddress.getLoopbackAddress()); app.link.turn(true); until { ln.state.addr != null }; val pc = AiPc(app); app.link.watching = true; pc.pair { app.link.answer(true) }; pc.hello(); app.link.watching = false; until { ln.state.pals.isNotEmpty() }
        fun rec() = app.records.list.value.first { it.id == "q2" }
        vm.open(rec()); pass(1.0); assertEquals(AdvicePage.Ways, vm.page); val who = ln.pals; seen("${who}에 물어보기"); seen("테스트 15g"); seen("다음 레시피를 제안해 줘"); shot("w1"); tap("문장 복사"); seen("복사했어요")
        assertTrue("'테스트 15g'" in app.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text)
        pc.tool("propose_recipe", AI_RECIPE); until { ln.state.offers.size == 1 }; seen("AI가 보낸 제안 1개"); shot("w2"); tap("AI가 보낸 제안 1개"); assertNull(vm.page); assertEquals(LinkPage.Box, ln.page); back(); assertNull(ln.page)
        vm.open(rec()); pass(1.0); app.link.turn(false); until { !ln.state.on }; seen("PC와의 연결이 꺼져 있어요"); shot("w3"); tap("연결 켜기"); until { ln.state.on }; tap("AI 정하기"); seen("여기서 고를 수 없어요"); shot("w4"); back(); assertEquals(AdvicePage.Ways, vm.page); back(); assertNull(vm.page)
        assertTrue(askLine(rec(), false).endsWith("알려 줘.")); app.link.turn(false)
    }
}
