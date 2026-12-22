package com.keendult.pour.test

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
import com.keendult.pour.test.ui.Hinge
import com.keendult.pour.test.ui.PourTheme
import com.keendult.pour.test.ui.RecipeDetail
import com.keendult.pour.test.ui.RecipePanels
import com.keendult.pour.test.ui.RecordDetail
import com.keendult.pour.test.ui.ResultPanel
import com.keendult.pour.test.ui.ScaleActions
import com.keendult.pour.test.ui.ScaleScreen
import com.keendult.pour.test.ui.pour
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
@Config(sdk = [36], application = PourApp::class)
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
    private val on = ScaleState(Link.ON, "Timemore", 82)
    @Composable private fun scale(ui: ScaleUi, h: Hinge? = null) = Shell(0, {}) { ScaleScreen(ui, on, { ui.seconds }, ScaleActions(), h) }
    private val pouring: (Brew) -> Boolean = { it.phase == Phase.POUR && it.time() > 60 && it.guide(true).sub.endsWith("더") && it.weight > 100 }
    private val waiting: (Brew) -> Boolean = { it.phase == Phase.WAIT && it.time() > 25 && it.guide(true).hint.startsWith("기다") }

    @Test fun prep() = brew(lance) { it.dosed && it.weight > 14.9 }.let { shot("b_prep", "w412dp-h892dp-port") { scale(it) } }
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
    @Test fun detail() = vm { dose = 20.0 }.let { v -> shot("r_detail", "w412dp-h892dp-port") { RecipeDetail(v, lance, listOf(done(lance).toRecord(1, 15.0)), true, {}, {}) } }
    @Test fun detailLight() = vm().let { v -> shot("r_detail_light", "w360dp-h740dp-port", dark = false) { RecipeDetail(v, sugar, emptyList(), true, {}, {}) } }
    private fun panel(n: String, s: RecipeSheet, dark: Boolean = true, font: Float = 1f) = vm { sheet = s }.let { v -> shot(n, "w412dp-h892dp-port", font, dark) { RecipePanels(v) {} } }
    @Test fun pick() = panel("r_pick", RecipeSheet.Pick)
    @Test fun drippers() = panel("r_drip", RecipeSheet.Drippers, false)
    @Test fun ratio() = panel("r_ratio", RecipeSheet.Ratio)
    @Test fun ratioBig() = panel("r_ratio_big", RecipeSheet.Ratio, false, 1.5f)
    @Test fun form() = panel("r_form", RecipeSheet.Form(lance, true), false)
    @Test fun formNew() = panel("r_form_new", RecipeSheet.Form(null, false))
    @Test fun spin() = panel("r_spin", RecipeSheet.Spin(lib))

    // ---------- 레시피북에서 내리기 ----------
    private fun go(name: String, q: String, r: Recipe = lance, font: Float = 1f, dark: Boolean = true, demo: Boolean = true, h: Hinge? = null, fill: BrewViewModel.() -> Unit = {}, until: (BrewViewModel) -> Boolean) {
        val v = BrewViewModel(app); if (demo) app.scale.startDemo(); v.start(r); v.fill()
        for (i in 0..9000) { if (until(v)) break; ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS) }
        check(until(v)) { "$name ${v.prepUi} ${v.ui?.guide}" }
        val book = Book(lib); val recs = app.records.list.value
        val m = v.model(book)
        shot(name, q, font, dark) {
            com.keendult.pour.test.ui.BrewScreen(v, book, app.scale.state.value, emptyList(), emptyList(), recs, com.keendult.pour.test.ui.BrewPicks(), h) { RecordDetail(it, false, {}, {}, acts = com.keendult.pour.test.ui.RecordActs(recs, { _, _ -> }, {}, { x -> m.est(m.of(x), x.id) }, app.flavors), fresh = true) }
        }
        v.close(); app.scale.disconnect()
    }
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
}
