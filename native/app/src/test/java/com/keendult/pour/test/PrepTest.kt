package com.keendult.pour.test

import androidx.test.core.app.ApplicationProvider
import com.keendult.pour.test.data.Book
import com.keendult.pour.test.data.TdsModel
import com.keendult.pour.test.data.grindRec
import com.keendult.pour.test.data.nextText
import com.keendult.pour.test.data.recordFrom
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.Prep
import com.keendult.pour.test.scale.Prep.Key
import com.keendult.pour.test.ui.planOf
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 준비 단계(가짜 무게)와, 웹 코드가 낸 답(web-brew.json)과의 비교 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class PrepTest {
    private val lib = Book.library(ApplicationProvider.getApplicationContext())
    private val lance = lib.first { it.name.startsWith("랜스 더블블룸") }

    /** 저울 위 전체 무게 [load]. 저울은 영점을 [lag]초 뒤에 잡음. lag가 null이면 영점을 못 받는 저울 */
    private inner class Rig(r: com.keendult.pour.test.data.Recipe = lance, rinse: Boolean = true, val lag: Double? = .3) {
        var load = 0.0; var base = 0.0; var t = 0.0; private var due: Double? = null
        private fun send(): Boolean { if (lag != null) due = t + lag; return lag != null }
        val p = Prep(r, rinse, 0.0, ::send)
        var b: Brew? = null
        fun wait(sec: Double) { val a = t; while (t - a < sec) { t += .05; due?.let { if (t >= it) { base = load; due = null } }; one() } }
        private fun one() { val raw = load - base; b?.tick(t, raw, true) ?: p.tick(t, raw, true) }
        fun ramp(to: Double, sec: Double) { val s = load; val a = t; while (t - a < sec) { load = s + (to - s) * ((t - a) / sec); wait(.05) }; load = to }
        fun beans(g: Double) { load = 80.0; wait(2.0); ramp(80 + g, 3.0); wait(2.0); load = 0.0; wait(2.0) }
        fun go() { b = Brew(p.recipe.copy(dose = p.dose), p.zeroFor(load - base), p.grounds, p.serverW, p.tared).also { it.tick(t, load - base, true); it.ready(load - base, send()) } }
    }

    private fun whole(lag: Double?) {
        val x = Rig(lag = lag); assertEquals(Key.BEANS, x.p.key)
        x.beans(15.2); assertEquals("$lag", Key.SERVER, x.p.key); assertEquals(15.2, x.p.bean!!, .05)
        x.load = 160.0; x.wait(2.0); assertEquals(Key.DRIPPER, x.p.key); assertEquals(160.0, x.p.serverW!!, .05)
        x.load = 280.0; x.wait(2.0); assertEquals(Key.RINSE, x.p.key); assertEquals(120.0, x.p.dripperW!!, .05)
        x.ramp(340.0, 3.0); x.wait(8.0); assertEquals("물이 다 떨어져도 안 넘어감", Key.RINSE, x.p.key)
        x.load = 0.0; x.wait(3.0); assertEquals(Key.RINSE, x.p.key); x.load = 285.0; x.wait(5.0); assertEquals(Key.DOSE, x.p.key)
        assertEquals(0.0, x.p.weight, .05)
        x.ramp(300.0, 2.0); x.wait(2.0); assertEquals(Key.WDT, x.p.key); assertEquals(15.0, x.p.grounds!!, .05)
        x.load = 170.0; x.wait(1.5); assertEquals(Key.WDT, x.p.key); x.load = 300.0; x.wait(1.5); assertTrue(x.p.done); assertEquals(15.0, x.p.dose, .05)
        x.go(); x.wait(3.0); val b = x.b!!; assertEquals(Phase.READY, b.phase); assertEquals(0.0, b.weight, .05)
        // 붓기 → 드리퍼를 들면 서버에 남은 무게로 커피 양
        for (q in b.recipe.pours) { while (b.time() < (q.at ?: 0.0) + .5 && b.phase != Phase.READY) x.wait(.1); x.ramp(300 + q.target, (q.target - (b.weight)) / 5); x.wait(1.0) }
        x.wait(1.5); assertEquals(Phase.DRAW, b.phase); x.wait(25.0); val coffee = b.recipe.total - 31
        x.load = 160 + coffee; x.wait(3.0); val f = b.finished!!
        assertEquals("$lag", coffee, f.cup!!, if (lag == 1.5) 1.1 else .3)   // 늦은 저울이 붓는 도중 0을 잡으면 신호 한 번 사이(초당 20g × 0.05초)는 알 수 없음
       ; assertTrue(f.cupReal); assertEquals("auto", f.kind)
        val r = f.toRecord(1, 15.2, book = true); assertEquals(15.0, r.realDose, .05); assertEquals(15.2, r.dose!!, .05); assertTrue(!r.bevGuess)
        // 다시 올리면 이어 감
        x.load = 300 + b.recipe.total; x.wait(1.0); assertEquals(Phase.DRAW, b.phase)
    }
    @Test fun wholePrep() = whole(.3)
    @Test fun slowScale() = whole(1.5)
    @Test fun scaleWithoutTare() = whole(null)

    @Test fun skipsAndBack() {
        val x = Rig(rinse = false); assertEquals(5, x.p.steps.size); assertNull(x.p.steps.find { it == Key.RINSE })
        x.p.back(); assertEquals(0, x.p.step)
        x.load = 80.0; x.wait(2.0); x.ramp(95.0, 2.0); x.wait(1.5); x.p.next(); assertEquals(Key.SERVER, x.p.key)      // 컵이 아직 있는데 확정
        x.load = 0.0; x.wait(1.5); assertEquals(Key.SERVER, x.p.key); x.load = 160.0; x.wait(1.5); assertEquals(160.0, x.p.serverW!!, .05)
        x.p.back(); assertEquals(Key.SERVER, x.p.key); assertNull(x.p.serverW); x.p.next(); assertEquals(Key.DRIPPER, x.p.key)
        x.load = 280.0; x.wait(1.5); assertEquals(Key.DOSE, x.p.key); x.ramp(295.0, 2.0); x.wait(2.0); assertEquals(Key.WDT, x.p.key)
        x.p.back(); assertNull(x.p.grounds); x.ramp(296.0, .5); x.wait(2.0); assertEquals(16.0, x.p.grounds!!, .05)                                  // 더 넣고 다시 잼
        x.p.next(); assertTrue(x.p.done); x.go(); x.wait(1.0)
        x.p.resume(x.b!!.offset, x.b!!.tared); x.b = null; assertEquals(Key.WDT, x.p.key); x.wait(1.0); x.p.next(); assertTrue(x.p.done)
    }

    /** 목표를 바꿔도 실제로 담은 양은 저울이 잰 값 */
    @Test fun goalIsNotTheMeasure() { val x = Rig(); x.p.goal = 18.0; assertEquals(18.0, x.p.dose, 0.0); x.beans(17.6); assertEquals(17.6, x.p.dose, .05); assertEquals(225.0, x.p.recipe.total, 0.0); assertEquals(Key.SERVER, x.p.key) }
    @Test fun pauseStopsClock() {
        val x = Rig(); x.p.skipAll(); x.go(); x.wait(1.0); x.ramp(40.0, 6.0); val b = x.b!!; b.pause(true); val t = b.time(); x.wait(5.0); assertEquals(t, b.time(), .01); assertTrue(b.paused)
        b.pause(false); x.wait(5.0); assertEquals(t + 5, b.time(), .2); assertEquals(Phase.WAIT, b.phase)
    }

    /** 모든 레시피를 체험 저울로 준비부터 끝까지 */
    @Test fun everyRecipeFromPrep() {
        for (r in lib) for (rinse in listOf(true, false)) {
            var base = 0.0; var raw = 0.0; var total = 0.0; var t = 0.0
            fun send(): Boolean { base = total; raw = 0.0; return true }
            val p = Prep(r, rinse, 0.0, ::send); var from = 0.0; var at = -1
            while (!p.done && t < 200) { if (p.step != at) { at = p.step; from = t }; t += .05; total = Prep.demo(p.key!!, r.dose, rinse, t - from); raw = total - base; p.tick(t, raw, true) }
            assertTrue("${r.name} ${p.key}", p.done); assertEquals(r.name, r.dose, p.dose, .06)
            val b = Brew(r, p.zeroFor(raw), p.grounds, p.serverW, p.tared); b.tick(t, raw, true); b.ready(raw, send()); from = t
            while (b.finished == null && t - from < 900) { t += .05; total = Prep.demoBrew(r, rinse, t - from); raw = total - base; b.tick(t, raw, true, Math.floor(t * 10) / 10); b.guide(true) }
            val f = b.finished ?: error("${r.name} ${b.phase}")
            assertTrue("${r.name} ${f.steps}", f.steps.all { it.hit == true }); assertTrue(r.name, f.cupReal); assertEquals(r.name, r.total - r.beansIn - r.dose * 2.1, f.cup!!, .3)
        }
    }

    @Test fun targetLinesDontInventSpeed() {
        val l = planOf(lance); assertEquals(lance.pours.size, l.size)
        lance.pours.forEachIndexed { i, q -> if (q.rate == null) assertTrue(l[i].all { it.w == q.target }) else assertEquals(3, l[i].size) }
        assertEquals(5, lib.count { r -> r.pours.any { it.rate != null } })
    }

    @Test fun halfClicks() { val c = com.keendult.pour.test.data.Calib(emptyList(), "g"); assertEquals(23.5, c.next(24.5, -1), 0.0); assertEquals(25.0, c.next(24.0, 1), 0.0) }

    @Test fun adviceMatchesWeb() {
        val web = JSONObject(javaClass.getResource("/web-brew.json")!!.readText())
        val hs = web.getJSONArray("history").let { a -> List(a.length()) { recordFrom(a.getJSONObject(it)) } }
        fun flat(s: String) = s.replace("★", "· 평가 ").replace(Regex("\\s+"), " ").substringBefore(" 입자 분석에서").substringBefore(" 이 그라인더 숫자로").trim()
        val adv = web.getJSONArray("adv"); assertEquals(36, adv.length())
        for (i in 0 until adv.length()) {
            val o = adv.getJSONObject(i); val r = grindRec(lib.first { it.name == o.getString("recipe") }, o.getString("grinder"), o.getString("bean"), hs)
            assertEquals("$i", if (o.isNull("set")) null else o.getString("set"), r.set); assertEquals("$i", if (o.isNull("um")) null else o.getInt("um"), r.um)
            assertEquals("$i", flat(o.getString("why")), flat(r.why)); assertEquals(o.getBoolean("note"), r.note)
        }
        val m = TdsModel(hs, { n -> lib.find { it.name == n } }) { mapOf("a" to "약", "b" to "중강")[it] }
        hs.forEachIndexed { i, h ->
            val o = web.getJSONArray("est").getJSONObject(i); val e = m.est(m.of(h), h.id)!!
            assertEquals(o.getString("next"), h.nextText(hs)); assertEquals("$i", o.getDouble("tds"), e.tds, 1e-9); assertEquals(o.getDouble("ey"), e.ey, 1e-9)
            assertEquals(o.getInt("times"), e.times); assertEquals(o.getString("factors"), e.factors); if (o.isNull("measured")) assertNull(e.measured) else assertEquals(o.getDouble("measured"), e.measured!!, 1e-9)
        }
    }
}
