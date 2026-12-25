package com.keendult.pour.test

import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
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
import java.io.File
import java.util.Calendar

internal fun day(y: Int, m: Int, d: Int, h: Int = 12, n: Int = 0) = Calendar.getInstance().run { clear(); set(y, m - 1, d, h, n); timeInMillis }
/** 시험에 쓰는 지어낸 카페 */
internal val CAFES = listOf(
    Cafe("c1", "언덕 로스터스", "서울", "서울 마포구", true, "", listOf(Visit(day(2026, 12, 6), "에티오피아 필터", By.RECEIPT), Visit(day(2026, 11, 2), "오늘의 필터"))), Cafe("c2", "파도 로스터리", "부산", "부산 영도구", true, "", listOf(Visit(day(2026, 11, 23)))),
    Cafe("c3", "솔밭 커피", "강원", "강원 강릉시", false, "", listOf(Visit(day(2026, 9, 14), "플랫 화이트", memo = "창가 자리가 좋았어요"))), Cafe("c4", "The Long Quiet Morning Coffee House", "제주", "", false, "", listOf(Visit(day(2026, 8, 30)))),
)

/** 카페 도장: 영수증 읽기, 체인점, 날짜, 같은 가게, 장면과 날아가기 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class CafeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as QuietApp
    private fun pass(sec: Double) { repeat((sec * 20).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(50) } }
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private fun shown(s: String) = rule.onAllNodes(hasText(s, substring = true) or hasContentDescription(s, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun shot(n: String) = rule.onRoot().captureRoboImage("build/shots/cafe_$n.png")
    private fun until(what: String, f: () -> Boolean) { for (i in 0..300) { if (f()) { pass(.2); return }; pass(.1); Thread.sleep(10) }; shot("stuck"); fail(what) }
    private fun tap(s: String) { rule.onAllNodes((hasText(s, substring = true) or hasContentDescription(s, substring = true)) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(.1) }
    private fun rows(vararg s: String) = s.mapIndexed { i, x -> Glimpse(x, 20f, 40f * i, 24f) }
    private val now = day(2026, 12, 25, 18)
    private fun slip(vararg s: String) = readSlip(rows(*s), now)
    /** 찍은 날짜가 든 사진 */
    private fun photo(exif: String?): Uri { val f = File.createTempFile("photo", ".jpg"); val b = android.graphics.Bitmap.createBitmap(300, 400, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFB98A62.toInt()) }; f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        if (exif != null) android.media.ExifInterface(f).run { setAttribute(android.media.ExifInterface.TAG_DATETIME_ORIGINAL, exif); saveAttributes() }; return Uri.fromFile(f) }

    @Test fun receipts() {
        val a = slip("모퉁이 커피", "서울 성동구 서울숲길 00", "2026-12-25 14:32", "케냐 AA 필터  7,000", "케냐 AA 200g  1  19,000", "합계  26,000", "신용카드 0000-00**-****-0000", "승인번호 00000000")
        assertEquals("모퉁이 커피", a.name); assertEquals("서울", a.region); assertEquals("서울 성동구", a.place); assertEquals(day(2026, 12, 25, 14, 32), a.t); assertEquals(listOf("케냐 AA 필터"), a.menu); assertEquals(listOf("케냐 AA 200g"), a.beans)
        val b = slip("[ 영 수 증 ]", "상호 : (주)파도로스터리  대표 : 아무개", "사업자번호 000-00-00000", "주소 : 부산광역시 영도구 어딘가로 1", "TEL 051-000-0000", "판매일시 2026/11/23 (월) 15:01:22", "상품명  단가  수량  금액", "아이스 필터 커피  6,500  2  13,000", "샷추가  500", "부가세  1,182", "받을금액  13,000")
        assertEquals("파도로스터리", b.name); assertEquals("부산 영도구", b.place); assertEquals(day(2026, 11, 23, 15, 1), b.t); assertEquals(listOf("아이스 필터 커피"), b.menu); assertTrue(b.beans.isEmpty())
        // 결제 화면 캡처처럼 이름표가 줄로 있는 것, 이름과 값이 따로 읽힌 것
        val c = readSlip(listOf(Glimpse("가맹점명", 20f, 10f, 24f), Glimpse("솔밭 커피", 300f, 12f, 24f), Glimpse("거래일시", 20f, 60f, 24f), Glimpse("26.09.14 11:20", 300f, 61f, 22f), Glimpse("에티오피아", 20f, 100f, 24f), Glimpse("6,000", 300f, 103f, 24f)), now)
        assertEquals("솔밭 커피", c.name); assertEquals(day(2026, 9, 14, 11, 20), c.t); assertEquals(listOf("에티오피아"), c.menu)
        assertNull("앞날은 안 씀", slip("가게", "2027-03-01").t); assertNull("없는 날", slip("가게", "2026-13-40").t); assertNull("전화번호는 날짜가 아님", slip("커피", "02-1234-5678").t); assertEquals(Slip(), slip())
        assertEquals("경기" to "경기 광주시", placeOf("경기도 광주시 어딘가로 1")); assertEquals("광주" to "광주 동구", placeOf("광주광역시 동구 어딘가로")); assertEquals("강원" to "강원 강릉시", placeOf("강원특별자치도 강릉시 어딘가")); assertNull(placeOf("맛있는 커피 한 잔"))
    }

    @Test fun names() {
        for (s in listOf("스타벅스 성수점", "메가MGC커피 어디점", "텐퍼센트 스페셜티 커피", "STARBUCKS", "투썸 플레이스")) assertTrue(s, isChain(s)); for (s in listOf("모퉁이 커피", "언덕 로스터스", "큰 스페셜티")) assertFalse(s, isChain(s))
        assertEquals("hill", artOf("언덕 로스터스")); assertEquals("moon", artOf("달빛 커피")); assertEquals("wave", artOf("파도 로스터리")); assertEquals("같은 이름은 늘 같은 그림", artOf("모퉁이 커피"), artOf("모퉁이커피")); assertTrue(listOf("모퉁이", "가나", "다라마", "Kopi", "무명").all { artOf(it) in ARTS })
        assertEquals(REGION_NAMES.toSet(), com.keendult.pour.test.ui.KOREA.keys); val l = CAFES; assertEquals(l, cafesOf(org.json.JSONArray(l.map { it.json() }))); assertEquals("c1", l.same("언덕로스터스", "")!!.id); assertNull(l.same("언덕 로스터스", "대구"))
    }

    @Test fun stamps() {
        rule.mainClock.autoAdvance = false; val sh = of<ShelfViewModel>(); val dx = of<DexViewModel>(); val cf = of<CafeViewModel>(); until("준비") { sh.shelf.ready.value }; runBlocking { app.backup.load(); app.backup.edit { it.remove("cafes") } }
        tap("원두/도감"); pass(.6); sh.showPart(3); pass(.6); tap("카페 0"); pass(.8); shot("1"); assertTrue(shown("첫 도장을 찍어 볼까요?") && shown("다녀온 지역 0 / 17")); tap("도장 찍기"); pass(1.0); shot("2"); assertTrue(shown("영수증 찍기") && shown("직접 적기")); cf.ask = false; pass(.6)
        // 영수증
        val t = System.currentTimeMillis() - 3 * 86_400_000L; val f = { p: String -> java.text.SimpleDateFormat(p, java.util.Locale.US).format(t) }
        app.seen = rows("모퉁이 커피", "서울 성동구 서울숲길 00", f("yyyy-MM-dd") + " 14:32", "케냐 AA 필터  7,000", "케냐 AA 200g  19,000", "합계  26,000"); app.slow = 1500; cf.receipt(photo(null), false); until("읽는 중") { cf.at == CafeViewModel.At.READ }; pass(.5); shot("3"); assertTrue(shown("영수증 읽는 중"))
        until("다 읽음") { cf.at == CafeViewModel.At.FORM }; pass(1.0); shot("4"); assertEquals("모퉁이 커피", cf.draft!!.name); assertEquals("서울", cf.draft!!.region); assertEquals(today0(t), today0(cf.draft!!.day)); assertTrue(shown("영수증에 찍힌 날짜") && shown("산 원두 케냐 AA 200g")); app.slow = 0
        tap("도장 찍기"); until("찍힘") { cf.won != null }; for (i in 0..9) { shot("s$i"); pass(.15) }; pass(2.0); shot("5"); assertTrue(shown("새 카페. 모퉁이 커피. 서울 지역이 처음 열렸어요")); tap("도장판에 넣기"); for (i in 0..5) { pass(.15); shot("f$i") }
        until("닿음") { cf.fly == null }; pass(1.2); shot("6"); assertTrue(shown("도장 1개") && shown("모퉁이 커피, 서울 성동구") && shown("다녀온 지역 1 / 17"))
        // 사진: 찍은 날짜. 같은 가게면 한 번 더 다녀온 것으로
        cf.photo(photo("2026:11:20 10:00:00")); until("사진") { cf.at == CafeViewModel.At.FORM }; pass(.8); assertEquals(day(2026, 11, 20, 10), cf.draft!!.day); assertTrue(shown("사진을 찍은 날짜")); cf.draft!!.name = "모퉁이커피"; cf.draft!!.menu = "라테"; pass(.3); shot("7"); tap("도장 찍기"); until("두 번째") { cf.won != null }; assertFalse(cf.won!!.first); assertEquals(2, cf.won!!.cafe.visits.size); pass(3.0); shot("8"); tap("닫기"); pass(1.0); assertEquals(1, cf.cafes.size); assertNotNull(cf.cafes[0].visits[1].pic); assertEquals("영수증 사진은 안 남김", null, cf.cafes[0].visits[0].pic)
        tap("모퉁이 커피, 서울"); pass(1.0); shot("9"); assertTrue(shown("2번 다녀왔어요") && shown("라테")); dx.at = null; pass(.6)
        // 날짜 없는 사진은 오늘, 못 읽은 영수증은 직접
        cf.photo(photo(null)); until("날짜 없음") { cf.at == CafeViewModel.At.FORM }; assertEquals(today0(), today0(cf.draft!!.day)); cf.close(); app.seen = null; cf.receipt(photo("2026:10:03 09:00:00"), false); until("못 읽음") { cf.at == CafeViewModel.At.FORM }; pass(.8); shot("10"); assertTrue(shown("글자를 읽지 못했어요")); assertEquals("사진 날짜로", day(2026, 10, 3, 9), cf.draft!!.day); cf.close(); pass(.6)
        // 체인점
        app.seen = rows("텐퍼센트 스페셜티 커피 어디점", "아메리카노  3,000"); cf.receipt(photo(null), false); until("체인") { cf.at == CafeViewModel.At.CHAIN }; pass(.8); shot("11"); assertTrue(shown("체인점은 도장판에 모으지 않아요")); tap("체인점이 아니에요"); pass(.6); assertEquals(CafeViewModel.At.FORM, cf.at); cf.close(); cf.hand(); cf.draft!!.name = "스타벅스"; cf.stamp(); pass(.5); assertEquals(CafeViewModel.At.CHAIN, cf.at); tap("알겠어요"); pass(.6); assertNull(cf.at); assertEquals(1, cf.cafes.size)
        // 고치기, 하루 빼기, 지우기
        cf.edit(cf.cafes[0]); cf.draft!!.name = "모퉁이 커피 성수"; cf.draft!!.art = "cat"; pass(.8); shot("12"); cf.stamp(); until("고침") { cf.cafes[0].name == "모퉁이 커피 성수" }; assertEquals("cat", cf.cafes[0].art); assertEquals(2, cf.cafes[0].visits.size); assertNull(cf.won)
        assertTrue(runBlocking { app.backup.export(1) }.contains("모퉁이 커피 성수")); cf.dropVisit(cf.cafes[0].id, cf.cafes[0].visits[1].t); until("뺌") { cf.cafes[0].visits.size == 1 }; cf.remove(cf.cafes[0].id); until("지움") { cf.cafes.isEmpty() }
    }
}
