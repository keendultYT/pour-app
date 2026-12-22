package com.keendult.pour.test

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect as IntRect
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.Grind
import com.keendult.pour.test.data.Measured
import com.keendult.pour.test.data.grindsFrom
import com.keendult.pour.test.data.merge
import com.keendult.pour.test.data.oddOne
import com.keendult.pour.test.data.together
import com.keendult.pour.test.grind.BitmapPic
import com.keendult.pour.test.grind.Grain
import com.keendult.pour.test.grind.GrindCore
import com.keendult.pour.test.grind.GrindFail
import com.keendult.pour.test.grind.GrindStats
import com.keendult.pour.test.grind.Method
import com.keendult.pour.test.grind.Reader
import com.keendult.pour.test.grind.Reading
import com.keendult.pour.test.grind.openPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.hypot

/** 읽은 사진과 손으로 고른 것. [flip] = 저절로 정해진 것과 반대로 한 가루 번호 */
class Work(val r: Reading, val pic: Bitmap, val flip: Set<Int> = emptySet()) {
    fun out(i: Int) = r.found.grains[i].let { g -> g.edge || (g.flags != 0) != (i in flip) }
    val d: DoubleArray = r.found.grains.indices.filter { !out(it) }.map { r.found.grains[it].dUm }.toDoubleArray()
    val stats: GrindStats = GrindCore.stats(d)
    /** 고를 때마다 새로 감싸 화면이 다시 그려지게 함 */
    val image: ImageBitmap = pic.asImageBitmap()
}
data class Meta(val grinder: String = "", val setting: String = "", val bean: String = "", val beanId: String? = null, val note: String = "")
data class Print(val scale: Double, val ts: Long)
enum class GrindView { MEASURE, RECORDS, MILL }

class GrindViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)

    var view by mutableStateOf(GrindView.MEASURE)
    var method by mutableStateOf(if (prefs.getString("grindBy", null) == Method.COASTER.key) Method.COASTER else Method.SHEET); private set
    /** 등록한 인쇄 크기 */
    var print by mutableStateOf<Print?>(null); private set
    var ready by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var fail by mutableStateOf<GrindFail?>(null)
    var work by mutableStateOf<Work?>(null); private set
    /** 방금 카드로 등록함 */
    var registered by mutableStateOf<Double?>(null)
    var meta by mutableStateOf(Meta())
    /** 방금 저장한 같은 분쇄도의 장들 */
    var done by mutableStateOf<List<Grind>>(emptyList()); private set
    var sheet by mutableStateOf<String?>(null); private set
    var from by mutableStateOf<Rect?>(null); private set
    // 기록
    var only by mutableStateOf("")
    var picked by mutableStateOf<Set<String>>(emptySet())
    var compare by mutableStateOf<List<String>>(emptyList())
    // 그라인더
    var mill by mutableStateOf<String?>(null)
    var target by mutableIntStateOf(1000); private set
    private var job: Job? = null
    private var turn: Any? = null

    val full get() = work != null || registered != null || done.isNotEmpty() || compare.isNotEmpty()

    init { viewModelScope.launch { pour.backup.load(); pour.backup.rev.collect { load() } } }

    private suspend fun load() {
        val (l, p) = withContext(Dispatchers.Default) { pour.backup.book { o -> grindsFrom(o.optJSONArray("grindscope")) to o.optJSONObject("sheetCal")?.let { c -> Print(c.optDouble("scale"), c.optLong("ts")).takeIf { it.scale > .85 && it.scale < 1.15 } } } }
        Measured.all = l; print = p; ready = true
        val ids = l.map { it.id }.toSet(); picked = picked.filter { it in ids }.toSet(); compare = compare.filter { it in ids }
        done = done.mapNotNull { d -> l.find { it.id == d.id } }
    }

    fun show(s: String, at: Rect? = null) { from = at; sheet = s }
    fun close() { sheet = null }
    fun by(m: Method) { method = m; fail = null; prefs.edit().putString("grindBy", m.key).apply() }
    fun aim(v: Int) { target = v.coerceIn(200, 2000) }
    fun pick(id: String) { picked = if (id in picked) picked - id else if (picked.size < 5) picked + id else picked.also { pour.scale.say("다섯 개까지 비교할 수 있어요") } }

    // ---------- 사진 ----------
    private fun out() = File(pour.cacheDir, "out").apply { mkdirs() }
    private val shot get() = File(out(), "grind.jpg")
    fun shotUri(): Uri = uri(shot)
    private fun uri(f: File): Uri = FileProvider.getUriForFile(pour, pour.packageName + ".files", f)
    fun shot(ok: Boolean) { if (ok) open(shotUri()) else shot.delete() }

    fun open(uri: Uri) {
        job?.cancel(); val me = Any(); turn = me; busy = true; fail = null; done = emptyList()
        val m = method; val cal = print?.scale
        job = viewModelScope.launch {
            try {
                val (r, b) = withContext(Dispatchers.Default) { val (p, small) = openPhoto(pour.contentResolver, uri); val r = Reader.read(BitmapPic(p), m, cal, small); p.recycle(); r to painted(r) }
                val card = r.card
                if (card != null) keep(card, cal)
                if (r.empty) { if (card != null) registered = card else throw GrindFail("가루가 거의 안 보여요", if (m == Method.SHEET && cal == null) "인쇄 크기를 등록하려면 카드 자리에 카드를 놓고 시트 전체를, 가루를 재려면 네모 안에 가루를 펴고 찍어 주세요." else "가루를 한 꼬집 얇게 펴고 다시 찍어 주세요.") }
                else { prefill(); work = Work(r, b) }
            } catch (e: CancellationException) { throw e }
            catch (e: GrindFail) { fail = e }
            catch (_: OutOfMemoryError) { fail = GrindFail("사진이 너무 커요", "카메라 설정에서 사진 크기를 줄이고 다시 찍어 주세요.") }
            catch (_: Exception) { fail = GrindFail("사진을 열지 못했어요", "다른 사진을 고르거나 다시 찍어 주세요.") }
            finally { shot.delete(); if (turn === me) busy = false }
        }
    }
    private suspend fun keep(card: Double, before: Double?) {
        print = Print(card, System.currentTimeMillis())
        pour.backup.edit { it.put("sheetCal", JSONObject().put("scale", card).put("ts", System.currentTimeMillis())) }
        if (before != null && kotlin.math.abs(card / before - 1) > .005) pour.scale.say("인쇄 크기를 ${pct(before)}에서 ${pct(card)}로 새로 등록했어요")
    }
    private fun prefill() { if (meta.grinder.isEmpty()) Measured.all.firstOrNull()?.let { l -> meta = Meta(l.grinder, l.setting, l.beans, l.beanId) } }

    // ---------- 붙은 가루 ----------
    private fun painted(r: Reading): Bitmap {
        val b = Bitmap.createBitmap(r.w, r.h, Bitmap.Config.ARGB_8888); b.setPixels(r.rgb, 0, r.w, 0, 0, r.w, r.h)
        r.found.grains.forEach { if (it.flags != 0) paint(b, r, it, true) }
        return b
    }
    private fun paint(b: Bitmap, r: Reading, g: Grain, out: Boolean) { for (q in g.pix) { val c = r.rgb[q]; b.setPixel(q % r.w, q / r.w, if (out) mix(c) else c) } }
    private fun mix(c: Int): Int {
        fun ch(s: Int, t: Int) = ((c shr s and 255) * .25 + t * .75).toInt() shl s
        return (255 shl 24) or ch(16, 240) or ch(8, 112) or ch(0, 16)
    }

    /** 사진의 그 자리에 있는(없으면 [near]픽셀 안에서 가장 가까운) 가루를 빼거나 넣음 */
    fun tap(x: Double, y: Double, near: Double) {
        val w = work ?: return; val r = w.r; val q = y.toInt() * r.w + x.toInt()
        val i = r.found.grains.indices.filter { !r.found.grains[it].edge }.map { i -> val g = r.found.grains[i]; i to (hypot(g.cx - x, g.cy - y) - hypot(1.0, kotlin.math.sqrt(g.n / Math.PI))) }.filter { it.second < near }
            .let { l -> l.firstOrNull { (i, _) -> q in r.found.grains[i].pix } ?: l.minByOrNull { it.second } }?.first ?: return
        val n = Work(r, w.pic, if (i in w.flip) w.flip - i else w.flip + i)
        if (n.d.isEmpty()) return
        paint(w.pic, r, r.found.grains[i], n.out(i)); work = n
    }

    // ---------- 저장 ----------
    fun save() {
        val w = work ?: return; if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val g = withContext(Dispatchers.Default) { record(w) }
                put(listOf(g)); work = null; sheet = null; done = together(Measured.all, Measured.all.firstOrNull { it.id == g.id } ?: g)
            } catch (e: CancellationException) { throw e } catch (_: Exception) { pour.scale.say("저장하지 못했어요 · 폰의 남은 공간을 확인해 주세요") } finally { busy = false }
        }
    }
    private fun record(w: Work): Grind {
        val r = w.r; val n = r.found.grains.size
        return Grind(JSONObject().apply {
            put("id", UUID.randomUUID().toString()); put("ts", System.currentTimeMillis()); put("grinder", meta.grinder); put("burr", Measured.all.firstOrNull { it.grinder == meta.grinder }?.burr.orEmpty()); put("setting", meta.setting)
            put("beans", meta.bean); put("beanId", meta.beanId.orEmpty()); put("note", meta.note); put("coasterMm", GrindCore.COASTER_MM.toInt()); put("umPerPx", Math.round(r.umPerPx * 100) / 100.0); put("method", r.method.key)
            if (r.method == Method.SHEET) { put("printScale", Math.round(r.scale * 1e4) / 1e4); put("scaleBy", JSONArray(r.scaleBy)); put("lineOk", Math.round((r.line ?: 0.0) * 100) / 100.0) }
            put("T", GrindCore.T); put("split", GrindCore.SPLIT); put("nTotal", n); put("nExcl", n - w.d.size)
            put("d", JSONArray().also { a -> w.d.forEach { a.put(Math.round(it * 10) / 10.0) } }); put("thumb", thumb(w))
        })
    }
    private fun thumb(w: Work): String {
        val k = 360.0 / maxOf(w.pic.width, w.pic.height); val s = Bitmap.createBitmap((w.pic.width * k).toInt(), (w.pic.height * k).toInt(), Bitmap.Config.ARGB_8888)
        Canvas(s).drawBitmap(w.pic, null, IntRect(0, 0, s.width, s.height), Paint(Paint.FILTER_BITMAP_FLAG))
        val o = ByteArrayOutputStream(); s.compress(Bitmap.CompressFormat.JPEG, 72, o); return "data:image/jpeg;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
    }
    /** 새 기록을 넣거나 같은 id를 바꿈 */
    private suspend fun put(l: List<Grind>) {
        pour.backup.edit { o -> val a = o.optJSONArray("grindscope") ?: JSONArray(); val ids = l.map { it.id }.toSet(); o.put("grindscope", JSONArray().also { n -> l.forEach { g -> n.put(g.raw) }; for (i in 0 until a.length()) a.optJSONObject(i)?.let { if (it.optString("id") !in ids) n.put(it) } }) }
        load()
    }
    val odd get() = oddOne(done)
    /** 모은 장을 하나로. [skip] = 빼고 합칠 장 */
    fun join(skip: Int? = null) { val l = done.filterIndexed { i, _ -> i != skip }; if (l.size < 2) return; viewModelScope.launch { put(listOf(merge(l, UUID.randomUUID().toString(), System.currentTimeMillis()))); leave(); view = GrindView.RECORDS; pour.scale.say("${l.size}장을 하나로 합쳤어요 · 원본도 남아 있어요") } }
    fun edit(g: Grind, f: (Grind) -> Grind) = viewModelScope.launch { put(listOf(f(g))) }
    fun delete(g: Grind) = viewModelScope.launch {
        pour.backup.edit { o -> val a = o.optJSONArray("grindscope") ?: JSONArray(); o.put("grindscope", JSONArray().also { n -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { if (it.optString("id") != g.id) n.put(it) } }) }
        load(); pour.scale.say("기록을 지웠어요")
    }
    /** 결과·등록·비교 화면에서 나가기 */
    fun leave() { work = null; registered = null; done = emptyList(); compare = emptyList(); sheet = null; meta = meta.copy(note = "") }

    // ---------- 시트 PDF ----------
    fun writeSheet(uri: Uri) = viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) { try { pour.contentResolver.openOutputStream(uri, "wt")!!.use { o -> pour.assets.open(SHEET_PDF).use { it.copyTo(o) } }; true } catch (_: Exception) { false } }
        sheet = null; pour.scale.say(if (ok) "시트를 저장했어요 · 실제 크기(100%)로 인쇄해 주세요" else "시트를 저장하지 못했어요")
    }
    fun shareSheet(): Uri = File(out(), SHEET_PDF).also { f -> pour.assets.open(SHEET_PDF).use { i -> f.outputStream().use { i.copyTo(it) } } }.let(::uri)
    companion object { const val SHEET_PDF = "pour-grind-sheet-A4.pdf" }
}
fun pct(v: Double) = "%.1f%%".format(java.util.Locale.US, v * 100)
