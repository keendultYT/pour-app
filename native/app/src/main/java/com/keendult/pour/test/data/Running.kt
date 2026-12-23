package com.keendult.pour.test.data

import com.keendult.pour.test.scale.n
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** 내리다 만 것 하나. [at] = 마지막으로 적은 때 */
class Kept(val o: JSONObject) {
    val kind: String get() = o.optString("kind")
    val at get() = o.optLong("at")
    val name: String get() = o.optString("name")
    val where: String get() = o.optString("where")
    val run: JSONObject get() = o.optJSONObject("run") ?: JSONObject()
    val t get() = run.n("t") ?: 0.0
    val weight get() = run.n("weight") ?: 0.0
    val offset get() = run.n("offset") ?: 0.0
    val poured get() = run.n("peak") ?: 0.0
    val paused get() = run.optBoolean("paused")
    /** 꺼진 뒤 흐른 초. 일시정지였으면 시계는 멈춰 있음 */
    fun ago(now: Long = System.currentTimeMillis()) = ((now - at) / 1000.0).coerceAtLeast(0.0)
    fun time(now: Long = System.currentTimeMillis()) = if (paused || run.optString("phase") == "BYPASS") t else t + ago(now)
    /** 시간이 많이 지나 이어 갈 수 없음 */
    fun old(now: Long = System.currentTimeMillis()) = ago(now) > 10 * 60
    val worth get() = at > 0 && t >= 5 && poured > 10

    companion object { const val BOOK = "book"; const val SCALE = "scale"; const val FREE = "free" }
}

/** 내리는 동안 지금 상태를 2초마다 파일에 적어 둠. 앱이 꺼져도 다시 열면 이어 가거나 거기까지 저장할 수 있음 (시안 mock/start-keep) */
class Running(dir: File) {
    private val file = File(dir, "running.json")
    private val io = Executors.newSingleThreadExecutor { Thread(it, "running").apply { isDaemon = true } }
    private var last = -9.0
    /** 지금 적고 있는 추출이 있음 */
    var on = false; private set

    fun tick(now: Double, what: () -> JSONObject) {
        if (on && now - last in 0.0..2.0) return
        on = true; last = now
        val o = what().put("at", System.currentTimeMillis())
        io.execute { try { val tmp = File(file.path + ".tmp"); tmp.writeText(o.toString()); tmp.renameTo(file) } catch (_: Exception) {} }
    }
    /** 이어 가거나 저장하는 중: 끝나면 파일도 지워짐 */
    fun take() { on = true; last = -9.0 }
    /** 끝났거나 취소함 */
    fun done() { if (on) { on = false; clear() } }
    /** 화면이 닫혀 더 적지 않음. 파일은 남겨 둠 */
    fun leave() { on = false }
    fun clear() { io.execute { file.delete() } }
    fun read(): Kept? = io.submit<Kept?> { try { if (file.exists()) Kept(JSONObject(file.readText())).takeIf { it.worth } else null } catch (_: Exception) { null } }.get()
}
