package com.keendult.pour.test

import com.keendult.pour.test.data.Book
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.absorbOf
import com.keendult.pour.test.data.toJson
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.scale.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.max

/** 저울 둘: 웹과 같은 답인지, 가짜 무게로 끝까지 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DualTest {
    private fun text(n: String) = javaClass.getResource(n)!!.readText()
    private fun list(a: JSONArray) = (0 until a.length()).map { a.getJSONArray(it).let { q -> Sample(q.getDouble(0), q.getDouble(1)) } }
    private val web = JSONObject(text("/web-dual.json"))
    private val lib = Book.library(androidx.test.core.app.ApplicationProvider.getApplicationContext())
    private val lance = lib.first { it.name.startsWith("랜스 더블") }

    @Test fun cupEndLikeWeb() { val a = web.getJSONArray("ends"); for (i in 0 until a.length()) { val o = a.getJSONObject(i); val w = o.getJSONObject("end"); val e = cupEnd(list(o.getJSONArray("h")), o.getDouble("now"))!!
        assertEquals("$i", w.getString("kind"), e.kind); assertEquals("$i", w.getDouble("g"), e.g, 1e-6); if (w.has("t")) assertEquals("$i", w.getDouble("t"), e.t!!, 1e-6) } }

    @Test fun followLikeWeb() { val a = web.getJSONArray("follows"); for (i in 0 until a.length()) { val o = a.getJSONObject(i)
        val g = Ghost("x", "", null, o.getDouble("t"), o.getDouble("w"), monotone(smooth(list(o.getJSONArray("old")))))
        assertEquals("$i", o.getInt("score"), followScore(list(o.getJSONArray("mine")), o.getDouble("time"), g)) } }

    /** 아래 저울(부은 물)과 컵 저울(내려온 커피)을 같이 흉내 */
    private class Rig(val r: Recipe, band: Pair<Double, Double>? = null) {
        val b = Brew(r, absorb = 2.0, coffee = band); var t = 0.0; var zero = 0.0; var cup = 0.0; var peak = 0.0; val flow = Flow(); var resumed = false; var run = 0.0; var last = 0.0
        fun step(low: Double, mug: Double) { t += .05; flow.tick(t, .05, t, mug); if (b.tick(t, low - zero, true, Math.floor(t * 10) / 10, CupNow(mug, flow.value))) resumed = true }
        fun go(sec: Double, low: () -> Double, mug: () -> Double) { val a = t; while (t - a < sec) step(low(), mug()) }
        fun start() { go(7.0, { Brew.demoDose(r, t) }, { 0.0 }); zero = r.dose; b.tare(r.dose, true) }
        /** 레시피대로 붓기. 가루가 dose x 2 머금고 나머지가 천천히 내려옴 */
        fun pourUntil(max: Double = 900.0, stop: (Double) -> Boolean) { val a = t; val drip = r.dose * 2
            while (t - a < max) { run += .05; val w = minOf(Brew.demo(b.recipe, run, 0.0), b.recipe.pours.last().target); peak = max(peak, w); cup += max(0.0, peak - drip - cup) * .0045; step(w + zero, cup); if (stop(t - a)) return } }
    }

    @Test fun dripperOutFirst() { val g = Rig(lance, 180.0 to 180.0); g.start(); g.pourUntil { g.b.phase == Phase.DRAW }
        val poured = g.b.weight; g.pourUntil(60.0) { false }; val coffee = g.cup
        assertNotNull(g.b.hitT); assertEquals(1, g.b.alarm); assertTrue(g.b.guide(true).hint, g.b.guide(true).hint.contains("드리퍼를 들면"))
        g.go(3.0, { coffee + 0.0 }, { coffee })
        val f = g.b.finished!!; assertEquals("dripper", f.kind); assertEquals(coffee, f.cup!!, .3); assertTrue(f.cupReal); assertEquals(poured, f.water, 3.0)
        val r = f.toRecord(1, null); assertTrue(r.dual); assertTrue(r.bevCup); assertFalse(r.bevGuess); assertEquals(180.0, r.cupTg!!, 0.0); assertEquals(coffee, r.cs.last().w, .3); assertTrue(r.cs.size <= 451); assertTrue(r.ending, r.ending.contains("180g")) }

    @Test fun cupOutAndBack() { val g = Rig(lance); g.start(); g.pourUntil { g.b.phase == Phase.DRAW }; g.pourUntil(60.0) { false }
        val c = g.cup; val low = g.b.weight + g.zero
        g.go(3.0, { low - c - 250 }, { -250.0 })
        val f = g.b.finished!!; assertEquals("cup", f.kind); assertEquals(c, f.cup!!, .6); assertNull(f.dual!!.ret)
        g.go(1.5, { low }, { c }); assertTrue(g.resumed); assertNull(g.b.finished); assertEquals(Phase.DRAW, g.b.phase); assertTrue(g.b.cs.all { it.w > -1 }) }

    @Test fun absorbFromFinished() { val g = Rig(lance); g.start(); g.pourUntil { g.b.phase == Phase.DRAW }; g.pourUntil(200.0) { false }; val c = g.cup; g.go(3.0, { c }, { c })
        val f = g.b.finished!!; assertEquals(2.0, f.dual!!.ret!!, .25); assertEquals(f.dual!!.ret!!, absorbOf(listOf(f.toRecord(1, null))), .001); assertEquals(2.0, absorbOf(emptyList()), 0.0) }

    @Test fun bypassOnCupScale() { val r = lib.first { it.bypass != null && it.water == null && it.ice == 0.0 }; val g = Rig(r); g.start(); g.pourUntil { g.b.phase == Phase.DRAW }; g.pourUntil(90.0) { false }; val c = g.cup
        g.go(3.0, { c }, { c }); assertEquals(Phase.BYPASS, g.b.phase); g.go(5.0, { c }, { c })
        val add = r.bypass!!.min; val a = g.t; g.go(20.0, { c + minOf(add, (g.t - a) * 8) }, { c + minOf(add, (g.t - a) * 8) }); g.go(6.0, { c + add }, { c + add })
        val f = g.b.finished!!; assertEquals(add, f.bypass, 1.5); assertEquals(c, f.cup!!, .3) }

    @Test fun freeMeasureCupOut() { val m = Meter(); var t = 0.0
        fun go(s: Double, w: (Double) -> Double, c: (Double) -> Double) { val a = t; while (t - a < s) { t += .033; m.tick(t, w(t - a), true, t, CupNow(c(t - a), 0.0)) } }
        go(1.0, { 0.0 }, { 0.0 }); m.start(t); go(42.0, { minOf(200.0, it * 5) }, { max(0.0, minOf(200.0, it * 5) - 30) * .8 }); val c = (200 - 30) * .8
        go(1.6, { 60.0 }, { -200.0 }); val f = m.finished!!; assertEquals("cup", f.kind); assertEquals(200.0, f.water, 1.0); assertEquals(c, f.cup!!, 1.0)
        val r = f.toRecord(1, 15.0); assertTrue(r.fromScale); assertTrue(r.dual); assertNull(r.score); assertEquals(r.cs.size, com.keendult.pour.test.data.recordFrom(r.toJson()).cs.size)
        go(1.0, { 200.0 }, { c }); assertTrue(m.running) }

    @Test fun roles() { val w = RoleWatch(); var t = 0.0; fun go(s: Double, l: Double, c: Double): Boolean { val a = t; var hit = false; while (t - a < s) { t += .1; hit = hit or w.tick(t, l, c, false) }; return hit }
        assertFalse(go(1.0, 0.0, 0.0)); assertFalse(go(4.0, 300.0, 300.0)); assertFalse(go(4.0, 315.0, 300.0)); assertTrue(go(4.0, 315.0, 330.0))
        assertEquals(Touch.RIGHT, touchOf(8.0, .1)); assertEquals(Touch.SWAPPED, touchOf(.2, 9.0)); assertEquals(Touch.BOTH, touchOf(9.0, 9.0)); assertEquals(Touch.NONE, touchOf(1.0, 0.0)) }

    @Test fun coffeeGoal() { val cut = lib.first { it.cut }; assertNotNull(cut.cupTarget); val b = Book(lib, coffee = mapOf(lance.key to 190.0)); assertEquals(190.0 to 190.0, b.band(lance)); assertEquals(cut.cupTarget, b.band(cut)); assertNull(Book(lib).band(lance)) }
}
