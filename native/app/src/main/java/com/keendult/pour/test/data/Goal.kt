package com.keendult.pour.test.data

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** 오늘의 목표 (시안: pour-guide mock/daily-goal). 내리기 전에 하나만 정하고, 이루면 콩이 한 알 모임. 실력 단계와는 따로 셈 */
enum class Aim { HITS, TIME, EVEN, BEST, FIRST }

/** [n] = 붓는 동안 채울 콩 수 · [need] = 넘을 점수 · [why] = 권하는 까닭 */
data class Goal(val aim: Aim, val n: Int, val need: Int = 0, val why: String = "") {
    val title get() = when (aim) {
        Aim.HITS -> if (n == 1) "5g 안으로 붓기" else "${times(n)} 모두 5g 안으로 붓기"
        Aim.TIME -> "제때 붓기 시작하기"; Aim.EVEN -> "물줄기 고르게 붓기"; Aim.BEST -> "내 최고 점수 넘기기"; Aim.FIRST -> "한 번이라도 딱 맞혀 보기"
    }
    /** 붓는 화면에 */
    val short get() = when (aim) { Aim.HITS -> "5g 안으로"; Aim.TIME -> "3초 안에"; Aim.EVEN -> "고르게"; Aim.BEST -> "${need}점 넘기"; Aim.FIRST -> "한 번 맞히기" }
    fun json(ok: Boolean? = null): JSONObject = JSONObject().put("aim", aim.name).put("n", n).put("need", need).put("why", why).also { if (ok != null) it.put("ok", ok) }

    companion object {
        /** 열 알이면 한 잔 */
        const val CUP = 10
        fun from(o: JSONObject?): Goal? = o?.let { x -> Aim.entries.find { it.name == x.optString("aim") }?.let { Goal(it, x.optInt("n", 1), x.optInt("need"), x.optString("why")) } }

        /** 이 레시피에 권할 목표 셋까지. 맨 앞이 오늘 권하는 것: 지난번에 못 이룬 목표, 없으면 지난번에 가장 아쉬웠던 것 */
        fun offers(r: Recipe, records: List<Record>): List<Goal> {
            val n = r.pours.size; if (n == 0) return emptyList()
            val old = records.filter { it.name == r.name && !it.demo && it.steps.isNotEmpty() }.sortedByDescending { it.date }; val last = old.firstOrNull()
            val timed = r.pours.drop(1).count { it.at != null }
            if (last == null) return listOfNotNull(
                Goal(Aim.FIRST, n, why = "첫 레시피라 가볍게 시작해요"), Goal(Aim.HITS, n, why = "푸어마다 정한 무게에 맞춰요").takeIf { n > 1 }, Goal(Aim.TIME, timed, why = "정한 시각의 3초 안에 부어요").takeIf { timed > 0 },
            )
            val hits = last.steps.count { it.hit == true }; val late = last.steps.drop(1).filter { it.at != null }; val even = last.even
            val best = old.mapNotNull { it.score }.maxOrNull()
            // 목표와 지난번에 얼마나 됐는지 (1 = 다 됨)
            val list = listOfNotNull(
                Goal(Aim.HITS, n, why = if (hits == last.steps.size) "지난번처럼 다 맞혀 봐요" else if (hits == 0) "지난번에는 아쉽게 못 맞혔어요" else "지난번에는 ${times(last.steps.size)} 중 ${times(hits)} 맞혔어요") to hits / last.steps.size.toDouble(),
                if (timed == 0) null else Goal(Aim.TIME, timed, why = late.filter { !it.inTime }.let { l -> val w = l.filter { it.late != null }.maxByOrNull { abs(it.late!!) }
                    if (late.isEmpty()) "정한 시각의 3초 안에 부어요" else if (l.isEmpty()) "지난번처럼 제때 부어 봐요" else if (w == null) "지난번에는 다 붓지 못했어요" else "지난번에는 ${last.nth(w)}가 ${off(w.late!!)}" }) to if (late.isEmpty()) .9 else late.count { it.inTime } / late.size.toDouble(),
                even?.let { (v, max) -> Goal(Aim.EVEN, n, why = "지난번 고른 유량은 ${max}점 중 ${v}점이었어요") to if (v >= floor(max)) 1.0 else v / max.toDouble() },
            )
            val missed = last.goal?.takeIf { (_, ok) -> !ok }?.first?.aim
            val top = best?.takeIf { it < 100 }?.let { Goal(Aim.BEST, n, it, "지금 최고는 ${it}점이에요") }
            val (done, left) = list.partition { it.second >= 1 }
            val l = left.sortedBy { it.second }.map { it.first } + listOfNotNull(top) + done.map { it.first }
            return l.sortedBy { if (it.aim == missed) 0 else 1 }.take(3)
        }

        /** 고른 유량은 넷 중 셋을 받으면 이룸 (20점이면 15점) */
        fun floor(max: Int) = ceil(max * .75).toInt()

        fun judge(g: Goal, r: Record): Judged {
            val s = r.steps; val hits = s.count { it.hit == true }; val n = s.size
            if (n == 0) return Judged(false, "푸어를 재지 못했어요")
            return when (g.aim) {
                Aim.HITS -> if (hits == n) Judged(true, if (n == 1) "5g 안으로 부었어요" else "${times(n)} 모두 5g 안으로 부었어요")
                    else if (hits > 0) Judged(false, "${times(n)} 중 ${times(hits)} 맞혔어요") else Judged(false, near(s))
                Aim.FIRST -> if (hits > 0) Judged(true, "첫 레시피에서 ${times(hits)} 맞혔어요") else Judged(false, near(s))
                Aim.TIME -> {
                    val l = s.drop(1).filter { it.at != null }; val good = l.count { it.inTime }; val w = l.filter { !it.inTime && it.late != null }.maxByOrNull { abs(it.late!!) }
                    if (l.isNotEmpty() && good == l.size) Judged(true, if (good == 1) "3초 안에 시작했어요" else "${times(good)} 모두 3초 안에 시작했어요")
                    else Judged(false, if (w != null) "${r.nth(w)}가 ${off(w.late!!)}" + if (good > 0) ". 나머지는 잘했어요".takeIf { good == l.size - 1 }.orEmpty() else "" else "끝까지 붓지 않아 재지 못했어요")
                }
                Aim.EVEN -> r.even?.let { (v, max) -> if (v >= floor(max)) Judged(true, "고른 유량이 ${v}점이에요") else Judged(false, "고른 유량이 ${v}점이에요. ${floor(max)}점부터 이뤄요") } ?: Judged(false, "붓는 시간이 짧아 재지 못했어요")
                Aim.BEST -> r.score.let { v -> if (v == null) Judged(false, "이번에는 점수를 재지 못했어요") else if (v > g.need) Judged(true, "${v}점, 새 최고 점수예요") else Judged(false, "${v}점이에요. 최고는 ${g.need}점이에요") }
            }
        }
        private fun near(s: List<Step>): String { val v = s.mapNotNull { it.off }.minByOrNull { abs(it) } ?: return "끝까지 붓지 않아 재지 못했어요"; return "가장 가까운 푸어가 ${abs(v).roundToInt()}g ${if (v > 0) "넘었어요" else "모자랐어요"}" }
        private fun off(v: Double) = "${abs(v).roundToInt()}초 ${if (v > 0) "늦었어요" else "빨랐어요"}"

        /** 붓는 동안 채운 콩. [s] = 끝났거나 붓고 있는 푸어 */
        fun filled(g: Goal, s: List<Step>, samples: List<com.keendult.pour.test.scale.Sample>): Int = when (g.aim) {
            Aim.TIME -> s.drop(1).count { it.inTime }
            Aim.EVEN -> s.count { p -> evenOf(p, samples)?.let { it >= .75 } == true }
            else -> s.count { it.hit == true }
        }.coerceAtMost(g.n)
    }
}

