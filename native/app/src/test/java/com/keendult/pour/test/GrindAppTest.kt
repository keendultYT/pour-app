package com.keendult.pour.test

import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import com.keendult.pour.test.grind.Method
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** 입자 분석: 처음 → 찍기 → 고르기 → 저장 → 합치기 → 비교 → 그라인더 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class GrindAppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun until(what: String, ok: () -> Boolean) { for (i in 0..600) { if (ok()) return; Thread.sleep(20); pass(.1) }; error(what) }
    private val vm get() = ViewModelProvider(rule.activity)[GrindViewModel::class.java]
    private val app get() = vm.getApplication<PourApp>()
    private fun menu(n: String) { rule.onAllNodes(hasText(n) and hasClickAction()).let { a -> val l = a.fetchSemanticsNodes(); a[l.indices.maxBy { l[it].boundsInRoot.top }] }.performClick(); pass(1.0) }
    private fun tap(s: String) { rule.onAllNodes(hasText(s)).onLast().performClick(); pass(1.0) }
    private fun see(s: String) = assertTrue("$s 없음", rule.onAllNodes(hasText(s, substring = true), true).fetchSemanticsNodes().isNotEmpty())
    private fun gone(s: String) = assertTrue("$s 있음", rule.onAllNodes(hasText(s, substring = true), true).fetchSemanticsNodes().isEmpty())
    private fun snap(n: String) = rule.onRoot().captureRoboImage("build/shots/grind_$n.png")
    private fun photo(n: String): Uri { val f = File.createTempFile(n, ".jpg"); f.writeBytes(javaClass.getResourceAsStream("/grind/$n.jpg")!!.readBytes()); return Uri.fromFile(f) }
    private fun read(n: String = "sheet") { vm.open(photo(n)); until("read") { !vm.busy }; pass(1.0) }
    private fun sized(k: Double, seed: Long) = JSONArray().also { a -> val r = java.util.Random(seed); repeat(500) { a.put(Math.round(k * Math.exp(.3 * r.nextGaussian()) * 10) / 10.0) } }
    private fun put(vararg l: JSONObject) { runBlocking { app.backup.edit { it.put("grindscope", JSONArray(l.toList())) } }; until("put") { Measured.all.size == l.size } }
    private fun rec(id: String, g: String, s: String, um: Double, ts: Long, bean: String = "") = JSONObject().put("id", id).put("ts", ts).put("grinder", g).put("setting", s).put("beans", bean).put("method", "sheet").put("d", sized(um, id.hashCode().toLong()))
    private fun begin() { rule.mainClock.autoAdvance = false; pass(1.0); until("ready") { vm.ready }; runBlocking { app.backup.edit { it.remove("grindscope"); it.remove("sheetCal") } }; vm.by(Method.SHEET); until("empty") { Measured.all.isEmpty() && vm.print == null }; vm.meta = Meta(); vm.view = GrindView.MEASURE; pass(.5) }

    @Test fun fromPhotoToMerged() {
        begin(); menu("입자 분석"); see("시트를 인쇄해요"); see("있는 사진"); snap("first"); tap("시트 받기"); see("실제 크기(100%)"); snap("sheet"); vm.close(); pass(1.0)
        read("coaster"); see("표식"); assertNull(vm.work); snap("fail")
        read(); assertNotNull(vm.work); assertEquals(.969, vm.print!!.scale, .003); see("부피 기준"); see("면적 기준"); see("핸드드립 중간"); gone("인쇄 크기를 아직"); snap("result")
        tap("어떤 값이 맞나요?"); see("둘 다 맞아요"); snap("which"); tap("붙은 가루 골라내기"); see("주황은"); snap("zoom")
        // 가루 하나를 누르면 빠지고 다시 누르면 들어감
        val w = vm.work!!; val n = w.stats.n; val g = w.r.found.grains.first { it.flags == 0 && it.n > 60 }
        vm.tap(g.cx, g.cy, 5.0); pass(.3); assertEquals(n - 1, vm.work!!.stats.n); snap("zoom_out"); vm.tap(g.cx, g.cy, 5.0); pass(.3); assertEquals(n, vm.work!!.stats.n)
        rule.onNodeWithContentDescription("크게 본 가루 사진").performTouchInput { down(center); up() }; pass(.5); vm.close(); pass(1.0)
        vm.meta = Meta("98L", "15", "콜롬비아 핑크버번"); pass(.3); see("98L 15"); tap("저장"); until("saved") { vm.done.size == 1 }; pass(.5); see("/ 3장"); snap("done1")
        val a = Measured.all.single(); assertEquals("콜롬비아 핑크버번", a.beans); assertTrue(a.raw.getString("thumb").startsWith("data:image/jpeg;base64,")); assertEquals(1136.0, a.stats.d50, 15.0)
        repeat(2) { read(); assertEquals("98L", vm.meta.grinder); tap("저장"); until("saved") { vm.done.size == it + 2 } }; pass(.5); see("세 장이 비슷하게"); snap("done3")
        tap("하나로 합치기"); until("merged") { Measured.all.size == 4 && vm.view == GrindView.RECORDS }; pass(1.0); assertEquals(1, Measured.shown.size); val m = Measured.shown[0]; assertEquals(3, m.merged); assertEquals(Measured.all.filter { it.merged == 0 }.sumOf { it.d.size }, m.d.size); assertEquals(a.stats.d50, m.stats.d50, 6.0); see("3장 합침"); snap("list1")
        File("build/grind-backup.json").writeText(runBlocking { app.backup.export(System.currentTimeMillis()) })
    }

    /** 움직이는 안내: 저절로 넘어가 한 바퀴 돌고 멈춤 · 줄로 고르기 · 밀기 · 멈추기 · 시트가 있으면 네 장면 */
    @Test fun guidePlays() {
        begin(); menu("입자 분석"); fun seg() = rule.onAllNodes(hasContentDescription("번째 장면", substring = true)).fetchSemanticsNodes().size
        fun pick(n: Int) { rule.onNode(hasContentDescription("${n}번째 장면", substring = true)).performClick(); pass(.2) }
        fun pic() = rule.onNode(hasContentDescription("안내 그림", substring = true))
        assertEquals(6, seg()); gone("다시 보기")
        for ((n, a) in listOf(1 to listOf(1.4, 1.6), 2 to listOf(1.0, 2.0, 1.4), 3 to listOf(.9, 1.4, 2.0), 4 to listOf(.3, 2.0), 5 to listOf(.8, 2.6), 6 to listOf(.7, 2.2, 1.6))) { pick(n); a.forEachIndexed { k, x -> pass(x); snap("guide$n${"abc"[k]}") } }
        see("붙은 가루는 빼요"); see("누르면 계산에서 빠져요"); until("end") { rule.onAllNodes(hasText("다시 보기")).fetchSemanticsNodes().isNotEmpty() }; tap("다시 보기"); see("시트를 인쇄해요"); gone("다시 보기")
        pic().performClick(); pass(9.0); see("시트를 인쇄해요"); pic().performClick(); pass(6.0); see("카드를 놓고 한 번 찍어요")
        pic().performTouchInput { swipeLeft() }; pass(.3); see("가루를 얇게 펴요"); pic().performTouchInput { swipeRight() }; pass(.3); see("카드를 놓고 한 번 찍어요")
        read(); vm.leave(); pass(1.0); assertEquals(4, seg()); see("가루를 얇게 펴요"); snap("guide_again"); tap("처음부터 다시 보기"); assertEquals(6, seg()); see("시트를 인쇄해요")
    }

    @Test fun compareAndMill() {
        begin(); val t = System.currentTimeMillis(); val day = 86_400_000L
        put(rec("a", "98L", "15", 800.0, t - day, "에티오피아 예가체프 첼베사 G1 무산소 내추럴"), rec("b", "98L", "12", 690.0, t - 2 * day), rec("c", "98L", "18", 900.0, t - 3 * day), rec("d", "코만단테", "24", 730.0, t - 4 * day), rec("e", "코만단테", "28", 830.0, t - 5 * day))
        menu("입자 분석"); see("시트를 인쇄해요"); tap("기록 5"); see("코만단테 24"); snap("list"); vm.pick("a"); vm.pick("b"); pass(.5); snap("picked"); tap("2개 비교"); see("고와요"); snap("cmp")
        vm.leave(); pass(.5); tap("코만단테"); gone("98L 12"); vm.compare = listOf("a"); pass(1.0); see("대부분의 크기"); snap("one")
        vm.leave(); pass(.5); tap("그라인더"); see("번쯤"); snap("mill"); val c = Calib(emptyList(), "98L"); val s = c.set(1000.0)!!; assertTrue("$s", s > 12 && s < 18); assertEquals(1000, c.um("$s")!!, 40)
        vm.aim(1700); pass(.5); see("측정한 적 없는 범위"); snap("mill_out"); assertTrue(grinders(emptyList()).containsAll(listOf("98L", "코만단테")))
    }
    private fun assertEquals(a: Int, b: Int, d: Int) = assertTrue("$a ≠ $b", Math.abs(a - b) <= d)

    @Test fun oddPhotoIsPointedOut() {
        begin(); val t = System.currentTimeMillis(); val l = grindsFrom(JSONArray(listOf(rec("a", "98L", "15", 800.0, t - 3000), rec("b", "98L", "15", 990.0, t - 2000), rec("c", "98L", "15", 805.0, t - 1000), rec("x", "98L", "15", 800.0, t - 9_000_000))))
        assertEquals(listOf("a", "b", "c"), together(l, l[0]).map { it.id }); assertEquals(1, oddOne(together(l, l[0]))!!.first)
        assertEquals("98L", merge(l, "m", t).grinder); assertEquals(4, merge(l, "m", t).raw.getJSONArray("parts").length())
    }

    private fun look(size: String, name: String, font: Float = 1f) {
        begin(); RuntimeEnvironment.setQualifiers(size); appFont(font); rule.activityRule.scenario.recreate(); pass(1.5)
        menu("입자 분석"); snap("${name}_first"); read(); snap("${name}_result"); vm.show("zoom"); pass(1.0); snap("${name}_zoom"); vm.leave(); pass(1.0)
        val t = System.currentTimeMillis(); put(rec("a", "98L", "15", 800.0, t, "에티오피아 예가체프 첼베사 G1 무산소 내추럴"), rec("b", "코만단테 C40 MK4 니트로 블레이드", "24", 690.0, t - 9)); vm.view = GrindView.RECORDS; pass(1.0); snap("${name}_list"); vm.compare = listOf("a", "b"); pass(1.0); snap("${name}_cmp"); vm.leave(); vm.view = GrindView.MILL; pass(1.0); snap("${name}_mill")
        menu("레시피북"); snap("${name}_book")
    }
    @Test fun small() = look("w360dp-h740dp-port-notnight", "360")
    @Test fun bigText() = look("w360dp-h740dp-port-night", "big", 1.3f)
    @Test fun wide() = look("w900dp-h412dp-land-notnight", "wide")
}

/** 폰에서 애니메이션을 끈 사람: 움직이지 않고 다 된 그림. 넘기는 것은 눌러서 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h892dp-xhdpi")
class GrindGuideStillTest {
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = androidx.compose.ui.test.junit4.createComposeRule(object : androidx.compose.ui.MotionDurationScale { override val scaleFactor = 0f })
    @Test fun still() {
        rule.setContent { com.keendult.pour.test.ui.PourTheme { com.keendult.pour.test.ui.MovingGuide(com.keendult.pour.test.ui.Scene.entries) } }
        rule.mainClock.advanceTimeBy(20_000); rule.onNodeWithText("시트를 인쇄해요").assertExists(); rule.onNode(hasContentDescription("2번째 장면", substring = true)).performClick(); rule.waitForIdle(); rule.onNodeWithText("카드를 놓고 한 번 찍어요").assertExists(); rule.onRoot().captureRoboImage("build/shots/grind_guide_still.png")
    }
}
