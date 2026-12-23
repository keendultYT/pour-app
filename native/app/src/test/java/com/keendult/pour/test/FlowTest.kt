package com.keendult.pour.test

import com.keendult.pour.test.scale.Meter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.sin
import kotlin.random.Random

/** 저울처럼 0.1g 단위로 띄엄띄엄(들쭉날쭉) 오는 신호로 유량이 얼마나 빠르고 잔잔한지 */
class FlowTest {
    private class P(val t: Double, val v: Double, val s: String)

    private fun run(hz: Double, sec: Double, seed: Int, onlyChange: Boolean = false, w: (Double) -> Double): List<P> {
        val r = Random(seed); val m = Meter(); val out = ArrayList<P>()
        var t = 1.0; var next = 1.0; var got = 0.0; var at = 0.0
        while (t < sec + 1) {
            if (t >= next) {
                val v = round((w(t - 1) + r.nextDouble(-.07, .07)) * 10) / 10
                if (!onlyChange || v != got) { got = v; at = t }
                next += 1 / hz + r.nextDouble(-.03, .03)
            }
            m.tick(t, got, true, at)
            out.add(P(t - 1, m.flowShown, "%.1f".format(m.flowShown))); t += .033
        }
        return out
    }
    private fun pour(t: Double) = 5 * (t - 3).coerceIn(0.0, 8.0)

    @Test fun fastAndSteady() {
        for (hz in listOf(5.0, 10.0)) {
            val all = List(20) { run(hz, 16.0, it, w = ::pour) }
            val up = all.map { l -> l.first { it.t > 3 && it.v >= 4.5 }.t - 3 }.average()
            val down = all.map { l -> l.first { it.t > 11 && it.v <= .5 }.t - 11 }.average()
            val mid = all.map { l -> l.filter { it.t in 5.0..10.8 } }
            val changes = mid.map { l -> l.zipWithNext().count { (a, b) -> a.s != b.s } / 5.8 }.average()
            val off = mid.maxOf { l -> l.maxOf { abs(it.v - 5) } }
            println("FLOW $hz Hz: up %.2f down %.2f changes %.1f/s off %.2f".format(up, down, changes, off))
            assertTrue("up $up", up < 1.0); assertTrue("down $down", down < 1.0)
            assertTrue("changes $changes", changes <= 4.0); assertTrue("off $off", off < .9)
        }
    }

    @Test fun swirlIsNotAPour() {
        for ((amp, f) in listOf(3.0 to 2.0, 8.0 to 2.0, 8.0 to 3.0)) {
            val peak = List(20) { s -> run(10.0, 8.0, s) { t -> 100 + if (t > 3 && t < 5) amp * sin(2 * PI * f * (t - 3)) else 0.0 }.filter { it.t > 2 }.maxOf { it.v } }.average()
            println("FLOW swirl $amp g $f Hz: %.1f".format(peak))
            assertTrue("$peak", peak < amp)
        }
    }

    /** 2026-12-22 사용자 영상: 물건을 올리면 1초 뒤 가짜 유량이 11까지 솟았음 */
    @Test fun puttingThingsOnIsNotFlow() {
        val steps = listOf(.76 to 49.8, .87 to 77.1, .93 to 67.2, 1.02 to 66.3, 3.31 to 67.6, 3.57 to 13.2, 3.64 to .5, 3.76 to 0.0,
            5.56 to 6.0, 5.74 to 68.6, 5.86 to 66.3, 8.59 to 71.2, 8.66 to 78.4, 8.74 to 81.6, 8.89 to 81.8, 9.01 to 81.9, 9.48 to 82.0, 9.56 to 81.9)
        val m = Meter().apply { autoStart = true }
        var t = 0.0; var at = 0.0; var next = 0.0; var w = 0.0; var peak = 0.0
        while (t < 13) {
            if (t >= next) { at = t; w = steps.lastOrNull { it.first <= t }?.second ?: 0.0; next += .1 }
            m.tick(t, w, true, at); peak = maxOf(peak, m.flowShown); t += .033
        }
        println("FLOW video peak %.2f".format(peak))
        assertTrue("$peak", peak < 1.0); assertTrue(!m.running)
    }

    /** 붓다가 툭 쳐도 유량이 0으로 꺼지거나 솟지 않음 */
    @Test fun bumpWhilePouring() {
        val l = run(10.0, 12.0, 3) { pour(it) + if (it in 7.0..7.15) 30.0 else 0.0 }.filter { it.t in 5.0..10.8 }
        println("FLOW bump %.1f~%.1f".format(l.minOf { it.v }, l.maxOf { it.v }))
        assertTrue(l.minOf { it.v } > 4 && l.maxOf { it.v } < 6)
    }

