package com.keendult.pour.test

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.semantics.getOrNull
import com.keendult.pour.test.data.*
import com.keendult.pour.test.ui.*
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

/** 실제 태블릿(901 × 1442)에서 0.72를 돌려 보고 찾은 것 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = CheerApp::class, qualifiers = "w1442dp-h820dp-land-night-xhdpi")
class TabletFixTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private fun pass(sec: Double) { Snapshot.sendApplyNotifications(); repeat((sec * 20).toInt()) { ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(50) } }
    private fun until(what: String, ok: () -> Boolean) { for (i in 0..900) { if (ok()) return; Thread.sleep(5); pass(.1) }; error(what) }
    private fun begin() { rule.mainClock.autoAdvance = false; until("ready") { of<ShelfViewModel>().shelf.ready.value && of<RecipeViewModel>().ready && rule.activity.getSharedPreferences("ui", 0).run { getBoolean("triedSeed", false) && getBoolean("levelSeed", false) } }; pass(1.0) }
    private fun menu(s: String) { rule.onAllNodes(hasText(s) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); pass(1.0) }
    private fun box(m: SemanticsMatcher, deep: Boolean = false): Rect = rule.onAllNodes(m, deep).onFirst().fetchSemanticsNode().boundsInRoot
    private fun snap(n: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/shots/fix_$n.png")
    private fun note(n: String) {
        begin(); menu("레시피북"); of<TriedViewModel>().note = Feat.entries.first(); pass(2.0); snap("note_$n")
        val b = box(hasText("개 중", substring = true), true); val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("$b", b.top > root.height * .75f && b.left > 0 && b.right < root.width / 2)
    }
    @Test fun noteLand() = note("land")
    @Test @Config(qualifiers = "w901dp-h1360dp-port-night-xhdpi") fun notePort() = note("port")

    /** '전체' 칩은 오른쪽 화살표에 안 가림 */
    private fun chips(n: String, w: Float) {
        begin(); menu("레시피북"); snap("chips_$n"); val b = box(hasText("전체") and hasClickAction()); assertTrue("$b", b.right <= (w - 30) * 2)
        val s = box(hasContentDescription("찾기")); val d = box(hasContentDescription("오늘의 레시피 뽑기")); assertEquals("$s $d", 46f * 2, d.left - s.left, 2f)
    }
    @Test @Config(qualifiers = "w901dp-h1360dp-port-night-xhdpi") fun chipsPort() = chips("port", 100f + 360f)
    @Test @Config(qualifiers = "w360dp-h740dp-port-xhdpi") fun chipsPhone() = chips("phone", 360f)

    /** 이름 글자를 눌러도 적을 수 있고, 돌려도 이어서 적음 */
    @Test fun pen() {
        begin(); menu("레시피북"); of<RecipeViewModel>().sheet = RecipeSheet.Form(null, false); pass(1.0)
        val field = hasSetTextAction() and hasContentDescription("원두")
        fun on() = rule.onAllNodes(field, true).onFirst().fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true
        assertFalse(on()); rule.onAllNodes(hasText("g"), true).onFirst().performTouchInput { click() }; pass(.5); assertTrue(on()); snap("pen")
        rule.onAllNodes(field, true).onFirst().performTextInput("15"); pass(.3)
        RuntimeEnvironment.setQualifiers("w901dp-h1360dp-port-night-xhdpi"); rule.activityRule.scenario.recreate(); pass(2.0); assertTrue(on()); snap("pen_turned")
        rule.onAllNodes(field, true).onFirst().performTextInput(".5"); pass(.3); assertEquals("15.5", rule.onAllNodes(field, true).onFirst().fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    /** '저울 없이 내리기'는 레시피북으로 가기만 함. 첫 화면 설정은 그대로 */
    @Test @Config(qualifiers = "w412dp-h892dp-port-xhdpi") fun noScaleOnlyMoves() {
        begin(); assertFalse(of<ScaleViewModel>().bookFirst); menu("저울 없이 내리기"); pass(1.0)
        rule.onAllNodes(hasContentDescription("오늘의 레시피 뽑기")).onFirst().assertExists()
        assertFalse(of<ScaleViewModel>().bookFirst); assertFalse(rule.activity.getSharedPreferences("ui", 0).getBoolean("bookFirst", false))
    }
}
