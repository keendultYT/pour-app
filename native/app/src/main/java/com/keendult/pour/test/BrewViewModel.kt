package com.keendult.pour.test

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.absorbOf
import com.keendult.pour.test.data.Aim
import com.keendult.pour.test.data.CupStory
import com.keendult.pour.test.data.Goal
import com.keendult.pour.test.data.demo
import com.keendult.pour.test.data.goal
import com.keendult.pour.test.ui.GoalEnd
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Book
import com.keendult.pour.test.data.Calib
import com.keendult.pour.test.data.Cup
import com.keendult.pour.test.data.GrindRec
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.TdsModel
import com.keendult.pour.test.data.Mills
import com.keendult.pour.test.data.bed
import com.keendult.pour.test.data.betterGrinder
import com.keendult.pour.test.data.startRec
import com.keendult.pour.test.data.grindRec
import com.keendult.pour.test.data.grinders
import com.keendult.pour.test.data.nextSetting
import com.keendult.pour.test.data.r1
import com.keendult.pour.test.data.snap
import com.keendult.pour.test.data.tempOf
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.kept
import com.keendult.pour.test.scale.keptRecipe
import com.keendult.pour.test.scale.n
import com.keendult.pour.test.scale.opt
import com.keendult.pour.test.data.Kept
import org.json.JSONObject
import com.keendult.pour.test.scale.Prep
import com.keendult.pour.test.data.g
import com.keendult.pour.test.watch.Tell
import com.keendult.pour.test.watch.tell
import com.keendult.pour.test.widget.updateWidgets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil

/** 준비 화면에서 고르는 것. [auto] = 분쇄도를 추천값으로 채움 */
data class Setup(
    val bean: String? = null, val pack: Int = 0, val mix: String? = null, val water: String? = null,
    val grinder: String = "", val setting: String = "", val auto: Boolean = true, val temp: Double? = null, /** 가루가 레시피와 다를 때 물을 비율에 맞출지. null = 아직 안 물었거나 안 정함 */ val ratio: Boolean? = null,
)

data class PrepUi(
    val step: Int, val count: Int, val key: Prep.Key, val weight: Double, val dose: Double, val bean: Double?, val serverW: Double?, val dripperW: Double?, val grounds: Double?,
    val goal: Double, val connected: Boolean, val alive: Boolean, val keys: List<Prep.Key>,
)

