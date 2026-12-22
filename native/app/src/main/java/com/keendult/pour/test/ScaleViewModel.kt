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

    private fun step() {
        val t = now()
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

    fun discard() { meter.reset(); publish(); scale.say("기록하지 않았어요") }

    fun save(dose: Double?) {
        val f = meter.finished ?: return
        meter.reset(); publish()
        viewModelScope.launch {
            records.add(f.toRecord(System.currentTimeMillis(), dose))
            scale.say("기록했어요")
            PourWidget().updateAll(getApplication())
        }
    }

    fun delete(id: String) = viewModelScope.launch {
        records.remove(id)
        PourWidget().updateAll(getApplication())
    }
}
