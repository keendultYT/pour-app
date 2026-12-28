package com.keendult.pour.test

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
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

class DexApp : QuietApp() { override val cheers get() = true }

/** 원두 도감: 나라 찾기, 세기, 지운 뒤, 새 산지 장면과 날아가기 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = DexApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class DexTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as PourApp
    private fun pass(sec: Double) { repeat((sec * 20).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(50) } }
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private fun shown(s: String) = rule.onAllNodesWithText(s, substring = true).fetchSemanticsNodes().isNotEmpty() || rule.onAllNodes(hasContentDescription(s, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun shot(n: String) = rule.onRoot().captureRoboImage("build/shots/dex_$n.png")
    private fun until(what: String, f: () -> Boolean) { for (i in 0..300) { if (f()) { pass(.2); return }; pass(.1); Thread.sleep(10) }; shot("stuck"); fail(what) }
    private fun tap(s: String) { rule.onAllNodes((hasText(s, substring = true) or hasContentDescription(s, substring = true)) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(.1) }
    private fun rec(id: String, bean: String?, name: String? = null, rating: Int = 0) = recordFrom(JSONObject().put("id", id).put("date", System.currentTimeMillis() - 60_000).put("name", "랜스 더블블룸 · 15g").put("t", 130).put("w", 225).put("dose", 15).put("samples", JSONArray()).put("beanId", bean ?: JSONObject.NULL).put("beanName", name ?: JSONObject.NULL).put("taste", JSONObject().put("rating", rating)))

    @Test fun reads() {
        assertEquals(listOf("베트남"), Bean("a", "x", origin = "베트남").lands()); assertEquals(listOf("태국"), Bean("a", "도이창 무산소").lands()); assertEquals("베트남", parseTitle("베트남 달랏 게이샤 워시드 200g").origin); assertEquals("태국", parseTitle("Thailand Chiang Mai 내추럴").origin)
        assertEquals(listOf("에티오피아"), Bean("a", "예가체프 G1", region = "예가체프").lands()); assertEquals(setOf("브라질", "콜롬비아"), Bean("a", "아침 블렌드(브라질, 콜롬비아)", origin = "브라질").lands().toSet()); assertEquals("이름의 다른 나라는 안 셈", listOf("콜롬비아"), Bean("a", "콜롬비아 파나마 게이샤", origin = "콜롬비아").lands())
        assertEquals(listOf("무산소", "내추럴"), Bean("a", "x", process = "무산소 내추럴").ways()); assertEquals(listOf("세미워시드"), Bean("a", "x", process = "세미 워시드").ways()); assertTrue(Bean("a", "하우스 블렌드").lands().isEmpty())
        assertEquals("케냐를", eul("케냐")); assertEquals("브라질을", eul("브라질")); assertEquals("중국 윈난을", eul("중국 윈난")); val all = AREAS.flatMap { it.second }; assertEquals(23, all.size); assertEquals(all.toSet(), com.keendult.pour.test.ui.LAND_NAMES)
        assertEquals(0f, fillOf(0)); assertEquals(1f, fillOf(10)); assertTrue((1..9).all { fillOf(it) < fillOf(it + 1) })
    }

    @Test fun counts() {
        val ke = Bean("ke", "케냐 AA", origin = "케냐", process = "워시드", left = 100.0); val m = dexOf(listOf(rec("1", "ke"), rec("2", "ke"), rec("3", null), rec("4", SAMPLE), rec("5", null, "브라질 세하도")), listOf(ke), emptyMap())
        assertEquals(setOf("1", "2", "5"), m.keys); assertEquals(2, Dex(m).lands["케냐"]); assertEquals(2, Dex(m).ways["워시드"]); assertEquals(1, Dex(m).lands["브라질"])
        assertEquals("기록과 원두를 지워도 그대로", m, dexOf(emptyList(), emptyList(), m)); assertEquals("원두만 지워도 그대로", m["1"], dexOf(listOf(rec("1", "ke")), emptyList(), m)["1"]); assertEquals("원두를 바꾸면 따라감", listOf("태국"), dexOf(listOf(rec("1", "th")), listOf(Bean("th", "도이창")), m)["1"]!!.lands)
        assertEquals(m, m.mapValues { Stamp.of(it.value.text) })
    }

    @Test fun opens() {
        rule.mainClock.autoAdvance = false; val sh = of<ShelfViewModel>(); val dx = of<DexViewModel>(); until("준비") { sh.shelf.ready.value }
        runBlocking { sh.shelf.beans.value.forEach { sh.shelf.removeBean(it.id) }; app.records.load(); app.records.list.value.forEach { app.records.remove(it.id) }; app.backup.load(); app.backup.edit { it.remove("dex") } }; val old = System.currentTimeMillis() - 12 * 86_400_000L
        runBlocking { app.shelf.put(Bean("et", "예가체프 아리차", origin = "에티오피아", region = "예가체프", process = "워시드", roast = old, left = 100.0, total = 200.0)); app.shelf.put(Bean("vn", "베트남 달랏 게이샤", origin = "베트남", process = "무산소", roast = old, left = 200.0, total = 200.0)); for (i in 1..12) app.records.add(rec("e$i", "et", "예가체프 아리차", i % 5 + 1)) }
        until("다 셈") { dx.dex.lands["에티오피아"] == 12 }; dx.told(); pass(1.0)
        // 도감이 생기기 전에 마신 것: 처음 셀 때는 채워만 두고 알리지 않음
        runBlocking { app.backup.edit { it.remove("dex") } }; app.getSharedPreferences("ui", 0).edit().remove("dexSeed").commit(); dx.see(app.records.list.value, app.shelf.beans.value, false); pass(2.0); assertEquals(12, dx.dex.lands["에티오피아"]); assertNull("전에 마신 것은 알리지 않음", dx.born)
        val tr = of<TriedViewModel>(); while (tr.queue.isNotEmpty()) tr.told(tr.queue[0]); tap("원두/도감"); pass(.6); sh.showPart(3); pass(.8); shot("1"); assertTrue(shown(com.keendult.pour.test.ui.whole("산지 23곳 중 1곳")) && shown("다음은 베트남") && shown("가득 채웠어요") && shown("케냐, 아직"))
        tap("에티오피아, 가득"); pass(1.0); shot("2"); assertTrue(shown("모두 12잔 마셨어요") && shown("가장 맛있었던 한 잔") && shown("예가체프 아리차")); dx.at = null; pass(.8)
        tap("다음은 베트남"); pass(1.0); shot("3"); assertTrue(shown("한 잔이면 열려요")); tap("이 원두로 내리기"); pass(.8); val br = of<BrewViewModel>(); br.start(of<RecipeViewModel>().book.all.first()); assertEquals("고른 원두가 들어가 있음", "vn", br.setup.bean); br.close(); pass(.6)
        tap("원두/도감"); pass(.6); dx.at = "태국"; pass(1.0); shot("4"); assertTrue(shown("아직 만나지 못했어요")); dx.at = null; pass(.5)
        runBlocking { app.records.add(rec("v1", "vn", "베트남 달랏 게이샤")) }; until("새 산지") { dx.born != null }; for (i in 0..5) { pass(if (i == 0) .5 else .45); shot("b$i") }; pass(1.0); shot("b9"); assertTrue(shown("베트남을 처음 만났어요")); tap("도감에 넣기"); for (i in 0..7) { pass(.15); shot("f$i") }
        until("닿음") { dx.fly == null }; pass(1.5); shot("5"); assertTrue(shown("베트남, 1잔")); assertEquals(2, dx.dex.lands.size); assertNull(dx.born)
        until("백업에") { runBlocking { app.backup.export(1) }.contains("\"dex\"") }; runBlocking { app.shelf.removeBean("vn"); app.records.remove("v1") }; pass(1.0); assertEquals("지워도 줄지 않음", 1, dx.dex.lands["베트남"])
        dx.part = 1; pass(.6); shot("6"); assertTrue(shown("워시드, 12잔") && shown("허니, 아직")); tap("워시드, 12잔"); pass(1.0); shot("7")
    }
}
