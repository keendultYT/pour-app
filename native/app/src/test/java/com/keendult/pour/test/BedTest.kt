package com.keendult.pour.test

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot

/** 그린 베드: 가운데에서 [floor]까지 가루, [rim]까지 물든 종이. [shade] = 오른쪽 절반 그림자, [lean] = 한쪽으로 몰림, [flecks] = 가루 사이의 밝은 조각 */
internal fun drawBed(w: Int, h: Int, floor: Double = .62, rim: Double = .84, shade: Boolean = false, lean: Double = .0, seed: Int = 7, flecks: Boolean = false): Bitmap {
    val r = java.util.Random(seed.toLong()); val p = IntArray(w * h); val R = minOf(w, h) * .5
    for (y in 0 until h) for (x in 0 until w) { val dx = x - w / 2.0; val dy = y - h / 2.0; val d = hypot(dx, dy) / R
        val f = floor * (1 + lean * kotlin.math.cos(atan2(dy, dx))); val n = r.nextInt(18) - 9
        var c = if (d < f) intArrayOf(62, 42, 30) else if (d < rim) intArrayOf(186, 150, 108) else if (d < 1) intArrayOf(232, 214, 184) else intArrayOf(210, 212, 214)
        if (flecks && d < f && (x / 14 * 7919 + y / 14 * 104729) % 9 == 0) c = intArrayOf(150, 110, 70)
        if (shade && x > w / 2) c = c.map { it * 45 / 100 }.toIntArray()
        fun q(i: Int) = (c[i] + n).coerceIn(0, 255)
        p[y * w + x] = 0xFF shl 24 or (q(0) shl 16) or (q(1) shl 8) or q(2) }
    return Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888)
}

