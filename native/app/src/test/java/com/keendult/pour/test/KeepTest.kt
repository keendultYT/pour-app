package com.keendult.pour.test

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.Kept
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.recipeFrom
import com.keendult.pour.test.data.sharable
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.data.early
import com.keendult.pour.test.data.nextText
import com.keendult.pour.test.data.nextSetting
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Meter
import com.keendult.pour.test.scale.Phase
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

private fun lance(): Recipe { val a = JSONArray(File("../core/src/main/assets/recipes.json").readText()); return (0 until a.length()).firstNotNullOf { recipeFrom(a.getJSONObject(it))?.takeIf { r -> r.name == "랜스 더블블룸 · 15g" } } }

/** 앱이 꺼졌다 켜져도 이어지는지: 계산 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class KeepTest {
    /** [cut]초에 꺼지고 [ago]초 뒤 돌아옴. 저울은 그동안에도 물을 받음 */
    private fun run(cut: Double? = null, ago: Double = 0.0, until: Double = 400.0): Brew {
        val r = lance(); var b = Brew(r, 0.0); var x = 0.0; var gone = false
        b.tick(0.0, 0.0, true); b.ready(0.0, false)
        while (x < until && b.phase != Phase.DONE) {
            x += .1
            if (cut != null && !gone && b.time() >= cut) { gone = true; val o = JSONObject(b.keep().toString()); x += ago; b = Brew.from(o, x, ago)!! }
            b.tick(x, Brew.demo(r, x), true, x)
        }
        return b
    }

    @Test fun carriesOn() {
        val a = run(); val b = run(38.0, 14.0)
        assertTrue("끝까지 감", b.phase == Phase.DONE && a.phase == Phase.DONE)
        assertTrue(a.gaps.isEmpty()); assertNotNull(a.finished!!.score)
        assertEquals(1, b.gaps.size); assertEquals(38.0, b.gaps[0].from, .3); assertEquals(14.0, b.gaps[0].to - b.gaps[0].from, .4)
        assertEquals("시간", a.finished!!.seconds, b.finished!!.seconds, 1.0); assertEquals("물", a.finished!!.water, b.finished!!.water, 2.0)
        assertNull("점수 없음", b.finished!!.score)
        val rec = b.finished!!.toRecord(1_000_000L, null)
        assertTrue(rec.broken); assertFalse(rec.sharable); assertEquals(1, rec.gaps.size); assertNull(rec.score)
        assertTrue(a.finished!!.toRecord(1_000_000L, null).sharable)
        // 앞부분 곡선은 그대로 남음
        assertEquals(a.samples.filter { it.t < 37 }.size, b.samples.filter { it.t < 37 }.size)
    }
    /** 잠깐(5초 안) 멈춘 것은 빠진 데로 보지 않음 */
    @Test fun shortStop() { val b = run(38.0, 3.0); assertTrue(b.gaps.isEmpty()); assertNotNull(b.finished!!.score) }
    /** 여러 번, 여러 시점에 꺼져도 시계가 어긋나거나 멈추지 않음 */
    @Test fun anywhere() { val a = run().finished!!.seconds; for (c in 5..150 step 5) for (g in listOf(8.0, 40.0)) { val b = run(c.toDouble(), g); assertTrue("$c/$g 끝남", b.finished != null); assertTrue("$c/$g ${b.finished!!.seconds} $a", kotlin.math.abs(b.finished!!.seconds - a) < maxOf(3.0, g + 1)) } }

    @Test fun pausedStays() {
        val r = lance(); val b = Brew(r, 0.0); b.tick(0.0, 0.0, true); b.ready(0.0, false); var x = 0.0
        while (b.time() < 20) { x += .1; b.tick(x, Brew.demo(r, x), true, x) }
        b.pause(true); val c = Brew.from(JSONObject(b.keep().toString()), 500.0, 60.0)!!; c.tick(500.1, 40.0, true, 500.1)
        assertTrue(c.paused); assertEquals(b.time(), c.time(), .2); assertTrue(c.gaps.isEmpty())
    }
    @Test fun halts() {
        val r = lance(); val b = Brew(r, 0.0); b.tick(0.0, 0.0, true); b.ready(0.0, false); var x = 0.0
        while (b.time() < 60) { x += .1; b.tick(x, Brew.demo(r, x), true, x) }
        val c = Brew.from(JSONObject(b.keep().toString()), 9000.0, 0.0)!!; c.halt()
        val f = c.finished!!; assertEquals(60.0, f.seconds, .5); assertNull(f.score); val rec = f.toRecord(5L, null); assertTrue(rec.halted); assertEquals(5L, rec.date)
        val g = rec.grind("코만단테", "24", null); assertEquals(0, g.early); assertEquals("", g.nextText(listOf(g))); assertEquals("24", g.nextSetting(listOf(g)))
    }
    @Test fun freeMeter() {
        val m = Meter()
        fun w(t: Double) = minOf(200.0, t * 3)
        var x = 0.0; m.tick(0.0, 0.0, true, 0.0); m.start(0.0)
        while (x < 30) { x += .1; m.tick(x, w(x), true, x) }
        val n = Meter(); n.resume(JSONObject(m.keep(x).toString()), 1000.0, 20.0)
        x = 0.0; while (x < 30) { x += .1; n.tick(1000 + x, w(50 + x), true, 1000 + x) }
        assertEquals(80.0, n.time(1030.0), .3); assertEquals(1, n.gaps.size); assertEquals(30.0, n.gaps[0].from, .3); assertEquals(50.0, n.gaps[0].to, .3)
        n.stop(1030.0); assertTrue(n.finished!!.broken); assertTrue(n.finished!!.toRecord(1L, 15.0).broken)
    }
    @Test fun tenMinutes() {
        val k = Kept(JSONObject().put("at", 1_000_000L).put("run", JSONObject().put("t", 38).put("peak", 60)))
        assertFalse(k.old(1_000_000L + 599_000)); assertTrue(k.old(1_000_000L + 601_000)); assertEquals(52.0, k.time(1_014_000L), .01)
    }

    /** 알림 서비스: 켜지고, 내용이 바뀌고, 끝나면 사라짐 */
    @Test fun service() {
        val app = RuntimeEnvironment.getApplication() as PourApp; val nm = app.getSystemService(android.app.NotificationManager::class.java)
        app.guard.show(0.0, Now("랜스 더블블룸", 47.0, 90.2, "다음 1:00에 150g까지", .3))
        val i = shadowOf(app).nextStartedService; assertEquals(BrewService::class.java.name, i.component!!.className)
        val c = Robolectric.buildService(BrewService::class.java, i).create().startCommand(0, 1)
        fun note() = shadowOf(c.get()).lastForegroundNotification
        assertEquals("0:47 · 90g", note().extras.getString("android.title")); assertEquals("다음 1:00에 150g까지", note().extras.getString("android.text"))
        app.guard.show(1.5, Now("랜스 더블블룸", 48.5, 91.0, "11초 뒤", .3))
        assertEquals("0:48 · 91g", shadowOf(nm).getNotification(BrewService.ID).extras.getString("android.title"))
        app.guard.show(2.0, null); assertTrue("멈춤", shadowOf(c.get()).isStoppedBySelf); assertNull(BrewService.on); c.destroy()
        // 시작하자마자 끝난 경우에도 앞에 띄웠다가 바로 내림
        app.guard.show(9.0, Now("a", 1.0, 1.0, "b")); app.guard.stop()
        val d = Robolectric.buildService(BrewService::class.java, i).create().startCommand(0, 2); assertTrue(shadowOf(d.get()).isStoppedBySelf)
    }
}

