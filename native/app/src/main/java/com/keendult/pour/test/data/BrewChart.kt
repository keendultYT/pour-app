package com.keendult.pour.test.data

import com.keendult.pour.test.ui.f2
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow

/** 추출 차트의 한 자리: 수율 %, TDS % */
data class Spot(val ey: Double, val tds: Double)
/** 다음 잔에 바꿔 볼 것과 그때의 자리 */
data class Move(val name: String, val to: Spot)

/** SCA 문서의 두 기준. 수율은 둘 다 18~22% */
val GOOD_EY = 18.0..22.0
val GOOD_US = 1.15..1.35
val GOOD_EU = 1.30..1.55

/** 측정했으면 그 자리, 아니면 예상 */
fun Record.spot(e: Tds) = tds?.let { t -> e.measured?.let { Spot(it, t) } } ?: Spot(e.ey, e.tds)

/** 예상 농도와 같은 식으로, 지금 자리에서 하나만 바꿨을 때 */
fun Record.moves(at: Spot): List<Move> {
    val d = realDose; val w = poured; if (d <= 0 || w <= 0) return emptyList()
    val b0 = bev ?: max(1.0, w - d * 2)
    fun ey(b: Double, d: Double) = 23 * (1 - exp(-.10 * b / d))
    fun to(dd: Double, dw: Double): Spot { val b = max(1.0, b0 + dw - 2 * dd); val k = ey(b, d + dd) / ey(b0, d); val e = at.ey * k; return Spot(e, at.tds * k * ((d + dd) / (b + bypass)) / (d / (b0 + bypass))) }
    fun by(k: Double) = Spot(at.ey * k, at.tds * k)
    val over = tds != null && at.ey > GOOD_EY.endInclusive   // 많이 우러났으면 반대로
    val g = (1150.0 / 1050).pow(.3); val more = max(10.0, Math.round(w / 100) * 10.0)
    return listOf(
        Move(if (over) "한두 단계 굵게" else "한두 단계 곱게", by(if (over) 1 / g else g)), Move("물 온도 2℃ ${if (over) "내리기" else "올리기"}", by(if (over) .99 else 1.01)),
        Move("원두 1g 늘리기", to(1.0, 0.0)), Move("물 ${more.n()}g 늘리기", to(0.0, more)),
    )
}

/** 측정한 잔에만: 진하기 한 줄, 우러난 정도 한 줄 */
fun Spot.words(past: List<Spot>): Pair<String, String> {
    val t = Math.round(tds * 100) / 100.0
    val a = when { t < GOOD_US.start -> "두 기준보다 연해요"; t < GOOD_EU.start -> "북미 기준엔 알맞고 유럽 기준엔 연해요"; t <= GOOD_US.endInclusive -> "두 기준에 모두 알맞아요"; t <= GOOD_EU.endInclusive -> "북미 기준엔 진하고 유럽 기준엔 알맞아요"; else -> "두 기준보다 진해요" }
    val b = if (ey < GOOD_EY.start) "커피가 덜 우러난 편이에요." else if (ey > GOOD_EY.endInclusive) "커피가 많이 우러난 편이에요." else "커피는 알맞게 우러났어요."
    if (past.isEmpty()) return a to b
    val v = tds - past.map { it.tds }.average(); val who = if (past.size == 1) "지난 잔" else "지난 ${past.size}잔 평균"
    return a to "$b $who${if (abs(v) < .03) "과 진하기가 비슷해요." else "보다 ${abs(v).f2()} ${if (v > 0) "진해요" else "연해요"}."}"
}