/** 베드 사진: 경계 읽기, 원에 맞추기, 기록에 남기기와 빼기 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class BedTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as QuietApp
    private fun pass(sec: Double) { repeat((sec * 20).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(50) } }
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private fun shown(s: String) = rule.onAllNodes(hasText(s, substring = true) or hasContentDescription(s, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun shot(n: String) = rule.onRoot().captureRoboImage("build/shots/bed_$n.png")
    private fun until(what: String, f: () -> Boolean) { for (i in 0..300) { if (f()) { pass(.2); return }; pass(.1); Thread.sleep(10) }; shot("stuck"); fail(what) }
    private fun tap(s: String) { rule.onAllNodes((hasText(s, substring = true) or hasContentDescription(s, substring = true)) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(.4) }
    private fun file(b: Bitmap): Uri { val f = File.createTempFile("bed", ".png"); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; return Uri.fromFile(f) }

    @Test fun reads() {
        val a = lookBed(drawBed(480, 480)); assertTrue(a.clear); assertEquals(Bed.EVEN, a.guess); assertEquals(.62, a.floor.average(), .03); assertEquals(.84, a.rim.average(), .04)
        // 절반이 그림자여도 자리는 그대로
        val s = lookBed(drawBed(480, 480, shade = true)); assertEquals(.62, s.floor.average(), .05)
        // 한쪽으로 몰렸으면 고르다고 하지 않음. 아무것도 없는 사진에서는 경계를 말하지 않음
        assertEquals(Bed.TILT, lookBed(drawBed(480, 480, lean = .3)).guess); assertEquals(.62, lookBed(drawBed(480, 480, flecks = true)).also { assertEquals(Bed.EVEN, it.guess) }.floor.average(), .03); val n = lookBed(Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF888888.toInt()) }); assertFalse(n.clear); assertNull(n.guess)
    }
    @Test fun sameRecipe() {
        fun r(id: String, n: String, d: Long, b: Bed? = Bed.EVEN) = Record(id, d, n, 150.0, 240.0, 15.0, "", emptyList()).let { if (b == null) it else it.withBed(b, "") }
        val all = listOf(r("a", "하나", 1), r("b", "둘", 2), r("c", "하나", 3), r("d", "하나", 4, null), r("e", "하나", 5), r("f", "하나", 6), r("g", "하나", 9), r("s", "저울 추출", 1), r("t", "저울 추출", 2))
        assertEquals(listOf("c", "e", "f"), r("me", "하나", 7).pastBeds(all).map { it.id }); assertEquals(listOf("b"), r("me", "둘", 7).pastBeds(all).map { it.id }); assertTrue(all.last().pastBeds(all).isEmpty())
        // 화면: 다른 레시피만 있으면 이번 사진만, 같은 레시피가 있으면 함께
        val T = 1_790_000_000_000; fun put(vararg l: Record) = runBlocking { app.records.load(); l.forEach { app.records.add(it) } }
        val on = r("me", "하나", T); val list = androidx.compose.runtime.mutableStateOf(listOf(r("b", "둘", T - 9), on)); put(on)
        rule.activity.runOnUiThread { rule.activity.setContentView(androidx.compose.ui.platform.ComposeView(rule.activity).apply { setContent { com.keendult.pour.test.ui.PourTheme { com.keendult.pour.test.ui.BedSection(of<BrewViewModel>().bed, on, list.value) {} } } }) }; pass(1.0)
        assertTrue(shown("이번")); assertFalse(shown("같은 레시피로 내린 베드")); list.value += r("a", "하나", T - 90_000_000); pass(1.0); assertTrue(shown("같은 레시피로 내린 베드")); shot("same")
    }
    @Test fun keeps() {
        val r = Record("x1", 1_790_000_000_000, "보통 레시피", 150.0, 240.0, 15.0, "", emptyList()).with { put("memo", "남김") }; val old = Record("x0", 1_789_900_000_000, "보통 레시피", 150.0, 240.0, 15.0, "", emptyList()).withBed(Bed.WALL, "")
        runBlocking { app.records.load(); app.records.add(old); app.records.add(r) }; pass(1.0); val d = of<BrewViewModel>().bed; fun now() = app.records.list.value.first { it.id == "x1" }
        d.photo(file(drawBed(900, 1200)), false, r); until("fit") { d.at == BedDesk.At.FIT }; pass(1.0); shot("fit"); tap("사진 크게"); tap("사진 작게"); tap("이대로 보기"); until("show") { d.at == BedDesk.At.SHOW }; pass(1.2)
        assertEquals(720, d.cut!!.width); assertEquals(Bed.EVEN, d.bed); assertTrue(shown("고른 베드")); shot("show")
        tap("모양이 달라요"); pass(.4); assertTrue(shown("어떤 모양에 가까워요?")); shot("pick"); tap("끊긴 베드"); tap("기록에 남기기"); until("kept") { now().bed != null && d.at == null }
        val (k, p) = now().bed!!; assertEquals(Bed.GAP, k); assertTrue(File(app.filesDir, "beds/$p.jpg").exists()); assertTrue(now().more.contains("남김"))
        d.show(now()); until("again") { d.at == BedDesk.At.SHOW }; pass(1.0); assertTrue(d.saved); shot("saved"); assertFalse(shown("기록에 남기기")); tap("사진 빼기"); tap("빼기"); until("gone") { now().bed == null }; assertFalse(File(app.filesDir, "beds/$p.jpg").exists()); assertTrue(now().more.contains("남김"))
        // 흐려서 모르겠으면 고르게 함
        d.photo(file(Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF998877.toInt()) }), false, r); until("fit") { d.at == BedDesk.At.FIT }; tap("이대로 보기"); until("show") { d.at == BedDesk.At.SHOW }; assertNull(d.bed); assertTrue(shown("어떤 모양에 가까워요?")); assertFalse(shown("바닥 가루의 끝")); shot("unsure"); d.close(); pass(.5)
        // 못 여는 파일
        d.photo(Uri.fromFile(File("/none.jpg")), false, r); pass(1.0); assertNull(d.at)
        runBlocking { File(app.filesDir, "beds").mkdirs(); val f = File(app.filesDir, "beds/bold.jpg").apply { writeText("x") }; d.sweep(setOf("bold"), f.lastModified() + 200_000_000); assertTrue(f.exists()); d.sweep(emptySet()); assertTrue(f.exists()); d.sweep(emptySet(), f.lastModified() + 200_000_000); assertFalse(f.exists()) }
    }
}
