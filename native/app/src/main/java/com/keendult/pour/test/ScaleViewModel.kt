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
import com.keendult.pour.test.data.Cup
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.absorbOf
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.scale.CupNow
import com.keendult.pour.test.scale.Ghost
import com.keendult.pour.test.scale.RoleWatch
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Finished
import com.keendult.pour.test.scale.Guide
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.Meter
import com.keendult.pour.test.scale.Gap
import com.keendult.pour.test.scale.keptRecipe
import com.keendult.pour.test.scale.kept
import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.Kept
import org.json.JSONObject
import com.keendult.pour.test.scale.Sample
import com.keendult.pour.test.watch.tell
import com.keendult.pour.test.widget.updateWidgets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ScaleUi(
    val connected: Boolean = false,
    val weight: Double = 0.0,
    val flow: Double = 0.0,
    val seconds: Double = 0.0,
    val running: Boolean = false,
    val idle: Boolean = true,
    val autoStart: Boolean = false,
    val signalLost: Boolean = false,
    val samples: List<Sample> = emptyList(),
    val finished: Finished? = null,
    /** 레시피로 내리는 중이면 */
    val recipe: Recipe? = null, val guide: Guide? = null, val canTare: Boolean = true, val paused: Boolean = false,
    /** 다음 푸어까지 5초 안이면 남은 초 */
    val count: Int = 0,
    /** 방금 끝낸 푸어 */
    val hit: com.keendult.pour.test.scale.Hit? = null,
    /** 컵 저울을 같이 쓰면 */
    val dual: DualUi? = null,
    /** 따라 내리는 기록 */
    val ghost: Ghost? = null,
    /** 앱이 멈춰 재지 못한 구간 (그래프에 점선) */
    val gaps: List<Gap> = emptyList(),
)

/** 듀얼 곡선에 필요한 것. [hold] = 가루가 머금는 물, [beans] = 아래 저울 무게에 섞인 원두 */
data class Duo(val cs: List<Sample>, val hold: Double = 0.0, val beans: Double = 0.0, val band: Pair<Double, Double>? = null, val openT: Double? = null)
data class DualUi(
    val cup: Double, val flow: Double, /** 드리퍼 안의 물 */ val inside: Double? = null, val duo: Duo = Duo(emptyList()),
    /** 지금 빼면 될 커피 */ val now: Cup? = null, val hit: Boolean = false,
)

class ScaleViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    val scale = pour.scale
    val records = pour.records
    private val shelf = pour.shelf
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private val meter = Meter().apply { autoStart = prefs.getBoolean("autoStart", false) }
    var visible = false

    var ui by mutableStateOf(ScaleUi(autoStart = meter.autoStart)); private set

    private fun now() = SystemClock.elapsedRealtime() / 1000.0
    fun time() = brew?.time() ?: meter.time(now())

    private var brew: Brew? = null
    /** 고른 레시피 (고른 원두 양으로 맞춘 것) */
    var recipe: Recipe? = null; private set
    /** 진동 */
    var buzz by mutableStateOf(0); private set

    private var band: Pair<Double, Double>? = null
    /** 따라 내릴 기록 */
    val ghost get() = meter.ghost
    /** 끝나서 저장한 레시피 추출 → 자세한 결과를 보여 줌 */
    var result by mutableStateOf<String?>(null); internal set
    /** 목표 커피액에 닿음 (길게 진동) */
    var alarm by mutableStateOf(0); private set
    /** 컵 저울 확인 창이 열려 있음 */
    var checking by mutableStateOf(false)
    /** 지난번에 적은 원두 양 */
    var lastDose: Double? = prefs.getFloat("dose", 0f).toDouble().takeIf { it > 0 }?.let { Math.round(it * 10) / 10.0 }; private set
    /** 앱을 열면 레시피북부터 */
    var bookFirst by mutableStateOf(prefs.getBoolean("bookFirst", false)); private set
    fun startWithBook(on: Boolean) { bookFirst = on; prefs.edit { putBoolean("bookFirst", on) } }

    private fun free(): Boolean {
        if (brew?.active == true || meter.running) { scale.say("추출을 끝낸 뒤 바꿀 수 있어요"); return false }
        return true
    }
    /** 저울 화면에서 쓸 레시피. null이면 레시피 없이. 추출 중이면 바꾸지 않고 false. [coffee] = 듀얼 목표 커피액 */
    fun pick(r: Recipe?, coffee: Pair<Double, Double>? = null): Boolean {
        if (!free()) return false
        meter.reset(); meter.ghost = null; recipe = r; band = coffee; arm(); return true
    }
    /** 이 기록의 곡선을 따라 내리기 */
    fun follow(r: Record): Boolean {
        if (!free()) return false
        val g = r.ghost() ?: run { scale.say("이 기록에는 곡선이 없어요"); return false }
        pick(null); meter.ghost = g; publish(); scale.say("${r.name} 곡선을 따라 부어 보세요"); return true
    }
    private var fresh = false
    private fun arm() {
        val zero = if (fresh) 0.0 else brew?.offset ?: meter.offset; fresh = false
        absorb = absorbOf(records.list.value)
        brew = recipe?.let { Brew(it, zero, absorb = absorb, coffee = band) }; buzz = 0; alarm = 0
        if (brew == null) meter.offset = zero
        demo(); publish()
    }
    private var absorb = 2.0
    /** 체험 저울이 레시피를 따라 붓게 */
    private var demoOf: Pair<Brew?, Boolean>? = null
    private fun demo() {
        val b = brew; val on = scale.state.value.demo
        val key = if (on) b to (b != null && b.phase != Phase.PREP) else null
        if (key == demoOf) return
        val had = demoOf; demoOf = key
        if (key == null || b == null) { if (had?.first != null) scale.demoAs(f = null); return }
        val r = b.recipe
        if (key.second) scale.demoAs { Brew.demo(r, it) } else scale.demoAs { Brew.demoDose(r, it) }
    }


    private var away = false
    private val roles = RoleWatch()
    private var swapped = ""

    /** 거꾸로 연결했으면 한 연결에 한 번 저절로 바꿈 */
    private fun watchRoles(t: Double) {
        val c = pour.cup; val key = scale.address + c.address
        if (!scale.live || !c.live || scale.state.value.demo || swapped == key) { roles.clear(); return }
        val busy = pour.pouring || pour.portioning || checking || brew?.active == true || meter.running || t - maxOf(scale.taredAt, c.taredAt) < 2.5
        if (roles.tick(t, scale.raw, c.raw, busy)) { scale.say("컵 저울과 아래 저울이 바뀐 것 같아 서로 바꿨어요"); swap() }
    }
    /** 재는 중이 아닐 때 아래 저울이 없으면 남은 컵 저울로 한 대 모드. 재는 중에 끊겼으면 끝난 뒤에 */
    private fun settle() {
        if (pour.pouring || pour.portioning || brew?.active == true || meter.running || !scale.promote()) return
        checking = false; meter.tare(0.0, true)
        if (brew != null) { fresh = true; if (result == null) { brew = null; arm() } }
    }
    fun swap() {
        if (!scale.swap()) return
        swapped = scale.address + pour.cup.address
        if (brew?.active != true && !meter.running) { meter.tare(0.0, true); if (brew != null) { brew = null; arm() } }
    }

    private fun step() {
        val t = now()
        settle(); watchRoles(t)
        // 소분하는 동안은 원두 무게를 추출로 보지 않음
        if (pour.portioning || pour.brewing || pour.holding) { away = true; pour.flowing = false; if (!pour.brewing) pour.watch.show(null); return }
        if (away) { away = false; if (meter.idle) meter.reset() }
        // 신호가 끊긴 동안은 마지막 무게로 끝을 판단하지 않음 (타이머는 실제 시간이라 계속 감)
        val live = scale.live
        val m = pour.mug.tick(t); mug = m
        brew?.let { b ->
            demo()
            if (b.tick(t, scale.raw, live, scale.rawAt, m)) { undo(); scale.say("이어서 측정해요") }
            if (b.finished != null && result == null) keep(b)
            publish(t, live)
            guard(t, b.active) { Now(b.recipe.name, b.time(), b.shownWeight, b.brief(live), b.far) }
            pour.flowing = b.active
            pour.watch.show(if (scale.isConnected || b.phase != Phase.PREP) b.tell(live) else null, if (b.phase == Phase.PREP) ::startStop else null)
            if (b.active) remember(t, Kept.SCALE, b.recipe.name, b.where) { b.keep() } else if (b.finished == null) pour.running.done()
            return
        }
        demo()
        if (meter.tick(t, scale.raw, live, scale.rawAt, m)) scale.say("이어서 측정해요")
        publish(t, live)
        guard(t, meter.running) { Now(meter.ghost?.name ?: "저울 추출", meter.time(t), meter.weight, if (live) "유량 ${meter.flowShown.g()}g/s" else "저울 신호가 끊겼어요 · 시간은 계속 가요") }
        pour.flowing = meter.running
        pour.watch.show(if (scale.isConnected || !meter.idle) meter.tell(t, live) else null, if (meter.idle) ::startStop else null)
        // 결과 창에서 저장하거나 버릴 때까지는 적어 둔 것을 남김
        if (meter.running) remember(t, Kept.FREE, meter.ghost?.name ?: "저울 추출", "") { meter.keep(t) } else if (meter.idle) pour.running.done()
    }
    /** 다른 앱을 보는 동안 알림. 체험 저울은 빼고 */
    private fun guard(t: Double, on: Boolean, n: () -> Now) = pour.guard.show(t, if (on && scale.isConnected && !scale.state.value.demo) n() else if (on && pour.guard.now != null) n() else null)
    private fun remember(t: Double, kind: String, name: String, where: String, run: () -> JSONObject) {
        if (scale.state.value.demo) return
        pour.running.tick(t) { JSONObject().put("kind", kind).put("name", name).put("where", where).put("run", run()).put("recipe", recipe?.kept() ?: JSONObject.NULL) }
    }
    /** 내리다 만 것을 저장할 때의 시각 */
    private var stamp: Long? = null
    /** 앱이 꺼지기 전에 내리던 것 이어 가기. [halt] = 이어 가지 않고 꺼진 데까지만 저장 */
    fun resume(k: Kept, halt: Boolean) {
        pour.holding = false; pour.running.take()
        val t = now(); val ago = if (halt) 0.0 else k.ago(); result = null; stamp = if (halt) k.at else null
        if (k.kind == Kept.FREE) {
            brew = null; recipe = null; meter.ghost = k.run.optString("ghost").ifEmpty { null }?.let { id -> records.list.value.find { it.id == id }?.ghost() }
            meter.resume(k.run, t, ago); if (halt) meter.halt(t)
        } else { val b = Brew.from(k.run, t, ago) ?: return; recipe = keptRecipe(k.o.optJSONObject("recipe")) ?: b.recipe; band = b.coffee; brew = b; if (halt) b.halt() }
        step()
    }
    override fun onCleared() { pour.running.leave(); pour.guard.stop() }

    private fun publish(t: Double = now(), live: Boolean = scale.live) {
        brew?.let { b ->
            val s = if (ui.samples.size == b.samples.size && b.phase != Phase.DONE && b.phase != Phase.BYPASS) ui.samples else b.shownSamples
            buzz = b.buzz; alarm = b.alarm
            ui = ScaleUi(
                scale.isConnected, if (scale.isConnected) b.shownWeight else 0.0, b.flowShown, b.time(), b.active, b.phase == Phase.PREP || b.phase == Phase.READY,
                meter.autoStart, scale.isConnected && !live && b.active, s, b.finished, b.recipe, b.guide(live), b.canTare,
                dual = mug?.let { b.dualUi(it) }, hit = b.hit, gaps = b.gaps.toList(),
            )
            return
        }
        val s = if (ui.samples.size == meter.samples.size) ui.samples else meter.samples.toList()
        ui = ScaleUi(
            scale.isConnected, meter.weight, meter.flowShown, meter.time(t), meter.running, meter.idle,
            meter.autoStart, scale.isConnected && !live && meter.running, s, meter.finished, ghost = meter.ghost, gaps = meter.gaps.toList(),
            dual = mug?.let { m ->
                val on = !meter.idle; val d = lastDose ?: 0.0
                DualUi(
                    m.w, m.flow, if (on) maxOf(0.0, meter.weight - m.w) else null, Duo(if (ui.dual?.duo?.cs?.size == meter.cs.size) ui.dual!!.duo.cs else meter.cs.toList(), d * absorb),
                    if (on && d > 0 && m.w >= d * 3) Cup("저울 추출", d, maxOf(meter.weight, m.w), m.w) else null,
                )
            },
        )
    }

    private var mug: CupNow? = null
    private var asked = -9.0

    fun startStop() {
        brew?.let { b -> if (b.active) b.stop() else if (b.phase == Phase.PREP && scale.isConnected) { val raw = scale.raw; b.prepared(raw, scale.tare()); pour.mug.zero(now()) }; publish(); return }
        if (meter.running) meter.stop(now()) else meter.start(now()); publish()
    }
    fun tare() {
        brew?.let { b -> if (b.canTare) { val raw = scale.raw; b.tare(raw, scale.tare()); pour.mug.zero(now()) }; publish(); return }
        pour.mug.zero(now()); val sent = scale.tare(); meter.tare(scale.raw, sent); publish()
    }
    /** 레시피로 붓는 중에는 2초 안에 두 번 눌러야 취소 */
    fun reset() {
        val b = brew
        if (b == null) { meter.clear(); publish(); return }
        if (b.active && now() - asked > 2) { asked = now(); scale.say("한 번 더 누르면 이번 추출을 취소해요"); return }
        asked = -9.0; arm()
    }
    fun toggleAuto(on: Boolean) { meter.autoStart = on; prefs.edit { putBoolean("autoStart", on) }; publish() }

    fun discard() { stamp = null; clearDone(); useBean = null; useWater = null; useRecipe = null; scale.say("기록하지 않았어요") }

    /** 레시피로 내린 것은 바로 저장 (웹과 같음) */
    private fun keep(b: Brew) {
        val r = b.finished!!.toRecord(stamp ?: System.currentTimeMillis(), null).tried(scale.state.value.demo); result = r.id; stamp = null
        viewModelScope.launch { records.add(r); if (brew?.active != true) pour.running.done(); updateWidgets(getApplication()) }
    }
    /** 잠깐 들었던 것 → 저장한 기록을 거두고 이어 감 */
    private fun undo() { val id = result ?: return; result = null; delete(id) }
    fun closeResult() { result = null; arm() }

    private fun clearDone() { if (brew != null) arm() else { meter.reset(); publish() } }

    /** 결과 창에서 고른 원두(봉지 번호, 0이면 상온)와 물 */
    var useBean by mutableStateOf<Pair<String, Int>?>(null)
    var useWater by mutableStateOf<String?>(null)
    var useRecipe by mutableStateOf<Recipe?>(null)

    fun save(dose: Double?) {
        val f = meter.finished ?: return
        if (dose != null) { lastDose = dose; prefs.edit { putFloat("dose", dose.toFloat()) } }
        clearDone()
        var r = f.toRecord(stamp ?: System.currentTimeMillis(), dose ?: useRecipe?.dose); stamp = null
        useRecipe?.let { r = r.attach(it) }; if (r.more.isNotEmpty()) r = r.tried(scale.state.value.demo)
        useBean?.let { (id, no) -> shelf.bean(id)?.let { b -> r = r.withBean(b, shelf.take(id, no, dose)) } }
        shelf.water(useWater)?.let { r = r.withWater(it, shelf.waters.value) }
        useBean = null; useWater = null; useRecipe = null
        viewModelScope.launch {
            records.add(r)
            scale.say("기록했어요")
            updateWidgets(getApplication())
        }
    }

    /** 기록의 원두 바꾸기: 전 원두에 되돌리고 새 원두에서 뺌 */
    fun setBean(id: String, bean: String?, no: Int) {
        val r = records.list.value.find { it.id == id } ?: return
        val used = r.uses.takeIf { l -> l.none { it.pack > 0 } }?.sumOf { it.g }?.takeIf { it > 0 } ?: r.dose
        shelf.giveBack(r.uses)
        val b = shelf.bean(bean); val use = if (b != null) shelf.take(b.id, no, used) else emptyList()
        viewModelScope.launch { records.edit(id) { it.withBean(b, use) } }
    }
    fun setWater(id: String, water: String?) = viewModelScope.launch { records.edit(id) { it.withWater(shelf.water(water), shelf.waters.value) } }

    fun delete(id: String) = viewModelScope.launch {
        records.list.value.find { it.id == id }?.let { shelf.giveBack(it.uses) }
        records.remove(id)
        updateWidgets(getApplication())
    }

    // 위의 값이 다 만들어진 뒤에 시작해야 함
    init {
        viewModelScope.launch { records.load() }
        viewModelScope.launch {
            while (true) {
                step()
                delay(if (visible || meter.running || brew?.active == true) 33 else 500)
            }
        }
    }
}

/** 듀얼 계기판과 곡선에 넣을 것 */
fun Brew.dualUi(m: CupNow, more: Cup.() -> Cup = { this }): DualUi {
    val r = recipe; val on = active || phase == Phase.DONE; val c = coffeeNow; val poured = maxOf(weight - r.beansIn, c)
    return DualUi(
        c, if (phase == Phase.BYPASS) 0.0 else m.flow, if (on && phase != Phase.BYPASS && phase != Phase.DONE) inside else null,
        Duo(if (phase == Phase.BYPASS || phase == Phase.DONE) cs.filter { it.t < time() - .05 } else cs.toList(), r.dose * absorb, r.beansIn, coffee),
        if (active && phase != Phase.BYPASS && c >= r.dose * 3) Cup(r.name, r.dose, poured, c).more() else null, hitT != null,
    )
}
