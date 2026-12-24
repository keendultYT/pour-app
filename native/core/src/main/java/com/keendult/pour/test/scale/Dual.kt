package com.keendult.pour.test.scale

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 듀얼 저울 (웹 3.38~3.72와 같은 규칙). 겹쳐 놓기: 아래 저울이 스탠드·컵 저울·서버·드리퍼를 모두 받침 = 부은 물,
 * 컵 저울은 서버 밑 = 커피액.
 */
class CupNow(val w: Double, val flow: Double)

/** 듀얼로 내린 결과. [ret] = 가루 1g이 머금은 물 */
data class Dual(
    val cs: List<Sample>, val ret: Double? = null, val target: Double? = null, val hitT: Double? = null, val openT: Double? = null, val immersed: Boolean = false,
)

class CupEnd(val kind: String, val g: Double, val t: Double?)

/**
 * 컵을 들기 직전 커피액: 든 순간부터 거꾸로 걸어가며 잡느라 누른 튐·흔들림을 지움.
 * 0.6초 동안 깨끗하면 멈추고, 최대 2초 앞까지 (웹 cleanCup)
 */
fun cleanCup(h: List<Sample>, pt: Double): Sample? {
    val p = ArrayList<Sample>()
    for (q in h) { if (q.t >= pt) break; if (p.isEmpty() || abs(q.w - p.last().w) >= .05) p.add(q) }
    if (p.isEmpty()) return null
    var clean = p.lastIndex; var end = p[clean].t
    for (k in p.lastIndex downTo 1) {
        val cur = p[k]; val prev = p[k - 1]
        if (pt - cur.t > 2) break
        val dt = cur.t - prev.t; val dg = cur.w - prev.w; var bad = false
        if (dt > 0) {
            val rate = dg / dt; var j = k - 1
            while (j > 0 && prev.t - p[j - 1].t <= 1.5) j--
            val span = prev.t - p[j].t; val base = if (span >= .4) max(0.0, (prev.w - p[j].w) / span) else 0.0
            bad = rate > 25 || rate < -2 || dg < -.2 || dg > .2 && rate > max(3.0, base * 3)
        }
        if (bad) { clean = k - 1; end = prev.t } else if (end - prev.t >= .6) break
    }
    return Sample(if (clean + 1 < p.size) p[clean + 1].t else pt, p[clean].w)
}

/** 끝낼 때 컵을 뺐는지 드리퍼를 뺐는지. [h] = 최근 6초의 컵 무게 (웹 dualEnd) */
fun cupEnd(h: List<Sample>, now: Double): CupEnd? {
    if (h.isEmpty()) return null
    val mi = h.indices.maxBy { h[it].w }; val mx = h[mi].w
    if (mx > 5 && mx - now > max(10.0, mx * .3)) {
        val pt = h.drop(mi).firstOrNull { it.w < mx - max(5.0, mx * .15) }?.t ?: h.last().t
        cleanCup(h, pt)?.let { return CupEnd("cup", it.w, min(pt, it.t)) }
        return CupEnd("cup", h.filter { it.t < pt && it.t >= pt - .6 }.map { it.w }.sorted().let { if (it.isEmpty()) mx else it[it.size / 2] }, pt)
    }
    return CupEnd("dripper", max(0.0, now), null)
}

/** 컵 저울 무게와 유량. 영점은 저울이 0이 될 때까지 앱에서 빼 줌 */
class CupReader(private val link: ScaleLink) {
    private var off = 0.0
    private var zeroAt = -9.0
    private var last = 0.0
    private var of = ""
    private val rate = Flow()

    /** 연결이 없거나 신호가 끊겼으면 null */
    fun tick(now: Double): CupNow? {
        val dt = (now - last).coerceIn(0.0, .5); last = now
        if (link.address != of) { of = link.address; off = 0.0; rate.clear() }
        if (!link.live) { rate.clear(); return null }
        if (now - zeroAt < 2.5 && abs(link.raw) < .3 && abs(off) > .3) off = 0.0
        val w = link.raw - off
        rate.tick(now, dt, link.rawAt, w)
        return CupNow(w, rate.value)
    }

    fun zero(now: Double) {
        if (!link.isConnected) return
        off = link.raw; rate.clear(); zeroAt = if (link.tare()) now else -9.0
    }
}

/**
 * 반대로 연결했는지. 겹쳐 놓으면 컵 저울에 올린 것은 아래 저울에도 늘 같이 늘어남
 * → 컵 저울만 5g 넘게 늘고 아래는 그대로인 채 2초면 반대 (웹 cupRoleTick)
 */
class RoleWatch {
    private var base: Pair<Double, Double>? = null
    private var since: Double? = null
    fun clear() { base = null; since = null }
    fun tick(now: Double, low: Double, cup: Double, busy: Boolean): Boolean {
        if (busy) { clear(); return false }
        val b = base ?: run { base = low to cup; return false }
        val dl = low - b.first; val dc = cup - b.second
        if (dc > 5 && abs(dl) < 1) { val s = since ?: now.also { since = it }; if (now - s >= 2) { clear(); return true } }
        else { since = null; if (dc - dl <= 1 || dl < -3) base = low to cup }
        return false
    }
}

/** 어느 저울이 컵 밑인지 손으로 눌러 확인: 스탠드나 아래 저울 판을 누르면 아래만 움직여야 맞음 */
enum class Touch { NONE, RIGHT, SWAPPED, BOTH }
fun touchOf(low: Double, cup: Double) = when {
    low > 3 && abs(cup) < 1.5 -> Touch.RIGHT
    cup > 3 && abs(low) < 1.5 -> Touch.SWAPPED
    low > 3 && cup > 3 -> Touch.BOTH
    else -> Touch.NONE
}
