package com.keendult.pour.test

import com.keendult.pour.test.data.*
import com.keendult.pour.test.scale.CupScale
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 커핑 계산이 웹과 같은지, 잔마다 재기 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class CuppingTest {
    private val web = JSONObject(javaClass.getResource("/web-cupping.json")!!.readText())

    @Test fun sameAsWeb() {
        val a = web.getJSONArray("gaps")
        for (i in 0 until a.length()) { val r = a.getJSONArray(i); val n = r.getInt(0); val c = r.getInt(1); val s = r.getInt(3); assertEquals("$r", r.getInt(2), autoGap(n, c)); assertEquals("$r", r.getInt(4), cupDelay(List(n) { minOf(120, it * s) }, c).first) }
        val t = web.getJSONArray("tot")
        for (i in 0 until t.length()) {
            val o = t.getJSONObject(i); val c = cuppingFrom(JSONObject().put("id", "c").put("cups", o.getInt("cups")).put("samples", org.json.JSONArray().put(o.getJSONObject("x"))))!!
            assertEquals(o.getDouble("t"), c.samples[0].total(c.cups), .0001); assertEquals(o.getInt("n"), 7 - c.samples[0].left)
        }
        val d = web.getJSONArray("dose"); for (i in 0 until d.length()) assertEquals(d.getJSONArray(i).getDouble(1), Cupping("c", 0, water = d.getJSONArray(i).getInt(0)).dose, .005)
    }

    @Test fun roundTrip() {
        val c = Cupping("c5", 5, 2, 160, listOf(0, 40), Cupping.RUN, listOf(Sample("가", "b1", "코만단테", "24", mapOf("fa" to 8.25), "높음", "", mapOf("uni" to listOf(true, false), "clean" to listOf(true, true), "sweet" to listOf(true, true)), 2, "good", listOf("자두"), "메모"), Sample().toggle("uni", 0, 2).toggle("clean", 0, 2).toggle("clean", 0, 2).toggle("sweet", 1, 2).toggle("sweet", 1, 2)), 100, 90, false, "water", 1)
            .put("g", 0, 0, 8.3).put("wa", 1, 1, 160.2).put("pt", 0, 0, .1)
        val back = cuppingFrom(JSONObject(c.copy(pt = c.pt).toJson().toString()))!!
        assertEquals(c.toJson().toString(), back.toJson().toString()); assertEquals(c.g, back.g); assertEquals(false, back.samples[1].check("uni", 0)); assertEquals(1, back.k)
        assertNull(cuppingFrom(JSONObject("""{"id":"c1","at":1,"cups":[]}""")))
    }

    @Test fun samplesAndGaps() {
        var c = Cupping("c", 0, samples = List(3) { Sample("가") }).spread(autoGap(3, 1)); val g = c.off[1]
        c = c.add(Sample("나")); assertEquals(List(4) { it * g }, c.off); c = c.spread(60).add(Sample()); assertEquals(listOf(0, 60, 120, 120, 120), c.off)
        c = c.drop(0); assertEquals(0, c.off.min()); assertEquals(4, c.samples.size); assertEquals(5, c.cups(9).cups); assertEquals(1, c.copy(samples = listOf(Sample()), off = listOf(0)).drop(0).samples.size)
        val s = Sample().step("fa", true); assertEquals(7.5, s.scores["fa"]!!, 0.0); assertEquals(7.25, Sample().step("fa", false).scores["fa"]!!, 0.0); assertEquals(10.0, (1..30).fold(s) { x, _ -> x.step("fa", true) }.scores["fa"]!!, 0.0)
        val r = Cupping("c", 0, pro = false, off = listOf(0, 0, 0, 0), samples = listOf("", "ok", "good", "bad").map { Sample(like = it) }); assertEquals(listOf(2, 1, 3, 0), r.rank())
        val same = Cupping("c", 0, samples = listOf(Sample("가", grinder = "C40"), Sample("가", grinder = "98L"))); assertEquals("98L", same.short(1))
    }

    /** 잔 올리기 → 담기 → 내리기 세 번 */
    @Test fun weighsCups() {
        val got = mutableListOf<Double>(); var touch = 0; val m = CupScale({ touch++ }) { got += it }; var t = 0.0
        repeat(3) { n -> var x = 0.0; while (x < 9.5) { m.tick(t, CupScale.demo(x, 8.25 + n * .1) + .02 * kotlin.math.sin(t * 9), 8.25, true); x += .1; t += .1 } }
        assertEquals(3, got.size); got.forEachIndexed { n, v -> assertEquals(8.25 + n * .1, v, .1) }; assertTrue(touch > 0)
        // 이미 올려 둔 잔에 천천히 담기, 지금 무게로 남기기
        got.clear(); m.reset(); repeat(20) { m.tick(t, 300.0, 150.0, false); t += .1 }; var w = 300.0; repeat(150) { w += 1; m.tick(t, w, 150.0, false); t += .1 }
        assertTrue(m.filling); assertEquals(150.0, m.value, 1.0); assertEquals(150.0, m.take()!!, 4.0)
        m.again(); assertFalse(m.filling); assertNull(m.take())
    }
    /** 점수를 안 적은 샘플은 30점이 아니라 '없음': 순위가 없고 맨 뒤 */
    @Test fun unscored() {
        val none = Cupping("c", 0, off = listOf(0, 0), samples = listOf(Sample(), Sample())); assertEquals(listOf(null, null), listOf(none.place(0), none.place(1)))
        val c = Cupping("c", 0, off = listOf(0, 0, 0, 0), samples = listOf(Sample(), Sample().step("fa", true), Sample().step("fa", true).step("flavor", true), Sample().step("acid", true)))
        assertEquals(listOf(2, 1, 3, 0), c.rank()); assertEquals(listOf(null, 2, 1, 2), (0..3).map(c::place))
        val l = Cupping("c", 0, pro = false, off = listOf(0, 0, 0), samples = listOf("", "good", "good").map { Sample(like = it) }); assertEquals(listOf(null, 1, 1), (0..2).map(l::place))
    }
}
