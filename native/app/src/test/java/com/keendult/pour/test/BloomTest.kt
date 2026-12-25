package com.keendult.pour.test

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 더블블룸 이름과 로고 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class BloomTest {
    @get:Rule val rule = createComposeRule()

    private fun opening(q: String, dark: Boolean, name: String) {
        RuntimeEnvironment.setQualifiers(q); rule.mainClock.autoAdvance = false; var on by mutableStateOf(true)
        rule.setContent { PourTheme(dark) { Box(Modifier.fillMaxSize().background(pour.bg)) { Text("아래 화면"); if (on) Opening { on = false } } } }
        rule.mainClock.advanceTimeByFrame()
        var at = 0L; for (ms in listOf(200L, 500L, 750L, 1300L)) { rule.mainClock.advanceTimeBy(ms - at); at = ms; rule.onRoot().captureRoboImage("build/shots/open_${name}_$ms.png") }
        assertTrue(on); rule.mainClock.advanceTimeBy(600); rule.mainClock.advanceTimeByFrame(); assertFalse("끝나면 스스로 닫혀야 함", on)
    }
    @Test fun openingLight() = opening("w412dp-h892dp-port-xhdpi", false, "light")
    @Test fun openingDarkFold() = opening("w841dp-h701dp-land-xhdpi", true, "fold")
    @Test fun openingTiny() = opening("w320dp-h320dp-xhdpi", true, "tiny")

    @Test fun tapSkipsOpening() {
        rule.mainClock.autoAdvance = false; var on by mutableStateOf(true)
        rule.setContent { PourTheme(false) { if (on) Opening { on = false } } }; rule.mainClock.advanceTimeBy(100)
        rule.onRoot().performTouchInput { click(center) }; rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame(); assertFalse(on)
    }

    /** 폭 360부터 이름이 보임. 334보다 좁으면 다섯 탭 모두 숨김 (DESIGN.md 규칙 1) */
    @Test fun headerSaysTheName() {
        RuntimeEnvironment.setQualifiers("w360dp-h740dp-port-xhdpi")
        rule.setContent { Column { for (d in listOf(false, true)) PourTheme(d) { Box(Modifier.background(pour.bg)) { ScaleBar(0, 12, {}) { Text("저울 연결") } } } } }
        assertEquals(2, rule.onAllNodesWithContentDescription("더블블룸").fetchSemanticsNodes().size); rule.onRoot().captureRoboImage("build/shots/open_head.png")
    }

    /** 폰마다 다르게 잘리는 아이콘: 원으로 잘려도 그림이 안 잘림 */
    @Test fun iconFitsTheCircle() {
        val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>(); val sheet = Bitmap.createBitmap(1100, 300, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFF8899AA.toInt()) }; val cv = Canvas(sheet)
        fun draw(id: Int, bg: Int?, x: Float, s: Int, tint: Int? = null) { val d = c.getDrawable(id)!!.mutate(); if (tint != null) d.setTint(tint); cv.save(); cv.translate(x, 20f); if (bg != null) { cv.clipPath(Path().apply { addCircle(s / 3f, s / 3f, s / 3f, Path.Direction.CW) }); cv.drawColor(bg); cv.translate(-s / 6f, -s / 6f) }; d.setBounds(0, 0, s, s); d.draw(cv); cv.restore() }
        draw(R.drawable.ic_launcher_foreground, 0xFF14171C.toInt(), 20f, 390); draw(R.drawable.ic_launcher_mono, 0xFFD7E3FF.toInt(), 300f, 390, 0xFF1B3A6B.toInt()); draw(R.drawable.w_logo, null, 580f, 200); draw(R.drawable.ic_pour, null, 800f, 200); draw(R.drawable.ic_pour, null, 1020f, 48)
        java.io.File("build/shots").mkdirs(); java.io.File("build/shots/open_icons.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val one = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888); c.getDrawable(R.drawable.ic_launcher_foreground)!!.apply { setBounds(0, 0, 432, 432); draw(Canvas(one)) }
        for (y in 0 until 432) for (x in 0 until 432) if (one.getPixel(x, y) ushr 24 > 20) assertTrue("$x,$y", Math.hypot(x - 215.5, y - 215.5) <= 133)
    }
}

/** 진짜 앱을 열었을 때: 로고가 나왔다가 스스로 사라지고, 그동안 누른 것은 밑의 화면에 닿지 않음 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class OpeningAppTest {
    private val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<MainActivity>()
    @get:Rule val all: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(object : org.junit.rules.ExternalResource() { override fun before() { QuietApp.logo = true }; override fun after() { QuietApp.logo = false } }).around(rule)
    private fun vm() = androidx.lifecycle.ViewModelProvider(rule.activity)[ScaleViewModel::class.java]
    private fun play() = rule.onNodeWithText("시작").getUnclippedBoundsInRoot().let { with(rule.density) { androidx.compose.ui.geometry.Offset(((it.left + it.right) / 2).toPx(), it.top.toPx() - 30.dp.toPx()) } }

    @Test fun firstTapOnlyClosesLogo() {
        rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(300); val at = play(); rule.onRoot().captureRoboImage("build/shots/open_app.png")
        rule.onRoot().performTouchInput { click(at) }; rule.mainClock.advanceTimeBy(200); assertFalse("로고 밑의 시작 버튼이 눌림", vm().ui.running)
        rule.onRoot().performTouchInput { click(at) }; rule.mainClock.advanceTimeBy(200); rule.waitForIdle(); assertTrue("로고가 사라진 뒤에는 눌려야 함", vm().ui.running)
    }
    @Test fun logoLeavesByItself() { rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(2200); val at = play(); rule.onRoot().performTouchInput { click(at) }; rule.mainClock.advanceTimeBy(200); rule.waitForIdle(); assertTrue(vm().ui.running) }
}
