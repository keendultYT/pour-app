package com.keendult.pour.test.scale

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** 한 점: 시간 · 압력 · 커피와 유량(저울이 없으면 null) */
data class ShotPoint(val t: Double, val bar: Double, val w: Double?, val f: Double? = null)

/** 기록한 에스프레소 한 샷 */
data class Shot(
    val id: String, val date: Long, val machine: String, val dose: Double, val target: Double, val seconds: Double,
    val peak: Double, /** 커피(g). 저울이 없었으면 null */ val out: Double?, /** 첫 방울까지 */ val first: Double?, val points: List<ShotPoint>, val demo: Boolean = false, /** 농도계로 잰 값(%) */ val tds: Double? = null,
) {
    val name get() = shotName(machine)
    val ratio get() = out?.takeIf { dose > 0 }?.let { it / dose }

    fun json() = JSONObject().put("id", id).put("date", date).put("mc", machine).put("dose", dose).put("tg", target).put("t", r2(seconds)).put("peak", r2(peak)).also { o ->
        out?.let { o.put("out", r2(it)) }; first?.let { o.put("first", r2(it)) }; if (demo) o.put("demo", true); tds?.let { o.put("tds", r2(it)) }
        o.put("pts", JSONArray().apply { points.forEach { p -> put(JSONArray().put(r2(p.t)).put(r2(p.bar)).also { a -> p.w?.let { a.put(r2(it)); p.f?.let { f -> a.put(r2(f)) } } }) } })
    }
    companion object {
        private fun r2(v: Double) = Math.round(v * 100) / 100.0
        /** 모양이 다르면 null */
        fun from(o: JSONObject): Shot? {
            val id = o.optString("id").ifEmpty { return null }; val a = o.optJSONArray("pts") ?: return null
            fun d(k: String) = o.optDouble(k).takeIf { it.isFinite() }
            val pts = (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { p -> val t = p.optDouble(0); val b = p.optDouble(1); if (t.isFinite() && b.isFinite()) ShotPoint(t, b, p.optDouble(2).takeIf { it.isFinite() }, p.optDouble(3).takeIf { it.isFinite() }) else null } }
            return Shot(id, o.optLong("date"), o.optString("mc").ifEmpty { MACHINES.last() }, d("dose") ?: 0.0, d("tg") ?: 0.0, d("t") ?: 0.0, d("peak") ?: 0.0, d("out"), d("first"), flowed(pts), o.optBoolean("demo"), d("tds"))
        }
    }
}

val MACHINES = listOf("카페랏 로봇", "플레어", "그 밖의 레버")
fun shotName(machine: String) = (if (machine == MACHINES.last()) "레버" else machine) + " 한 샷"

/** 유량을 다듬는 폭(초) */
internal const val FLOW_SPAN = 1.2
/**
 * 그래프의 유량: 앞뒤 [FLOW_SPAN]초 무게의 기울기(가까울수록 크게 침). 0.1g씩 오르는 무게를 0.1초로 나누면 1g/s씩 튀어서 다듬음 (사용자: "스무딩 걸어야겠다").
 * 앞뒤를 같이 봐서 곡선이 늦게 따라오지 않고, 예전 기록도 열 때 같이 다듬어짐. 압력과 무게는 그대로
 */
fun flowed(l: List<ShotPoint>): List<ShotPoint> {
    var from = 0
    return l.map { p ->
        if (p.w == null) return@map p
        while (l[from].t <= p.t - FLOW_SPAN) from++
        var n = 0.0; var st = 0.0; var sw = 0.0; var stt = 0.0; var stw = 0.0; var i = from
        while (i < l.size && l[i].t < p.t + FLOW_SPAN) { val q = l[i++]; val w = q.w ?: continue; val d = q.t - p.t; val r = abs(d) / FLOW_SPAN; val z = (1 - r * r * r).let { it * it * it }
            n += z; st += z * d; sw += z * w; stt += z * d * d; stw += z * d * w }
        val v = n * stt - st * st; p.copy(f = if (v < 1e-6) p.f ?: 0.0 else ((n * stw - st * sw) / v).coerceAtLeast(0.0))
    }
}

