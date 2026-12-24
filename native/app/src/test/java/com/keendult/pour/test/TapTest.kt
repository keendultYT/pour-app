package com.keendult.pour.test

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 누름 · 쓰는 중 모습 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w360dp-h640dp-xhdpi")
class TapTest {
    @get:Rule val rule = createComposeRule()
    private fun walk(dark: Boolean) {
        val hits = IntArray(4); val name = if (dark) "dark" else "light"; rule.mainClock.autoAdvance = false
        rule.setContent { PourTheme(dark) { Column(Modifier.background(pour.bg).padding(16.dp).fillMaxSize(), Arrangement.spacedBy(14.dp)) {
            MainButton("이 레시피로 내리기", { hits[0]++ }, Modifier.fillMaxWidth().testTag("t0")); LineButton("그림 저장", { hits[1]++ }, Modifier.fillMaxWidth().testTag("t1")); Chip("하리오 V60", false, { hits[2]++ }, Modifier.testTag("t2"))
            PressBox({ hits[3]++ }, Modifier.fillMaxWidth().testTag("t3"), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, pour.line)) { Column(Modifier.padding(16.dp)) { Text("첼베사 내추럴"); Text("12일째 · 84g 남음") } }
            var v by remember { mutableStateOf("") }; Field("원두 이름", v, { v = it }, Modifier.testTag("f"), hint = "예: 첼베사")
            Text("밑의 글", Modifier.testTag("under"))
        } } }
        fun shot(n: String) = rule.onRoot().captureRoboImage("build/shots/tap_${name}_$n.png")
        rule.mainClock.advanceTimeBy(300); shot("0"); val was = rule.onNodeWithTag("under").getUnclippedBoundsInRoot()
        for (i in 0..3) { rule.onNodeWithTag("t$i").performTouchInput { down(center) }; rule.mainClock.advanceTimeBy(400); shot("t$i"); rule.onNodeWithTag("t$i").performTouchInput { up() }; rule.mainClock.advanceTimeBy(500); assertEquals("t$i", 1, hits[i]) }
        rule.onNode(hasSetTextAction()).performClick(); rule.mainClock.advanceTimeBy(400); shot("f")
        assertEquals("누르고 적어도 밑의 자리는 그대로", was, rule.onNodeWithTag("under").getUnclippedBoundsInRoot())
    }
    @Test fun light() = walk(false)
    @Test fun dark() = walk(true)
}
