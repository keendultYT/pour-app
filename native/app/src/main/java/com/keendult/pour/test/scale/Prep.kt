package com.keendult.pour.test.scale

import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.r1
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 붓기 전 준비 (웹 '모든 기능'의 updatePrep과 같은 규칙): 원두 계량 → 서버 → 드리퍼 → 린싱 → 가루 → WDT.
 * 무게가 멈추면 스스로 다음으로 넘어감. [send] = 저울에도 영점을 보내고, 보냈으면 true.
 */
class Prep(val recipe: Recipe, rinse: Boolean, zero: Double, private val send: () -> Boolean) {
    enum class Key(val title: String, /** 단계 줄에 쓰는 이름 */ val short: String) { BEANS("원두 계량", "계량"), SERVER("서버 올리기", "서버"), DRIPPER("드리퍼 올리기", "드리퍼"), RINSE("필터 린싱", "린싱"), DOSE("가루 넣기", "가루"), WDT("WDT · 베드 정리", "WDT") }

    /** 리버스는 물을 먼저 부으니 가루를 넣는 단계가 없음 */
    val steps = Key.entries.filter { (it != Key.RINSE || rinse) && (recipe.water == null || it < Key.DOSE) }
    var step = 0; private set
    val key get() = steps.getOrNull(step)
    val done get() = step >= steps.size

    var offset = zero; private set
    /** 영점으로 지운 무게의 합. 빈 저울에서 0부터 다시 */
    var tared = 0.0; private set
    var weight = 0.0; private set
    /** 이 단계에서 더 올라간 무게 */
    val added get() = weight - stepW

    var bean: Double? = null; private set
    var grounds: Double? = null; private set
    var serverW: Double? = null; private set
    var dripperW: Double? = null; private set
    /** 이번에 내리는 원두 양. 갈면서 줄고 채프를 거르기도 하니 드리퍼에 넣은 가루가 확정 */
    val dose get() = grounds ?: bean ?: goal
    /** 계량하려는 양. 물 양과는 상관없음 */
    var goal = recipe.dose
    var buzz = 0; private set
    /** 한 번 보여 줄 말 */
    var say: String? = null

    private var raw = zero
    private var now = 0.0
    private var zeroTo = 0.0
    private var stepW = 0.0
    private var ref = 0.0
    private var since = 0.0
    private var seen = false
    private var lifted = false
    private var rig: Double? = null
    private val calm = ArrayDeque<Sample>()

    fun zero() {
        tared += weight; offset = raw; zeroTo = if (abs(raw) >= .4 && send()) now + 2.5 else 0.0   // 이미 0이면 보내지 않음
        weight = 0.0; stepW = 0.0; ref = 0.0; since = now; calm.clear(); buzz++
    }
    private fun empty() { zero(); tared = 0.0 }

    /** 앱이 꺼졌다 이어 갈 때: 준비에서 잰 것만 넣고 다 끝난 것으로 */
    fun given(bean: Double?, grounds: Double?, serverW: Double?, dripperW: Double?) { this.bean = bean; this.grounds = grounds; this.serverW = serverW; this.dripperW = dripperW; step = steps.size }
    fun next() { if (!done) enter(step + 1) }
    fun skipAll() = enter(steps.size)
    private fun enter(i: Int) { step = i; stepW = weight; ref = weight; since = now; seen = false; lifted = false; rig = null; calm.clear(); buzz++ }

    /** 이전 단계: 그 단계에서 잰 것을 지우고 다시 기다림 */
    fun back() {
        if (step <= 0) return
        enter(step - 1)
        when (key) {
            Key.BEANS -> { bean = null; seen = false }
            Key.SERVER -> serverW = null
            Key.DRIPPER -> dripperW = null
            Key.DOSE -> { stepW = weight - (grounds ?: 0.0); grounds = null }
            else -> {}
        }
    }
    /** 붓기로 넘길 영점. 저울이 0을 잡는 중이면 지금 값을 0으로 봄 */
    fun zeroFor(raw: Double) = if (zeroTo > now) raw else offset
    /** 붓기 준비에서 되돌아올 때: 그동안의 영점을 이어받음 */
    fun resume(offset: Double, tared: Double) { this.offset = offset; this.tared = tared; weight = 0.0; zeroTo = 0.0; step = steps.size; back(); if (key == Key.DOSE || key == Key.WDT) stepW = 0.0 }

