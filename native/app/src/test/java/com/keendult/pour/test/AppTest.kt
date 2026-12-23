package com.keendult.pour.test

import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.Records
import com.keendult.pour.test.scale.Sample
import com.keendult.pour.test.widget.WidgetBody
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Test
import org.junit.runner.RunWith
import com.keendult.pour.test.data.toJson
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.Duration

/** 앱을 실제로 띄워 처음부터 끝까지 (체험 저울) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = PourApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class AppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun pass(sec: Int) = repeat(sec * 10) { ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) }
    private fun vm() = ViewModelProvider(rule.activity)[ScaleViewModel::class.java]

    /** 어느 탭을 눌러도 제목이 같은 자리 (DESIGN.md 앱 화면 규칙 1) */
    @Test fun titleStaysPut() {
        rule.mainClock.autoAdvance = false; pass(2)
        fun at() = rule.onNodeWithTag("title").fetchSemanticsNode().boundsInWindow.let { listOf(it.left, it.top, it.bottom) }
        val a = at(); rule.onAllNodesWithText("기록").onFirst().performClick(); pass(1); assertEquals("저울 > 기록", a, at())
        listOf("레시피북", "원두/물", "입자 분석", "커핑").forEach { menu(it); pass(1); assertEquals(it, a, at()) }
        menu("레시피북"); pass(1); rule.onNodeWithText("기록").performClick(); pass(1); assertEquals("레시피북 > 기록", a, at())
    }

    /** 원은 저울 탭·준비 여섯 단계·붓기에서 같은 자리, 같은 크기 (규칙 10). 창을 열어도 뒤에서 안 움직임 */
    @Test fun dialStaysPut() {
        rule.mainClock.autoAdvance = false; pass(1)
        val rc = ViewModelProvider(rule.activity)[RecipeViewModel::class.java]; val br = ViewModelProvider(rule.activity)[BrewViewModel::class.java]
        until("recipes") { rc.ready }
        fun at() = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("dial")).fetchSemanticsNodes().last().boundsInWindow.let { listOf(it.left, it.top, it.right, it.bottom) }
        val a = at(); assertEquals(.32f, (a[2] - a[0]) / 2 / 892, .01f)
        val lance = rc.book.lib.first { it.name.startsWith("랜스 더블") }
        vm().pick(lance); pass(1); assertEquals("저울 탭 레시피", a, at()); vm().pick(null)
        br.start(lance); pass(1)
        rule.onNodeWithText("안 골라도 돼요", substring = true).assertExists()
        br.grind("코만단테", "24"); pass(1); assertEquals("고른 뒤", a, at())
        rule.onNodeWithText("코만단테 24", useUnmergedTree = true).performClick(); pass(1); rule.onNodeWithText("이번 추출").assertExists(); assertEquals("창", a, at())
        rule.onNodeWithText("확인").performClick(); pass(1); rule.onNodeWithText("이번 추출").assertDoesNotExist()
        for (i in 0 until br.prepUi!!.count) { assertEquals("준비 $i", a, at()); br.next(); pass(1) }
        assertTrue(br.ui != null); assertEquals("붓기 준비", a, at())
        br.close(); vm().scale.startDemo(); br.start(lance); until("pour") { br.active }; pass(5); assertEquals("붓는 중", a, at())
        br.close(); vm().scale.disconnect(); pass(1)
    }

    /** 저울 없이 책처럼 보기 → 기록 남기기 */
    @Test fun bookToRecord() {
        rule.mainClock.autoAdvance = false; pass(1)
        val rc = ViewModelProvider(rule.activity)[RecipeViewModel::class.java]; until("recipes") { rc.ready }
        menu("레시피북"); pass(1); rc.search = "랜스 더블"; pass(1)
        rule.onNodeWithText("랜스 더블블룸 · 15g", substring = false, useUnmergedTree = true).performClick(); pass(1)
        rule.onNodeWithText("저울 연결하고 내리기").assertExists(); rule.onNodeWithText("저울 없이 책처럼 보기").performClick(); pass(1)
        val old = vm().records.list.value.map { it.id }.toSet(); // 앞 시험이 가져온 기록이 남아 있을 수 있음
        repeat(rc.reading!!.pours.size + 1) { rule.onNodeWithText("다음").performClick(); pass(2) }
        rule.onNodeWithText("다 내렸어요").performClick(); pass(2); rule.onNodeWithText("좋다").performClick(); pass(1)
        rule.onNodeWithText("기록 남기기").performClick(); pass(2)
        until("saved") { vm().records.list.value.any { it.fromBook && it.id !in old } }; pass(1); val r = vm().records.list.value.first { it.fromBook && it.id !in old }; assertEquals("bal", r.acid); assertEquals("랜스 더블블룸 · 15g", r.name); assertEquals(r, com.keendult.pour.test.data.recordFrom(r.toJson()))
        rule.onNodeWithText("기록 지우기").assertExists(); vm().delete(r.id); pass(1)
        assertEquals(155.0, com.keendult.pour.test.ui.parseClock("235")!!, 0.0); assertEquals(155.0, com.keendult.pour.test.ui.parseClock("2:35")!!, 0.0); assertEquals(null, com.keendult.pour.test.ui.parseClock("2:75"))
    }

    @Test fun brewSurvivesFoldAndIsSaved() {
        rule.mainClock.autoAdvance = false
        vm().toggleAuto(true); vm().scale.startDemo(); pass(30)
        assertTrue(vm().ui.running)
        val before = vm().ui
        rule.activityRule.scenario.recreate()                  // 접고 펴면 화면이 새로 만들어짐
        pass(2)
        assertTrue(vm().ui.running); assertTrue(vm().ui.seconds > before.seconds); assertTrue(vm().ui.samples.size >= before.samples.size)
        pass(140)
        rule.onNodeWithText("기록 저장").performClick(); pass(3)
        assertEquals(250.0, vm().records.list.value.first().water, 1.0)
        rule.onNodeWithText("기록 1").performClick(); pass(1)
        rule.onNodeWithText("250", substring = true).performClick(); pass(2)
        rule.onNodeWithText("기록 지우기").assertExists()
        rule.onNodeWithContentDescription("뒤로").performClick(); pass(1)
        vm().delete(vm().records.list.value.first().id); pass(1)
    }

    /** 아래(옆) 메뉴. 저울 화면 위에도 같은 이름의 갈래가 있음 */
    private fun menu(n: String) { rule.onAllNodes(androidx.compose.ui.test.hasText(n) and androidx.compose.ui.test.hasClickAction()).let { a -> a[a.fetchSemanticsNodes().indices.maxBy { i -> a.fetchSemanticsNodes()[i].boundsInRoot.top }] }.performClick() }

    /** 저울 화면에서 레시피로: 저울 둘 → 저절로 저장 → 자세한 결과 → 그 기록 따라 내리기 */
    @Test fun dualOnScaleTab() {
        rule.mainClock.autoAdvance = false; val rc = ViewModelProvider(rule.activity)[RecipeViewModel::class.java]
        until("recipes") { rc.ready }; rule.onNodeWithText("블루투스 저울이 없어요").assertExists()
        vm().scale.startDemo(); pass(1); rule.onNodeWithText("컵 저울", useUnmergedTree = true).performClick(); pass(1)
        assertTrue(vm().ui.dual != null); rule.onNodeWithText("체험 컵", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("듀얼 모드 · 레시피 없이", useUnmergedTree = true).performClick(); pass(1); rule.onNodeWithText("듀얼 모드 레시피").assertExists()
        rc.sheet = null; assertTrue(vm().pick(rc.book.lib.first { it.name.startsWith("랜스 더블") }, 150.0 to 150.0))
        until("dosed") { vm().ui.weight > 14.9 }; pass(2); vm().startStop(); until("running") { vm().ui.running }; pass(10); vm().reset(); assertTrue(vm().ui.running)      // 한 번 눌러서는 안 지워짐
        until("saved") { vm().result != null }; pass(2)
        val r = vm().records.list.value.first(); assertEquals(vm().result, r.id); assertTrue(r.dual); assertTrue(r.fromScale); assertTrue(r.hitT != null); assertTrue(r.cs.size > 50)
        rule.onNodeWithText("추출 완료").assertExists(); rule.onNodeWithText("저장하고 닫기").performClick(); pass(1); assertEquals(null, vm().recipe)
        assertTrue(vm().follow(r)); vm().toggleAuto(true); pass(1); rule.onNodeWithText("따라 내리기", substring = true, useUnmergedTree = true).assertExists()
        vm().scale.startDemo(); until("free") { vm().ui.finished != null }; pass(1)
        assertTrue(vm().ui.finished!!.follow != null); assertEquals(r.name, vm().useRecipe?.name); rule.onNodeWithText("기록 저장").performClick(); pass(2)
        val f = vm().records.list.value.first(); assertEquals(r.name, f.name); assertEquals(r.name, f.follow!!.first)
        vm().toggleAuto(false); vm().delete(r.id); vm().delete(f.id); vm().pick(null); vm().scale.disconnect(); pass(1); assertTrue(vm().ui.dual == null)
    }

    private fun until(what: String, sec: Int = 300, ok: () -> Boolean) { for (i in 0..sec) { if (ok()) return; Thread.sleep(5); pass(1) }; error(what) }

    /** 레시피북 → 준비 → 붓기 → 결과가 저절로 저장 → 맛 적기 → 다시 해보기 (체험 저울). 중간에 접었다 펴도 이어짐 */
    @Test fun recipeFromBookToRecord() {
        rule.mainClock.autoAdvance = false
        vm().scale.startDemo(); pass(1)
        val rc = ViewModelProvider(rule.activity)[RecipeViewModel::class.java]; val br = ViewModelProvider(rule.activity)[BrewViewModel::class.java]
        until("recipes") { rc.ready }
        rule.onNodeWithText("레시피북").performClick(); pass(1)
        rc.search = "랜스 더블"; pass(1)
        rule.onNodeWithText("랜스 더블블룸 · 15g", substring = false, useUnmergedTree = true).performClick(); pass(1)
        rule.onNodeWithText("이렇게 진행돼요").assertExists(); rule.onNodeWithText("저울로 내리기").performClick(); pass(1)
        rule.onNodeWithText("원두 양 15g").assertExists(); assertEquals(null, vm().recipe)
        br.grind("코만단테", "24"); br.temp(93.0)
        until("prep") { br.ui != null }; assertEquals(15.0, br.ui!!.recipe!!.dose, .06)
        until("pour") { br.active }; pass(3)
        rule.onNodeWithContentDescription("일시정지").performClick(); pass(1); val t = br.time(); pass(3); assertEquals(t, br.time(), .01)
        rule.onNodeWithContentDescription("이어서").performClick(); pass(1)
        rule.onNodeWithContentDescription("그만두기").performClick(); pass(1); rule.onNodeWithText("그만 내릴까요?").assertExists(); rule.onNodeWithText("취소").performClick(); pass(1)
        rule.activityRule.scenario.recreate(); pass(1); assertTrue(br.active); assertTrue(vm().ui.idle)
        until("done") { br.result != null }; pass(1)
        rule.onNodeWithText("추출 완료").assertExists()
        var r = vm().records.list.value.first()
        assertEquals(br.result, r.id); assertEquals("랜스 더블블룸 · 15g", r.name); assertEquals("코만단테", r.grinder); assertEquals(93.0, r.tempC!!, 0.0); assertTrue(!r.bevGuess); assertTrue(r.steps.all { it.endW != null })
        br.edit(r) { it.taste("acid", "sour") }; pass(2)
        rule.onNodeWithText("다시 해보기").performClick(); pass(1); assertEquals("코만단테", br.setup.grinder); assertEquals(0, br.prepUi!!.step)
        rule.onNodeWithContentDescription("그만두기").performClick(); pass(1); assertTrue(!br.open)
        r = vm().records.list.value.first(); assertEquals("sour", r.acid)
        vm().delete(r.id); vm().scale.disconnect(); pass(1)
    }

    /** 저울 탭은 따로: 레시피를 골라도 저울 화면에서만 */
    @Test fun scaleTabStaysSimple() {
        rule.mainClock.autoAdvance = false; pass(1)
        rule.onNodeWithText("레시피 없이").assertExists(); assertEquals(null, vm().ui.guide); rule.onNodeWithText("시작").assertExists()
    }

    /** 화면에서 백업 열기 → 확인 → 목록에 나옴 → 저장 */
    @Test fun backupOnScreen() {
        rule.mainClock.autoAdvance = false
        fun wait(what: String, ok: () -> Boolean) { for (i in 0..200) { if (ok()) return; Thread.sleep(20); pass(1) }; error(what) }
        val bk = ViewModelProvider(rule.activity)[BackupViewModel::class.java]
        // 앞선 시험이 남긴 기록이 있으면 탭 이름이 '기록 1'이 됨
        vm().records.list.value.map { it.id }.forEach { vm().delete(it) }; wait("empty") { vm().records.list.value.isEmpty() }; pass(1)
        rule.onNodeWithText("기록").performClick(); pass(1); rule.onNodeWithText("모두").performClick(); pass(1)
        rule.onNodeWithText("백업").performClick(); pass(1)
        rule.onNodeWithText("백업 불러오기").assertExists()
        val f = File.createTempFile("input", ".json").apply { writeText(AppTest::class.java.getResource("/web-backup.json")!!.readText()) }
        bk.read(android.net.Uri.fromFile(f)); wait("read") { bk.incoming != null }; pass(1)
        rule.onNodeWithText("불러오기").performClick(); wait("apply") { !bk.busy && !bk.open }
        rule.onNodeWithText("리버스").assertExists()
        val out = File.createTempFile("out", ".json")
        bk.write(android.net.Uri.fromFile(out)); wait("write") { !bk.busy }
        assertTrue(out.readText().contains("\"grindscope\"")); assertTrue(out.readText().contains("산뜻하고"))
    }

    @Test fun recordsReload() = runBlocking {
        val f = File.createTempFile("rec", ".json").also { it.delete() }
        val r = Record("h1", 1, "저울 추출", 165.2, 250.1, null, "dripper", listOf(Sample(0.0, 0.0), Sample(1.0, 5.5)))
        Records(f).add(r); Records(f).add(r.copy(id = "h2", dose = 15.2))
        val b = Records(f); b.load()
        assertEquals(listOf(r.copy(id = "h2", dose = 15.2), r), b.list.value)
        b.remove("h2"); assertEquals(listOf(r), Records(f).also { it.load() }.list.value)
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test fun widget() = runBlocking {
        val r = Record("h1", 1_766_400_000_000, "저울 추출", 165.2, 250.1, null, "dripper", emptyList())
        for ((n, w, rec) in listOf(Triple("widget", 260, r), Triple("widget_small", 120, r), Triple("widget_empty", 260, null))) {
            val h = if (w < 170) 120 else 90
            val rv = GlanceRemoteViews().compose(ApplicationProvider.getApplicationContext(), DpSize(w.dp, h.dp)) { WidgetBody(rec) }.remoteViews
            val box = FrameLayout(rule.activity)
            val v = rv.apply(rule.activity, box); box.addView(v)
            box.measure(View.MeasureSpec.makeMeasureSpec(w * 2, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h * 2, View.MeasureSpec.EXACTLY))
            box.layout(0, 0, w * 2, h * 2)
            val bmp = android.graphics.Bitmap.createBitmap(w * 2, h * 2, android.graphics.Bitmap.Config.ARGB_8888)
            box.draw(android.graphics.Canvas(bmp)); bmp.captureRoboImage("build/shots/$n.png")
        }
    }
}
