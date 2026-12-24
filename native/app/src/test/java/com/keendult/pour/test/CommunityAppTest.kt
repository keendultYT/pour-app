package com.keendult.pour.test

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import com.keendult.pour.test.scale.Game
import com.keendult.pour.test.scale.Practice
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import com.keendult.pour.test.scale.Train
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit

/** worker.js처럼 답하는 가짜 서버 */
class FakeNet : Net {
    val calls = mutableListOf<Pair<String, JSONObject?>>(); val betas = mutableListOf<Boolean>()
    var off = false; var late = false; var entries = mutableListOf<JSONObject>(); var prev = listOf<JSONObject>(); val mills = mutableListOf<JSONObject>()
    val hot = "테츠 10푸어 · 20g"
    fun e(id: String, nick: String, tag: String, score: Int, name: String = hot, ranked: Boolean = true, bean: String = "에티오피아 첼베사 G1 무산소 내추럴", grinder: String = "코만단테") = JSONObject().put("id", id).put("at", System.currentTimeMillis() - score * 400_000L).put("nick", nick).put("tag", tag).put("score", score).put("ranked", ranked).put("name", name).put("dose", 20).put("total", 300).put("t", 196).put("w", 300.4)
        .put("samples", JSONArray((0..98).map { i -> val t = i * 2.0; JSONArray(listOf(t, minOf(300.0, (t / 17).toInt() * 30 + minOf(30.0, t % 17 * 6)))) })).put("steps", JSONArray()).put("flavors", JSONArray(listOf("복숭아", "자스민"))).put("memo", "마지막 두 번은 가장자리까지 돌려 부었어요.").put("bean", bean).put("roaster", "언덕로스터스").put("grinder", grinder).put("setting", "28").put("temp", 93).put("dripper", "V60")
    init { entries += listOf(e("a1", "뜸들이는케틀", "4821", 96), e("a2", "느긋한게이샤", "1107", 92, grinder = "98L"), e("a3", "상큼한드리퍼", "0394", 85, bean = ""), e("a4", "느긋한게이샤", "1107", 80), e("f1", "깔끔한버번", "2258", 94, "랜스 더블블룸", false)) }
    private fun week(w: String, l: List<JSONObject>) = JSONObject().put("week", w).put("to", System.currentTimeMillis() + 86_400_000L * 4 + 9_000_000).put("challenge", if (late) JSONObject.NULL else JSONObject().put("recipe", hot).put("note", JSONObject.NULL)).put("entries", JSONArray(l.toList()))
    override suspend fun call(path: String, body: JSONObject?, beta: Boolean): JSONObject {
        calls += path to body; betas += beta; if (off) throw NetError("인터넷 연결을 확인해 주세요")
        return when {
            path == "/week" -> week("2026-W52", entries).put("prevWeek", "2026-W51").put("prevWinner", prev.maxByOrNull { it.getInt("score") } ?: JSONObject.NULL)
            path.startsWith("/week?w=") -> week("2026-W51", prev)
            path == "/submit" -> { val b = body!!; val r = b.getJSONObject("record"); val un = b.getBoolean("unlisted"); val id = "n${calls.size}"; val rk = !un && r.getString("name") == hot
                if (!un) entries += JSONObject(r.toString()).put("id", id).put("at", System.currentTimeMillis()).put("nick", b.getString("nick")).put("tag", b.getString("tag")).put("score", 88).put("ranked", rk)
                JSONObject().put("week", "2026-W52").put("id", id).put("key", "k-$id").put("score", 88).put("ranked", rk).put("reason", "").put("tag", b.getString("tag")).put("replaced", JSONObject.NULL) }
            path == "/delete" -> { if (!entries.removeAll { it.getString("id") == body!!.getString("id") }) throw NetError("없음", "gone"); JSONObject().put("ok", true) }
            path == "/restore" -> JSONObject().put("entries", JSONArray(entries.filter { it.getString("nick") == body!!.getString("nick") && it.getString("tag") == body.getString("tag") }.map { JSONObject(it.toString()).put("week", "2026-W52") }))
            path == "/report" -> JSONObject().put("ok", true)
            path == "/feedback" -> JSONObject().put("ok", true).put("id", 12)
            path == "/grinders" -> JSONObject().put("entries", JSONArray(mills.toList()))
            path == "/grind-share" -> { val id = "g${calls.size}"; val r = body!!.getJSONObject("rec"); mills += JSONObject(r.toString()).put("id", id).put("nick", body.getString("nick")).put("tag", body.getString("tag")); JSONObject().put("id", id).put("key", "k") }
            path == "/grind-delete" -> { mills.removeAll { it.getString("id") == body!!.getString("id") }; JSONObject().put("ok", true) }
            else -> error(path)
        }
    }
}