    fun tick(now: Double, raw: Double, live: Boolean) {
        this.now = now
        if (!live) { since = now; calm.clear(); return }
        // 저울이 0을 늦게 잡는 사이 이미 담기 시작했으면, 저울이 같이 지운 그만큼을 되돌림
        if (zeroTo > now && abs(raw) < .4) { val more = this.raw - offset; offset = raw - if (abs(more) > .5) more else 0.0; zeroTo = 0.0 }
        this.raw = raw
        weight = if (zeroTo > now) 0.0 else raw - offset
        if (done) return
        val w = weight
        if (abs(w - ref) > .3) { ref = w; since = now }
        val still = now - since; val k = key
        // 원두 컵을 내려놓는 등 무게가 줄어 가만하면 기준도 따라 내려감
        if ((k == Key.SERVER || k == Key.DRIPPER) && still >= .8 && w < stepW - 3) { if (k == Key.SERVER) empty() else stepW = w; return }
        val d = added; val want = goal
        when (k) {
            Key.BEANS -> {
                if (!seen && still >= .8 && d > min(60.0, want * 2) + 5) { zero(); return }          // 컵 → 0
                if (still >= 1.2 && d >= max(3.0, want * .5) && d <= min(60.0, want * 2)) { seen = true; val v = r1(d); if (bean != v) { bean = v; buzz++ } }
                if (seen && still >= .8 && d < 2) { empty(); next() }                                 // 컵을 내림 = 빈 저울
            }
            Key.SERVER -> if (still >= .8 && d > 30) { serverW = r1(d); zero(); next() }
            Key.DRIPPER -> if (still >= .8 && d > 15) { dripperW = r1(d); zero(); next() }
            Key.RINSE -> {
                val on = w + tared
                if (rig == null && still >= .5) rig = on
                calm.addLast(Sample(now, w)); while (calm.size > 2 && now - calm[1].t >= 3) calm.removeFirst()
                val r = rig; val known = r != null && r >= 30
                if (if (known) on < max(10.0, r * .25) else d < -30) lifted = true
                val quiet = now - calm.first().t >= 2.9 && abs(w - calm.first().w) < .3
                if (lifted && (if (known) on > r * .75 && on < r + 40 else abs(d) < 25) && still >= 2 && quiet) { zero(); next(); say = "린싱한 필터 무게까지 0으로 맞췄어요" }
            }
            Key.DOSE -> {
                val near = bean ?: want
                if (still >= 1.5 && d > max(60.0, near * 2.5)) { zero(); say = "드리퍼 무게를 0으로 맞췄어요 · 이제 가루를 넣어요" }
                else if (still >= 1.5 && d >= max(3.0, near * .5) && d <= 60) { grounds = r1(d); next() }
            }
            Key.WDT -> { if (d < -10) lifted = true; if (lifted && abs(d) < 2 && still >= .8) next() }
            null -> {}
        }
    }

    companion object {
        const val SERVER = 160.0
        const val DRIPPER = 120.0
        /** 체험 저울: 단계마다 저울 위 전체 무게. [x] = 이 단계에 들어온 뒤 초 */
        fun demo(k: Key, dose: Double, rinsed: Boolean, x: Double): Double {
            val rig = SERVER + DRIPPER; val wet = rig + if (rinsed) 4 else 0
            fun up(a: Double, b: Double) = ((x - a) / (b - a)).coerceIn(0.0, 1.0)
            return when (k) {
                Key.BEANS -> if (x < 2 || x > 11) 0.0 else 80 + dose * up(4.0, 7.0)
                Key.SERVER -> if (x < 2) 0.0 else SERVER
                Key.DRIPPER -> if (x < 2) SERVER else rig
                Key.RINSE -> if (x < 7) rig + 60 * up(2.0, 5.0) else if (x < 11) 0.0 else wet
                Key.DOSE -> wet + dose * up(2.0, 4.0)
                Key.WDT -> if (x < 2 || x > 5) wet + dose else SERVER
            }
        }
        /** 체험 저울: 붓는 동안. 드리퍼를 들면 가루와 머금은 물까지 빠짐 */
        fun demoBrew(r: Recipe, rinsed: Boolean, x: Double): Double {
            val g = if (r.water == null) r.dose else 0.0
            return SERVER + DRIPPER + (if (rinsed) 4 else 0) + g + Brew.demo(r, x, DRIPPER + (if (rinsed) 4 else 0) + g + r.beansIn + r.dose * 2.1)
        }
    }
}
