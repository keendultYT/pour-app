package com.keendult.pour.test

import com.keendult.pour.test.scale.Meter
import com.keendult.pour.test.scale.ScaleLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeterTest {
    private val m = Meter()
    private var now = 0.0
    private fun run(sec: Double, on: Boolean = true, w: (Double) -> Double) {
        val s = now
        while (now < s + sec) { now += .033; m.tick(now, w(now - s), on) }
    }

    @Test fun autoStartOnPouringOnly() {
        m.autoStart = true
        run(2.0) { 0.0 }; run(2.0) { 300.0 }           // 서버를 올림: 시작하지 않음
        assertFalse(m.running)
        run(3.0) { 300 + it * 5 }                      // 물 붓기
        assertTrue(m.running); assertEquals(5.0, m.flow, .3)
    }

    @Test fun liftingDripperEnds() {
        run(1.0) { 0.0 }; m.start(now)
        run(40.0) { minOf(200.0, it * 6) }
        run(2.5) { 20.0 }
        val f = m.finished!!
        assertFalse(m.running); assertEquals("dripper", f.kind)
        assertEquals(200.0, f.water, .1); assertEquals(40.0, f.seconds, .7)
        assertTrue(f.samples.zipWithNext().all { (a, b) -> b.w >= a.w && b.t >= a.t })
    }

    @Test fun putBackResumes() {
        run(1.0) { 0.0 }; m.start(now)
        run(20.0) { it * 6 }; run(3.0) { 5.0 }
        assertNotNull(m.finished)
        run(1.0) { 121.0 }
        assertTrue(m.running); assertNull(m.finished); assertEquals(24.0, m.time(now), .5)
    }

    @Test fun lostSignalDoesNotEnd() {
        run(1.0) { 0.0 }; m.start(now); run(20.0) { it * 6 }
        run(5.0, on = false) { 0.0 }
        assertTrue(m.running); assertNull(m.finished); assertEquals(25.0, m.time(now), .3)
    }

    @Test fun doseFromTare() {
        run(1.5) { 0.0 }; run(1.5) { 8.0 }; run(1.5) { 15.2 }
        m.tare(15.2, sentToScale = false); run(1.5) { 15.2 }
        assertEquals(15.2, m.autoDose!!, 1e-9)
    }

    @Test fun manualStopNeedsRealBrew() {
        run(1.0) { 0.0 }; m.start(now); run(2.0) { it }; m.stop(now)
        assertNull(m.finished)
        m.clear(); m.start(now); run(12.0) { it * 5 }; m.stop(now)
        assertEquals("manual", m.finished!!.kind)
    }

    /** 체험 저울로 처음부터 끝까지 */
    @Test fun demoBrewWorks() {
        m.autoStart = true
        run(170.0) { ScaleLink.demoWeight(it) }
        assertEquals(250.0, m.finished!!.water, .5); assertEquals("dripper", m.finished!!.kind)
    }
}