/** 커뮤니티와 연습을 실제 앱에서 차례로 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class CommunityAppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val net = FakeNet()
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun until(what: String, ok: () -> Boolean) { for (i in 0..900) { if (ok()) return; Thread.sleep(10); pass(.1) }; error(what) }
    private val cm get() = ViewModelProvider(rule.activity)[CommunityViewModel::class.java]
    private val pr get() = ViewModelProvider(rule.activity)[PracticeViewModel::class.java]
    private val app get() = cm.getApplication<PourApp>()
    private fun menu(n: String) { rule.onAllNodes(hasText(n) and hasClickAction()).let { a -> val l = a.fetchSemanticsNodes(); a[l.indices.maxBy { l[it].boundsInRoot.top }] }.performClick(); pass(1.0) }
    private fun tap(s: String) { rule.onAllNodes(hasText(s)).onLast().performClick(); pass(1.0) }
    private fun has(s: String) = rule.onAllNodes(hasText(s, substring = true), true).fetchSemanticsNodes().isNotEmpty()
    private fun see(vararg l: String) = l.forEach { assertTrue("$it 없음", has(it)) }
    private fun gone(vararg l: String) = l.forEach { assertFalse("$it 있음", has(it)) }
    private fun snap(n: String) = rule.onRoot().captureRoboImage("build/shots/cm_$n.png")
    private fun scrollTo(s: String) { rule.onAllNodes(hasText(s)).onLast().performScrollTo(); pass(.5) }
    /** 화면 스레드를 막지 않고 기다림. 막으면 앱의 저장과 서로 기다릴 수 있음 */
    private fun work(f: suspend () -> Unit) { val j = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).async { f() }; until("work") { j.isCompleted }; runBlocking { j.await() } }
    private fun begin(size: String? = null, font: Float = 1f) {
        rule.mainClock.autoAdvance = false; pass(.5); app.net = net
        val app = this.app; work { app.backup.edit { it.remove("practice"); it.remove("cmKeys"); it.remove("cmGrind"); it.remove("flags") } }
        if (size != null) { RuntimeEnvironment.setQualifiers(size); appFont(font); rule.activityRule.scenario.recreate(); pass(1.5) }
        until("idle") { !cm.busy }; cm.refresh(true); until("load") { !cm.busy }; pass(1.0)
    }
    /** 저울로 레시피를 내린 기록 */
    private fun brewed(name: String = net.hot, id: String = "me1", score: Int = 88): Record {
        val e = net.e(id, "x", "0", score, name); val r = recordFrom(JSONObject(e.toString()).put("id", id).put("date", System.currentTimeMillis()).put("beanName", "콜롬비아 핑크버번").put("tempC", 93).put("grinder", "98L").put("setting", "15").put("flavors", JSONArray(listOf("자두"))).put("memo", "조금 빨리 빠졌다.").put("steps", JSONArray(listOf(JSONObject().put("name", "1차").put("target", 300).put("at", 0).put("endW", 300)))))
        runBlocking { app.records.remove(id); app.records.add(r) }; until("rec") { app.records.list.value.any { it.id == id } }; return app.records.list.value.first { it.id == id }
    }

    @Test fun lookAndReport() {
        begin(); menu("레시피북"); see("이번 주 챌린지", "5일 남음"); snap("book"); tap("커뮤니티"); see("내리기", "뜸들이는케틀#4821", "느긋한게이샤#1107", "저울로 내려서 등록하면"); assertEquals(3, cm.week!!.ranks.size); assertTrue(net.betas.all { it }); snap("rank")
        tap("자유 기록"); see("깔끔한버번#2258"); gone("뜸들이는케틀"); snap("free"); tap("내 기록"); see("아직 올린 기록이 없어요"); snap("mine_empty"); tap("순위")
        tap("뜸들이는케틀#4821"); see("원두와 추출", "언덕로스터스", "복숭아", "따라 내리기"); snap("one")
        rule.onNodeWithContentDescription("추출 그래프").performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(60f, 0f)); up() }; pass(.5); see("유량", "부은 물"); gone("옆으로 끌어"); snap("one_read")
        rule.onNodeWithContentDescription("더 보기").performClick(); pass(1.0); see("신고하기", "이 사람 기록 안 보기"); snap("more"); tap("신고하기"); see("왜 신고하나요?"); snap("report"); tap("광고나 도배")
        until("report") { cm.step == null }; assertEquals("ad", net.calls.last { it.first == "/report" }.second!!.getString("why")); pass(1.0); gone("뜸들이는케틀#4821"); see("느긋한게이샤#1107")
        tap("내 기록"); see("숨긴 사람 1명"); tap("숨긴 사람 1명 다시 보기"); until("back") { cm.me.hidden.isEmpty() }; tap("순위"); see("뜸들이는케틀#4821")
        tap("뜸들이는케틀#4821"); tap("공유하기"); see("beta.keendult.com/r/a1"); snap("link"); tap("보내기"); assertTrue(shadowOf(rule.activity).nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!.getStringExtra(Intent.EXTRA_TEXT)!!.endsWith("/r/a1"))
        tap("따라 내리기"); see("준비하기", "20 → 300g"); snap("follow"); tap("준비하기"); assertNull(cm.step); see("따라 내리기 · 테츠 10푸어"); snap("follow_scale")
    }

    @Test fun registerAndTakeDown() {
        begin(); val r = brewed(); menu("레시피북"); tap("기록 ${app.records.list.value.count { !it.fromScale }}"); rule.onAllNodes(hasText(r.name)).onFirst().performClick(); pass(1.0); see("커뮤니티 기록 등록"); snap("record"); tap("커뮤니티 기록 등록")
        see("어떤 이름으로 보일까요?", "같이 지킬 것"); snap("name"); val a = cm.nick; tap("다른 이름"); assertNotEquals(a, cm.nick); val nick = cm.nick; tap("약속하고 계속")
        see("어디에 보일까요?", "이번 주 챌린지라", "콜롬비아 핑크버번", "98L 15"); snap("up"); rule.onAllNodes(hasText("원두") and isToggleable()).onFirst().performClick(); pass(.5); tap("등록하기"); until("sent") { cm.step is CmStep.Done }; pass(1.0)
        val b = net.calls.last { it.first == "/submit" }.second!!; assertFalse(b.getJSONObject("info").has("bean")); assertEquals("98L", b.getJSONObject("info").getString("grinder")); assertEquals(nick, b.getString("nick")); assertFalse(b.getJSONObject("record").has("shared")); assertEquals(2, b.getJSONObject("record").getJSONArray("samples").getJSONArray(3).length())
        see("등록했어요", "3위", "2위와는 4점 차이예요"); snap("done"); assertTrue(cm.me.fixed); val s = app.records.list.value.first { it.id == r.id }; assertTrue(s.shared!!.beta); assertTrue(s.url!!.startsWith("https://beta."))
        tap("순위 보기"); see("나 · $nick", "내 최고 88점", "지금 3위"); snap("rank_me"); tap("내 기록"); see("내 이름", "한 주에 10개까지"); snap("mine")
        tap("나 · $nick"); see("커뮤니티에서 내리기"); snap("one_me"); tap("커뮤니티에서 내리기"); see("그대로 남아요"); snap("down"); tap("내리기"); until("down") { cm.step == null }; pass(1.0); see("아직 올린 기록이 없어요"); until("mark") { app.records.list.value.first { it.id == r.id }.shared == null }
        // 두 번째는 이름을 다시 묻지 않고, 주소로만
        runBlocking { app.records.edit(r.id) { it.with { put("counsel", JSONObject().put("head", "내 AI의 답").put("changes", JSONArray())) } } }; pass(.5); cm.register(app.records.list.value.first { it.id == r.id }); pass(1.0); see("어디에 보일까요?"); tap("주소로만 공유하기"); tap("주소 만들기"); until("link") { cm.sheet == CmSheet.LINK }; pass(1.0); net.calls.last { it.first == "/submit" }.second!!.toString().let { t -> assertFalse("AI 조언은 안 올라감", "counsel" in t || "내 AI의 답" in t) }; assertTrue("counsel" in app.records.list.value.first { it.id == r.id }.more); assertTrue(net.calls.last { it.first == "/submit" }.second!!.getBoolean("unlisted")); see("beta.keendult.com/r/"); assertTrue(net.entries.none { it.getString("id").startsWith("n") })
    }

    @Test fun notSharable() { begin(); assertTrue(brewed().sharable); assertFalse(brewed(id = "me2").tried(true).sharable) }

    @Test fun offlineAndLate() {
        begin(); menu("레시피북"); tap("커뮤니티"); net.off = true; cm.refresh(true); until("off") { cm.failed }; pass(1.0); see("불러오지 못했어요", "이번 주 챌린지"); snap("off")
        net.off = false; net.late = true; tap("다시 불러오기"); until("on") { !cm.failed && !cm.busy }; pass(1.0); see("레시피를 고르고 있어요", "순위가 시작돼요"); snap("late"); tap("레시피"); gone("이번 주 챌린지")
    }

    @Test fun lastWeekWinner() {
        begin(); runBlocking { app.backup.edit { it.put("flags", JSONObject().put("nick", "향긋한시다모").put("tag", "5190").put("nickFixed", true)) } }; until("me") { cm.me.fixed }
        net.prev = listOf(net.e("p1", "향긋한시다모", "5190", 95), net.e("p2", "느긋한게이샤", "1107", 90)); cm.refresh(true); until("won") { cm.won != null }; pass(.9); assertTrue(rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("지난주 챌린지 1위", true)).fetchSemanticsNodes().single().config.toString().let { "95점" in it && "2명 가운데" in it }); snap("won"); for (i in 0..200) { if (has("이번 주도 도전")) break; pass(.1) }
        tap("자랑하기"); val i = shadowOf(rule.activity).nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!; assertEquals("image/png", i.type); java.io.File(app.cacheDir, "out/pour-winner.png").copyTo(java.io.File("build/shots/cm_brag.png"), true)
        tap("이번 주도 도전"); see("뜸들이는케틀#4821"); cm.refresh(true); until("again") { !cm.busy }; pass(1.0); assertNull(cm.won)   // 한 번만
        // 1위가 아니면 한 줄로
        runBlocking { app.backup.edit { it.getJSONObject("flags").remove("cmSeen") } }; net.prev = listOf(net.e("p1", "향긋한시다모", "5190", 85), net.e("p2", "느긋한게이샤", "1107", 90)); until("seen") { cm.me.seen.isEmpty() && !cm.busy }; cm.refresh(true); for (i in 0..40) { if (has("2명 가운데 2위")) break; pass(.1); Thread.sleep(10) }; assertTrue("${cm.me} ${cm.busy} ${cm.week!!.prev} ${cm.week!!.winner?.who} ${net.calls.takeLast(4)} ${app.scale.state.value.message}", has("2명 가운데 2위")); assertNull(cm.won)
    }

    /** 알림은 읽을 만큼 떠 있어야 함 */
    @Test fun noticeStays() { begin(); app.scale.say("알림 하나"); var n = 0; repeat(60) { pass(.1); if (has("알림 하나")) n++ }; assertTrue("${n / 10.0}초", n in 30..50) }

    @Test fun restoreName() {
        begin(); net.entries += net.e("old1", "졸린케틀", "3456", 77); cm.show(CmSheet.RESTORE, null, null); pass(1.0); snap("restore"); cm.restore("그냥이름"); pass(.5); see("숫자 네 자리"); cm.restore(" 졸린케틀 # 3456 "); until("got") { cm.me.who == "졸린케틀#3456" }; until("rec") { app.records.list.value.any { it.shared?.id == "old1" } }; assertNull(cm.sheet)
    }

    @Test fun grinders() {
        begin(); fun g(n: String, t: String, s: String, um: Double, gr: String = "코만단테 C40") = JSONObject().put("id", n + s).put("nick", n).put("tag", t).put("grinder", gr).put("gkey", grindKey(gr)).put("setting", s).put("d50", um)
        net.mills += listOf(g("a", "1", "24", 900.0), g("a", "1", "30", 1100.0), g("b", "2", "28", 1000.0), g("c", "3", "11", 1000.0, "EK43"))
        fun rec(id: String, s: String, um: Double, ts: Long) = JSONObject().put("id", id).put("ts", ts).put("grinder", "98L").put("setting", s).put("beans", "비밀 원두").put("method", "sheet").put("d", JSONArray().also { a -> val r = java.util.Random(3); repeat(400) { a.put(Math.round(um * Math.exp(.3 * r.nextGaussian()))) } })
        val t = System.currentTimeMillis(); runBlocking { app.backup.edit { it.put("grindscope", JSONArray(listOf(rec("a", "15", 800.0, t), rec("b", "12", 690.0, t - 9)))) } }; until("m") { Measured.all.size == 2 }
        menu("입자 분석"); tap("그라인더"); cm.loadGrinds(true); until("s") { cm.shares?.size == 4 }; pass(1.0); see("몇 번으로 갈까요", "2명 · 3개", "아직 몰라요"); scrollTo("내 분쇄도 기록 올리기"); snap("mill"); tap("내 분쇄도 기록 올리기"); see("2개 올리기", "98L 15"); snap("mill_up"); tap("2개 올리기")
        see("어떤 이름으로 보일까요?"); tap("약속하고 계속"); until("up") { net.mills.size == 6 }; pass(1.0); until("mark") { cm.sent.size == 2 }; assertTrue(net.calls.none { "비밀" in it.second.toString() }); until("mine") { cm.shares?.size == 6 }; pass(1.0); see("내 그라인더")
        cm.show(CmSheet.GRIND, null); pass(1.0); see("다 올렸어요"); tap("올린 것 내리기"); until("dn") { net.mills.size == 4 && cm.sent.isEmpty() }
    }

    @Test fun practice() {
        begin(); tap("연습"); see("씨앗", "눈 감고 50g", "저울을 연결하면"); snap("pr_first"); app.scale.startDemo(); pass(1.0); brewed(); see("서버를 올리면"); snap("pr_home")
        tap("눈 감고 50g"); see("빈 컵을 올려 주세요"); snap("pr_cup"); until("run") { pr.play!!.step == Practice.Step.RUN }; pass(2.0); see("뒤에 숨어요"); snap("pr_blind"); until("hide") { pr.play!!.hidden }; pass(.3); see("50g에서 멈춰요"); snap("pr_hidden"); until("end") { pr.play!!.step == Practice.Step.END }; pass(1.0); see("체험 저울로", "g에서 멈췄어요"); snap("pr_end_demo"); assertTrue(pr.scores.values.all { it.isEmpty() }); tap("그만하기"); assertFalse(app.brewing)
        tap("물줄기 지키기"); until("flow") { (pr.play?.time ?: 0.0) > 5 }; see("지킨 시간"); snap("pr_flow"); pr.close(); pass(1.0)
        tap("유량 연습"); see("단계 변속", "펄스", "여섯 번"); gone("지난 기록 보기"); snap("pr_pick"); tap("단계 변속"); see("빈 서버를 올려 주세요", "400g쯤"); until("line") { (pr.play?.time ?: 0.0) > 30.5 }; see("목표 8g/s", "10g/s로 올려요", "남은 시간"); snap("pr_line"); until("tend") { pr.play!!.step == Practice.Step.END }; pass(1.0); see("차이였어요", "비워 주세요"); snap("pr_line_end"); pr.close(); pass(1.0)
        fun run(d: Long, v: Int) = JSONObject().put("d", d).put("score", v).put("s", JSONArray((0..143).map { i -> JSONArray(listOf(i / 2.0, Train.at(Game.STEP, i / 2.0 - .5) + kotlin.math.sin(i * .7) * (100 - v) / 20)) }))
        val web = JSONObject().put("step", JSONObject().put("best", 88).put("list", JSONArray(listOf(run(1797900000000, 83), run(1797800000000, 71)))))
        runBlocking { app.backup.edit { it.put("practice", JSONObject().put("blind", JSONArray(listOf(62, 74, 70, 81, 78).map { v -> JSONArray(listOf(1, v)) })).put("flow", JSONArray(listOf(JSONArray(listOf(1, 61))))).put("top", 1)).put("train", web) } }; until("sc") { pr.scores[Game.BLIND]?.size == 5 }; pass(1.0); see("81", "88", "평균"); snap("pr_scores"); tap("유량 연습"); snap("pr_pick2"); tap("지난 기록 보기"); see("최근 2번 · 평균 77점 · 최고 88점"); snap("pr_past"); tap("펄스"); see("아직 펄스 기록이 없어요"); pr.close(); pass(1.0)
        tap("노트 맞히기"); see("어떤 맛이 나요?", "느낀 맛을 골라 주세요"); val w = pr.flavors.groups[0].second.map { it.first }; w.take(4).forEach { pr.pick(it) }; pass(.5); assertEquals(3, pr.taste!!.picks.size); snap("pr_taste"); tap("기록에 남기기"); pass(1.0); see("느낀 맛을 남겼어요", "내가 자주 느낀 맛"); snap("pr_taste_end"); until("kept") { app.records.list.value.first { it.id == "me1" }.flavors.containsAll(w.take(3)) }
    }

    private fun kept(): String? = runBlocking { app.backup.book { it.optJSONObject("train")?.toString() } }
    /** 진짜 저울 점수는 웹과 같은 모양으로 남음 */
    @Test fun trainKept() {
        begin(); val had = kept(); val n0 = pr.trains[Game.PULSE].orEmpty().size; app.scale.startDemo(); pass(1.0); pr.start(Game.PULSE); until("end") { pr.play!!.step == Practice.Step.END }; pass(1.0); assertEquals(had, kept()); pr.close()
        val e = Practice(Game.PULSE); var t = 0.0; while (e.step != Practice.Step.END && t < 90) { t += .033; val a = Math.floor(t * 10) / 10; e.tick(t, Practice.demo(Game.PULSE, a), true, a) }; app.scale.disconnect(); pass(1.0); pr.keep(e)
        repeat(60) { Thread.sleep(10); pass(.1) }; val o = JSONObject(kept()!!).getJSONObject("pulse"); assertTrue(o.getInt("best") >= e.score); val l = o.getJSONArray("list"); assertEquals(n0 + 1, l.length()); assertEquals(e.score, l.getJSONObject(0).getInt("score")); assertTrue(l.getJSONObject(0).getJSONArray("s").length() in 100..121); assertEquals(e.score, pr.best(Game.PULSE))
    }

    private fun look(size: String, n: String, font: Float = 1f) {
        begin(size, font); val r = brewed(); menu("레시피북"); snap("${n}_book"); tap("커뮤니티"); snap("${n}_rank"); cm.open(cm.week!!.ranks[0]); pass(1.0); snap("${n}_one"); cm.close(); cm.register(r); pass(1.0); snap("${n}_name"); cm.named(); pass(1.0); snap("${n}_up"); cm.close(); pass(.5)
        menu("저울"); tap("연습"); app.scale.startDemo(); pass(1.0); snap("${n}_pr"); pr.start(Game.BLIND); pass(5.0); snap("${n}_play"); pr.start(Game.STEP); pass(16.0); snap("${n}_line"); pr.close(); pr.tasting(r); pass(1.0); snap("${n}_taste"); pr.close()
    }
    @Test fun small() = look("w360dp-h740dp-port-notnight", "360")
    @Test fun bigText() = look("w360dp-h740dp-port-night", "big", 1.3f)
    @Test fun wide() = look("w892dp-h412dp-land-notnight", "wide")

    /** 진짜 통신: 주소, 출처, 오류 말 */
    @Test fun http() {
        val seen = mutableListOf<String>()
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { x -> val b = x.requestBody.readBytes().decodeToString(); seen += "${x.requestMethod} ${x.requestURI} ${x.requestHeaders.getFirst("Origin")} $b"
            val (c, t) = when (x.requestURI.path) { "/week" -> 200 to "{\"week\":\"2026-W52\"}"; "/submit" -> 429 to "{\"error\":\"limit\",\"message\":\"이번 주에 너무 많이 올렸어요\"}"; else -> 502 to "<html>" }; val o = t.toByteArray(); x.sendResponseHeaders(c, o.size.toLong()); x.responseBody.use { it.write(o) } }; start() }
        val n = HttpNet("http://127.0.0.1:${s.address.port}"); fun fail(p: String, b: JSONObject?) = try { runBlocking { n.call(p, b, true) }; error("no") } catch (e: NetError) { e }
        assertEquals("2026-W52", runBlocking { n.call("/week", null, true) }.getString("week")); assertTrue(seen[0], seen[0].startsWith("GET /week?beta=1 https://beta.keendult.com")); runBlocking { n.call("/week?w=a", null, false) }; assertTrue(seen[1], "GET /week?w=a https://pour.keendult.com" in seen[1])
        fail("/submit", JSONObject().put("nick", "가나")).let { assertEquals("limit", it.code); assertEquals("이번 주에 너무 많이 올렸어요", it.message) }; assertTrue("가나" in seen[2]); assertEquals("server", fail("/x", null).code); s.stop(0); assertEquals("", fail("/week", null).code)
    }
}