/** 예상 TDS와 수율(%). [lo]~[hi] = 예상 범위, [times] = 맞추는 데 쓴 내 측정 수 */
data class ShotTds(val tds: Double, val ey: Double, val spread: Double, val times: Int) { val lo get() = tds * (1 - spread); val hi get() = tds * (1 + spread); val eyLo get() = ey * (1 - spread); val eyHi get() = ey * (1 + spread) }
/** 비율만 본 수율(%). 길게 뽑을수록 오르지만 뒤로 갈수록 조금씩만 오르는 곡선. 흔히 쓰는 1:2에 20%가 되게 잡은 짐작값 */
fun shotYield(ratio: Double) = 24 * (1 - kotlin.math.exp(-.9 * ratio))
/** [past]에서 같은 머신으로 재어 적은 값이 있으면 그만큼 맞춤. 가운데 값이라 하나가 튀어도 덜 흔들림 */
fun shotTds(dose: Double, out: Double, machine: String, past: List<Shot>, id: String? = null): ShotTds? {
    if (dose <= 0 || out <= 0) return null
    val ks = past.filter { it.id != id && !it.demo && it.machine == machine && it.tds != null }.sortedByDescending { it.date }.mapNotNull { s -> s.ratio?.takeIf { it > 0 }?.let { s.tds!! * it / shotYield(it) } }.filter { it in .6..1.5 }.take(10)
    val k = if (ks.isEmpty()) 1.0 else median(ks); val r = out / dose; val ey = shotYield(r) * k
    return ShotTds(ey / r, ey, when (ks.size) { 0 -> .1; 1 -> .06; 2 -> .045; else -> .03 }, ks.size)
}

/** 끝난 샷 (저장 전) */
data class ShotEnd(val seconds: Double, val peak: Double, val out: Double?, val first: Double?, val points: List<ShotPoint>)

/**
 * 압력으로 시작과 끝을 아는 에스프레소 한 샷. 시간은 밖에서 초로 넣어 줌 → 기기 없이 시험할 수 있음.
 *  - 시작: 압력이 0.5bar를 0.3초 넘기면. 시간은 압력이 막 오르기 시작한 때부터
 *  - 끝(저울이 있을 때): 압력이 아니라 커피로 앎. 압력이 0 가까이 빠진 뒤 무게가 3초 멈추거나, 나오던 중에 컵을 들면 그 순간까지
 *    · 압력이 빠져도 주르륵 나오는 동안은 이어짐(길어도 45초). 몇 g 안 나왔을 때 뺀 것은 뜸으로 보고 12초, 첫 방울 전이면 25초 기다림
 *    · 레버를 안 놓아 압력이 남아 있어도 커피가 10초 멈추면 끝. 컵을 잠깐 들었다 바로 놓으면 이어짐
 *    · 커피가 이미 멈춘 뒤에 컵을 들었으면 든 때가 아니라 멈춘 때까지
 *  - 끝(저울이 없을 때): 압력이 빠지고 4초. 시간은 압력이 빠진 때까지
 */
class ShotMeter {
    var running = false; private set
    var finished: ShotEnd? = null; private set
    var bar = 0.0; private set
    /** 컵에 담긴 커피. 저울이 없으면 null */
    var weight: Double? = null; private set
    var peak = 0.0; private set
    var first: Double? = null; private set
    /** 압력이 빠진 시각 */
    var low: Double? = null; private set
    val points = ArrayList<ShotPoint>()
    /** 지금 나오는 빠르기(g/s). 저울이 보낸 값이 있으면 그대로, 없으면 방금 [FLOW_SPAN]초 무게의 기울기 */
    var flow = 0.0; private set
    private var flowT = -1.0
    private val recent = ArrayDeque<Pair<Double, Double>>()

