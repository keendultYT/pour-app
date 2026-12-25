package com.keendult.pour.test

import com.keendult.pour.test.data.Mm
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.LabelPrinter
import com.keendult.pour.test.data.LabelSpec
import com.keendult.pour.test.data.packQr
import com.keendult.pour.test.label.*
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
private fun pic(w: Int, h: Int, f: (Int, Int) -> Boolean = { x, y -> (x * 7 + y * 3) % 11 < 4 }) = Raster(w, h, BooleanArray(w * h) { f(it % w, it / w) })

/** 공개 설명대로 답하는 가짜 프린터. 답은 두 조각으로 나눠 보냄. [failAt]번째 장에서 한 번 멈춤 */
class FakeNiimbot(val id: Int, val head: Int, val version: Int = 302, val failAt: Int = 0, val error: Int = 2) : Wire {
    override var got = Channel<ByteArray>(Channel.UNLIMITED)
    val seen = mutableListOf<Packet>(); var printed = 0; private var pages = 0; private var ends = 0; var broken = failAt > 0; private var asked = 0
    var slow = 1
    private fun say(cmd: Int, vararg d: Int) { val b = Packet(cmd, Packet.of(*d)).bytes(); got.trySend(b.copyOf(4)); got.trySend(b.copyOfRange(4, b.size)) }
    override suspend fun send(b: ByteArray) {
        val p = Packet.parse(b).first.single(); seen += p
        when (p.cmd) {
            0xC1 -> say(0xC2, 3); 0xA5 -> say(0xB5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, version / 100, version % 100)
            0x40 -> if (p.data[0].toInt() == 8) say(0x48, id shr 8, id and 255) else say(0x4A, 3)
            0xDC -> if (p.data[0].toInt() == 3 && head > 0) say(0xDF, 1, 0, 1, 0, head shr 8, head and 255, 1, 1, 1, 0)
            0x01 -> { pages = 0; ends = 0; asked = 0; say(2, 1) }
            0x21, 0x23, 0x03, 0x13, 0x20 -> say(mapOf(0x21 to 0x31, 0x23 to 0x33, 0x03 to 4, 0x13 to 0x14, 0x20 to 0x30).getValue(p.cmd), 1); 0x15 -> say(0x16, 1)
            0xE3 -> { ends++; if (broken && ends == failAt) { broken = false; say(0xDB, error) } else { say(0xE4, 1) } }
            0xA3 -> { asked++; if (pages < ends && asked % slow == 0) { pages++; printed++ }; say(0xB3, 0, pages, 100, 100) }
            0xF3 -> say(0xF4, 1)
        }
    }
}
class FakeRadio(val bots: Map<Near, FakeNiimbot>) : Radio {
    override var on = true; private var open: FakeNiimbot? = null; var closed = 0
    override fun look(found: (Near) -> Unit, fail: (String) -> Unit) { bots.keys.forEach(found) }
    override fun stop() {}
    override suspend fun open(address: String): Wire? = bots.entries.firstOrNull { it.key.address == address }?.value?.also { it.got = Channel(Channel.UNLIMITED); open = it }
    override fun close() { open?.got?.close(); open = null; closed++ }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class)
