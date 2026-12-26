package com.keendult.pour.test

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.keendult.pour.test.data.*
import com.keendult.pour.test.ui.num
import com.keendult.pour.test.ui.seconds
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.max

/** 확인하고 고치는 중인 권장 레시피. [read] = 사진에서 읽은 것이라 못 읽은 칸을 표시함 */
class CardDraft(val from: RoastCard, val read: Boolean) {
    var dose by mutableStateOf(from.dose?.n().orEmpty()); var water by mutableStateOf(from.water?.n().orEmpty()); var temp by mutableStateOf(from.temp); var grind by mutableStateOf(from.grind); var drip by mutableStateOf(from.drip); var end by mutableStateOf(from.ends)
    val rows = mutableStateListOf<Pair<String, String>>().apply { addAll(from.pours.map { (t, g) -> t?.let(::clock).orEmpty() to g.n() }); if (isEmpty()) add("0:00" to "") }
    var error by mutableStateOf("")
    fun add() { val z = rows.last(); rows.add((seconds(z.first)?.takeIf { !it.isNaN() }?.let { clock(it + 30) }.orEmpty()) to "") }
    fun build(): RoastCard? {
        val l = rows.mapIndexedNotNull { i, (t, g) -> (g.num() ?: 0.0).takeIf { it > 0 }?.let { (if (i == 0) 0.0 else seconds(t)) to it } }; val z = end.split('~', '-', '–').map { seconds(it) }; val e = z[0]; val e2 = z.getOrNull(1)
        if (e?.isNaN() == true || e2?.isNaN() == true || z.size > 2 || l.any { it.first?.isNaN() == true }) { error = "시간은 1:05처럼 적어 주세요"; return null }
        if (z.size == 2 && (e == null || e2 == null || e2 <= e)) { error = "끝나는 시간은 2:40이나 2:00~3:00처럼 적어 주세요"; return null }
        l.zipWithNext().forEachIndexed { i, (a, b) -> if (b.second <= a.second) { error = "${i + 2}번째 g은 앞(${a.second.n()}g)보다 커야 해요. 그때까지 부은 양을 모두 더해 적어 주세요."; return null } }
        l.mapNotNull { it.first }.zipWithNext().forEach { (a, b) -> if (b < a) { error = "붓기 시작하는 시간이 앞보다 빨라요"; return null } }
        val u = temp.trim().let { if (it.matches(Regex("\\d{2,3}(~\\d{2,3})?"))) "$it℃" else it }
        return from.copy(dose = dose.num()?.takeIf { it > 0 }, water = l.lastOrNull()?.second ?: water.num()?.takeIf { it > 0 }, temp = u, grind = grind.trim(), drip = drip.trim(), end = e, till = e2, pours = l)
    }
}

/** 원두에 로스터리 권장 레시피 붙이기 (시안: pour-guide mock/roaster-recipe). 사진은 폰 안에서만 읽고, 이 폰에만 남음 */
class CardDesk(private val pour: PourApp, private val scope: CoroutineScope) {
    enum class At { READ, FORM, PIC }
    var at by mutableStateOf<At?>(null); private set
    var shot by mutableStateOf<Bitmap?>(null); private set
    /** 숫자를 찾은 자리. 하나씩 짚어 줌 */
    var hits by mutableStateOf<List<Glimpse>>(emptyList()); private set
    var draft by mutableStateOf<CardDraft?>(null); private set
    var note by mutableStateOf(""); private set
    private var had: RoastCard? = null; private var put: (RoastCard?) -> Unit = {}; private var job: Job? = null
    private val dir get() = File(pour.filesDir, "cards").apply { mkdirs() }
    private fun cam() = File(File(pour.cacheDir, "out").apply { mkdirs() }, "card.jpg")
    fun shotUri(): Uri = FileProvider.getUriForFile(pour, pour.packageName + ".files", cam())
    fun has(c: RoastCard) = c.pic.isNotEmpty() && File(dir, c.pic + ".jpg").exists()
    fun wake() = pour.eyes.wake()

