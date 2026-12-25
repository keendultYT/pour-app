package com.keendult.pour.test

import android.app.Application
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.max

/** 찍기 전에 확인하고 고치는 것. [old]가 있으면 찍어 둔 도장 고치기 */
class CafeDraft(val by: By, val old: Cafe? = null, val pic: String? = null, t: Long, /** 날짜를 어디서 알았는지 */ val from: String, s: Slip = Slip()) {
    var name by mutableStateOf(old?.name ?: s.name)
    var region by mutableStateOf(old?.region ?: s.region)
    var place by mutableStateOf(old?.place ?: s.place)
    var day by mutableStateOf(t)
    var picked by mutableStateOf(false)
    var menu by mutableStateOf(s.menu.joinToString(", ")); var memo by mutableStateOf("")
    val beans = s.beans
    private var kind by mutableStateOf(old?.roastery); private var pickedArt by mutableStateOf(old?.art?.ifEmpty { null })
    /** 고르지 않았으면 이름을 따라감 */
    var roastery: Boolean get() = kind ?: roasts(name); set(v) { kind = v }
    var art: String get() = pickedArt ?: artOf(name); set(v) { pickedArt = v }
    val ownArt get() = pickedArt.orEmpty()
    /** 체인점이 아니라고 함 */
    var sure = false
    fun put(k: String) { if (region != k) place = ""; region = if (region == k) "" else k }
    fun preview() = Cafe("", name.trim().ifEmpty { "카페 이름" }, region, place, roastery, art, listOf(Visit(day)))
}
/** 막 찍은 도장 */
class Stamped(val cafe: Cafe, val first: Boolean, /** 처음 간 지역 */ val opened: Boolean, /** 그 지역에서 모은 수 */ val count: Int, val beans: List<String>)

/** 카페 도장판 (시안: pour-guide mock/cafe-stamp) */
class CafeViewModel(app: Application) : AndroidViewModel(app) {
    enum class At { READ, FORM, CHAIN }
    private val pour = app as PourApp
    var cafes by mutableStateOf<List<Cafe>>(emptyList()); private set
    /** 어떻게 찍을지 고르는 창 */
    var ask by mutableStateOf(false)
    var at by mutableStateOf<At?>(null); private set
    var shot by mutableStateOf<Bitmap?>(null); private set
    var draft by mutableStateOf<CafeDraft?>(null); private set
    /** 읽기가 잘 안 됐을 때의 말 */
    var note by mutableStateOf(""); private set
    var won by mutableStateOf<Stamped?>(null)
    var fly by mutableStateOf<Pair<String, Rect>?>(null)
    var spot by mutableStateOf<Rect?>(null)
    var landed by mutableStateOf<String?>(null)
    private var job: Job? = null
    val busy get() = ask || at != null || won != null || fly != null

    init { viewModelScope.launch { pour.backup.load(); pour.backup.rev.collect { cafes = pour.backup.book { o -> cafesOf(o.optJSONArray("cafes")) }.sortedByDescending { it.last } } } }
    private suspend fun save(f: (List<Cafe>) -> List<Cafe>) = pour.backup.edit { o -> o.put("cafes", JSONArray(f(cafesOf(o.optJSONArray("cafes"))).map { it.json() })) }

    fun open() { ask = true; pour.eyes.wake() }
    fun close() { job?.cancel(); job = null; at = null; shot = null; draft = null; note = "" }
    fun back() { if (at == At.CHAIN && draft?.old == null) at = At.FORM else close() }
    private fun file() = File(File(pour.cacheDir, "out").apply { mkdirs() }, "receipt.jpg")
    fun shotUri(): Uri = FileProvider.getUriForFile(pour, pour.packageName + ".files", file())

