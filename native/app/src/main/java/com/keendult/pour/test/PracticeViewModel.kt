package com.keendult.pour.test

import com.keendult.pour.test.data.points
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
    val live: Boolean, val samples: List<Sample> = emptyList(), val score: Int = 0, val said: String = "", val saved: Boolean = true,
)
/** 지난 유량 연습 한 번. [s] = 0.5초마다의 유량 */
data class Trained(val at: Long, val score: Int, val s: List<Sample>)
/** 맛 맞히기. [open] = 로스터리 노트를 연 뒤 */
data class TasteUi(val record: Record, val bean: Bean?, val picks: List<String> = emptyList(), val open: NoteMatch? = null)

class PracticeViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    val flavors get() = pour.flavors
    var scores by mutableStateOf<Map<Game, List<Int>>>(emptyMap()); private set
    var top by mutableStateOf(0); private set
    var play by mutableStateOf<PlayUi?>(null); private set
    var taste by mutableStateOf<TasteUi?>(null); private set
    /** 웹은 30번까지만 남기고 최고 점수는 따로 둠 */
    var bests by mutableStateOf<Map<Game, Int>>(emptyMap()); private set
    /** 새것부터 */
    var trains by mutableStateOf<Map<Game, List<Trained>>>(emptyMap()); private set
    /** 지난 유량 연습을 보는 중이면 그 방식 */
    var past by mutableStateOf<Game?>(null)
    /** 유량 연습 방식을 고르는 창 · 아직 내린 커피가 없다는 창 */
    var sheet by mutableStateOf(""); private set
    var from by mutableStateOf<Rect?>(null); private set
    var buzz by mutableStateOf(0); private set
    val open get() = play != null || taste != null || past != null
    /** 붓거나 고르는 중 (끝난 화면은 아님) */
    val busy get() = play?.let { it.step != Practice.Step.END } ?: (taste != null && taste?.open == null)
    /** 노트를 맞혀 본 횟수 (이번에 연 뒤) */
    var revealed by mutableStateOf(0); private set
    private var engine: Practice? = null

    init { viewModelScope.launch { pour.backup.rev.collect { pour.backup.book { JSONObject().put("p", it.optJSONObject("practice")).put("t", it.optJSONObject("train")).toString() }?.let(::JSONObject)?.let { all ->
        val o = all.optJSONObject("p"); val tr = all.optJSONObject("t")
        bests = Game.entries.filter { it.train }.mapNotNull { g -> tr?.optJSONObject(g.key)?.takeIf { !it.isNull("best") }?.let { g to it.optInt("best") } }.toMap()
        trains = Game.entries.filter { it.train }.associateWith { g -> trained(tr?.optJSONObject(g.key)) }
        scores = Game.entries.associateWith { g -> if (g.train) trains[g].orEmpty().map { it.score }.reversed() else o?.optJSONArray(g.key)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONArray(it)?.optInt(1) } }.orEmpty() }; top = o?.optInt("top") ?: 0
    } } } }
    private fun trained(o: JSONObject?): List<Trained> { val l = o?.optJSONArray("list") ?: return emptyList(); return (0 until l.length()).mapNotNull { l.optJSONObject(it) }.map { x -> val s = x.optJSONArray("s"); Trained(x.optLong("d"), x.optInt("score"), if (s == null) emptyList() else (0 until s.length()).mapNotNull { s.optJSONArray(it) }.map { p -> Sample(p.optDouble(0, 0.0), p.optDouble(1, 0.0)) }) } }
    fun best(g: Game) = listOfNotNull(scores[g].orEmpty().maxOrNull(), bests[g]).maxOrNull()
    /** 레시피로 내린 최근 점수 (오래된 것부터) */
    private fun brews(l: List<Record>) = l.sortedByDescending { it.date }.asSequence().filter { !it.demo && it.score != null }.take(5).map { it.score!! }.toList().reversed()
    fun skill(l: List<Record>) = Skill(scores, brews(l), top, top)
    /** 이 추출로 바뀐 실력. 점수가 없거나 체험이면 null */
    fun growth(r: Record): com.keendult.pour.test.ui.Growth? {
        val p = r.points() ?: return null; if (r.demo) return null
        val l = pour.records.list.value; val old = l.filter { it.id != r.id && it.date < r.date }
        val last = old.filter { it.name == r.name && !it.demo }.maxByOrNull { it.date }?.points()?.toMap()
        return com.keendult.pour.test.ui.Growth(Skill(scores, brews(old), top, top), Skill(scores, brews(old + r), top, top), p.map { (n, v) -> Triple(n, v, last?.get(n)?.let { v - it }) })
    }
    /** 보여 줄 레벨업: 오른 단계와 점수 */
    var up by mutableStateOf<Pair<Int, Int>?>(null)
    private val prefs = app.getSharedPreferences("ui", 0)
    private fun reach(n: Int) { top = n; viewModelScope.launch { pour.backup.edit { o -> val p = o.optJSONObject("practice") ?: JSONObject().also { o.put("practice", it) }; p.put("top", maxOf(n, p.optInt("top"))) } } }
    /** 한 번 내리거나 연습할 때마다 많아야 한 단계씩 */
    fun climb(l: List<Record> = pour.records.list.value) { val k = Skill(scores, brews(l)); if (k.level > top) { reach(top + 1); if (pour.cheers) up = top to (k.score ?: 0.0).toInt() } }
    /** 이 기능이 생기기 전이나 백업에 이미 쌓인 실력은 조용히 맞춰 둠 */
    suspend fun settle(again: Boolean = false) {
        if (!again && prefs.getBoolean("levelSeed", false)) return
        pour.backup.load(); pour.records.load(); val p = pour.backup.book { it.optJSONObject("practice")?.optInt("top") ?: 0 }; prefs.edit().putBoolean("levelSeed", true).apply()
        val n = Skill(scores, brews(pour.records.list.value), p).level; if (n > maxOf(top, p)) reach(n)
    }

    fun show(s: String, r: Rect? = null) { from = r; sheet = s }
    fun start(g: Game) {
        sheet = ""; past = null; val e = Practice(g); engine = e; pour.brewing = true
        pour.scale.demoAs { Practice.demo(g, it) }; put(e)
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
        play = PlayUi(e.game, e.step, e.weight, e.flowShown, e.time, e.kept, e.hidden, e.why, s.live && s.isConnected, if (!e.game.train) emptyList() else if (play?.game == e.game && play?.samples?.size == e.flows.size) play!!.samples else e.flows.toList(), e.score, if (e.step == Practice.Step.END) e.said else "", !s.state.value.demo)
    }
    /** 체험 저울 점수는 남기지 않음 */
    internal fun keep(e: Practice) {
        if (pour.scale.state.value.demo) return
        scores = scores + (e.game to scores[e.game].orEmpty() + e.score); viewModelScope.launch { delay(1200); climb() }; val t = System.currentTimeMillis()
        if (e.game.train) {
            var nx = 0.0; val s = e.flows.filter { p -> (p.t >= nx).also { if (it) nx = p.t + .5 } }.map { Sample(Math.round(it.t * 10) / 10.0, Math.round(it.w * 10) / 10.0) }
            trains = trains + (e.game to (listOf(Trained(t, e.score, s)) + trains[e.game].orEmpty()).take(30)); bests = bests + (e.game to maxOf(best(e.game) ?: 0, e.score))
            viewModelScope.launch { pour.backup.edit { o ->
                val tr = o.optJSONObject("train") ?: JSONObject().also { o.put("train", it) }; val m = tr.optJSONObject(e.game.key) ?: JSONObject(); val a = m.optJSONArray("list") ?: JSONArray()
                val one = JSONObject().put("d", t).put("score", e.score).put("s", JSONArray(s.map { JSONArray(listOf(it.t, it.w)) }))
                tr.put(e.game.key, m.put("best", maxOf(e.score, if (m.isNull("best")) 0 else m.optInt("best"))).put("list", JSONArray((listOf(one) + (0 until a.length()).map { a.get(it) }).take(30))))
            } }
            return
        }
        viewModelScope.launch { pour.backup.edit { o ->
            val p = o.optJSONObject("practice") ?: JSONObject().also { o.put("practice", it) }; val a = p.optJSONArray(e.game.key) ?: JSONArray()
            p.put(e.game.key, JSONArray((0 until a.length()).map { a.get(it) }.takeLast(99) + JSONArray(listOf(t, e.score))))
        } }
    }
    fun zero() { engine?.zero() }
    fun again() { play?.let { start(it.game) } }
    fun close() { engine = null; play = null; taste = null; past = null; sheet = ""; if (pour.brewing) { pour.brewing = false; pour.scale.demoAs(f = null) } }
    override fun onCleared() { if (engine != null) close() }

    // ---------- 노트 맞히기 ----------
    fun last(l: List<Record>) = l.firstOrNull { !it.demo && (it.bean != null || it.steps.isNotEmpty() || it.fromScale) }
    fun tasting(r: Record) { sheet = ""; taste = TasteUi(r, pour.shelf.bean(r.beanId)) }
    fun pick(w: String) { val x = taste ?: return; taste = x.copy(picks = if (w in x.picks) x.picks - w else if (x.picks.size < 3) x.picks + w else x.picks) }
    fun reveal() {
        val x = taste ?: return; if (x.picks.isEmpty() || x.open != null) return
        taste = x.copy(open = NoteMatch(x.picks, x.bean?.notes.orEmpty(), flavors)); revealed++
        viewModelScope.launch { pour.records.edit(x.record.id) { it.note((it.flavors + x.picks).distinct().take(6), it.memo.orEmpty()) } }
    }
}
