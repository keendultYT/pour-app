package com.keendult.pour.test.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 원두와 물. 화면 값은 바로 바뀌고 파일은 뒤에서 차례로 씀 (소분은 봉지마다 저장해야 해서, 사진이 든 큰 보관 파일과 나눠 둠).
 * [mine]: 이 앱에서 고친 것의 id → 백업을 불러올 때 덮어쓰기 전에 물어봄. 바꾸기는 메인 스레드에서만.
 */
class Shelf(private val file: File) {
    constructor(ctx: Context) : this(File(ctx.filesDir, "shelf.json"))

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val _beans = MutableStateFlow<List<Bean>>(emptyList())
    private val _waters = MutableStateFlow<List<Water>>(emptyList())
    val beans = _beans.asStateFlow()
    val waters = _waters.asStateFlow()
    var mine: Set<String> = emptySet(); private set
    @Volatile private var loaded = false
    private val _ready = MutableStateFlow(false)
    val ready = _ready.asStateFlow()

    fun bean(id: String?) = _beans.value.find { it.id == id }
    fun water(id: String?) = _waters.value.find { it.id == id }

    suspend fun load() = lock.withLock {
        if (loaded) return@withLock
        val o = withContext(Dispatchers.IO) {
            if (!file.exists()) JSONObject() else try { JSONObject(file.readText()) } catch (_: Exception) {
                file.copyTo(File(file.path + ".broken"), overwrite = true); JSONObject()
            }
        }
        _beans.value = beansOf(o); _waters.value = watersOf(o)
        mine = (o.optJSONArray("mine") ?: JSONArray()).let { a -> (0 until a.length()).mapTo(HashSet()) { a.getString(it) } }
        loaded = true; _ready.value = true
    }

    fun put(b: Bean) { _beans.value = if (bean(b.id) == null) listOf(b) + _beans.value else _beans.value.map { if (it.id == b.id) b else it }; touch(b.id) }
    fun edit(id: String, f: (Bean) -> Bean) { bean(id)?.let { put(f(it)) } }
    fun removeBean(id: String) { _beans.value = _beans.value.filter { it.id != id }; mine -= id; save() }
    fun put(w: Water) { _waters.value = if (water(w.id) == null) _waters.value + w else _waters.value.map { if (it.id == w.id) w else it }; touch(w.id) }
    fun removeWater(id: String) { _waters.value = _waters.value.filter { it.id != id }; mine -= id; save() }

    /** 추출에 쓴 만큼 뺌. 얼린 봉지는 담을 때 이미 뺐으니 그 봉지만 쓴 것으로 */
    fun take(id: String, no: Int, dose: Double?): List<Use> {
        val b = bean(id) ?: return emptyList()
        b.pack(no)?.let { x -> put(b.usePack(no, System.currentTimeMillis())); return listOf(Use(id, x.g, no)) }
        val g = r1(minOf(b.left, dose ?: 0.0)); if (g <= 0) return emptyList()
        put(b.copy(left = r1(b.left - g))); return listOf(Use(id, g))
    }
    fun giveBack(uses: List<Use>) = uses.forEach { u -> edit(u.id) { if (u.pack > 0) it.usePack(u.pack, null) else it.copy(left = r1(it.left + u.g)) } }

    private fun touch(id: String) { mine += id; save() }

    /** 이 앱에서 고쳤는데 백업의 내용과 다른 것들의 이름 */
    fun clashes(o: JSONObject): List<String> {
        val nb = beansOf(o).associateBy { it.id }; val nw = watersOf(o).associateBy { it.id }
        return _beans.value.filter { it.id in mine && nb[it.id].let { n -> n != null && n != it } }.map { it.label } +
            _waters.value.filter { it.id in mine && nw[it.id].let { n -> n != null && n != it } }.map { it.name }
    }

    /** [replace] 같은 것은 백업 쪽으로, [keepMine] 이 앱에서 고친 것은 그대로 둠 */
    suspend fun merge(o: JSONObject, replace: Boolean, keepMine: Boolean) {
        load()
        fun <T> join(old: List<T>, new: List<T>, id: (T) -> String): List<T> {
            val m = LinkedHashMap<String, T>(); old.forEach { m[id(it)] = it }
            new.forEach { val k = id(it); if (k !in m) m[k] = it else if (replace && !(keepMine && k in mine)) { m[k] = it; mine -= k } }
            return m.values.toList()
        }
        _beans.value = join(_beans.value, beansOf(o)) { it.id }
        _waters.value = join(_waters.value, watersOf(o)) { it.id }
        lock.withLock { write() }
    }

    fun into(o: JSONObject) {
        o.put("beans", JSONArray().apply { _beans.value.forEach { put(it.toJson()) } })
        o.put("waters", JSONArray().apply { _waters.value.forEach { put(it.toJson()) } })
    }

    suspend fun flush() = lock.withLock { write() }
    private fun save() { scope.launch { flush() } }
    private suspend fun write() {
        if (!loaded) return
        val m = mine
        withContext(Dispatchers.IO) {
            val o = JSONObject().apply { into(this); put("mine", JSONArray(m)) }
            val tmp = File(file.path + ".tmp")
            tmp.writeText(o.toString())
            if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
        }
    }
}

private fun <T> read(o: JSONObject, k: String, f: (JSONObject) -> T): List<T> =
    (o.optJSONArray(k) ?: JSONArray()).let { a -> (0 until a.length()).mapNotNull { i -> try { a.optJSONObject(i)?.let(f) } catch (_: Exception) { null } } }
private fun beansOf(o: JSONObject) = read(o, "beans", ::beanFrom)
private fun watersOf(o: JSONObject) = read(o, "waters", ::waterFrom)
