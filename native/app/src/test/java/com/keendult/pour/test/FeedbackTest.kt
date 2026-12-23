package com.keendult.pour.test

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.Trail
import com.keendult.pour.test.scale.Kind
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** 의견 보내기 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h915dp-port-xhdpi")
class FeedbackTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val fb get() = androidx.lifecycle.ViewModelProvider(rule.activity)[FeedbackViewModel::class.java]
    private val app get() = fb.getApplication<PourApp>()
    private val net = FakeNet()
    private val told get() = net.calls.filter { it.first == "/feedback" }.map { it.second!! }
    private fun pass(s: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((s * 20).toInt()) { rule.mainClock.advanceTimeBy(50); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS) }; Thread.sleep(60); ShadowLooper.idleMainLooper(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(200) }
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(1.0) }
    private fun shot(n: String) { rule.onRoot().captureRoboImage("build/shots/tell_$n.png") }
    private fun seen(s: String, n: Int = 1) = rule.onAllNodesWithText(s, substring = true).assertCountEquals(n)
    private fun begin() { rule.mainClock.autoAdvance = false; pass(.5); app.net = net; File(app.filesDir, "feedback").deleteRecursively(); pass(.5) }

    @Test fun fromSettings() {
        begin(); tap(hasContentDescription("설정")); tap(hasText("의견 보내기")); shot("1")
        rule.onAllNodes(hasText("보내기") and hasClickAction()).onLast().assertIsNotEnabled()
        tap(hasText("바라는 점")); fb.text = "컵 이름을 사진으로 넣고 싶어요"; fb.reply = "keen_dult"; pass(.5)
        fb.close(); pass(1.0); fb.open(); pass(1.0); seen("컵 이름을 사진으로"); fb.pickPlace("커핑"); pass(.3); shot("2")
        tap(hasText("같이 보내는 정보")); seen("앱 사용 로그", 2); seen("저울 신호", 0); shot("3")
        tap(hasText("보낼 내용 전부 보기")); seen("화면 · 저울"); shot("4"); tap(hasText("돌아가기"))
        fb.send(); pass(1.0); seen("접수 번호 12번"); shot("5")
        val b = told.single(); assertEquals("wish", b.getString("kind")); assertEquals("커핑", b.getString("place")); assertEquals("keen_dult", b.getString("reply")); assertEquals(BuildConfig.VERSION_NAME, b.getString("app")); assertTrue(b.getString("screen").startsWith("412 × 915")); assertFalse(b.has("signal")); assertTrue("앱 시작" in b.getString("log"))
        tap(hasText("닫기")); fb.open(); pass(.5); assertEquals("", fb.text); assertEquals("답장 받을 곳은 남음", "keen_dult", fb.reply)
    }

    @Test fun logIsOptional() {
        begin(); fb.open(); fb.text = "가"; fb.withLog = false; fb.send(); pass(1.0); assertFalse(told.single().has("log"))
    }

    @Test fun fromScalePanel() {
        begin(); org.robolectric.Shadows.shadowOf(app).grantPermissions(*BLE_PERMS); tap(hasText("저울 연결")); shot("6"); tap(hasText("저울이 안 붙나요?")); assertEquals(FeedbackViewModel.SCALE, fb.place)
        fb.text = "닷을 켰는데 목록에 안 나와요"; fb.details = true; pass(.5); shot("7"); seen("주변 블루투스 기기 이름"); fb.send(); pass(1.0); assertTrue(told.single().getString("signal").contains("주변에 보인 이름"))
        fb.open(FeedbackViewModel.SCALE); fb.text = "또"; fb.withSignal = false; fb.send(); pass(1.0); assertFalse(told[1].has("signal"))
    }

    /** 인터넷이 없으면 저장했다가 되면 한 번만 보냄 */
    @Test fun keptAndSentLater() {
        begin(); net.off = true; fb.open(); fb.text = "나중에 갈 글"; fb.send(); pass(1.0); seen("지금은 보내지 못했어요"); shot("8"); val id = told[0].getString("cid")
        net.off = false; for (i in 0..12) { pass(10.0); if (File(app.filesDir, "feedback").listFiles().orEmpty().isEmpty()) break }; assertEquals(id, told.last().getString("cid")); assertEquals("나중에 갈 글", told.last().getString("text")); val n = told.size; pass(130.0); assertEquals("다시 안 보냄", n, told.size)
        assertEquals(0, File(app.filesDir, "feedback").listFiles().orEmpty().size)
    }

    @Test fun refusedKeepsWords() {
        begin(); app.net = com.keendult.pour.test.data.Net { _, _, _ -> throw com.keendult.pour.test.data.NetError("오늘은 더 보낼 수 없어요. 내일 다시 해 주세요", "too_many") }
        fb.open(); fb.text = "남아 있을 글"; fb.send(); pass(1.0); seen("오늘은 더 보낼 수 없어요"); assertEquals("남아 있을 글", fb.text); assertFalse(fb.busy)
    }

    /** 앱이 꺼진 뒤: 다시 열면 한 번만 묻고, 보내면 까닭과 로그가 같이 감 */
    @Test fun afterCrash() {
        begin(); app.trail.add("저울 추출 시작"); app.trail.crashed(IllegalStateException("시험"))
        val again = FeedbackViewModel(app); pass(1.0); assertEquals(FeedbackViewModel.Step.CRASH, again.step)
        assertTrue("IllegalStateException" in again.preview() && "저울 추출 시작" in again.preview())
        again.showAll(); again.back(); assertEquals(FeedbackViewModel.Step.CRASH, again.step); again.send(); pass(1.0)
        val b = told.single(); assertEquals("crash", b.getString("kind")); assertTrue("IllegalStateException" in b.getString("crash")); assertFalse(b.has("reply"))
        val third = FeedbackViewModel(app); pass(1.0); assertNull("한 번만 물음", third.step)
        app.trail.crashed(IllegalStateException("또")); val no = FeedbackViewModel(app); pass(1.0); no.close(); pass(.5); assertNull(app.trail.crash()); assertEquals(1, told.size)
    }
    @Test fun crashPicture() {
        begin(); app.trail.crashed(IllegalStateException("시험")); rule.activity.viewModelStore.clear(); rule.activityRule.scenario.recreate(); pass(1.5); seen("앱이 갑자기 꺼졌어요"); shot("9"); fb.close(); pass(.5); app.trail.crashSeen()
    }

    @Test fun trailKeepsOrder() {
        val d = File(androidx.test.core.app.ApplicationProvider.getApplicationContext<PourApp>().cacheDir, "tr").apply { deleteRecursively(); mkdirs() }
        val t = Trail(d); t.add("가"); t.add("가"); t.add("나"); assertEquals(1, Regex(" 가$", RegexOption.MULTILINE).findAll(t.text()).count()); repeat(500) { t.add("줄 $it") }; assertEquals(Trail.MAX, t.text().lines().size); t.save()
        assertTrue("다시 켜도 앞의 일이 남음", "줄 499" in Trail(d).text())
    }
}
