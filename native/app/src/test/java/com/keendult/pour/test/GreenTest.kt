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
    private fun rec(day: Double, bean: String = "x", taste: JSONObject? = null, dose: Double = 15.0) = recordFrom(JSONObject().put("id", "r$day").put("date", System.currentTimeMillis() - 1000 - (day * 86_400_000).toLong()).put("name", "가").put("t", 100).put("w", 240).put("dose", dose).put("beanId", bean).apply { if (taste != null) put("taste", taste) })
    @Test fun nextDay() {
        val k = full().book.value; val now = System.currentTimeMillis(); val fresh = Bean("x", "가", total = 200.0, left = 180.0)
        fun day(l: List<Record>, b: List<Bean> = listOf(fresh), g: GreenBook = k) = roastDay(g, b, l, now)
        val l = (0..13).map { rec(it.toDouble()) }; val d = day(l)!!; assertEquals(12, d.cups); assertEquals(1.0, d.pace, 1e-9); assertEquals(shift(today0(now), 12), d.out); assertEquals("기준 계획이 있는 생두", "1", d.green)
        assertEquals(restOf(k.next("1")!!.level), d.rest); assertEquals(shift(d.out, -d.rest), d.by); assertEquals("하루 1잔", d.paceText)
        assertNull("닷새치로는 어림 안 함", day((0..4).map { rec(it.toDouble()) })); assertNull("두 주에 세 잔", day(listOf(rec(0.0), rec(6.0), rec(13.0)))); assertNull(day(emptyList())); assertNull("볶은 적 없음", day(l, g = GreenBook()))
        assertEquals("다 마심", 0, day(l, listOf(fresh.copy(left = 0.0)))!!.cups); assertTrue(day(l, emptyList())!!.by < today0(now)); assertEquals("소분도 셈", 12, day(l, listOf(fresh.addPack(30.0, 0.0, "f")))!!.cups); assertEquals("쉬다가 다시: 네 주 안만", 28, (day((0..3).map { rec(it.toDouble()) } + rec(300.0))!!.let { 4 / it.pace }).toInt())
        assertEquals("일주일에 4잔", day(listOf(0.0, 2.0, 4.0, 6.0).map { rec(it) })!!.paceText); assertFalse("아주 많이 남음", day(l, listOf(fresh.copy(left = 900.0)))!!.soon)
    }
    @Test fun tastes() {
        fun t(r: Int = 0, a: String? = null) = JSONObject().apply { if (r > 0) put("rating", r); if (a != null) put("acid", a) }
        fun w(vararg l: JSONObject?) = cupWord(l.mapIndexed { i, x -> rec(i.toDouble(), "x", x) })
        assertNull(w(null, null).hint); assertEquals(0, w(null).told); assertNull("한 잔", w(t(5)).hint); assertEquals(1, w(t(5), t(0, "bal")).hint); assertEquals(0, w(t(2, "sour"), t(0, "sour"), t(5)).hint); assertEquals(2, w(t(0, "bitter"), t(3, "bitter")).hint); assertNull("반반", w(t(5), t(0, "sour")).hint); assertNull(w(t(3), t(3)).hint)
        assertEquals("맛있었으면 신맛도 좋은 것", Sip.GOOD, rec(1.0, "x", t(5, "sour")).sip); assertEquals("2잔 중 맛있음 1, 신맛 1, 쓴맛·떫음 0", w(t(5), t(0, "sour"), null).line)
        val b = listOf(Bean("rst2", "가", origin = "케냐"), Bean("b", "나", origin = "브라질")); val m = dexOf(listOf(rec(1.0, "rst2"), rec(2.0, "b")), b, emptyMap()); assertEquals(setOf("케냐"), Dex(m).own); assertEquals(m, m.mapValues { Stamp.of(it.value.text) }); assertEquals(Stamp(listOf("케냐"), emptyList()), Stamp.of("케냐|")); assertEquals("기록을 지워도 남음", setOf("케냐"), Dex(dexOf(emptyList(), emptyList(), m)).own)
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
    private fun cup(id: String, day: Int, bean: String = "rst2", rating: Int = 0, acid: String? = null) = recordFrom(JSONObject().put("id", id).put("date", System.currentTimeMillis() - day * 86_400_000L - 60_000).put("name", "랜스 더블블룸").put("t", 130).put("w", 240).put("dose", 15).put("beanId", bean).put("beanName", "원두")
        .put("beanUse", JSONArray().put(JSONObject().put("id", bean).put("g", 15))).put("taste", JSONObject().apply { if (rating > 0) put("rating", rating); if (acid != null) put("acid", acid) })).copy()
    private fun brews(vararg l: Record) { kotlinx.coroutines.runBlocking { app.records.list.value.forEach { app.records.remove(it.id) }; l.forEach { app.records.add(it) } }; pass(1.0) }
    @Test fun cupsToPlan() {
        go(tall); val lab = RoastingLabActivity.ready(rule.activity)
        fun next() = shadowOf(rule.activity).nextStartedActivity!!.extras!!
        vm().goTo = GreenKey("1"); pass(.5); vm().goTo = BeanKey("rst2"); pass(1.0); assertFalse("내린 잔이 없으면 안 나옴", seen("다음에 볶을 때"))
        brews(cup("a", 2)); see("평가나 맛을 남기면"); brews(cup("a", 2, rating = 5)); see("아직 하나예요"); brews(cup("a", 2, rating = 5), cup("b", 1, acid = "bal")); see("2잔이 모두 맛있었어요. 2번 계획을 그대로"); assertFalse("이미 기준 계획", seen("기준 계획으로 정하기")); snap("cups_good")
        tap("내린 2잔 보기"); see("맛있어요"); snap("cups_list"); vm().goTo = BeanKey("rst2"); rule.activity.onBackPressedDispatcher.onBackPressed(); pass(1.0)
        brews(cup("a", 2, acid = "sour"), cup("b", 1, acid = "sour"), cup("c", 1, rating = 4)); see("3잔 중 2잔에서 신맛"); snap("cups_sour"); if (lab) { tap("다음 계획 고치기"); next().let { assertEquals("rst2", it.getString("next")); assertEquals(0, it.getInt("hint", 9)) } }
        app.green.keep("real", app.green.kept("real").let { JSONObject(it).apply { getJSONArray("plans").put(JSONObject(getJSONArray("plans").getJSONObject(1).toString()).put("id", "p3").put("no", 3).put("from", "p2").put("base", false)) }.toString() }); pass(1.0); if (lab) { tap("고쳐 둔 3번 계획 보기"); assertEquals("p3", next().getString("plan")) }
    }
    @Test fun nextRoastDay() {
        go(); vm().showPart(0); pass(1.0); assertFalse("기록이 없으면 안 나옴", seen("이어서 마셔요")); brews(*(0..13).map { cup("d$it", it) }.toTypedArray()); vm().shelf.edit("b1") { it.copy(left = 60.0) }; pass(1.0)
        val left = vm().shelf.beans.value.sumOf { it.left }; val d = roastDay(app.green.book.value, vm().shelf.beans.value, app.records.list.value)!!; assertEquals(Math.floor((left + .05) / 15).toInt(), d.cups); see("볶으면"); see("남은 원두는 약 ${d.cups}잔"); snap("day_card")
        tap("남은 원두는 약", true); see("다음 볶을 날"); see("하루 1잔"); see("볶을 날 아침에 알림 받기"); snap("day_panel"); tap("볶을 생두 보기".let { if (seen("볶을 생두 보기")) "볶을 생두 보기" else com.keendult.pour.test.ui.whole("볶을 생두 보기") }); see("한 잔에 얼마")
    }
    @Test fun dexMarks() {
        go(); vm().showPart(0); brews(cup("a", 1), cup("b", 1, "b1")); vm().showPart(3); pass(2.0); see("직접 볶음 1곳"); assertTrue(rule.onAllNodes(hasContentDescription("에티오피아, 1잔, 직접 볶음")).fetchSemanticsNodes().isNotEmpty())
        assertTrue("생두만 있음", rule.onAllNodes(hasContentDescription("콜롬비아, 생두 있음")).fetchSemanticsNodes().isNotEmpty()); assertTrue("다 볶은 생두", rule.onAllNodes(hasContentDescription("케냐, 생두 있음")).fetchSemanticsNodes().isEmpty()); snap("dex")
        rule.onNode(hasContentDescription("콜롬비아, 생두 있음")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); pass(1.0); see("생두가 있어요"); snap("dex_one"); tap("생두 보기"); see("콜롬비아 우일라")
    }
    @Test fun linksWide() { go("w1280dp-h800dp-land"); brews(*(0..13).map { cup("d$it", it, acid = "sour") }.toTypedArray()); vm().showPart(0); pass(1.0); vm().goTo = BeanKey("rst2"); snap("links_wide"); vm().showPart(3); snap("dex_wide") }
    @Test fun linksBigDark() { appFont(1.5f); Looks.light(rule.activity, "dark"); go("w360dp-h740dp"); brews(*(0..13).map { cup("d$it", it, acid = "bitter") }.toTypedArray()); vm().showPart(0); snap("big_day"); vm().green.day = true; snap("big_panel"); vm().green.day = false; vm().showPart(3); snap("big_dex"); Looks.light(rule.activity, "") }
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

/** 다음 볶을 날 알림: 켠 사람에게만, 한 번만, 날이 밀리면 그날로 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class RoastAlertTest {
    @Test fun rings() = kotlinx.coroutines.runBlocking {
        val app = org.robolectric.RuntimeEnvironment.getApplication() as QuietApp; val notes = shadowOf(app.getSystemService(android.app.NotificationManager::class.java)); val day = 86_400_000L; val now = System.currentTimeMillis()
        
        fun works() = androidx.work.WorkManager.getInstance(app).getWorkInfosForUniqueWork("roast-day").get().filter { !it.state.isFinished }
        app.green.load(); app.green.move("", ""); app.green.keep("beans", GreenSample.beans().toString()); app.green.keep("real", GreenSample.real().toString()); app.shelf.load(); app.shelf.put(Bean("b1", "산 원두", total = 900.0, left = 900.0))
        for (i in 0..13) app.records.add(recordFrom(JSONObject().put("id", "z$i").put("date", now - i * day).put("name", "가").put("t", 100).put("w", 240).put("dose", 15).put("beanId", "b1")))
        fun d() = roastDay(app.green.book.value, app.shelf.beans.value, app.records.list.value, now)!!
        val A = com.keendult.pour.test.roasting.RoastAlert
        A.plan(app, d(), "rst2", now); assertTrue("안 켰으면 안 걺", works().isEmpty()); assertFalse(A.ring(app, now)); A.want(app, true); A.plan(app, d(), "rst2", now); assertEquals(1, works().size)
        assertTrue(A.at(d(), now) > now); assertFalse("아직 멀었음", A.ring(app, now)); assertEquals(0, notes.size()); assertTrue("그날로 옮김", works().isNotEmpty())
        app.shelf.edit("b1") { it.copy(left = 30.0) }; assertTrue(d().by <= d().today); assertTrue(A.ring(app, now)); assertEquals(1, notes.size()); notes.allNotifications.single().let { assertTrue(it.extras.getString("android.text")!!.contains("남은 원두는 약 2잔")) }
        assertFalse("한 번만", A.ring(app, now)); A.plan(app, d(), "rst2", now); assertTrue(works().isEmpty()); A.plan(app, d(), "rst3", now); assertEquals("다시 볶으면 또", 1, works().size); A.want(app, false); assertTrue(works().isEmpty())
    }
}
