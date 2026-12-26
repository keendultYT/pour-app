package com.keendult.pour.test

import android.content.res.Configuration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.ui.Pretendard
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** 앱 글씨 배율 (폰 글자 크기와 따로) */
fun appFont(f: Float) = Looks.size(RuntimeEnvironment.getApplication(), f)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w360dp-h740dp-xhdpi")
class LooksTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun tap(m: SemanticsMatcher) { rule.onNode(m and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); pass(1.0) }
    private fun scaleOf(s: String): Float { val r = mutableListOf<TextLayoutResult>(); rule.onAllNodesWithText(s).onLast().fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(r); return r[0].layoutInput.density.fontScale }
    private fun again() { rule.activityRule.scenario.recreate(); pass(1.0) }

    /** 폰 글자 크기는 처음 한 번만 봄 */
    @Test fun phoneSizeOnce() {
        rule.mainClock.autoAdvance = false; val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("looks", 0).edit().clear().commit(); RuntimeEnvironment.setFontScale(1.4f); again()
        val first = Looks.text; assertTrue("$first", first == 1.3f || first == 1.5f); assertEquals(first, scaleOf("레시피 고르기"), .001f)
        for (f in listOf(1f, 2f, .85f)) { RuntimeEnvironment.setFontScale(f); again(); assertEquals(first, scaleOf("레시피 고르기"), .001f) }
    }

    /** 폰의 '글씨 굵게'(+300)를 켜도 화면과 글꼴이 그대로 */
    @Test fun boldIgnored() {
        val app = RuntimeEnvironment.getApplication(); val sys = app.baseContext
        fun bold(c: android.content.Context, a: Int) = c.createConfigurationContext(Configuration().apply { fontWeightAdjustment = a })
        fun face(c: android.content.Context) = createFontFamilyResolver(c).resolve(Pretendard, FontWeight(500)).value as android.graphics.Typeface
        fun ink(t: android.graphics.Typeface): Int { val b = android.graphics.Bitmap.createBitmap(600, 90, android.graphics.Bitmap.Config.ARGB_8888); android.graphics.Canvas(b).drawText("원두 고르기 123", 5f, 70f, android.graphics.Paint().apply { typeface = t; textSize = 60f }); var n = 0; for (y in 0 until 90) for (x in 0 until 600) n += b.getPixel(x, y) ushr 24; return n / 255 }
        val plain = ink(face(rule.activity)); val thick = ink(face(bold(sys, 300)))
        println("BOLD plain=$plain thick=$thick"); assertTrue("시험이 굵게를 흉내 내지 못함 $plain $thick", thick > plain * 1.05)
        // 앱과 화면이 만들어질 때 쓰는 길을 굵게 켠 폰의 설정 위에서 다시
        val phone = bold(sys, 300); assertEquals(300, phone.resources.configuration.fontWeightAdjustment)
        val c = phone.createConfigurationContext(Looks.plain()); assertEquals(0, c.resources.configuration.fontWeightAdjustment); assertEquals(plain, ink(face(c)))
        assertEquals(0, app.resources.configuration.fontWeightAdjustment); assertEquals(0, rule.activity.resources.configuration.fontWeightAdjustment)
    }

    /** 저울 고르기의 지우기: 누르면 그 줄이 바로 사라지고 나머지는 남음 */
    @Test fun forgetScale() {
        rule.mainClock.autoAdvance = false; val app = androidx.lifecycle.ViewModelProvider(rule.activity)[ScaleViewModel::class.java].getApplication<PourApp>()   // 시험에서는 ViewModel이 첫 앱을 기억함
        // 저울이 쥐고 있는 저장소에 직접 넣음 (시험이 바뀌면 같은 이름이라도 다른 저장소가 됨)
        val prefs = app.scale.javaClass.getDeclaredField("prefs").apply { isAccessible = true }.get(app.scale) as android.content.SharedPreferences
        prefs.edit().clear().putString("dev:AA:BB:CC:DD:EE:01", "TIMEMORE_Dot").putString("dev:AA:BB:CC:DD:EE:02", "Mb Ti 300026").commit(); assertEquals(2, app.scale.known().size)
        org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(*BLE_PERMS); org.robolectric.Shadows.shadowOf(app.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter).setEnabled(true)
        again(); tap(hasText("저울 연결")); rule.onAllNodesWithText("꺼져 있거나 멀리 있어요").assertCountEquals(2)
        rule.onAllNodes(hasText("지우기") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); pass(.5)
        rule.onAllNodesWithText("꺼져 있거나 멀리 있어요").assertCountEquals(1); assertEquals(1, app.scale.known().size)
    }

    @Test fun panel() {
        rule.mainClock.autoAdvance = false; pass(1.0)
        tap(hasContentDescription("설정")); rule.onRoot().captureRoboImage("build/shots/set_1.png")
        tap(hasText("아주 크게")); assertEquals(1.5f, scaleOf("화면 밝기"), .001f); assertEquals(1.2f, scaleOf("레시피북"), .31f)
        assertEquals("새 창도 같은 크기", 1.5f, rule.activity.resources.configuration.fontScale, .001f)
        tap(hasText("어둡게")); assertTrue(Looks.dark); rule.onRoot().captureRoboImage("build/shots/set_2.png")
        again(); assertEquals("다시 열어도 그대로", 1.5f, scaleOf("화면 밝기"), .001f); assertTrue(Looks.dark)
        tap(hasText("저장하기와 불러오기")); rule.onAllNodesWithText("화면 밝기").assertCountEquals(0); rule.onRoot().captureRoboImage("build/shots/set_3.png")
    }
}
