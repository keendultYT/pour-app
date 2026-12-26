package com.keendult.pour.test

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import com.keendult.pour.test.watch.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** 워치 흉내: 진짜 워치 앱과 같은 약속으로 답함 */
class FakeWatch : Air {
    override var ready = true; var near = false; var id = "w1"; var name = "Galaxy Watch4 (TEST)"; var answers = true
    val got = ArrayList<JSONObject>(); val states = ArrayList<ByteArray>(); var words = listOf(""); var records = ArrayList<Record>(); var bookKey = ""; var joins = 0; var scans = 0
    private var found: ((Seen) -> Unit)? = null; private var heard: ((ByteArray) -> Unit)? = null; private var down: (() -> Unit)? = null; private var box = Wire.Join(Wire.DOWN)
    override fun scan(fast: Boolean, found: (Seen) -> Unit): Boolean { scans++; this.found = found; if (near) found(Seen("A$id", name, -50)); return true }
    override fun hush() { found = null }
    fun appear() { near = true; found?.invoke(Seen("A$id", name, -50)) }
    override fun join(address: String, up: (Int) -> Unit, heard: (ByteArray) -> Unit, down: () -> Unit) { joins++; this.heard = heard; this.down = down; box = Wire.Join(Wire.DOWN); up(60) }
    override fun leave() { heard = null; down = null }
    fun off() { near = false; val d = down; heard = null; down = null; d?.invoke() }
    fun say(o: JSONObject) { Wire.frames(o, 60, Wire.UP).forEach { heard?.invoke(it) } }
    override fun write(b: ByteArray, sure: Boolean, done: (Boolean) -> Unit) {
        assertTrue("조각이 너무 큼", b[0].toInt() != Wire.DOWN || b.size <= 60)
        when (b[0].toInt()) { 1 -> states += b; 4 -> words = String(b, 1, b.size - 1).split('\u001f'); else -> box.add(b)?.let(::take) }
        android.os.Handler(android.os.Looper.getMainLooper()).post { done(true) }
    }
    private fun take(o: JSONObject) {
        got += o; if (!answers) return
        when (o.optString("t")) {
            "hello" -> say(JSONObject().put("t", "hello").put("id", id).put("name", name).put("ver", "2.1.0").put("book", bookKey).put("n", 0))
            "book" -> { bookKey = o.getString("key"); say(JSONObject().put("t", "book").put("n", o.getJSONArray("l").length())) }
            "records" -> { records.forEach { say(JSONObject().put("t", "rec").put("r", it.toJson())) }; say(JSONObject().put("t", "end")) }
            "got" -> { val a = o.getJSONArray("ids"); val l = (0 until a.length()).map { a.getString(it) }; records.removeAll { it.id in l } }
        }
    }
    fun kinds() = got.map { it.optString("t") }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h915dp-port-xhdpi")
class WatchTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = androidx.lifecycle.ViewModelProvider(rule.activity)[T::class.java]
    private val app get() = of<LinkViewModel>().getApplication<QuietApp>(); private val w get() = app.wrist; private val s get() = app.watch.state.value
    private fun pass(s: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((s * 20).toInt()) { rule.mainClock.advanceTimeBy(50); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS) }; Thread.sleep(20); ShadowLooper.idleMainLooper(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(50) }
    private fun until(what: String, ok: () -> Boolean) { repeat(900) { if (ok()) return; pass(.2) }; fail("$what · $s · ${w.kinds()} · ${w.words}") }
    private fun tap(t: String) { rule.onAllNodes(hasText(t, substring = true) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(.8) }
    private fun seen(t: String) = assertTrue(t, rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty())
    private fun shot(n: String) { rule.onRoot().captureRoboImage("build/shots/watch_$n.png") }
    private fun start() { rule.mainClock.autoAdvance = false; val rc = of<RecipeViewModel>(); until("준비") { rc.ready && app.shelf.ready.value }; runBlocking { app.records.load() } }
    private fun settings() { rule.onNode(hasContentDescription("설정") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); pass(1.0) }
    private fun rec(id: String) = recordFrom(JSONObject().put("id", id).put("date", 1_800_000_000_000L + id.hashCode()).put("name", "저울 추출").put("t", 150).put("w", 225).put("src", "scale").put("noScore", true).put("steps", JSONArray()).put("on", "watch").put("samples", JSONArray((0..300).map { JSONArray(listOf(it / 2.0, it * .75)) })))

    @Test fun wholeWay() {
        start(); assertEquals("연결한 워치가 없으면 찾지 않음", 0, w.scans)
        val rc = of<RecipeViewModel>(); rc.save(rc.book.lib[0].copy(id = "c77", name = "내가 만든 것")); until("내 레시피") { app.recipes.any { it.id == "c77" } }
        w.records += listOf(rec("h1"), rec("h2")); settings(); seen("손목에서 보고 진동으로 멈춰요"); tap("워치 연결"); shot("1")
        tap("워치 찾기"); seen("워치를 찾는 중이에요"); pass(31.0); seen("워치를 찾지 못했어요"); shot("2")
        w.near = true; tap("워치 찾기"); shot("3"); tap("Galaxy Watch4"); until("연결") { s.on == On.ON && s.recipes == 1 && s.got == 2 }; pass(.5); shot("4")
        seen("연결됨"); seen("1개를 워치에 담았어요"); seen("2개를 가져왔어요"); assertEquals(setOf("h1", "h2"), app.records.list.value.map { it.id }.toSet()); assertEquals(301, app.records.list.value[0].samples.size)
        assertTrue("받았다고 알려 줌", w.records.isEmpty())
        val got = com.keendult.pour.test.scale.keptRecipe(w.got.first { it.optString("t") == "book" }.getJSONArray("l").getJSONObject(0))!!; assertEquals("내가 만든 것", got.name); assertEquals(rc.book.lib[0].pours.map { it.target }, got.pours.map { it.target })
        tap("진동 시험해 보기"); assertEquals("test", w.kinds().last()); rule.onAllNodes(hasText("진동") and isToggleable()).onFirst().performSemanticsAction(SemanticsActions.OnClick); pass(.5); assertFalse(w.got.last().getBoolean("buzz"))
        // 레시피를 고치면 저절로 다시 담김. 그대로면 다시 안 보냄
        val n = w.kinds().count { it == "book" }; pass(4.0); assertEquals(n, w.kinds().count { it == "book" }); rc.save(rc.book.lib[1].copy(id = "c78", name = "하나 더")); until("둘") { s.recipes == 2 }
        // 끊겼다가 워치를 다시 열면 저절로. 지운 기록은 다시 안 생김
        w.off(); pass(.5); assertEquals(On.OFF, s.on); seen("연결 안 됨"); runBlocking { app.records.remove("h1") }; w.appear(); pass(1.5); until("다시") { s.on == On.ON }; pass(1.0); assertEquals(listOf("h2"), app.records.list.value.map { it.id }); assertEquals("같은 레시피는 다시 안 보냄", n + 1, w.kinds().count { it == "book" })
        // 옆 사람 워치에는 안 붙고, 거기 기록도 안 가져옴
        w.off(); w.id = "other"; w.records += rec("h9"); val j = w.joins; w.appear(); pass(3.0); assertEquals(j + 1, w.joins); assertEquals(On.OFF, s.on); assertFalse(app.records.list.value.any { it.id == "h9" }); pass(5.0); assertEquals("자꾸 다시 붙지 않음", j + 1, w.joins)
        tap("이 워치 연결 지우기"); tap("한 번 더 누르면"); assertEquals("", s.name); seen("워치 찾기"); shot("5")
        // 답을 모르는 예전 워치 앱
        w.answers = false; w.near = true; tap("워치 찾기"); tap("Galaxy Watch4"); pass(16.0); assertEquals(On.OFF, s.on); seen("최신인지 확인"); shot("6")
        assertFalse("로그에 레시피 이름이 없음", "내가 만든" in app.trail.text())
    }

    private fun link() { app.watch.look(); w.near = true; app.watch.pick(Seen("Aw1", w.name)); until("연결") { s.on == On.ON } }

    @Test fun bookBrew() {
        start(); link(); val br = of<BrewViewModel>(); val rc = of<RecipeViewModel>(); val r = rc.book.all.first { it.name == "랜스 더블블룸 · 15g" }
        app.scale.startDemo(); br.start(r); pass(1.0); assertEquals("원두 계량", w.words[0]); assertEquals("다음", w.words[4]); val step = br.prepUi!!.step
        w.say(JSONObject().put("t", "tap")); pass(.3); assertTrue("워치에서 다음", br.prepUi!!.step > step)
        app.watch.tap(false); pass(1.2); assertEquals("끄면 단추가 없음", "", w.words[4]); app.watch.tap(true)
        until("붓기") { br.active }; val codes = LinkedHashSet<Int>(); val before = w.states.size; val t0 = br.ui!!.seconds; val wide = w.states.size
        until("끝") { w.states.lastOrNull()?.let { codes += it[1].toInt() and 0x7F }; br.result != null }; pass(.5)
        assertTrue("$codes", codes.containsAll(listOf(Tell.POUR, Tell.WAIT, Tell.COUNT, Tell.DRAW))); assertEquals(Tell.DONE, w.states.last()[1].toInt()); assertTrue("1초에 다섯 번 넘게 보내지 않음", w.states.size - before < 6 * 240); assertTrue(wide > 0 && t0 >= 0)
        br.close(); app.scale.disconnect(); pass(1.5); assertEquals("끝나면 워치도 쉬는 화면으로", "idle", w.kinds().last())
    }

    @Test fun scaleTab() {
        start(); link(); val vm = of<ScaleViewModel>(); app.scale.startDemo(); pass(1.5); assertEquals(listOf("저울만 쓰기", "시작"), listOf(w.words[0], w.words[4]))
        w.say(JSONObject().put("t", "tap")); pass(.5); assertTrue("워치에서 시작", vm.ui.running); until("저울 추출") { w.words[0] == "저울 추출" }; assertEquals("재는 중에는 단추가 없음", "", w.words[4]); w.say(JSONObject().put("t", "tap")); pass(.3); assertTrue(vm.ui.running)
        // 붓는 중에 끊겨도 추출은 이어지고 다시 붙음
        w.off(); pass(.5); assertTrue(vm.ui.running); assertEquals(On.OFF, s.on); w.appear(); pass(1.5); w.appear(); until("다시") { s.on == On.ON }; assertTrue(vm.ui.running); pass(1.0); assertEquals("저울 추출", w.words[0])
        app.watch.visible(false); pass(61.0); if (vm.ui.running) assertEquals("내리는 중에는 화면을 꺼도 붙어 있음", On.ON, s.on)
    }
}
