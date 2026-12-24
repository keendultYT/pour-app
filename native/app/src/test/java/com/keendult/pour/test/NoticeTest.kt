package com.keendult.pour.test

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** 넓은 화면의 알림 띠는 제목 줄 안에 떠서 본문도, 제목 줄의 버튼도 안 가림 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class NoticeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun pass(n: Int) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat(n) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun look(name: String) {
        rule.mainClock.autoAdvance = false; pass(20)
        rule.onAllNodes(hasText("레시피북") and hasClickAction()).onFirst().performClick(); pass(10)
        ViewModelProvider(rule.activity)[ScaleViewModel::class.java].scale.say("다음부터 레시피북으로 열려요 · 저울은 메뉴에 있어요"); pass(8)
        rule.onRoot().captureRoboImage("build/shots/notice_$name.png")
        val b = rule.onNodeWithText("다음부터", substring = true).fetchSemanticsNode().boundsInRoot
        assertTrue("$b", b.bottom < 60 * 2)
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width < 1500 }.forEach { assertTrue("$b $it", it.intersect(b).let { x -> x.width <= 0 || x.height <= 0 }) }
    }
    @Test @Config(qualifiers = "w1442dp-h901dp-land-night-xhdpi") fun land() = look("land")
    @Test @Config(qualifiers = "w901dp-h1442dp-port-night-xhdpi") fun port() = look("port")
}
