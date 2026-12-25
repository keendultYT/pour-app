package com.keendult.pour.wear

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.absorbOf
import com.keendult.pour.test.data.toJson
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Finished
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.Meter
import com.keendult.pour.test.scale.Phase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.max

sealed interface At {
    data object Home : At
    /** 저울 찾는 중. [list]면 직접 고르기 */ data class Find(val list: Boolean = false) : At
    data object Modes : At
    data object Free : At
    data object Groups : At
    data class Group(val name: String) : At
    data class Info(val id: String) : At
    data object Brewing : At
    data class Result(val id: String) : At
    data object History : At
    data object Phone : At
}

/** 그냥 재기 화면 */
data class FreeUi(val on: Boolean = false, val live: Boolean = false, val name: String = "", val weight: Double = 0.0, val time: Double = 0.0, val flow: Double = 0.0, val running: Boolean = false)
data class BrewUi(val look: Look, val phase: Phase, val dosed: Boolean = false, val paused: Boolean = false, val water: Boolean = false)

class WatchModel(app: Application) : AndroidViewModel(app) {
    private val bloom = app as WearApp
    val scale = bloom.scale; val records = bloom.records; val phone = bloom.phone
    private val buzz = bloom.buzz
    private val prefs = app.getSharedPreferences("watch", Context.MODE_PRIVATE)

    val stack = mutableStateListOf<At>(At.Home)
    val at get() = stack.last()
    var free by mutableStateOf(FreeUi()); private set
    var brewUi by mutableStateOf<BrewUi?>(null); private set
    var phoneLook by mutableStateOf<Look?>(null); private set
    /** 붓는 중에 화면을 누르면 나오는 버튼 */
    var buttons by mutableStateOf(false)
    /** 붓기 시작하면 저절로 재기 */
    var auto by mutableStateOf(prefs.getBoolean("auto", true)); private set
    var recent by mutableStateOf(prefs.getString("recent", "").orEmpty().split('\n').filter { it.isNotEmpty() }); private set

    private val meter = Meter()
    private var brew: Brew? = null
    private var saved: String? = null
    private val cues = Cues()
    private fun now() = SystemClock.elapsedRealtime() / 1000.0
    private var session = Any()

    val book get() = bloom.book
    fun recipe(id: String) = book.find(id)
    /** 내리는 중에는 밀어서 나가지 않음 */
    val busy get() = at == At.Brewing && brew?.active == true || at == At.Free && free.running

    init {
        viewModelScope.launch { records.load() }
        viewModelScope.launch {
            var was = Link.OFF
            scale.state.collect { s ->
                if (s.link == Link.ON && was != Link.ON) { buzz(Cue.TICK); if (at is At.Find) { stack.removeAt(stack.lastIndex); stack += At.Modes } }
                was = s.link
            }
        }
        phone.onTold = ::told; phone.onMail = ::mail
    }

    // ---------- 오가기 ----------
    fun open(a: At) {
        if (a is At.Find) { if (scale.isConnected) { stack += At.Modes; return }; if (a.list) { if (at is At.Find) stack.removeAt(stack.lastIndex); scale.startPicking() } else scale.wake() }
        if (a == At.Phone) { scale.disconnect(); told = false; phoneCues.reset(); phoneLook = null; phone.start() }
        if (a == At.Free) loop { meter.reset(); meter.autoStart = auto; saved = null; meter.offset = scale.raw; stepFree() }
        stack += a
    }
    fun back(): Boolean {
        if (stack.size == 1) return false
        if (buttons) { buttons = false; return true }
        if (busy) { if (at == At.Brewing) buttons = true; return true }
        when (val a = stack.removeAt(stack.lastIndex)) {
            is At.Find -> { scale.stopPicking(); scale.rest() }
            At.Modes -> { scale.rest(); scale.disconnect() }   // 저울은 한 곳에만 붙으니 폰이 쓸 수 있게 놓아 줌
            At.Free, At.Brewing -> end()
            At.Phone -> phone.stop()
            is At.Result -> if (a.id == saved && (at == At.Brewing || at == At.Free)) { if (at == At.Brewing) { end(); stack.removeAt(stack.lastIndex) } else { meter.reset(); saved = null } }
            else -> {}
        }
        return true
    }
    private fun end() { session = Any(); brew = null; brewUi = null; buttons = false; saved = null; free = FreeUi(); BrewService.stop(bloom) }

