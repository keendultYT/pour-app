package com.keendult.pour.test.watch

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.core.content.edit
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.recordFrom
import com.keendult.pour.test.scale.kept
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class On { OFF, JOINING, ON }
data class WatchState(
    /** 연결해 둔 워치 이름. 없으면 빈칸 */ val name: String = "", val on: On = On.OFF,
    /** 사람이 찾는 중 */ val looking: Boolean = false, val found: List<Seen> = emptyList(), /** 찾기나 연결이 안 된 까닭 */ val trouble: String = "",
    val buzz: Boolean = true, val tap: Boolean = true,
    /** 워치에 담긴 내 레시피 수. 아직이면 null */ val recipes: Int? = null, /** 마지막으로 기록을 확인한 때 */ val at: Long = 0, /** 그때 가져온 수 */ val got: Int = 0,
)

/**
 * 폰 쪽 워치 연결. 워치가 '폰에 연결' 화면에서 신호를 내보내면 폰이 가서 붙음.
 * 블루투스 주소는 켤 때마다 바뀔 수 있어서, 연결한 뒤 워치가 알려 주는 번호로 내 워치인지 확인함.
 */
class WatchLink(
    private val air: Air, private val prefs: SharedPreferences, private val scope: CoroutineScope,
    /** 아직 안 읽었으면 null */ private val mine: () -> List<Recipe>?, /** 새로 들어온 수 */ private val keep: suspend (List<Record>) -> Int, /** 물을 붓는 중 */ private val busy: () -> Boolean,
) {
    var say: (String) -> Unit = {}
    var log: (String) -> Unit = {}
    private val _state = MutableStateFlow(WatchState(prefs.getString("name", "").orEmpty(), buzz = prefs.getBoolean("buzz", true), tap = prefs.getBoolean("tap", true), at = prefs.getLong("at", 0)))
    val state = _state.asStateFlow()
    private val id get() = prefs.getString("id", null)
    private fun now() = SystemClock.elapsedRealtime()

    private var seen = false
    private var loop: Job? = null
    private var picked: Seen? = null
    private var scanning = false
    private var lostAt = -1_000_000L
    private var stop: Job? = null
    private var guard: Job? = null
    /** 내 워치가 아니었던 주소 → 다시 물어봐도 되는 때 */
    private val skip = HashMap<String, Long>()

    // ---------- 찾기 ----------
    /** 앱이 화면에 보이는지. 안 보이면 새로 찾지 않고, 내리는 중이 아니면 1분 뒤에 놓아 줌 */
    fun visible(v: Boolean) {
        if (seen == v) return; seen = v; stop?.cancel()
        if (v) loop = scope.launch { while (true) { tick(); delay(1000) } }
        else { loop?.cancel(); quiet(); _state.update { it.copy(looking = false) }; stop = scope.launch { do delay(60_000) while (busy()); drop() } }
    }
    private fun quiet() { if (scanning) { scanning = false; air.hush() } }
    private fun tick() {
        val s = _state.value
        if (s.on == On.ON) { send(); return }
        if (s.on != On.OFF || s.looking) return
        // 붓는 동안에는 저울 신호가 밀리지 않게 찾지 않음. 방금 끊긴 워치만 30초 동안 다시 찾음
        val want = id != null && air.ready && (!busy() || now() - lostAt < 30_000)
        if (want && !scanning) scanning = air.scan(false) { d -> if (now() > (skip[d.address] ?: 0)) join(d) } else if (!want) quiet()
    }
    fun look() {
        if (_state.value.on != On.OFF) return; quiet()
        if (!air.ready) { _state.update { it.copy(trouble = "블루투스를 켜 주세요", looking = false) }; return }
        if (air.placeOff) { _state.update { it.copy(trouble = "이 폰은 위치가 켜져 있어야 워치가 보여요. 폰 설정에서 위치를 켜 주세요", looking = false) }; return }
        _state.update { it.copy(looking = true, found = emptyList(), trouble = "") }
        scanning = air.scan(true) { d -> if (_state.value.looking) _state.update { s -> s.copy(found = s.found.filter { it.address != d.address } + d) } }
        if (!scanning) { _state.update { it.copy(looking = false, trouble = "지금은 찾을 수 없어요. 블루투스를 껐다 켜 주세요") }; return }
        val mark = Any(); hunt = mark
        scope.launch { delay(30_000); if (hunt === mark && _state.value.looking) { quiet(); _state.update { it.copy(looking = false, trouble = if (it.found.isEmpty()) "워치를 찾지 못했어요. 워치에 '폰 기다리는 중'이 보이는지 확인해 주세요" else "") } } }
    }
    private var hunt: Any? = null
    fun unlook() { hunt = null; if (_state.value.looking) { quiet(); _state.update { it.copy(looking = false) } } }
    fun pick(d: Seen) { hunt = null; picked = d; join(d) }

    // ---------- 연결 ----------
    private var line: Any? = null
    private fun join(d: Seen) {
        quiet(); val me = Any(); line = me; known = false; room = 20
        _state.update { it.copy(on = On.JOINING, looking = false, trouble = "") }
        guard?.cancel(); guard = scope.launch { delay(15_000); if (line === me && _state.value.on == On.JOINING) { skip[d.address] = now() + 20_000; fail("워치와 연결하지 못했어요. 워치의 더블블룸이 최신인지 확인하고 다시 해 주세요") } }
        air.join(d.address, { if (line === me) { room = it; reset(); ask(JSONObject().put("t", "hello")) } }, { if (line === me) heard(d, it) }) { if (line === me) gone() }
    }
    private fun fail(why: String) { val byHand = picked != null; end(); if (byHand) _state.update { it.copy(trouble = why) } }
    private fun end() { line = null; picked = null; known = false; guard?.cancel(); air.leave(); reset(); _state.update { it.copy(on = On.OFF) } }
    private fun gone() {
        if (_state.value.on == On.ON) { log("끊김"); lostAt = now(); end(); if (busy()) say("워치와 끊겼어요 · 추출은 계속돼요") } else fail("워치와 연결하지 못했어요. 다시 해 주세요")
    }
    private fun drop() { if (_state.value.on != On.OFF) end() }
    fun forget() { end(); quiet(); skip.clear(); prefs.edit { remove("id"); remove("name"); remove("at") }; _state.update { WatchState(buzz = it.buzz, tap = it.tap) } }

    // ---------- 설정 ----------
    fun buzz(on: Boolean) { prefs.edit { putBoolean("buzz", on) }; _state.update { it.copy(buzz = on) }; if (known) set() }
    fun tap(on: Boolean) { prefs.edit { putBoolean("tap", on) }; _state.update { it.copy(tap = on) } }
    fun test() { if (known) ask(JSONObject().put("t", "test")) }
    private fun set() = ask(JSONObject().put("t", "set").put("buzz", _state.value.buzz))

    // ---------- 보내기 ----------
    private var room = 20
    private var known = false
    private val queue = ArrayDeque<ByteArray>()
    private var writing: Any? = null
    private var pend: ByteArray? = null
    private var text: ByteArray? = null
    private var turn = false
    private fun reset() { queue.clear(); writing = null; pend = null; text = null; last = null; saidText = ""; idle = true; act = null; inbox = Wire.Join(Wire.UP); mail.clear() }
    private fun ask(o: JSONObject) { queue += Wire.frames(o, room, Wire.DOWN); pump() }
    /** 지금 상태가 먼저, 레시피 같은 큰 것은 그 사이사이에 */
    private fun pump() {
        if (writing != null || line == null) return
        val b: ByteArray; val sure: Boolean
        if (text != null) { b = text!!; text = null; sure = true } else if (pend != null && (turn || queue.isEmpty())) { b = pend!!; pend = null; sure = false } else { b = queue.removeFirstOrNull() ?: return; sure = true }
        turn = sure; val mark = Any(); writing = mark; val me = line
        scope.launch { delay(5000); if (writing === mark && line === me) { air.leave(); gone() } }
        air.write(b, sure) { ok -> if (writing === mark && line === me) { writing = null; if (!ok && sure) { air.leave(); gone() } else pump() } }
    }

    private var last: Tell? = null
    private var lastAt = 0L
    private var saidText = ""
    private var seq = 0
    private var idle = true
    private var act: (() -> Unit)? = null
    /** 지금 보여 줄 것. null이면 폰이 쉬는 중. [press] = 워치에서 단추를 누르면 할 일 */
    fun show(t0: Tell?, press: (() -> Unit)? = null) {
        if (!known) return
        if (t0 == null) { if (!idle) { idle = true; last = null; act = null; pend = null; text = null; saidText = ""; ask(JSONObject().put("t", "idle")) }; return }
        val t = if (_state.value.tap && press != null) t0 else t0.copy(act = ""); act = press.takeIf { t.act.isNotEmpty() }
        val w = last; val m = now(); val turned = w == null || w.code != t.code || w.step != t.step || w.over != t.over
        val same = w != null && !turned && Math.round(w.weight * 10) == Math.round(t.weight * 10) && w.time.toInt() == t.time.toInt()
        val x = listOf(t.name, t.hint, t.sub, t.tone, t.act).joinToString("\u001f")
        if (!turned && x == saidText && (m - lastAt < 200 || same && m - lastAt < 1000)) return
        if (!turned && m - lastAt < 200) return
        if (x != saidText) { saidText = x; text = Wire.words(t) }
        idle = false; last = t; lastAt = m; pend = Wire.state(t, seq++); pump()
    }

    // ---------- 받기 ----------
    private var inbox = Wire.Join(Wire.UP)
    private val mail = ArrayList<Record>()
    private fun heard(d: Seen, b: ByteArray) {
        val o = inbox.add(b) ?: return
        val t = o.optString("t")
        if (t == "hello") { hello(d, o); return }
        if (!known) return
        when (t) {
            "tap" -> if (_state.value.tap) act?.invoke()
            "book" -> _state.update { it.copy(recipes = o.optInt("n")) }
            "rec" -> { val r = o.optJSONObject("r")?.let { try { recordFrom(it) } catch (_: Exception) { null } }; if (r != null) mail += r }
            "end" -> { val l = mail.toList(); mail.clear(); val me = line; scope.launch {
                val n = if (l.isEmpty()) 0 else keep(l)
                val at = System.currentTimeMillis(); prefs.edit { putLong("at", at) }; _state.update { it.copy(at = at, got = n) }
                if (l.isNotEmpty() && line === me && known) ask(JSONObject().put("t", "got").put("ids", JSONArray(l.map { it.id })))
                if (n > 0) { log("기록 ${n}개 가져옴"); say("워치에서 내린 기록 ${n}개를 가져왔어요") }
            } }
        }
    }
    private fun hello(d: Seen, o: JSONObject) {
        val who = o.optString("id"); if (who.isEmpty() || known) return
        if (picked == null && who != id) { skip[d.address] = now() + 600_000; end(); return }   // 옆 사람 워치
        val name = o.optString("name").ifBlank { d.name.ifBlank { "워치" } }.take(40)
        val first = who != id; prefs.edit { putString("id", who); putString("name", name) }
        known = true; picked = null; guard?.cancel(); had = o.optString("book"); sent = null
        _state.update { it.copy(name = name, on = On.ON, trouble = "", recipes = if (o.has("n")) o.optInt("n") else null) }
        log("연결됨"); if (first) say("$name 연결됨"); set(); send(); ask(JSONObject().put("t", "records"))
    }

    // ---------- 내 레시피 담기 ----------
    private var had = ""
    private var sent: List<Recipe>? = null
    private fun send() {
        if (!known || busy()) return
        val l = mine() ?: return; if (l === sent) return; sent = l
        val a = JSONArray(l.filter { it.own }.take(60).map { it.kept() }); val k = Integer.toHexString(a.toString().hashCode()) + "-" + a.length()
        if (k == had) return; had = k
        ask(JSONObject().put("t", "book").put("key", k).put("l", a))
    }
}
