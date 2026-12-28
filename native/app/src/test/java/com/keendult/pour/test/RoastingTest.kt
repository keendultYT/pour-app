package com.keendult.pour.test

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.toJson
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
        assertEquals(16, files.size); files.forEach { f -> a.open("roasting/$f").use { assertTrue(f, it.read() >= 0) } }
        assertFalse("바깥 주소", Regex("(src|href)=\"https?://").containsMatchIn(html))
        // 핸드드립은 따로 뜨는 화면
        val drip = a.open("roasting/drip.html").bufferedReader().readText()
        val more = Regex("<script src=\"([^\"]+)\"").findAll(drip).map { it.groupValues[1] }.toList()
        assertEquals(listOf("drip.js", "assets/title.js", "assets/art-drip.js"), more); more.forEach { f -> a.open("roasting/$f").use { assertTrue(f, it.read() >= 0) } }
        assertFalse("바깥 주소", Regex("(src|href)=\"https?://").containsMatchIn(drip))
    }

    @Test fun realRoastScreenIsInside() {
        val a = rule.activity.assets; assumeTrue("POUR_ROAST 없이 빌드함", RoastingLabActivity.ready(rule.activity))
        val html = a.open("roasting/real.html").bufferedReader().readText(); val files = Regex("<script src=\"([^\"]+)\"").findAll(html).map { it.groupValues[1] }.toList()
        assertEquals(listOf("config.js", "model.js", "beans.js", "plan.js", "kept.js", "real.js"), files); a.open("roasting/move.html").use { assertTrue(it.read() >= 0) }; files.forEach { f -> a.open("roasting/$f").use { assertTrue(f, it.read() >= 0) } }
        assertFalse("바깥 주소", Regex("(src|href)=\"https?://").containsMatchIn(html))
        val i = RoastingLabActivity.real(rule.activity, "b1"); assertEquals("b1", i.getStringExtra("bean"))
    }

    /** 연습용 로스터로 처음부터 끝까지: 화면이 하는 것과 같은 순서로 */
    @Test fun practiceRoastRunsToTheEnd() {
        val desk = (rule.activity.application as PourApp).roast; fun st(n: Int = 0) = org.json.JSONObject(desk.state(n))
        assertEquals("OFF", st().getString("link")); assertNotNull(desk.start("{}")); desk.connect(true); ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS); assertTrue(st().getBoolean("live")); assertTrue(st().getBoolean("demo"))
        assertNotNull("이상한 계획", desk.start("{}")); val curve = (0..300).map { 24 + 154 * (1 - Math.exp(-it / 110.0)) / (1 - Math.exp(-300 / 110.0)) }
        val plan = org.json.JSONObject().put("id", "r1").put("name", "구지").put("g", 100).put("curve", org.json.JSONArray(curve)).put("heat", org.json.JSONArray(List(300) { 65 })).put("fan", org.json.JSONArray(List(300) { 65 })).put("crack", 178).put("pace", 7).put("rise", 4)
            .put("spec", org.json.JSONObject("{cA:60,hA:.12,G:8,loss:.014,tau:20,kE:2.5,a:.2,fr:60,wpp:30,off:12,mix:.4}"))
        assertNull(desk.start(plan.toString())); assertNotNull("볶는 중에는 또 시작하지 않음", desk.start(plan.toString())); desk.close(); assertTrue("볶는 중에는 끊지 않음", st().getBoolean("live"))
        for (i in 0 until 200) { ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS); if (desk.pilot!!.phase == com.keendult.pour.test.roasting.RoastPilot.Phase.DROP) break }
        val run = st().getJSONObject("run"); assertEquals("DROP", run.getString("phase")); assertEquals("TARGET", run.getString("why")); assertEquals(0, run.getInt("heat")); assertEquals(100, run.getInt("fan"))
        assertEquals(run.getInt("n") - 100, st(100).getJSONObject("run").getJSONArray("rows").length()); desk.pilot!!.dropped()
        for (i in 0 until 120) { ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS); if (!desk.roasting) break }
        assertFalse(desk.roasting); desk.clear(); assertTrue(st().isNull("run")); desk.close(); assertEquals("OFF", st().getString("link"))
    }

    @Test fun roastGoesOnTheShelfAndIntoOneCupping() {
        val app = rule.activity.application as PourApp; kotlinx.coroutines.runBlocking { app.shelf.load() }
        val put = { id: String, g: Double -> com.keendult.pour.test.roasting.shelve(app.shelf, org.json.JSONObject().put("id", id).put("name", "구지 $id").put("process", "내추럴").put("level", "약").put("at", System.currentTimeMillis()).put("g", g).toString()) }
        put("rst1", 0.0); put("rst2", 86.0); var b = app.shelf.bean("rst1")!!; assertEquals(0.0, b.left, 0.0); put("rst1", 87.5); b = app.shelf.bean("rst1")!!; assertEquals(87.5, b.left, .01); assertEquals("직접 볶음", b.roaster); assertEquals("약", b.level)
        app.shelf.edit("rst2") { it.copy(left = 56.0) }; put("rst2", 88.0); assertEquals("마신 만큼은 그대로", 58.0, app.shelf.bean("rst2")!!.left, .01)
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[CuppingViewModel::class.java]; pass(1.0); assertTrue(vm.line(listOf("rst1", "없음", "rst2"))); assertEquals(listOf("rst1", "rst2"), vm.now!!.samples.map { it.beanId })
        val cup = com.keendult.pour.test.data.Cupping("c1", 5, pro = false, samples = listOf(com.keendult.pour.test.data.Sample("가", "rst1", like = "bad"), com.keendult.pour.test.data.Sample("나", "rst2", like = "good")))
        val o = com.keendult.pour.test.roasting.tasted(org.json.JSONObject().put("cuppings", org.json.JSONArray().put(cup.toJson())), setOf("rst1", "rst2"))
        assertEquals("bad", o.getJSONObject("rst1").getString("like")); assertEquals(1, o.getJSONObject("rst2").getInt("place")); app.shelf.removeBean("rst1"); app.shelf.removeBean("rst2")
    }

    @Test fun myBeansGoToTheGame() {
        val l = listOf(com.keendult.pour.test.data.Bean("a", "케냐 \"AA\"", notes = "자몽, 흑설탕", process = "워시드", level = "약중", left = 45.0), com.keendult.pour.test.data.Bean("b", "다 마신 원두"), com.keendult.pour.test.data.Bean(com.keendult.pour.test.data.SAMPLE, "연습용", left = 10.0), com.keendult.pour.test.data.Bean("c", "이름만", left = 5.0))
        val o = org.json.JSONArray(com.keendult.pour.test.roasting.gameBeans(l))
        assertEquals(2, o.length()); assertEquals("케냐 \"AA\"", o.getJSONObject(0).getString("name")); assertEquals("약중", o.getJSONObject(0).getString("level")); assertEquals("", o.getJSONObject(1).getString("level"))
    }
}