class NiimbotTest {
    /** 앞의 둘은 niimbluelib 주석에 있는 실제 신호, 나머지는 손으로 계산 */
    @Test fun knownBytes() {
        val row = Page.page(Job.B1, pic(96, 1) { x, _ -> x in 39..42 }, 96)[2]
        assertEquals("0000" + "000400" + "01" + "00270028" + "0029002a", hex(row.data)); assertEquals(0x83, row.cmd)
        assertEquals("5555830e007e000400010027" + "00280029002afaaaaa", hex(Packet(0x83, Packet.u16(0x7e) + row.data.drop(2)).bytes()))
        assertEquals("55554a01044faaaa", hex(Packet(0x4a, Packet.of(4)).bytes()))
        assertEquals("035555c10101c1aaaa", hex(Packet(Packet.CONNECT).bytes()))
        assertEquals(listOf("555521010323aaaa", "555523010123aaaa", "5555010700020000000000" + "04aaaa"), Page.start(Job.B1, 2, 3).map { hex(it.bytes()) })
        assertEquals(listOf("555523010123aaaa", "555521010323aaaa", "55550109" + "000200000000000100" + "0baaaa"), Page.start(Job.V4, 2, 3).map { hex(it.bytes()) })
        assertEquals("555501010101aaaa", hex(Page.start(Job.D110, 2, 3)[2].bytes()))
    }
    @Test fun pageShape() {
        val r = pic(381, 450) { x, y -> y in 10..19 || y >= 300 && x == 5 }
        val b1 = Page.page(Job.B1, r, 384); assertEquals(listOf(0x03, 0x13, 0x84, 0x85, 0x84, 0x84, 0x83, 0x83, 0xE3), b1.map { it.cmd }); assertEquals("01c201800001", hex(b1[1].data))   // 450 × 384, 한 장
        assertEquals("00000a", hex(b1[2].data)); assertEquals("000a" + "80807d" + "0a", hex(b1[3].data.copyOf(6))); assertEquals(6 + 48, b1[3].data.size)
        assertEquals("0014b4", hex(b1[4].data)); assertEquals("00c864", hex(b1[5].data)); assertEquals("012c" + "010000" + "64" + "0005", hex(b1[6].data)); assertEquals("0190" + "010000" + "32" + "0005", hex(b1[7].data))
        assertEquals(listOf(0x20, 0x03, 0x13, 0x15), Page.page(Job.D110, r, 384).take(4).map { it.cmd }); assertEquals("01c20180", hex(Page.page(Job.D110, r, 384)[2].data))
        val v = Page.page(Job.V4, r, 384); assertEquals(listOf(0xA3, 0x13), v.take(2).map { it.cmd }); assertTrue(v[0].reply.isEmpty()); assertEquals("01c20180000100000000000000", hex(v[1].data))
        // 머리 폭을 모르면 합계만
        assertEquals("0000" + "007d01" + "01", hex(Page.page(Job.B1, pic(381, 1) { _, _ -> true }, 0)[2].data.copyOf(6)))
    }
    @Test fun brokenAndJoined() {
        val a = Packet(0xB3, Packet.of(0, 1, 100, 100)).bytes(); val b = Packet(0x31).bytes(); val (l, rest) = Packet.parse(Packet.of(9, 0x55) + a + b + a.copyOf(5))
        assertEquals(listOf(0xB3, 0x31), l.map { it.cmd }); assertEquals(5, rest.size); assertEquals(1, Packet.parse(rest + a.copyOfRange(5, a.size)).first.size)
        assertEquals(listOf(0x31), Packet.parse(a.clone().also { it[5] = 9 } + b).first.map { it.cmd })
    }
    @Test fun turnAndFit() {
        val t = pic(3, 2) { x, y -> x == 2 && y == 0 }.turned(); assertEquals(2 to 3, t.w to t.h); assertTrue(t[1, 2]); assertEquals(1, (0..5).count { t[it % 2, it / 2] })   // 오른쪽 위 → 시계 방향으로 오른쪽 아래
        val r = pic(10, 1) { x, _ -> x == 5 }; assertTrue(r.fit(4)[2, 0]); assertTrue(r.fit(14)[7, 0]); assertEquals(1, (0..13).count { r.fit(14)[it, 0] })
    }
    @Test fun everyListedModel() = runBlocking {
        assertEquals(12, Model.entries.size); assertEquals(12, Model.entries.flatMap { it.ids }.toSet().let { Model.entries.count { m -> m.ids.all(it::contains) } })
        Model.entries.map { m -> async {
            val f = FakeNiimbot(m.ids[0], if (m.side) 96 else if (m.dpi == 300) 567 else 384); val n = Niimbot(f); val p = n.hello()
            assertEquals(m, p.model); assertEquals(5, p.version); assertEquals(75, p.battery); assertEquals(m.side, p.slim)
            val at = mutableListOf<Int>(); n.print(p, List(2) { if (m.side) pic(400, 120) else pic(if (m.dpi == 300) 591 else 400, 240) }, 9) { at += it }
            assertEquals("$m", 2, f.printed); assertEquals("$m", 2, at.last()); assertEquals(m.darkMax, f.seen.first { it.cmd == 0x21 }.data[0].toInt()); assertTrue(f.seen.any { it.cmd == 0xF3 })
            val s = f.seen.first { it.cmd == 0x13 }.data; assertTrue("$m", (s[2].toInt() and 255 shl 8) + (s[3].toInt() and 255) in p.head..p.head + 7)
        } }.forEach { it.await() }
    }
    @Test fun saysWhy() = runBlocking {
        val f = FakeNiimbot(785, 567, failAt = 1); val n = Niimbot(f); val p = n.hello()
        assertEquals("라벨이 없어요", try { n.print(p, listOf(pic(500, 100)), 3); null } catch (e: PrintFail) { e.message })
        val q = Niimbot(FakeNiimbot(9999, 0)).hello(); assertNull(q.model); assertEquals(384, q.head)
        val g = FakeNiimbot(785, 567); val m = Niimbot(g); m.hello(); g.got.close(); assertEquals(Niimbot.LOST, try { m.hello(); null } catch (e: PrintFail) { e.message })
    }
    @Test fun names() { for (x in listOf("B21_Pro-H1234", "B1-G5", "D110-A1", "N1", "M2-H", "b3s_1", "B21S-0")) assertTrue(x, looksLikeNiimbot(x)); for (x in listOf("BOOKOO_SC", "N10 Buds", "M2023", "B12", null, "TIMEMORE_Dot")) assertFalse("$x", looksLikeNiimbot(x)) }

