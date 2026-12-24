package com.keendult.pour.test

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 창과 원이 상태에 맞춰 스스로 바뀌는지 (0.51, 태블릿 점검 보고서) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w1280dp-h800dp-land-xhdpi")
class PanelTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun titleStaysWhenScrolled() {
        rule.setContent { PourTheme { BottomPanel(true, {}) { PanelTitle("LONG"); repeat(30) { Field("f$it", "", {}) } } } }
        rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/panel_top.png")
        rule.onNodeWithText("f20", useUnmergedTree = true).performScrollTo(); rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/panel_scrolled.png")
    }

    /** 자판이 올라오면 적던 칸이 통째로 자판 위에 보임 */
    @Test fun fieldClearsKeyboard() {
        rule.setContent { PourTheme { BottomPanel(true, {}) { PanelTitle("LONG"); repeat(12) { Field("f$it", "", {}) } } } }
        rule.waitForIdle(); rule.onNodeWithContentDescription("f9", useUnmergedTree = true).performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus); rule.waitForIdle()
        val v = rule.activity.findViewById<android.view.View>(android.R.id.content) as android.view.ViewGroup
        val i = androidx.core.view.WindowInsetsCompat.Builder().setInsets(androidx.core.view.WindowInsetsCompat.Type.ime(), androidx.core.graphics.Insets.of(0, 0, 0, 800)).build()
        rule.runOnUiThread { for (n in 0 until v.childCount) androidx.core.view.ViewCompat.dispatchApplyWindowInsets(v.getChildAt(n), i) }
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/panel_keys.png")
        val b = rule.onNodeWithContentDescription("f9", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        // 창 아래 끝 = 1600 - 800 - 24. 글자 칸 밑으로 상자 여백까지 남아야 함
        assertTrue("$b", b.height > 20 && b.bottom < 1600 - 800 - 24 - 20)
    }

    /** 값이 뛰어도 원은 사이를 지나감 */
    @Test fun ringMovesBetween() {
        var turn by mutableDoubleStateOf(.1); rule.mainClock.autoAdvance = false
        rule.setContent { PourTheme { NumberDial("", "1", "", "", turn, true, Modifier.size(300.dp)) } }
        rule.mainClock.advanceTimeBy(500); fun shot(n: String) = java.io.File("build/shots/ring_$n.png").also { rule.onNodeWithTag("dial").captureRoboImage(it.path) }.readBytes()
        val a = shot("a"); turn = .5; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(80); val m = shot("mid"); rule.mainClock.advanceTimeBy(1500); val z = shot("z")
        assertFalse(a.contentEquals(m)); assertFalse(m.contentEquals(z))
    }
}
