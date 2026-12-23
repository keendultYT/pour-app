package com.keendult.pour.test.scale

import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Step
import com.keendult.pour.test.data.scoreOf
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

data class Sample(val t: Double, val w: Double)

/** 끝낸 추출 (저장 전) */
data class Finished(
    val seconds: Double, val water: Double, val samples: List<Sample>, val dose: Double?, val kind: String,
    /** 레시피로 내렸을 때만: 푸어별 결과 · 더한 물 · 커피액(어림) · 잰 가루 */
    val recipe: Recipe? = null, val steps: List<Step> = emptyList(), val bypass: Double = 0.0, val cup: Double? = null, val grounds: Double? = null, /** 서버 무게를 알아 [cup]을 저울로 잰 것 */ val cupReal: Boolean = false,
    /** 컵 저울도 같이 쟀으면 */ val dual: Dual? = null, /** 따라 내린 기록과 비슷한 정도 */ val ghost: Ghost? = null, val follow: Int? = null,
    /** 재지 못한 구간 · 앱이 꺼진 데까지만 저장한 것 */ val gaps: List<Gap> = emptyList(), val halted: Boolean = false,
) {
    /** 빠진 데가 있어 점수를 매기지 않음 */
    val broken get() = halted || gaps.isNotEmpty()
    val poured get() = water - (recipe?.beansIn ?: 0.0)
    val score by lazy { recipe?.takeIf { !broken }?.let { scoreOf(steps, samples, seconds, it.endMin, it.endMax) } }
}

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

/**
 * 그래프에 그릴 유량(g/s): 점마다 앞뒤 1.8초의 기울기를, 가까울수록 크게 쳐서 구함.
 * 저울은 0.1g씩 띄엄띄엄 알려 줘서 두 점만 빼면 톱니가 됨. 저울 신호와 적는 때가 어긋나 생기는 물결도 이 폭에서 가라앉음. [gaps](못 잰 구간) 너머의 점은 안 봄
 */
fun flows(s: List<Sample>, gaps: List<Gap> = emptyList()): List<Double> {
    val part = IntArray(s.size); for (i in 1 until s.size) part[i] = part[i - 1] + if (gaps.any { q -> val m = (q.from + q.to) / 2; s[i - 1].t <= m && m < s[i].t }) 1 else 0
    var lo = 0
    return s.mapIndexed { i, p ->
        while (p.t - s[lo].t >= SEE) lo++
        var n = 0.0; var st = 0.0; var sw = 0.0; var tt = 0.0; var tw = 0.0
        var j = lo
        while (j < s.size && s[j].t - p.t < SEE) {
            if (part[j] == part[i]) { val x = s[j].t - p.t; val y = s[j].w - p.w; val k = (1 - (x / SEE) * (x / SEE)).let { it * it }; n += k; st += k * x; sw += k * y; tt += k * x * x; tw += k * x * y }
            j++
        }
        val d = n * tt - st * st
        if (d > 1e-9) ((n * tw - st * sw) / d).coerceIn(0.0, 30.0) else 0.0
    }
}
private const val SEE = 1.8

/**
 * 지금 유량(g/s). 저울이 보낸 신호마다 한 점씩 넣고 최근 구간의 기울기를 구함.
 * 한 신호 만에 물로는 못 늘 만큼 뛰면(물건을 올림·내림·툭 침) 그 앞을 버리고, 무게가 가라앉을 때까지 앞 유량을 그대로 둠.
 * 붓는 동안은 0.7초만 봐서 빨리 따라가고, 무게가 도로 줄면(드리퍼 흔들기) 1.4초를 봐서 덜 튐.
 */
class Flow {
    var value = 0.0; private set
    /** 화면 숫자: 0.25초마다, 크게 바뀔 때만 바로. 제자리에서 깜빡이지 않게 */
    var shown = 0.0; private set
    /** 거르지 않은 기울기 */
    var slope = 0.0; private set
    private val pts = ArrayDeque<Sample>()
    private var shownAt = -1.0
    private var jumpAt = -9.0
    /** 방금 무게가 확 뛰어 아직 가라앉는 중 */
    var settling = false; private set

    fun clear() { pts.clear(); value = 0.0; shown = 0.0; slope = 0.0; shownAt = -1.0; jumpAt = -9.0; settling = false }

