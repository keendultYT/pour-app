package com.keendult.pour.test

import android.graphics.Bitmap
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.Book
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 글꼴은 앱 것만 · 아래에 더 있으면 스크롤 안내 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class FontScrollTest {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<PourApp>()
    private val lance = Book.library(app).first { it.name.startsWith("랜스 더블블룸") }
    private fun done(): Record {
        val b = Brew(lance); var t = 0.0
        fun go(f: (Double) -> Double, stop: () -> Boolean) { val a = t; while (!stop() && t - a < 900) { t += .05; b.tick(t, f(t - a), true, Math.floor(t * 10) / 10) } }
        go({ Brew.demoDose(lance, it) }) { t > 7 }; b.tare(lance.dose, true); go({ Brew.demo(b.recipe, it) }) { b.finished != null }
        return b.finished!!.toRecord(1_766_000_000_000, 15.0, book = true)
    }

    @Test fun everyStyleIsPretendard() {
        rule.setContent { PourTheme(true) { val t = MaterialTheme.typography
            listOf(t.displayLarge, t.displayMedium, t.displaySmall, t.headlineLarge, t.headlineMedium, t.headlineSmall, t.titleLarge, t.titleMedium, t.titleSmall, t.bodyLarge, t.bodyMedium, t.bodySmall, t.labelLarge, t.labelMedium, t.labelSmall)
                .forEachIndexed { i, s -> assertEquals("$i", Pretendard, s.fontFamily) } } }
        rule.waitForIdle()
    }

    /** 폰이 기본 글꼴을 바꾼 상황: 기본 글꼴 글자는 달라지고 앱 화면은 점 하나도 안 달라져야 함 */
    @Test fun deviceFontDoesNotLeak() {
        RuntimeEnvironment.setQualifiers("w412dp-h892dp-port-xhdpi")
        var k by mutableIntStateOf(0)
        rule.setContent { PourTheme(false) { key(k) { Column(Modifier.background(pour.bg)) {
            Box(Modifier.height(700.dp).testTag("app")) { BookScreen(lance, emptyList(), {}) { _, _, _, _, _ -> } }
            Text("Pour 123", Modifier.testTag("sys"), fontFamily = FontFamily.Default)
        } } } }
        fun again() { k++; rule.waitForIdle(); rule.onNodeWithText("다음").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); rule.waitForIdle(); rule.mainClock.advanceTimeBy(6000); rule.waitForIdle() }
        fun pic(t: String): Bitmap = rule.onNodeWithTag(t).captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        again(); val a0 = pic("app"); again(); val a = pic("app"); val s = pic("sys"); assertTrue("시험 사진이 매번 다름", a0.sameAs(a))
        val u = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        val names = listOf("DEFAULT", "DEFAULT_BOLD", "SANS_SERIF"); val f = names.map { Typeface::class.java.getDeclaredField(it) }
        val old = f.map { u.getObject(u.staticFieldBase(it), u.staticFieldOffset(it)) }
        fun put(v: List<Any?>) = f.forEachIndexed { i, x -> u.putObject(u.staticFieldBase(x), u.staticFieldOffset(x), v[i]) }
        fun forget() {   // Compose가 기억해 둔 글꼴 비우기
            val c = Class.forName("androidx.compose.ui.text.font.FontFamilyResolverKt").getDeclaredField("GlobalTypefaceRequestCache").apply { isAccessible = true }.get(null)
            c.javaClass.getDeclaredField("resultCache").apply { isAccessible = true }.get(c).let { r -> r.javaClass.getMethod("evictAll").invoke(r) }
        }
        try {
            val odd = Typeface.create(Typeface.SERIF, Typeface.ITALIC); put(listOf(odd, odd, odd)); forget()
            again()
            assertFalse("시험이 기본 글꼴을 못 바꿈", s.sameAs(pic("sys"))); val b = pic("app")

            assertTrue(a.sameAs(b))
        } finally { put(old); forget() }
    }

    private fun hint() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(HintKey)).fetchSemanticsNodes().any { it.config[HintKey] }
    private fun open(name: String, q: String, f: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("$q-xhdpi")
        rule.setContent { PourTheme(name.endsWith("_d")) { Box(Modifier.fillMaxSize().background(pour.bg)) { f() } } }
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(4000)
        if (name != "") rule.onRoot().captureRoboImage("build/shots/h_$name.png")
    }

    @Test fun recordLandscape() {
        val r = done(); open("result_land", "w892dp-h412dp-land") { RecordDetail(r, true, {}, {}, acts = RecordActs(listOf(r), change = { _, _ -> }), fresh = true) }
        assertTrue(hint())
        val list = rule.onNode(SemanticsMatcher.keyIsDefined(HintKey))
        val before = list.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value()
        list.performTouchInput { click(Offset(width / 2f, height - 52f)) }; rule.waitForIdle()   // 안내를 누르면 내려감
        assertTrue(list.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value() > before + 200)
        assertTrue(hint())                                                                   // 아직 더 있으면 계속
        repeat(12) { list.performTouchInput { swipeUp() } }; rule.waitForIdle(); assertFalse(hint())
        rule.mainClock.advanceTimeBy(1000); rule.onRoot().captureRoboImage("build/shots/h_result_land_end.png")
    }
    @Test fun recordPortrait() { val r = done(); open("result_d", "w412dp-h892dp-port") { RecordDetail(r, true, {}, {}, acts = RecordActs(listOf(r), change = { _, _ -> }), fresh = true) }; assertTrue(hint()) }
    @Test fun guide() { val rv = RecipeViewModel(app); open("guide", "w360dp-h740dp-port") { RecipeDetail(rv, lance, emptyList(), true, {}, onBrew = {}) } }
    @Test fun shortPageHasNone() { open("", "w412dp-h892dp-port") { Column(Modifier.fillMaxSize().scrolls()) { Text("짧은 글") } }; assertFalse(hint()) }
    @Test fun listOnlyAtTop() {
        val d = done(); val l = (0..30).map { d.copy(id = "h$it") }; open("list_d", "w412dp-h700dp-port") { RecordsTab(l, {}) {} }; assertTrue(hint())
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(HintKey)).onFirst().performTouchInput { swipeUp() }; rule.waitForIdle(); assertFalse(hint())
    }
}