    /** 앱이 화면에 보일 때 · 안 보일 때 */
    fun shown() { if (stack.any { it is At.Find && !it.list || it == At.Modes }) scale.wake() }
    fun hidden() { if (!busy) scale.rest() }
    override fun onCleared() { phone.stop(); scale.rest(); scale.disconnect(); end() }

    private fun loop(first: () -> Unit) {
        val mine = Any(); session = mine; first()
        viewModelScope.launch { while (session === mine) { if (brew != null) stepBrew() else stepFree(); delay(40) } }
    }

    // ---------- 그냥 재기 ----------
    fun flipAuto() { auto = !auto; prefs.edit { putBoolean("auto", auto) } }
    fun startStop() { val t = now(); buzz(Cue.TICK); if (meter.running) meter.stop(t) else meter.start(t); stepFree() }
    fun zero() {
        buzz(Cue.TICK); val b = brew
        if (b != null) { b.tare(scale.raw, scale.tare()); stepBrew(); return }
        if (!meter.running && meter.time(now()) > 0) meter.clear()
        meter.tare(scale.raw, scale.tare()); stepFree()
    }
    private fun stepFree() {
        val t = now(); val on = scale.isConnected; val ran = meter.running
        if (meter.tick(t, scale.raw, on, scale.rawAt)) undo()
        if (meter.running && !ran && meter.time(t) < .2) buzz(Cue.TICK)
        val f = meter.finished; if (f != null && saved == null) save(f)
        free = FreeUi(on, scale.live, scale.state.value.label, meter.weight, meter.time(t), meter.flowShown, meter.running)
        if (meter.running && !scale.state.value.demo) { if (bloom.now == null) BrewService.start(bloom, "측정 중") } else BrewService.stop(bloom)
    }

    // ---------- 레시피로 ----------
    fun brew(r: Recipe) {
        recent = (listOf(r.id) + recent).distinct().take(5); prefs.edit { putString("recent", recent.joinToString("\n")) }
        cues.reset(); saved = null; buttons = false
        demoPour = false; if (scale.state.value.demo) scale.demoAs { Brew.demoDose(r, it) }
        brew = Brew(r, absorb = absorbOf(records.list.value)); stack += At.Brewing
        loop { stepBrew() }
    }
    /** 체험 저울: 가루를 흉내 내다가 준비가 끝나면 붓기를 흉내 */
    private var demoPour = false
    fun prepared() { buzz(Cue.TICK); brew?.prepared(scale.raw, scale.tare()); stepBrew() }
    fun pause() { brew?.let { it.pause(!it.paused); buttons = false; stepBrew() } }
    fun stop() { buttons = false; brew?.stop(); stepBrew() }

    private fun stepBrew() {
        val b = brew ?: return; val live = scale.live
        if (b.tick(now(), scale.raw, live, scale.rawAt)) { undo(); cues.reset() }
        if (scale.state.value.demo && !demoPour && b.phase != Phase.PREP) { demoPour = true; val r = b.recipe; scale.demoAs { Brew.demo(r, it) } }
        val l = lookOf(b, live); val f = b.finished
        cues.next(l, b.index, b.phase == Phase.POUR, f != null, live || !b.active)?.let { buzz(it) }
        brewUi = BrewUi(l, b.phase, b.dosed, b.paused, b.recipe.water != null)
        if (f != null && saved == null) save(f)
        if (b.active && !scale.state.value.demo) { if (bloom.now == null) BrewService.start(bloom, b.recipe.name) } else BrewService.stop(bloom)
    }

