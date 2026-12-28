package com.keendult.pour.test

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.Book
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Finished
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.ScaleState
import com.keendult.pour.test.ui.LocalEst
import com.keendult.pour.test.ui.RecordActs
import com.keendult.pour.test.ui.ScalePanel
import com.keendult.pour.test.ui.BottomPanel
import com.keendult.pour.test.ui.CupCheckView
import com.keendult.pour.test.ui.PickMore
import com.keendult.pour.test.ui.Hinge
import com.keendult.pour.test.ui.PourTheme
import com.keendult.pour.test.ui.RecipeDetail
import com.keendult.pour.test.ui.RecipePanels
import com.keendult.pour.test.ui.RecordDetail
import com.keendult.pour.test.ui.ResultPanel
import com.keendult.pour.test.ui.ScaleActions
import com.keendult.pour.test.ui.ScaleScreen
import com.keendult.pour.test.ui.pour
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** 레시피북과 추출 안내 화면 사진 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class RecipeShotTest {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<PourApp>()
    private val lib = Book.library(app)
    private val lance = lib.first { it.name.startsWith("랜스 더블블룸") }
    private val sugar = lib.first { it.name.startsWith("정인성 슈가드립") }

    private fun shot(name: String, q: String, font: Float = 1f, dark: Boolean = true, f: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("$q-xhdpi"); RuntimeEnvironment.setFontScale(font)
        rule.mainClock.autoAdvance = false
        rule.setContent { PourTheme(dark) { Box(Modifier.fillMaxSize().background(pour.bg)) { f() } } }
        rule.mainClock.advanceTimeBy(4500)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    private fun vm(f: RecipeViewModel.() -> Unit = {}) = RecipeViewModel(app).also { v ->
        for (i in 0..300) { if (v.ready) break; Thread.sleep(10); ShadowLooper.idleMainLooper() }
        check(v.ready); v.f()
    }
    /** [until]이 맞을 때까지 체험 저울로 내린 상태 */
    private fun brew(r: Recipe, until: (Brew) -> Boolean): ScaleUi {
        val b = Brew(r); var t = 0.0; var zero = 0.0
        fun go(f: (Double) -> Double, stop: () -> Boolean) { val a = t; while (!stop() && t - a < 900) { t += .05; b.tick(t, f(t - a) - zero, true, Math.floor(t * 10) / 10) } }
        go({ Brew.demoDose(r, it) }) { until(b) || t > 7 }
        if (!until(b)) { b.tare(r.dose, true); go({ Brew.demo(b.recipe, it) }) { until(b) } }
        return ScaleUi(true, b.shownWeight, b.flowShown, b.time(), b.active, b.phase == Phase.PREP || b.phase == Phase.READY, samples = b.shownSamples, finished = b.finished, recipe = b.recipe, guide = b.guide(true), canTare = b.canTare)
    }
    private val on = ScaleState(Link.ON, "Basic 3 Link", 82)
    @Composable private fun scale(ui: ScaleUi, h: Hinge? = null) = Shell(0, {}) { ScaleScreen(ui, on, { ui.seconds }, ScaleActions(), h) }
    private val pouring: (Brew) -> Boolean = { it.phase == Phase.POUR && it.time() > 60 && it.guide(true).sub.endsWith("더") && it.weight > 100 }
    private val waiting: (Brew) -> Boolean = { it.phase == Phase.WAIT && it.time() > 25 && it.guide(true).hint.startsWith("기다") }

    @Test fun prep() = brew(lance) { it.dosed && it.weight > 14.9 }.let { shot("b_prep", "w412dp-h892dp-port") { scale(it) } }
    @Test fun pourSmall() = brew(lance, pouring).let { shot("b_pour_small", "w360dp-h640dp-port") { scale(it) } }
    @Test fun ready() = brew(lance) { it.phase == Phase.READY }.let { shot("b_ready", "w412dp-h892dp-port", dark = false) { scale(it) } }
    @Test fun pour1() = brew(lance, pouring).let { shot("b_pour", "w412dp-h892dp-port") { scale(it) } }
    @Test fun wait1() = brew(lance, waiting).let { shot("b_wait_small", "w360dp-h640dp-port", dark = false) { scale(it) } }
    @Test fun waitBig() = brew(lib[0], waiting).let { shot("b_wait_bigfont", "w360dp-h740dp-port", 1.5f) { scale(it) } }
    @Test fun draw() = brew(lance) { it.phase == Phase.DRAW && it.time() > 100 }.let { shot("b_draw_fold", "w841dp-h701dp-land") { scale(it) } }
    @Test fun tabletop() = brew(lance, pouring).let { shot("b_tabletop", "w701dp-h841dp-port") { scale(it, Hinge(830f, 850f)) } }
    @Test fun land() = brew(lance, pouring).let { shot("b_land", "w892dp-h412dp-land") { scale(it) } }
    @Test fun tablet() = brew(lance, pouring).let { shot("b_tablet", "w1280dp-h800dp-land", dark = false) { scale(it) } }
    @Test fun split() = brew(lance, pouring).let { shot("b_split", "w412dp-h420dp-port") { scale(it) } }
    @Test fun bypass() = brew(sugar) { it.phase == Phase.BYPASS && it.shownWeight > 60 }.let { shot("b_bypass", "w412dp-h892dp-port") { scale(it) } }

    private fun done(r: Recipe): Finished = brew(r) { it.finished != null }.finished!!
    @Test fun result() = done(lib[0].of(15.0)).let { shot("b_result", "w412dp-h892dp-port") { ResultPanel(it, onSave = {}, onDiscard = {}) } }
    @Test fun record() = done(sugar).toRecord(1_766_400_000_000, 20.0).let { shot("b_record", "w360dp-h740dp-port", dark = false) { RecordDetail(it, true, {}, {}) } }

    @Test fun list() = vm().let { shot("r_list", "w412dp-h892dp-port") { Shell(1, {}) { RecipeTab(it, emptyList()) {} } } }
    @Test fun listDose() = vm { dose = 18.0; drip = "오리가미" }.let { shot("r_list_dose", "w360dp-h740dp-port", dark = false) { Shell(1, {}) { RecipeTab(it, emptyList()) {} } } }
    @Test fun listBig() = vm { search = "아이스" }.let { shot("r_list_bigfont", "w360dp-h740dp-port", 1.5f) { Shell(1, {}) { RecipeTab(it, emptyList()) {} } } }
    @Test fun listWide() = vm().let { shot("r_wide", "w841dp-h701dp-land") { Shell(1, {}) { RecipeTab(it, emptyList()) {} } } }
    @Test fun detail() = vm { dose = 20.0 }.let { v -> shot("r_detail", "w412dp-h892dp-port") { RecipeDetail(v, lance, listOf(done(lance).toRecord(1, 15.0)), true, {}) {} } }
    @Test fun detailLight() = vm().let { v -> shot("r_detail_light", "w360dp-h740dp-port", dark = false) { RecipeDetail(v, sugar, emptyList(), true, {}) {} } }
    private fun panel(n: String, s: RecipeSheet, dark: Boolean = true, font: Float = 1f) = vm { sheet = s }.let { v -> shot(n, "w412dp-h892dp-port", font, dark) { RecipePanels(v) {} } }
    @Test fun pick() = panel("r_pick", RecipeSheet.Pick)
    @Test fun drippers() = panel("r_drip", RecipeSheet.Drippers, false)
    @Test fun ratio() = panel("r_ratio", RecipeSheet.Ratio)
    @Test fun ratioBig() = panel("r_ratio_big", RecipeSheet.Ratio, false, 1.5f)
    @Test fun form() = panel("r_form", RecipeSheet.Form(lance, true), false)
    @Test fun formNew() = panel("r_form_new", RecipeSheet.Form(null, false))
    @Test fun spin() = panel("r_spin", RecipeSheet.Spin(lib))

    // ---------- 레시피북에서 내리기 ----------
    private fun go(name: String, q: String, r: Recipe = lance, font: Float = 1f, dark: Boolean = true, demo: Boolean = true, h: Hinge? = null, fill: BrewViewModel.() -> Unit = {}, bs: List<com.keendult.pour.test.data.Bean> = emptyList(), until: (BrewViewModel) -> Boolean) {
        val v = BrewViewModel(app); if (demo) app.scale.startDemo(); v.start(r); v.fill()
        for (i in 0..9000) { if (until(v)) break; ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS) }
        check(until(v)) { "$name ${v.prepUi} ${v.ui?.guide}" }
        val book = Book(lib); val recs = app.records.list.value
        val m = v.model(book)
        shot(name, q, font, dark) {
            com.keendult.pour.test.ui.BrewScreen(v, book, app.scale.state.collectAsState().value, bs, emptyList(), recs, com.keendult.pour.test.ui.BrewPicks(), h) { RecordDetail(it, false, {}, {}, acts = com.keendult.pour.test.ui.RecordActs(recs, { _, _ -> }, {}, { x -> m.est(m.of(x), x.id) }, app.flavors), fresh = true) }
        }
        v.close(); app.scale.disconnect()
    }
    private val shelfBeans = listOf(com.keendult.pour.test.data.Bean("b1", "에티오피아 예가체프 첼베사 G1 내추럴", "로스터리", "자스민 · 복숭아 · 홍차", level = "약", roast = System.currentTimeMillis() - 12 * 86_400_000L, total = 200.0, left = 82.0), com.keendult.pour.test.data.Bean("b2", "콜롬비아 핑크버번", roast = System.currentTimeMillis() - 20 * 86_400_000L, total = 200.0, left = 140.0))
    @Test fun n1() = go("n_none", P, dark = false, bs = shelfBeans, until = beans)
    @Test fun n2() = go("n_none_rinse", "w360dp-h740dp-port", until = rinse)
    @Test fun n3() = go("n_bean", "w360dp-h740dp-port", dark = false, bs = shelfBeans, fill = { pickBean("b1", 0); grind("코만단테 C40", "24") }, until = beans)
    @Test fun n4() = go("n_bean_dose", P, dark = false, bs = shelfBeans, fill = { pickBean("b1", 0); grind("코만단테 C40", "24") }, until = dose)
    @Test fun n5() = go("n_goal", "w360dp-h780dp-port", dark = false, bs = shelfBeans, fill = { pickBean("b1", 0); temp(92.0) }) { v -> v.prepUi.let { it != null && it.bean != null && it.key == com.keendult.pour.test.scale.Prep.Key.BEANS }.also { if (it) v.goal(13.0) } }
    private fun pop(name: String, q: String, none: Boolean, dark: Boolean, font: Float = 1f) {
        val v = BrewViewModel(app); app.scale.startDemo(); v.start(lance); if (!none) { v.pickBean("b1", 0); v.grind("코만단테 C40", "24") }
        for (i in 0..9000) { if (beans(v)) break; ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS) }
        RuntimeEnvironment.setQualifiers("$q-xhdpi"); RuntimeEnvironment.setFontScale(font); rule.mainClock.autoAdvance = false
        rule.setContent { PourTheme(dark) { Box(Modifier.fillMaxSize().background(pour.bg)) { com.keendult.pour.test.ui.BrewScreen(v, Book(lib), app.scale.state.collectAsState().value, shelfBeans, emptyList(), emptyList(), com.keendult.pour.test.ui.BrewPicks()) } } }
        rule.mainClock.advanceTimeBy(500); val t = if (none) "적기" else "코만단테 C40 24"
        rule.onNodeWithText(t, useUnmergedTree = true).performTouchInput { click(centerLeft + androidx.compose.ui.geometry.Offset(6f, 0f)) }   // 큰 글자에서는 줄 가운데에 아래로 화살표가 떠 있음
        rule.mainClock.advanceTimeBy(140); rule.onRoot().captureRoboImage("build/shots/${name}_a.png"); rule.mainClock.advanceTimeBy(1500); rule.onRoot().captureRoboImage("build/shots/${name}_b.png")
        rule.onNodeWithText("확인").performClick(); rule.mainClock.advanceTimeBy(150); rule.onRoot().captureRoboImage("build/shots/${name}_c.png"); v.close(); app.scale.disconnect()
    }
    /** 물 양은 레시피대로. 가루까지 넣고 1g 넘게 다르면 묻고, 고른 대로 붓기로 */
    private fun updose(yes: Boolean): Double {
        val v = BrewViewModel(app); app.scale.startDemo(); v.start(lance)
        fun until(w: String, f: () -> Boolean) { for (i in 0..9000) { if (f()) return; ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS) }; error(w) }
        v.goal(18.0); until("bean") { v.prepUi?.bean != null }; org.junit.Assert.assertEquals(null, v.askDose); org.junit.Assert.assertEquals(225.0, v.plan(v.prepUi!!.dose)!!.total, 0.0)
        until("ask") { v.askDose != null }; org.junit.Assert.assertEquals(18.0, v.askDose!!, .1); org.junit.Assert.assertTrue(v.prepUi!!.grounds != null)
        ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.SECONDS); org.junit.Assert.assertEquals(null, v.ui)   // 정하기 전에는 붓기로 안 넘어감
        if (yes) { RuntimeEnvironment.setQualifiers("$P-xhdpi"); rule.mainClock.autoAdvance = false
            rule.setContent { PourTheme(false) { Box(Modifier.fillMaxSize().background(pour.bg)) { com.keendult.pour.test.ui.BrewScreen(v, Book(lib), app.scale.state.collectAsState().value, shelfBeans, emptyList(), emptyList(), com.keendult.pour.test.ui.BrewPicks()) } } }
            rule.mainClock.advanceTimeBy(800); com.github.takahirom.roborazzi.captureScreenRoboImage("build/shots/n_ask.png"); rule.onNodeWithText("비율에 맞춰 270g").performClick() } else v.ratio(false)
        until("pour") { v.ui != null }; val t = v.ui!!.recipe!!; org.junit.Assert.assertEquals(18.0, t.dose, .1); v.close(); app.scale.disconnect(); return t.total
    }
    @Test fun askKeepsWater() = org.junit.Assert.assertEquals(225.0, updose(false), 0.0)
    @Test fun askScalesWater() = org.junit.Assert.assertEquals(270.0, updose(true), 2.0)
    @Test fun p1() = pop("p_pop", P, false, false)
    @Test fun p2() = pop("p_pop_none", "w360dp-h740dp-port", true, true)
    @Test fun p3() = pop("p_pop_big", "w360dp-h740dp-port", false, false, 1.5f)
    private fun page(name: String, r: Recipe, i: Int, q: String = P, dark: Boolean = false, font: Float = 1f) {
        RuntimeEnvironment.setQualifiers("$q-xhdpi"); RuntimeEnvironment.setFontScale(font); rule.mainClock.autoAdvance = false
        rule.setContent { PourTheme(dark) { com.keendult.pour.test.ui.BookScreen(r, emptyList(), {}) { _, _, _, _, _ -> } } }
        rule.mainClock.advanceTimeBy(300); repeat(i) { rule.onNodeWithText("다음").performClick(); rule.mainClock.advanceTimeBy(1500) }
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    @Test fun k1() = page("k_first", lance, 0)
    @Test fun k2() = page("k_pour", lance, 2, "w360dp-h640dp-port", true)
    @Test fun k3() = page("k_ten", lib.maxBy { it.pours.size }, 4, "w360dp-h740dp-port", font = 1.5f)
    @Test fun k4() = page("k_wait", sugar, sugar.pours.size + 1)
    @Test fun k5() = page("k_tablet", lance, 1, "w1280dp-h800dp-land")
    @Test fun detailOff() = vm().let { v -> shot("r_detail_off", P, dark = false) { RecipeDetail(v, lance, emptyList(), true, {}, false) {} } }
    @Test fun detailTen() = vm().let { v -> shot("r_detail_ten", "w360dp-h740dp-port", 1.5f) { RecipeDetail(v, lib.maxBy { it.pours.size }, emptyList(), true, {}) {} } }
    private val P = "w412dp-h892dp-port"
    private fun at(k: com.keendult.pour.test.scale.Prep.Key, w: Double = -1.0): (BrewViewModel) -> Boolean = { v -> v.prepUi.let { it != null && it.key == k && it.alive && it.weight > w } }
    private val setup: BrewViewModel.() -> Unit = { grind("코만단테 C40", "24"); temp(93.0) }
    private val beans = at(com.keendult.pour.test.scale.Prep.Key.BEANS, 9.0); private val dose = at(com.keendult.pour.test.scale.Prep.Key.DOSE, 9.0)
    private val rinse = at(com.keendult.pour.test.scale.Prep.Key.RINSE, 30.0)
    private fun phase(p: Phase, t: Double = 0.0): (BrewViewModel) -> Boolean = { v -> v.ui.let { it?.guide?.phase == p && it.seconds >= t } }
    @Test fun c1() = go("c_beans", P, fill = setup, until = beans)
    @Test fun c2() = go("c_beans_off", "w360dp-h640dp-port", dark = false, demo = false) { it.prepUi != null }
    @Test fun c3() = go("c_beans_big", "w360dp-h740dp-port", font = 1.5f, fill = setup, until = beans)
    @Test fun c4() = go("c_beans_tablet", "w1280dp-h800dp-land", dark = false, fill = setup, until = beans)
    @Test fun c5() = go("c_beans_land", "w892dp-h412dp-land", fill = setup, until = beans)
    @Test fun c6() = go("c_rinse", P, dark = false, until = rinse)
    @Test fun c7() = go("c_dose_fold", "w841dp-h701dp-land", until = dose)
    @Test fun c8() = go("c_dose_small", "w360dp-h640dp-port", until = dose)
    @Test fun d1() = go("d_ready", P, until = phase(Phase.READY))
    @Test fun d2() = go("d_pour", P, dark = false, until = phase(Phase.POUR, 60.0))
    @Test fun d3() = go("d_count", P) { (it.ui?.count ?: 0) in 1..3 }
    @Test fun d4() = go("d_wait_small", "w360dp-h640dp-port", until = phase(Phase.WAIT, 20.0))
    @Test fun d5() = go("d_wait_big", "w360dp-h740dp-port", font = 1.5f, dark = false, until = phase(Phase.WAIT, 20.0))
    @Test fun d6() = go("d_fold", "w841dp-h701dp-land", until = phase(Phase.POUR, 60.0))
    @Test fun d7() = go("d_tablet", "w1280dp-h800dp-land", dark = false, until = phase(Phase.DRAW, 60.0))
    @Test fun d8() = go("d_tabport", "w800dp-h1280dp-port", until = phase(Phase.POUR, 60.0))
    @Test fun d9() = go("d_land", "w892dp-h412dp-land", until = phase(Phase.POUR, 60.0))
    @Test fun da() = go("d_table", "w701dp-h841dp-port", h = Hinge(830f, 850f), until = phase(Phase.POUR, 60.0))
    @Test fun db() = go("d_split", "w412dp-h420dp-port", until = phase(Phase.POUR, 60.0))
    @Test fun e1() = go("e_result", "w412dp-h2000dp-port", fill = setup) { v -> v.result != null && app.records.list.value.any { it.id == v.result } }
    @Test fun e2() = go("e_result_small", "w360dp-h740dp-port", dark = false, font = 1.3f, fill = setup) { v -> v.result != null && app.records.list.value.any { it.id == v.result } }
    @Test fun e3() = go("e_result_wide", "w1280dp-h800dp-land", fill = setup) { v -> v.result != null && app.records.list.value.any { it.id == v.result } }

    // ---------- 저울 둘 ----------
    private val both = on.copy(mug = ScaleState(com.keendult.pour.test.scale.Link.ON, "Bookoo", 64))
    private fun duo(r: Recipe, band: Pair<Double, Double>? = null, until: (Brew) -> Boolean): ScaleUi {
        val b = Brew(r, coffee = band); var t = 0.0; val fl = com.keendult.pour.test.scale.Flow(); var cup = 0.0; var peak = 0.0
        fun go(z: Double, f: (Double) -> Double, stop: () -> Boolean) { val a = t; while (!stop() && t - a < 900) { t += .05; val w = f(t - a); if (z > 0) { peak = maxOf(peak, w); cup += maxOf(0.0, peak - r.dose * 2 - cup) * .0045 }; fl.tick(t, .05, t, cup); b.tick(t, w, true, Math.floor(t * 10) / 10, com.keendult.pour.test.scale.CupNow(cup, fl.value)) } }
        go(0.0, { Brew.demoDose(r, it) }) { t > 7 }; b.tare(r.dose, true); go(1.0, { Brew.demo(b.recipe, it) }) { until(b) }
        return ScaleUi(true, b.shownWeight, b.flowShown, b.time(), b.active, !b.active && b.phase != Phase.DONE, samples = b.shownSamples, finished = b.finished, recipe = b.recipe, guide = b.guide(true), canTare = b.canTare, dual = b.dualUi(com.keendult.pour.test.scale.CupNow(cup, fl.value)))
    }
    private fun two(name: String, q: String, ui: ScaleUi, font: Float = 1f, dark: Boolean = true) = shot(name, q, font, dark) {
        androidx.compose.runtime.CompositionLocalProvider(LocalEst provides { c -> com.keendult.pour.test.data.TdsModel(emptyList(), { n -> lib.find { it.name == n } }, { null }).est(c) }) { Shell(0, {}) { ScaleScreen(ui, both, { ui.seconds }, ScaleActions(count = 12)) } }
    }
    private val late: (Brew) -> Boolean = { it.phase == Phase.POUR && it.time() > 60 && it.weight > 180 }
    @Test fun dual() = two("d_pour", "w412dp-h892dp-port", duo(lance, 180.0 to 180.0, late))
    @Test fun dualSmall() = two("d_small", "w360dp-h640dp-port", duo(lance, null, late), dark = false)
    @Test fun dualBig() = two("d_bigfont", "w360dp-h740dp-port", duo(lance, 180.0 to 200.0, late), 1.5f)
    @Test fun dualLand() = two("d_land", "w892dp-h412dp-land", duo(lance, 180.0 to 180.0, late))
    @Test fun dualFold() = two("d_fold", "w841dp-h701dp-land", duo(lance, 180.0 to 180.0) { it.phase == Phase.DRAW && it.hitT != null }, dark = false)
    @Test fun dualReady() = two("d_ready", "w345dp-h840dp-port", duo(lance, 180.0 to 180.0) { it.phase == Phase.READY })
    @Test fun dualResult() = duo(lance, 180.0 to 180.0) { it.finished != null }.finished!!.toRecord(1_766_400_000_000, null).let { r -> shot("d_result", "w412dp-h892dp-port", dark = false) { RecordDetail(r, false, {}, {}, acts = RecordActs(back = "저울로"), fresh = true) } }
    @Test fun dualPanel() = shot("d_panel", "w412dp-h892dp-port") { ScalePanel(true, both, emptyMap(), {}, { _, _ -> }, {}, {}, {}, book = true) }
    @Test fun onePanel() = shot("d_panel_one", "w360dp-h740dp-port", dark = false) { ScalePanel(true, on, emptyMap(), {}, { _, _ -> }, {}, {}, {}) }
    @Test fun check() = shot("d_check", "w412dp-h892dp-port") { BottomPanel(true, {}) { CupCheckView(.1 to 9.4, com.keendult.pour.test.scale.Touch.SWAPPED, {}, {}) } }
    @Test fun follow() { val g = done(lance).toRecord(1, null).ghost()!!; val s = g.s.filter { it.t < 100 }.map { it.copy(w = it.w * .93) }
        val ui = ScaleUi(true, s.last().w, 4.2, 100.0, true, false, samples = s, ghost = g); shot("d_follow", "w412dp-h892dp-port") { scale(ui) } }
    @Test fun followResult() { val g = done(lance).toRecord(1, null).ghost()!!; shot("d_follow_result", "w412dp-h892dp-port", dark = false) { ResultPanel(Finished(170.0, 240.0, g.s, null, "dripper", ghost = g, follow = 87), recipe = lance, last = 15.0, onSave = {}, onDiscard = {}) } }
    @Test fun noScale() = shot("d_noscale", "w360dp-h640dp-port") { Shell(0, {}) { ScaleScreen(ScaleUi(), ScaleState(), { 0.0 }, ScaleActions(noScale = {})) } }
    @Test fun oneScale() = shot("d_one", "w345dp-h840dp-port", 1.3f) { Shell(0, {}) { ScaleScreen(ScaleUi(true, 15.2, recipe = null), on, { 0.0 }, ScaleActions(count = 128)) } }
    @Test fun pickDual() = vm { sheet = RecipeSheet.Pick }.let { v -> val rs = listOf(done(lance).toRecord(1_766_400_000_000, null)); shot("d_pick", "w412dp-h892dp-port") { RecipePanels(v, PickMore(rs, true)) {} } }

    /** 원 크기가 달라도 원 안 글자 자리와 크기의 비율이 그대로 (DESIGN.md 앱 화면 규칙) */
    @Test fun dialKeepsRatio() {
        val u = duo(lance, 180.0 to 180.0, late); val one = brew(lance, pouring)
        RuntimeEnvironment.setQualifiers("w900dp-h1300dp-port-xhdpi"); rule.mainClock.autoAdvance = false
        val size = androidx.compose.runtime.mutableStateOf(180); val ui = androidx.compose.runtime.mutableStateOf(u)
        rule.setContent { PourTheme(true) { com.keendult.pour.test.ui.Dial(ui.value, { ui.value.seconds }, Modifier.testTag("dial").then(Modifier.size(size.value.dp))) } }
        fun pic(x: ScaleUi, d: Int): android.graphics.Bitmap {
            ui.value = x; size.value = d; rule.mainClock.advanceTimeBy(3000)
            val v = rule.onRoot().captureToImage().asAndroidBitmap(); val n = d * 2
            return android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createBitmap(v.copy(android.graphics.Bitmap.Config.ARGB_8888, false), 0, 0, n, n), 90, 90, true)
        }
        /** 밝은 글자가 있는 가로·세로 끝 (90칸 기준) */
        fun box(b: android.graphics.Bitmap): List<Int> {
            val xs = ArrayList<Int>(); val ys = ArrayList<Int>()
            for (y in 14..76) for (x in 14..76) if (kotlin.math.hypot(x - 45.0, y - 45.0) < 34 && android.graphics.Color.luminance(b.getPixel(x, y)) > .12f) { xs += x; ys += y }
            return listOf(xs.min(), xs.max(), ys.min(), ys.max())
        }
        for (x in listOf(u, one)) { val a = box(pic(x, 180)); for (d in listOf(300, 440)) box(pic(x, d)).zip(a).forEach { (p, q) -> org.junit.Assert.assertTrue("$d: $p $q", kotlin.math.abs(p - q) <= 1) } }
    }
}
