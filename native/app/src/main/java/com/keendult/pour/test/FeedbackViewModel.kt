package com.keendult.pour.test

import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.BETA
import com.keendult.pour.test.data.NetError
import com.keendult.pour.test.scale.Link
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** 의견 보내기 (시안 mock/feedback-app). 서버는 pour-guide worker/worker.js 의 /feedback */
class FeedbackViewModel(app: Application) : AndroidViewModel(app) {
    enum class Step { FORM, CRASH, PREVIEW, SENT, KEPT }

    private val pour = app as PourApp
    private val prefs = app.getSharedPreferences("feedback", 0)
    private val box = File(app.filesDir, "feedback")

    var step by mutableStateOf<Step?>(null); private set
    private var from = Step.FORM
    var kind by mutableStateOf("bad"); private set
    var place by mutableStateOf<String?>(null); private set
    var text by mutableStateOf("")
    var reply by mutableStateOf(prefs.getString("reply", "").orEmpty())
    var details by mutableStateOf(false)
    var withLog by mutableStateOf(true)
    var withSignal by mutableStateOf(true)
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf(""); private set
    var number by mutableStateOf(0); private set
    private var screen = ""
    private var fell: String? = null

    init { viewModelScope.launch { fell = withContext(Dispatchers.IO) { pour.trail.crash() }; if (fell != null && step == null) step = Step.CRASH } }

    /** 적다가 닫은 글은 그대로 남아 있음 */
    fun open(at: String? = null) { if (at != null) { kind = "bad"; pickPlace(at) }; error = ""; details = false; step = Step.FORM }
    /** AI 조언의 이상한 답: 답을 채워 두고, 보내는 것은 사용자가 */
    fun tell(at: String, t: String) { open(at); if (t !in text) text = (if (text.isBlank()) t else text.trim() + "\n\n" + t).take(2000) }
    fun pickKind(k: String) { kind = k }
    fun pickPlace(p: String) { place = p }
    fun screen(s: String) { screen = s }
    val aboutScale get() = place == SCALE
    val crashing get() = step == Step.CRASH || step == Step.PREVIEW && from == Step.CRASH

    /** 같이 보내는 정보. 화면에 보이는 것과 보내는 것이 같음 */
    fun info(): List<Pair<String, String>> {
        val s = pour.scale.state.value; val m = pour.cup.state.value
        val scale = listOfNotNull(if (s.link == Link.ON) "${s.label} 연결됨" else if (s.link == Link.CONNECTING) "${s.label} 연결 중" else "연결 안 됨", if (m.link == Link.ON) "컵 저울 ${m.label}" else null).joinToString(" · ")
        return listOf("앱" to BuildConfig.VERSION_NAME, "폰" to "${Build.MANUFACTURER} ${Build.MODEL} · 안드로이드 ${Build.VERSION.RELEASE}", "화면" to screen, "저울" to scale)
    }
    private fun body(): JSONObject {
        val i = info().toMap()
        return JSONObject().put("kind", if (crashing) "crash" else kind).put("text", text.trim()).put("app", i["앱"]).put("phone", i["폰"]).put("screen", i["화면"]).put("scale", i["저울"]).apply {
            if (crashing) put("crash", fell.orEmpty()) else { place?.let { put("place", it) }; if (reply.isNotBlank()) put("reply", reply.trim()); if (aboutScale && withSignal) put("signal", pour.scale.signals()) }
            if (withLog || crashing) put("log", pour.trail.text())
        }
    }
    /** 보낼 내용 전부 보기 */
    fun preview(): String { val b = body(); return listOf("app" to "앱", "phone" to "폰", "screen" to "화면", "scale" to "저울", "place" to "어디에서", "text" to "내용", "reply" to "답장 받을 곳", "crash" to "꺼진 기록", "signal" to "저울 신호", "log" to "앱 사용 로그").mapNotNull { (k, t) -> b.optString(k).ifEmpty { null }?.let { if (k in LONG) "[$t]\n$it" else "$t: $it" } }.joinToString("\n\n") }
    fun showAll() { from = if (step == Step.CRASH) Step.CRASH else Step.FORM; step = Step.PREVIEW }
    fun back() { step = from }

    fun close() { if (busy) return; if (crashing) drop(); step = null }
    private fun drop() { fell = null; text = ""; viewModelScope.launch(Dispatchers.IO) { pour.trail.crashSeen() } }

    fun send() {
        if (busy || !crashing && text.isBlank()) return
        val fall = crashing; val b = body().put("cid", UUID.randomUUID().toString())
        busy = true; error = ""
        if (!fall) prefs.edit { putString("reply", reply.trim()) }
        viewModelScope.launch {
            try { number = pour.net.call("/feedback", b, BETA).optInt("id"); step = Step.SENT }
            catch (e: NetError) { if (e.code in REFUSED) { error = e.message.orEmpty(); busy = false; return@launch }; withContext(Dispatchers.IO) { box.mkdirs(); File(box, "${System.currentTimeMillis()}.json").writeText(b.toString()) }; step = Step.KEPT; watch() }
            if (fall) drop() else { text = ""; place = null; kind = "bad" }
            busy = false
        }
    }

    // ---------- 못 보낸 것 ----------
    private var job: Job? = null
    private var visible = false
    fun visible(on: Boolean) { visible = on; if (on) watch() else { job?.cancel(); job = null } }
    /** 못 보낸 의견이 있고 앱이 보이는 동안만 1분마다 다시 보냄 */
    private fun watch() {
        if (!visible || job?.isActive == true) return
        job = viewModelScope.launch { while (flush()) delay(60_000) }
    }
    /** 아직 남은 것이 있으면 true */
    private suspend fun flush(): Boolean {
        val l = withContext(Dispatchers.IO) { box.listFiles()?.filter { it.name.endsWith(".json") }?.sortedBy { it.name }.orEmpty() }
        for (f in l) {
            val b = withContext(Dispatchers.IO) { try { JSONObject(f.readText()) } catch (_: Exception) { null } }
            val old = System.currentTimeMillis() - f.lastModified() > 14 * 86_400_000L
            if (b != null && !old) try { pour.net.call("/feedback", b, BETA) } catch (e: NetError) { if (e.code == "too_many" || e.code !in REFUSED) return true }
            withContext(Dispatchers.IO) { f.delete() }
        }
        return false
    }

    companion object {
        const val SCALE = "저울 연결"
        val KINDS = listOf("bad" to "안 돼요", "hard" to "불편해요", "wish" to "바라는 점")
        val HINTS = mapOf("bad" to "무엇을 하다가 어떻게 됐나요?", "hard" to "어떤 점이 불편했나요?", "wish" to "무엇이 있으면 좋을까요?")
        val PLACES = listOf(SCALE, "추출", "기록", "소분 · 라벨", "입자 분석", "커핑", "커뮤니티", "그 밖에")
        private val REFUSED = setOf("too_many", "too_big", "bad_args", "empty")
        private val LONG = setOf("crash", "signal", "log")
    }
}
