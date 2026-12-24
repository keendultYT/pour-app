package com.keendult.pour.test

import com.keendult.pour.test.data.Mm
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.keendult.pour.test.data.*
import com.keendult.pour.test.label.Near
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

private const val HOT = "테츠 10푸어 · 20g"
/** 저울로 내린 기록 하나 */
private fun rec(id: String, name: String = HOT, days: Int = 0, sec: Double = 214.0, more: JSONObject.() -> Unit = {}) = recordFrom(JSONObject().put("id", id).put("date", 1_798_000_000_000 - days * 86_400_000L).put("name", name).put("t", sec).put("w", 300).put("dose", 20).put("endKind", "cup").put("src", "dot").put("via", "scm").put("score", 88)
    .put("samples", JSONArray((0..100).map { i -> val t = i * sec / 100; JSONArray(listOf(t, minOf(300.0, (t / 17).toInt() * 30 + minOf(30.0, t % 17 * 6)))) }))
    .put("steps", JSONArray(listOf(JSONObject().put("name", "1차").put("target", 300).put("at", 0).put("endW", 300)))).apply(more))
private fun JSONObject.full(bean: String = "콜롬비아 핑크버번", set: String = "15") { put("beanName", bean); put("tempC", 93); put("grinder", "98L"); put("setting", set); put("flavors", JSONArray(listOf("자두", "홍차"))); put("memo", "조금 빨리 빠졌다. 다음에는 한 칸 가늘게 갈아 보기."); put("water", JSONObject().put("name", "삼다수")) }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class RecordLabelTest {
    @Test fun differences() {
        val a = rec("a") { full() }; val b = rec("b", days = 3, sec = 187.0) { full(set = "15.4"); put("tempC", 92.5); put("tds", 1.35); put("score", 81) }
        val m = compare(a, b).associateBy { it.name }
        assertEquals("−27초", m["시간"]!!.gap); assertEquals("+0.4", m["분쇄도"]!!.gap); assertEquals("−0.5℃", m["물 온도"]!!.gap); assertEquals("−7점", m["점수"]!!.gap)
        assertNull(m["TDS"]!!.a); assertEquals("", m["TDS"]!!.gap); assertTrue(m["레시피"]!!.same && m["원두"]!!.same && m["물"]!!.same && m["부은 물"]!!.same); assertNull(m["평가"])
        // 그라인더가 다르면 숫자끼리 빼지 않음 · 소수 둘째 자리도 그대로
        assertEquals("", compare(a, rec("c") { full(); put("grinder", "코만단테"); put("setting", "28") }).first { it.name == "분쇄도" }.gap)
        assertEquals("+0.05%", compare(b, rec("d") { put("tds", 1.4) }).first { it.name == "TDS" }.gap)
        assertTrue(compare(a, a).all { it.same })
    }
    private fun qr(b: android.graphics.Bitmap): String { val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width, b.height, px))), mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)).text }
    @Test fun labels() {
        val p = LabelPrinter(ApplicationProvider.getApplicationContext())
        val long = "에티오피아 예가체프 게뎁 첼베사 워카 사카로 G1 무산소 내추럴 72시간"
        val bean = Bean("b", "콜롬비아 핑크버번", "프릳츠", "자스민 · 복숭아 · 홍차"); val lb = Bean("l", long, "아주 긴 이름의 로스터리 커피 컴퍼니", "블루베리 · 딸기잼 · 밀크초콜릿 · 라벤더")
        val a = rec("a") { full(); put("shared", JSONObject().put("week", "2026-W52").put("id", "mxwk6c0m1ro7").put("key", "k").put("beta", true)) }
        val l = rec("l") { full(long, "28클릭 + 1/3"); put("grinder", "코만단테 C40 MK4 레드클릭스 니트로 블레이드") }; val none = rec("n", "저울 추출") {}
        for ((n, s) in listOf(
            "s" to RecordSpec(a, bean, "V60", Mm.SMALL, true), "s_long" to RecordSpec(l, lb, "하리오 V60 02", Mm.SMALL, true), "s_none" to RecordSpec(none, null, "", Mm.SMALL, true),
            "t" to RecordSpec(a, bean, "V60", Mm.LONG, true), "t_long" to RecordSpec(l, lb, "하리오 V60 02", Mm.LONG, true), "t_none" to RecordSpec(none, null, "", Mm.LONG, true),
            "n15" to RecordSpec(a, bean, "", Mm(50, 15), false), "n15_long" to RecordSpec(l, lb, "", Mm(50, 15), false), "n12" to RecordSpec(l, lb, "", Mm(40, 12), false), "n12_none" to RecordSpec(none, null, "", Mm(40, 12), false),
        )) {
            if (n == "t" || n == "t_long") for (m in Mm.ALL + Mm(35, 45) + Mm(50, 100)) for (dpi in listOf(300, 203)) { val a = p.art(s.copy(size = m), dpi); if (dpi == 300) a.pic.captureRoboImage("build/shots/rz_${n}_${m.key}.png"); if (m.h >= 40 && s.record.url != null && "QR" !in a.lost) assertEquals("$m $dpi", s.record.url, qr(a.pic)) }
            for (dpi in listOf(300, 203)) { val b = p.draw(s, dpi); if (dpi == 300) b.captureRoboImage("build/shots/rl_$n.png"); if (s.size == Mm.LONG && s.record.url != null) assertEquals(s.record.url, qr(b)) }
        }
    }
}

