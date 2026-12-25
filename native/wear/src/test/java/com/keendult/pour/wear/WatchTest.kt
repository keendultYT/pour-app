package com.keendult.pour.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.kept
import com.keendult.pour.test.watch.Tell
import com.keendult.pour.test.watch.Wire
import com.keendult.pour.test.watch.tell
import com.keendult.pour.wear.ui.Screen
import com.keendult.pour.wear.ui.WatchApp
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** 워치 앱을 처음부터 끝까지: 시계 크기 셋(40mm 192dp · 44mm 225dp · 47mm 240dp) */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = WearApp::class)
class WatchTest(private val dp: Int) {
    companion object { @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}") fun sizes() = listOf(192, 225, 240) }
    @get:Rule val rule = createComposeRule()
    private lateinit var vm: WatchModel
    private val app get() = ApplicationProvider.getApplicationContext<WearApp>()
    @Before fun size() { RuntimeEnvironment.setQualifiers("w${dp}dp-h${dp}dp-small-notlong-round-watch-xhdpi-keyshidden-nonav"); vm = WatchModel(app) }

    private fun run(ms: Long) { ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS); Thread.sleep(30); ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame() }
    private fun shot(n: String) { rule.mainClock.advanceTimeBy(200); rule.onRoot().captureRoboImage("build/shots/${dp}_$n.png") }
    private fun tap(t: String) { rule.onNodeWithText(t).performClick(); run(100) }
    private fun until(what: String, max: Int = 400, f: () -> Boolean) { repeat(max) { if (f()) return; run(500) }; fail("$what: ${vm.at} ${vm.brewUi}") }
    private fun show() { rule.mainClock.autoAdvance = false; rule.setContent { WatchApp(vm) { _, f -> f() } }; run(300); rule.mainClock.advanceTimeBy(1600); run(50) }

    @Test fun home_and_find() {
        show(); shot("home"); tap("저울에 연결"); shot("find"); tap("직접 고르기"); shot("pick"); assertEquals(At.Find(true), vm.at)
        tap("체험 저울"); assertEquals("붙으면 저절로 넘어감", At.Modes, vm.at); shot("modes")
        assertTrue(vm.back()); assertEquals(At.Home, vm.at); assertFalse("첫 화면으로 가면 저울을 놓아 줌", vm.scale.isConnected)
        assertFalse(vm.back()); run(100); tap("기록"); shot("empty")
    }

    @Test fun free() {
        show(); vm.scale.startDemo(); vm.open(At.Modes); vm.open(At.Free); run(500); shot("free_ready"); assertFalse(vm.free.running)
        until("저절로 시작") { vm.free.running }; until("붓기") { vm.free.weight > 100 }; shot("free_run")
        assertTrue(vm.busy); vm.back(); assertEquals("재는 중에는 밀어도 그대로", At.Free, vm.at)
        until("드리퍼를 들면 끝") { vm.at is At.Result }; run(200); shot("free_result")
        assertEquals(1, vm.records.list.value.size); assertEquals(Cue.DONE, app.buzz.log.last())
        vm.back(); run(200); assertEquals(At.Free, vm.at); assertEquals(0.0, vm.free.time, .01)
    }

    @Test fun recipe() {
        show(); vm.scale.startDemo(); vm.open(At.Modes); vm.open(At.Groups); run(200); shot("groups")
        val g = vm.book.grouped(vm.book.shown).first { it.size > 3 }; vm.open(At.Group(g[0].group)); run(200); shot("group")
        val r = vm.book.lib.first { x -> "더블" in x.name && x.pours.all { it.at != null } }; vm.open(At.Info(r.id)); run(200); shot("info")
        tap("내리기"); run(300); shot("prep"); until("가루") { vm.brewUi!!.dosed && vm.brewUi!!.look.big.toDouble() >= r.dose - .1 }; shot("dosed")
        tap("다 담았어요"); run(300); assertEquals(Phase.READY, vm.brewUi!!.phase); shot("ready")
        val seen = HashMap<String, Look>()
        until("완성", 4000) {
            val u = vm.brewUi; if (u != null) { val k = if (u.look.kind == Kind.PLAIN) u.phase.name else u.look.kind.name; if (k !in seen && !(k == "POUR" && u.look.big.toInt() < 20)) { seen[k] = u.look; shot("brew_$k") } }
            ShadowLooper.idleMainLooper(120, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeByFrame()
            if (vm.brewUi?.phase == Phase.WAIT && !tried) { tried = true; vm.back(); run(50); assertTrue(vm.buttons); shot("buttons"); tap("일시정지"); shot("paused"); vm.pause() }
            vm.at is At.Result
        }
        assertTrue("$seen", seen.keys.containsAll(listOf("POUR", "STOP", "WAIT", "COUNT", "DRAW")))
        run(300); shot("result")
        val c = app.buzz.log; assertEquals("$c", r.pours.size, c.count { it == Cue.GO }); assertEquals("$c", r.pours.size, c.count { it == Cue.STOP }); assertEquals("$c", 3 * (r.pours.size - 1), c.count { it == Cue.COUNT })
        assertEquals(1, c.count { it == Cue.DONE })
        val x = vm.records.list.value.single(); assertEquals(r.name, x.name); assertEquals(r.pours.size, x.steps.size); assertTrue(x.demo)
        vm.back(); assertEquals("결과를 닫으면 레시피로", At.Info(r.id), vm.at); vm.back(); vm.back(); run(100); assertEquals(r.id, vm.recent[0]); shot("groups_recent")
        while (vm.back()) Unit; run(200); tap("기록 1"); run(200); shot("history")
        vm.open(At.Result(x.id)); run(100); vm.delete(x.id); run(300); assertTrue(vm.records.list.value.isEmpty()); assertEquals(At.History, vm.at)
    }
    private var tried = false

    private fun pack(ph: Int, i: Int, n: Int, w: Double, goal: Int, t: Double, ring: Double, over: Boolean = false, hap: Int = 0): ByteArray {
        val x = Math.round(w * 10).toInt() and 0xFFFFFF; val m = Math.round(t * 10).toInt()
        return listOf(1, ph or if (over) 0x80 else 0, i, n, x and 255, x shr 8 and 255, x shr 16, goal and 255, goal shr 8, m and 255, m shr 8, (ring * 255).toInt(), 60, hap, 0, 0).map { it.toByte() }.toByteArray()
    }
    private fun words(vararg s: String) = byteArrayOf(4) + s.joinToString("\u001f").toByteArray()

    /** 웹이 보내는 것과 같은 바이트 */
    @Test fun phone() {
        show(); vm.open(At.Phone); val p = vm.phone; rule.waitForIdle(); p.linked(false); run(100); shot("phone_error")
        p.linked(true); run(100); shot("phone_on")
        p.hear(words("1/3 푸어", "물이 닿으면 시작해요", "목표 45g", "go")); p.hear(pack(1, 0, 3, 0.0, 45, 0.0, 0.0)); run(50); shot("phone_ready")
        p.hear(pack(2, 0, 3, 28.0, 45, 4.6, .6)); run(50); shot("phone_pour"); assertEquals("17g 더", vm.phoneLook!!.line)
        p.hear(pack(2, 0, 3, 43.4, 45, 7.0, .96)); assertEquals("멈춰요", vm.phoneLook!!.big)
        p.hear(words("1/3 푸어 · 대기", "기다려요", "다음 15초", "amber")); p.hear(pack(3, 0, 3, 45.0, 45, 15.0, .5)); run(50); shot("phone_wait"); assertEquals("15", vm.phoneLook!!.big)
        for (s in listOf(3, 2, 1)) { p.hear(words("1/3 푸어 · 대기", "준비해요", "다음 ${s}초", "amber")); p.hear(pack(6, 0, 3, 45.0, 45, 30.0 - s, .1)) }; run(50); shot("phone_count")
        p.hear(words("2/3 푸어", "90g까지 부어요", "45g 더", "go")); p.hear(pack(2, 1, 3, 45.0, 90, 30.0, 0.0))
        p.hear(words("2/3 푸어", "넘었어요 · 멈춰요", "+8g", "warn")); p.hear(pack(2, 1, 3, 98.0, 90, 36.0, 1.0, true)); run(50); shot("phone_over")
        p.linked(false); run(100); shot("phone_lost"); assertTrue(p.state.value.lost); p.linked(true)
        p.hear(words("드로다운", "다 빠지면 드리퍼를 들어요", "2:00~2:30", "")); p.hear(pack(4, 2, 3, 225.0, 225, 100.0, .4)); run(50); shot("phone_draw")
        p.hear(pack(5, 2, 3, 225.0, 225, 135.0, 1.0)); p.hear(pack(5, 2, 3, 225.0, 225, 135.0, 1.0)); run(50); shot("phone_done")
        val c = app.buzz.log.filter { it != Cue.TICK && it != Cue.LOST }
        assertEquals(listOf(Cue.GO, Cue.STOP, Cue.COUNT, Cue.COUNT, Cue.COUNT, Cue.GO, Cue.OVER, Cue.DONE), c)
        vm.back(); assertFalse(p.state.value.on)
    }

    /** 폰 앱이 진짜로 보내는 것: 폰에서 내리는 추출이 워치에서 직접 내릴 때와 같은 진동으로 */
    @Test fun phone_app() {
        show(); vm.open(At.Phone); val p = vm.phone; p.linked(true); val out = ArrayList<org.json.JSONObject>(); val j = Wire.Join(Wire.UP); p.wire = { b -> assertTrue(b.size <= 20); j.add(b)?.let { out += it } }
        fun send(o: org.json.JSONObject) { Wire.frames(o, 20, Wire.DOWN).forEach { p.hear(it) }; run(100) }
        fun t(k: String) = org.json.JSONObject().put("t", k)
        send(t("hello")); val h = out.single(); assertEquals("2.1.2", h.getString("ver")); assertTrue(h.getString("id").length > 20); assertEquals("", h.getString("book"))
        // 내 레시피 담기
        val lib = vm.book.lib; val l = listOf(lib[0].copy(id = "c1", name = "내가 만든 것 하나"), lib[3].copy(id = "c2", name = "내가 만든 것 둘"))
        send(t("book").put("key", "k1").put("l", org.json.JSONArray(l.map { it.kept() }))); assertEquals(2, out.last().getInt("n")); assertEquals("내가 만든 것 하나", vm.recipe("c1")!!.name); send(t("hello")); assertEquals("k1", out.last().getString("book"))
        assertEquals("껐다 켜도 남음", listOf("c1", "c2"), WearApp().also { x -> android.content.ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", android.content.Context::class.java).apply { isAccessible = true }.invoke(x, app.baseContext) }.own.map { it.id })
        // 기록 넘기기: 받았다고 하기 전까지는 다시 보냄. 체험은 안 보냄
        val r = com.keendult.pour.test.data.recordFrom(org.json.JSONObject().put("id", "h5").put("date", 5L).put("name", "저울 추출").put("t", 100).put("w", 200).put("samples", org.json.JSONArray((0..400).map { org.json.JSONArray(listOf(it / 4.0, it / 2.0)) })))
        kotlinx.coroutines.runBlocking { vm.records.load(); vm.records.add(r); vm.records.add(r.copy(id = "h6").tried(true)) }
        fun recs(): List<String> { out.clear(); send(t("records")); run(200); assertEquals("end", out.last().getString("t")); return out.dropLast(1).map { it.getJSONObject("r").getString("id") } }
        assertEquals(listOf("h5"), recs()); assertEquals(401, out[0].getJSONObject("r").getJSONArray("samples").length()); assertEquals(listOf("h5"), recs()); send(t("got").put("ids", org.json.JSONArray(listOf("h5")))); assertTrue(recs().isEmpty())
        // 준비 단추
        val b = Brew(lib.first { x -> "더블" in x.name && x.pours.all { it.at != null } }); var now = 0.0; b.tick(now, 0.0, true)
        fun tell(q: Tell) { p.hear(Wire.words(q)); p.hear(Wire.state(q, 0)) }
        tell(b.tell(true)); run(80); shot("app_prep"); out.clear(); tap("준비 끝"); assertEquals("tap", out.single().getString("t"))
        b.prepared(0.0, true); app.buzz.log.clear(); val n = b.recipe.pours.size; var from = -1.0; val shots = HashSet<Int>()
        while (b.phase != Phase.DONE && now < 400) { now += .1; if (from < 0 && now > 2) from = now; val w = if (from < 0) 0.0 else Brew.demo(b.recipe, now - from); b.tick(now, w, true); if (Math.round(now * 10) % 2 == 0L) { val q = b.tell(true); tell(q); if (q.code != Tell.POUR && shots.add(q.code) || q.code == Tell.POUR && q.weight > 25 && shots.add(2)) { run(30); shot("app_${q.code}") } } }
        assertEquals(Phase.DONE, b.phase); tell(b.tell(true)); val c = app.buzz.log
        assertEquals("$c", n, c.count { it == Cue.GO }); assertEquals("$c", n, c.count { it == Cue.STOP }); assertEquals("$c", 3 * (n - 1), c.count { it == Cue.COUNT }); assertEquals("$c", 1, c.count { it == Cue.DONE }); assertEquals("$c", 0, c.count { it == Cue.OVER })
        send(t("idle")); assertNull(vm.phoneLook); shot("app_idle"); send(t("test")); assertEquals(Cue.STOP, c.last())
        send(t("set").put("buzz", false)); c.clear(); p.hear(pack(2, 0, 3, 5.0, 45, 1.0, .1)); p.hear(pack(2, 0, 3, 44.5, 45, 5.0, 1.0)); assertTrue("끄면 안 울림 $c", c.isEmpty())
        vm.back(); vm.scale.startDemo(); vm.open(At.Modes); vm.open(At.Groups); run(300); shot("app_groups"); tap("내 레시피"); shot("app_mine"); tap("내가 만든 것 둘"); assertEquals(At.Info("c2"), vm.at)
    }

    @Test fun words_fit() { assertEquals(listOf(0L, 90L, 60L, 90L, 60L, 90L), Cue.OVER.times().toList()); Cue.entries.forEach { assertEquals(it.times().size, it.amps().size) } }
}
