package com.keendult.pour.test

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.ScaleState
import com.keendult.pour.test.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 저울 칩: 통통 튀다가 글자로 멈추고, 연결되면 폭이 한 번에 안 바뀜 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w240dp-h80dp-xxhdpi")
class ChipTest {
    @get:Rule val rule = createComposeRule()
    private fun wide() = rule.onNodeWithTag("chip").fetchSemanticsNode().size.width / 3f
    private fun pic(n: String) = rule.onRoot().captureRoboImage("build/shots/chip_$n.png")

    @Test fun callsThenConnects() {
        rule.mainClock.autoAdvance = false; var s by mutableStateOf(ScaleState())
        rule.setContent { PourTheme(false) { Box(Modifier.fillMaxSize().background(pour.bg).padding(16.dp), Alignment.CenterEnd) { ScaleChip(s, {}, Modifier.testTag("chip").widthIn(max = 190.dp), call = true) } } }
        val w = wide(); assertTrue("$w", w in 87f..92f); var at = 0L
        for (ms in listOf(420L, 560L, 760L, 1500L, 2400L, 3600L + 560, 12000L)) { rule.mainClock.advanceTimeBy(ms - at); at = ms; pic("a$ms"); assertEquals("움직여도 크기는 그대로", w, wide(), .5f) }
        s = ScaleState(Link.ON, "Basic 3 Link", battery = 82); val l = mutableListOf<Float>()
        for (i in 1..12) { rule.mainClock.advanceTimeBy(64); l += wide(); if (i in listOf(1, 2, 3, 5, 8, 12)) pic("b${i * 64}") }
        assertTrue("한 번에 바뀜 $l", l.count { it > w + 3 && it < l.last() - 3 } >= 2); rule.onNodeWithText("Basic 3 Link · 82%").assertExists()
    }

    @Test fun hopEndsAsText() { for (p in listOf(0f, .5f, .8f, 1f)) { val h = Hop(p); assertEquals(1f, h.text, .01f); assertEquals(0f, h.icon, .01f) }; assertEquals(1f, Hop(.14f).up, .02f); assertEquals(1f, Hop(.2f).icon, .01f) }
}
