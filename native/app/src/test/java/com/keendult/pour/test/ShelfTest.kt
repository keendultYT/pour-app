package com.keendult.pour.test

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Filter
import com.keendult.pour.test.data.LabelPrinter
import com.keendult.pour.test.data.LabelSpec
import com.keendult.pour.test.data.Mix
import com.keendult.pour.test.data.QrHit
import com.keendult.pour.test.data.Shelf
import com.keendult.pour.test.data.St
import com.keendult.pour.test.data.Use
import com.keendult.pour.test.data.Water
import com.keendult.pour.test.data.beanFrom
import com.keendult.pour.test.data.findPack
import com.keendult.pour.test.data.info
import com.keendult.pour.test.data.packQr
import com.keendult.pour.test.data.parseTitle
import com.keendult.pour.test.data.toJson
import com.keendult.pour.test.data.today0
import com.keendult.pour.test.data.SAMPLE
import com.keendult.pour.test.data.sampleBean
import com.keendult.pour.test.data.waterFrom
import com.keendult.pour.test.scale.Portioner
import com.keendult.pour.test.scale.ScaleLink
import com.keendult.pour.test.scale.ScaleState
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.ui.PortionActions
import com.keendult.pour.test.ui.PortionScreen
import com.keendult.pour.test.ui.PourTheme
import com.keendult.pour.test.ui.pour
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import com.keendult.pour.test.data.Mm

private const val D = 86_400_000L
private val LONG = "에티오피아 예가체프 게뎁 첼베사 워카 사카로 G1 무산소 내추럴 72시간"
private fun beans(t: Long = today0()) = listOf(
    Bean("b1", "콜롬비아 핑크 버번", "프릳츠", "자스민 · 복숭아 · 홍차", "콜롬비아", level = "약", roast = t - 20 * D, total = 200.0, left = 146.0, created = 5),
    Bean("b2", LONG, "아주 긴 이름의 로스터리 커피 컴퍼니", "블루베리 · 딸기잼 · 밀크초콜릿 · 라벤더", "에티오피아", level = "약", roast = t - 9 * D, total = 500.0, left = 320.5, created = 4)
        .addPack(18.1, 18.0, "f").addPack(17.9, 18.0, "f").addPack(18.0, 18.0, "f").addPack(30.0, 30.0, "g"),
    Bean("b3", "케냐 AA", "", "", "케냐", level = "중", roast = t - 48 * D, total = 200.0, left = 40.0, created = 3),
    Bean("b4", "과테말라", "로스터리", "", "과테말라", level = "중강", roast = t - 30 * D, total = 200.0, left = 18.0, created = 2).addPack(18.0, 18.0, "f"),
    Bean("b5", "브라질", "", "", "브라질", level = "강", roast = t - 60 * D, total = 200.0, left = 0.0, created = 1),
)
private fun waters(t: Long = today0()) = listOf(
    Water("w1", "제주삼다수", parts = listOf("sd" to 100.0)),
    Water("w2", "아침 물", parts = listOf("sd" to 60.0, "ev" to 40.0), cz = listOf(Mix("tonik", .65, "d"))),
    Water("w3", "브리타 (우리 집)", true, gh = 71.4, kh = 53.5, filter = Filter(t - 40 * D, 28)),
)

private val IT = setOf("s", "no", "f", "a", "k", "q")