    private fun load(u: Uri, wide: Int): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(pour.contentResolver, u)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = wide.toFloat() / max(info.size.width, info.size.height)
        if (k < 1) d.setTargetSize(max(1, (info.size.width * k).toInt()), max(1, (info.size.height * k).toInt()))
    }
    /** 영수증 읽기. [camera] = 방금 찍은 것이라 읽고 나면 지움 */
    fun receipt(u: Uri, camera: Boolean) {
        ask = false; job?.cancel(); draft = null; note = ""
        job = viewModelScope.launch {
            val b = try { withContext(Dispatchers.IO) { load(u, 2400) } } catch (e: CancellationException) { throw e } catch (_: Throwable) { null }
            if (b == null) { if (camera) file().delete(); pour.scale.say("이 사진은 열 수 없어요"); return@launch }
            shot = b; at = At.READ; val now = System.currentTimeMillis()
            val seen = try { withTimeout(30_000) { pour.eyes.read(b) } } catch (e: kotlinx.coroutines.TimeoutCancellationException) { null } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            // 날짜: 영수증 → 사진을 찍은 날 → 오늘
            val s = if (seen == null) Slip() else withContext(Dispatchers.Default) { readSlip(seen, now) }; val taken = withContext(Dispatchers.IO) { taken(u, now).also { if (camera) file().delete() } }
            val t = s.t ?: taken ?: now; val from = if (s.t != null) "영수증에 찍힌 날짜" else if (taken != null) "사진을 찍은 날짜" else "오늘로 적어 뒀어요"
            note = if (seen == null) "글자를 읽지 못했어요. 처음이면 폰이 글자 읽기를 준비하는 중일 수 있어요. 잠시 뒤 다시 하거나 직접 적어 주세요." else if (s.name.isEmpty()) "가게 이름을 찾지 못했어요. 이름만 적어 주세요." else ""
            draft = CafeDraft(By.RECEIPT, t = t, from = from, s = known(s)); at = if (isChain(s.name)) At.CHAIN else At.FORM
        }
    }
    /** 다녀온 가게면 적어 둔 이름과 지역으로 */
    private fun known(s: Slip) = cafes.same(s.name, s.region)?.takeIf { s.name.isNotEmpty() }?.let { s.copy(name = it.name, region = it.region.ifEmpty { s.region }, place = it.place.ifEmpty { s.place }) } ?: s
    /** 커피 사진: 찍은 날짜를 쓰고, 사진은 작게 줄여 도장에 남김 */
    fun photo(u: Uri) {
        ask = false; job?.cancel(); draft = null; note = ""
        job = viewModelScope.launch {
            val now = System.currentTimeMillis(); val b = try { withContext(Dispatchers.IO) { load(u, 640) } } catch (e: CancellationException) { throw e } catch (_: Throwable) { null }
            if (b == null) { pour.scale.say("이 사진은 열 수 없어요"); return@launch }
            val t = withContext(Dispatchers.IO) { taken(u, now) }; val pic = withContext(Dispatchers.Default) { ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 72, it) }.let { Base64.encodeToString(it.toByteArray(), Base64.NO_WRAP) } }
            shot = b; draft = CafeDraft(By.PHOTO, pic = pic, t = t ?: now, from = if (t != null) "사진을 찍은 날짜" else "사진에 날짜가 없어 오늘로 적어 뒀어요"); at = At.FORM
        }
    }
    fun hand() { ask = false; close(); draft = CafeDraft(By.HAND, t = System.currentTimeMillis(), from = "오늘"); at = At.FORM }
    fun edit(c: Cafe) { close(); draft = CafeDraft(c.visits[0].by, c, t = c.last, from = "마지막으로 다녀온 날"); at = At.FORM }
    /** 사진에 적힌 찍은 날짜 (EXIF) */
    private fun taken(u: Uri, now: Long): Long? = try { pour.contentResolver.openInputStream(u)?.use { ExifInterface(it).let { x -> x.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: x.getAttribute(ExifInterface.TAG_DATETIME) } }?.let { SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply { isLenient = false }.parse(it)?.time }?.takeIf { it in 1_420_000_000_000L..now } } catch (_: Exception) { null }

    /** 체인점이 아니라고 하면 그대로 이어감 */
    fun notChain() { draft?.sure = true; at = At.FORM }
    fun stamp() {
        val d = draft ?: return; val name = d.name.trim(); if (name.isEmpty() || job?.isActive == true) return
        if (isChain(name) && !d.sure) { at = At.CHAIN; return }
        val v = Visit(d.day, d.menu.trim(), d.by, d.memo.trim(), d.pic)
        job = viewModelScope.launch {
            var hit: Cafe? = null; var was = emptyList<Cafe>()
            save { l ->
                was = l
                if (d.old != null) l.map { if (it.id == d.old.id) it.copy(name = name, region = d.region, place = d.place, roastery = d.roastery, art = d.ownArt).also { c -> hit = c } else it }
                else {
                    val o = l.same(name, d.region)
                    // 같은 날 또 찍으면 한 번 다녀온 것으로
                    val twin = o?.visits?.find { today0(it.t) == today0(v.t) }
                    val c = if (o == null) Cafe("cafe" + System.currentTimeMillis().toString(36), name, d.region, d.place, d.roastery, d.ownArt, listOf(v))
                    else o.copy(region = o.region.ifEmpty { d.region }, place = o.place.ifEmpty { d.place }, roastery = d.roastery, art = d.ownArt.ifEmpty { o.art }, visits = ((o.visits - setOfNotNull(twin)) + (twin?.let { q -> q.copy(menu = listOf(q.menu, v.menu).filter { it.isNotEmpty() }.distinct().joinToString(", "), memo = v.memo.ifEmpty { q.memo }, pic = v.pic ?: q.pic) } ?: v)).sortedByDescending { it.t })
                    hit = c; listOf(c) + l.filter { it.id != c.id }
                }
            }
            val c = hit; val beans = d.beans; at = null; shot = null; draft = null; note = ""
            if (c == null) return@launch
            if (d.old != null) { pour.scale.say("도장을 고쳤어요"); return@launch }
            won = Stamped(c, was.none { it.id == c.id }, c.region.isNotEmpty() && was.none { it.region == c.region }, cafes.count { it.region == c.region }, beans)
        }
    }
    fun remove(id: String) { close(); viewModelScope.launch { save { l -> l.filter { it.id != id } }; pour.scale.say("도장을 지웠어요") } }
    fun dropVisit(id: String, t: Long) { viewModelScope.launch { save { l -> l.map { if (it.id == id) it.copy(visits = it.visits.filter { v -> v.t != t }) else it }.filter { it.visits.isNotEmpty() } } } }
    /** 도장판에 넣기 */
    fun put(from: Rect) { val c = won?.cafe; won = null; spot = null; landed = null; fly = c?.let { it.id to from } }
}
