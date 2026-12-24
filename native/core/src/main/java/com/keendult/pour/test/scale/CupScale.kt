package com.keendult.pour.test.scale

import com.keendult.pour.test.data.r1

/**
 * 커핑 잔마다 재기 (웹 cpWeigh와 같은 규칙). 잔을 올려 멈추면 그 무게를 0으로 잡고, 잔을 내리면 마지막으로 멈춘 무게를 남김.
 * 이미 올려 둔 잔에 천천히 담으면 그 자리에서 0. 시간은 초.
 */
class CupScale(private val onTouch: () -> Unit, private val onDone: (Double) -> Unit) {
    var filling = false; private set
    private var base = 0.0
    private var low: Double? = null
    private var up: Double? = null
    private var placed = false
    /** 마지막으로 멈춘 무게 */
    private var last: Double? = null
    private val hist = ArrayDeque<Pair<Double, Double>>()
    private var raw = 0.0
    val value get() = if (filling) (raw - base).coerceAtLeast(0.0) else 0.0

    fun reset(from: Double? = null) { filling = false; low = from; up = null; placed = false; last = null; hist.clear() }
    fun lost() { hist.clear() }
    fun zero() { if (filling) { base = raw; last = null } else low = raw; hist.clear() }
    /** 지금 무게로 남기기. 담은 게 없으면 null */
    fun take(): Double? = if (!filling) null else (last ?: r1(raw - base)).takeIf { it > 0 }
    /** 이 잔을 처음부터 */
    fun again() = reset(base)
    fun here() = reset(raw)

    fun tick(t: Double, w: Double, target: Double, dose: Boolean) {
        raw = w
        if (hist.isEmpty() || t - hist.last().first >= .04) hist.addLast(t to w) else hist[hist.lastIndex] = hist.last().first to w
        while (hist.isNotEmpty() && t - hist.first().first > 1.5) hist.removeFirst()
        val q = hist.filter { t - it.first <= .8 }.map { it.second }; val mn = q.min(); val mx = q.max(); val lv = (mn + mx) / 2
        val long = q.size >= 4 && t - hist.first().first > .7
        val stable = long && mx - mn < if (dose) .15 else .6; val still = long && mx - mn < .15
        if (!filling) {
            val l = low
            if (l == null) { if (still) low = lv }
            else if (w > l + 1) {
                val s = up ?: t.also { up = it }
                if (w >= l + 15 && t - s < .7) placed = true                                   // 확 올라가면 잔을 올린 것
                if (placed) { if (still && lv > l + 10) fill(lv) } else if (t - s >= .7) fill(l)
            } else { up = null; placed = false; if (still) low = lv }
        }
        if (filling) {
            if (stable && lv - base >= target * .4) last = r1(lv - base)
            if (w - base > 3) onTouch()
            if (w < base - 5) { val g = last; reset(); if (g != null) onDone(g) }                  // 잔을 내림
        }
    }
    private fun fill(b: Double) { base = b; filling = true; placed = false; up = null; last = null }

    companion object {
        /** 체험 저울: [wait]초 뒤 빈 잔(150g)을 올리고, 담고, 내림 */
        fun demo(time: Double, target: Double, wait: Double = 0.0): Double {
            val x = time - wait
            return when { x < .8 -> 0.0; x < 2.6 -> 150.0; x < 6.6 -> 150 + target * (x - 2.6) / 4; x < 8.6 -> 150 + target; else -> 0.0 }
        }
    }
}