/** 기록 → 라벨 · 비교를 실제 앱에서 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class RecordToolsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val net = FakeNet()
    private val sh get() = ViewModelProvider(rule.activity)[ShelfViewModel::class.java]
    private val cm get() = ViewModelProvider(rule.activity)[CommunityViewModel::class.java]
    private val app get() = sh.getApplication<PourApp>()
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun until(what: String, ok: () -> Boolean) { for (i in 0..900) { if (ok()) return; Thread.sleep(10); pass(.1) }; error(what) }
    private fun tap(s: String) { val n = rule.onAllNodes(hasText(s) and hasClickAction()).onLast(); if (n.isDisplayed()) n.performClick() else n.performSemanticsAction(SemanticsActions.OnClick); pass(1.0) }
    private fun has(s: String) = rule.onAllNodes(hasText(s, substring = true), true).fetchSemanticsNodes().isNotEmpty()
    private fun see(vararg l: String) = l.forEach { assertTrue("$it 없음", has(it)) }
    private fun gone(vararg l: String) = l.forEach { assertFalse("$it 있음", has(it)) }
    private fun snap(n: String) { repeat(4) { Thread.sleep(80); pass(.2) }; rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/shots/rt_$n.png") }
    private fun back() { rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; pass(1.0) }
    /** 화면 스레드를 막지 않고 기다림. 막으면 앱의 저장과 서로 기다릴 수 있음 */
    private fun work(f: suspend () -> Unit) { val j = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).async { f() }; until("work") { j.isCompleted }; runBlocking { j.await() } }
    private fun begin(size: String? = null, font: Float = 1f, all: List<Record>) {
        rule.mainClock.autoAdvance = false; org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<PourApp>()).grantPermissions(*BLE_PERMS); pass(.5); app.net = net; app.radio = FakeRadio(linkedMapOf(Near("AA:2", "D110-A77") to FakeNiimbot(2304, 96, version = 204)))
        app.getSharedPreferences("printer", 0).edit().clear().commit(); app.getSharedPreferences("ui", 0).edit().putBoolean("seen_PRINT", true).commit()
        until("idle") { !cm.busy }; val app = this.app; work { app.backup.edit { it.remove("cmKeys"); it.remove("flags") }; app.records.load(); app.records.list.value.forEach { app.records.remove(it.id) }; all.forEach { app.records.add(it) } }
        if (size != null) { RuntimeEnvironment.setQualifiers("$size-xhdpi"); appFont(font); rule.activityRule.scenario.recreate(); pass(1.5) }
        until("load") { app.records.list.value.size == all.size }; pass(1.0); rule.onAllNodes(hasText("기록", substring = true) and hasClickAction()).onFirst().performClick(); pass(1.0)
        rule.onAllNodes(hasText(all.last().name) and hasClickAction()).onFirst().performClick(); pass(1.0)
    }
    private val some get() = listOf(rec("o", "랜스 더블블룸", 9, 170.0) { full("케냐 AA", "14") }, rec("b", days = 3, sec = 187.0) { full(set = "15.4"); remove("tempC"); put("score", 81) }, rec("a") { full() })

    @Test fun labelWithQr() {
        begin(all = some); see("라벨", "비교", "커뮤니티 기록 등록"); snap("detail"); tap("라벨"); gone("공유하고 QR"); snap("label"); tap("50 × 80"); tap("넣을 것"); see("이 기록을 공유하고 QR 넣기", "커뮤니티 목록에는 안 나와요"); snap("label_tall")
        // 도중에 그만두면 라벨로 돌아오고 QR은 그대로 없음
        tap("이 기록을 공유하고 QR 넣기"); assertNull(sh.sheet); see("어떤 이름으로 보일까요?"); back(); pass(.5); assertTrue(sh.sheet is Sheet.RecordLabel); see("이 기록을 공유하고 QR 넣기")
        tap("이 기록을 공유하고 QR 넣기"); tap("약속하고 계속"); assertFalse(cm.listed); snap("share"); tap("주소 만들기"); until("sent") { app.records.list.value.first { it.id == "a" }.url != null && cm.step == null }; pass(1.0)
        assertTrue(net.calls.last { it.first == "/submit" }.second!!.getBoolean("unlisted")); assertNull(cm.sheet); see("찍으면 누구나", "넣기", "빼기"); assertTrue((sh.sheet as Sheet.RecordLabel).let { it.size == Mm.LONG && it.qr }); snap("label_qr")
        // 좁은 프린터
        tap("인쇄"); until("near") { sh.desk.near.isNotEmpty() }; tap("D110-A77"); until("link") { sh.desk.printer != null }; assertTrue(sh.desk.narrow); snap("print"); tap("1장 인쇄"); until("done") { sh.desk.at == com.keendult.pour.test.label.Desk.At.DONE }; assertEquals(1, sh.desk.done)
    }
    /** 기록 화면 위의 인쇄 창: 폰 뒤로가기는 창만 한 단계씩 (2026-12-23 사용자) */
    @Test fun backClosesPanelFirst() {
        begin(all = some); tap("라벨"); tap("인쇄"); until("near") { sh.desk.near.isNotEmpty() }; tap("D110-A77"); until("link") { sh.desk.printer != null }
        back(); assertTrue("라벨로", sh.sheet is Sheet.RecordLabel); see("커뮤니티 기록 등록"); back(); assertNull(sh.sheet); see("커뮤니티 기록 등록")
        tap("라벨"); rule.activityRule.scenario.recreate(); pass(1.5); assertTrue(sh.sheet is Sheet.RecordLabel); back(); assertNull("다시 그린 뒤", sh.sheet); see("커뮤니티 기록 등록")
        back(); gone("커뮤니티 기록 등록")
    }
    /** 닫을 것이 없을 때: 한 번은 알리고, 바로 한 번 더 누르면 나감. 시간이 지나면 처음부터 */
    @Test fun leavingAsksOnce() {
        val msg = "한 번 더 누르면 앱이 닫혀요"; val d = { rule.activity.onBackPressedDispatcher.hasEnabledCallbacks() }
        begin(all = some); back(); gone("커뮤니티 기록 등록"); back(); gone(msg); assertTrue(d()); back(); see(msg); snap("leave"); assertTrue("두 번째는 시스템으로", !d())
        pass(3.0); gone(msg); assertTrue(d()); back(); see(msg); rule.activityRule.scenario.recreate(); pass(3.5); rule.onAllNodes(hasText("기록", substring = true) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); pass(1.0)
        rule.onAllNodes(hasText("랜스 더블블룸", substring = true) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(1.0); see("커뮤니티 기록 등록")
        back(); gone("커뮤니티 기록 등록", msg)
    }
    /** 원두가 많아도 고르기 창은 화면을 다 덮지 않고 닫기가 보임 */
    @Test fun longPickerHasClose() {
        begin(all = some.takeLast(1).map { it }); repeat(14) { i -> sh.shelf.put(com.keendult.pour.test.data.Bean("z$i", "원두 이름 $i", left = 100.0, total = 200.0, created = i + 1L)) }; pass(1.0)
        sh.picker = Picker(false, "원두 고르기", null, packs = true, none = "원두 고르지 않기") { _, _ -> }; pass(1.0); snap("pick_long")
        val x = rule.onNode(androidx.compose.ui.test.hasContentDescription("창 닫기")); assertTrue(x.isDisplayed()); val top = x.fetchSemanticsNode().boundsInRoot.top / rule.activity.resources.displayMetrics.density; assertTrue("창 위 $top", top > 60)
        x.performClick(); pass(1.0); assertNull(sh.picker); see("커뮤니티 기록 등록"); (0..13).forEach { sh.shelf.removeBean("z$it") }
    }
    @Test fun comparing() {
        begin(all = some); tap("비교"); see("비교할 기록", "같은 레시피", "다른 기록"); snap("pick"); rule.onAllNodes(hasText("3:07 · 98L 15.4") and hasClickAction()).onLast().performClick(); pass(1.0)
        see("두 추출 비교", "−27초", "+0.4", "−7점", "안 적음", "같은 것"); snap("result"); tap("다른 기록과 비교"); tap("랜스 더블블룸"); see("레시피", "케냐 AA", "−44초"); snap("result_other"); back(); gone("두 추출 비교"); see("커뮤니티 기록 등록")
        tap("비교"); tap("돌아가기"); gone("두 추출 비교")
    }
    @Test fun sameOnes() { begin(all = some); tap("비교"); rule.onAllNodes(hasText("3:07 · 98L 15.4") and hasClickAction()).onLast().performClick(); pass(1.0); rule.onNode(hasText("같은 것", substring = true) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); pass(.5); assertEquals(2, rule.onAllNodes(hasText("삼다수"), true).fetchSemanticsNodes().size) }
    @Test fun alone() { begin(all = some.takeLast(1)); tap("비교"); gone("비교할 기록"); see("비교할 다른 기록이 아직 없어요") }
    @Test fun small() { begin("w360dp-h740dp-port-night", 1.3f, some); snap("small_detail"); tap("비교"); snap("small_pick"); rule.onAllNodes(hasText("3:07 · 98L 15.4") and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(1.0); snap("small_result"); appFont(1f) }
    @Test fun wide() { begin("w841dp-h701dp-land", 1f, some); tap("비교"); rule.onAllNodes(hasText("3:07 · 98L 15.4") and hasClickAction()).onLast().performClick(); pass(1.0); snap("wide") }
}
