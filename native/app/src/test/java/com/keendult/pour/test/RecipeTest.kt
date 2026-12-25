package com.keendult.pour.test

import androidx.test.core.app.ApplicationProvider
import com.keendult.pour.test.data.Backup
import com.keendult.pour.test.data.Book
import com.keendult.pour.test.data.Bypass
import com.keendult.pour.test.data.Pour
import com.keendult.pour.test.data.Ratio
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Records
import com.keendult.pour.test.data.Shelf
import com.keendult.pour.test.data.Step
import com.keendult.pour.test.data.problem
import com.keendult.pour.test.data.recipeFrom
import com.keendult.pour.test.data.scoreOf
import com.keendult.pour.test.data.toJson
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Finished
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.Sample
import com.keendult.pour.test.ui.seconds
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/** web-recipes.json = tools/recipes.js가 웹 코드로 만든 답안 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class RecipeTest {
    private val lib = Book.library(ApplicationProvider.getApplicationContext())
    private val web = JSONObject(javaClass.getResource("/web-recipes.json")!!.readText())
    private fun JSONArray.objs() = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.d(k: String) = if (isNull(k)) null else getDouble(k)

    @Test fun libraryAndGroupsMatchWeb() {
        val g = web.getJSONObject("groups")
        assertEquals(58, lib.size)
        lib.forEach { assertEquals(it.name, g.getString(it.name), it.group); assertTrue(it.group in Recipe.GROUPS); assertNull(it.name, it.problem()) }
        assertEquals(lib.size, Book(lib).grouped(lib).sumOf { it.size })
    }

    @Test fun scoresMatchWeb() {
        web.getJSONArray("scores").objs().forEachIndexed { i, o ->
            val steps = o.getJSONArray("steps").objs().map { Step(it.getString("name"), it.getDouble("target"), it.d("targetMax"), it.d("at"), it.d("startT"), it.d("endT"), it.d("endW")) }
            val s = o.getJSONArray("samples").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { p -> Sample(p.getDouble(0), p.getDouble(1)) } } }
            assertEquals("$i", if (o.isNull("score")) null else o.getInt("score"), scoreOf(steps, s, o.getDouble("t"), o.d("endMin"), o.d("endMax")))
        }
    }

    @Test fun ratioMatchesWeb() {
        web.getJSONArray("ratio").objs().forEach { q ->
            val r = Ratio.from(q.getJSONObject("cfg")).recipe(); val w = recipeFrom(q.getJSONObject("recipe"))!!
            assertEquals(w.name, r.name); assertEquals(w.pours, r.pours); assertEquals(w.prep, r.prep); assertEquals(w.temp, r.temp); assertEquals(w.endMax, r.endMax)
        }
        var c = Ratio()
        assertEquals("보통", c.style); c = c.styled("산뜻"); assertEquals(17.0, c.x.last(), 0.0)
        c = c.set(1, 99.0); assertEquals(10.5, c.x[1], 0.0)                       // 다음 푸어를 넘지 못함
        c = c.time(2, 10.0); assertEquals(40.0, c.at[2]!!, 0.0)                   // 앞 푸어보다 뒤
        c = c.time(2, null); assertNull(c.recipe().problem()); assertTrue(c.recipe().free)
        c = c.add().add().drop(); assertEquals(5, c.x.size); assertNull(c.recipe().problem())
        assertEquals(c, Ratio.from(JSONObject(c.toJson().toString())))
        val s = Ratio(x = listOf(1.0, 1.5, 2.0, 2.5, 30.0), at = List(5) { it * 20.0 }).styled("진하게"); assertNull(s.recipe().problem())
    }

    @Test fun scaling() {
        val r = lib.first { it.name.startsWith("Gu Feifei") }; val h = r.of(r.dose / 2)
        assertEquals(r.total / 2, h.total, 1.0); assertEquals(r.pourWater / r.dose, h.pourWater / h.dose, .1); assertEquals(r.bypass!!.min / 2, h.bypass!!.min, 0.0)
        assertEquals(r.baseDose, h.baseDose, 0.0); assertTrue(h.scaled); assertFalse(r.of(r.dose).scaled)
        assertEquals(r.name, h.name)
    }

    @Test fun timeText() {
        assertEquals(65.0, seconds("1:05")!!, 0.0); assertEquals(130.0, seconds("210")!!, 0.0); assertEquals(45.0, seconds("45")!!, 0.0); assertNull(seconds(" "))
        assertTrue(seconds("가")!!.isNaN()); assertTrue(seconds("1:75")!!.isNaN())
    }

    /** 고친 레시피북이 남고, 백업으로 나가고, 예전 백업이 덮지 않음 */
    @Test fun bookKeepsAndMerges() = runBlocking {
        val dir = Files.createTempDirectory("rc").toFile(); val src = javaClass.getResource("/web-backup.json")!!.readText(); val saved = JSONObject(src).getLong("saved")
        fun bk() = Backup(File(dir, "w"), Records(File(dir, "r")), Shelf(File(dir, "s")))
        val b = bk(); b.apply(b.read(src))
        val first = b.book { Book.from(it, lib) }; assertEquals(1, first.own.size)
        val mine = lib[0].copy(id = "c9", name = "내 것", tag = "", pours = lib[0].pours.map { it.copy(at = null) })
        b.change(saved + 1000) { o ->
            o.put("recipes", JSONArray(listOf(mine.toJson(), first.own[0].toJson()))); o.put("hidden", JSONArray(listOf(lib[3].key)))
            o.put("order", JSONArray(listOf(lib[5].key, lib[1].key))); (o.optJSONObject("flags") ?: JSONObject().also { o.put("flags", it) }).put("fav", JSONArray(listOf("ratio")))
        }
        val again = bk(); again.apply(again.read(src))                            // 그 전에 저장한 백업
        val k = again.book { Book.from(it, lib) }
        assertEquals(setOf(lib[3].key), k.hidden); assertEquals(setOf("ratio"), k.fav); assertEquals(2, k.own.size)
        assertEquals(listOf("c9", lib[5].id, lib[1].id), k.shown.take(3).map { it.id }); assertTrue(k.shown.none { it.id == lib[3].id })
        val o = JSONObject(again.export(5)); assertFalse(o.has("bookAt")); assertEquals("시험", o.getJSONObject("flags").getString("nick"))
        val back = recipeFrom(o.getJSONArray("recipes").getJSONObject(0))!!; assertTrue(back.free); assertEquals(mine.pours, back.pours)
        val p = o.getJSONArray("recipes").getJSONObject(0).getJSONArray("pours").getJSONObject(0); assertEquals(9999, p.getInt("at")); assertTrue(p.getBoolean("free"))
        File("build/app-recipes.json").writeText(o.toString())
        again.apply(again.read(JSONObject(src).put("saved", saved + 5000).put("hidden", JSONArray()).toString())); assertTrue(again.book { Book.from(it, lib) }.hidden.isEmpty())   // 더 나중 백업
    }

    // ---------- 추출 ----------
    private inner class Run(r: Recipe, val hw: Boolean = true) {
        val b = Brew(r); var t = 100.0; var zero = 0.0; var load = 0.0; var live = true
        val raw get() = load - zero
        fun step(n: Int = 1) = repeat(n) { t += .05; b.tick(t, raw, live, Math.floor(t * 10) / 10) }
        fun wait(sec: Double) = step((sec * 20).toInt())
        /** 저울은 영점을 0.3초 늦게 잡음 */
        fun tare() { b.tare(raw, hw); if (hw) { wait(.3); zero = load } }
        fun prep(g: Double) { load += 300; wait(1.0); tare(); wait(1.0); load += g; wait(1.5); tare(); wait(1.0) }
        fun pour(to: Double, rate: Double = 6.0) { val s = load - base; val n = ((to - s) / rate * 20).toInt().coerceAtLeast(1); repeat(n) { load = base + s + (to - s) * (it + 1) / n; step() } }
        var base = 0.0
        fun until(s: Double) { while (b.time() < s) step() }
    }
    private val plain = Recipe("c1", "시험", "", "", "V60", 15.0, "92℃", "", "", 150.0, 180.0, listOf(Pour("뜸", 45.0, 0.0), Pour("1차", 150.0, 40.0), Pour("끝", 240.0, 80.0)))

    @Test fun followsRecipe() {
        for (hw in listOf(true, false)) {
            val x = Run(plain, hw)
            x.prep(15.2); assertEquals(Phase.READY, x.b.phase); assertEquals(15.2, x.b.grounds!!, 0.0); x.base = x.load
            assertEquals(0.0, x.b.weight, .01)
            x.pour(45.0); x.wait(2.0); assertEquals(Phase.WAIT, x.b.phase); assertTrue(x.b.guide(true).next, x.b.guide(true).next.contains("0:40"))
            x.until(40.2); assertEquals(Phase.POUR, x.b.phase); assertEquals("지금 부어요", x.b.guide(true).hint)
            x.pour(151.0); x.wait(2.0); x.until(81.0); x.pour(238.0); x.wait(2.0); assertEquals(Phase.DRAW, x.b.phase)
            x.until(160.0); x.load -= 130; x.wait(3.0)
            assertEquals(Phase.DONE, x.b.phase); val f = x.b.finished!!
            assertEquals(160.0, f.seconds, .3); assertEquals(238.0, f.water, .3); assertTrue("${f.score}", f.score!! >= 90); assertTrue(f.steps.all { it.hit == true })
            // 6초 안에 다시 올리면 이어짐
            x.load += 130; x.wait(1.2); assertEquals(Phase.DRAW, x.b.phase); assertNull(x.b.finished); assertTrue(x.b.time() > 163)
            assertTrue(x.b.samples.filter { it.t > 158 }.all { it.w > 230 })
            x.load -= 130; x.wait(3.0); assertNotNull(x.b.finished)
            val j = x.b.finished!!.toRecord(5, 15.2).toJson()
            assertEquals("시험", j.getString("name")); assertEquals(3, j.getJSONArray("steps").length()); assertEquals(40.0, j.getJSONArray("steps").getJSONObject(1).getDouble("at"), 0.0); assertFalse(j.has("at") || j.has("endW")); assertTrue(x.b.finished!!.toRecord(5, 15.2).steps.all { it.hit == true && it.startT != null }); assertEquals(150.0, j.getDouble("endMin"), 0.0); assertEquals(240, j.getInt("total"))
        }
    }

    @Test fun dishesAndBumpsDoNotStart() {
        val x = Run(plain); x.prep(15.0); x.load += 200; x.wait(3.0)
        assertEquals(Phase.READY, x.b.phase); assertTrue(x.b.guide(true).hint.contains("영점")); x.tare(); x.wait(1.0); assertEquals(Phase.READY, x.b.phase)
        x.load += 3; x.wait(.15); x.load -= 3; x.wait(1.0); assertEquals(Phase.READY, x.b.phase)                    // 툭 침
        x.base = x.load; x.pour(5.0); assertEquals(Phase.POUR, x.b.phase)
        x.pour(45.0); x.wait(2.0); x.load += 60; x.wait(1.5); assertEquals(Phase.WAIT, x.b.phase); x.load -= 60; x.wait(1.0); assertEquals(Phase.WAIT, x.b.phase)   // 레버 누름
    }

    @Test fun scaleButtonZeroAlsoWorks() {
        val x = Run(plain); x.load += 300; x.wait(1.0); x.tare(); x.wait(1.0); x.load += 14.8; x.wait(1.5); x.zero = x.load; x.wait(1.0)
        assertEquals(Phase.READY, x.b.phase); assertEquals(14.8, x.b.grounds!!, .01)
    }

    @Test fun pourThroughAndTopUpAndLostSignal() {
        val x = Run(plain); x.prep(15.0); x.base = x.load
        x.pour(30.0); x.wait(4.0); assertEquals(Phase.WAIT, x.b.phase); x.pour(45.0); x.wait(1.5); assertEquals(Phase.WAIT, x.b.phase)   // 모자라게 멈췄다 더 부음
        x.until(34.0); x.pour(150.0); x.wait(2.0); assertEquals("2/3 푸어 · 대기", x.b.guide(true).lab)
        x.until(72.0); val t = x.b.time(); x.live = false; x.wait(5.0); assertEquals(t + 5, x.b.time(), .2); assertEquals(Phase.WAIT, x.b.phase); x.live = true; x.wait(1.5)
        x.until(80.5); x.pour(270.0); x.wait(2.0); assertEquals(Phase.DRAW, x.b.phase); x.b.stop(); assertEquals("manual", x.b.finished!!.kind); assertEquals(false, x.b.finished!!.steps[2].hit)
    }

    @Test fun nonStopPourIsSplit() {
        val x = Run(plain); x.prep(15.0); x.base = x.load; x.pour(45.0); x.wait(2.0); x.until(40.0); x.pour(240.0, 4.0); x.wait(2.0)
        assertEquals(Phase.DRAW, x.b.phase); x.until(150.0); x.load -= 130; x.wait(3.0)
        assertEquals(listOf(45.0, 150.0, 240.0), x.b.finished!!.steps.map { Math.round(it.endW!!).toDouble() })
    }

    @Test fun addsWater() {
        val x = Run(plain.copy(bypass = Bypass(60.0, 60.0))); x.prep(15.0); x.base = x.load
        x.pour(45.0); x.until(41.0); x.pour(150.0); x.until(81.0); x.pour(240.0); x.until(160.0); x.load -= 130; x.wait(3.0)
        assertEquals(Phase.BYPASS, x.b.phase); assertNull(x.b.finished); x.wait(5.0)
        x.base = x.load; x.pour(60.0); assertEquals(60.0, x.b.shownWeight, .5); x.wait(5.0)
        assertEquals(60.0, x.b.finished!!.bypass, 0.0); assertEquals(160.0, x.b.finished!!.seconds, .5)
    }

    /** 기본 레시피 전부를 체험 저울로 끝까지 */
    @Test fun everyRecipeRunsToTheEnd() {
        for (r in lib + Ratio().recipe() + lib.map { it.of(22.0) }) {
            val b = Brew(r); var t = 0.0; var zero = 0.0; var from = 0.0
            fun run(sec: Double, f: (Double) -> Double, stop: () -> Boolean) { from = t; while (t - from < sec && !stop()) { t += .05; b.tick(t, f(t - from) - zero, true, Math.floor(t * 10) / 10); b.guide(true) } }
            run(7.0, { Brew.demoDose(r, it) }) { false }
            if (r.water != null) b.prepared(0.0, true) else b.tare(Brew.demoDose(r, 9.0), true)
            assertEquals(r.name, Phase.READY, b.phase)
            run(900.0, { Brew.demo(b.recipe, it) }) { b.finished != null }
            val f = b.finished ?: error("${r.name} ${b.phase} ${b.guide(true)}")
            assertTrue("${r.name} ${f.steps}", f.steps.all { it.hit == true })
            assertEquals(r.name, r.total, f.water, 1.0)
            if (r.free) assertNull(f.score) else assertTrue("${r.name} ${f.score}", f.score!! >= 80)
            if (r.bypass != null) assertTrue(r.name, f.bypass > 4)
        }
    }

    @Test fun plainRecordUnchanged() { assertEquals("", Finished(100.0, 200.0, emptyList(), 15.0, "dripper").toRecord(1, 15.0).more) }
}
