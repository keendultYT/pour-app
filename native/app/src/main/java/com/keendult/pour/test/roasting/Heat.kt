package com.keendult.pour.test.roasting

import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.pow

/** 열풍 로스터 한 대의 열 특성. 숫자는 볶기를 시작할 때 계획과 함께 받음 */
data class HeatSpec(
    val cA: Double, val hA: Double, val g: Double, val loss: Double, val tau: Double, val kE: Double, val a: Double, val fr: Double,
    val wpp: Double, val off: Double = 0.0, val mix: Double = 0.0,
) {
    companion object {
        fun from(o: JSONObject) = HeatSpec(o.getDouble("cA"), o.getDouble("hA"), o.getDouble("G"), o.getDouble("loss"), o.getDouble("tau"), o.getDouble("kE"), o.getDouble("a"), o.getDouble("fr"),
            o.getDouble("wpp"), o.optDouble("off", 0.0), o.optDouble("mix", 0.0)).also { require(it.cA > 0 && it.hA > 0 && it.tau > 0 && it.fr > 0 && it.wpp > 0) }
    }
}

/** 히터 → 공기 → 원두로 가는 열. 물이 마르며 빼앗는 열(Schwartzberg)과 온도계가 늦는 것까지. [m] 원두 g */
class HeatState(val s: HeatSpec, val room: Double, val m: Double, var air: Double, var bean: Double, var probe: Double, var x: Double = .11) {
    fun copy() = HeatState(s, room, m, air, bean, probe, x)
    /** [extra] = 계산과 실제의 차이로 배운 열(W) */
    fun step(heat: Double, fan: Double, extra: Double = 0.0, dt: Double = .25) {
        val f = (fan.coerceAtLeast(0.0) / s.fr).pow(s.a); val q = s.hA * (m / 100) * f * (air - bean)
        val dry = -1.2e8 * s.kE * x * x * exp(-9889 / (bean + 273.15))
        air += dt * ((if (heat > 0) heat + s.off else 0.0) * s.wpp - s.g * f * (air - room) - q) / s.cA
        bean += dt * (q - s.loss * (m / 100) * (bean - room) + dry * m * 2790 + extra) / (1.7 * m)
        x = (x + dt * dry).coerceAtLeast(0.0); probe += dt * (bean + s.mix * (air - bean) - probe) / s.tau
    }
    /** [ahead]초 뒤 온도가 [want]가 되게 하는 화력 */
    fun solve(fan: Double, want: Double, ahead: Int, extra: Double, lo: Double, hi: Double): Int {
        var a = lo; var b = hi
        repeat(7) { val p = (a + b) / 2; val c = copy(); repeat(ahead * 4) { c.step(p, fan, extra) }; if (c.probe > want) b = p else a = p }
        return Math.round((a + b) / 2).toInt()
    }
}
