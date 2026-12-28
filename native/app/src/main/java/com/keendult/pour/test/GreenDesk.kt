package com.keendult.pour.test

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.keendult.pour.test.ailink.AiFail
import com.keendult.pour.test.data.Glimpse
import com.keendult.pour.test.data.GreenBean
import com.keendult.pour.test.data.GreenBook
import com.keendult.pour.test.data.cupWord
import com.keendult.pour.test.data.of
import com.keendult.pour.test.data.roastDay
import com.keendult.pour.test.roasting.RoastAlert
import kotlinx.coroutines.flow.collectLatest
import com.keendult.pour.test.data.ROAST_TASTES
import com.keendult.pour.test.data.Roast
import com.keendult.pour.test.data.glimpseLines
import com.keendult.pour.test.data.greenClean
import com.keendult.pour.test.data.greenText
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.r1
import com.keendult.pour.test.roasting.CupAlert
import com.keendult.pour.test.roasting.shelve
import com.keendult.pour.test.roasting.tasted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale
import kotlin.math.max

/** 등록·수정 중인 생두 */
class GreenDraft(val old: GreenBean?) {
    var paste by mutableStateOf(""); var note by mutableStateOf("")
    var name by mutableStateOf(old?.name.orEmpty()); var process by mutableStateOf(old?.process.orEmpty()); var region by mutableStateOf(old?.region.orEmpty()); var variety by mutableStateOf(old?.variety.orEmpty())
    var alt by mutableStateOf(old?.alt.orEmpty()); var density by mutableStateOf(old?.density?.n().orEmpty()); var moisture by mutableStateOf(old?.moisture?.n().orEmpty()); var harvest by mutableStateOf(old?.harvest.orEmpty())
    var notes by mutableStateOf(old?.notes.orEmpty()); var stock by mutableStateOf(old?.stock?.n().orEmpty()); var price by mutableStateOf(old?.price?.n().orEmpty()); var photo by mutableStateOf(old?.photo)

    /** 판매 글에서 찾은 것만 채움 */
    fun fill(s: String): Boolean {
        paste = s; val t = greenText(s); if (t.empty) return false
        fun put(v: String, f: (String) -> Unit) { if (v.isNotEmpty()) f(v) }
        put(t.name) { name = it }; put(t.process) { process = it }; put(t.region) { region = it }; put(t.variety) { variety = it }; put(t.alt) { alt = it }; put(t.harvest) { harvest = it }; put(t.notes) { notes = it }
        t.density?.let { density = "$it" }; t.moisture?.let { moisture = it.n() }; t.stock?.let { stock = it.n() }; t.price?.let { price = "$it" }
        return true
    }
    private fun v(s: String) = s.replace(",", "").toDoubleOrNull()
    val wrong get() = when {
        greenClean(name).isEmpty() -> "이름을 적어 주세요"
        stock.isNotBlank() && v(stock).let { it == null || it !in 0.0..100000.0 } -> "양은 0~100,000g 사이로 적어 주세요"
        density.isNotBlank() && v(density).let { it == null || it !in 500.0..950.0 } -> "밀도는 500~950g/L 사이로 적어 주세요"
        moisture.isNotBlank() && v(moisture).let { it == null || it !in 5.0..18.0 } -> "수분은 5~18% 사이로 적어 주세요"
        price.isNotBlank() && v(price).let { it == null || it !in 0.0..10_000_000.0 } -> "1kg 가격을 다시 확인해 주세요"
        else -> null
    }
    fun build(now: Long = System.currentTimeMillis()): JSONObject? {
        if (wrong != null) return null
        val o = old?.let { JSONObject(it.o.toString()) } ?: JSONObject().put("id", now).put("roasts", org.json.JSONArray())
        for ((k, s, most) in listOf(Triple("name", name, 40), Triple("process", process, 20), Triple("region", region, 50), Triple("variety", variety, 40), Triple("alt", alt, 20), Triple("harvest", harvest, 20), Triple("notes", notes, 100))) greenClean(s).take(most).let { if (it.isEmpty()) o.remove(k) else o.put(k, it) }
        for ((k, s) in listOf("density" to density, "moisture" to moisture, "stock" to stock, "price" to price)) v(s).let { if (it == null) o.remove(k) else if (it % 1.0 == 0.0) o.put(k, it.toLong()) else o.put(k, it) }
        if (photo == null) o.remove("photo") else o.put("photo", photo)
        return o
    }
}

