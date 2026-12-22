package com.keendult.pour.test.scale

import kotlin.math.abs
import kotlin.math.max

/** 따라 내릴 기록의 곡선 (웹 scFollow) */
data class Ghost(val id: String, val name: String, val rid: String?, val t: Double, val w: Double, val s: List<Sample>) {
    fun at(x: Double) = weightAt(s, x)
}

internal fun weightAt(a: List<Sample>, x: Double): Double {
    if (a.isEmpty()) return 0.0
    if (x <= a[0].t) return if (a[0].t > 0) a[0].w * max(0.0, x) / a[0].t else a[0].w
    for (i in 1..a.lastIndex) if (a[i].t >= x) { val p = a[i - 1]; val q = a[i]; return p.w + (q.w - p.w) * (if (q.t > p.t) (x - p.t) / (q.t - p.t) else 0.0) }
    return a.last().w
}

/** 비슷한 정도 0~100: 무게 차이 80% + 끝난 시간 20% (웹 followScore) */
fun followScore(mine: List<Sample>, time: Double, g: Ghost): Int? {
    val s = monotone(smooth(mine)); if (s.size < 3) return null
    var e = 0.0; var n = 0; var t = 0.0
    while (t <= max(time, g.t)) { e += abs(weightAt(s, t) - g.at(t)); n++; t += 1 }
    val shape = max(0.0, 1 - 2 * (e / n) / max(20.0, g.w)); val tm = max(0.0, 1 - abs(time - g.t) / max(10.0, g.t * .3))
    return Math.round(100 * (.8 * shape + .2 * tm)).toInt()
}
