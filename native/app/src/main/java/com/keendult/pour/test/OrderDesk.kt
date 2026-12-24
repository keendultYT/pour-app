package com.keendult.pour.test

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.keendult.pour.test.data.BETA
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.NetError
import com.keendult.pour.test.data.OrderItem
import com.keendult.pour.test.data.orderBeans
import com.keendult.pour.test.data.orderItems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 고른 캡처 한 장. [top]~[end]만 보냄 (0~1) */
class Cap(val full: Bitmap, val view: Bitmap = if (full.height > 2400) full.scale(max(1, (full.width * 2400f / full.height).toInt()), 2400) else full) {
    var top by mutableFloatStateOf(0f); private set
    var end by mutableFloatStateOf(1f); private set
    fun cut(upper: Boolean, v: Float) { if (upper) top = v.coerceIn(0f, end - LEAST) else end = v.coerceIn(top + LEAST, 1f) }
    private companion object { const val LEAST = .08f }
}

/** 작은 창에서 고르는 것 */
sealed interface OrderAsk {
    data class Grams(val i: Int) : OrderAsk
    data class Roaster(val i: Int) : OrderAsk
    data class Roast(val i: Int) : OrderAsk
    data class Level(val i: Int) : OrderAsk
    data class Fix(val i: Int) : OrderAsk
    /** 등록해 둔 원두의 로스팅 날짜. null이면 날짜 없는 원두를 골라 한꺼번에 */
    data class Dates(val bean: String?) : OrderAsk
}

/** 구매내역 캡처로 원두 여러 가지 등록. 시안 mock/order-capture, 웹 4.28 OD */
class OrderDesk(private val pour: PourApp, private val scope: CoroutineScope, private val sheets: (Sheet?) -> Sheet?, private val done: (List<Bean>) -> Unit) {
    enum class At { CUT, READ, LIST }