/** 생두와 로스팅 기록의 화면이 하는 일 */
class GreenDesk(private val pour: PourApp, private val scope: CoroutineScope, private val shrink: suspend (Uri) -> String?) {
    val green = pour.green
    var draft by mutableStateOf<GreenDraft?>(null)
    /** 읽고 있는 캡처와 찾은 글자 자리 */
    var shot by mutableStateOf<Bitmap?>(null); private set
    var hits by mutableStateOf<List<Glimpse>>(emptyList()); private set
    /** 리뷰를 받는 중인 기록 */
    var busy by mutableStateOf<String?>(null); private set
    var error by mutableStateOf<Pair<String, String>?>(null); private set
    /** 연결해 둔 AI가 있는지 */
    var ai by mutableStateOf(false); private set
    /** '다음 볶을 날' 창 */
    var day by mutableStateOf(false)
    /** 내린 잔을 볼 원두 */
    var cups by mutableStateOf<String?>(null)
    private var job: Job? = null
    private fun say(s: String) = pour.scale.say(s)

    fun form(b: GreenBean? = null) { draft = GreenDraft(b) }
    fun save(d: GreenDraft): String? { val o = d.build() ?: return null; green.put(o); draft = null; say(if (d.old == null) "생두를 등록했어요" else "생두를 고쳤어요"); return o.optString("id") }
    fun remove(b: GreenBean) { green.book.value.roastsOf(b.id).forEach { CupAlert.cancel(pour, it.id) }; green.remove(b.id); say("생두를 지웠어요") }
    fun stock(b: GreenBean, v: Double) = green.put(JSONObject(b.o.toString()).put("stock", r1(v)))
    /** 글자 읽기를 미리 준비 */
    fun wakeEyes() = pour.eyes.wake()
    fun photo(d: GreenDraft, u: Uri) = scope.launch { shrink(u)?.let { d.photo = it } }

    /** 판매 페이지 캡처: 폰에서 글자를 읽어 칸을 채움. 사진은 밖으로 보내지 않음 */
    fun capture(l: List<Uri>) {
        if (l.isEmpty()) return; stop()
        job = scope.launch {
            val lines = ArrayList<String>(); var seen = false
            for (u in l) {
                val b = try { withContext(Dispatchers.IO) { ImageDecoder.decodeBitmap(ImageDecoder.createSource(pour.contentResolver, u)) { d, info, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = 4000f / max(info.size.width, info.size.height); if (k < 1) d.setTargetSize(max(1, (info.size.width * k).toInt()), max(1, (info.size.height * k).toInt())) } } } catch (e: CancellationException) { throw e } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
                if (b == null) { say("이 사진은 열 수 없어요"); continue }
                hits = emptyList(); shot = b
                read(b)?.let { seen = true; hits = it; lines += glimpseLines(it) }
            }
            if (shot != null) done(lines.joinToString("\n"), seen)
            job = null
        }
    }
    internal fun done(text: String, seen: Boolean) {
        shot = null; hits = emptyList(); val d = GreenDraft(null); val got = d.fill(text); if (!got) d.paste = ""
        d.note = if (!seen) "글자를 읽지 못했어요. 처음이면 폰이 글자 읽기를 준비하는 중일 수 있어요. 잠시 뒤 다시 하거나 직접 적어 주세요." else if (!got) "생두 정보를 찾지 못했어요. 직접 적어 주세요." else "캡처에서 읽은 내용이에요. 맞는지 확인해 주세요."
        draft = d
    }
    private suspend fun read(b: Bitmap) = try { withTimeout(30_000) { pour.eyes.read(b) } } catch (_: TimeoutCancellationException) { null } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    fun stop() { job?.cancel(); job = null; shot = null; hits = emptyList() }

    // ---------- 로스팅 기록 ----------
    /** 볶은 뒤 무게. null이면 지움 */
    fun out(r: Roast, v: Double?) {
        val g = green.book.value.plan(r.plan)?.g; val x = v?.let(::r1)?.takeIf { it > 0 }
        if (x != null && g != null && x > g) { say("넣은 생두보다 무거워요. 다시 확인해 주세요"); return }
        green.edit(r.id) { if (x == null) remove("out") else put("out", x) }
        if (x != null && r.shelf?.let(pour.shelf::bean) != null) shelve(r.id)
    }
    /** 연결된 저울에 지금 올린 무게 */
    val onScale get() = pour.scale.let { if (it.live && it.isConnected) it.raw else null }
    /** 볶은 원두를 '내 원두'에. 이미 있으면 무게만 고침 */
    fun shelve(id: String) {
        val b = green.book.value; val r = b.roast(id) ?: return; val g = b.bean(r.bean); val p = b.plan(r.plan)
        val o = JSONObject().put("id", r.id).put("name", listOf(g?.name ?: "볶은 원두", p?.let { "${it.no}번" }.orEmpty()).joinToString(" ").trim()).put("region", g?.region.orEmpty()).put("variety", g?.variety.orEmpty()).put("process", g?.process.orEmpty()).put("notes", g?.notes.orEmpty())
            .put("level", p?.level.orEmpty()).put("at", r.at).put("g", r.out ?: 0.0)
        val at = shelve(pour.shelf, o.toString()); if (r.shelf != at) green.edit(r.id) { put("shelf", at) }
    }
    fun taste(r: Roast, i: Int) { green.edit(r.id) { put("taste", i) }; CupAlert.cancel(pour, r.id) }
    fun memo(id: String, s: String) = green.edit(id) { put("memo", s) }
    fun drop(r: Roast) { CupAlert.cancel(pour, r.id); green.removeRoast(r.id); say("로스팅 기록을 지웠어요") }
    fun base(plan: String) { green.setBase(plan); say("기준 계획으로 정했어요") }

