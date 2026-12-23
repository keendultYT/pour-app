package com.keendult.pour.test

import android.graphics.BitmapFactory
import com.keendult.pour.test.grind.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/** 웹 입자 분석과 같은 사진을 넣고 같은 답이 나오는지. 사진은 그려서 만든 것 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class GrindTest {
    private fun res(n: String) = javaClass.getResourceAsStream("/grind/$n")!!.readBytes()
    private fun pic(b: ByteArray) = BitmapPic(BitmapFactory.decodeByteArray(b, 0, b.size))
    private fun near(name: String, a: Double, b: Double, pct: Double) = assertTrue("$name 앱 $a 웹 $b", abs(a / b - 1) * 100 <= pct)
    private fun stats(r: Reading) = GrindCore.stats(r.found.grains.filter { it.flags == 0 }.map { it.dUm }.toDoubleArray())

    private fun same(r: Reading, w: JSONObject, pct: Double) {
        val s = stats(r); val t = w.getJSONObject("stats")
        println("앱 n=${s.n} d10=${s.d10} d50=${s.d50} d90=${s.d90} 면적=${s.d50a} 붙음=${r.stuck} 흐림=${r.blur} 반듯=${r.square} 줄=${r.line} ${r.scale} ${r.tips}"); println("웹 $t")
        near("1픽셀", r.mmPerPx, w.getDouble("mm"), .3); near("개수", s.n.toDouble(), t.getDouble("n"), 2.0)
        near("D10", s.d10, t.getDouble("d10"), pct * 1.5); near("D50", s.d50, t.getDouble("d50"), pct); near("D90", s.d90, t.getDouble("d90"), pct); near("면적 D50", s.d50a, t.getDouble("d50a"), pct)
    }

    @Test fun sheetSameAsWeb() {
        val w = JSONObject(String(res("sheet.json"))); val r = Reader.read(pic(res("sheet.jpg")), Method.SHEET, null)
        same(r, w, 1.0); assertEquals(.97, r.card!!, .005); near("인쇄 크기", r.scale, w.getDouble("scale"), .2); assertEquals(listOf("카드"), r.scaleBy); assertFalse(r.empty)
    }
    @Test fun coasterSameAsWeb() = same(Reader.read(pic(res("coaster.jpg")), Method.COASTER, null), JSONObject(String(res("coaster.json"))), 1.0)

    @Test fun wrongPhotoSaysWhy() {
        try { Reader.read(pic(res("coaster.jpg")), Method.SHEET, null); fail() } catch (e: GrindFail) { assertTrue(e.how.contains("표식")) }
    }

    /** 진짜 사진은 저장소에 두지 않음. 폴더를 알려 준 컴퓨터에서만 */
    @Test fun realPhotos() {
        val dir = System.getenv("POUR_GRIND_PHOTOS")?.let(::File); assumeTrue(dir?.isDirectory == true)
        for (n in listOf("top", "tilt")) {
            val w = JSONObject(File(dir, "$n.json").readText()); val o = w.getJSONObject("circ")
            // 웹이 편 그림을 그대로 넣으면 입자 하나하나가 같아야 함
            val b = File(dir, "${n}_B.png").readBytes(); val m = BitmapFactory.decodeByteArray(b, 0, b.size); val px = IntArray(m.width * m.height).also { m.getPixels(it, 0, m.width, 0, 0, m.width, m.height) }
            val p = Plane(m.width, m.height, ByteArray(px.size) { px[it].toByte() }); val c = Circle(o.getDouble("cx"), o.getDouble("cy"), o.getDouble("r")); val f = GrindCore.analyze(p, c, Backdrop.of(p, c), w.getDouble("mm")); val q = w.getJSONArray("p")
            var off = 0; for (i in 0 until q.length()) { val a = q.getJSONArray(i); if (f.grains.none { hypot(it.cx - a.getDouble(0), it.cy - a.getDouble(1)) < .01 && it.n == a.getInt(2) && abs(it.dUm - a.getDouble(3)) < .1 && it.flags == a.getInt(4) }) off++ }
            println("$n 입자 앱 ${f.grains.size} 웹 ${q.length()} 다른 것 $off 어두운 칸 ${f.darkPx}/${w.getInt("dark")}")
            assertEquals(w.getInt("dark"), f.darkPx); assertEquals(q.length(), f.grains.size); assertEquals(0, off)
            same(Reader.read(pic(File(dir, "$n.jpg").readBytes()), Method.SHEET, null), w, if (n == "tilt") 3.0 else 1.0) // 비스듬한 사진은 표식을 짚는 작은 차이가 커짐
        }
    }
}