    private var t0 = 0.0
    private var byHand = false
    private var ready = false
    private var over = -1.0
    private var down = -1.0
    private var zero = 0.0
    private var raw: Double? = null
    private var rawAt = 0.0
    private var dropAt = -1.0
    /** 무게가 마지막으로 움직인 때와 그 무게 */
    private var moveT = 0.0
    private var moveW = 0.0
    /** 첫 방울 때의 기준. 여기서 15g 넘게 꺼지면 컵을 든 것 */
    private var home: Double? = null
    private var liftT = -1.0
    private val before = ArrayDeque<ShotPoint>()
    /** 4bar 아래의 낮은 압력을 2초 넘게 유지하는 중. 바로 세게 누르면 한 번도 켜지지 않음 */
    var soaking = false; private set
    private var soakBar = 0.0

    fun time(now: Double) = finished?.seconds ?: if (running) now - t0 else 0.0

    /** [w] = 저울 무게, [at] = 그 무게를 받은 시각. [alive] = 압력 신호가 오는 중, [sent] = 저울이 보낸 유량 */
    fun tick(now: Double, press: Double, alive: Boolean, w: Double?, at: Double = now, sent: Double? = null) {
        if (finished != null) return
        if (alive) bar = press
        if (running) weigh(w, at) else { zero = 0.0; raw = w; rawAt = at; weight = w }
        rate(at, sent)
        if (!running) { wait(now, alive, w); return }

        val t = now - t0; peak = maxOf(peak, bar)
        if (points.isEmpty() || t - points.last().t >= .1) points += ShotPoint(t, bar, weight, weight?.let { flow })
        soak(t)
        weight?.let { x -> if (first == null) { if (x < .5) dropAt = -1.0 else if (dropAt < 0) dropAt = t else if (t - dropAt >= .8) { first = dropAt; home = zero } }
            if (abs(x - moveW) >= .3) { moveW = x; moveT = t } }
        // 컵을 들었다: 1초 안에 돌아오지 않으면 든 순간까지가 한 샷
        val h = home
        if (w != null && h != null && zero < h - 15) { if (liftT < 0) liftT = t; if (t - liftT >= 1) { lifted(liftT); return } } else liftT = -1.0
        val still = if (liftT >= 0) 0.0 else t - moveT
        // 신호가 끊긴 동안은 압력이 빠진 것으로 보지 않고, 10초가 넘으면 마무리
        if (!alive) { if (down < 0) down = now; val x = now - down; if (x > 10 && (w == null || still >= 3 || x > 45)) end(if (w == null) down - t0 else maxOf(down - t0, moveT)); return }
        down = -1.0
        if (bar >= if (peak < 1.2) .3 else (peak * .25).coerceAtMost(1.0)) { low = null; if (w != null && first != null && (weight ?: 0.0) >= 10 && still >= 10) end(moveT); return }
        val from = low ?: t.also { low = it }; val gone = t - from
        if (peak < 1) { if (!byHand && gone > 3) reset(); return }
        val x = weight
        val stop = if (x == null || w == null) gone >= 4 else if (first == null && x < 1) gone >= 25 else gone >= 2 && still >= (if (x < 5) 12 else 3) || gone >= 45
        if (stop) { val at = if (x == null || w == null || first == null) from else maxOf(from, moveT); if (!byHand && at < 3) reset() else end(at) }
    }

    private fun soak(t: Double) {
        if (peak >= 4) { soaking = false; return }
        if (soaking) { if (bar > soakBar + .8) soaking = false; return }
        val l = points.takeLastWhile { it.t >= t - 2 }
        if (t >= 2 && l.all { it.bar >= .8 } && l.maxOf { it.bar } - l.minOf { it.bar } < .8) { soaking = true; soakBar = bar }
    }

    /** 컵을 놓거나 들어 확 바뀐 무게는 커피로 세지 않음 */
    private fun weigh(w: Double?, at: Double) {
        if (w == null) { if (raw == null) weight = null; return }
        val had = raw
        if (had == null) zero = w - (weight ?: 0.0)
        else if (at > rawAt && abs(w - had) > 3 + 8 * (at - rawAt).coerceAtMost(1.0)) zero += w - had
        raw = w; rawAt = at; weight = (w - zero).coerceAtLeast(0.0)
    }

