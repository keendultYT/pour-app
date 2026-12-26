package com.keendult.pour.test

import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** 시험에 쓰는 지어낸 카드 */
internal val CARD = listOf("에티오피아 구지", "물결 로스터스 브루잉 가이드", "원두  15g", "물  240g", "물 온도  93℃", "분쇄도  중간 굵기", "0:00  40g", "0:40  120g", "1:20  190g", "1:50  240g", "2분 40초 안에 마무리해 주세요")
internal fun glimpses(l: List<String>) = l.mapIndexed { i, x -> Glimpse(x, 40f, 40f + 60f * i, 30f, 16f * x.length) }

/** 로스터리 권장 레시피: 읽기, 저장, 이어 쓰기, 그대로 내리기 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class RoastTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as QuietApp
    private fun pass(sec: Double) { repeat((sec * 20).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(50) } }
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private fun shown(s: String) = rule.onAllNodes(hasText(s, substring = true) or hasContentDescription(s, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun shot(n: String) = rule.onRoot().captureRoboImage("build/shots/roast_$n.png")
    private fun until(what: String, f: () -> Boolean) { for (i in 0..300) { if (f()) { pass(.2); return }; pass(.1); Thread.sleep(10) }; shot("stuck"); fail(what) }
    private fun tap(s: String) { rule.onAllNodes((hasText(s, substring = true) or hasContentDescription(s, substring = true)) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(.3) }
    private fun see(vararg s: String) = readCard(glimpses(s.toList())).card
    private fun photo(): Uri { val f = File.createTempFile("card", ".jpg"); val b = android.graphics.Bitmap.createBitmap(600, 760, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFBF7EE.toInt()) }; val p = android.graphics.Paint().apply { textSize = 28f }; android.graphics.Canvas(b).run { glimpses(CARD).forEach { drawText(it.text, it.x, it.y + 26, p) } }; f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }; return Uri.fromFile(f) }

    @Test fun reads() {
        val a = see(*CARD.toTypedArray())
        assertEquals(15.0, a.dose!!, 0.0); assertEquals(240.0, a.water!!, 0.0); assertEquals("93℃", a.temp); assertEquals("중간 굵기", a.grind); assertEquals(160.0, a.end!!, 0.0)
        assertEquals(listOf<Pair<Double?, Double>>(0.0 to 40.0, 40.0 to 120.0, 80.0 to 190.0, 110.0 to 240.0), a.pours)
        // 한 번에 붓는 양으로 적은 카드는 누적으로
        val b = see("Coffee 20g", "Water 300ml", "Temp 92-94°C", "Grind size: medium", "Bloom 0:00 60g", "2nd pour 0:45 120g", "3rd pour 1:30 120g", "Total time 3:00")
        assertEquals(listOf(60.0, 180.0, 300.0), b.pours.map { it.second }); assertEquals("92~94℃", b.temp); assertEquals(180.0, b.end!!, 0.0); assertEquals("medium", b.grind)
        // 물이 없으면 비율로, 시각이 없으면 비워 둠. g 뒤의 시간은 붓는 때로 치지 않음
        val c = see("원두 18g", "비율 1:15", "뜸 40g 30초", "1차 150g", "2차 270g"); assertEquals(270.0, c.water!!, 0.0); assertEquals(listOf(0.0, null, null), c.pours.map { it.first })
        // 두 칸 표와 문장으로 적은 카드: 다음 줄로 넘어간 양, 한 번에 붓는 양, 끝나는 시간 범위. 희석하는 물은 뺌
        fun g(t: String, x: Int, y: Int) = Glimpse(t, x.toFloat(), y.toFloat(), 26f, 100f)
        val t = readCard(listOf(g("원두", 54, 501), g("20g", 210, 503), g("추천 드리퍼", 420, 500), g("오리가미", 608, 500), g("추출 온도", 54, 562), g("91도", 212, 564), g("추출 시간", 54, 623), g("2분 -3분", 214, 625), g("추천 정수", 420, 623), g("생수", 609, 623), g("추출 양", 54, 684), g("200ml", 213, 686), g("추천 분쇄도", 420, 684), g("900미크론", 610, 684),
            g("1. 드리퍼에 필터를 넣고 뜨거운 물 100ml로 린싱해 주세요.", 52, 868), g("2. 추천 분쇄도로 원두를 20g 분쇄 후", 52, 935), g("드리퍼에 부어 주세요.", 82, 969), g("3. 타이머 시작과 함께 10초 동안", 52, 1035), g("추천 물 온도로 50ml를 부어 주세요.", 82, 1069), g("4. 타이머가 30초가 되면 15초 동안 70ml 물을 부어 주세요.", 52, 1136), g("5. 타이머가 1:10초가 되면 15초 동안 80ml 물을 부어 주세요.", 52, 1202),
            g("6. 물은 2분 -3분 사이 빠지게 돼요.", 52, 1269), g("#. HOT은 물을 120ml 부어 희석해 주세요.", 52, 1336), g("분쇄도를 조여 주세요", 82, 1470))).card
        assertEquals(RoastCard("", "", 20.0, 200.0, "91℃", "900미크론", "오리가미", 120.0, 180.0, listOf(0.0 to 50.0, 30.0 to 120.0, 70.0 to 200.0)), t); assertEquals("2:00~3:00", t.ends)
        assertEquals(t, CardDraft(t, true).build()); assertEquals(t, RoastCard.from(t.json())); CardDraft(t, true).run { end = "3:00~2:00"; assertNull(build()); end = "2:30"; assertNull(build()!!.till) }; t.recipe(Bean("b", "가", total = 1.0, left = 1.0))!!.run { assertEquals(120.0, endMin!!, 0.0); assertEquals(180.0, endMax!!, 0.0) }
        // 레시피가 아닌 글에서는 지어내지 않음
        assertFalse(see("에티오피아 예가체프 200g", "19,000원", "로스팅 2026.12.20", "맛있게 드세요").numbers); assertFalse(readCard(emptyList()).card.numbers)
    }
    @Test fun links() {
        assertEquals("https://a.example/x?y=1", webUrl("이거 보세요 https://a.example/x?y=1")); assertEquals("https://roaster.example/guji", webUrl("roaster.example/guji"))
        listOf("", "그냥 글", "javascript:alert(1)", "intent://x#Intent;end", "file:///sdcard/a").forEach { assertNull(it, webUrl(it)) }
        assertNull(RoastCard.from(JSONObject("{\"url\":\"file:///data/x\",\"pic\":\"../../shelf\"}")))
    }
    @Test fun keeps() {
        val c = RoastCard("https://a.example/x", "cabc", 15.0, 240.0, "93℃", "중간", "V60", 160.0, null, listOf(0.0 to 40.0, null to 240.0)); val b = Bean("b1", "구지", "물결", total = 200.0, left = 200.0, created = 5, card = c)
        assertEquals(c, beanFrom(JSONObject(b.toJson().toString())).card); assertNull(beanFrom(b.copy(card = null).toJson()).card)
        assertEquals(c, lastCard(listOf(b), "구 지", "")); assertNull(lastCard(listOf(b), "구지", "다른 곳")); assertNull(lastCard(listOf(b), "", ""))
        val r = c.recipe(b)!!; assertEquals("로스터리 권장 · 구지", r.name); assertTrue(r.free); assertEquals("2:40", r.end); assertNull(c.copy(dose = null).recipe(b)); assertNull(c.copy(pours = emptyList()).recipe(b))
    }
    @Test fun wholeWay() {
        val sh = of<ShelfViewModel>(); val br = of<BrewViewModel>(); until("ready") { sh.shelf.ready.value }; app.seen = glimpses(CARD)
        val d = BeanDraft(null).apply { name = "에티오피아 구지 내추럴"; roaster = "물결 로스터스"; roast = today0() - 3 * 86_400_000L; level = "약" }; sh.sheet = Sheet.BeanForm(d); pass(1.0)
        shot("0form"); rule.onNodeWithText("직접 적기", useUnmergedTree = true).let { n -> try { n.performScrollTo() } catch (_: Throwable) { rule.onAllNodesWithText("앨범", useUnmergedTree = true).onLast().performScrollTo() } }; pass(.6); shot("1slot")
        sh.cards.photo(photo(), false, null) { d.card = it }; until("hits") { sh.cards.hits.isNotEmpty() }; pass(.9); shot("2read"); until("form") { sh.cards.at == CardDesk.At.FORM }; pass(.6); shot("3form")
        assertTrue(shown("못 읽었어요")); assertEquals("", sh.cards.draft!!.drip); sh.cards.draft!!.rows[1] = "0:40" to "30"; tap("이 원두에 넣기"); assertTrue(shown("커야 해요")); assertNotNull(sh.cards.at)
        sh.cards.draft!!.rows[1] = "0:40" to "120"; tap("이 원두에 넣기"); until("kept") { sh.cards.at == null && d.card != null }; pass(.6); shot("4kept"); assertTrue(sh.cards.has(d.card!!))
        sh.saveBean(d); pass(.5); val b = sh.shelf.beans.value.first(); assertEquals(4, b.card!!.pours.size)
        // 같은 원두를 다시 등록하면 이어짐, 빼면 안 이어짐
        val e = BeanDraft(null).apply { name = "에티오피아 구지 내추럴" }; assertEquals(b.card, sh.cardOf(e)); e.cardOff = true; assertNull(sh.cardOf(e))
        kotlinx.coroutines.runBlocking { sh.cards.sweep(emptySet()) }; assertTrue("막 넣은 사진은 안 지움", sh.cards.has(b.card!!))
        kotlinx.coroutines.runBlocking { sh.cards.sweep(setOf(b.card!!.pic), System.currentTimeMillis() + 200_000_000L) }; assertTrue(sh.cards.has(b.card!!))
        tap("원두/도감"); sh.showPart(0); sh.goTo = BeanKey(b.id); pass(1.2); assertTrue(shown("원본 보기")); shot("5bean")
        tap("원본 보기"); until("pic") { sh.cards.at == CardDesk.At.PIC }; pass(.5); shot("6pic"); sh.cards.close(); pass(.5)
        // 레시피북에서 고를 때도 맨 앞에
        br.later = b.id; tap("레시피북"); pass(1.0); assertTrue(shown("이 원두의 로스터리 권장")); shot("7book"); tap("이 원두의 로스터리 권장"); pass(1.0)
        assertTrue(br.open); assertEquals("roast:${b.id}", br.recipe!!.id); assertEquals(b.id, br.setup.bean); assertEquals(93.0, br.setup.temp!!, 0.0); shot("8prep")
        br.close(); pass(.3); val u = b.copy(id = "b2", card = RoastCard("https://roaster.example/guji")); sh.shelf.put(u); tap("원두/도감"); sh.goTo = BeanKey("b2"); pass(1.2); assertTrue(shown("roaster.example")); assertFalse(shown("이대로 내리기")); shot("9link")
    }
}
