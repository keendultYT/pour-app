package com.keendult.pour.test

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.Book
import com.keendult.pour.test.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 펼치면 펼친 내용이 보이는 자리로 올라옴 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class UnfoldTest {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<PourApp>()
    private fun top(s: String) = rule.onNodeWithText(s).fetchSemanticsNode().let { it.positionInRoot.y / 2 }

    /** 위 [above]dp, 내용 [rows]줄(40dp). 창 높이 600dp */
    private fun scene(above: Int, rows: Int, test: () -> Unit) {
        RuntimeEnvironment.setQualifiers("w360dp-h600dp-port-xhdpi")
        rule.setContent { PourTheme(false) { var open by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxSize().scrolls(rememberScrollState())) {
                Spacer(Modifier.height(above.dp))
                Unfold(open, head = { LineButton("열기", { open = !open }) }) { repeat(rows) { Text("줄$it", Modifier.height(40.dp)) } }
                Spacer(Modifier.height(500.dp))
            } } }
        test()
    }
    private fun tap() { rule.onNodeWithText("열기").performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }

    @Test fun comesUpJustEnough() = scene(500, 5) { val a = top("열기"); tap(); val end = top("줄4") + 40; assertTrue("$end", end in 580f..600f); assertTrue(top("열기") < a); assertTrue(top("열기") > 100) }
    @Test fun staysWhenAlreadyVisible() = scene(100, 5) { val a = top("열기"); tap(); assertEquals(a, top("열기"), .5f) }
    @Test fun longGoesToTop() = scene(500, 30) { tap(); assertEquals(0f, top("열기"), 6f); rule.onNodeWithText("줄0").assertIsDisplayed() }

    @Test fun recipeDetail() {
        RuntimeEnvironment.setQualifiers("w412dp-h780dp-port-xhdpi"); val lance = Book.library(app).first { it.name.startsWith("랜스 더블블룸") }; val v = RecipeViewModel(app)
        rule.setContent { PourTheme(true) { Box(Modifier.background(pour.bg)) { RecipeDetail(v, lance, emptyList(), true, {}, false) {} } } }
        for (t in listOf("순서 · 숨기기 · 복사", "푸어마다 자세한 설명")) {
            rule.onNodeWithText(t).performScrollTo(); rule.waitForIdle(); val a = top(t)
            rule.onNodeWithText(t).performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
            assertTrue("$t $a → ${top(t)}", top(t) < a - 40 && top(t) >= -1); rule.onNodeWithText(t).assertIsDisplayed()
            rule.onRoot().captureRoboImage("build/shots/unfold_${if ("순서" in t) 1 else 2}.png")
        }
    }

    /** 떠오르는 창은 위에 남는 제목 줄 밑으로 숨지 않음 */
    @Test fun panel() {
        RuntimeEnvironment.setQualifiers("w360dp-h740dp-port-xhdpi"); var tall = 25
        rule.setContent { PourTheme(false) { var open by remember { mutableStateOf(false) }
            BottomPanel(true, {}) { PanelTitle("창"); Spacer(Modifier.height(520.dp)); Unfold(open, head = { LineButton("열기", { open = !open }) }) { repeat(tall) { Text("줄$it", Modifier.height(40.dp)) } } } } }
        rule.waitForIdle(); val x = rule.onNodeWithContentDescription("창 닫기").fetchSemanticsNode().boundsInRoot.bottom / 2
        tap(); assertTrue("${top("열기")} $x", top("열기") >= x - 2 && top("열기") < x + 40); rule.onRoot().captureRoboImage("build/shots/unfold_panel.png")
    }
}
