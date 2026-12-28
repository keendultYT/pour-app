package com.keendult.pour.test

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 커뮤니티 위에 뜨는 작은 창 */
enum class CmSheet { MORE, REPORT, LINK, FOLLOW, DOWN, RESTORE, WON, GRIND }
/** 화면을 덮는 단계 */
sealed interface CmStep {
    data class One(val e: Entry) : CmStep
    /** 처음 올릴 때 이름 정하기. [record]가 null이면 분쇄도 기록을 올리려던 것 */
    data class Name(val record: String?) : CmStep
    data class Up(val record: String) : CmStep
    data class Done(val e: Entry, val rank: Int?, val reason: String) : CmStep
}
class Won(val recipe: String, val rank: Int, val of: Int, val entry: Entry, /** 위에서부터 */ val ranks: List<Entry> = listOf(entry))

class CommunityViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    private val backup = pour.backup
    private val file = File(app.cacheDir, "week.json")

    var me by mutableStateOf(Me()); private set
    var week by mutableStateOf<Week?>(null); private set
    var busy by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var tab by mutableStateOf("rank")
    var mix by mutableStateOf(true)
    var steps by mutableStateOf<List<CmStep>>(emptyList()); private set
    val step get() = steps.lastOrNull()
    var sheet by mutableStateOf<CmSheet?>(null); internal set
    var from by mutableStateOf<Rect?>(null); private set
    /** 올라가면 커뮤니티 탭을 열라는 뜻 */
    var onList by mutableStateOf(0)
    val flavors get() = pour.flavors
    fun note(r: Record, f: List<String>, m: String) { viewModelScope.launch { pour.records.edit(r.id) { it.note(f, m) } } }
    /** 창이 가리키는 기록 */
    var on by mutableStateOf<Entry?>(null); private set
    var nick by mutableStateOf(Me.random()); private set
    var listed by mutableStateOf(true)
    private var quiet = false
    var withBean by mutableStateOf(true)
    var withBrew by mutableStateOf(true)
    var won by mutableStateOf<Won?>(null); internal set
    /** 올려 둔 것의 열쇠: 기록 번호 → {week, key, beta} */
    private var keys = JSONObject()
    var shares by mutableStateOf<List<GrindShare>?>(null); private set
    /** 올린 분쇄도 기록: 내 기록 번호 → {id, key, sig} */
    var sent by mutableStateOf<Map<String, JSONObject>>(emptyMap()); private set
    private var at = 0L; private var gAt = 0L

    init {
        viewModelScope.launch {
            // 지난번에 받은 이번 주 챌린지는 인터넷이 없어도 보여 줌
            withContext(Dispatchers.IO) { try { if (file.exists()) Week(JSONObject(file.readText())) else null } catch (_: Exception) { null } }?.let { if (week == null && it.to > now()) week = it }
        }
        viewModelScope.launch {
            backup.rev.collect {
                backup.book { o -> Triple(Me.from(o), o.optJSONObject("cmKeys")?.toString(), o.optJSONObject("cmGrind")?.let { g -> g.keys().asSequence().associateWith { k -> g.getJSONObject(k) } }.orEmpty()) }
                    .let { (m, k, g) -> me = m; keys = k?.let(::JSONObject) ?: JSONObject(); sent = g }
            }
        }
    }
    private fun now() = System.currentTimeMillis()
    private fun say(s: String) = pour.scale.say(s)
    private suspend fun flags(f: JSONObject.() -> Unit) = backup.edit { o -> f(o.optJSONObject("flags") ?: JSONObject().also { o.put("flags", it) }) }
    private suspend fun <T> tried(f: suspend () -> T): T? = try { f() } catch (e: NetError) { say(e.message!!); null }

    // ---------- 불러오기 ----------
    /** 챌린지와 이번 주 기록. 1분 안에 다시 부르면 그대로 둠 */
    /** 받는 중에 또 받아 달라고 함(1위 알림을 누름) → 끝나면 한 번 더 */
    private var loading = false; private var again = false
    fun refresh(force: Boolean = false) {
        if (busy) { if (force && loading) again = true; return }
        if (!force && !failed && now() - at < 60_000 && (week?.to ?: 0) > now()) return
        busy = true; loading = true
        viewModelScope.launch { load(); busy = false; loading = false; plan(); try { lastWeek() } catch (_: NetError) { }; if (again) { again = false; refresh(true) } }
    }
    private suspend fun load() = try {
        val o = pour.net.call("/week", null, BETA); week = Week(o); at = now(); failed = false
        withContext(Dispatchers.IO) { try { file.writeText(o.toString()) } catch (_: java.io.IOException) { } }
    } catch (_: NetError) { failed = true }

    /** 주가 바뀌고 처음 열면 지난주 챌린지 결과를 한 번 알림 */
    private suspend fun lastWeek() {
        val w = week ?: return; if (failed || !me.fixed || w.prev.isEmpty() || me.seen == w.prev || won != null) return
        val old = if (w.winner == null) null else Week(pour.net.call("/week?w=${w.prev}", null, BETA))
        val i = old?.ranks?.indexOfFirst { it.who == me.who } ?: -1
        flags { put("cmSeen", w.prev) }
        if (i < 0) return
        val r = Won(old!!.recipe ?: old.ranks[i].name, i + 1, old.ranks.size, old.ranks[i], old.ranks.take(5))
        com.keendult.pour.test.data.WinnerAlert.clear(pour)
        if (i == 0) { won = r; from = null; sheet = CmSheet.WON } else say("지난주 챌린지는 ${r.of}명 가운데 ${r.rank}위였어요")
    }

    /** 순위에 내 기록이 있으면 끝난 뒤 1위인지 확인하도록 걸어 둠 (알림을 켠 경우만) */
    fun plan() { val w = week ?: return; if (best != null) com.keendult.pour.test.data.WinnerAlert.plan(pour, w.week, w.to) }

    fun mine(e: Entry) = me.fixed && e.who == me.who && e.beta == BETA
    fun seenBy(l: List<Entry>) = l.filter { it.who !in me.hidden }
    /** 내가 이번 주에 올린 것 (주소로만 올린 것은 목록에 없음) */
    val my get() = week?.entries.orEmpty().filter(::mine).sortedByDescending { it.at }
    val best get() = week?.ranks?.firstOrNull(::mine)
    fun rankOf(e: Entry) = week?.ranks?.indexOfFirst { it.who == e.who }?.takeIf { it >= 0 }?.plus(1)

    // ---------- 화면 ----------
    fun show(s: CmSheet, r: Rect?, e: Entry? = on) { from = r; on = e; sheet = s }
    fun closeSheet() { if (sheet == CmSheet.WON) won = null; sheet = null }
    fun open(e: Entry) { on = e; steps = steps + CmStep.One(e) }
    fun back() { steps = steps.dropLast(1); (step as? CmStep.One)?.let { on = it.e } }
    fun close() { steps = emptyList(); sheet = null }
    /** 기록에서 '커뮤니티 기록 등록' */
    /** [link] = 라벨 QR용: 주소로만 공유하기를 골라 두고, 끝나도 주소 창을 띄우지 않음 */
    fun register(r: Record, link: Boolean = false) { listed = !link; quiet = link; steps = steps + if (me.fixed) CmStep.Up(r.id) else CmStep.Name(r.id) }
    /** 이미 올린 내 기록 열기 */
    fun openMine(r: Record) {
        val s = r.shared ?: return; if (busy) return
        week?.entries?.find { it.id == s.id && it.beta == s.beta }?.let { open(it); return }
        busy = true
        viewModelScope.launch {
            try { val o = pour.net.call("/entry?id=${s.id}&w=${s.week}", null, s.beta); open(Entry(o.optJSONObject("entry") ?: throw NetError("기록을 불러오지 못했어요. 조금 뒤에 다시 해 주세요", "server"), o.optString("week"), s.beta)) }
            catch (e: NetError) { if (e.code == "gone") { forget(s.id); say("커뮤니티에서 내려간 기록이에요. 다시 등록할 수 있어요") } else say(e.message!!) }
            busy = false
        }
    }

    // ---------- 이름 ----------
    fun another() { nick = generateSequence { Me.random() }.first { it != nick } }
    private fun tag() = me.tag.takeIf { it.matches(Regex("\\d{4}")) } ?: newTag
    private val newTag = (1000..9999).random().toString()
    val shownTag get() = tag()
    fun named() { val s = step as? CmStep.Name ?: return; if (s.record != null) steps = steps.dropLast(1) + CmStep.Up(s.record) else { steps = steps.dropLast(1); sendGrinds() } }
    private fun name() = if (me.fixed) me.nick else nick
    private suspend fun fix(n: String, t: String) = flags { put("nick", n); put("tag", t); put("nickFixed", true) }

    /** 예전 이름으로 올렸던 기록 다시 받기 */
    fun restore(text: String) {
        val m = Regex("^\\s*(.+?)\\s*#\\s*(\\d{4})\\s*$").find(text) ?: run { say("이름#숫자 네 자리로 적어 주세요"); return }
        if (busy) return; busy = true
        viewModelScope.launch {
            val n = m.groupValues[1].filterNot(Char::isWhitespace); val t = m.groupValues[2]
            tried { pour.net.call("/restore", JSONObject().put("nick", n).put("tag", t), BETA) }?.let { o ->
                val l = o.optJSONArray("entries") ?: JSONArray()
                if (l.length() == 0) say("찾은 기록이 없어요. 이름과 숫자를 확인해 주세요") else {
                    val have = pour.records.list.value.mapNotNull { it.shared?.id }.toSet()
                    val new = (0 until l.length()).map { l.getJSONObject(it) }.map { Entry(it, it.optString("week")) }.filter { it.id !in have }.map { it.record() }
                    pour.records.merge(new, false); fix(n, t); sheet = null
                    say(if (new.isEmpty()) "$n#$t 이름을 다시 써요. 기록은 이미 다 있어요" else "기록 ${new.size}개를 다시 불러왔어요"); (step as? CmStep.Name)?.let { named() }
                }
            }
            busy = false
        }
    }

    // ---------- 올리기 · 내리기 ----------
    fun send(r: Record, info: ShareInfo) {
        if (busy) return; busy = true
        viewModelScope.launch {
            val n = name(); val t = tag(); val pub = listed
            val i = JSONObject().apply { if (withBean) info.bean.forEach { (k, v) -> put(k, v) }; if (withBrew) info.brew.forEach { (k, v) -> put(k, v) } }
            val rec = r.toJson().apply { listOf("cs", "zlog", "shared", "beanUse", "photo", "counsel").forEach(::remove) }
            tried { pour.net.call("/submit", JSONObject().put("nick", n).put("tag", t).put("flavors", JSONArray(r.flavors)).put("memo", r.memo.orEmpty()).put("info", i).put("keep", !pub).put("unlisted", !pub).put("record", rec), BETA) }?.let { o ->
                val id = o.optString("id"); val wk = o.optString("week"); val gone = o.optJSONObject("replaced")?.optString("id")
                backup.edit { b ->
                    val f = b.optJSONObject("flags") ?: JSONObject().also { b.put("flags", it) }; f.put("nick", n).put("tag", t).put("nickFixed", true)
                    val k = b.optJSONObject("cmKeys") ?: JSONObject().also { b.put("cmKeys", it) }; k.put(id, JSONObject().put("week", wk).put("key", o.optString("key")).put("beta", BETA)); if (gone != null) k.remove(gone)
                }
                if (gone != null) unmark(gone)
                pour.records.edit(r.id) { x -> x.with { put("shared", JSONObject().put("week", wk).put("id", id).put("key", o.optString("key")).put("ranked", o.optBoolean("ranked")).put("reason", o.optString("reason")).put("score", o.opt("score") ?: JSONObject.NULL).put("beta", BETA).apply { if (!pub) put("unl", true).put("keep", true) }) } }
                val e = Entry(JSONObject(rec.toString()).put("id", id).put("at", now()).put("nick", n).put("tag", t).put("ranked", o.optBoolean("ranked")).put("score", o.opt("score") ?: JSONObject.NULL).put("flavors", JSONArray(r.flavors)).put("memo", r.memo.orEmpty()).apply { i.keys().forEach { put(it, i.get(it)) } }, wk)
                if (pub) { load(); plan() }
                steps = steps.filter { it !is CmStep.Up } + if (pub) listOf(CmStep.Done(e, if (e.ranked) rankOf(e) else null, o.optString("reason"))) else emptyList()
                if (pub) { tab = if (e.ranked) "rank" else "free"; if (gone != null) say("이번 주 10개를 넘어서 점수가 가장 낮은 기록과 바꿨어요") } else if (!quiet) show(CmSheet.LINK, null, e)
            }
            busy = false
        }
    }
    private suspend fun unmark(id: String) = pour.records.list.value.filter { it.shared?.id == id }.forEach { x -> pour.records.edit(x.id) { it.with { remove("shared") } } }
    private suspend fun forget(id: String) { unmark(id); backup.edit { it.optJSONObject("cmKeys")?.remove(id) } }
    private fun keyOf(e: Entry) = keys.optJSONObject(e.id)?.optString("key")?.ifEmpty { null } ?: pour.records.list.value.find { it.shared?.id == e.id }?.let { JSONObject(it.more).getJSONObject("shared").optString("key").ifEmpty { null } }
    fun canTake(e: Entry) = keyOf(e) != null
    fun takeDown() {
        val e = on ?: return; val k = keyOf(e) ?: return; if (busy) return; busy = true
        viewModelScope.launch {
            try { pour.net.call("/delete", JSONObject().put("week", e.week).put("id", e.id).put("key", k), e.beta); done(e) } catch (x: NetError) { if (x.code == "gone") done(e) else say(x.message!!) }
            busy = false
        }
    }
    private suspend fun done(e: Entry) { forget(e.id); sheet = null; steps = emptyList(); load(); say("커뮤니티에서 내렸어요") }

    // ---------- 신고 · 숨기기 ----------
    private suspend fun hidePerson(e: Entry) { flags { put("cmHide", JSONArray((me.hidden + e.who).toList())) }; sheet = null; steps = emptyList() }
    fun hide() { val e = on ?: return; viewModelScope.launch { hidePerson(e); say("이 사람 기록은 안 보여요") } }
    fun unhide() { viewModelScope.launch { flags { remove("cmHide") }; say("숨긴 사람을 다시 보여요") } }
    fun report(why: String) {
        val e = on ?: return; if (busy) return; busy = true
        viewModelScope.launch {
            tried { pour.net.call("/report", JSONObject().put("week", e.week).put("id", e.id).put("why", why), e.beta) }?.let { hidePerson(e); say("신고했어요. 이 사람 기록은 안 보여요") }
            busy = false
        }
    }

    // ---------- 그라인더 ----------
    fun loadGrinds(force: Boolean = false) {
        if (!force && now() - gAt < 60_000) return; gAt = now()
        viewModelScope.launch { try { shares = grindShares(pour.net.call("/grinders", null, BETA)) } catch (_: NetError) { gAt = 0 } }
    }
    private fun sig(g: Grind) = listOf(grindKey(g.grinder), grindKey(g.burr), g.setting, Math.round(g.stats.d50)).joinToString("|")
    fun isSent(g: Grind) = sent[g.id]?.optString("sig") == sig(g)
    /** 올릴 것: 분쇄도마다 가장 최근에 잰 하나 */
    fun uploads(): List<Grind> = Measured.shown.filter { it.grinder.isNotEmpty() && it.number != null }.sortedByDescending { it.ts }.distinctBy { grindKey(it.grinder) + grindKey(it.burr) + it.setting }.sortedWith(compareBy({ it.grinder }, { it.number }))
    fun sendGrinds() {
        if (!me.fixed && steps.isEmpty() && sheet == CmSheet.GRIND) { sheet = null; steps = listOf(CmStep.Name(null)); return }
        val l = uploads().filter { !isSent(it) }; if (busy || l.isEmpty()) return; busy = true
        viewModelScope.launch {
            val n = name(); val t = tag(); var k = 0
            for (g in l) {
                val s = g.stats; fun r1(v: Double) = Math.round(v * 10) / 10.0
                val o = tried { pour.net.call("/grind-share", JSONObject().put("nick", n).put("tag", t).put("rec", JSONObject().put("grinder", g.grinder).put("burr", g.burr).put("setting", g.setting).put("d10", r1(s.d10)).put("d50", r1(s.d50)).put("d90", r1(s.d90)).put("fines", r1(s.fines)).put("n", s.n).put("method", if (g.method == "coaster") "coaster" else "sheet").put("merged", g.merged).put("src", "app")), BETA) } ?: break
                k++; val old = sent[g.id]
                backup.edit { b -> (b.optJSONObject("cmGrind") ?: JSONObject().also { b.put("cmGrind", it) }).put(g.id, JSONObject().put("id", o.optString("id")).put("key", o.optString("key")).put("sig", sig(g))) }
                // 이름이나 분쇄도를 고쳐 다시 올렸으면 전 것은 내림
                if (old != null && old.optString("id") != o.optString("id")) try { pour.net.call("/grind-delete", JSONObject().put("id", old.optString("id")).put("key", old.optString("key")), BETA) } catch (_: NetError) { }
            }
            if (k > 0) { fix(n, t); sheet = null; say("기록 ${k}개를 올렸어요"); loadGrinds(true) }
            busy = false
        }
    }
    fun takeGrinds() {
        if (busy) return; busy = true
        viewModelScope.launch {
            var k = 0
            for ((id, x) in sent) { val ok = try { pour.net.call("/grind-delete", JSONObject().put("id", x.optString("id")).put("key", x.optString("key")), BETA); true } catch (e: NetError) { if (e.code == "gone") true else { say(e.message!!); false } }; if (!ok) break; k++; backup.edit { it.optJSONObject("cmGrind")?.remove(id) } }
            if (k > 0) { sheet = null; say("올린 분쇄도 기록을 내렸어요"); loadGrinds(true) }
            busy = false
        }
    }

    /** 1등 자랑 그림을 파일로 */
    fun brag(b: Bitmap): Uri = File(getApplication<PourApp>().cacheDir, "out").apply { mkdirs() }.let { File(it, "pour-winner.png") }.also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        .let { androidx.core.content.FileProvider.getUriForFile(getApplication(), getApplication<PourApp>().packageName + ".files", it) }
}