    private fun rate(at: Double, sent: Double?) {
        val w = weight; if (w == null) { flow = 0.0; flowT = -1.0; recent.clear(); return }
        if (flowT < 0 || w < recent.last().second - 3) { flow = 0.0; flowT = at; recent.clear(); recent += at to w; return }
        if (at - flowT < .095) return   // 한꺼번에 몰려온 신호로 나누면 값이 튀어서 0.1초마다
        flowT = at; recent += at to w; while (recent.first().first < at - FLOW_SPAN) recent.removeFirst()
        val mt = recent.sumOf { it.first } / recent.size; val mw = recent.sumOf { it.second } / recent.size; val v = recent.sumOf { (it.first - mt) * (it.first - mt) }
        flow = (sent?.takeIf { it in -5.0..20.0 } ?: if (v > 0) recent.sumOf { (it.first - mt) * (it.second - mw) } / v else 0.0).coerceAtLeast(0.0)
    }

    private fun wait(now: Double, alive: Boolean, w: Double?) {
        if (!alive) { ready = false; over = -1.0; before.clear(); return }
        before.addLast(ShotPoint(now, bar, w)); while (before.first().t < now - 2) before.removeFirst()
        if (bar < .3) ready = true
        if (bar < .5) { over = -1.0; return }
        if (!ready) return
        if (over < 0) over = now
        if (now - over >= .3) begin(before.toList().takeLastWhile { it.bar > .1 }.ifEmpty { listOf(before.last()) }, false)
    }

    private fun begin(l: List<ShotPoint>, hand: Boolean) {
        val at = l.first(); clear(); running = true; byHand = hand; t0 = at.t
        l.lastOrNull { it.w != null }?.w?.let { raw = it; zero = at.w ?: it; weight = (it - zero).coerceAtLeast(0.0) } ?: run { raw = null; weight = null }
        for (p in l) if (points.isEmpty() || p.t - t0 - points.last().t >= .1) points += ShotPoint(p.t - t0, p.bar, p.w?.let { (it - zero).coerceAtLeast(0.0) }, p.w?.let { 0.0 })
        peak = l.maxOf { it.bar }
    }
    /** 드는 손이 건드린 무게는 버리고, 들기 바로 전의 커피로 */
    private fun lifted(at: Double) {
        points.lastOrNull { it.t <= at - .2 }?.let { p -> weight = p.w; while (points.last().t > p.t) points.removeAt(points.size - 1) }
        val w = weight; val stop = if (low == null || w == null) null else points.firstOrNull { (it.w ?: 0.0) >= w - .3 }?.t
        end(if (stop != null && at - stop > .8) maxOf(stop, low!!) else at)
    }
    /** 끝난 뒤를 지켜본 몇 초는 그래프에서 뺌. 압력이 빠지는 끝자락은 남김 */
    private fun end(sec: Double) {
        running = false; val l = ArrayList<ShotPoint>()
        for (p in points) { if (p.t > sec + .05 && (low == null || p.t > sec + .8 || l.lastOrNull().let { it == null || it.bar < .15 })) break; l += p }
        finished = ShotEnd(sec, peak, weight?.takeIf { it >= 1 }, first, flowed(l))
    }

    fun start(now: Double) { if (!running && finished == null) begin(listOf(ShotPoint(now, bar, raw)), true) }
    fun stop(now: Double) { if (running) { val t = now - t0; if (peak < 1 && (weight ?: 0.0) < 1) reset() else end(if (first != null) t else low ?: t) } }
    fun reset() { clear(); running = false; finished = null; ready = bar < .3 }
    private fun clear() { points.clear(); before.clear(); peak = 0.0; first = null; low = null; over = -1.0; down = -1.0; dropAt = -1.0; moveT = 0.0; moveW = 0.0; home = null; liftT = -1.0; weight = null; finished = null; soaking = false; flow = 0.0; flowT = -1.0; recent.clear() }
}
