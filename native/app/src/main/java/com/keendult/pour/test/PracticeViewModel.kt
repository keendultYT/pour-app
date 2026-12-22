package com.keendult.pour.test

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.*
import com.keendult.pour.test.scale.*
import com.keendult.pour.test.scale.Sample
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class PlayUi(
    val game: Game, val step: Practice.Step, val weight: Double, val flow: Double, val time: Double, val kept: Double, val hidden: Boolean, val why: String,
    val live: Boolean, val samples: List<Sample> = emptyList(), val target: Ghost? = null, val score: Int = 0, val said: String = "", val saved: Boolean = true,
)
/** 맛 맞히기. [open] = 로스터리 노트를 연 뒤 */
data class TasteUi(val record: Record, val bean: Bean?, val picks: List<String> = emptyList(), val open: NoteMatch? = null)

class PracticeViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    val flavors get() = pour.flavors
    var scores by mutableStateOf<Map<Game, List<Int>>>(emptyMap()); private set
    var top by mutableStateOf(0); private set
    var play by mutableStateOf<PlayUi?>(null); private set
    var taste by mutableStateOf<TasteUi?>(null); private set
    /** 따라 그릴 그래프를 고르는 창 · 아직 내린 커피가 없다는 창 */
    var sheet by mutableStateOf(""); private set
    var from by mutableStateOf<Rect?>(null); private set
    var buzz by mutableStateOf(0); private set
    val open get() = play != null || taste != null
    private var engine: Practice? = null; private var ghost: Ghost? = null

    init { viewModelScope.launch { pour.backup.rev.collect { pour.backup.book { it.optJSONObject("practice")?.toString() }?.let(::JSONObject)?.let { o ->
        scores = Game.entries.associateWith { g -> o.optJSONArray(g.key)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONArray(it)?.optInt(1) } }.orEmpty() }; top = o.optInt("top")
    } } } }
    /** 레시피로 내린 최근 점수 (오래된 것부터) */
    private fun brews(l: List<Record>) = l.asSequence().filter { !it.demo && it.score != null }.take(5).map { it.score!! }.toList().reversed()
    fun skill(l: List<Record>) = Skill(scores, brews(l), top)

    fun show(s: String, r: Rect? = null) { from = r; sheet = s }
    fun start(g: Game, target: Ghost? = null) {
        sheet = ""; ghost = target; val e = Practice(g, target); engine = e; pour.brewing = true
        pour.scale.demoAs { Practice.demo(g, it, target) }; put(e)
        viewModelScope.launch {
            var was = e.step
            while (engine === e && e.step != Practice.Step.END) {
                val s = pour.scale; e.tick(SystemClock.elapsedRealtime() / 1000.0, s.raw, s.live && s.isConnected, s.rawAt)
                if (e.step != was) { was = e.step; buzz++; if (e.step == Practice.Step.END) keep(e) }
                put(e); delay(33)
            }
        }
    }
    private fun put(e: Practice) {
        if (engine !== e) return; val s = pour.scale
        play = PlayUi(e.game, e.step, e.weight, e.flowShown, e.time, e.kept, e.hidden, e.why, s.live && s.isConnected, if (e.game != Game.LINE) emptyList() else if (play?.samples?.size == e.samples.size) play!!.samples else e.samples.toList(), e.target, e.score, if (e.step == Practice.Step.END) e.said else "", !s.state.value.demo)
    }
    /** 체험 저울 점수는 남기지 않음 */
    private fun keep(e: Practice) {
        if (pour.scale.state.value.demo) return
        scores = scores + (e.game to scores[e.game].orEmpty() + e.score); val lv = skill(pour.records.list.value).level; val t = System.currentTimeMillis()
        viewModelScope.launch { pour.backup.edit { o ->
            val p = o.optJSONObject("practice") ?: JSONObject().also { o.put("practice", it) }; val a = p.optJSONArray(e.game.key) ?: JSONArray()
            p.put(e.game.key, JSONArray((0 until a.length()).map { a.get(it) }.takeLast(99) + JSONArray(listOf(t, e.score)))).put("top", maxOf(lv, p.optInt("top")))
        } }
    }
    fun zero() { engine?.zero() }
    fun finish() { engine?.finish() }
    fun again() { play?.let { start(it.game, ghost) } }
    fun close() { engine = null; play = null; taste = null; sheet = ""; if (pour.brewing) { pour.brewing = false; pour.scale.demoAs(f = null) } }
    override fun onCleared() { if (engine != null) close() }

    // ---------- 노트 맞히기 ----------
    fun last(l: List<Record>) = l.firstOrNull { !it.demo && (it.bean != null || it.steps.isNotEmpty() || it.fromScale) }
    fun tasting(r: Record) { sheet = ""; taste = TasteUi(r, pour.shelf.bean(r.beanId)) }
    fun pick(w: String) { val x = taste ?: return; taste = x.copy(picks = if (w in x.picks) x.picks - w else if (x.picks.size < 3) x.picks + w else x.picks) }
    fun reveal() {
        val x = taste ?: return; if (x.picks.isEmpty() || x.open != null) return
        taste = x.copy(open = NoteMatch(x.picks, x.bean?.notes.orEmpty(), flavors))
        viewModelScope.launch { pour.records.edit(x.record.id) { it.note((it.flavors + x.picks).distinct().take(6), it.memo.orEmpty()) } }
    }
}
