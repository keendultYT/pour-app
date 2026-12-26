package com.keendult.pour.test

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import com.keendult.pour.test.ui.*
import com.keendult.pour.test.ui.Step as Scene1
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

private const val DAY = 86_400_000L

/** 처음 쓰는 날의 안내와 오늘의 한 장 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class FirstDayTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as PourApp
    private fun pass(sec: Double) { repeat((sec * 20).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(50) } }
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private fun shown(s: String) = rule.onAllNodesWithText(s, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun until(what: String, f: () -> Boolean) { for (i in 0..300) { if (f()) { pass(.4); return }; pass(.1); Thread.sleep(10) }; shot("stuck"); fail(what) }
    private fun tap(s: String) { rule.onAllNodes(hasText(s, substring = true) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(.1) }
    private fun shot(n: String) = rule.onRoot().captureRoboImage("build/shots/first_$n.png")
    private fun ready() { rule.mainClock.autoAdvance = false; val sh = of<ShelfViewModel>(); until("준비") { sh.shelf.ready.value }; runBlocking { sh.shelf.beans.value.forEach { sh.shelf.removeBean(it.id) }; app.records.load(); app.records.list.value.forEach { app.records.remove(it.id) } }; pass(1.0) }
    private fun rec(id: String, days: Int, steps: Boolean = true) = recordFrom(JSONObject().put("id", id).put("date", System.currentTimeMillis() - days * DAY).put("name", "랜스 더블블룸 · 15g").put("t", 130).put("w", 225).put("dose", 15).put("samples", org.json.JSONArray((0..50).map { org.json.JSONArray(listOf(it * 2.6, it * 4.5)) })).apply { if (steps) put("via", "scm").put("steps", org.json.JSONArray(listOf(JSONObject().put("name", "1차 뜸").put("target", 45).put("at", 0).put("endW", 45)))) })

    @Test fun firstDay() {
        ready(); val td = of<TodayViewModel>(); until("첫 카드") { shown("35초만 보면") }; shot("1"); assertFalse("처음에는 오늘의 한 장이 없음", shown("오늘의 한 장"))
        tap("35초만 보면"); pass(.6); shot("2"); assertTrue(shown("다음 장면")); assertFalse("보는 동안은 주황 버튼이 없음", shown("레시피북 가기"))
        repeat(5) { tap("다음 장면"); pass(.4) }; assertTrue(shown("처음이면 레시피북이 쉬워요")); tap("다음 장면"); pass(.2); assertTrue(shown("레시피북 가기")); tap("레시피북 가기"); assertNotNull("바뀐 직후에는 안 눌림", td.guide); pass(1.0); shot("3")
        tap("여기서 해 볼래요"); for (i in 1..9) { pass(.05); shot("suck$i") }; until("빨려 들어감") { td.guide == null && td.gulp == 1 }; shot("4"); assertTrue(shown("설정에서 다시 볼 수 있어요")); assertTrue(shown("레시피 따라 한 잔 내려요")); pass(4.0); assertFalse(shown("설정에서 다시"))
        tap("레시피 따라 한 잔"); until("안내 카드") { shown("40초만 보면") }; pass(1.0); shot("5"); tap("40초 안내 보기"); pass(.6)
        repeat(6) { tap("다음 장면"); pass(.4) }; pass(1.0); shot("6"); tap("레시피 고르기"); pass(.8); assertTrue(shown("저울을 찾게 해") || shown("블루투스를 켜") || shown("이제 저울을 켜")); shot("7")
        tap("블루투스 저울이 없어요"); pass(.8); assertEquals(Guide.BOOK, td.guide); shot("8"); tap("블루투스 저울이 있어요"); pass(.5); repeat(6) { tap("다음 장면"); pass(.4) }; pass(1.0); tap("레시피 고르기"); pass(.8)
        app.scale.startDemo(); pass(.8); shot("9"); assertTrue(shown("연결됐어요")); until("저절로 넘어감") { td.guide == null }; pass(1.0); shot("10"); assertFalse(shown("40초만 보면")); assertTrue(td.sawBook); app.scale.disconnect(); pass(.5)
    }

    @Test fun startWithoutWatching() {
        ready(); until("첫 카드") { shown("35초만 보면") }; app.scale.startDemo(); val vm = of<ScaleViewModel>(); pass(1.0); assertTrue(shown("35초만 보면"))
        vm.startStop(); var mid = 0; for (i in 1..12) { pass(.05); if (shown("35초만 보면")) mid++; if (i in listOf(1, 3, 5, 7, 10)) shot("go$i") }; assertTrue("한 번에 사라지지 않음: $mid", mid in 4..11); pass(2.0); assertFalse(shown("35초만 보면")); shot("go_end")
    }

    @Test fun stepsGoOn() {
        ready(); val td = of<TodayViewModel>(); runBlocking { app.records.add(rec("a", 0)) }; until("원두") { shown("마시는 원두 등록하기") }; shot("s2"); runBlocking { app.shelf.put(Bean("b", "케냐 AA", roast = System.currentTimeMillis() - 12 * DAY, left = 120.0, total = 200.0)) }; until("다 함") { shown("첫 걸음을 다 뗐어요") }; shot("s3")
        td.now += DAY; until("다음 날") { shown("오늘의 한 장") }; assertTrue(shown("마시기 좋아요")); shot("d1"); tap("오늘의 한 장"); pass(.8); shot("d2"); assertTrue(shown("퀴즈를 풀면"))
        val q = td.cards.quiz(td.now); tap(q.a[1 - q.ok]); pass(1.2); assertTrue(shown("몰랐던 걸 하나 알았어요") && shown("내가 고른 답") && shown("정답")); shot("d3"); if (shown("해 볼래요")) { tap("해 볼래요"); assertNotNull(of<BrewViewModel>().wish) }
        tap("오늘 카드 모으기"); until("모음") { shown("오늘 카드를 모았어요") }; shot("d4"); assertEquals(1, td.cards.got.size); until("백업에") { runBlocking { app.backup.export(1) }.contains("\"daily\"") }
        td.now += DAY; pass(.5); assertNotSame("다음 날은 다음 문제", q, td.cards.quiz(td.now))
    }

    @Test fun freeOnly() { ready(); runBlocking { app.records.add(rec("a", 3, false)) }; until("카드") { shown("오늘의 한 장") }; tap("오늘의 한 장"); pass(.8); assertTrue(shown("어떤 원두를 마시고 있나요?") && shown("레시피 하나 따라 내려 보기")); shot("n1") }

    @Test fun quizzes() { assertTrue(QUIZZES.size >= 19); for (q in QUIZZES) { assertEquals(2, q.a.size); assertTrue(q.url.startsWith("https://")); assertFalse("재기" in q.q + q.why + q.a.joinToString()) }; val d = 1_800_000_000_000L; val c = Cards(mapOf(dayKey(d - DAY) to 0, dayKey(d) to 1)); assertSame("모은 날은 하루 종일 같은 문제", QUIZZES[1], c.quiz(d)); assertSame(QUIZZES[2], c.quiz(d + 3 * DAY)) }
}

/** 안내 그림 장면마다 네 순간 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w640dp-h1000dp-xhdpi")
class GuideFilmTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createComposeRule()
    @Test fun film() { var l by androidx.compose.runtime.mutableStateOf<List<Scene1>>(ScaleStep.entries); var dark by androidx.compose.runtime.mutableStateOf(false)
        rule.setContent { PourTheme(dark) { val tm = androidx.compose.ui.text.rememberTextMeasurer(200); val st = androidx.compose.material3.MaterialTheme.typography.titleSmall; val c = pour
            androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize()) { val z = size.width / (380 * 4 + 30); l.forEachIndexed { i, s -> listOf(.22f, .5f, .74f, .97f).forEachIndexed { j, p -> drawContext.canvas.save(); drawContext.transform.translate(j * 390 * z, i * 302 * z); drawContext.transform.scale(z, z, androidx.compose.ui.geometry.Offset.Zero); drawRect(c.card, size = androidx.compose.ui.geometry.Size(380f, 292f)); drawContext.canvas.clipRect(androidx.compose.ui.geometry.Rect(0f, 0f, 380f, 292f)); s.paint(com.keendult.pour.test.ui.Art(this, tm, st, c), p); drawContext.canvas.restore() } } } } }
        for ((n, x) in listOf("c" to ScaleStep.entries, "a" to FollowStep.entries, "b" to BookStep.entries)) { l = x; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/film_$n.png") }; dark = true; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/film_dark.png") }
}
