package com.keendult.pour.test

import com.keendult.pour.test.roasting.*
import com.keendult.pour.test.roasting.RoastPilot.Phase
import com.keendult.pour.test.roasting.RoastPilot.Why
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.exp

/** 실제 로스터를 조절하는 규칙. 계산과 다르게 데워지는 가짜 로스터에 끊김, 다이얼, 약한 팬 같은 일을 일으켜 봄 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class PilotTest {
    private val spec = HeatSpec(60.0, .12, 8.0, .014, 20.0, 2.5, .2, 60.0, 30.0, 12.0, .4)   // 지어낸 어림수
    /** 6:10에 크랙, 처음에 빠르고 점점 느려지는 곡선 */
    private val curve = DoubleArray(371) { t -> 178.0 - 154.0 * (.55 * (exp(-t / 45.0) - exp(-370 / 45.0)) + .45 * (exp(-t / 170.0) - exp(-370 / 170.0))) / (.55 * (1 - exp(-370 / 45.0)) + .45 * (1 - exp(-370 / 170.0))) }
    private fun plan(rise: Double = 3.5, light: Boolean = true, g: Double = 100.0) = RoastPlan("p1", "구지", g, curve, IntArray(420) { 65 }, IntArray(420) { (80 - it / 10).coerceAtLeast(45) }, 178.0, 5.5, rise, light, spec)

    private inner class Rig(plan: RoastPlan = plan(), s: HeatSpec = spec, room: Double = 24.0, water: Double = .11) {
        var heat = 0; var fan = 0; var t = 0.0; var silent = false; var stuckFan: Int? = null; var stuckHeat: Int? = null; var bt: Double? = null
        var room = HeatState(s, room, plan.g, room + 4, room, room, water); val sent = ArrayList<String>()
        val p = RoastPilot(plan, { heat = it; sent += "h$it" }, { fan = it; sent += "f$it" })
        val rh get() = stuckHeat ?: heat; val rf get() = stuckFan ?: fan
        init { p.begin(0.0, Reading(room + 4, room, 0, 0)) }
        fun sec(n: Int = 1, until: () -> Boolean = { false }) { repeat(n) { if (until()) return; t += .5; p.beat(t); t += .5; repeat(4) { room.step(rh.toDouble(), rf.toDouble()) }; if (!silent) p.read(t, Reading(room.air, Math.round((bt ?: room.probe) * 100) / 100.0, rh, rf)); p.beat(t) } }
        fun to(ph: Phase, max: Int = 900) { sec(max) { p.phase == ph }; assertEquals(ph, p.phase) }
    }

    @Test fun fanFirstThenHeat() {
        val r = Rig(); assertEquals(0, r.heat); assertTrue(r.fan >= 30); assertEquals(Phase.FAN, r.p.phase)
        r.sec(1); assertEquals(Phase.ROAST, r.p.phase); assertTrue(r.heat > 0); assertTrue(r.sent.indexOfFirst { it.startsWith("f") } < r.sent.indexOfFirst { it.startsWith("h") && it != "h0" })
        val x = Rig().apply { stuckFan = 0 }; x.sec(14); assertEquals(Phase.STOP, x.p.phase); assertEquals(Why.FANLESS, x.p.why); assertEquals(0, x.heat); assertFalse(x.sent.any { it.startsWith("h") && it != "h0" })
    }

    @Test fun followsTheCurveOnRoastersItDidNotExpect() {
        val odd = listOf(spec, spec.copy(hA = spec.hA * .88), spec.copy(hA = spec.hA * 1.12), spec.copy(wpp = spec.wpp * .9, tau = spec.tau * 1.3), spec.copy(wpp = spec.wpp * 1.1), spec.copy(g = spec.g * 1.12), spec.copy(hA = spec.hA * .92, wpp = spec.wpp * 1.06, g = spec.g * .9, tau = spec.tau * 1.4))
        odd.forEachIndexed { i, s -> for (room in listOf(18.0, 24.0, 34.0)) {
            val r = Rig(s = s, room = room, water = if (i % 2 == 0) .11 else .10); r.to(Phase.DROP); val p = r.p; val name = "로스터 $i, $room℃"
            assertEquals(name, Why.TARGET, p.why); assertEquals(name, 0, r.heat); assertEquals(name, 100, r.fan)
            val rows = p.rows.filter { it.t in 90..p.crack!!.t }; val far = rows.maxOf { abs(it.bt - it.goal) }; val mean = rows.map { abs(it.bt - it.goal) }.average()
            println("$name 평균 ${"%.2f".format(mean)} 최대 ${"%.1f".format(far)} 크랙 ${p.crack!!.t} 뒤 ${"%.1f".format(p.rise)} 끝 ${p.drop!!.t}")
            assertTrue("$name 곡선과 $far", far < 9 && mean < 2.5); assertEquals(name, 370.0, p.crack!!.t.toDouble(), 25.0); assertEquals(name, 3.5, p.rise, 1.2)
            assertTrue(name, (p.drop!!.t - p.crack!!.t).toDouble() / p.drop!!.t >= .078)
            val late = p.rows.filter { it.t > 120 && it.t <= p.crack!!.t }; var low = 99.0; var up = 0.0; late.forEach { low = minOf(low, it.ror); up = maxOf(up, it.ror - low) }; assertTrue("$name ROR 되오름 $up", up < 6)
            assertTrue(name, p.rows.zipWithNext().all { (a, b) -> a.t < 20 || abs(b.toHeat - a.toHeat) <= 4 || b.toHeat == 0 })
        } }
    }

    @Test fun silenceTurnsTheHeatOffAndAsksBeforeGoingOn() {
        val r = Rig(); r.sec(150); assertTrue(r.heat > 0)
        r.silent = true; r.sec(4); assertEquals(Phase.ROAST, r.p.phase); r.sec(3); assertEquals(Phase.HOLD, r.p.phase); assertEquals(Why.LOST, r.p.why); assertTrue(r.p.lost); assertEquals(0, r.heat); assertFalse(r.p.canResume)
        r.sec(8); r.silent = false; r.sec(3); assertFalse(r.p.lost); assertEquals("저절로 이어 볶지 않음", Phase.HOLD, r.p.phase); assertEquals(0, r.heat)
        assertTrue(r.p.canResume); assertTrue(r.p.resume()); r.sec(20); assertEquals(Phase.ROAST, r.p.phase); assertTrue(r.heat > 0); r.to(Phase.DROP); assertEquals(Why.TARGET, r.p.why)
        val late = Rig(); late.sec(150); late.silent = true; late.sec(60); late.silent = false; late.sec(2); assertFalse("너무 식음", late.p.resume()); assertEquals(0, late.heat); late.p.dropNow(); assertEquals(Phase.DROP, late.p.phase)
        val gone = Rig(); gone.sec(150); gone.silent = true; gone.sec(200); assertEquals(Phase.STOP, gone.p.phase); assertEquals(0, gone.heat)
    }

    @Test fun lateSignalsInOneBurstDoNotConfuseIt() {
        val r = Rig(); r.sec(100); val n = r.p.rows.size; repeat(12) { r.p.read(r.t, Reading(200.0, r.room.probe, r.heat, r.fan)) }
        assertTrue(r.p.rows.size <= n + 1); assertEquals(Phase.ROAST, r.p.phase); r.to(Phase.DROP)
    }

    @Test fun dialTakesOver() {
        val r = Rig(); r.sec(120); r.stuckHeat = 40; r.sec(9); assertEquals(Phase.HOLD, r.p.phase); assertEquals(Why.DIAL, r.p.why); val n = r.sent.size; r.sec(20); assertEquals("다이얼을 돌리는 동안 보내지 않음", n, r.sent.size)
        r.stuckHeat = null; assertTrue(r.p.resume()); r.sec(10); assertEquals(Phase.ROAST, r.p.phase)
        r.stuckHeat = 95; r.stuckFan = 80; r.sec(400) { r.p.phase == Phase.DROP }; assertEquals("다이얼로 볶아도 200℃에서는 끔", Why.HOT, r.p.why); assertEquals(0, r.heat)
    }

    @Test fun weakFanHotAndBrokenProbe() {
        val r = Rig(); r.sec(100); r.stuckFan = 12; r.sec(4); assertEquals(Phase.HOLD, r.p.phase); assertEquals(Why.WEAK, r.p.why); assertEquals(0, r.heat); assertFalse(r.p.canResume)
        val h = Rig(plan(rise = 24.0, light = false)); h.sec(120); h.bt = null; h.stuckHeat = null; h.to(Phase.DROP); assertTrue(h.p.drop!!.bt < 202.5); assertEquals(0, h.heat)
        val b = Rig(); b.sec(100); b.bt = -40.0; b.sec(5); assertEquals(Phase.HOLD, b.p.phase); assertEquals(Why.SENSOR, b.p.why); assertEquals(0, b.heat)
        val c = Rig(); c.sec(3); c.bt = 24.5; c.sec(80); assertEquals("데워지지 않음", Phase.HOLD, c.p.phase); assertEquals(Why.COLD, c.p.why); assertEquals(0, c.heat)
        val s = Rig(); s.sec(60); s.p.heatOff(); s.stuckHeat = 50; s.sent.clear(); s.sec(5); assertTrue("안 꺼지면 계속 끔", s.sent.count { it == "h0" } >= 4)
    }

    @Test fun crackButtonDropAndCoolDown() {
        val r = Rig(); r.sec(60); r.p.markCrack(); assertNull("아직 크랙일 리 없음", r.p.crack); r.sec(400) { r.room.probe > 170 }; r.p.markCrack(); val c = r.p.crack!!; assertTrue(c.byUser); r.to(Phase.DROP); assertEquals(3.5, r.p.rise, 1.4)
        r.p.dropped(); assertEquals(Phase.COOL, r.p.phase); assertEquals(0, r.heat); assertTrue(r.fan >= 60); r.to(Phase.DONE, 300); assertEquals("식은 뒤에야 팬을 끔", 0, r.fan); assertTrue(r.room.probe < 62)
        val d = Rig(); d.to(Phase.DROP); d.sec(10); d.stuckFan = 0; d.sec(6); assertEquals("기기가 배출을 끝내고 스스로 팬을 끔", Phase.DONE, d.p.phase)
        val e = Rig(); e.sec(200); e.p.abandon(); assertEquals(0, e.heat); assertTrue(e.fan >= 60); assertFalse(e.p.busy)
    }

    @Test fun badPlansAreRefused() {
        val o = { JSONObject().put("id", "x").put("name", "n").put("g", 100).put("curve", JSONArray(curve.toList())).put("heat", JSONArray(List(420) { 65 })).put("fan", JSONArray(List(420) { 60 })).put("crack", 178).put("pace", 5.5).put("rise", 3.5).put("light", true)
            .put("spec", JSONObject().put("cA", 60).put("hA", .12).put("G", 8).put("loss", .014).put("tau", 20).put("kE", 2.5).put("a", .2).put("fr", 60).put("wpp", 30)) }
        assertEquals(371, RoastPlan.from(o()).curve.size)
        for ((k, v) in listOf("g" to 200, "crack" to 230, "rise" to 60, "heat" to JSONArray(listOf(100)), "fan" to JSONArray(listOf(10)), "curve" to JSONArray(listOf(20, 30)), "pace" to 40)) assertThrows(k, IllegalArgumentException::class.java) { RoastPlan.from(o().put(k, v)) }
    }

    @Test fun buuWords() {
        assertEquals(Reading(23.67, 23.84, 0, 0), Buu4.read("20.00,23.67,23.84,53,54,0,0,0")); assertNull(Buu4.read("# PID 关闭")); assertNull(Buu4.read("20.00,NaN,23.84,53,54,0,0,0"))
        assertEquals("OT1;0", Buu4.heat(-3)); assertEquals("DCFAN;100", Buu4.fan(140)); assertTrue(Buu4.isMine("BUU4.0")); assertFalse(Buu4.isMine("BOOKOO_SC")); assertFalse(Buu4.isMine(null))
        val l = Lines(); assertEquals(emptyList<String>(), l.feed("20.00,23".toByteArray())); assertEquals(listOf("20.00,23.6", "x"), l.feed(".6\nx\n20".toByteArray()))
    }
}
