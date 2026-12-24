package com.keendult.pour.test

import android.app.Notification
import android.app.NotificationManager
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.WinnerAlert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** 챌린지 1위 알림 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h915dp-port-xhdpi")
class WinnerAlertTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val net = FakeNet()
    private val cm get() = ViewModelProvider(rule.activity)[CommunityViewModel::class.java]
    private val app by lazy { cm.getApplication<PourApp>() }
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val note get() = shadowOf(nm).allNotifications.singleOrNull()
    private fun pass(s: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((s * 10).toInt()) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun until(what: String, ok: () -> Boolean) { for (i in 0..900) { if (ok()) return; Thread.sleep(10); pass(.1) }; error(what) }
    private fun jobs() = WorkManager.getInstance(app).getWorkInfosByTag(WinnerAlert.TAG).get().filter { it.state == WorkInfo.State.ENQUEUED }
    private val to = System.currentTimeMillis()
    /** 실제처럼 뒤에서 돌리고, 그동안 화면 쪽도 계속 돎 */
    private fun <T> away(f: suspend () -> T): T { val d = CoroutineScope(Dispatchers.Default).async { f() }; until("away") { d.isCompleted }; d.getCompletionExceptionOrNull()?.let { throw it }; return d.getCompleted() }
    private fun check(now: Long = to + 1000) = away { WinnerAlert.check(app, "2026-W51", to, now) }
    private fun me(nick: String = "느긋한케틀", tag: String = "1234", seen: String = "") = away { app.backup.edit { it.put("flags", JSONObject().put("nick", nick).put("tag", tag).put("nickFixed", true).put("cmSeen", seen)) } }

    @Before fun start() {
        app
        rule.mainClock.autoAdvance = false; pass(.5); app.net = net; WinnerAlert.want(app, true); shadowOf(nm).setNotificationsEnabled(true); me()
        net.prev = listOf(net.e("p1", "느긋한케틀", "1234", 95), net.e("p2", "딴사람", "1", 90)); pass(.5)
    }

    @Test fun onlyFirstPlace() {
        assertTrue(check()); val n = note!!; assertEquals("지난주 챌린지 1위예요", n.extras.getString(Notification.EXTRA_TITLE)); assertTrue("95점. 2명 가운데" in n.extras.getCharSequence(Notification.EXTRA_TEXT)!!)
        assertEquals("보내는 것은 주 번호뿐", "/week?w=2026-W51" to null, net.calls.last())
        WinnerAlert.clear(app); me("딴사람", "1"); assertTrue(check()); assertEquals(null, note)
    }
    @Test fun quietWhenNotNeeded() {
        me(seen = "2026-W51"); assertTrue(check()); assertEquals("앱에서 먼저 봄", null, note)
        me(); WinnerAlert.want(app, false); assertTrue(check()); assertEquals("꺼 둠", null, note)
        WinnerAlert.want(app, true); net.off = true; assertFalse("인터넷이 없으면 나중에", check()); assertTrue("이틀 지나면 그만", check(to + 49 * 3_600_000L)); assertEquals(null, note)
    }
    @Test fun plannedOnce() {
        val end = to + 86_400_000L; WinnerAlert.plan(app, "2026-W52", end); WinnerAlert.plan(app, "2026-W52", end); assertEquals(1, jobs().size)
        assertEquals("끝나고 9시간 뒤", (end + 9 * 3_600_000L - to) / 60_000.0, jobs().single().initialDelayMillis / 60_000.0, 2.0)
        WinnerAlert.want(app, false); until("cancel") { jobs().isEmpty() }; WinnerAlert.plan(app, "2026-W52", end); assertEquals(0, jobs().size)
    }
    /** 이번 주 순위에 내 기록이 있어야 걸림 */
    @Test fun plansFromRanks() {
        cm.refresh(true); until("week") { cm.week != null && !cm.failed }; pass(.5); assertEquals(0, jobs().size)
        net.entries += net.e("me", "느긋한케틀", "1234", 70); cm.refresh(true); until("plan") { jobs().size == 1 }
    }
    @Test fun tapOpensCelebration() {
        pass(2.0); cm.closeSheet(); me(); pass(.5); assertTrue(check()); val i = shadowOf(note!!.contentIntent).savedIntent
        rule.runOnUiThread { rule.activity.startActivity(i); androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(rule.activity, i) }
        until("won") { cm.won != null }; pass(1.0); assertEquals(CmSheet.WON, cm.sheet); assertEquals("알림은 치움", null, note)
    }
    /** 켜자마자 받던 것이 느리게 실패해도, 그 사이 알림을 누른 것은 버려지지 않음 */
    @Test fun slowThenTap() {
        cm.closeSheet(); me(); pass(.5); var fail = false; until("idle") { !cm.busy }; cm.closeSheet(); me(); pass(.5)
        app.net = com.keendult.pour.test.data.Net { _, _, _ -> while (!fail) kotlinx.coroutines.delay(100); throw com.keendult.pour.test.data.NetError("느림") }
        cm.refresh(true); pass(.5); assertTrue(cm.busy); cm.refresh(true); app.net = net; fail = true; until("won") { cm.won != null }
    }
    /** 설정에서: 막혀 있으면 폰 설정을 여는 버튼 */
    @Test fun settingsRow() {
        val app = rule.activity.application as PourApp; val nm = app.getSystemService(NotificationManager::class.java)   // 화면이 쓰는 앱 (ViewModel은 앞 시험의 앱을 붙들고 있을 수 있음)
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS); WinnerAlert.want(app, false); net.prev = emptyList(); me(seen = "2026-W51"); pass(1.0); cm.closeSheet(); pass(1.0)
        rule.onNode(androidx.compose.ui.test.hasContentDescription("설정") and hasClickAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        until("settings") { rule.onAllNodes(hasText("1위가 되면 알림 받기") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }; pass(1.0); rule.onRoot().captureRoboImage("build/shots/alert_off.png")
        rule.onAllNodes(hasText("1위가 되면 알림 받기") and hasClickAction()).onLast().performClick(); pass(.5); assertTrue(WinnerAlert.wanted(app)); assertNotNull(nm.getNotificationChannel(WinnerAlert.CHANNEL)); rule.onRoot().captureRoboImage("build/shots/alert_on.png")
        shadowOf(nm).setNotificationsEnabled(false); rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED); rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED); pass(.5)
        rule.onRoot().captureRoboImage("build/shots/alert_blocked.png"); rule.onAllNodes(hasText("폰 알림 설정 열기")).onLast().performClick(); pass(.3)
        assertEquals(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(rule.activity).nextStartedActivity.action)
    }
}
