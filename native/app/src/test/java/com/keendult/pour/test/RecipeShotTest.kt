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
}