    /** 세게 부어도(12g/s) 물건으로 오해하지 않음 */
    @Test fun fastPourStillCounts() {
        for (hz in listOf(5.0, 10.0)) { val l = run(hz, 8.0, 2) { 12 * (it - 1).coerceAtLeast(0.0) }.filter { it.t in 3.0..8.0 }
            assertTrue(l.minOf { it.v } > 10.5 && l.maxOf { it.v } < 13.5) }
    }

    @Test fun scaleThatStopsSending() {
        val l = run(10.0, 16.0, 1, onlyChange = true, w = ::pour)
        assertEquals(0.0, l.last().v, .05); assertTrue(l.first { it.t > 11 && it.v <= .5 }.t < 12.2)
    }

    private fun scale(hz: Double, sec: Double, seed: Int, w: (Double) -> Double): List<com.keendult.pour.test.scale.Sample> { val r = Random(seed)
        return List((sec * hz).toInt()) { i -> val t = i / hz + r.nextDouble(-.03, .03); com.keendult.pour.test.scale.Sample(t.coerceAtLeast(0.0), round((w(t) + r.nextDouble(-.07, .07)) * 10) / 10) } }

    /** 결과 그래프: 고르게 부으면 선도 고르고(톱니 없음), 붓기 시작한 때와 높이는 그대로 */
    @Test fun graphIsSmooth() {
        fun old(s: List<com.keendult.pour.test.scale.Sample>) = s.mapIndexed { i, p -> var j = i; while (j > 0 && p.t - s[j].t < 1) j--; val d = p.t - s[j].t; if (d > 0) ((p.w - s[j].w) / d).coerceIn(0.0, 30.0) else 0.0 }
        for (hz in listOf(5.0, 10.0)) {
            fun wobble(f: (List<com.keendult.pour.test.scale.Sample>) -> List<Double>) = List(20) { n -> val s = scale(hz, 16.0, n, ::pour); val v = f(s); s.indices.filter { s[it].t in 5.0..9.0 }.zipWithNext().map { (a, b) -> abs(v[b] - v[a]) }.average() }.average()
            val new = wobble { com.keendult.pour.test.scale.flows(it) }; val was = wobble(::old)
            println("GRAPH $hz Hz: wobble %.3f was %.3f".format(new, was)); assertTrue("$new $was", new < was * .5)
            val s = scale(hz, 16.0, 1, ::pour); val v = com.keendult.pour.test.scale.flows(s)
            val up = s[v.indexOfFirst { it > 2.5 }].t; val down = s[v.indexOfLast { it > 2.5 }].t
            println("GRAPH up %.2f down %.2f".format(up, down)); assertEquals(3.0, up, .35); assertEquals(11.0, down, .35)
            s.indices.filter { s[it].t in 5.0..9.0 }.forEach { assertEquals(5.0, v[it], .4) }
        }
    }

    /** 짧고 센 푸어의 꼭대기가 너무 눌리지 않고, 못 잰 구간 너머로 번지지 않음 */
    @Test fun graphPeakAndGap() {
        val s = scale(5.0, 12.0, 4) { 10 * (it - 4).coerceIn(0.0, 3.0) }; val v = com.keendult.pour.test.scale.flows(s); println("GRAPH peak %.1f".format(v.max())); assertTrue(v.max() in 9.0..11.0)
        val a = List(20) { com.keendult.pour.test.scale.Sample(it * .2, 10.0) } + List(20) { com.keendult.pour.test.scale.Sample(4.2 + it * .2, 60.0) }
        val g = com.keendult.pour.test.scale.flows(a, listOf(com.keendult.pour.test.scale.Gap(3.8, 4.2))); assertEquals(0.0, g.max(), 1e-6)
        assertEquals(emptyList<Double>(), com.keendult.pour.test.scale.flows(emptyList())); assertEquals(listOf(0.0), com.keendult.pour.test.scale.flows(a.take(1)))
    }

    /** 저울 신호(초당 5번)와 적는 때(0.2초마다)가 어긋난 실제 기록 모양 */
    @Test fun graphFromMeter() {
        val l = List(12) { n -> val r = Random(n); val m = Meter(); var t = 1.0; var next = 1.0; var got = 0.0; var at = 0.0; m.tick(t, 0.0, true, at); m.start(t)
            while (t < 17) { if (t >= next) { got = round((pour(t - 1) + r.nextDouble(-.07, .07)) * 10) / 10; at = t; next += .2 + r.nextDouble(-.02, .02) }; m.tick(t, got, true, at); t += .0333 }
            val s = m.samples.toList(); val v = com.keendult.pour.test.scale.flows(s); val q = s.indices.filter { s[it].t in 5.2..8.8 }.map { v[it] }; q.max() - q.min() }.average()
        println("GRAPH meter ripple %.2f".format(l)); assertTrue("$l", l < .7)
    }
}
