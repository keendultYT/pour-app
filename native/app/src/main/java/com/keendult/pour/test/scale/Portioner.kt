package com.keendult.pour.test.scale

import com.keendult.pour.test.data.r1
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 소분 저울 (웹 4.17 pkTick과 같은 규칙). 도징 트레이를 올리면 0을 잡고, 목표에서 멈추면 기록, 트레이를 들었다 다시 올리면 다음 봉지.
 * 시간은 초. 저장은 [onAdd]/[onFix]/[onDrop]이 맡고 여기서는 언제 할지만 정함.
 */
class Portioner(
    val target: Double, val count: Int,
    private val onAdd: (Double) -> Int, private val onFix: (Int, Double) -> Unit, private val onDrop: (Int) -> Unit, private val buzz: () -> Unit = {},
) {
    enum class Phase { ZERO, FILL, DONE, OFF, END }
    data class Bag(val no: Int, val g: Double)

    var phase = Phase.ZERO; private set
    val bags = mutableListOf<Bag>()
    private var base = 0.0
    private var low = Double.MAX_VALUE
    private var hold: Double? = null
    private val hist = ArrayDeque<Pair<Double, Double>>()
    private var raw = 0.0
    val value get() = raw - base
    val rawNow get() = raw

    fun lost() { hist.clear() }

    fun tick(t: Double, w: Double) {
        raw = w
        if (hist.isEmpty() || t - hist.last().first >= .04) hist.addLast(t to w) else hist[hist.lastIndex] = hist.last().first to w
        while (hist.isNotEmpty() && t - hist.first().first > 1.1) hist.removeFirst()
        hold?.let { if (abs(w - it) > .3) hold = null }
        val span = t - hist.first().first
        fun band(l: List<Double>) = l.min() to l.max()
        val (mn, mx) = band(hist.map { it.second })
        val still = hist.size >= 4 && span > .9 && mx - mn < .15
        val sv = (mn + mx) / 2 - base
        val q = hist.filter { t - it.first < .35 }.map { it.second }.ifEmpty { listOf(w) }
        val (qn, qx) = band(q)
        val qv = (qn + qx) / 2
        val fast = q.size >= 3 && span > .32 && qx - qn < .15          // 영점은 0.35초, 기록은 0.9초 멈추면
        val v = w - base
        when (phase) {
            Phase.ZERO, Phase.OFF -> {
                low = min(low, w)
                if (fast && (qv - low > 2 || (phase == Phase.ZERO && qv > 2))) { base = qv; hist.clear(); phase = Phase.FILL; buzz() }
            }
            Phase.FILL -> if (v < -2) lifted(w) else if (still && hold == null && sv >= target - .3 && sv <= target + .5) record(sv)
            Phase.DONE, Phase.END -> {
                val x = bags.lastOrNull()
                // 기록한 뒤 한두 알 더하거나 덜면 그 봉지 무게를 고침
                if (still && x != null && abs(sv - x.g) <= 1 && abs(sv - x.g) >= .1) { bags[bags.lastIndex] = x.copy(g = r1(sv)); onFix(x.no, r1(sv)) }
                if (phase == Phase.DONE) { if (v < -2) lifted(w) else if (fast && abs(qv - base) < 1) { base = qv; phase = Phase.FILL } }
            }
        }
    }

    private fun lifted(w: Double) { phase = Phase.OFF; low = w }
    fun zero() { base = raw; hist.clear(); hold = null; if (phase != Phase.END) phase = Phase.FILL; buzz() }
    fun record(g: Double = value) {
        val x = r1(g); bags += Bag(onAdd(x), x)
        phase = if (bags.size >= count) Phase.END else Phase.DONE; buzz()
    }
    /** 방금 봉지 취소. 올려 둔 채면 무게가 바뀔 때까지 다시 기록하지 않음 */
    fun undo() { val x = bags.removeLastOrNull() ?: return; onDrop(x.no); phase = Phase.FILL; hold = raw; hist.clear() }
    fun canRecord() = phase == Phase.FILL && value > 1
    val shownValue get() = max(0.0, value)
}
