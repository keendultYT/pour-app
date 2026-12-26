package com.keendult.pour.test

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.Sample
import com.keendult.pour.test.scale.kept
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** 오늘의 목표: 권하기 · 판정 · 콩 · 한 잔 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = CheerApp::class, qualifiers = "w412dp-h915dp-port-xhdpi")
class GoalTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private val app get() = of<ScaleViewModel>().getApplication<CheerApp>()
    private fun pass(sec: Double) { Snapshot.sendApplyNotifications(); repeat((sec * 20).toInt()) { ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(50) } }
    private fun until(what: String, ok: () -> Boolean) { for (i in 0..900) { if (ok()) return; Thread.sleep(5); pass(.1) }; error(what) }
    private fun has(s: String) = rule.onAllNodes(hasText(s, substring = true) or hasContentDescription(s, substring = true), true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(s: String) { rule.onAllNodes(hasText(s, substring = true) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(.6) }
    private fun snap(n: String) = rule.onRoot().captureRoboImage("build/shots/goal_$n.png")

    private val recipe = Recipe::class.let { val a = JSONArray(java.io.File("../core/src/main/assets/recipes.json").readText()); (0 until a.length()).firstNotNullOf { recipeFrom(a.getJSONObject(it))?.takeIf { r -> r.name == "랜스 더블블룸 · 15g" } } }.copy(name = "시험", pours = listOf(45.0 to 0.0, 135.0 to 40.0, 225.0 to 80.0).map { (g, at) -> Pour("", g, at) }, bypass = null)
    /** [off] = 푸어마다 넘친 g · [late] = 푸어마다 늦은 초 · [bumpy] = 물줄기가 들쭉날쭉 */
    private fun rec(id: String, at: Long, off: List<Double> = listOf(0.0, 0.0, 0.0), late: List<Double> = listOf(0.0, 0.0, 0.0), bumpy: Boolean = false, goal: JSONObject? = null): Record {
        val p = recipe.pours; val st = p.mapIndexed { i, q -> q.at!! + late[i] }
        fun w(t: Double): Double { var v = 0.0; for (i in p.indices) { val to = p[i].target + off[i]; if (t >= st[i] + 12) v = to else if (t >= st[i]) { val k = (t - st[i]) / 12; return v + (to - v) * if (bumpy) (k * 4).toInt() / 4.0 else k } }; return v }
        val s = (0..750).map { it / 5.0 }.map { Sample(it, w(it)) }; val steps = p.mapIndexed { i, q -> Step("", q.target, null, q.at, st[i], st[i] + 12, q.target + off[i]) }
        return recordFrom(JSONObject().put("id", id).put("date", at).put("name", "시험").put("dose", 15).put("t", 150.0).put("w", 225).put("src", "book").put("endMin", 140).put("endMax", 160).put("score", scoreOf(steps, s, 150.0, 140.0, 160.0))
            .put("steps", JSONArray(steps.map { JSONObject().put("name", "").put("target", it.target).put("at", it.at).put("startT", it.startT).put("endT", it.endT).put("endW", it.endW) })).put("samples", JSONArray(s.map { JSONArray(listOf(it.t, it.w)) })).also { if (goal != null) it.put("goal", goal) })
    }

    @Test fun offers() {
        val first = Goal.offers(recipe, emptyList()); assertEquals(listOf(Aim.FIRST, Aim.HITS, Aim.TIME), first.map { it.aim }); assertEquals(2, first[2].n)
        val a = Goal.offers(recipe, listOf(rec("a", 1, off = listOf(9.0, 12.0, 0.0)))); assertEquals(Aim.HITS, a[0].aim); assertEquals("목표 ±5g 안이면 돼요. 지난번에는 푸어 3번 중 1번 맞췄어요", a[0].why); assertEquals("푸어마다 목표 무게 맞추기", a[0].title)
        val b = Goal.offers(recipe, listOf(rec("b", 1, late = listOf(0.0, 8.0, 0.0)))); assertEquals(Aim.TIME, b[0].aim); assertEquals("지난번에는 2차 푸어가 8초 늦었어요", b[0].why)
        val c = Goal.offers(recipe, listOf(rec("c", 1, bumpy = true))); assertEquals(Aim.EVEN, c[0].aim); assertTrue(c[0].why, c[0].why.matches(Regex("지난번 고른 유량은 20점 중 \\d+점이었어요")))
        // 다 잘했으면 최고 점수, 최고가 100점이면 그것도 없음
        val best = rec("d", 1, late = listOf(0.0, 3.0, 0.0), off = listOf(4.0, 0.0, 0.0)); val d = Goal.offers(recipe, listOf(best)); if (best.score!! < 100) { assertEquals(Aim.BEST, d[0].aim); assertEquals(best.score, d[0].need) } else assertTrue(d.none { it.aim == Aim.BEST })
        // 못 이룬 목표는 다음에도 맨 앞 · 다른 레시피나 체험은 안 봄
        val m = rec("e", 5, off = listOf(9.0, 12.0, 0.0), late = listOf(0.0, 6.0, 0.0), goal = Goal(Aim.TIME, 2).json(false)); assertEquals(Aim.TIME, Goal.offers(recipe, listOf(m))[0].aim)
        assertEquals(Aim.FIRST, Goal.offers(recipe, listOf(m.with { put("demo", true) }))[0].aim); assertEquals(Aim.FIRST, Goal.offers(recipe.copy(name = "다른"), listOf(m))[0].aim)
        assertTrue(Goal.offers(recipe, listOf(m)).size <= 3 && Goal.offers(recipe, listOf(m)).map { it.aim }.toSet().size == Goal.offers(recipe, listOf(m)).size)
        val one = recipe.copy(pours = recipe.pours.take(1)); assertEquals(listOf(Aim.FIRST), Goal.offers(one, emptyList()).map { it.aim })
    }

    @Test fun judging() {
        fun j(a: Aim, r: Record, need: Int = 0) = Goal.judge(Goal(a, 3, need), r)
        val good = rec("a", 1); val off = rec("b", 1, off = listOf(0.0, 9.0, 0.0), late = listOf(0.0, 1.0, 5.0))
        assertEquals(Judged(true, "푸어 3번 모두 목표 무게에 맞췄어요"), j(Aim.HITS, good)); assertEquals(Judged(false, "푸어 3번 중 2번 맞췄어요"), j(Aim.HITS, off)); assertEquals(Judged(true, "첫 레시피에서 두 번 맞혔어요"), j(Aim.FIRST, off))
        assertEquals(Judged(true, "두 번 모두 3초 안에 시작했어요"), j(Aim.TIME, good)); assertEquals(Judged(false, "마지막 푸어가 5초 늦었어요. 나머지는 잘했어요"), j(Aim.TIME, off))
        assertEquals(Judged(false, "가장 가까운 푸어가 9g 넘었어요"), j(Aim.FIRST, rec("c", 1, off = listOf(9.0, 14.0, 12.0))))
        assertTrue(j(Aim.EVEN, good).ok); assertFalse(j(Aim.EVEN, rec("d", 1, bumpy = true)).ok); assertEquals(15, Goal.floor(20))
        assertFalse(j(Aim.BEST, good, 100).ok); assertTrue(j(Aim.BEST, good, good.score!! - 1).ok)
        // 붓는 동안: 끝난 푸어만 셈
        val s = off.steps; assertEquals(1, Goal.filled(Goal(Aim.HITS, 3), s.take(2), emptyList())); assertEquals(1, Goal.filled(Goal(Aim.TIME, 2), s, emptyList())); assertEquals(3, Goal.filled(Goal(Aim.EVEN, 3), good.steps, good.samples))
        assertEquals(Goal(Aim.BEST, 3, 96, "까닭"), Goal.from(Goal(Aim.BEST, 3, 96, "까닭").json()))
    }

    @Test fun cups() {
        val l = (0 until 10).map { rec("k$it", it + 1L, off = if (it < 5) listOf(12.0, 12.0, 12.0) else listOf(0.0, 0.0, 0.0)) }; val c = CupStory.of(1, l.map { it.id }.toSet(), l)
        assertEquals(5, c.half); assertTrue(c.now > c.first); assertEquals("목표 무게 맞추기가", c.part); assertEquals(CupStory(1), CupStory.of(1, l.map { it.id }.toSet(), l.map { it.copy(date = -it.date) })); assertEquals(CupStory(3), CupStory.of(3, setOf("k1"), l))
        assertEquals(listOf("첫 번째 한 잔", "두 번째 한 잔", "11번째 한 잔"), listOf(cupName(1), cupName(2), cupName(11)))
    }

    /** 고르기 → 붓기 → 결과. 체험이면 콩은 안 모음 · 목표 없이는 다음에도 그대로 */
    @Test fun demoBrew() {
        rule.mainClock.autoAdvance = false; until("ready") { of<ShelfViewModel>().shelf.ready.value && of<RecipeViewModel>().ready }; val br = of<BrewViewModel>(); val r = of<RecipeViewModel>().book.all.first { it.name == "랜스 더블블룸 · 15g" }
        br.start(r); pass(1.0); assertTrue(has("한 번이라도 딱 맞혀 보기")); snap("card"); tap("오늘의 목표"); pass(1.0); snap("pick"); tap("목표 없이 내리기"); pass(1.0); assertNull(br.goal); assertTrue(has("목표 없이 내려요")); br.close(); br.start(r); assertNull(br.goal); pass(.5)
        tap("목표 없이 내려요"); pass(1.0); tap("푸어마다 목표 무게 맞추기"); pass(1.0); assertEquals(Aim.HITS, br.goal!!.aim); br.close(); br.start(r); assertEquals(Aim.FIRST, br.goal!!.aim); br.aim(br.offers[1])
        app.scale.startDemo(); until("pour") { br.active }; assertEquals(0, br.filled); until("fill") { br.filled == 1 }; pass(.6); snap("pour"); assertTrue(has("3개 중 1개 채움"))
        for (n in 0..6000) { if (br.result != null) break; pass(.1) }; pass(4.0); snap("demo"); assertTrue(has("체험 저울이라 콩은 모으지 않아요")); assertEquals(0, br.beans.size); assertNull(br.cup); assertNotNull(app.records.list.value.first { it.id == br.result }.goal); br.close(); app.scale.disconnect()
    }

    /** 콩은 백업에 담기고, 옛 백업을 합쳐도 줄지 않음 · 열 알째에 한 잔 */
    @Test fun beansAndCup() {
        rule.mainClock.autoAdvance = false; until("ready") { of<ShelfViewModel>().shelf.ready.value && of<RecipeViewModel>().ready }; val br = of<BrewViewModel>(); val now = System.currentTimeMillis()
        runBlocking { for (i in 0 until 9) app.records.add(rec("g$i", now - (20 - i) * 86_400_000L, off = if (i < 4) listOf(11.0, 0.0, 11.0) else listOf(0.0, 0.0, 0.0), goal = Goal(Aim.HITS, 3).json(true))); app.backup.edit { o -> o.put("goals", JSONObject().also { g -> for (i in 0 until 9) g.put("g$i", i + 1) }) } }
        until("beans") { br.beans.size == 9 }; val old = JSONObject(runBlocking { app.backup.export(now + 9_000_000) }).also { it.getJSONObject("goals").run { listOf("g1", "g2").forEach(::remove); put("other", 5) } }
        val miss = rec("m", now - 1000, off = listOf(0.0, 9.0, 0.0), goal = Goal(Aim.HITS, 3).json(false)); runBlocking { app.records.add(miss) }; of<ScaleViewModel>().closeResult(); assertEquals(9, br.ending(miss)!!.beans); assertFalse(br.ending(miss)!!.mine)
        runBlocking { app.backup.apply(app.backup.read(old.toString())) }; until("union") { br.beans.size == 10 }
        // 진짜 추출(체험 아님)로 한 알 더: 앱이 꺼진 데까지 저장
        runBlocking { app.backup.edit { it.getJSONObject("goals").remove("other") } }; until("nine") { br.beans.size == 9 }
        val r = of<RecipeViewModel>().book.all.first { it.name == "랜스 더블블룸 · 15g" }; val b = Brew(r, 0.0); b.tick(0.0, 0.0, true); b.ready(0.0, false); var x = 0.0; while (b.phase != Phase.DRAW) { x += .1; b.tick(x, Brew.demo(r, x), true, x) }
        fun kept(g: Goal?) = Kept(JSONObject().put("at", now).put("kind", Kept.BOOK).put("name", r.name).put("recipe", r.kept()).put("run", b.keep()).put("goal", g?.json() ?: JSONObject.NULL).put("prep", JSONObject()).put("setup", JSONObject()))
        br.resume(kept(null), true); until("none") { br.result != null && app.records.list.value.any { it.id == br.result } }; assertNull(app.records.list.value.first { it.id == br.result }.goal); assertEquals(9, br.beans.size); br.close(); pass(1.0)
        br.resume(kept(Goal(Aim.HITS, 3)), true); until("saved") { br.result != null }; val id = br.result!!; assertTrue(id in br.beans); assertEquals(CupStory(1), br.cup); until("record") { has("콩 열 알을 다 모았어요") }; pass(1.0); snap("won"); assertTrue(has("이뤘어요"))
        // 레벨업이 먼저, 한 잔은 그다음에
        val pr = of<PracticeViewModel>(); until("up") { pr.up != null }; pass(6.0); assertTrue(has("한 단계 올랐어요") && !has("첫 번째 한 잔")); pr.up = null
        until("cup") { has("첫 번째 한 잔") }; for ((i, d) in listOf(.5, .6, .7, 2.0).withIndex()) { pass(d); snap("cup$i") }; tap("결과 보기"); assertNull(br.cup); br.close(); pass(1.0)
        assertEquals(10, runBlocking { app.backup.book { it.getJSONObject("goals").length() } }); runBlocking { app.records.remove(id) }; pass(.5); assertEquals("기록을 지워도 그대로", 10, br.beans.size)
        of<ScaleViewModel>().closeResult(); br.cup = CupStory(2, 5, 71, 88, "목표 무게 맞추기가"); pass(8.0); snap("cup_story"); assertTrue(has("요즘 다섯 번 88점")); br.cup = null
    }
}
