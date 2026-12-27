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
        assertEquals(15, files.size); files.forEach { f -> a.open("roasting/$f").use { assertTrue(f, it.read() >= 0) } }
        assertFalse("바깥 주소", Regex("(src|href)=\"https?://").containsMatchIn(html))
        // 핸드드립은 따로 뜨는 화면
        val drip = a.open("roasting/drip.html").bufferedReader().readText()
        val more = Regex("<script src=\"([^\"]+)\"").findAll(drip).map { it.groupValues[1] }.toList()
        assertEquals(listOf("drip.js", "assets/title.js", "assets/art-drip.js"), more); more.forEach { f -> a.open("roasting/$f").use { assertTrue(f, it.read() >= 0) } }
        assertFalse("바깥 주소", Regex("(src|href)=\"https?://").containsMatchIn(drip))
    }

    @Test fun myBeansGoToTheGame() {
        val l = listOf(com.keendult.pour.test.data.Bean("a", "케냐 \"AA\"", notes = "자몽, 흑설탕", process = "워시드", level = "약중", left = 45.0), com.keendult.pour.test.data.Bean("b", "다 마신 원두"), com.keendult.pour.test.data.Bean(com.keendult.pour.test.data.SAMPLE, "연습용", left = 10.0), com.keendult.pour.test.data.Bean("c", "이름만", left = 5.0))
        val o = org.json.JSONArray(com.keendult.pour.test.roasting.gameBeans(l))
        assertEquals(2, o.length()); assertEquals("케냐 \"AA\"", o.getJSONObject(0).getString("name")); assertEquals("약중", o.getJSONObject(0).getString("level")); assertEquals("", o.getJSONObject(1).getString("level"))
    }
}
