package com.keendult.pour.test

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import com.keendult.pour.test.ui.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class BrewChartTest {
    @get:Rule val rule = createComposeRule()
    private fun rec(id: String, tds: Double? = null, day: Long = 0, name: String = "테츠 10푸어", more: JSONObject.() -> Unit = {}) =
        Record(id, 1_766_400_000_000 + day * 86_400_000, name, 214.0, 300.0, 20.0, "dripper", emptyList(), JSONObject().apply { tds?.let { put("tds", it) }; more() }.toString())
    private fun model(l: List<Record>) = TdsModel(l, { null }, { null })
    private fun est(r: Record, l: List<Record> = emptyList()) = model(l).est(model(l).of(r), r.id)!!

    @Test fun spots() {
        val r = rec("a"); val e = est(r); val s = r.spot(e); assertEquals(e.tds, s.tds, 1e-9); assertEquals(16.7, s.ey, .1)
        val m = rec("b", 1.42); val at = m.spot(est(m)); assertEquals(1.42, at.tds, 1e-9); assertEquals(18.46, at.ey, .01)
        val (fine, hot, bean, water) = m.moves(at).map { it.to }
        for (q in listOf(fine, hot)) { assertTrue(q.ey > at.ey); assertEquals("비율선 위에서만 움직임", at.ey / at.tds, q.ey / q.tds, 1e-9) }
        assertTrue(bean.tds > at.tds && bean.ey < at.ey); assertTrue(water.tds < at.tds && water.ey > at.ey)
        // 원두를 1g 늘린 자리는 21g으로 내린 예상과 같음
        val b = r.moves(s)[2].to; val q = est(r.copy(dose = 21.0)); assertEquals(q.tds, b.tds, 1e-6); assertEquals(q.ey, b.ey, 1e-6)
        val w = r.moves(s)[3].to; val q2 = est(r.copy(water = 330.0)); assertEquals(q2.tds, w.tds, 1e-6)
        assertEquals("한두 단계 굵게", m.moves(Spot(23.0, 1.4))[0].name); assertTrue(m.moves(Spot(23.0, 1.4))[0].to.ey < 23)
        assertTrue(rec("c").copy(dose = null).moves(s).isEmpty())
    }
    @Test fun words() {
        fun a(t: Double, e: Double = 20.0) = Spot(e, t).words(emptyList())
        assertEquals("두 기준보다 연해요", a(1.10).first); assertEquals("북미 기준엔 알맞고 유럽 기준엔 연해요", a(1.20).first); assertEquals("두 기준에 모두 알맞아요", a(1.35).first)
        assertEquals("북미 기준엔 진하고 유럽 기준엔 알맞아요", a(1.42).first); assertEquals("두 기준보다 진해요", a(1.6).first)
        assertTrue("덜" in a(1.3, 17.0).second); assertTrue("많이" in a(1.3, 23.0).second)
        assertTrue("지난 2잔 평균보다 0.10 진해요" in Spot(20.0, 1.4).words(listOf(Spot(18.0, 1.25), Spot(18.0, 1.35))).second); assertTrue("비슷" in Spot(20.0, 1.4).words(listOf(Spot(18.0, 1.41))).second)
    }

    private fun shot(name: String, q: String, r: Record, all: List<Record> = emptyList(), font: Float = 1f, dark: Boolean = false, tap: String? = null) {
        RuntimeEnvironment.setQualifiers("$q-xhdpi"); RuntimeEnvironment.setFontScale(font); rule.mainClock.autoAdvance = false
        val past = all.map { it.spot(est(it, all)) }; var edit = 0
        rule.setContent { PourTheme(dark) { Column(Modifier.background(pour.bg).verticalScroll(rememberScrollState()).padding(12.dp)) { TdsBox(r, est(r, all), past) { edit++ } } } }
        rule.mainClock.advanceTimeBy(500)
        if (tap != null) { rule.onNodeWithText(tap).performScrollTo().performClick(); rule.mainClock.advanceTimeBy(1500); rule.onNodeWithText(tap).assertIsSelected() }
        val b = rule.onNode(hasText("TDS 측정값 적기") or hasText("측정값 고치기")); b.performScrollTo().performClick(); assertEquals(1, edit)
        rule.onNodeWithContentDescription("추출 차트", substring = true).performScrollTo(); rule.mainClock.advanceTimeBy(500)
        rule.onRoot().captureRoboImage("build/shots/chart_$name.png")
    }
    private val three = listOf(rec("1", 1.27, 1), rec("2", 1.33, 2), rec("3", 1.38, 3))
    @Test fun before() = shot("before", "w412dp-h915dp-port", rec("a"), tap = whole("원두 1g 늘리기"))
    @Test fun after() = shot("after", "w412dp-h915dp-port", rec("a", 1.42, 5), three, tap = whole("물 30g 늘리기"))
    @Test fun dark() = shot("dark", "w360dp-h800dp-port", rec("a", 1.42, 5), three, dark = true)
    @Test fun big() = shot("big", "w320dp-h1100dp-port", rec("a"), font = 1.5f)
    @Test fun wide() = shot("wide", "w800dp-h600dp-land", rec("a", 1.42, 5), three, tap = whole("한두 단계 곱게"))
    @Test fun strong() = shot("strong", "w412dp-h915dp-port", rec("a", 2.6, 5) { put("bev", JSONObject().put("g", 150)) })

    /** 기록 화면에서 같은 레시피의 앞선 측정만 점으로 */
    @Test fun inRecord() {
        RuntimeEnvironment.setQualifiers("w412dp-h915dp-port-xhdpi"); val r = rec("a", 1.42, 5); val all = three + r + rec("x", 1.9, 2, "다른 레시피") + rec("y", 1.9, 9)
        val m = model(all); rule.mainClock.autoAdvance = false
        rule.setContent { PourTheme(true) { RecordDetail(r, true, {}, {}, acts = RecordActs(all, change = { _, _ -> }, est = { h -> m.est(m.of(h), h.id) })) } }
        rule.mainClock.advanceTimeBy(1000); rule.mainClock.autoAdvance = true; rule.onNodeWithText(whole("커피는 알맞게 우러났어요. 지난 3잔 평균보다 0.09 진해요.")).performScrollTo().assertIsDisplayed()
        rule.mainClock.advanceTimeBy(500); rule.onRoot().captureRoboImage("build/shots/chart_record.png")
    }
}
