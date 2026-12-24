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
    /** PC의 AI만 연결돼 있을 때: PC에서 묻기 · 앱에서 바로 받기 */
    data object Ways : AdvicePage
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
    /** 내 PC의 프로그램: LM Studio(아니면 Ollama) */
    var lm by mutableStateOf(false); private set
    /** 주소를 직접 넣기 */
    var manual by mutableStateOf(false); private set
    /** 와이파이에서 찾은 주소들 */
    var found by mutableStateOf<List<String>>(emptyList()); private set
    /** 그 PC가 키를 달라고 함 */
    var locked by mutableStateOf(false); private set
    /** 설정의 AI 연결에서 AI를 정하러 옴 (추출 기록 없이) */
    var setting by mutableStateOf(false); private set
    private val pals get() = pour.link.state.value.pals.isNotEmpty()
    private var job: Job? = null

    init { viewModelScope.launch { ai = withContext(Dispatchers.IO) { pour.myAi.read() } } }

    /** 연결할 때 적고 고른 이름. 답을 준 AI로 기록에 남음 */
    val who get() = ai?.kind?.who.orEmpty()
    val waiting get() = page == AdvicePage.Wait

    fun open(r: Record) { if (page != null || asking) return; setting = false; if (id != r.id) question = ""; id = r.id; raw = null; fail = null; if (r.counsel != null) page = AdvicePage.Show else begin() }
    /** 설정에서 조언해 줄 AI 정하기 */
    fun choose() { if (page != null || asking) return; setting = true; clear(); page = AdvicePage.Pick }
    fun begin() { page = null; if (ai == null) page = if (pals) AdvicePage.Ways else AdvicePage.Pick else asking = true }
    fun toPick() { page = AdvicePage.Pick }
    fun shut() { asking = false }
    fun change() { asking = false; page = AdvicePage.Pick }
    fun close() { job?.cancel(); job = null; busy = false; asking = false; page = null; setting = false; clear() }
    private fun clear() { key = ""; addr = ""; models = emptyList(); error = ""; found = emptyList(); locked = false; manual = false }
    fun back() { when (page) {
        is AdvicePage.Join -> { job?.cancel(); busy = false; clear(); page = AdvicePage.Pick }
        AdvicePage.Pick -> if (setting) close() else { page = if (ai == null && pals) AdvicePage.Ways else null; asking = ai != null }
        AdvicePage.Wait -> { job?.cancel(); page = null; asking = true }
        else -> close()
    } }

    // ---------- 내 AI 정하기 ----------
    fun join(k: AiKind) { clear(); val old = ai?.takeIf { it.kind == k }; addr = if (!k.typed) "" else old?.base ?: ""; key = old?.key.orEmpty(); manual = addr.isNotEmpty(); locked = k == AiKind.PC && key.isNotEmpty(); if (old != null && k == AiKind.PC) lm = old.base.endsWith(":1234/v1"); page = AdvicePage.Join(k) }
    fun program(l: Boolean) { if (lm == l || busy) return; lm = l; models = emptyList(); found = emptyList(); error = ""; if (':' in addr) addr = "" }
    fun byHand() { manual = true; error = ""; found = emptyList() }
    /** 저장해 둔 키는 저장할 때의 그 PC에만 보냄 */
    fun take(a: String) { addr = a; if ("http://$a/v1" != ai?.base) key = ""; check() }
    /** 같은 와이파이에서 내 PC 찾기 */
    fun find() {
        if (busy) return; val home = pour.home; if (home == null) { error = "와이파이에 연결한 뒤 다시 찾아 주세요"; return }
        busy = true; error = ""; found = emptyList(); models = emptyList(); manual = false; addr = ""; val port = pour.pcPort(lm)
        job = viewModelScope.launch {
            val l = findPc(home, port).map { "$it:$port" }; busy = false
            when (l.size) { 0 -> error = "같은 와이파이에서 ${if (lm) "LM Studio" else "Ollama"}를 찾지 못했어요. 위의 설정을 켰는지 확인해 주세요"; 1 -> { found = l; take(l[0]) }; else -> found = l }
        }
    }
    fun rejoin() { ai?.let { join(it.kind) } ?: run { page = AdvicePage.Pick } }
    fun addr(s: String) { addr = s; models = emptyList(); error = "" }
    fun key(s: String) { key = s.filterNot { it.isWhitespace() || it.isISOControl() || it.category == CharCategory.FORMAT }; models = emptyList(); error = "" }
    fun check() {
        val k = (page as? AdvicePage.Join)?.kind ?: return; if (busy) return
        if (!k.typed && key.isEmpty()) { error = "API 키를 넣어 주세요"; return }
        if (key.any { it.code !in 33..126 }) { error = "API 키를 다시 확인해 주세요"; return }
        busy = true; error = ""
        job = viewModelScope.launch {
            try {
                val l = if (k.typed) places(k, addr).let { if (lm) it.reversed() else it } else listOf(pour.aiBase(k)); var last: AiFail? = null
                for (p in l) { try { models = pour.caller.models(MyAi(k, p, "", key)); place = p; last = null; break } catch (e: AiFail) { if (last == null || !e.away) last = e } }
                last?.let { throw it }
                pick = models.indexOfFirst { it.first == ai?.takeIf { a -> a.kind == k }?.model }.coerceAtLeast(0)
            } catch (e: AiFail) { error = e.message.orEmpty(); if (e.locked && k == AiKind.PC) locked = true }
            busy = false
        }
    }
    fun use() {
        val k = (page as? AdvicePage.Join)?.kind ?: return; val m = models.getOrNull(pick) ?: return; val a = MyAi(k, place, m.first, key)
        ai = a; clear(); page = null; if (setting) setting = false else asking = true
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