    /** 작은 라벨: 폭과 QR이 D110 해상도(203dpi)에서 가운데 12mm만 찍혀도 읽힘 */
    @Test fun slimLabels() {
        val lp = LabelPrinter(ApplicationProvider.getApplicationContext())
        for (name in listOf("에티오피아 예가체프 게뎁 첼베사 워카 사카로 G1 무산소 내추럴 72시간", "케냐 AA")) for (h in listOf(15, 12)) for (qr in listOf(true, false)) {
            val b = Bean("b1734567890123", name, left = 100.0, total = 200.0).addPack(18.1, 18.0, "f"); val x = b.packs[0]
            val bmp = lp.draw(LabelSpec(b, x, "18.1", if (h == 15) Mm(50, 15) else Mm(40, 12), setOf("f", "k") + if (qr) setOf("q") else emptySet()), 203); assertEquals(if (h == 15) 400 to 120 else 320 to 96, bmp.width to bmp.height)
            bmp.captureRoboImage("build/shots/slim_${name.length}_${h}_$qr.png")
            val r = bmp.raster().turned().fit(96); if (qr) { val w = 5; val px = IntArray((r.w + 2 * w) * r.h) { i -> if (r[i % (r.w + 2 * w) - w, i / (r.w + 2 * w)]) 0xFF000000.toInt() else -1 }
                assertEquals(packQr(b, x), QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(r.w + 2 * w, r.h, px))), mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)).text) }
        }
    }
}