    var at by mutableStateOf<At?>(null); private set
    var caps by mutableStateOf<List<Cap>>(emptyList()); private set
    var page by mutableIntStateOf(0)
    var items by mutableStateOf<List<OrderItem>>(emptyList()); private set
    var error by mutableStateOf(""); private set
    var ask by mutableStateOf<OrderAsk?>(null)
    val chosen get() = items.filter { it.on }
    val lack get() = chosen.count { it.g == 0 }
    private var job: Job? = null
    private var form: Sheet? = null
    private var armed = 0L
    private val prefs = pour.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE)
    /** 하루 횟수를 세는 데만 쓰는 무작위 번호 */
    private val device by lazy { prefs.getString("photoDevice", null) ?: UUID.randomUUID().toString().also { prefs.edit { putString("photoDevice", it) } } }

    fun open(l: List<Uri>) {
        if (l.isEmpty()) return
        scope.launch {
            val got = withContext(Dispatchers.IO) { l.take(MOST).mapNotNull(::load) }
            if (got.isEmpty()) { pour.scale.say("이 사진은 열 수 없어요"); return@launch }
            if (l.size > MOST) pour.scale.say("한 번에 다섯 장까지 읽어요")
            show(got)
        }
    }
    internal fun show(l: List<Cap>) { form = sheets(null); caps = l; page = 0; items = emptyList(); error = ""; at = At.CUT }
    private fun load(u: Uri): Cap? = try {
        Cap(ImageDecoder.decodeBitmap(ImageDecoder.createSource(pour.contentResolver, u)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; d.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
            val k = min(1f, WIDE / info.size.width.toFloat()); if (k < 1) d.setTargetSize(WIDE, max(1, (info.size.height * k).roundToInt()))
        })
    } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }

    fun close() { job?.cancel(); job = null; at = null; ask = null; caps = emptyList(); items = emptyList(); error = ""; form = null }
    fun back() {
        when (at) {
            At.READ -> { job?.cancel(); job = null; at = At.CUT }
            At.LIST -> { val now = android.os.SystemClock.elapsedRealtime(); if (armed > 0 && now - armed < 2500) { armed = 0; items = emptyList(); at = At.CUT } else { armed = now; pour.scale.say("한 번 더 누르면 읽은 목록을 버려요") } }
            At.CUT -> { val f = form; close(); sheets(f) }
            null -> {}
        }
    }

    fun read() {
        if (at != At.CUT) return
        error = ""; at = At.READ; val l = caps
        job = scope.launch {
            val r = try {
                val all = withContext(Dispatchers.Default) { l.map { cutParts(it.full, it.top, it.end) } }
                val out = ArrayList<JSONObject>()
                for (p in all) {
                    val o = pour.net.call("/bean-orders", JSONObject().put("images", JSONArray(p)).put("device", device), BETA); ensureActive()
                    val a = o.optJSONArray("items") ?: throw NetError("캡처를 읽지 못했어요. 잠시 뒤 다시 해 주세요", "server")
                    for (i in 0 until a.length()) a.optJSONObject(i)?.let(out::add)
                }
                orderItems(out, pour.shelf.beans.value).ifEmpty { throw NetError("캡처에서 상품을 찾지 못했어요. 상품 이름과 가격이 보이는 캡처인지 확인해 주세요", "none") }
            } catch (e: NetError) { ensureActive(); error = e.message.orEmpty(); at = At.CUT; return@launch }
            items = r; armed = 0; at = At.LIST
        }
    }

    // ---------- 고르기 ----------
    fun flip(i: Int) = edit(i) { it.copy(on = !it.on) }
    fun edit(i: Int, f: (OrderItem) -> OrderItem) { items = items.mapIndexed { j, x -> if (j == i) f(x) else x } }
    /** [all]이면 고른 원두 모두에 */
    fun put(i: Int, all: Boolean, f: (OrderItem) -> OrderItem) { items = items.mapIndexed { j, x -> if (j == i || all && x.on) f(x) else x }; ask = null }
    fun save() {
        if (lack > 0) return
        val l = orderBeans(items, System.currentTimeMillis()); if (l.isEmpty()) return
        l.reversed().forEach(pour.shelf::put); close(); pour.scale.say("원두 ${l.size}가지를 등록했어요"); done(l)
    }
    /** 등록해 둔 원두에 로스팅 날짜 적기 */
    fun date(ids: Collection<String>, t: Long) { ids.forEach { id -> pour.shelf.edit(id) { it.copy(roast = t) } }; pour.scale.say(if (ids.size > 1) "원두 ${ids.size}가지에 날짜를 적었어요" else "로스팅 날짜를 적었어요") }

    companion object { const val MOST = 5 }
}

private const val WIDE = 1400
private const val TALL = 1500
private const val LAP = 170
private const val PARTS = 6
/** 남긴 부분만 JPEG로. 긴 캡처는 조금씩 겹치게 나누고, 작은 캡처는 두 배까지 키움 (작은 글자가 뭉개지지 않게) */
internal fun cutParts(b: Bitmap, top: Float, end: Float): List<String> {
    val y0 = b.height * top; val sh = b.height * (end - top); val k = min(2f, WIDE.toFloat() / b.width)
    val w = max(1, (b.width * k).roundToInt()); val h = max(1, (sh * k).roundToInt()); val n = if (h <= TALL) 1 else ceil((h - LAP) / (TALL - LAP).toDouble()).toInt()
    if (n > PARTS) throw NetError("캡처가 너무 길어요. 위아래를 잘라 주세요", "long")
    val ph = min(h, TALL); val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    return List(n) { i ->
        val t = if (n == 1) 0 else (i * (h - TALL) / (n - 1.0)).roundToInt(); val a = y0 + t / k
        val o = createBitmap(w, ph); Canvas(o).apply { drawColor(Color.WHITE); drawBitmap(b, Rect(0, a.roundToInt(), b.width, min(b.height, (a + ph / k).roundToInt())), RectF(0f, 0f, w.toFloat(), ph.toFloat()), paint) }
        val out = ByteArrayOutputStream(); o.compress(Bitmap.CompressFormat.JPEG, 82, out); o.recycle(); Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
