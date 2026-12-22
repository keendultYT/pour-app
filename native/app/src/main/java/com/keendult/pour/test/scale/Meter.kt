package com.keendult.pour.test.scale

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

data class Sample(val t: Double, val w: Double)

/** 끝낸 추출 (저장 전) */
data class Finished(val seconds: Double, val water: Double, val samples: List<Sample>, val dose: Double?, val kind: String)

fun median(v: List<Double>): Double {
    if (v.isEmpty()) return 0.0
    val s = v.sorted()
    val n = s.size
    return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2
}

/** 앞뒤 7점(약 1.4초) 가운데 값: 잠깐 튄 값만 지움 */
fun smooth(s: List<Sample>): List<Sample> =
    s.mapIndexed { i, p -> p.copy(w = median(s.subList(max(0, i - 3), minOf(s.size, i + 4)).map { it.w })) }

/** 무게는 늘기만 함 → 스월·들었다 놓은 자국을 지움 */
fun monotone(s: List<Sample>): List<Sample> {
    var m = 0.0
    return s.map { m = max(m, it.w); it.copy(w = m) }
}

/** 1초 창 유량(g/s) */
fun flows(s: List<Sample>): List<Double> = s.mapIndexed { i, p ->
    var j = i
    while (j > 0 && p.t - s[j].t < 1) j--
    val dt = p.t - s[j].t
    if (dt > 0) ((p.w - s[j].w) / dt).coerceIn(0.0, 30.0) else 0.0
}

/**
 * 레시피 없이 재기 (웹 저울 화면 SC와 같은 규칙). 시간은 밖에서 초로 넣어 줌 → 기기 없이 시험할 수 있음.
 * [tick]을 0.03초쯤마다 부름.
 */
class Meter {
    var autoStart = false
    var weight = 0.0; private set
    var flow = 0.0; private set
    var running = false; private set
    var autoDose: Double? = null; private set
    var finished: Finished? = null; private set
    val samples = ArrayList<Sample>()

    private var offset = 0.0
    private var acc = 0.0
    private var t0 = 0.0
    private var arm = 0.0
    private var wasConnected = false
    private var lastTick = 0.0
    private var lastSample = -1.0
    private var peak = 0.0
    private val med = ArrayDeque<Sample>()
    private val fl = ArrayDeque<Sample>()
    private val dose = ArrayDeque<Sample>()
    private val seg = ArrayList<Double>()

    private data class Drop(val at: Double, val t: Double, val peak: Double)
    private var drop: Drop? = null
    private var auto: Drop? = null

    fun time(now: Double) = acc + if (running) now - t0 else 0.0
    val idle get() = !running && acc == 0.0

    /** 이번에 이어서 재기로 돌아갔으면 true */
    fun tick(now: Double, raw: Double, connected: Boolean): Boolean {
        val dt = (now - lastTick).coerceIn(0.0, 0.5); lastTick = now
        if (!connected) { med.clear(); fl.clear(); dose.clear(); flow = 0.0; weight = 0.0; wasConnected = false; return false }
        val w = raw - offset
        weight = w
        if (idle) trackDose(now, w)
        med.addLast(Sample(now, w))
        while (med.size > 1 && now - med.first().t > 0.6) med.removeFirst()
        val wm = median(med.map { it.w })
        fl.addLast(Sample(now, wm))
        while (fl.size > 2 && now - fl[1].t >= 0.8) fl.removeFirst()
        val span = now - fl.first().t
        val f = if (span > 0.15) (wm - fl.first().w) / span else 0.0
        val jump = abs(f) > 25
        var resumed = false
        if (running) {
            val t = time(now)
            if (t - lastSample >= 0.2) { samples.add(Sample(t, max(0.0, w))); lastSample = t }
            checkEnd(now, wm)
        } else if (auto != null) resumed = checkUndo(now, wm)
        flow += ((if (jump) 0.0 else f) - flow) * (1 - exp(-dt / 0.103))
        if (!wasConnected || jump) arm = w
        else if (idle && autoStart && w - arm > 1 && f > 0.2) start(now)
        wasConnected = true
        return resumed
    }

    fun start(now: Double) {
        if (running) return
        auto = null; finished = null; running = true; t0 = now
    }

    /** 정지. 5초·10g이 넘으면 결과를 만듦 */
    fun stop(now: Double) {
        if (!running) return
        acc = time(now); running = false
        if (acc > 5 && peak > 10) finish(acc, peak, "manual")
    }

    fun tare(raw: Double, sentToScale: Boolean) {
        offset = if (sentToScale) 0.0 else raw
        arm = 0.0; fl.clear(); med.clear(); flow = 0.0
    }

    fun clear() {
        running = false; acc = 0.0; samples.clear(); lastSample = -1.0; peak = 0.0
        drop = null; auto = null; finished = null; arm = weight
    }

    fun clearDose() { autoDose = null; seg.clear(); dose.clear() }

    /** 결과 창을 열어 둔 동안 이어서 재기를 막음 (저장·버리기를 누른 뒤) */
    fun reset() { clear(); clearDose() }

    private fun finish(t: Double, w: Double, kind: String) {
        val s = monotone(samples.filter { it.t < t - 0.05 }) + Sample(t, w)
        finished = Finished(t, w, s, autoDose, kind)
    }

    /** 드리퍼를 들어 무게가 확 빠진 채 2초 → 끝 */
    private fun checkEnd(now: Double, wm: Double) {
        val t = time(now)
        peak = max(peak, wm)
        if (t < 8) return
        if (!(peak > 15 && wm < peak - max(15.0, peak * 0.2))) { drop = null; return }
        val d = drop ?: Drop(now, t, peak).also { drop = it }
        if (now - d.at >= 2) {
            running = false; acc = d.t; auto = d
            samples.removeAll { it.t > d.t }
            finish(d.t, d.peak, "dripper")
        }
    }

    /** 든 지 6초 안에 다시 올리면 이어서 잼 */
    private fun checkUndo(now: Double, wm: Double): Boolean {
        val a = auto ?: return false
        if (now - a.at > 8) { auto = null; return false }
        if (wm < a.peak - 5) return false
        acc = a.t + (now - a.at); t0 = now; running = true
        auto = null; drop = null; finished = null
        return true
    }

    /** 멈춘 무게가 0 → 가루(6~40g) → 0(영점)이면 그 가루 무게 */
    private fun trackDose(now: Double, w: Double) {
        dose.addLast(Sample(now, w))
        while (dose.size > 2 && now - dose.first().t > 1) dose.removeFirst()
        if (now - dose.first().t < 0.8) return
        val lo = dose.minOf { it.w }; val hi = dose.maxOf { it.w }
        if (hi - lo >= 0.3) return
        val v = (lo + hi) / 2
        if (seg.isNotEmpty() && abs(seg.last() - v) < 0.5) return
        seg.add(v); if (seg.size > 8) seg.removeAt(0)
        val n = seg.size
        if (n < 3 || abs(seg[n - 1]) >= 0.2 || seg[n - 2] < 6 || seg[n - 2] > 40) return
        for (j in n - 3 downTo 0) {
            if (abs(seg[j]) < 0.2) { autoDose = Math.round(seg[n - 2] * 10) / 10.0; return }
            if (seg[j] < 0 || seg[j] > seg[n - 2] + 0.5) return
        }
    }
}