/** 창에서 처음부터 끝까지: 고르기 → 뽑기 → 라벨 떨어짐 → 이어서 → 좁은 프린터 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class PrintScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    /** 화면이 실제로 쓰는 앱 (ViewModel 공장이 첫 시험의 앱을 계속 씀) */
    private val app get() = vm.getApplication<PourApp>()
    private val vm get() = ViewModelProvider(rule.activity)[ShelfViewModel::class.java]
    private val wide = FakeNiimbot(785, 567, failAt = 2); private val thin = FakeNiimbot(2304, 96, version = 204)
    private val radio = FakeRadio(linkedMapOf(Near("AA:1", "B21_Pro-H123") to wide, Near("AA:2", "D110-A77") to thin))
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun wait(what: String, ok: () -> Boolean) { for (i in 0..300) { if (ok()) return; Thread.sleep(10); pass(.1) }; error("$what · ${vm.sheet} ${vm.desk.near.size} · ${vm.desk.at} ${vm.desk.why} ${vm.desk.trouble}") }
    private fun snap(n: String) { repeat(4) { Thread.sleep(80); pass(.2) }; rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/shots/pr_$n.png") }
    private fun tap(s: String) { val n = rule.onAllNodesWithText(s).onLast(); if (n.isDisplayed()) n.performClick() else n.performSemanticsAction(SemanticsActions.OnClick); pass(.6) }   // 밀어야 보이는 단추는 바로 누름
    private fun go(q: String? = null, font: Float = 1f, keep: Boolean = false) {
        rule.mainClock.autoAdvance = false; Shadows.shadowOf(ApplicationProvider.getApplicationContext<PourApp>()).grantPermissions(*BLE_PERMS); app.getSharedPreferences("printer", 0).edit().clear().commit(); app.getSharedPreferences("ui", 0).edit().putBoolean("seen_PRINT", true).commit(); if (!keep) app.radio = radio
        if (q != null) { appFont(font); RuntimeEnvironment.setQualifiers("$q-xhdpi"); rule.activityRule.scenario.recreate() }
        assertTrue(BLE_PERMS.all { rule.activity.checkSelfPermission(it) == 0 }); wait("load") { vm.shelf.ready.value }; vm.shelf.run { beans.value.forEach { removeBean(it.id) } }
        var b = Bean("p1", "에티오피아 예가체프 게뎁 첼베사 워카 사카로 G1 무산소 내추럴 72시간", roaster = "프릳츠", left = 100.0, total = 200.0); repeat(3) { b = b.addPack(18.1, 18.0, "f") }
        vm.shelf.put(b); vm.showPart(1); rule.onNodeWithText("원두/도감").performClick(); pass(.6); wait("bean") { vm.shelf.bean("p1")?.packs?.size == 3 }; vm.labels("p1", listOf(1, 2, 3)); wait("panel") { rule.onAllNodesWithText("그림 저장").fetchSemanticsNodes().isNotEmpty() }; pass(1.5)
    }
    @Test fun wholeWay() {
        go(); snap("label"); tap("인쇄"); wait("near") { vm.desk.near.size == 2 }; snap("pick")
        tap("B21_Pro-H123"); wait("link") { vm.desk.printer != null }; assertFalse(vm.desk.narrow); snap("ready"); wide.slow = 3
        tap("3장 인쇄"); wait("stop") { vm.desk.at == Desk.At.STOP }; assertEquals("라벨이 없어요", vm.desk.why); snap("stop")
        val d0 = vm.desk.done; assertEquals(1, d0); tap("남은 ${3 - d0}장 이어서"); wait("done") { vm.desk.at == Desk.At.DONE }; assertEquals(3, vm.desk.done); assertEquals(3, wide.printed); snap("done")
        // 다음부터 바로 그 프린터로
        tap("닫기"); pass(1.0); assertNull(vm.sheet); assertNull(vm.desk.printer); vm.labels("p1", listOf(1, 2, 3)); pass(.8); tap("인쇄"); wait("again") { vm.desk.printer != null }; assertEquals(Desk.At.READY, vm.desk.at)
        // 좁은 프린터로 바꾸기
        tap("바꾸기"); tap("D110-A77"); wait("thin") { vm.desk.printer?.id == 2304 }; assertTrue(vm.desk.narrow); assertEquals(2, vm.desk.dark); snap("thin")
        tap("40 × 12"); assertEquals(12, vm.desk.slim); snap("thin12"); thin.slow = 4; tap("3장 인쇄"); snap("run")
        vm.sheet = null; pass(1.0); wait("behind") { vm.desk.at == Desk.At.DONE }; assertEquals(3, thin.printed)   // 창을 닫아도 끝까지
        val s = thin.seen.first { it.cmd == 0x13 }.data; assertEquals("01400060", hex(s))   // 줄 320 · 칸 96
        wait("drop") { vm.desk.printer == null }
    }
    /** 첫 인쇄에만 안내가 먼저, 고르기 창의 물음표로 다시 */
    @Test fun guideFirst() {
        go(); app.getSharedPreferences("ui", 0).edit().remove("seen_PRINT").commit(); tap("인쇄"); pass(1.0); assertEquals(Guide.PRINT, vm.guide); assertTrue(vm.sheet is Sheet.Label)
        listOf(listOf(1.2, 1.2, 1.9), listOf(2.2), listOf(1.6, 1.8), listOf(2.4, 1.2), listOf(1.8, 1.3, 1.9), listOf(2.2, 1.0, 1.2)).forEachIndexed { i, l ->
            rule.onNode(hasContentDescription("${i + 1}번째 장면", substring = true)).performClick(); l.forEachIndexed { k, t -> pass(t); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/shots/g_print${i + 1}${"abc"[k]}.png") } }
        tap("프린터 고르기"); assertNull(vm.guide); wait("near") { vm.desk.near.size == 2 }; snap("help")
        rule.onNodeWithContentDescription("안내 보기").performClick(); pass(1.0); assertEquals(Guide.PRINT, vm.guide); tap("닫기"); assertNull(vm.guide); assertEquals(2, vm.desk.near.size)
        tap("B21_Pro-H123"); wait("link") { vm.desk.printer != null }; assertTrue(rule.onAllNodesWithContentDescription("안내 보기").fetchSemanticsNodes().isEmpty())
    }
    @Test fun offAndNone() {
        app.radio = FakeRadio(emptyMap()); go(keep = true); tap("인쇄"); assertEquals(Desk.At.PICK, vm.desk.at); vm.desk.connect(Near("ZZ", "B1-X")); wait("fail") { !vm.desk.linking }; snap("fail"); assertTrue(vm.desk.trouble.contains("연결하지 못했어요"))
    }
    @Test fun stopHalf() { go(); wide.broken = false; wide.slow = 9; tap("인쇄"); tap("B21_Pro-H123"); wait("link") { vm.desk.printer != null }; tap("3장 인쇄"); wait("sending") { wide.seen.any { it.cmd == 0x01 } }; assertEquals(Desk.At.RUN, vm.desk.at); tap("멈추기"); assertEquals(Desk.At.READY, vm.desk.at); wait("end") { wide.seen.any { it.cmd == 0xF3 } } }
    @Test fun small() { go("w360dp-h740dp-port-night", 1.3f); tap("인쇄"); snap("small_pick"); tap("D110-A77"); wait("thin") { vm.desk.printer != null }; snap("small_thin"); tap("바꾸기"); tap("B21_Pro-H123"); wait("w") { vm.desk.printer?.id == 785 }; snap("small_ready"); appFont(1f) }
}
