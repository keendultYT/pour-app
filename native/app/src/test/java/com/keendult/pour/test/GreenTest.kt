package com.keendult.pour.test

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import com.keendult.pour.test.roasting.RoastingLabActivity
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** 지어낸 생두 넷, 계획과 기록. 실제로 볶은 값이 아님 */
internal object GreenSample {
    private const val DAY = 86_400_000L
    fun now() = System.currentTimeMillis()
    private fun sum(all: Int, fc: Int, rise: Double) = JSONObject().put("n", "울트라라이트").put("all", all).put("fc", fc).put("c", fc).put("y", 180).put("rise", rise)
    fun beans() = JSONArray()
        .put(JSONObject().put("id", 1L).put("name", "에티오피아 구지 우라가 G1").put("process", "내추럴").put("variety", "헤이룸").put("alt", "2,100m").put("region", "에티오피아 구지").put("notes", "자스민, 복숭아").put("stock", 600).put("price", 24000).put("roasts", JSONArray()).put("모르는칸", "그대로"))
        .put(JSONObject().put("id", 2L).put("name", "콜롬비아 우일라 핑크 버번").put("process", "워시드").put("region", "콜롬비아").put("stock", 800))
        .put(JSONObject().put("id", 3L).put("name", "케냐 키암부 AA").put("process", "워시드").put("region", "케냐").put("stock", 0))
    private fun plan(id: String, no: Int, base: Boolean, all: Int) = JSONObject().put("id", id).put("bean", "1").put("no", no).put("lv", 5).put("g", 100).put("base", base).put("sum", sum(all, 300, 4.0))
    fun roast(id: String, plan: String, at: Long, taste: Int?, out: Double?, shelf: String, fc: Int = 303, end: Int = 360, due: Long = at + DAY) = JSONObject().put("id", id).put("plan", plan).put("bean", "1").put("at", at).put("demo", 0).put("y", 182)
        .put("fc", JSONArray(listOf(fc, 180.0, true))).put("end", JSONArray(listOf(end, 184.2))).put("why", "TARGET").put("taste", taste ?: JSONObject.NULL).put("memo", "").put("due", due).put("out", out ?: JSONObject.NULL).put("shelf", shelf).put("review", "").put("sum", sum(364, 300, 4.0))
        .put("rows", JSONArray((0..end step 3).map { t -> val v = 25 + 160 * (1 - Math.exp(-t / 105.0)) / (1 - Math.exp(-end / 105.0)); JSONArray(listOf(t, v, 160 / 105.0 * 60 * Math.exp(-t / 105.0), if (t < 200) 70 else 55, if (t < 100) 62 else 70, v + 1)) }))
    fun real() = JSONObject().put("plans", JSONArray().put(plan("p1", 1, false, 345)).put(plan("p2", 2, true, 364)))
        .put("roasts", JSONArray().put(roast("rst1", "p1", now() - 14 * DAY, 0, 85.0, "", 320, 372)).put(roast("rst2", "p2", now() - 7 * DAY, 1, 86.4, "rst2")).put(roast("rst0", "p2", now() - DAY, null, null, "").put("demo", 1)))
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class GreenStoreTest {
    private fun file() = File.createTempFile("green", ".json").apply { delete() }
    private fun full(f: File = file()) = Green(f).apply { move(GreenSample.beans().toString(), GreenSample.real().toString()) }

    @Test fun movesOnceAndKeepsWhatItDoesNotKnow() {
        val f = file(); val g = full(f); assertTrue(g.moved()); assertEquals(3, g.book.value.beans.size); g.move("""[{"id":9,"name":"나중 것"}]""", ""); assertNull("한 번만", g.book.value.bean("9"))
        val again = Green(f); assertTrue(again.moved()); assertEquals("그대로", JSONArray(again.kept("beans")).getJSONObject(0).getString("모르는칸")); assertEquals(3, JSONObject(again.kept("real")).getJSONArray("roasts").length())
        assertTrue("숫자 번호는 숫자로", JSONArray(again.kept("beans")).getJSONObject(0).get("id") is Number)
        assertFalse("깨진 글은 안 받음", again.keep("beans", "{")); assertEquals(3, again.book.value.beans.size); assertFalse(again.keep("다른 것", "[]"))
        val e = Green(file()); e.move("", ""); assertTrue(e.moved()); assertTrue(e.book.value.beans.isEmpty())
        val bad = file(); bad.writeText("{깨짐"); assertEquals("[]", Green(bad).kept("beans")); assertTrue(File(bad.path + ".broken").exists())
    }
    @Test fun numbers() {
        val k = full().book.value; val b = k.bean("1")!!
        assertEquals(listOf("rst2", "rst1"), k.roastsOf("1").map { it.id }); assertEquals("p2", k.next("1")!!.id); assertEquals(800.0, k.whole(b), 0.0)
        assertEquals(24.0 * 200 / 171.4, k.perG(b)!!, 1e-6); assertNull("값이 없음", k.perG(k.bean("2")!!)); assertEquals("rst2", k.from("rst2")!!.id)
        val r = k.roast("rst2")!!; assertEquals(4.2, r.rise!!, 1e-6); assertEquals(100.0 * 57 / 360, r.dtr!!, 1e-6); assertFalse(r.ripe())
        val w = Roast(GreenSample.roast("a", "p2", GreenSample.now(), null, null, "")); assertTrue(w.waits()); assertFalse(w.ripe()); assertTrue(Roast(GreenSample.roast("a", "p2", 5, null, null, "")).ripe())
        val none = Roast(GreenSample.roast("a", "p2", 5, null, null, "").put("fc", JSONObject.NULL)); assertNull(none.crack); assertNull(none.dtr); assertNull(none.rise)
        assertTrue(Bean("rst9", "가").own); assertFalse(Bean("b1", "가").own)
    }
    @Test fun editsAndRemoves() {
        val f = file(); val g = full(f); g.setBase("p1"); assertEquals(listOf("p1"), g.book.value.plans.filter { it.base }.map { it.id }); g.edit("rst2") { put("out", 80) }; assertEquals(80.0, g.book.value.roast("rst2")!!.out!!, 0.0)
        g.removeRoast("rst1"); assertEquals(1, g.book.value.roastsOf("1").size); g.remove("1"); g.book.value.let { assertEquals(2, it.beans.size); assertTrue(it.plans.isEmpty() && it.roasts.isEmpty()) }
        for (i in 0..200) { if (Green(f).book.let { true } && JSONObject(f.readText()).getJSONArray("plans").length() == 0) break; Thread.sleep(10) }; assertEquals(0, JSONObject(f.readText()).getJSONArray("plans").length())
    }
    @Test fun backupCarriesIt() {
        val o = JSONObject(); full().into(o); val here = Green(file()); here.move("""[{"id":1,"name":"여기 이름"},{"id":7,"name":"여기만"}]""", "")
        here.merge(o.getJSONObject("green"), false); assertEquals("여기 이름", here.book.value.bean("1")!!.name); assertNotNull(here.book.value.bean("7")); assertEquals(3, here.book.value.roasts.size)
        here.merge(o.getJSONObject("green"), true); assertEquals("에티오피아 구지 우라가 G1", here.book.value.bean("1")!!.name); assertNotNull(here.book.value.bean("7"))
        val none = JSONObject(); Green(file()).into(none); assertFalse(none.has("green"))
        val twice = Green(file()); twice.move("[]", GreenSample.real().toString()); val other = GreenSample.real(); other.getJSONArray("plans").put(JSONObject().put("id", "p9").put("bean", "1").put("no", 9).put("base", true)); twice.merge(other, true); assertEquals("기준은 하나", 1, twice.book.value.plans.count { it.base })
    }
    /** 웹의 BEANS.parse가 읽은 것과 같은지. 글은 지어낸 것 */
    @Test fun readsLikeTheWeb() {
        val l = JSONArray(javaClass.getResource("/green_text.json")!!.readText()); assertTrue(l.length() >= 7)
        for (i in 0 until l.length()) { val s = l.getJSONArray(i).getString(0); val o = l.getJSONArray(i).getJSONObject(1); val t = greenText(s)
            assertEquals(s, listOf("name", "region", "variety", "process", "alt", "harvest", "notes").map { it + "=" + o.optString(it) }, listOf("name=" + t.name, "region=" + t.region, "variety=" + t.variety, "process=" + t.process, "alt=" + t.alt, "harvest=" + t.harvest, "notes=" + t.notes))
            fun d(k: String) = if (o.isNull(k)) null else o.getDouble(k)
            assertEquals(s, listOf(d("density"), d("moisture"), d("stock"), d("price")), listOf(t.density?.toDouble(), t.moisture, t.stock, t.price?.toDouble())) }
        assertTrue(greenText("").empty); fun g(s: String, x: Float, y: Float) = Glimpse(s, x, y, .02f, .1f)
        assertEquals("지역\t우일라\n품종\t카투라", glimpseLines(listOf(g("우일라", .5f, .101f), g("품종", .1f, .2f), g("지역", .1f, .1f), g("카투라", .5f, .199f))))
    }
    @Test fun formChecks() {
        val d = GreenDraft(null); assertNull(d.build()); d.name = "<b>구지</b>"; d.stock = "1,000"; d.density = "9999"; assertNull(d.build()); d.density = "800"; val o = d.build(7)!!; assertEquals("b구지/b", o.getString("name")); assertEquals(1000L, o.getLong("stock")); assertEquals(7L, o.getLong("id")); assertFalse(o.has("price"))
        val old = GreenDraft(GreenBean(GreenSample.beans().getJSONObject(0))); old.price = ""; old.build()!!.let { assertFalse(it.has("price")); assertEquals("그대로", it.getString("모르는칸")); assertEquals(1L, it.getLong("id")) }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class GreenScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun wait(what: String, ok: () -> Boolean) { for (i in 0..200) { if (ok()) return; Thread.sleep(10); pass(.1) }; error(what) }
    private fun vm() = ViewModelProvider(rule.activity)[ShelfViewModel::class.java]
    private val app get() = rule.activity.application as QuietApp
    @After fun back() = appFont(1f)
    private fun go(q: String? = null, some: Boolean = true) {
        rule.mainClock.autoAdvance = false; if (q != null) { RuntimeEnvironment.setQualifiers("$q-xhdpi"); rule.activityRule.scenario.recreate() }
        wait("load") { vm().shelf.ready.value && app.green.ready.value }; app.green.move("", ""); app.green.keep("beans", if (some) GreenSample.beans().toString() else "[]"); app.green.keep("real", if (some) GreenSample.real().toString() else "{}")
        vm().shelf.run { beans.value.forEach { removeBean(it.id) } }; vm().shelf.put(Bean("b1", "산 원두", "프릳츠", roast = System.currentTimeMillis() - 86_400_000L * 9, total = 200.0, left = 120.0)); if (some) vm().green.shelve("rst2")
        vm().showPart(4); rule.onNodeWithText("원두/도감").performClick(); pass(1.0)
    }
    private fun snap(n: String) { pass(1.0); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/shots/g_$n.png") }
    private fun tap(s: String, sub: Boolean = false) { val l = rule.onAllNodes(hasText(s, substring = sub) and hasClickAction()); (if (l.fetchSemanticsNodes().isNotEmpty()) l.onLast() else error("없음: $s")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); pass(1.0) }
    private fun seen(s: String) = rule.onAllNodes(hasText(s, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun see(s: String) = assertTrue("보여야 함: $s", seen(s))
    /** 세로로 긴 화면에 한 번에 */
    private val tall = "w412dp-h2000dp"

    @Test fun listToRecordToBeanAndBack() {
        go(); see("남은 생두 1,400g · 약 14번 볶을 양"); see("기준 계획 2번"); see("다 볶음"); snap("list"); tap("에티오피아 구지", true); see("한 잔에 얼마"); snap("green"); rule.activity.onBackPressedDispatcher.onBackPressed(); pass(1.0); see("남은 생두 1,400g")
    }
    @Test fun tallPages() {
        go(tall); tap("에티오피아 구지", true); snap("green_tall"); assertFalse("연습은 안 보임", seen("3번")); tap("딱 좋아요", true); snap("rec_tall"); see("DTR"); tap("지난 기록과 비교"); see("지난 기록보다 크랙은 17초 빠르고"); snap("rec_cmp")
        tap("이 원두 보기"); see("생두에서 여기까지"); snap("bean_tall"); tap("로스팅", true); see("DTR"); rule.activity.onBackPressedDispatcher.onBackPressed(); pass(1.0); see("실제 로스팅 기록")
    }
    @Test fun marks() { go(); vm().showPart(0); pass(1.0); see("직접 볶음"); snap("beans"); tap("직접 볶음 1"); assertFalse("산 원두는 빠짐", seen("산 원두")); see("2번"); snap("beans_own") }
    @Test fun edits() {
        go(tall); tap("에티오피아 구지", true); tap("풋내가 나요", true); tap("딱 좋아요"); assertEquals(1, app.green.book.value.roast("rst1")!!.taste); tap("기준 계획으로 정하기"); assertEquals("p1", app.green.book.value.base("1")!!.id)
        vm().green.out(app.green.book.value.roast("rst1")!!, 120.0); assertEquals("넣은 것보다 무거움", 85.0, app.green.book.value.roast("rst1")!!.out!!, 0.0); vm().green.out(app.green.book.value.roast("rst2")!!, 80.0); assertEquals(80.0, vm().shelf.bean("rst2")!!.left, .01)
        tap("내 원두에 넣기"); assertEquals("rst1", app.green.book.value.roast("rst1")!!.shelf); see("이 원두 보기")
        rule.onNode(hasSetTextAction()).performTextInput("꽃향"); pass(1.0); assertEquals("꽃향", app.green.book.value.roast("rst1")!!.memo)
        tap("기록 지우기"); snap("ask"); tap("지우기"); assertNull(app.green.book.value.roast("rst1")); see("남은 생두"); assertNotNull(vm().shelf.bean("rst1"))
        tap("지우기"); see("함께 지워져요"); tap("지우기"); assertNull(app.green.book.value.bean("1")); see("콜롬비아 우일라")
    }
    @Test fun formAndCapture() {
        go(some = false); see("볶기 전의 생두를"); snap("empty"); tap("생두 등록"); snap("form"); vm().green.draft!!.fill("에티오피아 시다마 G1\n가공: 내추럴\n중량: 1kg\n가격: 23,000원"); pass(1.0); snap("form_full"); tap("등록"); app.green.book.value.beans.single().let { assertEquals(1000.0, it.stock!!, 0.0); assertEquals(23000.0, it.price!!, 0.0) }; see("에티오피아 시다마 G1")
        vm().green.done("제품명\t콜롬비아 우일라", true); pass(1.0); see("캡처에서 읽은 내용이에요"); assertEquals("콜롬비아 우일라", vm().green.draft!!.name); vm().green.draft = null; vm().green.done("", false); pass(1.0); see("글자를 읽지 못했어요")
    }
    @Test fun roastingScreensOpen() {
        go(tall); if (!RoastingLabActivity.ready(rule.activity)) return
        fun next() = shadowOf(rule.activity).nextStartedActivity!!.extras!!
        tap("에티오피아 구지", true); tap("그대로 볶기"); next().let { assertEquals("1", it.getString("bean")); assertEquals("p2", it.getString("plan")); assertTrue(it.getBoolean("real")) }; tap("고독한 로스터 열기"); next().let { assertEquals("1", it.getString("bean")); assertFalse(it.getBoolean("real")) }
        tap("딱 좋아요", true); tap("다음 계획 고치기"); assertEquals("rst2", next().getString("next"))
    }
    @Test fun tablet() { go("w1280dp-h800dp-land"); snap("wide"); tap("딱 좋아요", true); snap("wide_rec"); rule.onNodeWithContentDescription("뒤로").assertExists(); assertTrue("목록도 그대로", seen("남은 생두 1,400g")); tap("이 원두 보기"); snap("wide_bean"); assertTrue(vm().part == 4) }
    @Test fun portraitTablet() { go("w800dp-h1280dp-port"); snap("port"); tap("에티오피아 구지", true); tap("딱 좋아요", true); snap("port_rec") }
    @Test fun small() { appFont(1.5f); go("w360dp-h740dp"); snap("big_list"); tap("에티오피아 구지", true); snap("big_green"); tap("딱 좋아요", true); snap("big_rec") }
    @Test fun dark() { Looks.light(rule.activity, "dark"); go(tall); tap("에티오피아 구지", true); tap("딱 좋아요", true); snap("dark_rec"); Looks.light(rule.activity, "") }
}
