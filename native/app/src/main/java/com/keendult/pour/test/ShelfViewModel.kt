package com.keendult.pour.test

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.SAMPLE
import com.keendult.pour.test.data.sampleBean
import com.keendult.pour.test.data.showSample
import com.keendult.pour.test.data.LabelPrinter
import com.keendult.pour.test.data.LabelSpec
import com.keendult.pour.test.data.Mix
import com.keendult.pour.test.data.Pack
import com.keendult.pour.test.data.QrHit
import com.keendult.pour.test.data.Water
import com.keendult.pour.test.data.findPack
import com.keendult.pour.test.data.md
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.parseTitle
import com.keendult.pour.test.data.r1
import com.keendult.pour.test.data.tidyNotes
import com.keendult.pour.test.data.Art
import com.keendult.pour.test.data.Mm
import com.keendult.pour.test.data.doses
import com.keendult.pour.test.data.firstItems
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.keendult.pour.test.data.today0
import com.keendult.pour.test.scale.Portioner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** 원두 등록·수정 중인 값. 화면이 새로 만들어져도(접고 펴기) 남게 여기 둠 */
class BeanDraft(val old: Bean?) {
    var title by mutableStateOf("")
    var name by mutableStateOf(old?.name.orEmpty())
    var roaster by mutableStateOf(old?.roaster.orEmpty())
    var notes by mutableStateOf(old?.notes.orEmpty())
    var origin by mutableStateOf(old?.origin.orEmpty())
    var region by mutableStateOf(old?.region.orEmpty())
    var variety by mutableStateOf(old?.variety.orEmpty())
    var process by mutableStateOf(old?.process.orEmpty())
    var level by mutableStateOf(old?.level)
    var roast by mutableStateOf(old?.roast)
    var total by mutableStateOf((old?.total ?: 200.0).n())
    var price by mutableStateOf(old?.price?.toString().orEmpty())
    val won get() = price.filter(Char::isDigit).toIntOrNull()?.takeIf { it > 0 }
    var frozen by mutableStateOf(old?.frozenAt != null)
    var rest by mutableStateOf(old?.restSet?.toString().orEmpty())
    var photo by mutableStateOf(old?.photo)
    /** 로스터리 권장 레시피. [cardOff] = 지난번 것을 이어 쓰지 않음 */
    var card by mutableStateOf(old?.card); var cardOff by mutableStateOf(false)
    val grams get() = total.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 20000 }
    /** 날짜나 정도 없이 등록한 원두(구매내역·AI 제안)는 비운 채로도 고칠 수 있음 */
    val lax = old != null && (old.roast == null || old.level == null)
    val missing get() = when { lax && grams != null -> null; roast == null && level == null -> "로스팅 날짜와 정도를 골라 주세요"; roast == null -> "로스팅 날짜를 골라 주세요"; level == null -> "로스팅 정도를 골라 주세요"; grams == null -> "양을 적어 주세요"; else -> null }

    /** 상품명에서 찾은 것만 채움 */
    fun fill(s: String) {
        title = s; if (s.isBlank()) return
        val t = parseTitle(s); name = t.name
        t.roaster?.let { roaster = it }; t.origin?.let { origin = it }; t.region?.let { region = it }; t.variety?.let { variety = it }
        t.process?.let { process = it }; t.weight?.let { total = it.toString() }; if (level == null) level = t.level
    }

    fun build(now: Long = System.currentTimeMillis()): Bean? {
        if (missing != null) return null
        val g = r1(grams!!); val b = old ?: Bean("b" + now.toString(36), created = now, total = g, left = g)
        return b.copy(
            name = name.trim().ifEmpty { "${md(now)} 봉투" }, roaster = roaster.trim(), notes = tidyNotes(notes), origin = origin.trim(), region = region.trim(),
            variety = variety.trim(), process = process.trim(), level = level, roast = roast, photo = photo, card = card, price = won, priceG = if (won == b.price && g == b.total) b.priceG else if (won == null) 0.0 else g, restSet = rest.toIntOrNull()?.takeIf { it in 1..90 },
            total = g, left = if (g != b.total) max(0.0, r1(b.left + g - b.total)) else b.left,
        ).freeze(frozen, today0(now))
    }
}

