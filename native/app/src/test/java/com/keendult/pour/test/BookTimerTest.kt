package com.keendult.pour.test

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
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

/** 책 보기 타이머 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class BookTimerTest {
    @get:Rule val rule = createComposeRule()
    private val lib = Book.library(ApplicationProvider.getApplicationContext())
    private val lance = lib.first { it.name.startsWith("랜스 더블블룸") }   // 0:00 · 0:30 · 1:00, 2:00~2:30
    private var ms = 5_000L
    private fun pass(s: Double) { repeat((s * 10).toInt()) { ms += 100; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100) } }
    private fun see(s: String) = rule.onNodeWithText(s).assertIsDisplayed()
    private fun time(s: String) = rule.onNodeWithTag("bookTimer").assertTextEquals(s)
    private fun tap(s: String) { rule.onNodeWithText(s).performClick(); pass(1.0) }

    @Test fun timerTurnsPagesAndFillsTime() {
        RuntimeEnvironment.setQualifiers("w360dp-h740dp-port-xhdpi"); rule.mainClock.autoAdvance = false; var got: Double? = -1.0
        val keep = StateRestorationTester(rule); keep.setContent { PourTheme(false) { BookScreen(lance, emptyList(), {}, { ms }) { _, t, _, _, _ -> got = t } } }
        pass(.3); time("0:00"); see("첫 물을 부을 때 눌러요"); rule.onRoot().captureRoboImage("build/shots/bt_first.png")
        tap("시작"); see("1차 뜸"); pass(9.0); time("0:10"); rule.onNodeWithText("유량 숫자", substring = true).assertDoesNotExist(); see("다음 푸어까지 0:20"); rule.onRoot().captureRoboImage("build/shots/bt_pour.png")
        pass(19.0); see("다음 푸어까지 0:01"); pass(2.0); see("다음 푸어까지 0:29"); pass(1.0); keep.emulateSavedInstanceStateRestore(); pass(1.0); time("0:33")
        tap("정지"); see("멈췄어요"); pass(20.0); rule.onRoot().captureRoboImage("build/shots/bt_stop.png"); see("처음부터"); tap("이어서"); pass(.5); time("0:34"); pass(26.0); see("다 부으면 다음 장으로 넘겨요")
        tap("다음"); rule.onNodeWithText("좋은 시간까지 0:5", substring = true).assertIsDisplayed(); pass(60.0); see("지금 끝나면 딱 좋아요"); rule.onRoot().captureRoboImage("build/shots/bt_wait.png"); pass(30.0); see("조금 오래 걸려요")
        tap("다 내렸어요"); rule.onNodeWithTag("bookTimer").assertDoesNotExist(); rule.onNodeWithText("2:3", substring = true).assertExists(); tap("기록 남기기"); assertEquals(152.5, got!!, 1.5)
    }

    @Test fun withoutTimerNothingChanges() {
        RuntimeEnvironment.setQualifiers("w360dp-h740dp-port-xhdpi"); rule.mainClock.autoAdvance = false; var got: Double? = -1.0
        rule.setContent { PourTheme(false) { BookScreen(lance, emptyList(), {}, { ms }) { _, t, _, _, _ -> got = t } } }
        pass(100.0); see("준비"); repeat(4) { tap("다음") }; tap("다 내렸어요"); tap("기록 남기기"); assertNull(got)
    }

    @Test fun rules() {
        val t = BookTimer(lance); assertEquals(2, t.turn(1, 29.9, 30.0)); assertNull(t.turn(1, 30.0, 30.1)); assertEquals(3, t.turn(1, 20.0, 80.0)); assertNull(t.turn(0, 0.0, 99.0)); assertNull(t.turn(4, 0.0, 99.0))
        assertEquals(1, t.buzz(1, 26.95, 27.0)); assertEquals(2, t.buzz(1, 29.9, 30.0)); assertEquals(0, t.buzz(1, 10.0, 10.1))
        for (r in lib) { val b = BookTimer(r); for (p in 0..r.pours.size + 1) for (s in listOf(0.0, 40.0, 100.0, 400.0)) { assertTrue(b.say(p, s, true, true).first.isNotEmpty()); val to = b.turn(p, 0.0, s); if (to != null) assertTrue(to in p + 1..r.pours.size && r.pours.subList(p, to).all { it.at != null }) } }
    }

    private fun shot(name: String, q: String, dark: Boolean, font: Float = 1f) {
        RuntimeEnvironment.setQualifiers("$q-xhdpi"); RuntimeEnvironment.setFontScale(font); rule.mainClock.autoAdvance = false
        rule.setContent { PourTheme(dark) { BookScreen(lance, emptyList(), {}, { ms }) { _, _, _, _, _ -> } } }
        pass(.3); tap("시작"); pass(5.0); tap("정지"); for (s in listOf("처음부터", "이어서", "멈췄어요", "다음")) see(s); rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    @Test fun small() = shot("bt_small", "w320dp-h568dp-port", false, 1.5f)
    @Test fun land() = shot("bt_land", "w740dp-h360dp-land", false)
    @Test fun tablet() = shot("bt_tab", "w900dp-h700dp-land", true)
}
