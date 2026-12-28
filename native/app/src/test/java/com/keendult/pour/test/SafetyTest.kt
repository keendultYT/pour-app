package com.keendult.pour.test

import android.bluetooth.BluetoothManager
import android.content.Context
import android.location.LocationManager
import android.provider.Settings
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.ailink.WifiHouse
import com.keendult.pour.test.roasting.RoastingLabActivity
import com.keendult.pour.test.scale.ScaleLink
import com.keendult.pour.test.scale.placeOff
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast
import java.util.concurrent.TimeUnit

private fun place(c: Context, on: Boolean) = shadowOf(c.getSystemService(LocationManager::class.java)).setLocationEnabled(on)
private fun radio(c: Context) = c.getSystemService(BluetoothManager::class.java).adapter.also { shadowOf(it).setEnabled(true) }

/** 0.91: 기기에 없는 화면, 옛 안드로이드 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class SafetyTest {
    private val app get() = ApplicationProvider.getApplicationContext<Context>()
    private fun pass(ms: Long) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

    /** 파일 고르는 화면이 없는 기기: 게임은 그대로 있고 까닭을 알림 */
    @Test fun gameWithoutFiles() {
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)
        val a = Robolectric.buildActivity(RoastingLabActivity::class.java, RoastingLabActivity.intent(app, false)).setup().get()
        val h = Class.forName("${RoastingLabActivity::class.java.name}\$Host").declaredConstructors[0].apply { isAccessible = true }.newInstance(a)
        h.javaClass.getMethod("saveFile", String::class.java, String::class.java, String::class.java).apply { isAccessible = true }.invoke(h, "a.kpro", "x", "y"); pass(100)
        assertEquals("이 기기에서 파일 고르는 화면을 열지 못했어요", ShadowToast.getTextOfLatestToast()); assertFalse(a.isFinishing)
        ShadowToast.reset(); var got: Any? = "아직"; val f = Class.forName("${RoastingLabActivity::class.java.name}\$FilePicker").declaredConstructors[0].apply { isAccessible = true }.newInstance(a) as android.webkit.WebChromeClient
        val p = object : android.webkit.WebChromeClient.FileChooserParams() {
            override fun getMode() = 0; override fun getAcceptTypes() = arrayOf(".klog"); override fun isCaptureEnabled() = false; override fun getTitle() = null; override fun getFilenameHint() = null; override fun createIntent() = android.content.Intent()
            override fun getPermissionMode() = 0
        }
        assertTrue(f.onShowFileChooser(android.webkit.WebView(a), { got = it }, p)); assertNull("게임에 고르지 않았다고 알림", got); assertNotNull(ShadowToast.getLatestToast())
    }

    /** 안드로이드 11에서 위치가 꺼져 있으면 알리고, 켜면 저절로 새로 찾음 */
    @Test @Config(sdk = [30]) fun placeOnEleven() {
        val c = app; val ad = radio(c); place(c, false); assertTrue(c.placeOff())
        val l = ScaleLink(c); l.wake(); pass(100); assertTrue(l.state.value.searching && l.state.value.placeOff)
        pass(70_000); assertTrue("1분 뒤에도", l.state.value.placeOff)
        place(c, true); pass(2500); assertFalse(l.state.value.placeOff); assertTrue(l.state.value.searching); assertEquals(1, shadowOf(ad.bluetoothLeScanner).scanCallbacks.size)
        l.rest(); pass(100); assertFalse(l.state.value.searching)
        // 저울 고르기 창을 열어 둔 채 1분이 지난 뒤에 켜도
        place(c, false); l.startPicking(); pass(65_000); assertFalse(l.state.value.searching); place(c, true); pass(2500); assertTrue(l.state.value.searching); assertFalse(l.state.value.placeOff); l.stopPicking()
    }
    @Test fun placeDoesNotMatterNow() { place(app, false); assertFalse(app.placeOff()); radio(app); val l = ScaleLink(app); l.wake(); pass(100); assertFalse(l.state.value.placeOff); l.rest() }

    /** 프린터도 찾을 때만 알림. 쓰던 프린터는 찾지 않고 바로 붙으므로 막지 않음 */
    @Test @Config(sdk = [30]) fun printerOnEleven() {
        radio(app); val r = com.keendult.pour.test.label.BleRadio(app); var said = ""
        place(app, false); r.look({ }, { said = it }); assertTrue(said, "위치" in said)
        said = ""; place(app, true); r.look({ }, { said = it }); assertEquals("", said); r.stop()
    }

    /** 안드로이드 10에는 없는(숨은) 기능을 부르지 않고도 집 와이파이를 지켜봄 */
    @Test @Config(sdk = [29]) fun houseOnTen() { WifiHouse(app).watch { }; assertEquals(1, shadowOf(app.getSystemService(android.net.ConnectivityManager::class.java)).networkCallbacks.size) }
}

/** 안드로이드 11에서 처음 연 사람: 위치가 꺼져 있으면 켜라고 함 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], application = NewApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class PlaceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as PourApp
    private fun pass(sec: Double) { repeat((sec * 10).toInt()) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun shown(s: String) = rule.onAllNodesWithText(s, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun until(s: String) { for (i in 0..200) { if (shown(s)) { pass(.5); return }; pass(.1); Thread.sleep(10) }; fail(s) }
    private fun tap(s: String) { rule.onAllNodes(hasText(s, substring = true) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(1.0) }

    @Test fun first() {
        place(app, false); radio(app); shadowOf(app).grantPermissions(*BLE_PERMS); rule.mainClock.autoAdvance = false; until("어떻게 내리세요"); tap("블루투스 저울로"); until("폰의 위치를 켜 주세요")
        for (q in listOf("w360dp-h640dp", "w892dp-h412dp-land", "w1280dp-h800dp-land", "w412dp-h892dp")) { RuntimeEnvironment.setQualifiers("$q-xhdpi"); rule.activityRule.scenario.recreate(); pass(1.0); assertTrue(q, shown("위치 켜기")); rule.onRoot().captureRoboImage("build/shots/place_first_${q.take(5)}.png") }
        while (shadowOf(rule.activity).nextStartedActivity != null) Unit
        tap("위치 켜기"); assertEquals(Settings.ACTION_LOCATION_SOURCE_SETTINGS, shadowOf(rule.activity).nextStartedActivity.action)
        place(app, true); pass(2.5); until("저울을 켜 주세요"); assertFalse(shown("위치 켜기"))
        place(app, false); app.scale.stopScan(); app.scale.wake(); pass(.5); tap("나중에 연결하기"); until("폰의 위치를 켜야 저울이 보여요"); rule.onRoot().captureRoboImage("build/shots/place_scale.png")
        app.scale.stopScan(); pass(.5)
    }
}