/** 물 만들기·고치기 중인 값 */
class WaterDraft(val old: Water?, val tap: Boolean, first: String? = null) {
    var name by mutableStateOf(old?.name.orEmpty())
    var parts by mutableStateOf(old?.parts?.takeIf { it.isNotEmpty() } ?: if (tap) emptyList() else listOf((first ?: "sd") to 100.0))
    var cz by mutableStateOf(old?.cz.orEmpty())
    var filterAt by mutableStateOf(old?.filter?.at ?: today0())
    var filterDays by mutableStateOf((old?.filter?.days ?: 28).toString())
    fun water() = Water(old?.id.orEmpty(), name, tap, parts, cz, tap = old?.tap)

    /** 하나를 바꾸면 나머지가 줄어 늘 합 100% */
    fun setPart(i: Int, v: Double) {
        val rest = 100 - v; val so = parts.filterIndexed { j, _ -> j != i }.sumOf { it.second }
        var left = rest; val others = parts.indices.filter { it != i }
        val out = parts.map { it.second }.toMutableList(); out[i] = v
        others.forEachIndexed { q, j -> val g = if (q == others.lastIndex) left else Math.round(if (so > 0) rest * parts[j].second / so else rest / others.size).toDouble(); out[j] = g; left -= g }
        parts = parts.mapIndexed { j, p -> p.first to out[j] }
    }
    fun addPart(id: String) { parts = parts + (id to 0.0); setPart(parts.lastIndex, 20.0) }
    fun dropPart(i: Int) { parts = parts.filterIndexed { j, _ -> j != i }; if (parts.isNotEmpty()) setPart(0, 100 - parts.drop(1).sumOf { it.second }) }
}

/** 움직이는 사용 안내 */
enum class Guide(val title: String, val sub: String) { SCALE("저울 쓰는 법", "켜기부터 붓고 끝내기까지"), FOLLOW("한 단계씩 따라 내리기", "레시피북으로 계량부터 추출까지"), BOOK("저울 없이 내리기", "레시피를 책처럼 보면서 내려요"), DUAL("저울 두 대로 측정", "부은 물과 커피를 따로 측정해요"), PORTION("원두 소분하기", "한 번 쓸 만큼 나눠 담아요"), PRINT("라벨 프린터", "님봇을 연결해 라벨을 뽑아요"), CUP("커핑", "가루 담기부터 결과까지"), GRIND("입자 분석", "가루 크기를 측정해요") }

sealed interface Sheet {
    data class Setup(val bean: String, val kind: String, val each: Double, val count: Int) : Sheet
    /** 소분을 냉동으로 옮기거나([out] = false) 상온으로 꺼내기 */
    data class Move(val bean: String, val out: Boolean, val count: Int, val top: Boolean) : Sheet
    /** 라벨 인쇄 */
    data class Print(val label: Tag) : Sheet
    /** 라벨로 뽑을 수 있는 것: 봉지 또는 추출 기록 */
    sealed interface Tag : Sheet { val size: Mm }
    data class RecordLabel(val id: String, val dripper: String = "", override val size: Mm = Mm.SMALL, val qr: Boolean = true) : Tag
    data class Label(val bean: String, val nos: List<Int>, val at: Int = 0, override val size: Mm, val real: Boolean = true, /** 넣을 것. null이면 처음 값 */ val items: Set<String>? = null, val all: Boolean = true, val record: String? = null) : Tag
    data class BeanForm(val draft: BeanDraft) : Sheet
    data object AddWater : Sheet
    data class WaterForm(val draft: WaterDraft) : Sheet
}

/** 위에 겹쳐 뜨는 고르기 창 */
class Picker(val water: Boolean, val title: String, val current: String?, val packs: Boolean = false, val none: String? = null, val forBean: String? = null, val onPick: (String?, Int) -> Unit)

data class PortionUi(
    val bean: String, val name: String, val kind: String, val target: Double, val count: Int,
    val connected: Boolean = false, val alive: Boolean = false, val phase: Portioner.Phase = Portioner.Phase.ZERO, val value: Double = 0.0, val raw: Double = 0.0,
    val bags: List<Portioner.Bag> = emptyList(), val left: Double = 0.0,
)

/** 좁은 프린터에 끼우는 라벨 */
val NARROW = listOf(Mm(40, 12), Mm(50, 15))

class ShelfViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    val shelf = pour.shelf
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private val printer by lazy { LabelPrinter(app) }
    /** 로스터리 권장 레시피 넣기 */
    val cards = CardDesk(pour, viewModelScope)

    /** 원두마다 지난번에 넣은 g */
    val doses = pour.records.list.map(::doses).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    var part by mutableIntStateOf(prefs.getInt("shelfPart", 0)); private set
    var filter by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    /** 소분 목록에서 보는 곳. null이면 전체 */
    var place by mutableStateOf<String?>(null)
    var byAdded by mutableStateOf(prefs.getBoolean("byAdded", false)); private set
    var sheet by mutableStateOf<Sheet?>(null)
    var picker by mutableStateOf<Picker?>(null)
    var portion by mutableStateOf<PortionUi?>(null); private set
    /** 목록 옆(또는 위)에 열 것 */
    var goTo by mutableStateOf<ShelfKey?>(null)
    var message by mutableStateOf(prefs.getString("labelMsg", null) ?: "맛있게 드세요"); private set
    var inMg by mutableStateOf(prefs.getBoolean("waterMg", false)); private set
    private var engine: Portioner? = null

    init {
        viewModelScope.launch { pour.green.load() }
        viewModelScope.launch { shelf.load(); shelf.ready.first { it }; cards.sweep(shelf.beans.value.mapNotNullTo(HashSet()) { it.card?.pic }) }
        // 원두나 기록이 바뀌면 홈 화면 위젯도 고침 (처음 읽은 값은 건너뜀)
        viewModelScope.launch {
            shelf.ready.first { it }; pour.records.load()
            combine(shelf.beans, pour.records.list) { x, y -> x to y }.drop(1).collectLatest { delay(300); com.keendult.pour.test.widget.updateWidgets(pour) }
        }
    }

    fun say(s: String) = pour.scale.say(s)
    /** 구매내역 캡처로 등록 */
    /** 등록 창에 보일 권장 레시피: 넣은 것, 없으면 같은 원두에 전에 넣은 것 */
    fun cardOf(d: BeanDraft) = d.card ?: if (d.old != null || d.cardOff) null else com.keendult.pour.test.data.lastCard(shelf.beans.value, d.name, d.roaster)
    val order = OrderDesk(pour, viewModelScope, { x -> sheet.also { sheet = x } }) { filter = null; query = ""; showPart(0) }
    fun showPart(i: Int) { part = i; prefs.edit { putInt("shelfPart", i) } }
    fun sortBy(added: Boolean) { byAdded = added; prefs.edit { putBoolean("byAdded", added) } }
    fun labelMessage(s: String) { message = s.take(20); prefs.edit { putString("labelMsg", message) } }
    fun unit(mg: Boolean) { inMg = mg; prefs.edit { putBoolean("waterMg", mg) } }

    // ---------- 원두 ----------
    fun form(id: String? = null, title: String = "") { sheet = Sheet.BeanForm(BeanDraft(shelf.bean(id)).apply { if (title.isNotEmpty()) fill(title) }) }
    fun saveBean(d: BeanDraft) {
        d.card = cardOf(d); val b = d.build() ?: return
        shelf.put(b); sheet = null; say(if (d.old == null) "원두를 등록했어요" else "원두를 고쳤어요")
        if (d.old == null) { filter = null; query = "" }
    }
    fun removeBean(id: String) { shelf.removeBean(id); say("원두를 지웠어요 · 추출 기록은 남아 있어요") }

    fun photo(d: BeanDraft, uri: Uri) = viewModelScope.launch { shrink(uri)?.let { d.photo = it } }
    /** 생두와 실제 로스팅 */
    val green = GreenDesk(pour, viewModelScope, ::shrink)
    /** 목록에 둘 만큼 작게 */
    private suspend fun shrink(uri: Uri): String? =
        try {
            withContext(Dispatchers.IO) {
                val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(pour.contentResolver, uri)) { dec, info, _ ->
                    val k = 320f / max(info.size.width, info.size.height)
                    dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    if (k < 1) dec.setTargetSize(max(1, (info.size.width * k).toInt()), max(1, (info.size.height * k).toInt()))
                }
                val out = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 72, out)
                "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { say("사진을 읽지 못했어요"); null }
    fun shotUri(): Uri = FileProvider.getUriForFile(pour, pour.packageName + ".files", File(outDir(), "bean.jpg"))
    private fun outDir() = File(pour.cacheDir, "out").apply { mkdirs() }

    // ---------- 소분 ----------
    fun maxBags(b: Bean, each: Double) = max(1, min(40, floor((b.left + .05) / each).toInt()))
    fun choosePortion(id: String? = null) {
        val live = shelf.beans.value.filter { it.left > 0 }
        if (live.isEmpty()) { say("먼저 원두를 등록해 주세요"); return }
        if (id != null) setup(id)
        else picker = Picker(false, "소분할 원두 고르기", null) { p, _ -> p?.let(::setup) }
    }
    private fun setup(id: String) {
        val b = shelf.bean(id) ?: return
        val each = prefs.getFloat("portionG", 18f).toDouble().let(::r1)
        sheet = Sheet.Setup(id, prefs.getString("portionK", "r")!!, each, maxBags(b, each))
    }
    private fun keep(s: Sheet.Setup) = prefs.edit { putFloat("portionG", s.each.toFloat()); putString("portionK", s.kind) }

    fun portionNoScale(s: Sheet.Setup) {
        val b = shelf.bean(s.bean) ?: return
        if (r1(s.each * s.count) > b.left + .05) { say("남은 양보다 많아요 · 개수를 줄여 주세요"); return }
        keep(s)
        val nos = List(s.count) { addPack(s.bean, s.each, s.each, s.kind) }
        say("${nos.size}개 기록했어요"); labels(s.bean, nos)
    }
    private fun addPack(id: String, g: Double, t: Double, k: String): Int { shelf.edit(id) { it.addPack(g, t, k) }; return shelf.bean(id)?.packs?.lastOrNull()?.no ?: 0 }

    fun portionOnScale(s: Sheet.Setup, buzz: () -> Unit = {}) {
        val b = shelf.bean(s.bean) ?: return
        keep(s); sheet = null; pour.portioning = true; pour.scale.demoAs { com.keendult.pour.test.scale.ScaleLink.demoPortion(it, s.each) }
        val e = Portioner(s.each, s.count, { addPack(b.id, it, s.each, s.kind) }, { no, g -> shelf.edit(b.id) { it.fixPack(no, g) } }, { no -> shelf.edit(b.id) { it.dropPack(no) } }, buzz)
        engine = e; portion = PortionUi(b.id, b.label, s.kind, s.each, s.count, left = b.left); step(e)
        viewModelScope.launch { while (engine === e) { step(e); delay(33) } }
    }
    private fun step(e: Portioner) {
        val on = pour.scale.isConnected; val live = on && pour.scale.live
        if (live) e.tick(SystemClock.elapsedRealtime() / 1000.0, pour.scale.raw) else e.lost()
        publish(e, on, live)
    }
    private fun publish(e: Portioner, on: Boolean = pour.scale.isConnected, live: Boolean = on && pour.scale.live) {
        portion = portion?.let { it.copy(connected = on, alive = live, phase = e.phase, value = e.value, raw = e.rawNow, bags = e.bags.toList(), left = shelf.bean(it.bean)?.left ?: 0.0) }
    }
    fun portionZero() { engine?.let { it.zero(); publish(it) } }
    fun portionUndo() { engine?.let { it.undo(); publish(it) } }
    fun portionRecord() { engine?.let { if (it.canRecord()) it.record(); publish(it) } }
    fun portionClose() {
        val e = engine ?: return; val p = portion
        engine = null; portion = null; pour.portioning = false; pour.scale.demoAs(f = null); showPart(1)
        if (p != null && e.bags.isNotEmpty()) { say("${e.bags.size}개 기록했어요"); labels(p.bean, e.bags.map { it.no }) }
    }
    override fun onCleared() { desk.close(); if (engine != null) { pour.portioning = false; pour.scale.demoAs(f = null) } }

    // ---------- 사용 안내 ----------
    var guide by mutableStateOf<Guide?>(null); private set
    /** 설정의 '사용 안내' 목록 */
    var guides by mutableStateOf(false)
    /** 안내 아래 버튼을 누르면 할 일. null이면 보고 닫기만 */
    var guideNext by mutableStateOf<(() -> Unit)?>(null); private set
    fun showGuide(g: Guide, next: (() -> Unit)? = null) { guideNext = next; guide = g; prefs.edit { putBoolean("seen_${g.name}", true) } }
    fun closeGuide() { guide = null }
    fun guideGo() { val f = guideNext; guide = null; f?.invoke() }
    /** 처음 한 번만 안내를 먼저 보여 줌 */
    fun learn(g: Guide, then: () -> Unit) { if (prefs.getBoolean("seen_${g.name}", false)) then() else showGuide(g, then) }
    /** 라벨 창의 '인쇄'. 연결해 본 프린터가 없으면 안내부터 */
    fun startPrint(l: Sheet.Tag) { val open = { sheet = Sheet.Print(l) }; if (desk.mine != null) open() else learn(Guide.PRINT, open) }
    /** 소분하기 버튼 */
    fun startPortion(id: String? = null) { if (shelf.beans.value.none { it.left > 0 } || !showSample(shelf.beans.value)) choosePortion(id) else learn(Guide.PORTION) { choosePortion(id) } }

    /** 예시 봉지까지 찾음: 라벨에만 */
    private val sample by lazy { sampleBean() }
    private val sampleBrew by lazy { com.keendult.pour.test.data.sampleRecord() }
    fun labelBean(id: String) = if (id == SAMPLE) sample else shelf.bean(id)

    fun packUse(id: String, no: Int, used: Boolean) { shelf.edit(id) { it.usePack(no, if (used) System.currentTimeMillis() else null) }; say(if (used) "${no}번 소분을 뺐어요" else "${no}번 소분을 되살렸어요") }
    fun startMove(b: Bean, out: Boolean) {
        val l = b.live(if (out) "f" else "r"); if (l.isEmpty()) return
        sheet = Sheet.Move(b.id, out, (l.size + 1) / 2, !out && b.top == null && l.first().let(b::readyOf).let { it != null && it != com.keendult.pour.test.data.St.RESTING })
    }
    fun move(s: Sheet.Move) {
        val b = shelf.bean(s.bean) ?: return; val nos = b.live(if (s.out) "f" else "r").take(s.count).map { it.no }; sheet = null; if (nos.isEmpty()) return
        val top = if (!s.out && s.top) b.ageOf(b.packs.first { it.no == nos[0] }) else null
        shelf.edit(b.id) { it.movePacks(nos, if (s.out) "r" else "f").let { x -> if (top != null) x.copy(top = top) else x } }
        say(if (s.out) "${nos.size}개를 상온으로 꺼냈어요" else "${nos.size}개를 냉동으로 옮겼어요")
    }
    fun packBack(id: String, no: Int) { shelf.edit(id) { it.dropPack(no) }; say("남은 양에 다시 더했어요") }

    // ---------- 라벨 ----------
    /** 라벨 화면에서 보고 있는 칸: 0 크기 · 1 넣을 것. 공유하러 다녀와도 그대로 */
    var labelPart by mutableIntStateOf(0)
    fun labels(id: String, nos: List<Int>) {
        val b = labelBean(id) ?: return; val x = b.packs.find { it.no == nos.firstOrNull() } ?: return
        labelPart = 0; sheet = Sheet.Label(id, nos, size = Mm.of(prefs.getString("labelSize_${slot(x.k)}", null)) ?: if (x.k != "g") Mm.SMALL else Mm.LONG, items = prefs.getString("labelItems_${slot(x.k)}", null)?.split(",")?.filter { it.isNotEmpty() }?.toSet(), record = bestFor(id).firstOrNull()?.id)
    }
    fun recordLabel(id: String, dripper: String) { labelPart = 0; sheet = Sheet.RecordLabel(id, dripper, Mm.of(prefs.getString("labelSize_r", null)) ?: Mm.SMALL) }
    /** 라벨 설정을 적어 두는 이름. "r"은 추출 기록 라벨이 먼저 쓰고 있음 */
    private fun slot(k: String) = if (k == "r") "room" else k
    private fun slot(l: Sheet.Tag) = if (l is Sheet.Label) slot(kind(l)) else "r"
    private fun kind(l: Sheet.Tag) = if (l is Sheet.Label) labelBean(l.bean)?.packs?.find { it.no == l.nos.firstOrNull() }?.k ?: "f" else "r"
    /** 크기 바꾸기. 다음에도 이 크기로 열림 */
    fun resize(l: Sheet.Tag, m: Mm) {
        prefs.edit { putString("labelSize_${slot(l)}", m.key) }; if (m in NARROW) desk.label(m.h)
        val x = if (l is Sheet.Label) l.copy(size = m) else (l as Sheet.RecordLabel).copy(size = m); sheet = if (sheet is Sheet.Print) Sheet.Print(x) else x
    }
    fun items(l: Sheet.Label): Set<String> = l.items ?: firstItems(kind(l), l.size.long && (l.record == null || bestFor(l.bean).none { it.id == l.record }))
    fun item(l: Sheet.Label, k: String) {
        val on = items(l).let { if (k in it) it - k else it + k }; prefs.edit { putString("labelItems_${slot(l)}", on.joinToString(",")) }
        val x = l.copy(items = on); sheet = if (sheet is Sheet.Print) Sheet.Print(x) else x
    }
    /** 실제로 뽑을 크기: 좁은 프린터에 큰 라벨을 고르면 끼운 작은 라벨로 */
    fun printSize(l: Sheet.Tag) = if (!desk.narrow || l.size.h <= 15 && l.size !in NARROW) l.size else NARROW.first { it.h == desk.slim }
    /** 이 원두로 내린 기록, 평가 좋은 것부터 */
    fun bestFor(id: String) = if (id == SAMPLE) listOf(sampleBrew) else pour.records.list.value.filter { it.beanId == id && !it.fromBook }.sortedWith(compareByDescending<com.keendult.pour.test.data.Record> { it.rating }.thenByDescending { it.date }).take(20)

    /** 님봇 인쇄 */
    val desk by lazy { com.keendult.pour.test.label.Desk(pour.radio, pour.getSharedPreferences("printer", Context.MODE_PRIVATE), viewModelScope, ::say) }
    /** 뽑거나 저장할 봉지 */
    fun packs(l: Sheet.Label) = labelBean(l.bean)?.let { b -> l.nos.mapNotNull { n -> b.packs.find { it.no == n } } }.orEmpty().let { if (l.all || it.size < 2) it else listOf(it[l.at.coerceIn(it.indices)]) }
    /** 뽑을 라벨들 (LabelSpec 또는 RecordSpec). [m] = 크기 */
    fun specs(l: Sheet.Tag, m: Mm = l.size): List<Any> = when (l) {
        is Sheet.Label -> packs(l).mapNotNull { spec(l, it, m) }
        is Sheet.RecordLabel -> listOfNotNull(pour.records.list.value.find { it.id == l.id }?.let { r -> com.keendult.pour.test.data.RecordSpec(r, r.beanId?.let(shelf::bean), l.dripper, m, l.qr) })
    }
    suspend fun paint(s: Any, dpi: Int = 300): Bitmap = art(s, dpi).pic
    suspend fun art(s: Any, dpi: Int = 300): Art = withContext(Dispatchers.Default) { synchronized(printer) { if (s is LabelSpec) printer.art(s, dpi) else printer.art(s as com.keendult.pour.test.data.RecordSpec, dpi) } }
    fun printLabels(l: Sheet.Tag) {
        val dpi = desk.printer?.model?.dpi ?: return
        val all = specs(l, printSize(l))   // 뽑는 동안 기록이 바뀌어도 처음 것으로
        desk.print(all.size) { i -> paint(all[i], dpi) }
    }

    fun spec(l: Sheet.Label, x: Pack, m: Mm = l.size): LabelSpec? {
        val b = labelBean(l.bean) ?: return null
        val g = if (l.real) x.g else x.t
        return LabelSpec(b, x, if (l.real) "%.1f".format(java.util.Locale.US, g) else g.n(), m, items(l), if (!m.long) null else if (l.bean == SAMPLE) sampleBrew.takeIf { it.id == l.record } else pour.records.list.value.find { it.id == l.record }, message)
    }

    private suspend fun each(l: Sheet.Tag, f: suspend (String, Bitmap) -> Unit): Int {
        val all = specs(l)
        for (s in all) f("pour-label-${l.size.key}-" + (if (s is LabelSpec) "${md(s.pack.at)}-${s.bean.id}-${s.pack.no}" else (s as com.keendult.pour.test.data.RecordSpec).record.let { "${md(it.date)}-${it.id.takeLast(6)}" }).replace("/", "-") + ".png", paint(s))
        return all.size
    }
    fun saveLabels(l: Sheet.Tag) = viewModelScope.launch {
        try {
            val n = each(l) { name, bmp ->
                withContext(Dispatchers.IO) {
                    val cv = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/더블블룸"); put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val u = pour.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)!!
                    pour.contentResolver.openOutputStream(u)!!.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    pour.contentResolver.update(u, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                }
            }
            say("라벨 ${n}장을 갤러리 더블블룸 폴더에 저장했어요")
        } catch (_: Exception) { say("라벨을 저장하지 못했어요") }
    }
    fun shareLabels(ctx: Context, l: Sheet.Tag) = viewModelScope.launch {
        try {
            val us = ArrayList<Uri>(); val dir = outDir()
            withContext(Dispatchers.IO) { dir.listFiles()?.filter { it.name.startsWith("pour-label") }?.forEach { it.delete() } }
            each(l) { name, bmp -> val f = File(dir, name); withContext(Dispatchers.IO) { f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }; us += FileProvider.getUriForFile(pour, pour.packageName + ".files", f) }
            val i = (if (us.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, us[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, us))
                .setType("image/png").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            i.clipData = android.content.ClipData.newRawUri(null, us[0]).apply { us.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
            ctx.startActivity(Intent.createChooser(i, "라벨 공유"))
        } catch (_: Exception) { say("라벨을 공유하지 못했어요") }
    }

    // ---------- 봉지 QR ----------
    fun scan(ctx: Context, used: Boolean, onHit: (Bean, Pack) -> Unit) {
        val o = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
        GmsBarcodeScanning.getClient(ctx, o).startScan()
            .addOnSuccessListener { found(it.rawValue.orEmpty(), used, onHit) }
            .addOnFailureListener { say("QR 읽기를 열지 못했어요 · 처음에는 구글 플레이 서비스가 받는 중일 수 있으니 잠시 뒤 다시 눌러 주세요") }
    }
    fun found(text: String, used: Boolean, onHit: (Bean, Pack) -> Unit) = when (val h = findPack(text, shelf.beans.value, used)) {
        is QrHit.Ok -> onHit(h.bean, h.pack)
        is QrHit.No -> say(h.why)
    }

    // ---------- 물 ----------
    fun addBottled(id: String, name: String) {
        if (shelf.waters.value.any { !it.isTap && it.cz.isEmpty() && it.parts.singleOrNull()?.first == id }) { say("이미 내 물에 있어요"); return }
        val now = System.currentTimeMillis()
        shelf.put(Water("w$now", name, parts = listOf(id to 100.0), created = now)); sheet = null; say("'$name'을 내 물에 넣었어요")
    }
    fun waterForm(id: String?, tap: Boolean = false) {
        val w = shelf.water(id)
        sheet = Sheet.WaterForm(WaterDraft(w, w?.isTap ?: tap, shelf.waters.value.find { !it.isTap && it.parts.size == 1 }?.parts?.first()?.first))
    }
    fun saveWater(d: WaterDraft, auto: String) {
        val now = System.currentTimeMillis(); val o = d.old
        val parts = d.parts.filter { it.second > 0 }; val cz = d.cz.filter { it.gl > 0 }
        val same = o != null && o.parts == parts && o.cz == cz
        var w = (o ?: Water("w$now", "", d.tap, created = now)).copy(name = d.name.trim().ifEmpty { if (d.tap) "정수기·수돗물" else auto }, parts = parts, cz = cz)
        if (d.tap) w = w.copy(filter = com.keendult.pour.test.data.Filter(d.filterAt, d.filterDays.toIntOrNull()?.coerceIn(1, 730) ?: 28))
        // 섞는 비율이 바뀌면 재 둔 값은 맞지 않음
        if (o != null && !same) w = w.copy(gh = null, kh = null, tds = null)
        shelf.put(w); sheet = null; say(if (o != null && !same && o.gh != null) "저장했어요 · 섞는 비율이 바뀌어 측정값은 지웠어요" else "'${w.name}'을 저장했어요")
    }
    fun removeWater(id: String) { shelf.removeWater(id); say("물을 지웠어요 · 기록에는 그대로 남아요") }
}
