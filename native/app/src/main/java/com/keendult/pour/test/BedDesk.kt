package com.keendult.pour.test

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.keendult.pour.test.data.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.max

/** 다 내린 베드를 찍어 기록에 남기기 (시안: pour-guide mock/bed-photo). 사진은 폰 안에서만 보고, 이 폰에만 남음 */
class BedDesk(private val pour: PourApp, private val scope: CoroutineScope) {
    enum class At { FIT, LOOK, SHOW }
    var at by mutableStateOf<At?>(null); private set
    /** 고른 사진 전체 */
    var shot by mutableStateOf<Bitmap?>(null); private set
    /** 원에 맞춰 오린 정사각 */
    var cut by mutableStateOf<Bitmap?>(null); private set
    var look by mutableStateOf<BedLook?>(null); private set
    var bed by mutableStateOf<Bed?>(null); private set
    /** 이미 남긴 것을 다시 보는 중 */
    var saved by mutableStateOf(false); private set
    var id by mutableStateOf(""); private set
    private var job: Job? = null
    private val dir get() = File(pour.filesDir, "beds").apply { mkdirs() }
    private fun cam() = File(File(pour.cacheDir, "out").apply { mkdirs() }, "bed.jpg")
    fun shotUri(): Uri = FileProvider.getUriForFile(pour, pour.packageName + ".files", cam())
    fun close() { job?.cancel(); job = null; at = null; shot = null; cut = null; look = null; bed = null; saved = false }

    fun photo(u: Uri, camera: Boolean, r: Record) {
        close(); id = r.id
        job = scope.launch {
            val b = try { withContext(Dispatchers.IO) { ImageDecoder.decodeBitmap(ImageDecoder.createSource(pour.contentResolver, u)) { d, i, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = 2000f / max(i.size.width, i.size.height); if (k < 1) d.setTargetSize(max(1, (i.size.width * k).toInt()), max(1, (i.size.height * k).toInt())) } } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (camera) withContext(Dispatchers.IO) { cam().delete() }
            if (b == null) pour.scale.say("이 사진은 열 수 없어요") else { shot = b; at = At.FIT }
        }
    }
    /** 원에 맞춘 사진 */
    fun fitted(b: Bitmap) {
        cut = b; at = At.LOOK; job?.cancel()
        job = scope.launch { val l = async(Dispatchers.Default) { lookBed(b) }; delay(700); look = l.await(); bed = look?.guess; at = At.SHOW }
    }
    fun again() { job?.cancel(); look = null; bed = null; cut = null; at = At.FIT }
    fun choose(b: Bed?) { bed = b }
    fun keep() {
        val b = cut ?: return; val k = bed ?: return; val to = id; if (job?.isActive == true) return
        job = scope.launch {
            val pic = withContext(Dispatchers.IO) { try { val n = "b" + System.currentTimeMillis().toString(36); File(dir, "$n.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 86, it) }; n } catch (_: java.io.IOException) { "" } }
            val old = pour.records.list.value.find { it.id == to }?.bed?.second; pour.records.edit(to) { it.withBed(k, pic) }
            if (!old.isNullOrEmpty()) withContext(Dispatchers.IO) { File(dir, "$old.jpg").delete() }
            pour.scale.say(if (pic.isEmpty()) "모양만 남겼어요. 폰에 사진을 저장할 자리가 없어요." else "베드를 기록에 남겼어요"); job = null; close()
        }
    }
    fun show(r: Record) { val (k, p) = r.bed ?: return; close(); id = r.id; saved = true; job = scope.launch { val b = open(p); if (b == null) { pour.scale.say("이 폰에 베드 사진이 없어요"); close(); return@launch }; cut = b; bed = k; at = At.SHOW } }
    /** 남긴 것 빼기 */
    fun drop() { val to = id; val p = pour.records.list.value.find { it.id == to }?.bed?.second; close(); scope.launch { pour.records.edit(to) { it.withBed(null, "") }; if (!p.isNullOrEmpty()) withContext(Dispatchers.IO) { File(dir, "$p.jpg").delete() } } }
    suspend fun open(pic: String, small: Boolean = false): Bitmap? = if (pic.isEmpty()) null else withContext(Dispatchers.IO) { BitmapFactory.decodeFile(File(dir, "$pic.jpg").path, BitmapFactory.Options().apply { if (small) inSampleSize = 4 }) }
    /** 지운 기록의 사진 지우기. 하루 지난 것만 */
    suspend fun sweep(used: Set<String>, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) { dir.listFiles().orEmpty().filter { it.nameWithoutExtension !in used && now - it.lastModified() > 86_400_000L }.forEach { it.delete() } }
}