/** 레시피북에서 내리기: 준비 → 붓기 → 결과. 저울 탭과 따로 움직임 */
class BrewViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    private val shelf = pour.shelf
    val flavors get() = pour.flavors
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)

    /** 열려 있으면 그 레시피 */
    var recipe by mutableStateOf<Recipe?>(null); private set
    var setup by mutableStateOf(Setup()); private set
    var prepUi by mutableStateOf<PrepUi?>(null); private set
    var ui by mutableStateOf<ScaleUi?>(null); private set
    /** 지금 단계 번호 (0 준비 · 1.. 푸어 · 드로다운 · 가수)와 거기에 붙는 말 */
    var at by mutableStateOf(0 to ""); private set
    /** 끝나서 저장한 기록 */
    var result by mutableStateOf<String?>(null); private set
    var buzz by mutableStateOf(0); private set
    var alarm by mutableStateOf(0); private set
    /** 듀얼 목표 커피액 */
    var band by mutableStateOf<Pair<Double, Double>?>(null)
    private var mug: com.keendult.pour.test.scale.CupNow? = null
    /** 오늘의 목표. null = 목표 없이 */
    var goal by mutableStateOf<Goal?>(null); private set
    var offers by mutableStateOf<List<Goal>>(emptyList()); private set
    /** 붓는 동안 채운 콩 */
    var filled by mutableStateOf(0); private set
    /** 목표를 이룬 기록들. 하나가 콩 한 알이고, 기록을 지워도 줄지 않음 */
    var beans by mutableStateOf<Set<String>>(emptySet()); private set
    /** 백업 파일에 적기 전인 것 */
    private var fresh: String? = null
    /** 보여 줄 한 잔 (몇 번째인지) */
    var cup by mutableStateOf<CupStory?>(null)
    init { viewModelScope.launch { pour.backup.load(); pour.backup.rev.collect { beans = pour.backup.book { o -> o.optJSONObject("goals")?.keys()?.asSequence()?.toSet().orEmpty() } + setOfNotNull(fresh) } } }
    /** 고른 것은 이번에만, '목표 없이'는 다시 고를 때까지 이어짐 */
    fun aim(g: Goal?) { goal = g; prefs.edit { putBoolean("noGoal", g == null) } }
    /** 오늘의 한 장에서 정해 둔 것. 다음에 내릴 때 목표로 잡히고, 내리고 나면 비움 */
    var wish by mutableStateOf(prefs.getString("wish", null)); private set
    fun wish(a: Aim?) { wish = a?.name; prefs.edit { putString("wish", a?.name) } }
    private fun aims(r: Recipe) { offers = Goal.offers(r, records); goal = offers.find { it.aim.name == wish } ?: if (prefs.getBoolean("noGoal", false)) null else offers.firstOrNull(); filled = 0; counted = -1 }
    private var counted = -1
    private fun count(b: Brew) { val g = goal ?: return; val s = b.steps; val k = s.count { it.endW != null } * 20 + s.count { it.startT != null }; if (k != counted) { counted = k; filled = Goal.filled(g, s, if (g.aim == Aim.EVEN) com.keendult.pour.test.scale.smooth(b.samples) else emptyList()) } }
    /** 결과 화면의 목표 칸 */
    fun ending(r: Record): GoalEnd? { val (g, _) = r.goal ?: return null; return GoalEnd(g, Goal.judge(g, r), beans.size, r.id in beans, r.demo) }
    private fun grow(id: String) {
        fresh = id; beans = beans + id; if (beans.size % Goal.CUP == 0 && pour.cheers) cup = CupStory(beans.size / Goal.CUP)
        viewModelScope.launch { pour.backup.edit { o -> (o.optJSONObject("goals") ?: JSONObject().also { o.put("goals", it) }).put(id, System.currentTimeMillis()) }; if (fresh == id) fresh = null }
    }
    private fun ungrow(id: String) { if (id !in beans) return; fresh = null; cup = null; beans = beans - id; viewModelScope.launch { pour.backup.edit { it.optJSONObject("goals")?.remove(id) } } }
    fun story(c: CupStory) = if (c.half > 0) c else CupStory.of(c.no, beans, records)
    var noRinse by mutableStateOf(prefs.getBoolean("noRinse", false)); private set

    private var prep: Prep? = null
    private var brew: Brew? = null
    private var session = Any()
    private val records get() = pour.records.list.value
    val open get() = recipe != null
    val active get() = brew?.active == true
    fun time() = brew?.time() ?: 0.0
    private fun now() = SystemClock.elapsedRealtime() / 1000.0

    /** [from]이 있으면 그 기록의 원두·물·분쇄도(맛을 보고 고친 값)·온도를 넣어 둠 */
    fun start(r: Recipe, from: Record? = null, coffee: Pair<Double, Double>? = null) {
        val mine = Any(); session = mine; band = coffee; alarm = 0; pour.brewing = true; recipe = r; askDose = null; result = null; ui = null; brew = null; demoOf = null; buzz = 0
        prep = Prep(r, !noRinse, pour.scale.raw) { pour.scale.tare() }
        val last = records.filter { it.name == r.name && it.tempC != null }.maxByOrNull { it.date }?.tempC
        var s = Setup(temp = from?.tempC ?: last ?: tempOf(r.temp))
        if (from != null) s = s.copy(
            bean = from.beanId?.takeIf { id -> (shelf.bean(id)?.left ?: 0.0) > 0 }, water = from.waterId?.takeIf { shelf.water(it) != null },
            grinder = from.grinder.orEmpty(), setting = from.nextSetting(records).orEmpty(), auto = false,
        )
        setup = s; aims(r); val id = later; later = null; if (from == null && id != null && (shelf.bean(id)?.left ?: 0.0) > 0) pickBean(id, 0); step()
        viewModelScope.launch { while (session === mine) { step(); delay(33) } }
    }
    /** 도감에서 '이 원두로 내리기'를 누른 원두: 다음에 고르는 레시피에 넣어 둠 */
    var later by mutableStateOf<String?>(null)
    private var stamp: Long? = null
    private fun JSONObject.str(k: String) = if (isNull(k)) null else optString(k).ifEmpty { null }
    private fun keep(b: Brew, p: Prep) = JSONObject().put("kind", Kept.BOOK).put("name", b.recipe.name).put("where", b.where).put("run", b.keep()).put("goal", goal?.json() ?: JSONObject.NULL).put("recipe", p.recipe.kept())
        .put("setup", setup.let { s -> JSONObject().put("bean", s.bean).put("pack", s.pack).put("mix", s.mix).put("water", s.water).put("grinder", s.grinder).put("setting", s.setting).put("auto", s.auto).opt("temp", s.temp).put("ratio", s.ratio) })
        .put("prep", JSONObject().opt("bean", p.bean).opt("grounds", p.grounds).opt("serverW", p.serverW).opt("dripperW", p.dripperW))
    /** 앱이 꺼지기 전에 내리던 것 이어 가기. [halt] = 이어 가지 않고 꺼진 데까지만 저장 */
    fun resume(k: Kept, halt: Boolean) {
        val b = Brew.from(k.run, now(), if (halt) 0.0 else k.ago()) ?: return; val r = keptRecipe(k.o.optJSONObject("recipe")) ?: b.recipe
        pour.holding = false; pour.running.take()
        val mine = Any(); session = mine; stamp = if (halt) k.at else null; band = b.coffee; alarm = 0; buzz = 0; pour.brewing = true; recipe = r; askDose = null; result = null; ui = null; demoOf = null
        val s = k.o.optJSONObject("setup") ?: JSONObject(); val q = k.o.optJSONObject("prep") ?: JSONObject()
        setup = Setup(s.str("bean"), s.optInt("pack"), s.str("mix"), s.str("water"), s.optString("grinder"), s.optString("setting"), s.optBoolean("auto"), s.n("temp"), if (s.isNull("ratio")) null else s.optBoolean("ratio"))
        prep = Prep(r, !noRinse, b.offset) { pour.scale.tare() }.also { it.given(q.n("bean"), q.n("grounds"), q.n("serverW"), q.n("dripperW")) }
        goal = Goal.from(k.o.optJSONObject("goal")); offers = listOfNotNull(goal); filled = 0; counted = -1
        brew = b; if (halt) b.halt()
        step()
        viewModelScope.launch { while (session === mine) { step(); delay(33) } }
    }
    fun close() { pour.running.done(); pour.guard.stop(); session = Any(); prep = null; brew = null; recipe = null; prepUi = null; ui = null; result = null; pour.brewing = false; pour.pouring = false; pour.scale.demoAs(f = null) }
    override fun onCleared() { if (open) { pour.running.leave(); pour.guard.stop(); pour.brewing = false; pour.pouring = false; pour.scale.demoAs(f = null) } }

    // ---------- 고르기 ----------
    fun pickBean(id: String?, no: Int) {
        val g = if (id == null) null else records.filter { it.beanId == id && it.grinder != null }.maxByOrNull { it.date }?.grinder ?: prefs.getString("grinder", null) ?: grinders(records).firstOrNull()
        setup = setup.copy(bean = id, pack = no, mix = null).let { if (it.auto) it.copy(grinder = g ?: if (id == null) "" else it.grinder, setting = "") else it }; fill()
    }
    fun pickMix(id: String?) { setup = setup.copy(mix = id) }
    fun pickWater(id: String?) { setup = setup.copy(water = id) }
    fun temp(v: Double?) { setup = setup.copy(temp = v?.coerceIn(60.0, 100.0)) }
    /** 물을 비율에 맞출지 물어볼 가루 양 */
    var askDose by mutableStateOf<Double?>(null); private set
    fun ratio(on: Boolean) { setup = setup.copy(ratio = on); askDose = null; step() }
    fun grind(g: String, set: String) {
        val rec = advice(g)?.set
        setup = setup.copy(grinder = g.trim(), setting = set.trim(), auto = setup.bean != null && (set.isBlank() || set.trim() == rec)); fill()
        if (g.isNotBlank()) prefs.edit { putString("grinder", g.trim()) }
    }
    fun rinseOff(on: Boolean) { noRinse = on; prefs.edit { putBoolean("noRinse", on) } }
    private fun fill() { if (setup.auto && setup.bean != null) setup = setup.copy(setting = advice()?.set.orEmpty()) }
    /** 고른 원두로 내린 기록을 보고. 원두를 안 골랐으면 없음 */
    fun advice(g: String = setup.grinder): GrindRec? = recipe?.let { r -> val a = setup.bean?.let { grindRec(r, g, it, records) }; Mills.find(g)?.let { startRec(it, r, setup.bean, a, records) } ?: a }
    val bed = BedDesk(pour, viewModelScope)
    init { viewModelScope.launch { pour.records.load(); bed.sweep(pour.records.list.value.mapNotNullTo(HashSet()) { it.bed?.second }) } }
    /** 시작 분쇄도 창. 빈 글 = 그라인더 고르기, 이름 = 그 그라인더의 다이얼 */
    var mill by mutableStateOf<String?>(null); private set
    /** 다이얼 창에서 처음 짚어 줄 숫자 */
    var dial by mutableStateOf<Double?>(null); private set
    /** 목록에 없는 그라인더라 직접 적기로 넘어감 */
    var write by mutableStateOf(false)
    fun startAt(name: String? = setup.grinder.ifEmpty { prefs.getString("grinder", null) ?: grinders(records).firstOrNull() }) {
        val m = Mills.find(name); if (m == null) { dial = null; mill = ""; return }
        dial = (com.keendult.pour.test.data.num(setup.setting.takeIf { Mills.find(setup.grinder) === m }) ?: com.keendult.pour.test.data.num(advice(m.name)?.set))?.takeIf { it in m.low..m.high }; mill = m.name
    }
    fun startOff() { mill = null }
    fun better(): Record? = recipe?.let { r -> setup.bean?.let { betterGrinder(r, setup.grinder, it, records) } }
    fun um() = setup.setting.ifEmpty { null }?.let { Calib(records, setup.grinder).um(it) }

    fun model(book: Book) = TdsModel(records, { n -> book.all.find { it.name == n } ?: recipe?.takeIf { it.name == n } }) { shelf.bean(it)?.level }
    /** 다 붓고 나면 될 모양 */
    private fun shaped(d: Double) = recipe!!.let { if (setup.ratio == true) it.of(d) else it.copy(dose = r1(d)) }
    fun forecast(dose: Double): Cup? {
        if (recipe == null) return null; val r = shaped(dose); val w = shelf.water(setup.water)
        val poured = r.total - r.beansIn
        val add = r.bypass?.let { b -> if (b.total != null) (b.total!! - (poured - dose * 2)).coerceAtLeast(0.0) else (b.min + b.max) / 2 } ?: 0.0
        return Cup(r.name, dose, poured, bypass = add, um = um()?.toDouble(), temp = setup.temp, level = shelf.bean(setup.bean)?.level, waterId = w?.id, ppm = w?.snap(shelf.waters.value)?.optDouble("ppm", 0.0) ?: 0.0)
    }

    // ---------- 준비 버튼 ----------
    /** 계량할 원두 양만 바꿈. 물은 레시피대로 */
    fun goal(v: Double) { prep?.let { it.goal = r1(v.coerceIn(1.0, 100.0)); publish() } }
    /** 지금 양으로 내릴 모양 (비율에 맞추기로 했으면 물까지) */
    fun plan(dose: Double): Recipe? = recipe?.let { shaped(dose) }
    fun next() { prep?.let { it.next(); step() } }
    fun skipAll() { prep?.let { it.skipAll(); step() } }
    fun back() {
        val b = brew
        if (b == null) prep?.back() else if (b.phase == Phase.READY) { prep?.resume(b.offset, b.tared); brew = null; ui = null }
        step()
    }
    fun zero() { val b = brew; if (b == null) prep?.zero() else if (b.canTare) b.tare(pour.scale.raw, pour.scale.tare()); if (b == null || b.canTare) pour.mug.zero(now()); publish() }

    // ---------- 붓는 동안 ----------
    fun pause() { brew?.let { it.pause(!it.paused); publish() } }
    fun stop() { brew?.let { it.stop(); step() } }

    private var demoOf: Pair<Any?, Any?>? = null
    private fun demo() {
        val p = prep ?: return; val r = brew?.recipe
        if (!pour.scale.state.value.demo) { demoOf = null; return }
        val first = demoOf == null
        val key = if (r != null) brew to null else p.key to p.step
        if (key == demoOf) return; demoOf = key
        val rinsed = Prep.Key.RINSE in p.steps; val k = p.key
        if (r != null) pour.scale.demoAs(true) { Prep.demoBrew(r, rinsed, it) } else if (k != null) pour.scale.demoAs(!first) { Prep.demo(k, p.goal, rinsed, it) }
    }

    private fun step() {
        val p = prep ?: return; val t = now(); val link = pour.scale; val live = link.live
        demo(); val m = pour.mug.tick(t); mug = m
        var b = brew
        if (b == null) {
            p.tick(t, link.raw, live); p.say?.let { p.say = null; link.say(it) }
            // 물 양은 레시피대로. 확정된 양이 1g 넘게 다를 때만 묻고, 정해야 붓기로 넘어감
            if (setup.ratio != null && p.grounds == null && !p.done) setup = setup.copy(ratio = null)
            askDose = p.dose.takeIf { setup.ratio == null && (p.grounds != null || p.done) && abs(it - p.recipe.dose) >= .95 }
            if (p.done && askDose == null) {
                b = Brew(shaped(p.dose), p.zeroFor(link.raw), p.grounds, p.serverW, p.tared, absorbOf(records), band).also { brew = it }
                b.tick(t, link.raw, live); b.ready(link.raw, link.tare()); pour.mug.zero(t); demo()
            }
        } else {
            val ended = b.finished
            if (b.tick(t, link.raw, live, link.rawAt, m)) { undo(); link.say("이어서 측정해요") }
            if (b.finished != null && ended == null) save(b)
        }
        if (b?.finished != null && result == null) save(b)
        pour.pouring = active
        publish(live)
        if (b != null && b.active && !link.state.value.demo) {
            if (link.isConnected || pour.guard.now != null) pour.guard.show(t, Now(b.recipe.name, b.time(), b.shownWeight, b.brief(live), b.far))
            pour.running.tick(t) { keep(b, p) }
        } else pour.guard.stop()
        pour.watch.show(b?.tell(live) ?: p.tell(askDose != null), if (b == null && askDose == null && prepUi != null) ::next else null)
    }
    /** 준비 단계: 워치에는 지금 할 일 하나만 */
    private fun Prep.tell(asking: Boolean) = Tell(
        Tell.PREP, if (asking) "폰에서 정해 주세요" else key?.title.orEmpty(), sub = if (asking) "원두 양이 달라요" else if (key == Prep.Key.BEANS || key == Prep.Key.DOSE) "목표 ${goal.g()}g" else "", act = if (step == steps.size - 1) "붓기로" else "다음",
        weight = weight, ring = if (key == Prep.Key.BEANS || key == Prep.Key.DOSE) weight / goal else 0.0,
    )

    private fun publish(live: Boolean = pour.scale.live) {
        val p = prep ?: return; val on = pour.scale.isConnected; val b = brew
        if (b == null) {
            val k = p.key ?: return
            prepUi = PrepUi(p.step, p.steps.size, k, p.weight, p.dose, p.bean, p.serverW, p.dripperW, p.grounds, p.goal, on, live, p.steps); buzz = p.buzz
            return
        }
        count(b)
        prepUi = null; buzz = p.buzz + b.buzz; alarm = b.alarm
        val still = b.phase == Phase.DONE || b.phase == Phase.BYPASS
        val s = ui?.samples?.takeIf { it.size == b.samples.size && !still } ?: b.shownSamples
        ui = ScaleUi(
            on, if (on) b.shownWeight else 0.0, b.flowShown, b.time(), b.active && !b.paused, b.phase == Phase.READY, signalLost = on && !live && b.active, samples = s,
            gaps = b.gaps.toList(), finished = b.finished, recipe = b.recipe, guide = b.guide(live), canTare = b.canTare, paused = b.paused, hit = b.hit,
            count = b.left?.takeIf { it > 0 && it <= 5 && !b.paused && live }?.let { ceil(it).toInt() } ?: 0,
            dual = mug?.let { m ->
                val w = shelf.water(setup.water)
                b.dualUi(m) { copy(um = this@BrewViewModel.um()?.toDouble(), temp = setup.temp, level = shelf.bean(setup.bean)?.level, waterId = w?.id, ppm = w?.snap(shelf.waters.value)?.optDouble("ppm", 0.0) ?: 0.0) }
            },
        )
        val n = b.recipe.pours.size
        at = when (b.phase) {
            Phase.PREP -> 0 to "지금"; Phase.READY -> 1 to "곧 시작"; Phase.POUR -> b.index + 1 to "지금"
            Phase.WAIT -> if ((b.left ?: 0.0) <= 10) b.index + 2 to "곧 시작" else b.index + 1 to "방금"
            Phase.DRAW -> n + 1 to "지금"; Phase.BYPASS -> n + 2 to "지금"; Phase.DONE -> n + 1 to "끝"
        }
    }

    // ---------- 기록 ----------
    /** 끝나면 바로 저장하고 결과를 보여 줌 (웹과 같음). 원두도 이때 빠짐 */
    private fun save(b: Brew) {
        val f = b.finished ?: return; val p = prep ?: return; val s = setup
        val dose = b.recipe.dose
        var r = f.toRecord(stamp ?: System.currentTimeMillis(), dose, book = true).tried(pour.scale.state.value.demo)
        r = r.with {
            put("serverW", p.serverW ?: org.json.JSONObject.NULL); put("dripperW", p.dripperW ?: org.json.JSONObject.NULL)
            p.bean?.let { put("bean", it) }
        }.grind(s.grinder, s.setting, um()).temp(s.temp)
        shelf.bean(s.bean)?.let { x ->
            val use = p.bean ?: p.grounds ?: dose
            var l = shelf.take(x.id, s.pack, use)
            val short = r1(use - x.left); val m = if (s.pack == 0 && short > 0) shelf.bean(s.mix) else null
            if (m != null) l = l + shelf.take(m.id, 0, short)
            r = r.withBean(x, l); if (m != null) r = r.with { put("beanName", "${x.label} + ${m.label}") }
        }
        shelf.water(s.water)?.let { r = r.withWater(it, shelf.waters.value) }
        goal?.let { g -> val ok = Goal.judge(g, r).ok; r = r.with { put("goal", g.json(ok)) }; if (!r.demo && g.aim.name == wish) wish(null); if (ok && !r.demo) grow(r.id) }
        result = r.id; stamp = null
        viewModelScope.launch { pour.records.add(r); if (!active) pour.running.done(); updateWidgets(getApplication()) }
    }
    /** 드리퍼를 잠깐 들었던 것 → 저장한 기록을 거두고 이어 감 */
    private fun undo() {
        val id = result ?: return; result = null; ungrow(id)
        viewModelScope.launch { records.find { it.id == id }?.let { shelf.giveBack(it.uses) }; pour.records.remove(id); updateWidgets(getApplication()) }
    }
    fun edit(r: Record, f: (Record) -> Record) = viewModelScope.launch { pour.records.edit(r.id, f) }
    fun shortOf(b: Bean, dose: Double) = r1(dose - b.left)
}
