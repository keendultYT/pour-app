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
import kotlin.math.abs

/** 레벨업과 알림을 켠 앱 */
class CheerApp : PourApp() {
    override val cheers get() = true; override val greets get() = false; var hunting = false
    override suspend fun finisherOpen() = hunting
    override fun onCreate() { ViewModelProvider.AndroidViewModelFactory::class.java.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == ViewModelProvider.AndroidViewModelFactory::class.java }.forEach { it.isAccessible = true; it.set(null, null) }; super.onCreate(); net = Net { _, _, _ -> throw NetError("시험") } }
}

/** 레벨업 · 해본 것 · 1위 · 완주 · 소리 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = CheerApp::class, qualifiers = "w412dp-h915dp-port-xhdpi")
class CheerTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = of<ScaleViewModel>().getApplication<CheerApp>()
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private fun pass(sec: Double) { Snapshot.sendApplyNotifications(); repeat((sec * 20).toInt()) { ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(50) } }
    private fun until(what: String, ok: () -> Boolean) { for (i in 0..900) { if (ok()) return; Thread.sleep(5); pass(.1) }; error(what) }
    private fun has(s: String) = rule.onAllNodes(hasText(s, substring = true) or hasContentDescription(s, substring = true), true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(s: String) { rule.onAllNodes(hasText(s, substring = true) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(.3) }
    private fun snap(n: String) = rule.onRoot().captureRoboImage("build/shots/ch_$n.png")
    private fun begin() { rule.mainClock.autoAdvance = false; until("ready") { of<ShelfViewModel>().shelf.ready.value && of<RecipeViewModel>().ready && app.getSharedPreferences("ui", 0).run { getBoolean("triedSeed", false) && getBoolean("levelSeed", false) } }; pass(1.0) }

    @Test fun woodSounds() {
        for (q in Cue.entries) { val s = Sounds.render(q); val top = s.maxOf { abs(it) }; assertTrue("$q $top", top in .03f..0.98f); assertTrue("$q", abs(s.last()) < .001f && s.size < 44_100 * 5); assertEquals("RIFF", String(Sounds.wav(s), 0, 4)) }
        // 음높이: HIT의 첫 음은 5음계 셋째 자리
        assertEquals(659.26, Sounds.hz(2), .5); assertEquals(1046.5, Sounds.hz(5), .5); assertEquals(261.6, Sounds.hz(-5), .5)
        Sounds.set(app, Sounds.MAIN); Sounds.played.clear(); Sounds.play(Cue.BAR); Sounds.play(Cue.HIT); assertEquals(listOf("HIT"), Sounds.played)
        Sounds.set(app, Sounds.OFF); Sounds.play(Cue.HIT); assertEquals(1, Sounds.played.size); Sounds.set(app, Sounds.ALL); Sounds.play(Cue.BAR); assertEquals(2, Sounds.played.size); Sounds.set(app, Sounds.MAIN)
    }

    /** 이어서 맞힌 수 · 못 맞히면 처음부터 · 같은 푸어는 한 번만 */
    @Test fun hits() {
        val a = JSONArray(java.io.File("../core/src/main/assets/recipes.json").readText()); val base = (0 until a.length()).firstNotNullOf { recipeFrom(a.getJSONObject(it))?.takeIf { r -> r.name == "랜스 더블블룸 · 15g" } }
        val r = base.copy(pours = listOf(50.0 to 0.0, 100.0 to 20.0, 150.0 to 40.0, 200.0 to 60.0).map { (g, at) -> Pour("", g, at) }, bypass = null)
        val b = Brew(r, 0.0); b.tick(0.0, 0.0, true); b.ready(0.0, false); var x = 0.0; var w = 0.0; val got = ArrayList<Pair<Int, Boolean>>(); var last = 0
        fun go(to: Double, sec: Double) { val n = Math.round(sec * 10).toInt(); val from = w; for (i in 1..n) { x += .1; w = from + (to - from) * i / n; b.tick(x, w, true, x); b.hit?.let { if (it.id != last) { last = it.id; got += it.streak to it.over } } } }
        go(0.0, 2.0); for ((i, g) in listOf(50.0, 101.0, 149.0, 215.0).withIndex()) { go(g, 8.0); if (i == 0) { go(g, 5.0); go(g + 2, 1.0); go(g + 2, 6.0) } else go(g, 12.0) }
        assertEquals(b.phase.toString(), listOf(1 to false, 2 to false, 3 to false, 0 to true), got)
    }

    private fun rec(i: Int, at: Long, off: Double = 0.0) = recordFrom(JSONObject().put("id", "r$i").put("date", at).put("name", "시험 레시피").put("dose", 15).put("t", 150.0).put("w", 225).put("src", "scale").put("via", "scm").put("endMin", 140).put("endMax", 160)
        .put("steps", JSONArray(listOf(45.0 to 0.0, 135.0 to 40.0, 225.0 to 80.0).map { (g, a) -> JSONObject().put("name", "").put("target", g).put("at", a).put("startT", a).put("endT", a + 12).put("endW", g + off) }))
        .put("samples", JSONArray((0..150).map { t -> JSONArray(listOf(t.toDouble(), when { t < 12 -> t * 45 / 12.0; t < 40 -> 45.0; t < 52 -> 45 + (t - 40) * 7.5; t < 80 -> 135.0; t < 92 -> 135 + (t - 80) * 7.5; else -> 225.0 })) }))).let { q -> q.with { put("score", scoreOf(q.steps, q.samples, 150.0, 140.0, 160.0)) } }

    @Test fun levelAndFirsts() {
        begin(); val pr = of<PracticeViewModel>(); val tr = of<TriedViewModel>(); assertEquals(0, tr.done.size); assertEquals(0, pr.top)
        // 방금 내린 추출의 결과
        val now = System.currentTimeMillis(); val r = rec(1, now); runBlocking { app.records.add(rec(0, now - 86_400_000L, 9.0)); app.records.add(r) }
        val g = pr.growth(r)!!; assertEquals(4, g.parts.size); assertTrue("${g.parts}", g.parts.sumOf { it.second } == r.score && g.parts[0].third!! > 0)
        of<ScaleViewModel>().result = r.id; until("skill") { has("실력 씨앗") }; pass(1.0); snap("result"); until("up") { pr.up != null }; assertEquals(1, pr.up!!.first)
        for ((i, d) in listOf(.6, .7, .8, 1.4).withIndex()) { pass(d); snap("up$i") }
        assertTrue(has("한 단계 올랐어요. 새싹")); assertNull(tr.note); tap("결과 보기"); until("note") { tr.note != null }; assertEquals(Feat.RECIPE, tr.note); pass(1.4); snap("first"); assertTrue(has("레시피로 처음 내려 봤어요") && has("12가지 중 1") && has("다음은 책처럼 보기"))
        // 한 번만: 다시 셈해도 안 뜸
        pass(7.0); assertNull(tr.note); assertTrue(tr.queue.isEmpty()); runBlocking { tr.see(setOf(Feat.RECIPE)) }; assertTrue(tr.queue.isEmpty())
        pr.climb(); pass(.3); assertEquals("한 번에 한 단계씩", 2, pr.top); pr.up = null
        // 다음 기능으로 바로
        runBlocking { tr.see(setOf(Feat.BOOK, Feat.TASTE)) }; of<ScaleViewModel>().closeResult(); until("note2") { tr.note == Feat.BOOK }; pass(1.2); tap("원두 등록 어때요"); pass(1.0); assertTrue(of<ShelfViewModel>().sheet is Sheet.BeanForm); of<ShelfViewModel>().sheet = null; pass(1.0)
        until("note3") { tr.note == Feat.TASTE }; tr.told(Feat.TASTE)
        // 화면과 완주 카드
        tr.page = true; pass(1.5); snap("tried"); assertTrue(has("3가지를 해봤어요") && has("다 해보면 완주 카드가 나와요")); tr.page = false; pass(.5)
        app.hunting = true; runBlocking { tr.see(Feat.entries.toSet()) }; while (tr.queue.size > 1) tr.told(tr.queue.first()); until("last") { tr.note == Feat.CUPPING }; pass(1.2); assertTrue(has("완주 카드 보기") && has("12가지 중 12")); tap("완주 카드 보기")
        for ((i, d) in listOf(.5, 1.0, 1.1, .4, .8, 2.6).withIndex()) { pass(d); snap("fin$i") }
        assertTrue(has("@keen_dult")); tap("카드 그림 보내기"); java.io.File(app.cacheDir, "out/pour-finish.png").copyTo(java.io.File("build/shots/ch_card.png"), true); tap("닫기"); assertFalse(tr.card)
        app.hunting = false; tr.openCard(); pass(6.2); assertFalse(has("@keen_dult")); assertTrue(has("닫기")); snap("fin_later")
        assertEquals(12, runBlocking { app.backup.book { it.getJSONObject("tried").length() } })
    }

    /** 체험 저울로 끝까지: 붓기로 넘어옴 · 맞힘 · 결과로 옮겨 감 */
    @Test fun brewMotion() {
        begin(); Sounds.set(app, Sounds.ALL); Sounds.played.clear(); val br = of<BrewViewModel>(); app.scale.startDemo(); br.start(of<RecipeViewModel>().book.all.first { it.name == "랜스 더블블룸 · 15g" }); until("pour") { br.active }
        until("hit") { br.ui?.hit != null }; for (i in 0..4) { pass(.1); snap("hit$i") }
        for (n in 0..6000) { if (br.result != null) break; pass(.1) }; for (i in 0..7) { pass(if (i < 5) .15 else .5); snap("end$i") }
        val l = Sounds.played.toList(); for (q in listOf("DROP", "HIT", "TICK", "GO", "END", "GRAPH", "BAR")) assertTrue("$q ${l.takeLast(40)}", q in l); assertEquals(1, l.count { it == "END" }); Sounds.set(app, Sounds.MAIN); br.close(); app.scale.disconnect()
    }

    /** 이미 쓰던 사람: 지금 단계에서 시작하고, 해본 것은 조용히 채워짐 */
    @Test fun oldUserIsQuiet() {
        rule.mainClock.autoAdvance = false; runBlocking { app.records.load(); val n = System.currentTimeMillis(); repeat(5) { app.records.add(rec(it, n - it * 1000L)) }; app.backup.load() }
        app.getSharedPreferences("ui", 0).edit().clear().commit(); val pr = of<PracticeViewModel>(); val tr = of<TriedViewModel>()
        runBlocking { pr.settle() }; until("seed") { app.getSharedPreferences("ui", 0).getBoolean("triedSeed", false) }; pass(6.0)
        assertEquals("원두", pr.skill(app.records.list.value).name); assertNull(pr.up); assertTrue(Feat.RECIPE in tr.done); assertNull(tr.note)
        pr.climb(); assertNull(pr.up)
    }
}
