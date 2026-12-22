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
import com.keendult.pour.test.data.toRecord
import com.keendult.pour.test.scale.Finished
import com.keendult.pour.test.scale.Meter
import com.keendult.pour.test.scale.Sample
import com.keendult.pour.test.widget.PourWidget
import androidx.glance.appwidget.updateAll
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
    fun time() = meter.time(now())

    init {
        viewModelScope.launch { records.load() }
        viewModelScope.launch {
            while (true) {
                step()
                delay(if (visible || meter.running) 33 else 500)
            }
        }
    }

    private var away = false

    private fun step() {
        val t = now()
        // 소분하는 동안은 원두 무게를 추출로 보지 않음
        if (pour.portioning) { away = true; return }
        if (away) { away = false; if (meter.idle) meter.reset() }
        // 신호가 끊긴 동안은 마지막 무게로 끝을 판단하지 않음 (타이머는 실제 시간이라 계속 감)
        val live = scale.live
        if (meter.tick(t, scale.raw, live, scale.rawAt)) scale.say("이어서 재요")
        publish(t, live)
    }

    private fun publish(t: Double = now(), live: Boolean = scale.live) {
        val s = if (ui.samples.size == meter.samples.size) ui.samples else meter.samples.toList()
        ui = ScaleUi(
            scale.isConnected, meter.weight, meter.flowShown, meter.time(t), meter.running, meter.idle,
            meter.autoStart, scale.isConnected && !live && meter.running, s, meter.finished,
        )
    }

    fun startStop() { if (meter.running) meter.stop(now()) else meter.start(now()); publish() }
    fun tare() { val sent = scale.tare(); meter.tare(scale.raw, sent); publish() }
    fun reset() { meter.clear(); publish() }
    fun toggleAuto(on: Boolean) { meter.autoStart = on; prefs.edit { putBoolean("autoStart", on) }; publish() }

    fun discard() { meter.reset(); useBean = null; useWater = null; publish(); scale.say("기록하지 않았어요") }

    /** 결과 창에서 고른 원두(봉지 번호, 0이면 상온)와 물 */
    var useBean by mutableStateOf<Pair<String, Int>?>(null)
    var useWater by mutableStateOf<String?>(null)

    fun save(dose: Double?) {
        val f = meter.finished ?: return
        meter.reset(); publish()
        var r = f.toRecord(System.currentTimeMillis(), dose)
        useBean?.let { (id, no) -> shelf.bean(id)?.let { b -> r = r.withBean(b, shelf.take(id, no, dose)) } }
        shelf.water(useWater)?.let { r = r.withWater(it, shelf.waters.value) }
        useBean = null; useWater = null
        viewModelScope.launch {
            records.add(r)
            scale.say("기록했어요")
            PourWidget().updateAll(getApplication())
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
        PourWidget().updateAll(getApplication())
    }
}
