package com.keendult.pour.test

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
import android.util.Base64
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Net
import com.keendult.pour.test.data.NetError
import com.keendult.pour.test.data.St
import com.keendult.pour.test.data.byReady
import com.keendult.pour.test.data.orderBeans
import com.keendult.pour.test.data.orderItems
import com.keendult.pour.test.data.today0
import com.keendult.pour.test.data.undated
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

fun orderJson(name: String, coffee: Boolean, g: Int?, n: Int, paid: Int?, level: String? = null): JSONObject = JSONObject().put("name", name).put("is_coffee_beans", coffee).put("weight_g", g ?: JSONObject.NULL).put("quantity", n).put("paid_won", paid ?: JSONObject.NULL).put("roast_level", level ?: JSONObject.NULL)
    .apply { for (k in listOf("roaster", "origin", "region", "variety", "process")) put(k, JSONObject.NULL) }
val ORDERS = listOf(
    orderJson("에티오피아 하메쇼 가라 솔레 에이미 PG1페이쉘 압도쉬 74158 허니", true, 220, 1, 23000), orderJson("과테말라 안티구아 SHB 워시드 중강배전 200g, 2개", true, 200, 2, 32000), orderJson("에티오피아 시다모 74158…", true, null, 1, 27440),
    orderJson("케냐 AA", true, 200, 1, 19000), orderJson("하리오 V60 필터 100매", false, null, 1, 6500), orderJson("에티오피아 하메쇼 가라 솔레 에이미 PG1페이쉘 압도쉬 74158 허니", true, 220, 1, 23000),
)
class OrderNet : Net {
    val sent = mutableListOf<JSONObject>(); var fail: NetError? = null; var wait: CompletableDeferred<Unit>? = null
    override suspend fun call(path: String, body: JSONObject?, beta: Boolean): JSONObject {
        assertEquals("/bean-orders", path); assertTrue(beta); sent += body!!; wait?.await(); fail?.let { throw it }
        return JSONObject().put("items", JSONArray(if (sent.size == 1) ORDERS else ORDERS.take(1))).put("left", 9)
    }
}
fun cap(w: Int, h: Int): Cap = Cap(createBitmap(w, h).also { b -> val c = Canvas(b); c.drawColor(Color.WHITE); val p = Paint().apply { color = Color.BLACK; textSize = 40f }; for (y in 80 until h step 160) c.drawText("에티오피아 예가체프 200g  23,000원 $y", 30f, y.toFloat(), p) })

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
class OrderTest {
    private val app get() = ApplicationProvider.getApplicationContext<PourApp>()
    private fun until(ok: () -> Boolean) { repeat(600) { Shadows.shadowOf(Looper.getMainLooper()).idle(); if (ok()) return; Thread.sleep(10) }; fail("기다려도 안 됨") }

    @Test fun items() {
        val l = orderItems(ORDERS, listOf(Bean("k", "케냐 aa")))
        assertEquals(listOf(true, true, true, false, false, false), l.map { it.on }); assertEquals("과테말라 안티구아 SHB 워시드 중강배전", l[1].name); assertEquals("200g × 2 = 400g · 32,000원", l[1].line); assertEquals("중강", l[1].level); assertEquals("에티오피아", l[0].origin)
        assertEquals("에티오피아 시다모 74158", l[2].name); assertTrue(l[2].need); assertTrue("이미" in l[3].why && "원두가 아닌" in l[4].why && "같은 것" in l[5].why)
        val b = orderBeans(l, 1000); assertEquals("무게를 모르면 안 만듦", 2, b.size); assertEquals(400.0, b[1].left, 0.0); assertEquals(80.0, b[1].perG!!, 0.0); assertNull(b[0].roast); assertNotEquals(b[0].id, b[1].id)
        for ((a, c) in listOf("키헤이 6주년 블렌드(150g, 필터추천)" to "키헤이 6주년 블렌드(필터추천)", "콜롬비아 (200g) 워시드" to "콜롬비아 워시드", "케냐 AA (내추럴, 200g)" to "케냐 AA (내추럴)", "브라질, 200g, 1개" to "브라질", "예가체프 G1/200g" to "예가체프 G1")) assertEquals(c, orderItems(listOf(orderJson(a, true, null, 1, null)), emptyList())[0].name)
        assertTrue(orderItems(listOf(orderJson("", true, 1, 0, -5)), emptyList()).isEmpty()); orderItems(listOf(orderJson("이상한 값", true, 999999, 900, -5)), emptyList())[0].let { assertEquals(0, it.g); assertEquals(1, it.count); assertEquals(0, it.paid) }
    }

