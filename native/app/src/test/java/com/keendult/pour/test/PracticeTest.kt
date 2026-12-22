package com.keendult.pour.test

import com.keendult.pour.test.data.*
import com.keendult.pour.test.scale.*
import com.keendult.pour.test.scale.Sample
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class PracticeTest {
    private class Rig(val p: Practice) {
        var t = 0.0
        /** 10Hz 저울, 30fps 화면 */
        fun go(sec: Double, live: Boolean = true, w: (Double) -> Double) { val a = t; while (t - a < sec && p.step != Practice.Step.END) { t += .033; val s = Math.floor(t * 10) / 10; p.tick(t, w(maxOf(0.0, s - a)), live, s) } }
        fun cup() { go(1.0) { 0.0 }; go(1.2) { 120.0 } }
    }
    @Test fun blindScoresTheDistance() {
        fun run(g: Double): Practice { val r = Rig(Practice(Game.BLIND)); r.cup(); assertEquals(Practice.Step.READY, r.p.step)
            var hid = false; r.go(20.0) { 120 + min(g, it * 6) }; r.p.samples.forEach { if (it.w > 26) hid = true }; assertTrue(hid); assertEquals(Practice.Step.END, r.p.step); return r.p }
        assertEquals(100, run(50.0).score); assertTrue("딱 맞았어요" in run(50.2).said); assertEquals(78, run(54.4).score); assertEquals("54.4g에서 멈췄어요. 4.4g 많아요.", run(54.4).said); assertEquals(0, run(90.0).score); assertTrue("적어요" in run(41.0).said)
    }
    @Test fun numberHidesOnlyAfterHalf() { val r = Rig(Practice(Game.BLIND)); r.cup(); r.go(3.0) { 120 + it * 6 }; assertFalse(r.p.hidden); r.go(2.5) { 138 + it * 6 }; assertTrue(r.p.hidden); r.go(1.0) { 153.0 }; assertTrue(r.p.hidden) }
    @Test fun flowKeepsTime() {
        val a = Rig(Practice(Game.FLOW)); a.cup(); a.go(20.0) { 120 + it * 5 }; assertEquals(Practice.Step.END, a.p.step); assertTrue("${a.p.score}", a.p.score >= 95)
        val b = Rig(Practice(Game.FLOW)); b.cup(); b.go(20.0) { 120 + it * 8 }; assertTrue("${b.p.score}", b.p.score <= 5)
    }
    @Test fun trainFollowsTheWebTargets() {
        assertEquals(400.0, Train.water(Game.STEP, 99.0), .01); assertEquals(180.0, Train.water(Game.PULSE, 99.0), .01); assertEquals(72.0, Train.long(Game.STEP), 0.0); assertEquals(60.0, Train.long(Game.PULSE), 0.0)
        assertEquals(10.0, Train.at(Game.STEP, 33.0), 0.0); assertEquals(0.0, Train.at(Game.PULSE, 17.0), 0.0); assertEquals(listOf(0.0, 6.0), Train.levels(Game.PULSE))
        for (g in listOf(Game.STEP, Game.PULSE)) {
            val a = Rig(Practice(g)); a.cup(); a.go(90.0) { 120 + Train.water(g, it) }; assertEquals(Practice.Step.END, a.p.step); assertTrue("$g ${a.p.score}", a.p.score >= 90)
            val b = Rig(Practice(g)); b.cup(); b.go(90.0) { 120 + it * 5 }; assertTrue("$g ${b.p.score} ${a.p.score}", b.p.score < a.p.score - 20); assertTrue(b.p.said, "차이였어요" in b.p.said)
        }
        // 웹 식 그대로: 0.8 안은 만점, 2.8 벗어나면 절반
        assertEquals(100, Train.score(Game.PULSE, listOf(Sample(1.0, 99.0), Sample(3.0, 6.7)))); assertEquals(50, Train.score(Game.PULSE, listOf(Sample(3.0, 8.8)))); assertEquals(0, Train.score(Game.PULSE, listOf(Sample(3.0, 11.0))))
    }
    @Test fun liftingTheCupStartsOver() {
        val r = Rig(Practice(Game.BLIND)); r.cup(); r.go(3.0) { 120 + it * 6 }; assertEquals(Practice.Step.RUN, r.p.step); r.go(1.0) { 0.0 }; assertEquals(Practice.Step.CUP, r.p.step); assertTrue("들어서" in r.p.why)
        r.go(1.5) { 120.0 }; assertEquals(Practice.Step.READY, r.p.step); r.go(1.0, false) { 120.0 }; assertEquals(Practice.Step.READY, r.p.step)
    }
    @Test fun cupAlreadyOnTheScale() { val r = Rig(Practice(Game.BLIND)); r.go(1.0) { 120.0 }; assertEquals(Practice.Step.READY, r.p.step); assertEquals(0.0, r.p.weight, .1)
        // 영점을 이미 잡아 둔 컵은 버튼으로
        val z = Rig(Practice(Game.BLIND)); z.go(1.5) { 0.0 }; assertEquals(Practice.Step.CUP, z.p.step); z.p.zero(); z.go(1.0) { 0.0 }; assertEquals(Practice.Step.READY, z.p.step); z.go(9.0) { min(50.0, it * 8) }; z.go(3.0) { 50.0 }; assertEquals(100, z.p.score) }
    @Test fun demoPlaysAll() { for (g in Game.entries) { val r = Rig(Practice(g)); r.go(90.0) { Practice.demo(g, it) }; assertEquals("$g", Practice.Step.END, r.p.step); assertTrue("$g ${r.p.score}", r.p.score > 60) } }

    @Test fun skillLevels() {
        assertEquals("씨앗", Skill(emptyMap(), emptyList()).name); assertNull(Skill(emptyMap(), emptyList()).score)
        val s = Skill(mapOf(Game.BLIND to listOf(10, 62, 74, 70, 81, 78), Game.FLOW to listOf(48, 55, 66, 61, 70)), emptyList()); assertEquals((74 + 61) / 2.0, s.score!!, .01); assertEquals("꽃", s.name); assertEquals(70, s.next)
        assertEquals("원두", Skill(mapOf(Game.BLIND to listOf(92)), emptyList()).name); assertNull(Skill(mapOf(Game.BLIND to listOf(100)), emptyList()).next)
        assertEquals("체리", Skill(mapOf(Game.BLIND to listOf(45)), emptyList(), 3).name)   // 내려가지 않음
        assertEquals("씨앗", Skill(mapOf(Game.BLIND to listOf(20)), emptyList()).name); assertEquals("새싹", Skill(emptyMap(), listOf(55)).name)
    }
    @Test fun notes() {
        val fl = Flavors(RuntimeEnvironment.getApplication()); val g = fl.groups.first { it.second.size > 3 }.second.map { it.first }; val o = fl.groups.last().second.first().first
        val a = NoteMatch(listOf(g[0], g[1]), "${g[0]}, ${o} / 처음보는맛", fl); assertEquals(listOf(g[0]), a.same); assertEquals(3, a.theirs.size); assertTrue(g[0] in a.head)
        assertEquals("비슷한 쪽을 느꼈어요", NoteMatch(listOf(g[1]), "${g[0]}, ${g[2]}", fl).head); assertEquals("느낀 맛을 남겼어요", NoteMatch(listOf(g[1]), " ", fl).head)
        assertEquals("서로 다르게 느꼈어요", NoteMatch(listOf(o), g[0], fl).head); assertEquals("셋 다 같이 느꼈어요", NoteMatch(g.take(3), g.take(4).joinToString(","), fl).head)
    }
    @Test fun millRanges() {
        fun s(who: String, g: String, set: String, um: Double) = JSONObject().put("id", who + set).put("nick", who).put("tag", "1").put("grinder", g).put("setting", set).put("d50", um)
        val l = grindShares(JSONObject().put("entries", JSONArray(listOf(s("a", "98L", "12", 900.0), s("a", "98L", "15", 1050.0), s("b", "98 L", "14", 1000.0), s("c", "EK43", "11", 1000.0)))))
        val m = millGroups(l, 1000.0); assertEquals(2, m.size); assertEquals(2, m[0].people); assertEquals("14번", m[0].range); assertEquals("아직 몰라요", m[1].range)
        assertEquals(1050.0, sizeOf(l, "98l", "15")!!, .1); assertEquals(1100.0, sizeOf(l, "98L", "16")!!, 1.0); assertNull(sizeOf(l, "모름", "16"))
    }
}