    /** [at] = 이 무게를 받은 시각 */
    fun tick(now: Double, dt: Double, at: Double, w: Double) {
        val prev = pts.lastOrNull()
        val last = prev?.t ?: -9.0
        if (at > last) {
            val step = if (prev == null) 0.0 else abs(w - prev.w)
            if (step > 2 && step / max(at - last, 0.08) > 25) { pts.clear(); jumpAt = at }
            pts.addLast(Sample(at, w))
        } else if (now - last > 0.3) pts.addLast(Sample(now, w))   // 무게가 그대로면 신호를 안 보내는 저울
        while (pts.size > 3 && now - pts.first().t > 1.4) pts.removeFirst()
        var top = -1e9
        var back = 0.0
        for (p in pts) { top = max(top, p.w); back = max(back, top - p.w) }
        val from = now - if (back > 1) 1.4 else 0.7
        settling = now - jumpAt < 0.45
        if (settling) { slope = 0.0; if (now - jumpAt < 0.2) while (pts.size > 1) pts.removeFirst() }
        else slope = fit(pts.dropWhile { it.t < from })
        if (!settling) value += ((if (abs(slope) > 25) 0.0 else slope) - value) * (1 - exp(-dt / 0.1))
        val gap = abs(value - shown)
        if (now - shownAt >= 0.25 && gap >= 0.1 || gap >= 0.8 || value < 0.05 && now - shownAt >= 0.25) { shown = value; shownAt = now }
    }

    private fun fit(q: List<Sample>): Double {
        val n = q.size
        if (n < 3 || q.last().t - q.first().t < 0.15) return 0.0
        // 늘어난 무게가 거의 한 신호에 몰려 있으면 붓는 게 아니라 건드린 것
        val gain = abs(q.last().w - q.first().w)
        if (q.zipWithNext().maxOf { (a, b) -> abs(b.w - a.w) } > max(0.5, gain * 0.7)) return 0.0
        val y = List(n) { i -> if (i == 0 || i == n - 1) q[i].w else median(listOf(q[i - 1].w, q[i].w, q[i + 1].w)) }
        val mt = q.sumOf { it.t } / n
        val my = y.sum() / n
        return q.indices.sumOf { (q[it].t - mt) * (y[it] - my) } / q.sumOf { (it.t - mt) * (it.t - mt) }
    }
}

/**
 * 레시피 없이 재기 (웹 저울 화면 SC와 같은 규칙). 시간은 밖에서 초로 넣어 줌 → 기기 없이 시험할 수 있음.
 * [tick]을 0.03초쯤마다 부름.
 */
class Meter {
    var autoStart = false
    var weight = 0.0; private set
    private val rate = Flow()
    val flow get() = rate.value
    val flowShown get() = rate.shown
    var running = false; private set
    var autoDose: Double? = null; private set
    var finished: Finished? = null; private set
    val samples = ArrayList<Sample>()
    /** 컵 저울(커피액) 곡선 */
    val cs = ArrayList<Sample>()
    /** 앱이 멈춰 재지 못한 구간 */
    val gaps = ArrayList<Gap>()
    private var gapFrom: Double? = null
    private var halted = false
    /** 따라 내릴 기록 */
    var ghost: Ghost? = null
    private val cmed = ArrayDeque<Sample>()
    private var cpk = 0.0
    private var mug: Double? = null

    var offset = 0.0
    private var acc = 0.0
    private var t0 = 0.0
    private var arm = 0.0
    private var wasConnected = false
    private var lastTick = 0.0
    private var lastSample = -1.0
    private var peak = 0.0
    private val med = ArrayDeque<Sample>()
    private val dose = ArrayDeque<Sample>()
    private val seg = ArrayList<Double>()

    private data class Drop(val at: Double, val t: Double, val peak: Double, val cup: Boolean = false, val cpk: Double = 0.0)
    private var drop: Drop? = null
    private var auto: Drop? = null

    fun time(now: Double) = acc + if (running) now - t0 else 0.0
    val idle get() = !running && acc == 0.0

    /** 이번에 이어서 재기로 돌아갔으면 true */
    fun tick(now: Double, raw: Double, connected: Boolean, at: Double = now, cup: CupNow? = null): Boolean {
        mug = cup?.w
        val dt = (now - lastTick).coerceIn(0.0, 0.5)
        if (running && now - lastTick > LOST) { if (gapFrom == null) gapFrom = time(lastTick); med.clear(); cmed.clear(); rate.clear(); drop = null }
        lastTick = now
        if (!connected) { med.clear(); rate.clear(); dose.clear(); weight = 0.0; wasConnected = false; return false }
        val w = raw - offset
        weight = w
        if (idle) trackDose(now, w)
        med.addLast(Sample(now, w))
        while (med.size > 1 && now - med.first().t > 0.6) med.removeFirst()
        val wm = median(med.map { it.w })
        if (cup != null) cmed.addLast(Sample(now, cup.w)) else cmed.clear()
        while (cmed.size > 1 && now - cmed.first().t > 0.6) cmed.removeFirst()
        val cm = if (cup != null) median(cmed.map { it.w }) else null
        rate.tick(now, dt, at, w)
        val f = rate.slope
        val jump = rate.settling || abs(f) > 25
        var resumed = false
        if (running) {
            val t = time(now)
            gapFrom?.let { gaps.add(Gap(it, t)); gapFrom = null }
            if (t - lastSample >= 0.2) { samples.add(Sample(t, max(0.0, w))); if (cup != null) cs.add(Sample(t, max(0.0, cup.w))); lastSample = t }
            checkEnd(now, wm, cm)
        } else if (auto != null) resumed = checkUndo(now, wm, cm)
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
        gapFrom?.let { gaps.add(Gap(it, time(now))); gapFrom = null }
        acc = time(now); running = false
        if (acc > 5 && peak > 10) finish(acc, peak, "manual", mug?.let { max(0.0, it) })
    }

