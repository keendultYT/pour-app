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
import org.junit.Test
import org.junit.runner.RunWith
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
        rule.onNodeWithText("기록").performClick(); pass(1)
        rule.onNodeWithText("250", substring = true).performClick(); pass(2)
        rule.onNodeWithText("기록 지우기").assertExists()
        rule.onNodeWithContentDescription("뒤로").performClick(); pass(1)
    }

    /** 레시피북 → 고르기 → 안내대로 (체험 저울) → 저장 → 기록. 중간에 접었다 펴도 이어짐 */
    @Test fun recipeFromBookToRecord() {
        rule.mainClock.autoAdvance = false
        vm().scale.startDemo(); pass(1)
        val rc = ViewModelProvider(rule.activity)[RecipeViewModel::class.java]
        for (i in 0..200) { if (rc.ready) break; Thread.sleep(20); pass(1) }
        rule.onNodeWithText("레시피북").performClick(); pass(1)
        rc.search = "랜스 더블"; pass(1)
        rule.onNodeWithText("랜스 더블블룸 · 15g", substring = false, useUnmergedTree = true).performClick(); pass(1)
        rule.onNodeWithText("15g으로 내리기").performClick(); pass(7)
        assertTrue("${vm().ui.guide}", vm().ui.guide!!.hint.contains("15.0g"))
        rule.onNodeWithContentDescription("영점").performClick(); pass(8)
        assertTrue("${vm().ui.guide}", vm().ui.running)
        assertTrue(!vm().pick(null))                          // 내리는 중에는 못 바꿈
        rule.activityRule.scenario.recreate(); pass(1); assertTrue(vm().ui.running)
        for (i in 0..300) { if (vm().ui.finished != null) break; pass(1) }
        rule.onNodeWithText("기록 저장").performClick(); pass(3)
        val r = vm().records.list.value.first()
        assertEquals("랜스 더블블룸 · 15g", r.name); assertTrue("${r.score}", r.score!! >= 80); assertTrue("${r.steps}", r.steps.all { it.hit == true })
        assertEquals("준비", vm().ui.guide!!.lab)               // 다시 내릴 준비
        assertTrue(vm().pick(null)); pass(1); assertEquals(null, vm().ui.guide)
        vm().delete(r.id); vm().scale.disconnect(); pass(1)
    }

    /** 화면에서 백업 열기 → 확인 → 목록에 나옴 → 저장 */
    @Test fun backupOnScreen() {
        rule.mainClock.autoAdvance = false
        fun wait(what: String, ok: () -> Boolean) { for (i in 0..200) { if (ok()) return; Thread.sleep(20); pass(1) }; error(what) }
        val bk = ViewModelProvider(rule.activity)[BackupViewModel::class.java]
        rule.onNodeWithText("기록").performClick(); pass(1)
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