    init {
        // 남은 원두나 볶은 기록이 바뀌면 알릴 날도 다시 셈
        scope.launch { kotlinx.coroutines.flow.combine(green.book, pour.shelf.beans, pour.records.list) { k, b, r -> Triple(k, b, r) }.collectLatest { (k, b, r) ->
            kotlinx.coroutines.delay(1500); if (green.ready.value && pour.shelf.ready.value) replan(k, b, r)
        } }
    }
    private suspend fun replan(k: GreenBook, b: List<com.keendult.pour.test.data.Bean>, r: List<com.keendult.pour.test.data.Record>) { if (!RoastAlert.wanted(pour)) return; val d = withContext(Dispatchers.Default) { roastDay(k, b, r) }; RoastAlert.plan(pour, d, k.lastReal()?.id) }
    fun alarm(on: Boolean) { RoastAlert.want(pour, on); if (on) scope.launch { replan(green.book.value, pour.shelf.beans.value, pour.records.list.value) } }

    fun wake() { scope.launch { ai = withContext(Dispatchers.IO) { pour.myAi.read() } != null } }
    fun review(id: String) {
        if (busy != null) return; busy = id; error = null
        scope.launch {
            try {
                val a = withContext(Dispatchers.IO) { pour.myAi.read() } ?: throw AiFail("연결된 AI가 없어요"); val facts = facts(id) ?: return@launch
                val t = pour.caller.ask(a, COACH, facts).replace(Regex("[*#`]"), "").trim().take(900)
                if (t.isEmpty()) throw AiFail("답이 비어 있어요. 다시 눌러 주세요")
                green.edit(id) { put("review", t).put("reviewBy", a.kind.who) }
            } catch (e: AiFail) { error = id to e.message.orEmpty() } finally { busy = null }
        }
    }
    /** AI에게 보내는 기록 (웹 real.js의 facts와 같은 글) */
    internal suspend fun facts(id: String): String? {
        val b = green.book.value; val r = b.roast(id) ?: return null; val g = b.bean(r.bean); val s = r.sum
        val cup = r.shelf?.let { x -> pour.backup.load(); pour.backup.book { tasted(it, setOf(x)) }.optJSONObject(x) }
        return listOf(
            "생두: ${g?.name ?: "모름"}, ${g?.process.orEmpty().ifEmpty { "가공 모름" }}", "목표: ${s?.name.orEmpty()}, ${b.plan(r.plan)?.g?.n() ?: "?"}g",
            if (s == null) "계획: 모름" else "계획: 150도 ${mmss(s.y)}, 크랙 ${mmss(s.fc)}, 모두 ${mmss(s.all)}, 크랙 뒤 +${f1(s.rise)}도",
            "실제: 150도 ${if (r.y > 0) mmss(r.y) else "모름"}, 크랙 ${r.crack?.let { "${mmss(it)} ${f1(r.crackBt)}도" + if (r.byHand) " (사람이 표시)" else " (온도로 짐작)" } ?: "없음"}, 배출 ${mmss(r.end)} ${f1(r.endBt)}도, DTR ${r.dtr?.let(::f1) ?: "모름"}%",
            "볶은 뒤: ${r.out?.let { it.n() + "g" } ?: "모름"}", "맛: ${r.taste?.let(ROAST_TASTES::getOrNull) ?: "아직 맛보지 않음"}${cup?.let { ", 커핑 $it" }.orEmpty()}", "내려 마신 잔: ${r.shelf?.let { cupWord(pour.records.list.value.of(it)).line }.orEmpty().ifEmpty { "없음" }}", "메모: ${r.memo.ifEmpty { "없음" }}",
            "기록(초, 원두 온도, ROR, 화력, 팬): " + r.rows.filterIndexed { i, _ -> i % 8 == 0 }.joinToString("; ") { "${it.t} ${f1(it.bt)} ${f1(it.ror)} ${it.heat} ${it.fan}" },
        ).joinToString("\n")
    }
    private companion object { const val COACH = "당신은 커피 로스팅 코치입니다. 아래는 열풍 로스터 Buu 4.0으로 볶은 실제 기록입니다. 한국어 존댓말로 짧은 문장 네 줄 이내로 답하세요. 잘된 점 하나, 아쉬운 점 하나, 다음에 바꿀 것 하나만 말하고, 기록에 없는 것은 지어내지 마세요. 마크다운 기호를 쓰지 마세요." }
}

fun mmss(s: Int) = "%d:%02d".format(Locale.US, s / 60, s % 60)
fun f1(v: Double) = "%.1f".format(Locale.US, v)