/** 화면: 다시 열면 이어 갈지 묻는 창, 첫 안내 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class KeepAppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as PourApp
    /** 뷰모델이 쥔 앱 (시험에서는 화면의 앱과 다를 수 있음) */
    private val own get() = br.getApplication<PourApp>()
    private fun gone() = !own.running.on && !File(own.filesDir, "running.json").exists()
    private val br get() = ViewModelProvider(rule.activity)[BrewViewModel::class.java]
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun until(n: String, f: () -> Boolean) { for (i in 0..200) { if (f()) return; pass(.1); Thread.sleep(10) }; fail(n) }
    private fun leave(kind: String, agoMs: Long) {
        rule.mainClock.autoAdvance = false; pass(.5)
        val r = lance(); val b = Brew(r, 0.0); b.tick(0.0, 0.0, true); b.ready(0.0, false); var x = 0.0
        while (b.time() < 38) { x += .1; b.tick(x, Brew.demo(r, x), true, x) }
        val o = JSONObject().put("kind", kind).put("name", r.name).put("where", b.where).put("run", b.keep()).put("at", System.currentTimeMillis() - agoMs)
        File(app.filesDir, "running.json").writeText(o.toString()); rule.activityRule.scenario.recreate(); until("창") { shown("내리던 커피가 있어요") }; pass(1.0)
    }
    private fun shown(s: String) = rule.onAllNodesWithText(s, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(s: String) { rule.onAllNodes(hasText(s) and hasClickAction()).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); pass(1.0) }

    @Test fun resumes() {
        leave(Kept.BOOK, 14_000); rule.onRoot().captureRoboImage("build/shots/keep_ask.png")
        tap("이어서 내리기"); assertTrue("${br.open} ${br.active} ${br.ui?.guide}", br.open && br.active); assertTrue("${br.time()}", br.time() in 51.0..60.0)
        rule.onRoot().captureRoboImage("build/shots/keep_on.png"); br.close(); pass(.5)
        until("파일 지움") { gone() }
    }
    @Test fun savesHere() {
        leave(Kept.BOOK, 30 * 60_000); assertFalse(shown("이어서 내리기")); rule.onRoot().captureRoboImage("build/shots/keep_old.png")
        tap("여기까지만 저장"); until("기록") { own.records.list.value.any { it.halted } }; pass(1.0)
        val r = own.records.list.value.first { it.halted }; assertEquals(38.0, r.seconds, .5); assertTrue(System.currentTimeMillis() - r.date > 29 * 60_000)
        assertTrue(shown("까지만 저장했어요")); rule.onRoot().captureRoboImage("build/shots/keep_saved.png")
        until("파일 지움") { gone() }
    }
    @Test fun drops() { leave(Kept.SCALE, 14_000); tap("버리기"); assertFalse(app.holding); until("파일") { !File(app.filesDir, "running.json").exists() } }
    @Test fun scaleTab() { leave(Kept.SCALE, 14_000); tap("이어서 내리기"); val v = ViewModelProvider(rule.activity)[ScaleViewModel::class.java]; assertTrue("${v.ui}".take(300), v.ui.running); assertTrue("${v.time()}", v.time() in 51.0..60.0); v.reset(); v.reset(); pass(1.0); until("파일") { gone() } }
    /** 빠진 데가 있는 기록: 점선 · 안내 · 점수 없음 */
    @Test fun gapRecord() {
        rule.mainClock.autoAdvance = false; pass(.5); val r = lance(); var b = Brew(r, 0.0); var x = 0.0; var gone = false; b.tick(0.0, 0.0, true); b.ready(0.0, false)
        while (b.phase != Phase.DONE) { x += .1; if (!gone && b.time() > 62) { gone = true; val o = b.keep(); x += 14; b = Brew.from(o, x, 14.0)!! }; b.tick(x, Brew.demo(r, x), true, x) }
        kotlinx.coroutines.runBlocking { own.records.add(b.finished!!.toRecord(System.currentTimeMillis(), null, book = true)) }; pass(.5)
        rule.onAllNodes(hasText("레시피북") and hasClickAction()).onLast().performClick(); pass(1.0); tap("기록 1"); tap2("랜스 더블블룸"); assertTrue(shown("재지 못했어요")); rule.onRoot().captureRoboImage("build/shots/keep_gap.png")
    }
    private fun tap2(s: String) { rule.onAllNodes(hasText(s, substring = true) and hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); pass(1.0) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = NewApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class HelloTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as PourApp
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun shown(s: String) = rule.onAllNodesWithText(s, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun until(s: String) { for (i in 0..200) { if (shown(s)) { pass(.5); return }; pass(.1); Thread.sleep(10) }; fail(s) }
    private fun tap(s: String) { rule.onAllNodes(hasText(s, substring = true) and hasClickAction()).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); pass(1.0) }
    private fun shot(n: String) = rule.onRoot().captureRoboImage("build/shots/hello_$n.png")
    private val SIZES = listOf("w360dp-h640dp", "w412dp-h892dp", "w892dp-h412dp-land", "w800dp-h1280dp", "w1280dp-h800dp-land", "w673dp-h841dp")
    private fun sizes(n: String) { for (q in SIZES) { RuntimeEnvironment.setQualifiers("$q-xhdpi"); rule.activityRule.scenario.recreate(); pass(1.0); shot("${n}_${q.substringBefore("-land").replace("dp", "").replace("-", "")}") }; RuntimeEnvironment.setQualifiers("w412dp-h892dp-xhdpi"); rule.activityRule.scenario.recreate(); pass(1.0) }

    @Test fun scaleWay() {
        rule.mainClock.autoAdvance = false; until("어떻게 내리세요"); sizes("1"); tap("블루투스 저울로"); until("켜면 저절로 붙어요"); sizes("2")
        assertNull("설명을 보기 전에는 권한을 묻지 않음", shadowOf(rule.activity).lastRequestedPermission?.requestedPermissions?.toList())
        tap("저울 찾기"); pass(.5); assertNotNull(shadowOf(rule.activity).lastRequestedPermission)
        shadowOf(app).grantPermissions(*BLE_PERMS); pass(1.0); assertTrue(shown("폰의 블루투스를 켜") || shown("저울을 켜 주세요")); shot("3")
        shadowOf((app.getSystemService("bluetooth") as android.bluetooth.BluetoothManager).adapter).setEnabled(true); pass(1.0); assertTrue("켜짐", app.scale.bluetoothOn); until("저울을 켜 주세요"); shot("4")
        app.scale.startDemo(); pass(2.0); assertTrue(shown("연결됐어요")); shot("5"); tap("첫 레시피 내려 보기"); until("처음이면 이것부터"); shot("6"); app.scale.disconnect(); pass(1.0)
    }
    @Test fun bookWay() { rule.mainClock.autoAdvance = false; until("어떻게 내리세요"); tap("저울 연결 없이"); until("처음이면 이것부터"); assertTrue(rule.activity.getSharedPreferences("scale", 0).getBoolean("greeted", false)); rule.activityRule.scenario.recreate(); pass(1.0); assertFalse(shown("어떻게 내리세요")) }
    @Test fun later() { rule.mainClock.autoAdvance = false; until("어떻게 내리세요"); tap("블루투스 저울로"); tap("나중에 연결하기"); assertFalse(shown("켜면 저절로 붙어요")) }
    @Test fun restore() { rule.mainClock.autoAdvance = false; until("어떻게 내리세요"); tap("쓰던 기록 불러오기"); assertTrue(shown("백업")); shot("7") }
    /** 아래에 늘 바가 있는 기기에서도 단추가 다 보임 */
    @Test fun bars() {
        rule.mainClock.autoAdvance = false; until("어떻게 내리세요")
        for (q in listOf("w360dp-h640dp", "w800dp-h1280dp", "w1280dp-h800dp-land", "w892dp-h412dp-land")) {
            RuntimeEnvironment.setQualifiers("$q-xhdpi"); rule.activityRule.scenario.recreate()
            val v = rule.activity.findViewById<android.view.View>(android.R.id.content)
            val i = androidx.core.view.WindowInsetsCompat.Builder().setInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars(), androidx.core.graphics.Insets.of(0, 48, 0, 0)).setInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars(), androidx.core.graphics.Insets.of(0, 0, 0, 112)).build()
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(v) { w, _ -> val g = w as android.view.ViewGroup; for (n in 0 until g.childCount) androidx.core.view.ViewCompat.dispatchApplyWindowInsets(g.getChildAt(n), i); androidx.core.view.WindowInsetsCompat.CONSUMED }
            androidx.core.view.ViewCompat.dispatchApplyWindowInsets(v, i); pass(1.0)
            tap("블루투스 저울로"); val h = rule.onRoot().fetchSemanticsNode().boundsInRoot.bottom - 112
            listOf("저울 찾기", "나중에 연결하기").forEach { n -> val b = rule.onNode(hasText(n) and hasClickAction()).fetchSemanticsNode().boundsInRoot; assertTrue("$q $n ${b.bottom} > $h", b.bottom <= h && b.height > 60) }
            shot("bar_${q.take(12)}"); rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; pass(1.0); until("어떻게 내리세요")
        }
    }
}