    fun close() { job?.cancel(); job = null; at = null; shot = null; draft = null; hits = emptyList(); note = "" }
    /** [f]: 다 고친 것을 넣을 곳 */
    fun hand(c: RoastCard?, f: (RoastCard?) -> Unit) { close(); had = c; put = f; draft = CardDraft(c ?: RoastCard(), false); at = At.FORM; if (c != null && has(c)) job = scope.launch { shot = open(c) } }
    fun photo(u: Uri, camera: Boolean, c: RoastCard?, f: (RoastCard?) -> Unit) {
        close(); had = c; put = f
        job = scope.launch {
            val b = try { withContext(Dispatchers.IO) { ImageDecoder.decodeBitmap(ImageDecoder.createSource(pour.contentResolver, u)) { d, info, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = 2400f / max(info.size.width, info.size.height); if (k < 1) d.setTargetSize(max(1, (info.size.width * k).toInt()), max(1, (info.size.height * k).toInt())) } } } catch (e: CancellationException) { throw e } catch (_: Throwable) { null } finally { if (camera) cam().delete() }
            if (b == null) { pour.scale.say("이 사진은 열 수 없어요"); return@launch }
            shot = b; at = At.READ
            val seen = try { withTimeout(30_000) { pour.eyes.read(b) } } catch (_: TimeoutCancellationException) { null } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            val r = withContext(Dispatchers.Default) { readCard(seen.orEmpty()) }
            hits = r.hits; if (r.hits.isNotEmpty()) delay(500L + 140L * r.hits.size.coerceAtMost(12))
            note = if (seen == null) "글자를 읽지 못했어요. 처음이면 폰이 글자 읽기를 준비하는 중일 수 있어요. 잠시 뒤 다시 하거나 직접 적어 주세요." else if (!r.card.numbers) "레시피 숫자를 찾지 못했어요. 사진을 보면서 적어 주세요." else "맞는지 봐 주세요." + if (r.card.run { listOf(temp, grind, drip).any { it.isEmpty() } || dose == null || end == null || pours.isEmpty() }) " 주황 칸은 못 읽었어요." else ""
            draft = CardDraft(r.card.copy(url = c?.url.orEmpty()), true); at = At.FORM
        }
    }
    fun keep() {
        val d = draft ?: return; val b = shot; val c = d.build() ?: return; if (d.read && b == null) return
        job?.cancel(); job = scope.launch {
            // 새로 고른 사진만 저장. 전에 넣은 사진은 이름 그대로
            val pic = if (!d.read || b == null) c.pic else withContext(Dispatchers.IO) { try { val id = "c" + System.currentTimeMillis().toString(36); val k = 1500f / max(b.width, b.height); (if (k < 1) Bitmap.createScaledBitmap(b, max(1, (b.width * k).toInt()), max(1, (b.height * k).toInt()), true) else b).let { x -> File(dir, "$id.jpg").outputStream().use { x.compress(Bitmap.CompressFormat.JPEG, 78, it) } }; id } catch (_: Exception) { "" } }
            put(c.copy(pic = pic).takeIf { !it.empty }); job = null; close()
        }
    }
    private suspend fun open(c: RoastCard): Bitmap? = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(File(dir, c.pic + ".jpg").path) }
    /** 원본 사진 보기 */
    fun show(c: RoastCard) { close(); job = scope.launch { shot = open(c); if (shot == null) pour.scale.say("이 폰에 원본 사진이 없어요") else at = At.PIC } }
    /** 어느 원두에도 안 붙은 사진 지우기. 등록 중인 것을 지우지 않게 하루 지난 것만 */
    suspend fun sweep(used: Set<String>, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) { dir.listFiles().orEmpty().filter { it.nameWithoutExtension !in used && now - it.lastModified() > 86_400_000L }.forEach { it.delete() } }
}