    // ---------- 기록 ----------
    private fun save(f: Finished) {
        val r = f.toRecord(System.currentTimeMillis(), f.recipe?.dose ?: f.dose).tried(scale.state.value.demo).with { put("on", "watch") }
        saved = r.id; buttons = false; if (brew == null) buzz(Cue.DONE)
        viewModelScope.launch { records.add(r); if (saved == r.id && (at == At.Brewing || at == At.Free)) stack += At.Result(r.id) }
    }
    /** 드리퍼를 잠깐 들었던 것 → 저장한 기록을 거두고 이어서 잼 */
    private fun undo() { val id = saved ?: return; saved = null; stack.removeAll { it == At.Result(id) }; viewModelScope.launch { records.remove(id) } }
    fun delete(id: String) { viewModelScope.launch { records.remove(id) }; back() }

    // ---------- 폰에 연결 ----------
    private val phoneCues = Cues()
    private var told = false
    private fun told(s: Told) {
        val l = lookOf(s); phoneLook = l
        if (s.phase == Told.DONE && !told) { told = true; felt(Cue.DONE); return }
        if (s.phase != Told.DONE) { if (told || s.phase == Told.PREP) phoneCues.reset(); told = false; phoneCues.next(l, s.step, s.phase == Told.POUR, false, true)?.let { felt(it) } }
    }
    /** 폰 설정에서 진동을 끄면 폰에서 내리는 동안에는 안 울림 */
    private fun felt(c: Cue) { if (prefs.getBoolean("phoneBuzz", true)) buzz(c) }
    fun phoneLost() = felt(Cue.LOST)
    /** 폰의 다음 · 준비 끝 · 시작 단추를 대신 누름 */
    fun phoneTap() { buzz(Cue.TICK); phone.mail(JSONObject().put("t", "tap")) }

    /** 이 워치의 번호. 폰이 다음에도 내 워치인지 알아봄 */
    private val id get() = prefs.getString("id", null) ?: java.util.UUID.randomUUID().toString().also { prefs.edit { putString("id", it) } }
    private val name get() = try { bloom.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.name } catch (_: SecurityException) { null } ?: android.os.Build.MODEL
    private fun mail(o: JSONObject) {
        fun say(t: String) = JSONObject().put("t", t)
        when (o.optString("t")) {
            "hello" -> phone.mail(say("hello").put("id", id).put("name", name).put("ver", BuildConfig.VERSION_NAME).put("book", bloom.mineKey).put("n", bloom.own.size))
            "set" -> prefs.edit { putBoolean("phoneBuzz", o.optBoolean("buzz", true)) }
            "test" -> buzz(Cue.STOP)
            "idle" -> { phoneLook = null; told = false; phoneCues.reset(); phone.rest() }
            "book" -> { bloom.keepMine(o); phone.mail(say("book").put("n", bloom.own.size)) }
            // 저울에 바로 붙어 내린 기록. 폰이 받았다고 할 때까지는 다음에도 다시 보냄. 체험은 안 보냄
            "records" -> viewModelScope.launch {
                records.load(); val sent = prefs.getStringSet("sent", emptySet()).orEmpty()
                records.list.value.filter { !it.demo && it.id !in sent }.forEach { phone.mail(say("rec").put("r", it.toJson())) }; phone.mail(say("end"))
            }
            "got" -> { val a = o.optJSONArray("ids") ?: return; val have = records.list.value.map { it.id }.toSet()
                prefs.edit { putStringSet("sent", (prefs.getStringSet("sent", emptySet()).orEmpty() + (0 until a.length()).map { a.optString(it) }).filter { it in have }.toSet()) } }
        }
    }
    fun phoneOn() = buzz(Cue.TICK)
}
