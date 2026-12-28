package com.keendult.pour.test

import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanResult
import android.content.Context
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import com.keendult.pour.test.scale.*
import com.keendult.pour.test.ui.versus
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

/** 압력센서의 말과 한 샷의 시작 · 끝 */
class ShotMeterTest {
    @Test fun reads() {
        assertEquals(Gauge.Press(8.53, 76), Gauge.read(hex("02 1b 00 00 03 55 4c 00 00 00")))
        assertNull(Gauge.read(hex("03 0b 00 00 03 55 4c 00 00 00"))); assertNull(Gauge.read(hex("02 1b 00"))); assertNull("말이 안 되는 압력", Gauge.read(hex("02 1b 00 00 ff ff 4c 00 00 00")))
    }
    @Test fun notScale() {
        for (n in listOf("BOOKOO_EM", "BOOKOO_EM 123456", "bookoo_em_1")) { assertTrue(Gauge.isGauge(n)); assertFalse(looksLikeScale(n, emptyList())); assertFalse(surelyScale(n, listOf(Gauge.SERVICE))) }
        assertFalse(looksLikeScale(null, listOf(Gauge.SERVICE))); assertFalse(Gauge.isGauge("BOOKOO_SC")); assertTrue(surelyScale("BOOKOO_SC 1", emptyList())); assertFalse(Gauge.isGauge(null))
    }

    private val m = ShotMeter(); private var t = 100.0
    /** [f] = 흐른 시간 → 압력, 저울 */
    private fun run(sec: Double, alive: Boolean = true, f: (Double) -> Pair<Double, Double?>) { val a = t; while (t < a + sec) { val (p, w) = f(t - a); m.tick(t, p, alive, w); t += .033 } }

