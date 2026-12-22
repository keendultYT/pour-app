package com.keendult.pour.test.data

import android.content.Context
import com.keendult.pour.test.scale.Finished
import com.keendult.pour.test.scale.Sample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class Record(
    val id: String, val date: Long, val name: String, val seconds: Double, val water: Double,
    val dose: Double?, val endKind: String, val samples: List<Sample>,
) {
    val ratio get() = dose?.takeIf { it > 0 }?.let { water / it }
    val avgFlow get() = if (seconds > 0) water / seconds else 0.0
}

fun Double.g(): String = String.format(Locale.US, "%.1f", this)
fun clock(t: Double): String = t.toInt().coerceAtLeast(0).let { "%d:%02d".format(Locale.US, it / 60, it % 60) }

/** 웹 앱 기록(DB.history)과 같은 이름을 써서 나중에 백업 파일로 서로 옮길 수 있게 함 */
fun Record.toJson(): JSONObject = JSONObject()
    .put("id", id).put("date", date).put("name", name).put("t", seconds).put("w", water)
    .put("dose", dose ?: JSONObject.NULL).put("endKind", endKind).put("src", "scale").put("noScore", true)
    .put("samples", JSONArray().apply { samples.forEach { put(JSONArray().put(it.t).put(it.w)) } })

fun recordFrom(o: JSONObject): Record {
    val s = o.optJSONArray("samples") ?: JSONArray()
    return Record(
        o.getString("id"), o.getLong("date"), o.optString("name", "저울 추출"), o.getDouble("t"), o.getDouble("w"),
        if (o.isNull("dose")) null else o.getDouble("dose"), o.optString("endKind", "manual"),
        List(s.length()) { i -> s.getJSONArray(i).let { Sample(it.getDouble(0), it.getDouble(1)) } },
    )
}

fun Finished.toRecord(now: Long, dose: Double?): Record {
    val step = (samples.size + 449) / 450
    val thin = if (step > 1) samples.filterIndexed { i, _ -> i % step == 0 || i == samples.lastIndex } else samples
    fun r1(v: Double) = Math.round(v * 10) / 10.0
    return Record("h$now", now, "저울 추출", r1(seconds), r1(water), dose, kind, thin.map { Sample(r1(it.t), r1(it.w)) })
}

class Records(private val file: File) {
    constructor(ctx: Context) : this(File(ctx.filesDir, "records.json"))

    private val lock = Mutex()
    private val _list = MutableStateFlow<List<Record>>(emptyList())
    val list = _list.asStateFlow()
    private var loaded = false

    suspend fun load() = lock.withLock { loadLocked() }

    suspend fun add(r: Record) = lock.withLock { loadLocked(); save(listOf(r) + _list.value) }
    suspend fun remove(id: String) = lock.withLock { loadLocked(); save(_list.value.filter { it.id != id }) }

    private suspend fun loadLocked() {
        if (loaded) return
        _list.value = withContext(Dispatchers.IO) {
            if (!file.exists()) emptyList()
            else try {
                val a = JSONArray(file.readText()); List(a.length()) { recordFrom(a.getJSONObject(it)) }
            } catch (_: Exception) {
                file.copyTo(File(file.path + ".broken"), overwrite = true)   // 못 읽어도 원본은 남겨 둠
                emptyList()
            }
        }
        loaded = true
    }

    private suspend fun save(l: List<Record>) {
        withContext(Dispatchers.IO) {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(JSONArray().apply { l.forEach { put(it.toJson()) } }.toString())
            if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
        }
        _list.value = l
    }
}
