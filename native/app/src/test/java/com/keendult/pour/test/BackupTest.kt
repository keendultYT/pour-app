package com.keendult.pour.test

import com.keendult.pour.test.data.BadBackup
import com.keendult.pour.test.data.Backup
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.Records
import com.keendult.pour.test.data.Shelf
import com.keendult.pour.test.scale.Sample
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/** web-backup.json = 웹 앱의 backupData()가 실제로 만든 파일 (내용은 지어낸 것) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class BackupTest {
    private val dir: File = Files.createTempDirectory("bk").toFile()
    private fun recs() = Records(File(dir, "r.json"))
    private val shelf get() = Shelf(File(dir, "s.json"))
    private fun bk(r: Records) = Backup(File(dir, "w.json"), r, shelf)
    private val web = javaClass.getResource("/web-backup.json")!!.readText()
    private val mine = Record("h9", 1_766_390_000_000, "저울 추출", 120.0, 200.0, 15.0, "dripper", listOf(Sample(0.0, 0.0), Sample(1.0, 5.0), Sample(2.0, 9.5)))

    @Test fun importKeepsEverything() = runBlocking {
        val r = recs(); r.add(mine)
        val b = bk(r); val n = b.read(web)
        assertEquals(4, n.counts.records); assertEquals(0, n.skipped); assertEquals(1, n.counts.grinds); assertEquals(1, n.counts.beans)
        assertEquals(4, b.apply(n))
        val l = recs().also { it.load() }.list.value               // 껐다 켠 뒤
        assertEquals(listOf("h9", "h5", "h4", "h3", "h2"), l.map { it.id })
        val a = l[1]
        assertEquals(4, a.rating); assertEquals("코만단테 C40 24", a.facts.toMap()["분쇄도"]); assertEquals("93℃", a.facts.toMap()["물 온도"])
        assertEquals("시험 물", a.facts.toMap()["물"]); assertTrue(a.memo!!.contains("\"좋음\""))
        assertEquals(240.0, l[2].poured, 1e-9)                      // 리버스: 255 - 원두 15
        assertTrue(l[3].fromBook); assertEquals(0.0, l[3].seconds, 0.0)
        // 다시 켜서 내보내기 → 웹이 읽을 파일
        val out = bk(recs()).export(1_766_400_000_000)
        val o = JSONObject(out)
        assertEquals("pour-guide", o.getString("app")); assertEquals(5, o.getJSONArray("history").length())
        assertEquals(1, o.getJSONArray("recipes").length()); assertEquals("시험", o.getJSONObject("flags").getString("nick"))
        File("build/app-backup.json").writeText(out)
        assertEquals(0, b.apply(b.read(web)))                       // 두 번 불러와도 안 늘어남
        assertEquals(5, r.list.value.size)
    }

    @Test fun newerSaveWins() = runBlocking {
        val r = recs(); val b = bk(r); b.apply(b.read(web))
        fun edit(memo: String, saved: Long) = JSONObject(web).apply {
            put("saved", saved); getJSONArray("history").getJSONObject(0).put("memo", memo); getJSONArray("beans").getJSONObject(0).put("left", 50)
        }.toString()
        val t = JSONObject(web).getLong("saved")
        b.apply(b.read(edit("예전", t - 1000))); assertTrue(r.list.value[0].memo!!.startsWith("산뜻"))
        assertEquals(120, JSONObject(b.export(1)).getJSONArray("beans").getJSONObject(0).getInt("left"))
        b.apply(b.read(edit("새로", t + 1000))); assertEquals("새로", r.list.value[0].memo)
        assertEquals(50, JSONObject(b.export(1)).getJSONArray("beans").getJSONObject(0).getInt("left"))
    }

    @Test fun wrongFilesAreRefused() = runBlocking {
        val r = recs(); r.add(mine); val b = bk(r)
        for (s in listOf("", "{", "[1]", "{\"app\":\"other\"}")) try { b.read(s); fail(s) } catch (_: BadBackup) {}
        val n = b.read("""{"app":"pour-guide","history":[{"id":"x"},{"id":"h1","date":5,"name":"가","t":null,"w":null,"dose":null}]}""")
        assertEquals(1, n.skipped); b.apply(n); assertEquals(2, r.list.value.size)
    }

    /** 예전 0.3이 저장한 기록 파일도 그대로 읽힘 */
    @Test fun oldAppFileStillReads() = runBlocking {
        File(dir, "r.json").writeText("""[{"id":"h1","date":5,"name":"저울 추출","t":100.5,"w":200.1,"dose":null,"endKind":"dripper","src":"scale","noScore":true,"samples":[[0,0],[1,5.5]]}]""")
        val a = recs().also { it.load() }.list.value.single()
        assertEquals(200.1, a.water, 1e-9); assertEquals(2, a.samples.size)
    }

    /** 기록 600개 + 사진 든 입자 분석 20MB */
    @Test fun bigFile() = runBlocking {
        val o = JSONObject(web); val h = o.getJSONArray("history"); val first = h.getJSONObject(0).toString()
        repeat(600) { i -> h.put(JSONObject(first).put("id", "big$i").put("date", 1_700_000_000_000 + i)) }
        val g = o.getJSONArray("grindscope"); val pic = "A".repeat(100_000)
        repeat(200) { i -> g.put(JSONObject().put("id", "p$i").put("thumb", pic)) }
        val b = bk(recs()); val t = System.nanoTime()
        assertEquals(604, b.apply(b.read(o.toString())))
        println("BIG ${(System.nanoTime() - t) / 1_000_000} ms, ${o.toString().length / 1_000_000} MB")
    }
}
