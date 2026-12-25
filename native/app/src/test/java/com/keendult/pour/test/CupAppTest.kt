package com.keendult.pour.test

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Cupping
import com.keendult.pour.test.data.CupStage
import com.keendult.pour.test.data.autoGap
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** 커핑을 처음부터 끝까지 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class CupAppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun until(what: String, sec: Int = 200, ok: () -> Boolean) { for (i in 0..sec) { if (ok()) return; Thread.sleep(3); pass(1.0) }; error(what) }
    @org.junit.Before fun clock() { val t0 = 1_766_300_000_000 - android.os.SystemClock.elapsedRealtime(); CuppingViewModel.wall = { t0 + android.os.SystemClock.elapsedRealtime() } }
    @org.junit.After fun real() { CuppingViewModel.wall = System::currentTimeMillis }
    private val cv get() = ViewModelProvider(rule.activity)[CuppingViewModel::class.java]
    private val app get() = cv.getApplication<PourApp>()   // 시험에서는 ViewModel이 첫 앱을 기억함
    private fun menu(n: String) { rule.onAllNodes(hasText(n) and hasClickAction()).let { a -> val l = a.fetchSemanticsNodes(); a[l.indices.maxBy { l[it].boundsInRoot.top }] }.performClick(); pass(1.0) }
    private fun tap(s: String) { rule.onAllNodes(hasText(s)).onLast().performClick(); pass(1.0) }
    private fun see(s: String) = assertTrue("$s 없음", rule.onAllNodes(hasText(s, substring = true), true).fetchSemanticsNodes().isNotEmpty())
    private fun dial() = rule.onAllNodes(hasTestTag("dial")).fetchSemanticsNodes().last().boundsInWindow.let { listOf(it.left, it.top, it.right, it.bottom) }
    private fun snap(n: String) = rule.onRoot().captureRoboImage("build/shots/cup_$n.png")
    /** 첫 커핑에만 안내가 먼저, 물음표로 다시 */
    @Test fun guideFirst() {
        begin(); cv.getApplication<PourApp>().getSharedPreferences("ui", 0).edit().remove("seen_CUP").commit(); val sh = ViewModelProvider(rule.activity)[ShelfViewModel::class.java]
        menu("커핑"); tap("마른 향부터 시작"); pass(1.0); assertEquals(Guide.CUP, sh.guide); assertFalse(cv.open)
        listOf(listOf(1.0, 1.4, 2.4), listOf(1.0, 1.4), listOf(1.1, 1.5, 2.6), listOf(1.1, 1.5, 1.4), listOf(1.0, 1.2, 2.2), listOf(1.0, 1.4, 1.6), listOf(1.6, 2.6)).forEachIndexed { i, l ->
            rule.onNode(androidx.compose.ui.test.hasContentDescription("${i + 1}번째 장면", substring = true)).performClick(); l.forEachIndexed { k, t -> pass(t); rule.onAllNodes(androidx.compose.ui.test.isRoot())[0].captureRoboImage("build/shots/g_cup${i + 1}${"abc"[k]}.png") } }
        tap("커핑 시작하기"); assertTrue(cv.open); assertNull(sh.guide); cv.discard(); pass(1.0)
        tap("마른 향부터 시작"); assertNull(sh.guide); assertTrue(cv.open); cv.discard(); pass(1.0)
        pass(6.0); snap("help"); rule.onNodeWithContentDescription("커핑 안내 보기").performClick(); pass(1.0); assertEquals(Guide.CUP, sh.guide); tap("닫기"); assertNull(sh.guide)
    }
    private fun begin() { cv.getApplication<PourApp>().getSharedPreferences("ui", 0).edit().putBoolean("seen_CUP", true).commit(); rule.mainClock.autoAdvance = false; pass(1.0); until("ready") { cv.now != null && app.shelf.ready.value }; kotlinx.coroutines.runBlocking { app.backup.edit { it.remove("cuppings"); it.remove("gone") } }; cv.discard(); cv.set { it.copy(pro = true, water = 150).cups(1).spread(autoGap(it.samples.size, 1)) }; pass(1.0) }

    @Test fun wholeCuppingWithScale() {
        begin(); val base = dial()
        listOf("에티오피아 예가체프 첼베사 G1 무산소 내추럴", "콜롬비아 핑크버번", "케냐 키암부 AA").forEachIndexed { i, n -> app.shelf.put(Bean("b$i", name = n, roaster = "로스터리", total = 200.0, left = 120.0)) }
        app.scale.startDemo(); pass(.5); menu("커핑"); snap("setup0")
        repeat(3) { cv.bean(it, "b$it"); cv.grind(it, "코만단테", "24") }; pass(.5); snap("setup")
        rule.onNodeWithText("첼베사", substring = true).performClick(); pass(1.0); see("샘플 A"); snap("panel_sample"); tap("확인")
        rule.onNodeWithText("붓는 간격").performClick(); pass(1.0); see("혼자서 해도"); snap("panel_gap"); tap("확인")
        tap("저울로 가루 담기"); assertTrue(cv.open); pass(4.0); see("g 더"); assertEquals("가루", base, dial()); snap("dose")
        until("dose") { cv.now!!.step == Cupping.DRY }; assertEquals(3, cv.now!!.g.flatten().filterNotNull().size); cv.now!!.g.forEach { assertEquals(8.25, it[0]!!, .35) }
        pass(1.0); see("마른 향을 맡아요"); assertEquals("마른 향", base, dial()); snap("dry")
        cv.set { it.edit(0) { x -> x.step("fa", true).step("fa", true) } }
        until("water") { cv.now!!.t0 != null }; pass(1.5); see("g 더"); assertEquals("붓기", base, dial()); snap("water")
        until("poured") { cv.now!!.sc == null }; val c = cv.now!!; assertEquals(3, c.wa.flatten().filterNotNull().size); c.wa.forEach { assertEquals(150.0, it[0]!!, 1.0) }
        c.pt.forEachIndexed { i, r -> assertEquals("$i 부은 시각", i * 30.0, r[0]!!, 4.0) }; assertEquals(0, c.off[0]); pass(1.0); snap("crust"); assertEquals(base, dial())
        // 나갔다 와도 시간과 값이 그대로
        cv.leave(); pass(3.0); see("하던 커핑이 있어요"); snap("resume"); tap("이어서 하기")
        until("break", 240) { cv.stages(cv.now!!)[1] == CupStage.BREAK }; pass(1.0); see("B 브레이크"); assertEquals("브레이크", base, dial()); snap("break")
        // 단계 이름을 눌러 미리 적기
        cv.peek(CupStage.TASTE); pass(.5); see("향미"); assertEquals("맛보기", base, dial()); snap("peek"); cv.peek(null)
        until("taste", 400) { cv.stages(cv.now!!)[0] == CupStage.TASTE }; pass(1.0); see("밸런스"); assertEquals(base, dial())
        rule.onNodeWithContentDescription("향미 올리기").performClick(); pass(.3); assertEquals(7.5, cv.now!!.samples[0].scores["flavor"]!!, 0.0)
        rule.onNodeWithText("산미").performClick(); pass(1.0); see("산미 세기"); snap("panel_acid"); tap("높음"); tap("확인"); assertEquals("높음", cv.now!!.samples[0].acidI)
        rule.onNodeWithText("적기").performClick(); pass(1.0); see("맛 노트 0/6"); rule.onNodeWithText("저장").performClick(); pass(1.0)
        cv.set { x -> (0..2).fold(x) { a, i -> a.edit(i) { s -> s.copy(flavors = listOf(listOf("자스민", "복숭아"), listOf("자두"), emptyList())[i], scores = com.keendult.pour.test.data.CUP_SCORES.mapIndexed { j, (k, _) -> k to 7.0 + ((i * 3 + j * 2) % 7) * .25 }.toMap()) } } }
        pass(.3); snap("taste")
        cv.leave(); ShadowLooper.idleMainLooper(400, TimeUnit.SECONDS); pass(.5); cv.resume(); pass(1.0); see("균일성"); assertEquals("식으며", base, dial()); snap("cool")
        rule.onNodeWithContentDescription("클린컵 1번 컵").performClick(); pass(.3); assertFalse(cv.now!!.samples[cv.now!!.samples.indices.first { !cv.now!!.samples[it].check("clean", 0) }].check("clean", 0))
        tap("점수표 전체"); see("결점은"); snap("panel_full"); tap("확인"); assertNull(cv.sheet)
        tap("결과 보기"); see("커핑 결과"); see("저울로 측정한 양"); snap("result")
        val top = cv.now!!.let { it.samples[it.rank()[0]].total(1) }
        tap("기록 저장"); until("saved") { cv.saved.size == 1 }; pass(1.0); assertFalse(cv.open); see("기록 1"); see("%.2f".format(top)); snap("history")
        rule.onNodeWithText("%.2f".format(top), useUnmergedTree = true).performClick(); pass(1.0); see("커핑 기록"); snap("record")
        val out = kotlinx.coroutines.runBlocking { app.backup.export(1L) }; assertEquals(1, org.json.JSONObject(out).getJSONArray("cuppings").length()); File("build/cup-backup.json").writeText(out)
        cv.delete(cv.saved[0].id); until("gone") { cv.saved.isEmpty() }; pass(1.0); see("아직 커핑 기록이 없어요")
        assertTrue(kotlinx.coroutines.runBlocking { app.backup.export(1L) }.contains("\"gone\":{\"c\":[\"c")); app.scale.disconnect(); pass(.5)
    }

    /** 점수를 안 적으면 30.00이나 1등이 아니라 '없음'으로 */
    @Test fun unscoredResult() {
        begin(); menu("커핑"); cv.set { if (it.samples.size < 2) it.add(com.keendult.pour.test.data.Sample()) else it }; cv.start(); pass(.5); cv.pour(); pass(5.0); cv.peek(CupStage.TASTE); pass(.5); see("아직 적은 점수가 없어요"); cv.result(); pass(1.0)
        see("점수를 적으면 순위가 나와요"); assertTrue(rule.onAllNodes(hasText("30.00", substring = true), true).fetchSemanticsNodes().isEmpty()); snap("u_none")
        cv.set { it.edit(1) { x -> x.step("fa", true).step("flavor", true) } }; pass(.5); see("안 적은 칸은 0점으로"); see("45.00"); snap("u_one")
        cv.set { it.edit(1) { x -> x.copy(scores = emptyMap()) } }; pass(.5); tap("기록 저장"); until("saved") { cv.saved.size == 1 }; pass(1.0); see("점수 안 적음"); assertTrue(rule.onAllNodes(hasText("1등", substring = true), true).fetchSemanticsNodes().isEmpty()); snap("u_history")
        cv.delete(cv.saved[0].id); until("gone") { cv.saved.isEmpty() }
    }

    /** 저울 없이, 간단히, 버튼으로 */
    @Test fun withoutScale() {
        begin(); menu("커핑"); cv.set { it.copy(pro = false).cups(3) }; pass(.5); tap("마른 향부터 시작"); see("물 붓기 시작"); assertFalse(rule.onAllNodesWithText("가루").fetchSemanticsNodes().isNotEmpty()); snap("n_dry")
        tap("물 붓기 시작"); see("물 붓기"); snap("n_water"); until("crust") { cv.minutes(cv.now!!) >= 2.8 }; see("젖은 향"); until("break") { cv.stages(cv.now!!)[0] == CupStage.BREAK }; pass(.5); snap("n_break")
        until("taste", 400) { cv.stages(cv.now!!)[0] == CupStage.TASTE }; pass(.5); tap("좋아요"); assertEquals("good", cv.now!!.samples[0].like); snap("n_taste")
        tap("결과 보기"); see("좋았던 순서"); snap("n_result"); tap("고치기"); assertEquals(Cupping.RUN, cv.now!!.step)
        cv.discard(); pass(1.0); assertFalse(cv.open); assertEquals(Cupping.SETUP, cv.now!!.step); see("무엇을 비교할까요?")
    }

    private fun look(q: String, name: String, font: Float = 1f) {
        appFont(font); RuntimeEnvironment.setQualifiers("$q-xhdpi"); begin(); menu("커핑"); cv.set { it.cups(3) }; pass(.5); snap("${name}_setup"); cv.start(); pass(.5); snap("${name}_dry"); cv.pour(); pass(190.0); snap("${name}_break")
        cv.peek(CupStage.TASTE); pass(.5); snap("${name}_taste"); cv.peek(CupStage.COOL); pass(.5); snap("${name}_cool"); cv.show(CupSheet("full"), null); pass(1.0); snap("${name}_full"); cv.closeSheet(); cv.result(); pass(1.0); snap("${name}_result")
    }
    @Test @Config(qualifiers = "w360dp-h640dp-port-xhdpi") fun small() = look("w360dp-h640dp-port", "s")
    @Test @Config(qualifiers = "w360dp-h740dp-port-xhdpi") fun bigFont() = look("w360dp-h740dp-port", "b", 1.5f)
    @Test @Config(qualifiers = "w892dp-h412dp-land-xhdpi") fun land() = look("w892dp-h412dp-land", "l")
    @Test @Config(qualifiers = "w841dp-h701dp-land-xhdpi") fun fold() = look("w841dp-h701dp-land", "f")
}