/** 계산과 저장 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class ShelfTest {
    @Test fun beanStates() {
        val b = beans()
        assertEquals(listOf(St.READY, St.RESTING, St.OLD, St.FROZEN, St.DONE), b.map { it.status() })

        assertEquals(236.5, b[1].left, 1e-9)
        assertEquals(b[1], beanFrom(JSONObject(b[1].toJson().toString()))); waters().forEach { assertEquals(it, waterFrom(JSONObject(it.toJson().toString()))) }
        val f = b[0].freeze(true, today0() - 5 * D); assertEquals(15, f.age()); assertEquals(15, f.freeze(false).age())
        val t = parseTitle("[프릳츠] 에티오피아 예가체프 게뎁 G1 내추럴 약배전 200g")
        assertEquals(listOf("프릳츠", "에티오피아", "내추럴", "약", 200), listOf(t.roaster, t.origin, t.process, t.level, t.weight))
    }

    @Test fun stockComesAndGoes() = runBlocking {
        val f = File.createTempFile("shelf", ".json").also { it.delete() }; val s = Shelf(f).also { it.load() }
        beans().reversed().forEach { s.put(it) }
        assertEquals(listOf(Use("b1", 15.2)), s.take("b1", 0, 15.2)); assertEquals(130.8, s.bean("b1")!!.left, 1e-9)
        s.giveBack(listOf(Use("b1", 15.2))); assertEquals(146.0, s.bean("b1")!!.left, 1e-9)
        assertEquals(listOf(Use("b3", 40.0)), s.take("b3", 0, 55.0))                  // 모자라면 있는 만큼
        val u = s.take("b2", 2, 25.0); assertEquals(listOf(Use("b2", 17.9, 2)), u); assertEquals(236.5, s.bean("b2")!!.left, 1e-9)  // 얼린 봉지는 남은 양을 안 건드림
        assertTrue(findPack(packQr(s.bean("b2")!!, s.bean("b2")!!.packs[1]), s.beans.value, false) is QrHit.No)
        s.giveBack(u); assertTrue(findPack("POUR1:b2:2:17.9", s.beans.value, false) is QrHit.Ok)
        assertTrue(findPack("https://pour.keendult.com", s.beans.value, false) is QrHit.No)
        s.flush(); val r = Shelf(f).also { it.load() }; assertEquals(s.beans.value, r.beans.value)
    }

    /** 백업과 겹칠 때: 이 앱 것 두기 / 백업 것으로 */
    @Test fun clash() = runBlocking {
        val web = JSONObject().put("beans", org.json.JSONArray().put(beans()[0].toJson()).put(beans()[2].toJson()))
        for (keep in listOf(true, false)) {
            val s = Shelf(File.createTempFile("shelf", ".json").also { it.delete() }).also { it.load() }
            s.merge(web, true, true); assertTrue(s.clashes(web).isEmpty())
            s.edit("b1") { it.copy(left = 100.0) }; assertEquals(listOf("콜롬비아 핑크 버번"), s.clashes(web))
            s.merge(web, true, keep); assertEquals(if (keep) 100.0 else 146.0, s.bean("b1")!!.left, 1e-9)
        }
    }

    private fun run(p: Portioner, w: (Double) -> Double, sec: Double) { var t = 0.0; while (t < sec) { p.tick(t, w(t)); t += .1 } }
    @Test fun portionByScale() {
        var no = 0; val saved = linkedMapOf<Int, Double>()
        val p = Portioner(18.0, 3, { no++; saved[no] = it; no }, { n, g -> saved[n] = g }, { saved.remove(it) })
        run(p, { ScaleLink.demoPortion(it, 18.0) }, 27.0)
        assertEquals(Portioner.Phase.END, p.phase); assertEquals(listOf(18.1, 17.9, 18.2), saved.values.toList())
        // 목표보다 모자라면 저절로 기록하지 않음
        val q = Portioner(18.0, 1, { 1 }, { _, _ -> }, {}); run(q, { if (it < 1) 0.0 else if (it < 3) 120.0 else 135.0 }, 12.0)
        assertEquals(Portioner.Phase.FILL, q.phase); assertTrue(q.canRecord()); q.record(); assertEquals(15.0, q.bags[0].g, 1e-9)
    }

    @Test fun labels() {
        val l = LabelPrinter(ApplicationProvider.getApplicationContext()); val b = beans()[1]
        val rec = Backed.records.first { it.samples.size > 2 }
        for ((n, s) in listOf(
            "label_ice" to LabelSpec(b, b.packs[0], "18.1", Mm.SMALL, IT), "label_plot" to LabelSpec(sampleBean(), sampleBean().packs[0], "18.0", Mm.LONG, IT, com.keendult.pour.test.data.sampleRecord()), "label_plot_long" to LabelSpec(b, b.packs[3], "30", Mm.LONG, IT, com.keendult.pour.test.data.sampleRecord(), "맛있게 드세요"), "label_gift" to LabelSpec(b, b.packs[3], "30", Mm.LONG, IT, rec, "맛있게 드세요"),
            "label_plain" to LabelSpec(beans()[2].addPack(18.0, 18.0, "f"), beans()[2].addPack(18.0, 18.0, "f").packs[0], "18", Mm.SMALL, IT - "q"), "label_icetall" to LabelSpec(b, b.packs[1], "18", Mm.LONG, IT + "o" + "v" + "p"),
        )) {
            val bmp = l.draw(s); bmp.captureRoboImage("build/shots/$n.png")
            if (s.pack.k == "f" && "q" in s.items) assertEquals(packQr(s.bean, s.pack), read(bmp))
        }
    }
    /** 어떤 크기, 어떤 항목이든: 가장자리를 안 넘고, QR이 읽히고, 이름과 무게는 늘 있음 */
    @Test fun everySize() {
        val p = LabelPrinter(ApplicationProvider.getApplicationContext()); val rec = com.keendult.pour.test.data.sampleRecord()
        val rich = beans()[1].copy(region = "예가체프", variety = "74110, 74112 토착종", process = "무산소 내추럴 72시간"); val plain = Bean("b3", "케냐 AA", left = 40.0, total = 200.0).addPack(18.0, 18.0, "f")
        val mid = sampleBean(); val all = com.keendult.pour.test.data.labelItems("f").map { it.first }.toSet(); val bad = mutableListOf<String>(); var n = 0
        val sizes = Mm.ALL + listOf(Mm(20, 12), Mm(20, 100), Mm(25, 25), Mm(50, 20), Mm(50, 19), Mm(35, 45), Mm(50, 100), Mm(30, 15))
        fun look(tag: String, a: com.keendult.pour.test.data.Art, qr: String?, dpi: Int) {
            val b = a.pic; val w = b.width; val h = b.height; val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h); val e = (.7 * dpi / 25.4).toInt(); n++
            val out = px.indices.count { px[it] == -16777216 && (it % w < e || it % w >= w - e || it / w < e || it / w >= h - e) }; if (out > 0) bad += "$tag 가장자리 $out"
            if (px.count { it == -16777216 } < 200) bad += "$tag 거의 빈 라벨"
            if (qr != null && "QR" !in a.lost) try { if (read(b) != qr) bad += "$tag QR 값" } catch (x: com.google.zxing.ReaderException) { bad += "$tag QR 안 읽힘" }
        }
        for (dpi in listOf(203, 300)) for (m in sizes) for ((bn, b) in listOf("rich" to rich, "mid" to mid, "plain" to plain)) for ((k, it) in listOf("base" to IT, "all" to all, "none" to emptySet())) for (r in listOf(null, rec)) {
            val x = b.packs[0]; val a = p.art(LabelSpec(b, x, "18.1", m, it, r.takeIf { m.long }), dpi); val tag = "${m.key} $bn $k ${r != null} $dpi"
            look(tag, a, packQr(b, x).takeIf { _ -> "q" in it && !(m.slim && m.w < 30) }, dpi)
            if (dpi == 300 && r != null && k != "none" && bn != "plain") a.pic.captureRoboImage("build/shots/sz_${bn}_${k}_${m.key}.png")
        }
        for (m in sizes) for (b in listOf(rich, mid)) { val o = b.addPack(18.0, 18.0, "r").copy(left = 40.0); val x = o.live("r").first(); val a = p.art(LabelSpec(o, x, "18.0", m, com.keendult.pour.test.data.firstItems("r", false), rec.takeIf { m.long }), 203); look("${m.key} room", a, packQr(o, x).takeIf { _ -> !(m.slim && m.w < 30) }, 203); a.pic.captureRoboImage("build/shots/sz_room_${b.id}_${m.key}.png") }
        val gift = beans()[1]; for (m in sizes) { val a = p.art(LabelSpec(gift, gift.packs[3], "30", m, com.keendult.pour.test.data.firstItems("g", false), rec.takeIf { m.long }, "맛있게 드세요"), 203); look("${m.key} gift", a, null, 203); a.pic.captureRoboImage("build/shots/sz_gift_${m.key}.png") }
        println("SIZES $n"); assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
    @Test fun cupsAndPrice() {
        val b = Bean("x", "케냐", total = 200.0, left = 146.0, price = 22000, priceG = 200.0)
        assertEquals(9, b.cups(null)); assertEquals(8, b.cups(18.0)); assertEquals(0, b.copy(left = 10.0).cups(18.0)); assertEquals(1, b.copy(left = 18.0).cups(18.0))
        assertEquals(110.0, b.perG!!, 1e-9); assertEquals(54.0, b.drunk, 1e-9); assertEquals(54.0, b.addPack(18.0, 18.0, "f").drunk, 1e-9); assertEquals(72.0, b.addPack(18.0, 18.0, "f").usePack(1, 5L).drunk, 1e-9)
        assertEquals(110.0, b.copy(total = 250.0).perG!!, 1e-9); assertEquals(b, beanFrom(JSONObject(b.toJson().toString()))); assertEquals(null, beans()[0].perG)
        fun r(id: String, at: Long, g: Double?) = com.keendult.pour.test.data.Record(id, at, "n", 100.0, 200.0, g, "", emptyList(), JSONObject().put("beanId", "x").toString())
        assertEquals(mapOf("x" to 18.0), com.keendult.pour.test.data.doses(listOf(r("a", 9, 18.0), r("b", 5, 15.0), r("c", 10, null))))
        val d = BeanDraft(b).apply { roast = 1L; level = "중"; name = "케냐 2" }; assertEquals(200.0, d.build()!!.priceG, 1e-9); d.price = "30000"; d.total = "250"; assertEquals(120.0, d.build()!!.perG!!, 1e-9); d.price = ""; assertEquals(null, d.build()!!.perG)
    }
    private fun read(b: Bitmap): String {
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width, b.height, px))), mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)).text
    }
    private object Backed {
        val records by lazy {
            val dir = java.nio.file.Files.createTempDirectory("l").toFile()
            val b = com.keendult.pour.test.data.Backup(File(dir, "w"), com.keendult.pour.test.data.Records(File(dir, "r")), Shelf(File(dir, "s")))
            runBlocking { b.read(ShelfTest::class.java.getResource("/web-backup.json")!!.readText()) }.records
        }
    }
}

