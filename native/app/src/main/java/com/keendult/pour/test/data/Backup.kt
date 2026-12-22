package com.keendult.pour.test.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 항목별 개수 (화면에 보여 줄 것) */
data class Counts(val records: Int = 0, val recipes: Int = 0, val beans: Int = 0, val waters: Int = 0, val cuppings: Int = 0, val grinds: Int = 0) {
    val kept get() = listOf("레시피" to recipes, "원두" to beans, "물" to waters, "커핑" to cuppings, "입자 분석" to grinds).filter { it.second > 0 }
}

class BadBackup(message: String) : Exception(message)

/** 읽어 들였지만 아직 합치지 않은 백업 */
data class Incoming(internal val rest: JSONObject, val records: List<Record>, val skipped: Int, val clashes: List<String> = emptyList()) {
    val saved = rest.optLong("saved")
    val counts = countsOf(rest, records.size)
}

private fun countsOf(o: JSONObject, records: Int): Counts {
    fun n(k: String) = o.optJSONArray(k)?.length() ?: 0
    return Counts(records, n("recipes"), n("beans"), n("waters"), n("cuppings"), n("grindscope"))
}

/**
 * 웹 앱 백업(v3)과 주고받기. 추출 기록은 [Records], 원두·물은 [Shelf]로 가고, 아직 화면이 없는 나머지(레시피·커핑·입자 분석·설정)는
 * 받은 모양 그대로 보관했다가 내보낼 때 다시 넣음 → 새 앱을 거쳐도 잃는 게 없음.
 */
class Backup(private val file: File, private val records: Records, private val shelf: Shelf) {
    constructor(ctx: Context, records: Records, shelf: Shelf) : this(File(ctx.filesDir, "web.json"), records, shelf)

    private val lock = Mutex()
    private var rest: JSONObject? = null
    private val _kept = MutableStateFlow(Counts())
    val kept = _kept.asStateFlow()

    suspend fun load() = lock.withLock { loadLocked(); Unit }
    /** 보관한 레시피 (읽기만) */
    suspend fun recipes(): JSONArray = lock.withLock { loadLocked().optJSONArray("recipes") ?: JSONArray() }

    suspend fun read(text: String): Incoming = shelf.load().let { withContext(Dispatchers.Default) {
        val o = try { JSONObject(text.removePrefix("\uFEFF")) } catch (_: Exception) { throw BadBackup("백업 파일을 읽지 못했어요") }
        if (o.optString("app") != "pour-guide") throw BadBackup("Pour 백업 파일이 아니에요")
        val h = o.optJSONArray("history") ?: JSONArray()
        var bad = 0
        val list = (0 until h.length()).mapNotNull { i -> try { recordFrom(h.getJSONObject(i)) } catch (_: Exception) { bad++; null } }
        o.remove("history")
        Incoming(o, list, bad, shelf.clashes(o))
    } }

    /** 합치기. 같은 것은 더 나중에 저장한 쪽이 남음. 이 앱에만 있는 것은 지우지 않음. 새로 들어온 기록 수를 돌려줌 */
    suspend fun apply(n: Incoming, keepMine: Boolean = true): Int = lock.withLock {
        val old = loadLocked()
        val newer = n.saved >= old.optLong("saved")
        val out = withContext(Dispatchers.Default) { mergeRest(old, n.rest, newer) }
        shelf.merge(n.rest, newer, keepMine); out.remove("beans"); out.remove("waters")
        withContext(Dispatchers.IO) { write(out) }
        rest = out; _kept.value = countsOf(out, 0)
        records.merge(n.records, newer)
    }

    suspend fun export(now: Long): String = lock.withLock {
        val base = loadLocked()
        records.load(); shelf.load()
        withContext(Dispatchers.Default) {
            val o = JSONObject().put("app", "pour-guide").put("v", 3).put("saved", now)
            for (k in base.keys()) if (!o.has(k)) o.put(k, base.get(k))
            shelf.into(o)
            o.put("history", JSONArray().apply { records.list.value.forEach { put(it.toJson()) } }).toString()
        }
    }

    private suspend fun loadLocked(): JSONObject = rest ?: withContext(Dispatchers.IO) {
        if (!file.exists()) JSONObject() else try { JSONObject(file.readText()) } catch (_: Exception) {
            file.copyTo(File(file.path + ".broken"), overwrite = true); JSONObject()
        }
    }.also { o ->
        // 0.4가 여기 보관하던 원두·물은 제자리로
        if (o.has("beans") || o.has("waters")) { shelf.merge(o, replace = false, keepMine = true); o.remove("beans"); o.remove("waters"); withContext(Dispatchers.IO) { write(o) } }
        rest = o; _kept.value = countsOf(o, 0)
    }

    private fun write(o: JSONObject) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
    }
}

private fun mergeRest(old: JSONObject, new: JSONObject, newer: Boolean): JSONObject {
    val out = JSONObject()
    for (k in old.keys()) out.put(k, old.get(k))
    for (k in new.keys()) {
        val a = out.opt(k); val b = new.get(k)
        out.put(k, when {
            a == null || a == JSONObject.NULL -> b
            b == JSONObject.NULL -> a
            a is JSONArray && b is JSONArray && (hasIds(a) || hasIds(b)) -> byId(a, b, newer)
            a is JSONObject && b is JSONObject -> JSONObject().apply {
                val (first, last) = if (newer) a to b else b to a
                for (q in first.keys()) put(q, first.get(q)); for (q in last.keys()) put(q, last.get(q))
            }
            newer -> b
            else -> a
        })
    }
    return out
}

private fun hasIds(a: JSONArray) = a.length() > 0 && a.optJSONObject(0)?.has("id") == true
private fun byId(a: JSONArray, b: JSONArray, newer: Boolean): JSONArray {
    val m = LinkedHashMap<String, JSONObject>()
    fun add(l: JSONArray, over: Boolean) { for (i in 0 until l.length()) l.optJSONObject(i)?.let { o -> val id = o.optString("id"); if (over || id !in m) m[id] = o } }
    add(a, true); add(b, newer)
    return JSONArray().apply { m.values.forEach { put(it) } }
}
