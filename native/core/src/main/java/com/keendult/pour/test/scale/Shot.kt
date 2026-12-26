package com.keendult.pour.test.scale

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** 한 점: 시간 · 압력 · 커피(저울이 없으면 null) */
data class ShotPoint(val t: Double, val bar: Double, val w: Double?)

/** 기록한 에스프레소 한 샷 */
data class Shot(
    val id: String, val date: Long, val machine: String, val dose: Double, val target: Double, val seconds: Double,
    val peak: Double, /** 커피(g). 저울이 없었으면 null */ val out: Double?, /** 첫 방울까지 */ val first: Double?, val points: List<ShotPoint>, val demo: Boolean = false,
) {
    val name get() = shotName(machine)
    val ratio get() = out?.takeIf { dose > 0 }?.let { it / dose }

    fun json() = JSONObject().put("id", id).put("date", date).put("mc", machine).put("dose", dose).put("tg", target).put("t", r2(seconds)).put("peak", r2(peak)).also { o ->
        out?.let { o.put("out", r2(it)) }; first?.let { o.put("first", r2(it)) }; if (demo) o.put("demo", true)
        o.put("pts", JSONArray().apply { points.forEach { p -> put(JSONArray().put(r2(p.t)).put(r2(p.bar)).also { a -> p.w?.let { a.put(r2(it)) } }) } })
    }
    companion object {
        private fun r2(v: Double) = Math.round(v * 100) / 100.0
        /** 모양이 다르면 null */
        fun from(o: JSONObject): Shot? {
            val id = o.optString("id").ifEmpty { return null }; val a = o.optJSONArray("pts") ?: return null
            fun d(k: String) = o.optDouble(k).takeIf { it.isFinite() }
            val pts = (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { p -> val t = p.optDouble(0); val b = p.optDouble(1); if (t.isFinite() && b.isFinite()) ShotPoint(t, b, p.optDouble(2).takeIf { it.isFinite() }) else null } }
            return Shot(id, o.optLong("date"), o.optString("mc").ifEmpty { MACHINES.last() }, d("dose") ?: 0.0, d("tg") ?: 0.0, d("t") ?: 0.0, d("peak") ?: 0.0, d("out"), d("first"), pts, o.optBoolean("demo"))
        }
    }
}

val MACHINES = listOf("카페랏 로봇", "플레어", "그 밖의 레버")
fun shotName(machine: String) = (if (machine == MACHINES.last()) "레버" else machine) + " 한 샷"

/** 끝난 샷 (저장 전) */
data class ShotEnd(val seconds: Double, val peak: Double, val out: Double?, val first: Double?, val points: List<ShotPoint>)

/**
 * 압력으로 시작과 끝을 아는 에스프레소 한 샷. 시간은 밖에서 초로 넣어 줌 → 기기 없이 시험할 수 있음.
 *  - 시작: 압력이 0.5bar를 0.3초 넘기면. 시간은 압력이 막 오르기 시작한 때부터
 *  - 끝: 압력이 0.3bar 밑으로 빠지고 2초, 커피도 더 안 떨어지면. 걸린 시간은 압력이 빠진 때까지
 *  - 커피가 나오기 전에 압력을 뺀 것은 뜸으로 보고 기다림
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
    private val rate = Flow()
    val flow get() = rate.shown

    private var t0 = 0.0
    private var byHand = false
    private var ready = false
    private var over = -1.0
    private var down = -1.0
    private var last = 0.0
    private var zero = 0.0
    private var raw: Double? = null
    private var rawAt = 0.0
    private var dropAt = -1.0
    private val before = ArrayDeque<ShotPoint>()

    fun time(now: Double) = finished?.seconds ?: if (running) now - t0 else 0.0

    /** [w] = 저울 무게, [at] = 그 무게를 받은 시각. [alive] = 압력 신호가 오는 중 */
    fun tick(now: Double, press: Double, alive: Boolean, w: Double?, at: Double = now) {
        val dt = (now - last).coerceIn(0.0, .5); last = now
        if (finished != null) return
        if (alive) bar = press
        if (running) weigh(w, at) else { zero = 0.0; raw = w; rawAt = at; weight = w }
        weight?.let { rate.tick(now, dt, at, it) } ?: rate.clear()
        if (!running) { wait(now, alive, w); return }

        val t = now - t0; peak = maxOf(peak, bar)
        if (points.isEmpty() || t - points.last().t >= .1) points += ShotPoint(t, bar, weight)
        weight?.let { x -> if (first == null) { if (x < .5) dropAt = -1.0 else if (dropAt < 0) dropAt = t else if (t - dropAt >= .8) first = dropAt } }
        // 신호가 끊긴 동안은 압력이 빠진 것으로 보지 않고, 10초가 넘으면 마무리
        if (!alive) { if (down < 0) down = now; if (now - down > 10) end(down - t0); return }
        down = -1.0
        if (bar >= .3) { low = null; return }
        val from = low ?: t.also { low = it }; val gone = t - from
        if (peak < 1) { if (!byHand && gone > 3) reset(); return }
        val x = weight
        val stop = if (x == null) gone >= 4 else if (first == null && x < 1) gone >= 25 else gone >= 2 && flow < .4 || gone >= 8
        if (stop) { if (!byHand && from < 3) reset() else end(from) }
    }

    /** 컵을 놓거나 들어 확 바뀐 무게는 커피로 세지 않음 */
    private fun weigh(w: Double?, at: Double) {
        if (w == null) { if (raw == null) weight = null; return }
        val had = raw
        if (had == null) zero = w - (weight ?: 0.0)
        else if (at > rawAt && abs(w - had) > 3 + 8 * (at - rawAt).coerceAtMost(1.0)) zero += w - had
        raw = w; rawAt = at; weight = (w - zero).coerceAtLeast(0.0)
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
        rate.clear()
        for (p in l) if (points.isEmpty() || p.t - t0 - points.last().t >= .1) points += ShotPoint(p.t - t0, p.bar, p.w?.let { (it - zero).coerceAtLeast(0.0) })
        peak = l.maxOf { it.bar }
    }
    private fun end(sec: Double) { running = false; finished = ShotEnd(sec, peak, weight?.takeIf { it >= 1 }, first, thin(points)) }

    fun start(now: Double) { if (!running && finished == null) begin(listOf(ShotPoint(now, bar, raw)), true) }
    fun stop(now: Double) { if (running) { val t = now - t0; if (peak < 1 && (weight ?: 0.0) < 1) reset() else end(low ?: t) } }
    fun reset() { clear(); running = false; finished = null; ready = bar < .3 }
    private fun clear() { points.clear(); before.clear(); peak = 0.0; first = null; low = null; over = -1.0; down = -1.0; dropAt = -1.0; weight = null; finished = null }

    companion object {
        /** 저장할 때는 0.2초에 한 점 */
        fun thin(l: List<ShotPoint>): List<ShotPoint> { val o = ArrayList<ShotPoint>(); for (p in l) if (o.isEmpty() || p.t - o.last().t >= .18 || p === l.last()) o += p; return o }
    }
}
