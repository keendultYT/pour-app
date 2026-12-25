package com.keendult.pour.test

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.Backup
import com.keendult.pour.test.data.Records
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.scale.Finished
import com.keendult.pour.test.scale.Found
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.Sample
import com.keendult.pour.test.scale.ScaleLink
import com.keendult.pour.test.scale.ScaleState
import com.keendult.pour.test.ui.BackupPanel
import com.keendult.pour.test.ui.Hinge
import com.keendult.pour.test.ui.RecordDetail
import com.keendult.pour.test.ui.PourTheme
import com.keendult.pour.test.ui.ResultPanel
import com.keendult.pour.test.ui.ScaleActions
import com.keendult.pour.test.ui.ScalePanel
import com.keendult.pour.test.ui.ScaleScreen
import com.keendult.pour.test.ui.pour
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 창 크기별 화면 사진: ./gradlew recordRoborazziDebug → app/build/shots */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class ShotTest {
    @get:Rule val rule = createComposeRule()

    private val brew = (0..700).map { Sample(it * .2, ScaleLink.demoWeight(it * .2 + 4)) }.filter { it.t < 130 }
    private val run = ScaleUi(true, 187.4, 4.6, 96.0, true, false, samples = brew.filter { it.t < 96 })
    private val on = ScaleState(Link.ON, "Basic 3 Link", 82)
    private val recs = List(6) { Finished(165.0 + it * 7, 250.0 - it * 4, brew, if (it % 2 == 0) 15.0 + it else null, "dripper").toRecord(1_766_400_000_000 - it * 86_400_000L, if (it % 2 == 0) 15.0 + it else null) }

    private fun shot(name: String, q: String, font: Float = 1f, dark: Boolean = true, f: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("$q-xhdpi"); RuntimeEnvironment.setFontScale(font)
        rule.mainClock.autoAdvance = false
        rule.setContent { PourTheme(dark) { Box(Modifier.fillMaxSize().background(pour.bg)) { f() } } }
        rule.mainClock.advanceTimeBy(3000)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Composable private fun scale(ui: ScaleUi = run, s: ScaleState = on, h: Hinge? = null) =
        Shell(0, {}) { ScaleScreen(ui, s, { ui.seconds }, ScaleActions(), h) }

    /** 닫기 옆 물음표가 제목을 덮지 않고 눌림 */
    @Test fun cupPanelHelp() {
        var asked = false; val near = listOf(com.keendult.pour.test.scale.Found("1", "BOOKOO_SC 1234", -50, false))
        rule.setContent { PourTheme(false) { Box(Modifier.fillMaxSize().background(pour.bg)) { com.keendult.pour.test.ui.ScalePanel(true, com.keendult.pour.test.scale.ScaleState(searching = true, found = near), emptyMap(), {}, { _, _ -> }, {}, {}, {}, forCup = true, cup = com.keendult.pour.test.ui.CupActs(help = { asked = true })) } } }
        rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(2000)
        rule.onRoot().captureRoboImage("build/shots/d_cup_help.png"); rule.onNodeWithContentDescription("안내 보기").performClick(); org.junit.Assert.assertTrue(asked)
    }

    @Test fun phone() = shot("phone", "w412dp-h892dp-port") { scale() }
    @Test fun phoneSmallLight() = shot("phone_small_light", "w360dp-h640dp-port", dark = false) { scale(ScaleUi(), ScaleState()) }
    @Test fun phoneBigFont() = shot("phone_bigfont", "w360dp-h740dp-port", 1.5f) { scale(ScaleUi(true, 15.2, autoStart = true)) }
    private val wait = ScaleUi(true, autoStart = true)
    @Test fun autoOn() = shot("auto_on", "w412dp-h892dp-port", dark = false) { scale(wait) }
    @Test fun autoOnDark() = shot("auto_on_dark", "w412dp-h892dp-port") { scale(wait) }
    @Test fun autoOff() = shot("auto_off", "w412dp-h892dp-port", dark = false) { scale(ScaleUi(true)) }
    @Test fun autoSmall() = shot("auto_small", "w320dp-h640dp-port", 1.5f, dark = false) { scale(wait) }
    @Test fun autoLand() = shot("auto_land", "w892dp-h412dp-land", dark = false) { scale(wait) }
    @Test fun phoneLand() = shot("phone_land", "w892dp-h412dp-land") { scale() }
    @Test fun foldCover() = shot("fold_cover", "w345dp-h840dp-port") { scale() }
    @Test fun foldOpen() = shot("fold_open", "w841dp-h701dp-land") { scale() }
    @Test fun foldOpenTall() = shot("fold_open_tall", "w701dp-h841dp-port", dark = false) { scale() }
    @Test fun foldTabletop() = shot("fold_tabletop", "w701dp-h841dp-port") { scale(h = Hinge(830f, 850f)) }
    @Test fun tablet() = shot("tablet", "w1280dp-h800dp-land") { scale() }
    @Test fun tabletTall() = shot("tablet_tall", "w800dp-h1280dp-port") { scale() }
    @Test fun splitHalf() = shot("split_half", "w412dp-h420dp-port") { scale() }
    @Test fun phoneSmallRun() = shot("phone_small_run", "w360dp-h640dp-port") { scale() }
    @Test fun splitWide() = shot("split_wide", "w701dp-h400dp-land") { scale() }
    @Test fun records() = shot("records", "w412dp-h892dp-port") { Shell(0, {}) { RecordsTab(recs, {}) {} } }
    @Test fun recordsWide() = shot("records_wide", "w1280dp-h800dp-land") { Shell(0, {}) { RecordsTab(recs, {}) {} } }
    @Test fun recordsWideOpen() {
        RuntimeEnvironment.setQualifiers("w841dp-h701dp-land-xhdpi")
        rule.setContent { PourTheme(true) { Shell(0, {}) { RecordsTab(recs, {}) {} } } }
        rule.onNodeWithText("246", substring = true).performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/records_wide_open.png")
    }
    private val web by lazy {
        val dir = java.nio.file.Files.createTempDirectory("s").toFile()
        val b = Backup(java.io.File(dir, "w"), Records(java.io.File(dir, "r")), com.keendult.pour.test.data.Shelf(java.io.File(dir, "s")))
        kotlinx.coroutines.runBlocking { b.read(javaClass.getResource("/web-backup.json")!!.readText()) }
    }
    @Test fun recordsWeb() = shot("records_web", "w360dp-h740dp-port") { Shell(0, {}) { RecordsTab(web.records + recs, {}) {} } }
    @Test fun detailWeb() = shot("detail_web", "w360dp-h740dp-port", dark = false) { RecordDetail(web.records[0], true, {}, {}) }
    @Test fun detailBook() = shot("detail_book", "w360dp-h740dp-port") { RecordDetail(web.records[2], true, {}, {}) }
    @Test fun backupPanel() = shot("backup", "w360dp-h740dp-port") { BackupPanel(true, false, 6, web.counts, null, true, {}, {}, {}, {}, {}) }
    @Test fun backupAsk() = shot("backup_ask", "w360dp-h740dp-port", dark = false) { BackupPanel(true, false, 6, web.counts, web.copy(clashes = listOf("시험 원두", "시험 물")), true, {}, {}, {}, {}, {}) }
    @Test fun result() = shot("result", "w412dp-h892dp-port") { scale(); ResultPanel(Finished(165.0, 250.0, brew, 15.2, "dripper"), onSave = {}, onDiscard = {}) }
    @Test fun resultWide() = shot("result_wide", "w892dp-h412dp-land") { scale(); ResultPanel(Finished(165.0, 250.0, brew, null, "dripper"), onSave = {}, onDiscard = {}) }
    @Test fun picker() = shot("picker", "w412dp-h892dp-port", dark = false) {
        scale(ScaleUi(), ScaleState())
        ScalePanel(true, ScaleState(searching = true, found = listOf(Found("A", "TIMEMORE_Dot", -50, true), Found("B", "BOOKOO_SC 1234", -60, false))), mapOf("A" to "TIMEMORE_Dot", "C" to "FELICITA"), {}, { _, _ -> }, {}, {}, {})
    }
}
