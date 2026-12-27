package com.keendult.pour.test

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.roasting.RoastingLabActivity
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** 로스팅 게임: 게임 탭의 메뉴와 앱에 든 게임 파일 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class RoastingTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun pass(sec: Double) { repeat((sec * 10).toInt()) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }

    @Test fun menuOpensTheGame() {
        assumeTrue("POUR_ROAST 없이 빌드함", RoastingLabActivity.ready(rule.activity))
        rule.mainClock.autoAdvance = false; pass(1.0)
        rule.onAllNodes(hasText("게임") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); pass(1.0)
        for (dark in listOf(false, true)) {
            Looks.light(rule.activity, if (dark) "dark" else "light"); pass(.5)
            val row = rule.onNode(hasText("고독한 로스터") and hasClickAction()); row.performScrollTo(); pass(.5); row.assertIsDisplayed()
            rule.onRoot().captureRoboImage("build/shots/roast_menu_${if (dark) "dark" else "light"}.png")
            row.performClick(); pass(.5)
            val i = shadowOf(rule.activity).nextStartedActivity
            assertEquals(RoastingLabActivity::class.java.name, i.component!!.className); assertEquals(dark, i.getBooleanExtra("dark", !dark))
        }
        Looks.light(rule.activity, "")
    }

    @Test fun everyGameFileIsInside() {
        val a = rule.activity.assets; assumeTrue("POUR_ROAST 없이 빌드함", RoastingLabActivity.ready(rule.activity))
        val html = a.open("roasting/index.html").bufferedReader().readText()
        val files = Regex("<script src=\"([^\"]+)\"").findAll(html).map { it.groupValues[1] }.toList()
        assertEquals(11, files.size); files.forEach { f -> a.open("roasting/$f").use { assertTrue(f, it.read() >= 0) } }
        assertFalse("바깥 주소", Regex("(src|href)=\"https?://").containsMatchIn(html))
    }
}
