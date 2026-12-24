package com.keendult.pour.test

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.ailink.*
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Record
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AdvicePage {
    /** 물어볼 AI 고르기 */
    data object Pick : AdvicePage
    data class Join(val kind: AiKind) : AdvicePage
    data object Wait : AdvicePage
    data object Show : AdvicePage
}

/** 추출 기록 하나를 내 AI에게 묻고 답을 보여 줌 */
class AdviceViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    var page by mutableStateOf<AdvicePage?>(null); private set
    /** 묻기 전에 뜨는 창 */
    var asking by mutableStateOf(false); private set
    var ai by mutableStateOf<MyAi?>(null); private set
    var id by mutableStateOf(""); private set
    var question by mutableStateOf("")
    /** 조언으로 바꾸지 못한 답 */
    var raw by mutableStateOf<String?>(null); private set
    var fail by mutableStateOf<AiFail?>(null); private set

    var addr by mutableStateOf(""); private set
    var key by mutableStateOf(""); private set
    var models by mutableStateOf<List<Pair<String, String>>>(emptyList()); private set
    var pick by mutableIntStateOf(0)
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf(""); private set
    private var place = ""
    private var job: Job? = null

    init { viewModelScope.launch { ai = withContext(Dispatchers.IO) { pour.myAi.read() } } }

    /** 연결할 때 적고 고른 이름. 답을 준 AI로 기록에 남음 */
    val who get() = ai?.kind?.who.orEmpty()
    val waiting get() = page == AdvicePage.Wait

    fun open(r: Record) { if (page != null || asking) return; if (id != r.id) question = ""; id = r.id; raw = null; fail = null; if (r.counsel != null) page = AdvicePage.Show else begin() }
    fun begin() { page = null; if (ai == null) page = AdvicePage.Pick else asking = true }
    fun shut() { asking = false }
    fun change() { asking = false; page = AdvicePage.Pick }
    fun close() { job?.cancel(); job = null; busy = false; asking = false; page = null; clear() }
    private fun clear() { key = ""; addr = ""; models = emptyList(); error = "" }
    fun back() { when (page) {
        is AdvicePage.Join -> { job?.cancel(); busy = false; clear(); page = AdvicePage.Pick }
        AdvicePage.Pick -> { page = null; asking = ai != null }
        AdvicePage.Wait -> { job?.cancel(); page = null; asking = true }
        else -> close()
    } }

    // ---------- 내 AI 정하기 ----------
    fun join(k: AiKind) { clear(); val old = ai?.takeIf { it.kind == k }; addr = if (!k.typed) "" else old?.base ?: ""; key = old?.key.orEmpty(); page = AdvicePage.Join(k) }
    fun rejoin() { ai?.let { join(it.kind) } ?: run { page = AdvicePage.Pick } }
    fun addr(s: String) { addr = s; models = emptyList(); error = "" }
    fun key(s: String) { key = s.filterNot { it.isWhitespace() || it.isISOControl() }; models = emptyList(); error = "" }
    fun check() {
        val k = (page as? AdvicePage.Join)?.kind ?: return; if (busy) return
        if (!k.typed && key.isEmpty()) { error = "API 키를 넣어 주세요"; return }
        if (key.any { it.code !in 33..126 }) { error = "API 키를 다시 확인해 주세요"; return }
        busy = true; error = ""
        job = viewModelScope.launch {
            try {
                val l = if (k.typed) places(k, addr) else listOf(pour.aiBase(k)); var last: AiFail? = null
                for (p in l) { try { models = pour.caller.models(MyAi(k, p, "", key)); place = p; last = null; break } catch (e: AiFail) { if (last == null || !e.away) last = e } }
                last?.let { throw it }
                pick = models.indexOfFirst { it.first == ai?.takeIf { a -> a.kind == k }?.model }.coerceAtLeast(0)
            } catch (e: AiFail) { error = e.message.orEmpty() }
            busy = false
        }
    }
    fun use() {
        val k = (page as? AdvicePage.Join)?.kind ?: return; val m = models.getOrNull(pick) ?: return; val a = MyAi(k, place, m.first, key)
        ai = a; clear(); page = null; asking = true
        viewModelScope.launch(Dispatchers.IO) { try { pour.myAi.write(a) } catch (_: Exception) { pour.scale.say("이번에만 쓸 수 있어요. 이 폰에 연결을 저장하지 못했어요") } }
    }
    fun forget() { ai = null; viewModelScope.launch(Dispatchers.IO) { pour.myAi.write(null) } }

    // ---------- 묻기 ----------
    fun send(r: Record, base: Recipe?, lines: List<String>) {
        val a = ai ?: return; if (job?.isActive == true && page == AdvicePage.Wait) return
        asking = false; raw = null; fail = null; page = AdvicePage.Wait
        job = viewModelScope.launch {
            try {
                val t = pour.caller.ask(a, counselRule(r, base), counselAsk(lines, question)); val c = counselOf(t, r, base, a.kind.who, System.currentTimeMillis())
                if (c != null) { pour.records.edit(r.id) { it.with(c) }; question = "" } else raw = plain(t)
            } catch (e: AiFail) { fail = e }
            page = AdvicePage.Show
        }
    }
    fun saved(r: Record, x: Recipe) { val c = r.counsel ?: return; viewModelScope.launch { pour.records.edit(r.id) { it.with(c.copy(saved = x.id)) } }; pour.scale.say("내 레시피에 저장했어요") }
}