    fun tare(raw: Double, sentToScale: Boolean) {
        offset = if (sentToScale) 0.0 else raw
        arm = 0.0; rate.clear(); med.clear()
    }

    fun clear() {
        gaps.clear(); gapFrom = null; halted = false
        running = false; acc = 0.0; samples.clear(); cs.clear(); cmed.clear(); cpk = 0.0; lastSample = -1.0; peak = 0.0
        drop = null; auto = null; finished = null; arm = weight
    }

    // ---------- 앱이 꺼져도 이어 가게 ----------
    fun keep(now: Double): JSONObject = JSONObject().put("t", time(now)).put("offset", offset).put("weight", weight).put("s", samples.pack()).put("cs", cs.pack()).put("peak", peak).put("cpk", cpk)
        .opt("dose", autoDose).put("gaps", gaps.gapsJson()).opt("gapFrom", gapFrom).put("ghost", ghost?.id.orEmpty())
    /** 적어 둔 데서 이어서 잼. [ago] = 꺼진 뒤 흐른 초 */
    fun resume(o: JSONObject, now: Double, ago: Double) {
        clear(); running = true; acc = o.n("t") ?: 0.0; t0 = now - ago; lastTick = t0; offset = o.n("offset") ?: 0.0; peak = o.n("peak") ?: 0.0; cpk = o.n("cpk") ?: 0.0; autoDose = o.n("dose")
        weight = o.n("weight") ?: 0.0
        samples += o.optString("s").unpack(); cs += o.optString("cs").unpack(); gaps += o.optJSONArray("gaps").gaps(); gapFrom = o.n("gapFrom"); lastSample = samples.lastOrNull()?.t ?: -1.0
    }
    /** 꺼졌을 때까지만으로 끝냄 */
    fun halt(now: Double) { halted = true; mug = cs.lastOrNull()?.w; stop(now) }

    fun clearDose() { autoDose = null; seg.clear(); dose.clear() }

    /** 결과 창을 열어 둔 동안 이어서 재기를 막음 (저장·버리기를 누른 뒤) */
    fun reset() { clear(); clearDose() }

    private fun finish(t: Double, w: Double, kind: String, coffee: Double?) {
        val s = monotone(samples.filter { it.t < t - 0.05 }) + Sample(t, w)
        val c = coffee?.takeIf { cs.size > 3 }?.let { Math.round(it * 10) / 10.0 }
        finished = Finished(
            t, w, s, autoDose, kind, cup = c, cupReal = c != null, dual = c?.let { Dual(monotone(smooth(cs.filter { q -> q.t < t - 0.05 })) + Sample(t, it)) },
            ghost = ghost, follow = ghost?.takeIf { gaps.isEmpty() && !halted }?.let { followScore(s, t, it) }, gaps = gaps.filter { it.from < t }, halted = halted,
        )
    }

    /** 드리퍼를 들어 무게가 확 빠진 채 2초, 또는 컵 저울에서 컵을 뺀 채 1초 → 끝 */
    private fun checkEnd(now: Double, wm: Double, cm: Double?) {
        val t = time(now)
        peak = max(peak, wm); if (cm != null) cpk = max(cpk, cm)
        if (t < 8) return
        val out = cm != null && cpk > 10 && cm < cpk - max(10.0, cpk * .3)
        if (!out && !(peak > 15 && wm < peak - max(15.0, peak * 0.2))) { drop = null; return }
        val d = drop?.takeIf { it.cup == out } ?: Drop(now, t, peak, out, cpk).also { drop = it }
        if (now - d.at >= if (out) 1 else 2) {
            running = false; acc = d.t; auto = d
            samples.removeAll { it.t > d.t }; cs.removeAll { it.t > d.t }
            if (out) finish(d.t, d.peak, "cup", d.cpk) else finish(d.t, d.peak, "dripper", mug?.let { max(0.0, it) })
        }
    }

    /** 든 지 6초 안에 다시 올리면 이어서 잼 */
    private fun checkUndo(now: Double, wm: Double, cm: Double?): Boolean {
        val a = auto ?: return false
        if (now - a.at > if (a.cup) 7 else 8) { auto = null; return false }
        if (if (a.cup) cm == null || cm < a.cpk - 5 else wm < a.peak - 5) return false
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
