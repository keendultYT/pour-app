package com.keendult.pour.test

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** 지어낸 다른 자료: 저장소에는 진짜 값을 두지 않음 */
internal const val SITES = """[{"name":"1Zpresso K-Ultra","unit":"","step":0.2,"from":"시험 자료 가","lo":6,"hi":7,"at":6.4},{"name":"시험 그라인더 A1","unit":"","step":0.2,"tail":".0","from":"시험 자료 나","lo":1.2,"hi":2.0,"at":1.6}]"""

/** 시작 분쇄도: 자료 합치기, 맛을 보고 한 칸씩, 다이얼 창 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class StartTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @Before fun own() = Mills.more(SITES)
    @After fun back() = Mills.more(null)
    private fun pass(sec: Double) { repeat((sec * 20).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(50) } }
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private fun shown(s: String) = rule.onAllNodes(hasText(s, substring = true) or hasContentDescription(s, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun shot(n: String) = rule.onRoot().captureRoboImage("build/shots/start_$n.png")
    private fun tap(s: String) { rule.onAllNodes((hasText(s, substring = true) or hasContentDescription(s, substring = true)) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(.6) }
    private val r = Recipe("t", "보통 레시피", "", "", "V60", 15.0, "92℃", "", "", 140.0, 160.0, listOf(Pour("뜸", 45.0, 0.0), Pour("끝", 240.0, 80.0)))
    private fun rec(id: String, g: String, set: String, acid: String?, t: Long, bean: String = "b1", name: String = "보통 레시피") = Record(id, t, name, 150.0, 240.0, 15.0, "", emptyList()).with { put("grinder", g); put("setting", set); put("beanId", bean); put("endMin", 140); put("endMax", 160); }.let { if (acid == null) it else it.taste("acid", acid) }

    @Test fun table() {
        val k = Mills.find("1zpresso k ultra")!!; assertEquals(listOf("시험 자료 가", MAKER), k.starts.map { it.from }); assertEquals("6~7", k.span(k.starts[0])); assertEquals("8~9", k.span(k.starts[1]))
        val a = Mills.find("시험 그라인더 A1")!!; assertEquals("1.6.0", a.text(1.6)); assertEquals(1.8, a.move(1.6, 1), 0.0); assertEquals("2.0.0", a.text(2.0))
        assertNull(Mills.find("없는 그라인더")); assertNull(Mills.find("")); assertEquals("18~35클릭", Mills.find("코만단테C40")!!.let { it.span(it.starts[0]) })
        for (m in Mills.all) for (s in m.starts) { assertTrue(m.name, s.lo <= s.at && s.at <= s.hi && m.low <= s.lo && m.high >= s.hi && m.fits(s.at)); assertTrue(m.name, m.brand.isNotEmpty() && m.brand != m.name) }
        Mills.more(null); assertTrue(Mills.all.all { m -> m.starts.all { it.from == MAKER } }); assertNull(Mills.find("시험 그라인더 A1"))
    }
    @Test fun taste() {
        val m = Mills.find("코만단테 C40")!!; val c = "코만단테 C40"
        assertEquals("26", startRec(m, r, null, null, emptyList())!!.set)
        // 아직 좋았던 적이 없으면 시면 한 칸 곱게, 쓰면 한 칸 굵게. 결과 화면과 다음 준비가 같은 말
        val a = rec("a", c, "26", "sour", 1); assertEquals("다음엔 25 (한 단계 곱게)", a.nextText(listOf(a))); assertEquals("25", a.nextSetting(listOf(a))); assertEquals("25", grindRec(r, c, "b1", listOf(a)).set); assertEquals("25", startRec(m, r, "b2", null, listOf(a))!!.set)
        val b = rec("b", c, "26", "bitter", 2); assertEquals("27", startRec(m, r, "b2", null, listOf(b))!!.set)
        // 좋았던 설정을 찾으면 그것부터, 그 뒤로는 분쇄도 대신 온도로
        val g = rec("g", c, "25", "bal", 3); assertEquals("25", startRec(m, r, "b2", null, listOf(a, g))!!.set); val d = rec("d", c, "25", "sour", 4); assertTrue(d.nextText(listOf(a, g, d)).startsWith("분쇄도는 그대로")); assertEquals("25", d.nextSetting(listOf(a, g, d)))
        // 숫자 하나가 여러 클릭인 다이얼은 한 칸이 1이 아님. 클릭 수로 적었으면 예전처럼 1씩
        val k = rec("k", "1Zpresso K-Ultra", "6.4", "sour", 1); assertEquals("6.2", k.nextSetting(listOf(k))); val q = rec("q", "1Zpresso K-Ultra", "84", "sour", 1); assertEquals("84", q.nextSetting(listOf(q)))
        val x = rec("x", "시험 그라인더 A1", "1.6.0", "bitter", 1); assertEquals("1.8.0", x.nextSetting(listOf(x)))
        // 모르는 그라인더는 그대로, 다른 굵기를 쓰는 레시피에서는 말하지 않음
        val o = rec("o", "코만단테", "24", "sour", 1); assertEquals("24", o.nextSetting(listOf(o))); assertNull(startRec(m, r.copy(grindNote = "상당히 굵게"), null, null, emptyList())); assertNull(startRec(m, r.copy(raw = """{"grindUm":{"min":1400,"max":1600}}"""), null, null, emptyList())); assertNull(startRec(m, r, "b", GrindRec("21"), emptyList()))
    }
    @Test fun dial() {
        pass(1.0); val br = of<BrewViewModel>(); val rc = of<RecipeViewModel>(); for (i in 0..100) { if (rc.book.all.isNotEmpty()) break; pass(.1); Thread.sleep(10) }
        br.start(rc.book.all.first { it.grindNote.isEmpty() && it.grindUm == null || it.name.contains("랜스") }); pass(1.0); shot("prep"); br.startAt(null); pass(1.0); assertTrue(shown("어떤 그라인더를 쓰나요?")); shot("pick")
        tap("1Zpresso K-Ultra"); pass(1.5); assertTrue(shown("6.4부터 시작해요")); assertTrue(shown("시험 자료 가")); assertTrue(shown(MAKER)); shot("two")
        tap(MAKER); pass(1.0); assertTrue(shown("8.4부터 시작해요")); tap("한 칸 굵게"); assertTrue(shown("8.6도 괜찮아요")); repeat(3) { tap("한 칸 굵게") }; assertTrue(shown("굵어요")); shot("coarse")
        tap("부터 시작"); pass(.5); assertNull(br.mill); assertEquals("1Zpresso K-Ultra", br.setup.grinder); assertEquals("9.2", br.setup.setting); shot("set")
        // 다시 열면 적어 둔 숫자를 짚고, 목록에 없으면 직접 적기로
        br.startAt(); pass(1.0); assertTrue(shown("분쇄도 9.2")); tap("그라인더 바꾸기"); tap("내 그라인더가 없어요"); assertNull(br.mill); assertTrue(br.write); br.close(); pass(.5)
    }
}
