package com.keendult.pour.test

import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanResult
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.ScaleLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** 기억한 저울을 저절로 찾는 일이 도중에 멈추지 않음 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class AutoLinkTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val adapter = ctx.getSystemService(BluetoothManager::class.java).adapter
    private val mac = "AA:BB:CC:DD:EE:01"
    private fun pass(s: Long) = ShadowLooper.idleMainLooper(s, TimeUnit.SECONDS)
    private fun link(): ScaleLink {
        shadowOf(adapter).setEnabled(true)
        ctx.getSharedPreferences("scale", 0).edit().clear().putString("dev:$mac", "BOOKOO_SC").commit()
        return ScaleLink(ctx)
    }

    @Test fun keepsLookingWhileOpen() {
        val l = link(); l.wake(); pass(1); assertTrue(l.state.value.searching)
        pass(200); assertTrue("60초 뒤에도", l.state.value.searching)
        l.rest(); pass(1); assertFalse("화면에서 내려가면 멈춤", l.state.value.searching); pass(200); assertFalse(l.state.value.searching)
        l.wake(); pass(1); assertTrue(l.state.value.searching)
    }

    @Test fun looksAgainAfterMiss() {
        val l = link(); l.wake(); pass(1)
        @Suppress("DEPRECATION") val r = ScanResult(adapter.getRemoteDevice(mac), null, -50, 0L)
        shadowOf(adapter.bluetoothLeScanner).scanCallbacks.first().onScanResult(1, r); pass(1)
        assertEquals(Link.CONNECTING, l.state.value.link)
        pass(60); assertEquals(Link.OFF, l.state.value.link); assertTrue("한 번 놓쳐도 다시 찾음", l.state.value.searching)
    }

    private fun refuse() { shadowOf(adapter.bluetoothLeScanner).scanCallbacks.first().onScanFailed(2); pass(0) }
    /** 폰이 찾기를 거절해도(오류 2) 저절로 찾을 때는 말없이 다시 */
    @Test fun retriesQuietly() {
        val l = link(); l.wake(); pass(1)
        for (s in longArrayOf(2, 5, 10, 20, 30, 30)) { refuse(); assertFalse(l.state.value.searching); assertEquals(null, l.state.value.message); pass(s - 1); assertFalse("$s", l.state.value.searching); pass(2); assertTrue("$s", l.state.value.searching) }
        refuse(); l.rest(); pass(120); assertFalse("화면에서 내려가면 다시 하지 않음", l.state.value.searching)
    }
    /** 직접 고르는 중에 거듭 안 되면 할 일을 알림 */
    @Test fun tellsWhenPicking() {
        val l = link(); l.startPicking(); pass(1); refuse(); pass(3); refuse(); assertEquals(null, l.state.value.message); pass(6); refuse()
        assertTrue(l.state.value.message.orEmpty().contains("껐다 켜")); pass(11); assertTrue(l.state.value.searching)
        l.stopPicking(); pass(120); assertFalse(l.state.value.searching)
    }

    @Test fun staysOffWhenUserTurnsItOff() { val l = link(); l.wake(); l.rest(); l.wake(); l.disconnect(); l.stopScan(); l.autoConnect(); pass(5); assertFalse(l.state.value.searching) }

    private fun saw(l: ScaleLink, mac: String, name: String, rssi: Int) {
        shadowOf(adapter.getRemoteDevice(mac)).setName(name)
        @Suppress("DEPRECATION") shadowOf(adapter.bluetoothLeScanner).scanCallbacks.first().onScanResult(1, ScanResult(adapter.getRemoteDevice(mac), null, rssi, 0L)); pass(0)
    }
    private fun fresh() = link().also { ctx.getSharedPreferences("scale", 0).edit().clear().commit() }

    /** 등록한 적 없는 저울에도 저절로 붙음: 가장 가까운 것 */
    @Test fun joinsUnknownNearest() {
        val l = fresh(); l.wake(); pass(1)
        saw(l, "AA:BB:CC:DD:EE:02", "TIMEMORE_Dot", -80); saw(l, "AA:BB:CC:DD:EE:03", "BOOKOO_SC 368121", -45); saw(l, "AA:BB:CC:DD:EE:04", "Galaxy Watch4", -20)
        assertEquals(Link.OFF, l.state.value.link); pass(3)
        assertEquals(Link.CONNECTING, l.state.value.link); assertEquals("BOOKOO_SC 368121", l.state.value.label)
    }

    /** 이름이 BM-ESP인 저울도 처음부터 저절로 붙으려 함 */
    @Test fun joinsBmEsp() { val l = fresh(); l.wake(); pass(1); saw(l, "AA:BB:CC:DD:EE:05", "BM-ESP", -50); pass(3); assertEquals(Link.CONNECTING, l.state.value.link); assertEquals("BM-ESP", l.state.value.label) }

    @Test fun rememberedComesFirst() {
        val l = link(); l.wake(); pass(1)
        saw(l, "AA:BB:CC:DD:EE:02", "TIMEMORE_Dot", -30); saw(l, mac, "BOOKOO_SC", -80)
        assertEquals("BOOKOO_SC", l.state.value.label); pass(3); assertEquals("BOOKOO_SC", l.state.value.label)
    }

    /** 꺼진 저울을 지웠다가 켜면 처음 보는 저울처럼 바로 붙음. 예전 앱이 막아 둔 것도 풀림 */
    @Test fun forgottenJoinsAgain() {
        val l = link(); l.forget(mac); l.autoConnect(); pass(1); saw(l, mac, "TIMEMORE_Dot", -40); pass(3); assertEquals(Link.CONNECTING, l.state.value.link)
        ctx.getSharedPreferences("scale", 0).edit().clear().putBoolean("no:$mac", true).commit()
        val o = ScaleLink(ctx); l.disconnect(); l.stopScan(); o.wake(); pass(1); saw(o, mac, "Mb Ti 300026", -40); pass(3); assertEquals(Link.CONNECTING, o.state.value.link)
    }

    /** 켜진 채로 지우면 바로 도로 붙지 않고, 껐다 켜면 붙음 */
    @Test fun forgottenWhileOn() {
        val l = link(); l.startPicking(); pass(1); saw(l, mac, "TIMEMORE_Dot", -40); l.forget(mac); l.stopPicking(); l.autoConnect(); pass(1)
        repeat(6) { saw(l, mac, "TIMEMORE_Dot", -40); pass(5); assertEquals(Link.OFF, l.state.value.link) }
        pass(20); saw(l, mac, "TIMEMORE_Dot", -40); pass(3); assertEquals(Link.CONNECTING, l.state.value.link)
    }

    /** 처음 보는 저울을 한 번 놓쳐도 앱을 다시 열 필요 없이 또 붙음 */
    @Test fun unknownRetriesAfterMiss() {
        val l = fresh(); l.wake(); pass(1); saw(l, mac, "TIMEMORE_Dot", -40); pass(3); assertEquals(Link.CONNECTING, l.state.value.link)
        pass(60); assertEquals(Link.OFF, l.state.value.link); saw(l, mac, "TIMEMORE_Dot", -40); pass(3); assertEquals(Link.CONNECTING, l.state.value.link)
    }

    /** 타임모어는 회사 이름이 아니라 제품명으로 */
    @Test fun productNames() {
        val k = com.keendult.pour.test.scale.Kind.TIMEMORE
        for ((n, want) in listOf("TIMEMORE_Dot" to "Dot", "Basic3 Link" to "Basic 3 Link", "TIMEMORE_BASIC3" to "Basic 3 Link", "BM-ESP" to "BM-ESP", "Timemore" to "Timemore", "TIMEMORE Nano X" to "Nano X", "" to "Timemore", "CFS-9002" to "Eureka", "AKU MINI" to "Varia"))
            assertEquals(want, com.keendult.pour.test.scale.scaleLabel(n, k))
    }

    /** 지원 저울 이름은 모두 처음부터 저절로 붙음 */
    @Test fun everySupportedNameJoins() {
        for (n in listOf("TIMEMORE_Dot", "Timemore Basic3", "TIMEMORE_Basic3 Link", "Basic3 Link", "BASIC 3 LINK", "BM-ESP", "BOOKOO_SC 368121", "Mb Ti 300026", "Microbalance", "HIROIA JIMMY", "FELICITA", "WeighMaster", "LUNAR-1234", "Decent Scale", "CFS-9002", "AKU MINI")) {
            val l = fresh(); l.wake(); pass(1); saw(l, mac, n, -50); pass(3); assertEquals(n, Link.CONNECTING, l.state.value.link); l.disconnect(); l.stopScan()
        }
    }
}