/** 화면 사진과 처음부터 끝까지 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h892dp-xhdpi")
class ShelfScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun vm() = ViewModelProvider(rule.activity)[ShelfViewModel::class.java]
    private fun wait(what: String, ok: () -> Boolean) { for (i in 0..200) { if (ok()) return; Thread.sleep(10); pass(.1) }; error(what) }
    private fun go(q: String? = null, part: Int = 0) {
        rule.mainClock.autoAdvance = false
        if (q != null) { RuntimeEnvironment.setQualifiers("$q-xhdpi"); rule.activityRule.scenario.recreate() }
        wait("load") { vm().shelf.ready.value }
        vm().shelf.run { beans.value.forEach { removeBean(it.id) }; waters.value.forEach { removeWater(it.id) } }
        run { beans().reversed().forEach { vm().shelf.put(it) }; waters().forEach { vm().shelf.put(it) } }
        vm().showPart(part); rule.onNodeWithText("원두/도감").performClick(); pass(1.0)
    }
    private fun snap(n: String) { pass(1.0); rule.onAllNodes(androidx.compose.ui.test.isRoot()).onLast().captureRoboImage("build/shots/s_$n.png") }
    private fun tap(s: String) { rule.onAllNodesWithText(s).onLast().performClick(); pass(1.0) }

    @Test fun phoneBeans() {
        go(); snap("beans"); tap("콜롬비아 핑크 버번"); snap("bean")
        vm().form("b2"); snap("form"); vm().sheet = null; pass(1.0)
        vm().form(title = "[프릳츠] 에티오피아 예가체프 게뎁 G1 내추럴 약배전 200g"); snap("form_new"); vm().sheet = null; pass(1.0)
        vm().choosePortion("b2"); snap("setup")
        vm().sheet = null; vm().choosePortion(); snap("choose")
    }
    @Test fun small() { go("w345dp-h700dp"); snap("small_beans"); vm().showPart(1); snap("small_packs"); tap(LONG); snap("small_pack"); vm().showPart(2); snap("small_water") }
    @Test fun bigFont() { appFont(1.5f); go("w360dp-h740dp"); snap("big_beans"); vm().showPart(2); snap("big_water"); appFont(1f) }
    @Test fun wide() { go("w1280dp-h800dp-land"); tap("콜롬비아 핑크 버번"); snap("wide_bean"); vm().showPart(1); pass(1.0); tap(LONG); snap("wide_pack"); vm().showPart(2); pass(1.0); tap("아침 물"); snap("wide_water") }
    @Test fun fold() { go("w841dp-h701dp-land"); tap(LONG); snap("fold_bean") }
    @Test fun water() {
        go(part = 2); snap("water"); tap("브리타 (우리 집)"); snap("water_tap"); vm().waterForm("w2"); snap("water_form"); vm().sheet = Sheet.AddWater; snap("water_add")
    }
    @Test fun labelPanel() {
        go(part = 1); snap("packs"); vm().labels("b2", listOf(1, 2, 3)); repeat(8) { Thread.sleep(150); pass(.2) }; snap("label"); vm().labels("b2", listOf(4)); pass(.5); Thread.sleep(500); snap("label_gift")
    }

    /** 라벨 화면: 무엇을 눌러도 미리보기 · 칸 · 버튼이 그 자리. 고른 것은 다음에도 */
    @Test fun labelStays() {
        go(part = 1); val pref = vm().getApplication<android.app.Application>().getSharedPreferences("ui", 0); fun wipe() = pref.edit().apply { pref.all.keys.filter { it.startsWith("label") && it != "labelMsg" }.forEach(::remove) }.commit()
        wipe()
        vm().labels("b2", listOf(1, 2, 3)); pass(1.5)
        fun at(s: String) = rule.onAllNodesWithText(s).onLast().fetchSemanticsNode().boundsInRoot
        fun spots() = listOf("크기", "넣을 것", "공유", "그림 저장", "인쇄", "1/3").map(::at)
        val was = spots()
        for (m in Mm.ALL) { tap("$m"); repeat(2) { Thread.sleep(60); pass(.1) }; assertEquals("$m", was, spots()); assertEquals(m, (vm().sheet as Sheet.Label).size); if (m == Mm.LONG || m.h == 12) snap("size_${m.key}") }
        tap("직접 적기"); snap("size_own"); assertEquals(was, spots()); vm().resize(vm().sheet as Sheet.Label, Mm(40, 25)); tap("넣을 것"); assertEquals(was, spots()); snap("items")
        tap("로스터리 노트"); tap("가공"); assertEquals(was, spots()); assertFalse("no" in vm().items(vm().sheet as Sheet.Label)); assertTrue("p" in vm().items(vm().sheet as Sheet.Label))
        vm().sheet = null; pass(1.0); vm().labels("b2", listOf(1)); (vm().sheet as Sheet.Label).let { assertEquals(Mm(40, 25), it.size); assertFalse("no" in vm().items(it)); assertTrue("p" in vm().items(it)) }
        vm().labels("b2", listOf(4)); assertEquals(Mm.LONG, (vm().sheet as Sheet.Label).size); vm().sheet = null; wipe()   // 선물은 따로
        vm().shelf.edit("b1") { it.copy(price = 22000, priceG = 200.0) }; vm().showPart(0); pass(1.0); tap("콜롬비아 핑크 버번"); snap("bean_price"); rule.onNodeWithText("110원").assertExists()
    }

    /** 상온 소분: 하나씩 마시다 몇 개만 얼리면 그것만 날짜가 멈추고, 꺼내면 이어서 셈 */
    @Test fun roomPacks() {
        val t = today0(); val r = t - 15 * D; var b = Bean("m", "예가체프 첼베사", "프릳츠", level = "중", roast = r, total = 100.0, left = 72.0, created = 1)
        repeat(4) { b = b.addPack(18.0, 18.0, "r", t - 5 * D) }
        assertEquals(0.0, b.left, 1e-9); assertEquals(15, b.ageOf(b.packs[0], t)); assertEquals(St.READY, b.status()); assertEquals("15일째", b.days()); assertEquals(28.0, b.drunk, 1e-9)
        b = b.movePacks(listOf(1, 2), "f", t); assertEquals(2, b.live("r").size); assertEquals(2, b.live("f").size); assertEquals(t - 5 * D, b.packs[0].at)
        val later = t + 10 * D; assertEquals(15, b.ageOf(b.packs[0], later)); assertEquals(25, b.ageOf(b.packs[2], later))
        b = b.movePacks(listOf(1), "r", later); assertEquals(15, b.ageOf(b.packs[0], later)); assertEquals(18, b.ageOf(b.packs[0], later + 3 * D)); assertEquals(null, b.packs[0].iced)
        b = b.movePacks(listOf(1), "f", later + 3 * D); assertEquals(18, b.ageOf(b.packs[0], later + 90 * D))                    // 두 번 얼려도
        assertEquals(b, beanFrom(b.toJson())); assertEquals(b, b.movePacks(listOf(1), "f", later + 9 * D))
        // 예전에 얼린 소분(날수 기록이 없음)을 꺼내도 얼릴 때 날짜부터
        val old = Bean("o", "옛 원두", roast = t - 30 * D, left = 0.0, total = 18.0, packs = listOf(com.keendult.pour.test.data.Pack(1, 18.0, 18.0, "f", t - 20 * D, 10, 18.0)))
        assertEquals(10, old.ageOf(old.packs[0], t)); assertEquals(St.FROZEN, old.status()); val out = old.movePacks(listOf(1), "r", t); assertEquals(10, out.ageOf(out.packs[0], t)); assertEquals(14, out.ageOf(out.packs[0], t + 4 * D)); assertEquals(St.READY, out.status())
        // 로스팅 날짜가 없어도, 통째로 얼려 둔 원두를 나눠도
        val nod = Bean("n", "날짜 없음", left = 36.0, total = 36.0).addPack(18.0, 18.0, "r"); assertEquals(null, nod.ageOf(nod.packs[0])); assertEquals(null, nod.movePacks(listOf(1), "f").let { it.ageOf(it.packs[0]) })
        val ice = Bean("i", "얼린 원두", roast = t - 40 * D, left = 36.0, total = 36.0, frozenAt = t - 20 * D).addPack(18.0, 18.0, "r", t); assertEquals(20, ice.ageOf(ice.packs[0], t)); assertEquals(21, ice.ageOf(ice.packs[0], t + D))
        // 라벨 QR은 옮겨도 그대로
        assertEquals(packQr(b, b.packs[0]), packQr(b.movePacks(listOf(1), "r"), b.packs[0]))
        // 고점: 같은 원두를 다시 살 때
        val top = listOf(b.copy(top = 19), Bean("z", "예가체프 첼베사", "다른 곳", top = 30, created = 9)); assertEquals(19, com.keendult.pour.test.data.lastTop(top, "예가체프  첼베사", "프릳츠")); assertEquals(null, com.keendult.pour.test.data.lastTop(top, "", "")); assertEquals(null, com.keendult.pour.test.data.lastTop(top, "케냐", "프릳츠")); assertEquals(19, beanFrom(top[0].toJson()).top)
    }

    /** 화면에서: 원두 하나를 상온으로 나누고 몇 개만 얼렸다가 하나 꺼내기 */
    @Test fun roomMoves() {
        go(part = 1); vm().sheet = Sheet.Setup("b1", "r", 18.0, 6); pass(1.0); snap("room_setup"); vm().portionNoScale(vm().sheet as Sheet.Setup); vm().sheet = null; pass(1.0)
        fun b() = vm().shelf.bean("b1")!!
        assertEquals(6, b().live("r").size); rule.onNodeWithText("상온 6").assertExists(); snap("room_list")
        vm().goTo = PackKey("b1", "r"); pass(1.0); snap("room_one"); tap("냉동으로 옮기기"); assertEquals(3, (vm().sheet as Sheet.Move).count); snap("room_move")
        tap("3개 옮기기"); assertEquals(3, b().live("f").size); assertEquals(3, b().live("r").size); assertEquals(20, b().top); snap("room_after")
        tap("상온으로 꺼내기"); vm().sheet = (vm().sheet as Sheet.Move).copy(count = 1); pass(1.0); tap("1개 꺼내기"); assertEquals(4, b().live("r").size); assertEquals(20, b().ageOf(b().live("r").first()))
    }

    /** 예시 소분: 라벨까지 되고, 저장되지 않고, 첫 소분을 기록하면 사라짐 */
    @Test fun sample() {
        go(part = 1); vm().shelf.run { beans.value.forEach { removeBean(it.id) } }; pass(1.0); rule.onNodeWithText("예시 소분").assertExists(); snap("sample")
        rule.onNodeWithText("라벨 프린트").performScrollTo().performClick(); repeat(8) { Thread.sleep(150); pass(.2) }; snap("sample_label")
        val l = vm().sheet as Sheet.Label; assertEquals(SAMPLE, l.bean); assertEquals(1, vm().specs(l).size); assertEquals(1, vm().specs(l, Mm(40, 12)).size)
        vm().sheet = l.copy(size = Mm.LONG); repeat(8) { Thread.sleep(150); pass(.2) }; snap("sample_tall"); tap("넣을 것"); snap("sample_items"); rule.onNodeWithText("V60 네 번 붓기").assertExists(); assertEquals(SAMPLE, vm().spec(vm().sheet as Sheet.Label, vm().packs(l)[0])!!.record!!.id)
        assertTrue(ViewModelProvider(rule.activity)[ScaleViewModel::class.java].records.list.value.none { it.id == SAMPLE }); vm().sheet = null; pass(1.0)
        assertTrue(vm().shelf.beans.value.isEmpty())
        val x = sampleBean().packs[0]; assertTrue((findPack(packQr(sampleBean(), x), emptyList(), true) as QrHit.No).why.startsWith("예시 라벨"))
        vm().shelf.put(beans()[0]); pass(1.0); rule.onNodeWithText("예시 소분").assertExists()
        vm().portionNoScale(Sheet.Setup("b1", "f", 18.0, 1)); vm().sheet = null; pass(1.0); assertEquals(0, rule.onAllNodesWithText("예시 소분").fetchSemanticsNodes().size)
        vm().packUse("b1", 1, true); pass(1.0); assertEquals(0, rule.onAllNodesWithText("예시 소분").fetchSemanticsNodes().size)      // 다 써도 다시 안 나옴
        vm().shelf.removeBean("b1")
    }

    /** 첫 소분하기에만 안내가 먼저, 물음표와 설정에서 다시 */
    @Test fun guides() {
        // 화면이 아니라 앱의 저장소를 비움: 여러 테스트를 이어 돌리면 둘이 다른 것일 수 있음
        val mine = vm().getApplication<android.app.Application>().getSharedPreferences("ui", 0)
        mine.edit().clear().commit()
        go(part = 1); vm().shelf.run { beans.value.forEach { removeBean(it.id) }; put(beans()[0]) }; pass(1.0)
        fun hit(s: String) = rule.onAllNodesWithText(s).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick).also { pass(1.0) }
        fun scenes(name: String, at: List<List<Double>>) = at.forEachIndexed { i, l -> rule.onNode(androidx.compose.ui.test.hasContentDescription("${i + 1}번째 장면", substring = true)).performClick(); l.forEachIndexed { k, t -> pass(t); rule.onAllNodes(androidx.compose.ui.test.isRoot()).onLast().captureRoboImage("build/shots/g_$name${i + 1}${"abc"[k]}.png") } }
        tap("소분하기"); assertEquals(Guide.PORTION, vm().guide); rule.onNodeWithText("얼마씩 나눌지 정해요").assertExists()
        scenes("portion", listOf(listOf(1.5, 1.5), listOf(1.0, 1.8), listOf(1.5, 2.6), listOf(1.6, 2.4), listOf(1.2, 2.6), listOf(1.0, 2.0)))
        tap("소분 시작하기"); assertEquals(null, vm().guide); assertTrue(vm().picker != null); vm().picker = null; pass(1.0)
        tap("소분하기"); assertEquals(null, vm().guide); assertTrue(vm().picker != null); vm().picker = null; pass(1.0)
        rule.onNode(androidx.compose.ui.test.hasContentDescription("소분 안내 보기")).performClick(); pass(1.0); assertEquals(Guide.PORTION, vm().guide); tap("닫기"); assertEquals(null, vm().guide)
        vm().guides = true; pass(1.0); rule.onAllNodes(androidx.compose.ui.test.isRoot()).onLast().captureRoboImage("build/shots/g_list.png")
        tap("저울 두 대로 측정"); assertEquals(Guide.DUAL, vm().guide)
        scenes("dual", listOf(listOf(1.4, 1.6), listOf(1.4, 2.4), listOf(1.6, 1.8), listOf(1.8, 1.2), listOf(2.0, 2.4), listOf(1.6, 1.8)))
        tap("닫기"); vm().shelf.removeBean("b1")
    }

    /** 원두 등록 → 체험 저울로 3봉 소분 → 라벨 → 추출 저장에 얼린 봉지 고르기 → 기록 지우면 봉지가 돌아옴 */
    @Test fun wholeWay() {
        rule.mainClock.autoAdvance = false; wait("load") { vm().shelf.ready.value }
        rule.onNodeWithText("원두/도감").performClick(); vm().showPart(0); vm().shelf.run { beans.value.forEach { removeBean(it.id) }; waters.value.forEach { removeWater(it.id) } }; pass(1.0); tap("원두 등록")
        val d = (vm().sheet as Sheet.BeanForm).draft; d.fill("[프릳츠] 케냐 AA 워시드 약배전 200g"); d.roast = today0() - 20 * D; pass(.5)
        rule.onNodeWithText("등록").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); pass(1.0)
        val id = vm().shelf.beans.value.single().id
        val sc = ViewModelProvider(rule.activity)[ScaleViewModel::class.java]; sc.scale.startDemo(); pass(.3)
        vm().choosePortion(id); vm().sheet = (vm().sheet as Sheet.Setup).copy(count = 3); pass(1.0)
        rule.onNodeWithText("저울로 담기").performScrollTo().performClick(); pass(4.0); snap("portion_fill"); pass(9.0)
        rule.activityRule.scenario.recreate(); pass(4.0)                                   // 담는 중에 접고 펴기
        snap("portion_mid")
        wait("end") { vm().portion?.phase == Portioner.Phase.END }; snap("portion_end")
        assertTrue(sc.ui.idle)                                                            // 소분이 추출로 새지 않음
        tap("닫기"); assertEquals(3, vm().shelf.bean(id)!!.live("r").size); assertTrue(vm().sheet is Sheet.Label)
        assertEquals(200 - vm().shelf.bean(id)!!.packs.sumOf { it.g }, vm().shelf.bean(id)!!.left, .01)
        vm().sheet = null; pass(1.0); rule.onNodeWithText("저울").performClick(); pass(1.0)
        sc.scale.disconnect(); pass(.5); sc.toggleAuto(true); sc.scale.startDemo(); wait("brew") { pass(2.0); sc.ui.finished != null }
        tap("원두 고르기"); snap("pick"); val x = vm().shelf.bean(id)!!.live("r").first()
        rule.onNodeWithText("1번부터", substring = true).performClick(); pass(1.0); snap("result_pack")
        tap("기록 저장"); pass(2.0)
        val r = sc.records.list.value.first(); assertEquals(listOf(Use(id, x.g, 1)), r.uses); assertEquals(2, vm().shelf.bean(id)!!.live("r").size)
        rule.onNodeWithText("기록 ", substring = true).performClick(); pass(1.0); rule.onNodeWithText("250", substring = true).performClick(); pass(2.0); snap("record")
        sc.delete(r.id); wait("back") { vm().shelf.bean(id)!!.live("r").size == 3 }
    }

    @Test fun portionSizes() {
        val p = PortionUi("b", LONG, "f", 18.0, 12, true, true, Portioner.Phase.FILL, 15.2, 135.2, List(4) { Portioner.Bag(it + 1, 18.1) }, 100.0)
        rule.mainClock.autoAdvance = false
        for ((n, q) in listOf("small" to "w345dp-h640dp", "land" to "w892dp-h412dp-land", "fold" to "w701dp-h841dp", "tablet" to "w1280dp-h800dp-land")) {
            RuntimeEnvironment.setQualifiers("$q-xhdpi"); rule.activityRule.scenario.recreate()
            rule.activity.setContentNow { PourTheme(n != "fold") { Box(Modifier.fillMaxSize().background(pour.bg)) { PortionScreen(p, ScaleState(Link.ON, "TIMEMORE_Dot", 80), PortionActions()) } } }
            snap("portion_$n")
        }
    }
    private fun MainActivity.setContentNow(f: @Composable () -> Unit) = runOnUiThread { (this as androidx.activity.ComponentActivity).let { a -> a.setContentView(androidx.compose.ui.platform.ComposeView(a).apply { setContent(f) }) } }
}