/** 목표를 이뤘는지와 그 까닭 한 줄 */
data class Judged(val ok: Boolean, val text: String)

private val COUNT = listOf("", "한", "두", "세", "네", "다섯", "여섯", "일곱", "여덟", "아홉", "열")
internal fun times(n: Int) = if (n in 1..COUNT.lastIndex) "${COUNT[n]} 번" else "${n}번"
/** 몇 번째 한 잔인지 */
fun cupName(n: Int) = if (n == 1) "첫 번째 한 잔" else "${times(n)}째 한 잔"

/** 정한 시각의 3초 안에 붓기 시작했는지 */
val Step.inTime get() = late?.let { abs(it) <= 3 } == true
private fun Record.nth(s: Step): String { val i = steps.indexOf(s); return if (i == steps.lastIndex && i > 1) "마지막 푸어" else "${i + 1}차 푸어" }
/** 고른 유량 점수와 그 만점 (결과 화면에 보이는 수와 같음) */
val Record.even: Pair<Int, Int>? get() {
    val v = points()?.find { it.first == "고른 유량" }?.second ?: return null; val l = partsOf(steps, samples, seconds, span?.first, span?.second) ?: return null
    return v to (l.first { it.name == "고른 유량" }.max / l.sumOf { it.max } * 100).roundToInt()
}
/** 이 추출에 정했던 목표와 이뤘는지 */
val Record.goal: Pair<Goal, Boolean>? get() = extra("goal")?.let { o -> Goal.from(o)?.let { it to o.optBoolean("ok") } }

/** 열 알을 모으는 동안 얼마나 늘었는지. [part] = 가장 좋아진 항목 · 점수가 모자라거나 늘지 않았으면 없음 */
data class CupStory(val no: Int, val half: Int = 0, val first: Int = 0, val now: Int = 0, val part: String? = null) {
    companion object {
        fun of(no: Int, ids: Set<String>, records: List<Record>): CupStory {
            val l = records.filter { it.id in ids && it.score != null }.sortedBy { it.date }.takeLast(Goal.CUP); val h = l.size / 2; if (h < 2) return CupStory(no)
            fun mean(x: List<Record>) = x.map { it.score!! }.average().roundToInt()
            val a = l.take(h); val b = l.takeLast(h); val m = mean(a); val n = mean(b); if (n <= m) return CupStory(no)
            fun parts(x: List<Record>) = x.mapNotNull { r -> partsOf(r.steps, r.samples, r.seconds, r.span?.first, r.span?.second) }.flatten().groupBy { it.name }.mapValues { (_, v) -> v.map { it.got }.average() }
            val p = parts(a); val best = parts(b).mapNotNull { (k, v) -> p[k]?.let { k to v - it } }.maxByOrNull { it.second }?.takeIf { it.second > .02 }?.first
            return CupStory(no, h, m, n, when (best) { "목표 g" -> "목표 무게 맞추기가"; "타이밍" -> "제때 붓기가"; "고른 유량" -> "고르게 붓기가"; "끝난 시간" -> "끝난 시간 맞추기가"; else -> null })
        }
    }
}