    @Test fun demoShot() {
        run(60.0) { DemoShot.bar(it) to DemoShot.cup(it, 36.0) }
        val e = m.finished!!; assertEquals(35.6, e.seconds, 1.0); assertEquals(8.4, e.peak, .1); assertEquals(36.4, e.out!!, .3); assertEquals(10.5, e.first!!, 1.5)
        assertTrue(e.points.size in 240..380); assertTrue("끝난 뒤는 안 그림", e.points.last().t <= e.seconds + .9); assertTrue(e.points.maxOf { it.f!! } in 1.2..2.4); assertEquals(0.0, e.points.first().t, 1e-6)
    }
    @Test fun cupNotTared() {   // 영점을 안 눌러도 컵 무게는 빠짐
        run(60.0) { DemoShot.bar(it) to 212.0 + DemoShot.cup(it, 36.0) }; assertEquals(36.4, m.finished!!.out!!, .4)
    }
    @Test fun cupPlacedLate() {   // 누른 뒤에 컵을 올려도, 다 받고 들어도 커피로 세지 않음
        run(60.0) { DemoShot.bar(it) to DemoShot.cup(it, 36.0) + if (it > 8) 150.0 else 0.0 }; assertEquals(36.4, m.finished!!.out!!, .6)
    }
    @Test fun noScale() { run(60.0) { DemoShot.bar(it) to null }; val e = m.finished!!; assertNull(e.out); assertNull(e.first); assertEquals(35.0, e.seconds, 1.0) }
    @Test fun soakThenPull() {   // 뜸 들이고 압력을 뺐다가 다시 눌러도 한 샷
        run(70.0) { x -> (if (x in 2.0..5.0) 3.0 else if (x in 15.0..40.0) 8.0 else 0.0) to if (x < 18) 0.0 else ((x - 18) * 1.6).coerceAtMost(35.0) }
        assertEquals(38.0, m.finished!!.seconds, .5); assertEquals(35.0, m.finished!!.out!!, .5)
    }
    // ---------- 끝은 커피로 (사용자: 압력이 낮아도 주루룩 나올 수 있음) ----------
    /** 10초부터 1.5g/s, [cut]부터는 [tail]g/s */
    private fun cup(x: Double, cut: Double, tail: Double, until: Double) = 200 + ((minOf(x, cut) - 10).coerceAtLeast(0.0)) * 1.5 + (minOf(x, until) - cut).coerceAtLeast(0.0) * tail
    @Test fun runsOn() {   // 압력이 빠진 뒤 15초를 더 흘러도 안 끊김
        run(42.0) { x -> (if (x in 1.0..25.0) 8.0 else .0) to cup(x, 25.0, .8, 40.0) }; assertTrue(m.running); run(3.0) { 0.0 to cup(42.0, 25.0, .8, 40.0) }
        val e = m.finished!!; assertEquals(39.0, e.seconds, .7); assertEquals(34.5, e.out!!, .4)
    }
    @Test fun cupLifted() {   // 나오는 중에 컵을 들면 그 순간까지. 레버는 아직 눌린 채
        run(28.0) { x -> (if (x > 1) 7.0 else 0.0) to if (x < 26) cup(x, 99.0, 0.0, 99.0) else 0.0 }
        val e = m.finished!!; assertEquals(25.0, e.seconds, .3); assertEquals(24.0, e.out!!, .6); assertTrue(e.points.all { (it.w ?: 0.0) < 25 }); m.reset(); run(3.0) { 7.0 to 0.0 }; assertFalse("남은 압력으로 새 샷이 시작되지 않음", m.running)
    }
    @Test fun cupLiftedTared() { run(28.0) { x -> (if (x > 1) 7.0 else 0.0) to if (x < 26) cup(x, 99.0, 0.0, 99.0) - 200 else -200.0 }; assertEquals(24.0, m.finished!!.out!!, .6) }
    @Test fun cupLiftedDripping() { run(33.0) { x -> (if (x in 1.0..25.0) 7.0 else 0.0) to if (x < 30) cup(x, 25.0, .8, 99.0) else 0.0 }; assertEquals(29.0, m.finished!!.seconds, .3) }
    @Test fun cupPeek() {   // 잠깐 들었다 놓으면 이어짐
        run(60.0) { x -> (if (x in 1.0..30.0) 7.0 else 0.0) to if (x in 20.0..20.6) 0.0 else cup(x, 30.0, 0.0, 99.0) }; assertEquals(29.0, m.finished!!.seconds, .7); assertEquals(30.0, m.finished!!.out!!, 1.5)
    }
    @Test fun cupSwapEarly() { run(40.0) { x -> (if (x in 1.0..30.0) 7.0 else 0.0) to if (x in 4.0..7.0) 0.0 else cup(x, 30.0, 0.0, 99.0) }; assertEquals("커피가 나오기 전에 컵을 바꿈", 30.0, m.finished!!.out!!, .5) }
    @Test fun leverLeft() { run(45.0) { x -> (if (x < 1) 0.0 else if (x < 30) 7.0 else 2.0) to cup(x, 30.0, 0.0, 99.0) }; assertEquals("압력이 남아 있어도 커피가 멈추면 끝", 29.0, m.finished!!.seconds, .5) }
    @Test fun residue() { run(40.0) { x -> (if (x < 1) 0.0 else if (x < 30) 7.0 else .6) to cup(x, 30.0, 0.0, 99.0) }; assertEquals("0이 아니라 0.6에 머물러도", 29.0, m.finished!!.seconds, .5) }
    @Test fun cupLiftedAfterStop() {   // 커피가 멈추고 2초 뒤에 컵을 들면(들 때 무게가 한 번 튐) 든 때가 아니라 멈춘 때까지. 실제 부쿠 샷에서 찾음
        run(32.0) { x -> (if (x in 1.0..29.0) 8.0 else 0.0) to if (x < 27) cup(x, 25.0, 0.0, 99.0) else if (x < 27.1) 231.0 else if (x < 27.2) 90.0 else 0.0 }
        assertEquals("레버를 누르고 있는 동안은 든 때까지", 26.0, m.finished!!.seconds, .4); m.reset(); run(2.0) { 0.0 to 0.0 }
        run(32.0) { x -> (if (x in 1.0..24.5) 8.0 else 0.0) to if (x < 27) cup(x, 25.0, 0.0, 99.0) else if (x < 27.1) 231.0 else if (x < 27.2) 90.0 else 0.0 }
        val e = m.finished!!; assertEquals(24.0, e.seconds, .4); assertEquals(22.5, e.out!!, .4); assertTrue(e.points.last().t < 25); assertTrue(e.points.all { it.w!! < 23 && it.f!! < 3 })
    }
    @Test fun soaks() {   // 뜸은 낮은 압력을 유지할 때만. 바로 눌러도, 천천히 올려도 뜸이라고 하지 않음
        fun ever(f: (Double) -> Double): Double? { m.reset(); run(1.0) { 0.0 to 0.0 }; var at: Double? = null; run(12.0) { x -> if (m.soaking && at == null) at = x; f(x) to 0.0 }; run(30.0) { 0.0 to 0.0 }; return at }
        assertNull(ever { x -> (x * 9).coerceAtMost(9.0) }); assertNull(ever { x -> x * 1.0 }); assertEquals(3.0, ever { x -> if (x < 5) (x * 3).coerceAtMost(3.0) else 9.0 }!!, .8)
        m.reset(); run(1.0) { 0.0 to 0.0 }; run(5.0) { 3.0 to 0.0 }; assertTrue(m.soaking); run(1.0) { 9.0 to 0.0 }; assertFalse("본 압력으로 올리면 끝", m.soaking)
    }
    @Test fun tds() {
        fun s(id: String, tds: Double?, out: Double = 36.0, mc: String = "플레어", demo: Boolean = false) = Shot(id, id.hashCode().toLong(), mc, 18.0, 36.0, 30.0, 8.0, out, 8.0, emptyList(), demo, tds)
        val a = shotTds(18.0, 36.0, "플레어", emptyList())!!; assertEquals(20.0, a.ey, .1); assertEquals(10.0, a.tds, .1); assertEquals(0, a.times); assertTrue(shotTds(20.0, 36.0, "플레어", emptyList())!!.tds > a.tds); assertNull(shotTds(18.0, 0.0, "플레어", emptyList()))
        val l = listOf(s("a", 9.0), s("b", 9.1), s("c", 14.0), s("d", null), s("e", 5.0, mc = "카페랏 로봇"), s("f", 5.0, demo = true)); val b = shotTds(18.0, 36.0, "플레어", l)!!
        assertEquals(3, b.times); assertEquals("하나가 튀어도 가운데 값", 9.1, b.tds, .05); assertTrue(b.spread < a.spread); assertEquals("자기 자신은 안 셈", 2, shotTds(18.0, 36.0, "플레어", l, "a")!!.times)
    }
    @Test fun choked() { run(40.0) { x -> (if (x > 1) 9.0 else 0.0) to 200.0 }; assertTrue("막혀서 안 나와도 누르는 동안은 이어짐", m.running) }
    @Test fun fewDrops() {   // 뜸 들이며 몇 방울 나온 뒤 압력을 빼고 8초 쉬었다 눌러도 한 샷
        run(70.0) { x -> (if (x in 1.0..8.0) 3.0 else if (x in 16.0..40.0) 8.0 else 0.0) to 200 + ((x - 4).coerceIn(0.0, 4.0)) * .5 + ((x - 18).coerceIn(0.0, 22.0)) * 1.5 }; assertEquals(35.0, m.finished!!.out!!, .6); assertEquals(39.0, m.finished!!.seconds, .7)
    }
    @Test fun scaleLost() { run(20.0) { x -> (if (x > 1) 7.0 else 0.0) to cup(x, 99.0, 0.0, 99.0) }; run(15.0) { 7.0 to null }; assertTrue("저울이 끊겨도 누르는 동안은 이어짐", m.running); run(6.0) { 0.0 to null }; assertEquals(34.0, m.finished!!.seconds, .5) }
    @Test fun gaugeLost() { run(20.0) { x -> (if (x > 1) 7.0 else 0.0) to cup(x, 99.0, 0.0, 99.0) }; run(20.0, false) { x -> 0.0 to cup(20 + x, 35.0, 0.0, 99.0) }; assertEquals("센서가 꺼져도 커피로 끝을 앎", 34.0, m.finished!!.seconds, .7) }
    @Test fun nudge() { run(20.0) { x -> (if (x in 2.0..3.0) .8 else 0.0) to 0.0 }; assertNull(m.finished); assertFalse(m.running) }   // 살짝 건드린 것은 샷이 아님
    @Test fun startsPressed() { run(5.0) { 6.0 to 0.0 }; assertFalse("이미 눌린 채로는 시작 안 함", m.running); run(1.0) { 0.0 to 0.0 }; run(1.0) { 6.0 to 0.0 }; assertTrue(m.running) }
    @Test fun blink() {   // 신호가 잠깐 끊겨도 이어지고, 오래 끊기면 거기까지
        run(8.0) { DemoShot.bar(it + 5) to null }; assertTrue(m.running); run(4.0, false) { 0.0 to null }; assertTrue(m.running); run(3.0) { 7.0 to null }; assertTrue(m.running)
        run(12.0, false) { 0.0 to null }; assertEquals(15.0, m.finished!!.seconds, .6)
    }
    @Test fun byHand() { m.tick(t, 0.0, true, 0.0); m.start(t); run(3.0) { 5.0 to it }; m.stop(t); assertEquals(3.0, m.finished!!.seconds, .2); m.reset(); assertNull(m.finished); run(1.0) { 0.0 to 0.0 }; m.start(t); run(2.0) { 0.0 to 0.0 }; m.stop(t); assertNull("아무것도 안 했으면 기록 없음", m.finished) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class GaugeLinkTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val adapter = ctx.getSystemService(BluetoothManager::class.java).adapter
    private fun pass(ms: Long) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

    /** 저울을 찾던 중에 센서가 보이면 저울이 아니라 센서로 붙고, 저울 찾기는 이어짐 */
    @Test fun joins() {
        shadowOf(adapter).setEnabled(true); ctx.getSharedPreferences("scale", 0).edit().clear().commit()
        val mac = "AA:BB:CC:DD:EE:31"; val dev = adapter.getRemoteDevice(mac); shadowOf(dev).setName("BOOKOO_EM 1234")
        val l = ScaleLink(ctx); val p = PressureLink(ctx); l.gauge = p; p.want(true); l.wake(); pass(500)
        @Suppress("DEPRECATION") shadowOf(adapter.bluetoothLeScanner).scanCallbacks.first().onScanResult(1, ScanResult(dev, null, -40, 0L)); pass(3500)
        assertEquals(Link.OFF, l.state.value.link); assertTrue(l.state.value.searching); assertTrue(l.known().isEmpty()); assertEquals(Link.CONNECTING, p.state.value.link)
        val g = shadowOf(dev).bluetoothGatts.last(); val sh = shadowOf(g); val s = BluetoothGattService(Gauge.SERVICE, 0)
        val n = BluetoothGattCharacteristic(Gauge.NOTIFY, BluetoothGattCharacteristic.PROPERTY_NOTIFY, 17); s.addCharacteristic(n); s.addCharacteristic(BluetoothGattCharacteristic(Gauge.WRITE, BluetoothGattCharacteristic.PROPERTY_WRITE, 17))
        sh.addDiscoverableService(s); sh.allowCharacteristicNotification(n); sh.notifyConnection(mac); repeat(40) { pass(100) }
        assertEquals(Link.ON, p.state.value.link); assertTrue("시작 명령", sh.latestWrittenBytes!!.contentEquals(Gauge.START))
        sh.gattCallback.onCharacteristicChanged(g, n, hex("02 1b 00 00 03 84 5a 00 00 00")); pass(50); assertEquals(9.0, p.bar, .001); assertTrue(p.live); assertEquals(90, p.state.value.battery)
        pass(3000); assertFalse("조용하면 끊긴 신호", p.live)
        p.disconnect(); pass(2000); assertEquals(Link.OFF, p.state.value.link); assertEquals(0.0, p.bar, 0.0)
        p.heard(mac); assertEquals("직접 끊었으면 다시 안 붙음", Link.OFF, p.state.value.link); l.wake(); p.heard(mac); assertEquals(Link.CONNECTING, p.state.value.link); l.rest(); l.stopScan()
    }
    /** 에쏘 칸에서만 찾고, 내리는 중에는 쉼 */
    @Test fun looks() {
        shadowOf(adapter).setEnabled(true); val p = PressureLink(ctx); val sc = shadowOf(adapter.bluetoothLeScanner); val a = sc.scanCallbacks.size
        fun n() = sc.scanCallbacks.size
        p.tend(true, false); assertEquals(a, n()); p.wake(); p.tend(true, false); assertEquals("에쏘 칸 밖에서는 안 찾음", a, n()); p.want(true); p.tend(false, false); assertEquals(a, n()); p.tend(true, false); assertEquals(a + 1, n()); p.tend(true, true); assertEquals(a, n())
        p.tend(true, false); assertEquals("너무 자주 다시 찾지 않음", a, n()); pass(13_000); p.tend(true, false); assertEquals(a + 1, n()); p.want(false); assertEquals(a, n()); p.rest()
    }
}

/** 앱에서: 저절로 바뀌기 · 되돌리기 · 기록 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-port-xhdpi")
class EspressoTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private val vm get() = of<ScaleViewModel>(); private val app get() = vm.getApplication<PourApp>()
    private fun pass(sec: Double) { Snapshot.sendApplyNotifications(); repeat((sec * 20).toInt()) { ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(50) } }
    private fun until(what: String, ok: () -> Boolean) { for (i in 0..900) { if (ok()) return; Thread.sleep(3); pass(.1) }; error(what) }
    private fun begin() { rule.mainClock.autoAdvance = false; until("ready") { of<ShelfViewModel>().shelf.ready.value && of<RecipeViewModel>().ready }; pass(1.0) }
    private fun snap(n: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/shots/esp_$n.png")
    private fun tap(s: String) { rule.onAllNodes(hasText(s) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); pass(.6) }
    private fun esso() { tap("에쏘"); pass(.6); assertNotNull(vm.ui.shot) }
    private fun shown(s: String) = rule.onAllNodes(hasText(s, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test fun wholeShot() {
        begin(); val had = vm.records.list.value.size; esso(); assertTrue(shown("압력센서를 켜 주세요")); assertTrue(vm.ui.shot!!.seek); snap("find"); tap("압력센서 없이 체험하기"); for (i in 1..3) { pass(.1); snap("turn$i") }; pass(1.0); assertNotNull(vm.ui.shot); assertTrue(shown("레버를 누르면 시작돼요")); snap("wait")
        tap("카페랏 로봇 · 18g → 36g"); snap("set"); tap("플레어"); rule.onNode(hasContentDescription("원두 늘리기")).performSemanticsAction(SemanticsActions.OnClick); pass(.3); assertEquals(ShotSet("플레어", 18.5, 36.0), vm.shotSet); tap("이대로 하기")
        app.gauge.again(); until("run") { vm.ui.running }; pass(3.0); assertTrue(shown("뜸 들이는 중")); assertFalse("시키지 않음", shown("약하게 누르고")); snap("soak"); until("drip") { (vm.ui.shot!!.weight ?: 0.0) > 15 }; assertTrue(shown("g 더")); assertTrue(shown("지금 그만 내리면")); snap("pull"); vm.shotLine(2); vm.shotLine(4); pass(.3); assertEquals(6, vm.ui.shot!!.hide); snap("pull_one"); vm.shotLine(2); vm.shotLine(4)
        until("full") { vm.ui.shot!!.full }; pass(.3); assertTrue(shown("레버를 놓아요") || shown("마무리하는 중")); assertEquals(1, vm.alarm); until("done") { vm.ui.shot!!.done != null }; pass(1.0); snap("done"); assertTrue(shown("플레어 한 샷")); assertTrue(shown("예상 TDS"))
        rule.onNode(hasContentDescription("압력 그래프", substring = true) and hasAnyAncestor(hasTestTag("shot_end")), useUnmergedTree = true).performTouchInput { down(center); up() }; pass(.4); snap("read"); rule.onNode(hasContentDescription("선 숨기기", substring = true) and hasContentDescription("유량", substring = true)).performSemanticsAction(SemanticsActions.OnClick); pass(.4); snap("hide")
        vm.measure(null, 9.4); pass(.5); assertTrue(shown("측정 TDS")); assertTrue(shown("9.4%")); snap("tds")
        tap("기록하기"); pass(1.0); assertEquals(9.4, vm.shots[0].tds!!, 0.0); vm.measure(vm.shots[0].id, 9.6); pass(1.0); assertEquals(9.6, vm.shots[0].tds!!, 0.0); assertNull("다음 샷에는 안 넘어감", vm.ui.shot!!.tds); assertEquals(1, vm.shots.size); assertEquals("핸드드립 기록에는 안 섞임", had, vm.records.list.value.size); assertEquals("플레어", vm.ui.shot!!.past?.machine); snap("next")
        // 백업에 담기고 되돌아옴
        val text = runBlocking { app.backup.export(1L) }; val o = JSONObject(text); assertEquals(vm.shots[0], shotsIn(o)[0].copy(date = vm.shots[0].date, points = vm.shots[0].points, seconds = vm.shots[0].seconds, peak = vm.shots[0].peak, out = vm.shots[0].out, first = vm.shots[0].first))
        vm.deleteShot(vm.shots[0].id); pass(1.0); assertTrue(vm.shots.isEmpty()); runBlocking { app.backup.apply(app.backup.read(text)) }; pass(1.0); assertEquals(1, vm.shots.size); assertEquals(1, app.backup.kept.value.shots)
        tap("기록 1"); pass(1.0); assertTrue("에쏘에서 넘어가면 에스프레소 기록", shown("플레어 한 샷")); assertEquals("나가면 체험도 끝", Link.OFF, app.gauge.state.value.link); assertEquals(Link.OFF, vm.scale.state.value.link); assertNull(vm.ui.shot); tap("저울"); snap("back")
    }
    /** 다른 메뉴에 갔다 오면 첫 프레임부터 에쏘 화면이어야 함 (사용자가 태블릿에서 찾음: 오른쪽에 저울 화면의 카드가 떴다 사라짐) */
    @Config(qualifiers = "w1442dp-h901dp-land-tvdpi") @Test fun backNoFlash() {
        begin(); fun click(s: String) = rule.onAllNodes(hasText(s) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        fun at() = rule.onNodeWithTag("slot").fetchSemanticsNode().boundsInRoot
        fun back(n: String) { val was = at(); tap("레시피북"); pass(1.0); click("저울"); Snapshot.sendApplyNotifications(); for (i in 1..4) { rule.mainClock.advanceTimeByFrame(); snap("back_${n}$i"); assertEquals("자리 $n $i", was, at()); if (n == "e") { assertNotNull("프레임 $i", vm.ui.shot); assertTrue("프레임 $i", shown("이번 샷")); assertTrue("프레임 $i", rule.onAllNodes(hasTestTag("today")).fetchSemanticsNodes().isEmpty() && !shown("추출 곡선")) }; rule.mainClock.advanceTimeBy(80) }; pass(1.0); snap("back_${n}9") }
        back("s"); esso(); pass(1.0); back("e")
    }
    /** 저울 · 기록 · 연습 어디서 들어가도 첫 프레임부터 에쏘만 보임 (사용자: 저울 안에서 들어갈 때도 그럼) */
    @Config(qualifiers = "w1442dp-h901dp-land-tvdpi") @Test fun enterNoFlash() {
        begin(); fun click(s: String) = rule.onAllNodes(hasText(s) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick)
        val bad = ArrayList<String>()
        for ((n, from) in listOf("a" to null, "b" to "기록", "c" to "게임")) {
            if (from != null) { tap(from); pass(1.0) }; click("에쏘"); Snapshot.sendApplyNotifications()
            for (i in 1..5) { rule.mainClock.advanceTimeByFrame(); snap("enter_$n$i"); if (!shown("이번 샷")) bad += "$n$i 에쏘 없음"; if (shown("35초 안내 보기")) bad += "$n$i 저울 카드"; rule.mainClock.advanceTimeBy(80) }
            pass(1.0); snap("enter_${n}9"); click("저울"); Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); snap("leave_$n"); if (shown("이번 샷")) bad += "$n 나갈 때 에쏘 카드"; pass(1.0)
        }
        assertEquals(emptyList<String>(), bad)
    }
    @Test fun ownMachine() {   // 기기 이름을 직접 적고, 다음에는 칸으로 골라 씀
        begin(); esso(); tap("카페랏 로봇 · 18g"); tap("직접 적기"); pass(.6); assertEquals("그 밖의 레버", vm.shotSet.machine); vm.nameMachine(" 로얄 프레스 "); pass(.4); assertEquals("로얄 프레스", vm.shotSet.machine); assertTrue(vm.shotMine.isEmpty()); snap("own"); tap("이대로 하기"); pass(.6); assertTrue(shown("로얄 프레스 · 18g"))
        tap("로얄 프레스 · 18g"); pass(.6); assertNull(vm.shotPen); tap("플레어"); pass(.3); assertEquals("플레어", vm.shotSet.machine); assertEquals(listOf("로얄 프레스"), vm.shotMine); tap("로얄 프레스"); pass(.3); assertEquals("로얄 프레스", vm.shotSet.machine); snap("own2")
        vm.pickMachine("그 밖의 레버"); vm.nameMachine("아주 긴 이름의 에스프레소 머신 모델 투"); pass(.4); assertEquals(20, vm.shotPen!!.length); snap("own_long"); vm.nameMachine("  "); assertEquals("그 밖의 레버", vm.shotSet.machine)
    }
    @Test fun onlyInTab() {   // 브루잉 중에 센서를 켜도 화면이 안 바뀌고, 에쏘 칸에서만 붙음
        begin(); vm.scale.startDemo(); pass(1.0); app.gauge.wake(); app.gauge.heard("AA:BB:CC:DD:EE:01"); pass(.5); assertEquals(Link.OFF, app.gauge.state.value.link); assertNull(vm.ui.shot)
        vm.startStop(); pass(2.0); assertTrue(vm.ui.running); app.gauge.heard("AA:BB:CC:DD:EE:01"); pass(.5); assertEquals(Link.OFF, app.gauge.state.value.link); assertTrue(vm.ui.running); vm.reset(); vm.reset(); pass(.5)
        val r = of<RecipeViewModel>().book.all.first(); vm.pick(r); pass(1.0); assertNotNull(vm.ui.recipe); esso(); assertNull(vm.ui.recipe); app.gauge.heard("AA:BB:CC:DD:EE:01"); pass(.2); assertNotEquals("에쏘 칸에서는 붙음", Link.OFF, app.gauge.state.value.link); snap("joining")
        tap("저울"); pass(.6); assertEquals("나가면 끊음", Link.OFF, app.gauge.state.value.link); assertNull(vm.ui.shot); assertEquals("골라 둔 레시피가 돌아옴", r.name, vm.ui.recipe?.name); assertTrue("쓰던 체험 저울은 그대로", vm.scale.state.value.demo); vm.pick(null)
    }
    @Test fun redo() { begin(); esso(); vm.tryShot(); until("run") { vm.ui.running }; pass(3.0); vm.reset(); pass(.5); assertFalse(vm.ui.running); assertNull(vm.ui.shot!!.done); pass(12.0); assertFalse("체험은 시작을 누를 때까지 쉼", vm.ui.running); vm.startStop(); pass(2.0); assertTrue(vm.ui.running); vm.gaugeOff(); pass(.5); assertTrue(vm.ui.shot!!.seek) }
    @Test fun panel() { begin(); vm.scale.startDemo(); pass(1.0); tap("체험 저울"); assertFalse("저울 창에는 압력센서가 없음", shown("압력센서")); snap("panel") }
    @Test fun notInBook() {   // 레시피북에서 내리는 중에 연 저울 창에는 없음 (태블릿에서 찾음)
        begin(); of<BrewViewModel>().start(of<RecipeViewModel>().book.all.first()); pass(1.5); assertTrue(of<BrewViewModel>().open); tap("저울 연결"); assertTrue(shown("저울 없이 체험하기")); assertFalse(shown("압력센서")); snap("book")
    }
    @Test fun sentFlow() {   // 부쿠가 보낸 유량은 그대로 씀
        fun pack(w: Int, sign: Int, f: Int) = ByteArray(20).also { b -> b[0] = 3; b[1] = 0x0b; b[7] = (w shr 16).toByte(); b[8] = (w shr 8).toByte(); b[9] = w.toByte(); b[10] = sign.toByte(); b[11] = (f shr 8).toByte(); b[12] = f.toByte(); b[13] = 80; b[19] = b.take(19).fold(0) { a, x -> a xor x.toInt() }.toByte() }
        assertEquals(Reading(12.34, 80, 1.87), Protocol.parse(Kind.BOOKOO, pack(1234, 0, 187))); assertEquals(-1.87, Protocol.parse(Kind.BOOKOO, pack(1234, 45, 187)).flow!!, 0.0)
        val m = ShotMeter(); var t = 0.0; while (t < 12) { m.tick(t, if (t > 1) 8.0 else 0.0, true, (t - 3).coerceAtLeast(0.0) * 2, t, 1.87); t += .1 }; assertEquals("다듬지 않음", 1.87, m.flow, 0.0)
        val n = ShotMeter(); t = 0.0; while (t < 12) { n.tick(t, if (t > 1) 8.0 else 0.0, true, (t - 3).coerceAtLeast(0.0) * 2); t += .1 }; assertEquals("안 보내는 저울은 무게의 기울기", 2.0, n.flow, .01)
    }
    /** 0.1g씩 끊기고 몰려서 오르는 무게(닷)도 유량이 튀지 않음. 압력과 무게는 그대로 */
    @Test fun smoothFlow() {
        val rnd = java.util.Random(7); val raw = { x: Double -> (x - 10).coerceIn(0.0, 14.0) * 2 }; val m = ShotMeter(); val live = ArrayList<Double>(); var t = 0.0; var w = 0.0
        while (m.finished == null && t < 60) { if (rnd.nextInt(4) > 0) w = maxOf(w, Math.round((raw(t) + rnd.nextGaussian() * .08) * 10) / 10.0); val b = if (t in 1.0..26.0) 8.0 + rnd.nextInt(3) * .1 else 0.0
            m.tick(t, b, true, w); if (t in 13.0..23.0) { live += m.flow}; t += .1 }
        val l = m.finished!!.points; val mid = l.filter { it.t in 12.5..21.5 }.map { it.f!! }
        assertTrue("그래프 ${mid.min()}~${mid.max()}", mid.all { it in 1.6..2.4 }); assertTrue("숫자 ${live.min()}~${live.max()}", live.all { it in 1.4..2.6 })
        assertTrue("나오기 전에는 0", l.filter { it.t in 1.0..7.0 }.all { it.f!! < .1 }); assertTrue("무게는 안 다듬음", l.filter { it.w!! > 0 }.all { Math.abs(it.w!! * 10 - Math.round(it.w!! * 10)) < 1e-6 })
        val o = Shot("a", 1L, "플레어", 18.0, 36.0, 30.0, 8.0, 28.0, 8.0, l); val back = Shot.from(JSONObject(o.json().toString()))!!; for ((a, b) in l.zip(back.points)) assertEquals("저장했다 열어도 같음", a.f!!, b.f!!, .06)
        val spiky = JSONObject(o.json().toString()).also { j -> val a = j.getJSONArray("pts"); for (i in 0 until a.length()) a.getJSONArray(i).put(3, if (i % 3 == 0) 6.5 else 0.0) }; assertTrue("예전에 튀게 남은 기록도", Shot.from(spiky)!!.points.filter { it.t in 12.5..21.5 }.all { it.f!! in 1.6..2.4 })
    }
    @Test fun keeps() {   // TDS와 유량도 저장됨
        val o = Shot("a", 1L, "플레어", 18.0, 36.0, 30.0, 8.0, 36.0, 8.0, tds = 9.04, points = listOf(ShotPoint(0.0, 1.0, 0.0, 2.0), ShotPoint(1.0, 8.0, 2.0, 2.0))); assertEquals(o, Shot.from(JSONObject(o.json().toString())))
        val old = Shot.from(JSONObject("""{"id":"x","pts":[[0,1,0],[0.5,2,1],[1,3,2],[1.5,3,3],[2,3,4]]}"""))!!; assertEquals("예전 기록은 무게에서 유량을 구함", 2.0, old.points[2].f!!, .01); assertNull(old.tds)
        assertNull(Shot.from(JSONObject("""{"id":"x","pts":[[0,1],[0.5,2]]}"""))!!.points[0].f)
    }
    @Test fun compares() { val a = Shot("a", 1, "플레어", 18.0, 36.0, 30.0, 8.0, 36.0, 8.0, emptyList()); assertEquals("지난 샷보다 최고 압력이 0.7bar 높아요", versus(8.7, 30.0, a)); assertEquals("지난 샷과 압력이 비슷하고 4초 짧아요", versus(8.1, 26.0, a)); assertEquals("지난 샷과 거의 같아요", versus(8.0, 30.4, a)) }
}