    @Test fun undatedBeans() {
        val t = today0(); val a = Bean("a", "날짜 없음", left = 100.0, total = 100.0); val b = Bean("b", "오래됨", roast = t - 90 * 86_400_000L, left = 10.0, total = 100.0); val c = Bean("c", "냉동", roast = t, left = 10.0, total = 10.0, frozenAt = t)
        assertEquals(listOf("b", "a", "c"), listOf(c, a, b).byReady().map { it.id }); assertEquals(listOf(a), listOf(a, b, c).undated()); assertEquals("날짜 없음", a.days()); assertEquals("냉동 중", a.freeze(true).days()); assertTrue(a.copy(left = 0.0).undatedNone())
        val d = BeanDraft(a); assertNull("비워 둔 채로 고침", d.missing); d.name = "새 이름"; assertEquals("새 이름", d.build()!!.name); assertNull(d.build()!!.roast); assertEquals(St.READY, a.status())
        assertTrue("새로 직접 등록할 때는 그대로 필수", BeanDraft(null).missing != null)
    }
    private fun Bean.undatedNone() = listOf(this).undated().isEmpty()

    @Test fun parts() {
        val c = cap(1080, 5200); fun size(s: String) = Base64.decode(s, Base64.NO_WRAP).let { BitmapFactory.decodeByteArray(it, 0, it.size) }.let { it.width to it.height }
        val all = cutParts(c.full, 0f, 1f); assertTrue(all.size > 3); all.forEach { assertEquals(1400 to 1500, size(it)) }
        assertEquals(1400 to 674, size(cutParts(c.full, .4f, .5f).single())); assertEquals("작은 캡처는 두 배", 1200 to 800, size(cutParts(cap(600, 400).full, 0f, 1f).single()))
        assertTrue("길면 까닭을 말함", "길어요" in runCatching { cutParts(cap(1080, 9000).full, 0f, 1f) }.exceptionOrNull()!!.message!!)
        c.cut(true, .99f); c.cut(false, .1f); assertTrue(c.top <= .92f && c.end - c.top >= .079f)
    }

    @Test fun flow() {
        val net = OrderNet(); app.net = net; val sh = ShelfViewModel(app); until { sh.shelf.ready.value }; val d = sh.order; sh.form(); val form = sh.sheet
        d.show(listOf(cap(600, 400), cap(500, 400))); assertNull(sh.sheet); d.back(); assertNull(d.at); assertEquals("뒤로가면 등록 창으로", form, sh.sheet)
        d.show(listOf(cap(600, 400), cap(500, 400))); net.fail = NetError("오늘은 사진 읽기를 다 썼어요", "limit"); d.read(); until { d.at == OrderDesk.At.CUT }; assertEquals("오늘은 사진 읽기를 다 썼어요", d.error)
        net.fail = null; val gate = CompletableDeferred<Unit>(); net.wait = gate; d.read(); until { net.sent.size == 2 }; d.back(); gate.complete(Unit); repeat(20) { Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }; assertEquals("그만둔 뒤 늦은 답은 버림", OrderDesk.At.CUT, d.at)
        net.wait = null; net.sent.clear(); d.read(); until { d.at == OrderDesk.At.LIST }; assertEquals(2, net.sent.size); assertTrue(net.sent[0].getString("device").length > 8); assertEquals(net.sent[0].getString("device"), net.sent[1].getString("device")); assertEquals(7, d.items.size); assertEquals(1, d.lack)
        d.save(); assertEquals("무게가 없으면 등록 안 됨", OrderDesk.At.LIST, d.at); d.put(2, false) { it.copy(g = 200) }; d.put(0, true) { it.copy(roaster = "언덕") }; assertEquals(d.chosen.size, d.items.count { it.roaster == "언덕" })
        d.back(); assertEquals("한 번은 물어봄", OrderDesk.At.LIST, d.at)
        val n = d.chosen.size; val before = sh.shelf.beans.value.size; d.save(); assertNull(d.at); assertEquals(before + n, sh.shelf.beans.value.size); assertEquals(n, sh.shelf.beans.value.undated().size)
        val ids = sh.shelf.beans.value.undated().map { it.id }; d.date(ids, today0()); assertTrue(sh.shelf.beans.value.undated().isEmpty()); assertFalse(sh.shelf.beans.value.any { it.id in ids && it.roast == null })
    }

    /** 진짜 캡처를 앱이 보내는 모양 그대로 꺼내 봄 (캡처는 저장소에 두지 않음) */
    @Test fun realCaptures() {
        val dir = File(System.getenv("ORDER_CAPS") ?: return); val out = JSONArray()
        dir.listFiles()!!.filter { it.extension != "json" }.sorted().forEach { f -> out.put(JSONArray(cutParts(BitmapFactory.decodeFile(f.path), 0f, 1f))) }; File(dir, "parts.json").writeText(out.toString())
    }
}
