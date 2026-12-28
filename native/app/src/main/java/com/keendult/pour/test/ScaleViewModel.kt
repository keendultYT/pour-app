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
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.ShotTds
import com.keendult.pour.test.scale.shotTds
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
import com.keendult.pour.test.scale.DemoShot
import com.keendult.pour.test.scale.MACHINES
import com.keendult.pour.test.scale.Shot
import com.keendult.pour.test.scale.ShotEnd
import com.keendult.pour.test.scale.ShotMeter
import com.keendult.pour.test.scale.ShotPoint
import com.keendult.pour.test.data.addShot
import com.keendult.pour.test.data.dropShot
import com.keendult.pour.test.data.putShot
import com.keendult.pour.test.data.shotsIn
import kotlin.math.abs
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
    /** 압력센서로 에스프레소를 내리는 중이면 */
    val shot: ShotUi? = null,
)

/** 고른 머신과 원두(g) · 목표 커피(g) */
data class ShotSet(val machine: String = MACHINES[0], val dose: Double = 18.0, val out: Double = 36.0) { val ratio get() = out / dose }

/** 에스프레소 화면. [weight]가 null이면 저울 없이 압력과 시간만 */
data class ShotUi(
    val bar: Double = 0.0, val weight: Double? = null, val flow: Double = 0.0, val seconds: Double = 0.0, val running: Boolean = false, val set: ShotSet = ShotSet(),
    /** 크게 보여 줄 할 일과 그 밑의 한 줄 */ val todo: String = "", val say: String = "", /** 목표에 닿음 */ val full: Boolean = false, val lost: Boolean = false,
    val points: List<ShotPoint> = emptyList(), val past: Shot? = null, val done: ShotEnd? = null, /** 저장하기 전에 적은 TDS */ val tds: Double? = null,
    /** 압력센서를 기다리는 중 */ val seek: Boolean = false, /** 1g부터 1g씩 늘려 가며 그만 내렸을 때의 예상 TDS */ val est: List<ShotTds> = emptyList(), /** 원 안에서 숨긴 선 */ val hide: Int = 0,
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
    fun time() = brew?.time() ?: if (pulling) shot.time(now()) else meter.time(now())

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
        if (brew?.active == true || meter.running || shot.running) { scale.say("추출을 끝낸 뒤 바꿀 수 있어요"); return false }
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
        if (pour.pouring || pour.portioning || brew?.active == true || meter.running || shot.running || !scale.promote()) return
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
        if (pour.portioning || pour.brewing || pour.holding) { away = true; if (shot.running) shot.reset(); pour.flowing = false; if (!pour.brewing) pour.watch.show(null); return }
        if (away) { away = false; if (meter.idle) meter.reset() }
        // 신호가 끊긴 동안은 마지막 무게로 끝을 판단하지 않음 (타이머는 실제 시간이라 계속 감)
        val live = scale.live
        val m = pour.mug.tick(t); mug = m
        if (espresso(t, live)) return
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

    // ---------- 에스프레소 (압력센서) ----------
    internal val gauge = pour.gauge
    private val shot = ShotMeter()
    /** 지금 화면이 에스프레소 */
    private var pulling = false
    private var gaugeWas = false
    /** 에쏘 칸이 열려 있음 */
    private var open = false
    private var wasDemo = false
    /** 에쏘 칸에 들어오기 전에 골라 둔 레시피. 나가면 되돌림 */
    private var aside: Pair<Recipe, Pair<Double, Double>?>? = null
    /** 체험 샷 때문에 켠 체험 저울 */
    private var lent = false
    /** 원 안에서 숨긴 선 (압력 1, 커피 2, 유량 4) */
    var shotHide by mutableStateOf(prefs.getInt("shotHide", 0)); private set
    fun shotLine(bit: Int) { shotHide = shotHide xor bit; prefs.edit { putInt("shotHide", shotHide) }; step() }
    private var shotZero = 0.0
    private var shotTared = -9.0
    var shotSet by mutableStateOf(ShotSet(prefs.getString("shotMc", null)?.takeIf { it.isNotBlank() } ?: MACHINES[0], prefs.getFloat("shotDose", 18f).toDouble(), prefs.getFloat("shotOut", 36f).toDouble())); private set
    /** 저장한 샷. 새것부터 */
    var shots by mutableStateOf<List<Shot>>(emptyList()); private set
    /** 머신과 원두를 고르는 창 */
    var shotAsk by mutableStateOf(false)
    /** 직접 적는 중인 기기 이름. 고르는 창에서 '직접 적기'를 눌렀을 때만 */
    var shotPen by mutableStateOf<String?>(null); private set
    private var shotOwn by mutableStateOf(prefs.getString("shotOwn", null).orEmpty())
    /** 내가 적은 기기 이름: 마지막에 적은 것과 샷을 남긴 것 */
    val shotMine get() = (listOf(shotOwn) + shotSet.machine + shots.map { it.machine }).filter { it.isNotBlank() && it !in MACHINES && (shotPen == null || it != shotSet.machine) }.distinct().take(6)
    fun askShot() { shotPen = if (shotSet.machine == MACHINES.last()) "" else null; shotAsk = true }
    /** 기기 고르기. 마지막 칸은 이름을 직접 적음 */
    fun pickMachine(m: String) { if (m == MACHINES.last()) { if (shotPen == null) nameMachine("") } else { shotPen = null; setShot(shotSet.copy(machine = m)) } }
    fun nameMachine(s: String) {
        val t = s.replace('\n', ' ').take(20); val m = t.trim(); shotPen = t
        if (m.isNotEmpty() && m !in MACHINES) { shotOwn = m; prefs.edit { putString("shotOwn", m) } }
        setShot(shotSet.copy(machine = m.ifEmpty { MACHINES.last() }))
    }

    fun setShot(s: ShotSet) { shotSet = s; prefs.edit { putString("shotMc", s.machine); putFloat("shotDose", s.dose.toFloat()); putFloat("shotOut", s.out.toFloat()) } }
    /** 에쏘 칸을 열고 닫음. 센서는 여기서만 저절로 붙고, 나가면 끊음 (사용자: 브루잉 할 때 잡히면 안 됨) */
    fun esso(on: Boolean) {
        if (on == open) return
        open = on
        if (on) { val r = recipe; if (r != null || meter.ghost != null) { val b = band; if (pick(null)) aside = r?.let { it to b } } }
        else { val a = aside; aside = null; if (a != null && recipe == null && meter.ghost == null && !shot.running) pick(a.first, a.second) }
        step()
    }

    /** 에스프레소 화면이면 true */
    private fun espresso(t: Double, live: Boolean): Boolean {
        val stay = open || shot.running || shot.finished != null
        if (!stay && gauge.state.value.demo) gaugeOff()
        gauge.want(stay); gauge.tend(scale.state.value.link != Link.CONNECTING, pour.inBrew || shot.running && gauge.isOn)
        val on = gauge.isOn
        if (gaugeWas && !on && stay) scale.say(if (wasDemo) "체험을 끝냈어요" else "압력센서 연결이 끊겼어요")
        gaugeWas = on; if (on) wasDemo = gauge.state.value.demo
        val want = stay && brew == null && result == null && meter.idle && meter.finished == null && meter.ghost == null
        if (want != pulling) {
            pulling = want; shotZero = 0.0
            if (want) { meter.reset(); shot.reset(); demoShot(true) } else { shot.reset(); shotAsk = false; demoShot(false) }
        }
        if (!pulling) return false
        val m = mug; if (t - shotTared < 2.5 && abs(scale.raw) < .3) shotZero = 0.0
        val was = shot.running; val ended = shot.finished != null
        shot.tick(t, gauge.bar, gauge.live, m?.w ?: if (live) scale.raw - shotZero else null, if (m != null) pour.cup.rawAt else scale.rawAt, if (m != null) pour.cup.sentFlow else scale.sentFlow)
        if (was && shotLeft().let { it != null && it <= .5 } && !shotHit) { shotHit = true; alarm++ }
        if (!shot.running) shotHit = false
        if (!ended && shot.finished != null) buzz++
        pour.flowing = shot.running; pour.watch.show(null)
        publishShot(t); return true
    }
    private var shotHit = false
    private fun shotLeft() = shot.weight?.takeIf { shot.first != null }?.let { shotSet.out - it }
    private fun demoShot(on: Boolean) {
        if (on && gauge.state.value.demo) gauge.again()
        if (scale.state.value.demo) scale.demoAs(f = if (on && gauge.state.value.demo) { _ -> DemoShot.cup(gauge.demoTime, shotSet.out) } else null)
    }
    private fun publishShot(t: Double) {
        val w = shot.weight; val r = shot.running; val sec = shot.time(t); val left = shotLeft(); val lost = r && !gauge.live
        val seek = !r && shot.finished == null && !gauge.isOn
        val (a, b) = when {
            seek -> if (gauge.state.value.link == Link.CONNECTING) "압력센서에 연결하고 있어요" to "잠깐만 기다려요" else "압력센서를 켜 주세요" to "켜면 저절로 연결돼요"
            !r -> "레버를 누르면 시작돼요" to if (w != null) if (gauge.state.value.demo && gauge.demoTime < 0) "시작을 누르면 체험 샷이 나와요" else "컵을 올리고 영점을 눌러요" else "저울이 없으면 압력과 시간만 남아요"
            lost -> "센서를 기다리는 중" to "압력 신호가 잠깐 끊겼어요"
            w == null -> if (shot.low != null) "마무리하는 중" to "가장 높은 압력 ${shot.peak.g()}bar" else if (shot.soaking) "뜸 들이는 중" to "${sec.toInt()}초" else "추출 중" to "가장 높은 압력 ${shot.peak.g()}bar"
            // 뜸은 들일 수도, 안 들일 수도 있음: 낮은 압력을 정말 유지할 때만 말하고, 하라고 시키지 않음
            left == null -> if (shot.low != null) (if (shot.peak < 4) "뜸 들이는 중" else "압력이 빠졌어요") to "다시 누르면 이어져요" else if (shot.soaking) "뜸 들이는 중" to "${sec.toInt()}초" else if (shot.peak < 4) "압력을 올리는 중" to "첫 방울을 기다려요" else "곧 나와요" to "첫 방울을 기다려요"
            left <= .5 -> (if (shot.low != null) "마무리하는 중" else "레버를 놓아요") to if (shot.low != null) "커피가 멈추거나 컵을 들면 끝나요" else "목표에 닿았어요"
            shot.low != null -> "마무리하는 중" to "커피가 멈추거나 컵을 들면 끝나요"
            else -> "${left.g()}g 더" to "지금 ${maxOf(0.0, shot.flow).g()}g/s로 나와요"
        }
        val old = ui.shot; val pts = if (old != null && old.points.size == shot.points.size) old.points else com.keendult.pour.test.scale.flowed(shot.points)
        val s = ShotUi(shot.bar, w, shot.flow, sec, r, shotSet, a, b, left != null && left <= .5, lost, pts, shots.firstOrNull { it.machine == shotSet.machine }, shot.finished, shotTds, seek, estimates(), shotHide)
        ui = ScaleUi(scale.isConnected, w ?: 0.0, shot.flow, sec, r, !r, meter.autoStart, shot = s, canTare = !r)
    }
    private var estOf: Any? = null
    private var est = emptyList<ShotTds>()
    private fun estimates(): List<ShotTds> {
        val k = Triple(shotSet.dose, shotSet.machine, shots)
        if (estOf != k) { estOf = k; est = (1..120).mapNotNull { shotTds(k.first, it.toDouble(), k.second, k.third) } }
        return est
    }
    fun saveShot() {
        val f = shot.finished ?: return; val d = System.currentTimeMillis(); val s = shotSet
        val x = Shot("e$d", d, s.machine, s.dose, s.out, f.seconds, f.peak, f.out, f.first, f.points, gauge.state.value.demo, shotTds); nextShot()
        shots = listOf(x) + shots; step()
        viewModelScope.launch { pour.backup.addShot(x); scale.say("기록했어요. 다음 샷에 겹쳐 보여요") }
    }
    fun dropShot() { nextShot(); step(); scale.say("기록하지 않았어요") }
    private var shotTds: Double? = null
    /** 농도계 값. [id]가 null이면 아직 저장하지 않은 샷 */
    fun measure(id: String?, v: Double?) {
        if (id == null) { shotTds = v; step(); return }
        val x = shots.find { it.id == id }?.copy(tds = v) ?: return; shots = shots.map { if (it.id == id) x else it }
        viewModelScope.launch { pour.backup.putShot(x); scale.say(if (v == null) "TDS를 지웠어요" else "TDS를 적었어요") }
    }
    private fun nextShot() { shotTds = null; shot.reset(); if (gauge.state.value.demo) gauge.pause() }
    fun deleteShot(id: String) { shots = shots.filter { it.id != id }; viewModelScope.launch { pour.backup.dropShot(id); scale.say("샷 기록을 지웠어요") } }
    /** 센서 없이 해 보기 */
    fun tryShot() { if (!free()) return; if (brew != null || meter.ghost != null) pick(null); if (!scale.isConnected) { scale.startDemo(); lent = true }; gauge.startDemo(); demoShot(true); step() }
    /** 센서 끊기. 체험이었으면 체험 저울도 같이 */
    fun gaugeOff() { val d = gauge.state.value.demo; gauge.disconnect(); if (shot.running) shot.reset(); if (d && scale.state.value.demo) { if (lent) scale.disconnect() else demoShot(false) }; lent = false }

    private var mug: CupNow? = null
    private var asked = -9.0

    fun startStop() {
        if (pulling) { if (!shot.running && !gauge.isOn) return; if (shot.running) shot.stop(now()) else if (gauge.state.value.demo) gauge.again(4.5) else shot.start(now()); step(); return }
        brew?.let { b -> if (b.active) b.stop() else if (b.phase == Phase.PREP && scale.isConnected) { val raw = scale.raw; b.prepared(raw, scale.tare()); pour.mug.zero(now()) }; publish(); return }
        if (meter.running) meter.stop(now()) else meter.start(now()); publish()
    }
    fun tare() {
        if (pulling) { if (!shot.running) { pour.mug.zero(now()); val r = scale.raw; shotZero = if (scale.tare()) { shotTared = now(); r } else r; if (scale.state.value.demo) shotZero = 0.0 }; return }
        brew?.let { b -> if (b.canTare) { val raw = scale.raw; b.tare(raw, scale.tare()); pour.mug.zero(now()) }; publish(); return }
        pour.mug.zero(now()); val sent = scale.tare(); meter.tare(scale.raw, sent); publish()
    }
    /** 레시피로 붓는 중에는 2초 안에 두 번 눌러야 취소 */
    fun reset() {
        if (pulling) { nextShot(); step(); return }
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
        viewModelScope.launch { pour.backup.load(); pour.backup.rev.collect { shots = pour.backup.book(::shotsIn) } }
        viewModelScope.launch {
            while (true) {
                step()
                delay(if (visible || meter.running || shot.running || brew?.active == true) 33 else 500)
            }
        }
    }
}

/** 되돌리기 버튼이 같이 뜨는 알림 */

/** 듀얼 계기판과 곡선에 넣을 것 */
fun Brew.dualUi(m: CupNow, more: Cup.() -> Cup = { this }): DualUi {
    val r = recipe; val on = active || phase == Phase.DONE; val c = coffeeNow; val poured = maxOf(weight - r.beansIn, c)
    return DualUi(
        c, if (phase == Phase.BYPASS) 0.0 else m.flow, if (on && phase != Phase.BYPASS && phase != Phase.DONE) inside else null,
        Duo(if (phase == Phase.BYPASS || phase == Phase.DONE) cs.filter { it.t < time() - .05 } else cs.toList(), r.dose * absorb, r.beansIn, coffee),
        if (active && phase != Phase.BYPASS && c >= r.dose * 3) Cup(r.name, r.dose, poured, c).more() else null, hitT != null,
    )
}
