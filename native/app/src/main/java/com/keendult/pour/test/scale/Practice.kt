package com.keendult.pour.test.scale

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Game(val key: String, val title: String, val sub: String) {
    BLIND("blind", "눈 감고 50g", "25g부터 숫자가 사라져요"), FLOW("flow", "물줄기 지키기", "15초 동안 5g/s"), LINE("line", "그래프 따라 그리기", "챌린지 1위나 내 기록을 골라요")
}

/**
 * 물만으로 하는 연습. 빈 컵을 올리면 0을 잡고, 붓기 시작하면 시간이 감. 시간은 초, 무게는 저울 그대로 넣어 줌.
 */
class Practice(val game: Game, ghost: Ghost? = null) {
    enum class Step { CUP, READY, RUN, END }
    var step = Step.CUP; private set
    /** 컵을 들었거나 신호가 끊겨 처음으로 돌아온 이유 */
    var why = ""; private set
    val target = ghost?.poured()
    var weight = 0.0; private set
    var time = 0.0; private set
    var score = 0; private set
    val flow get() = max(0.0, rate.value); val flowShown get() = rate.shown
    /** 물줄기를 지킨 시간 */
    var kept = 0.0; private set
    val samples = ArrayList<Sample>()
    val hidden get() = game == Game.BLIND && step == Step.RUN && peak >= HIDE
    private val rate = Flow()
    private val hist = ArrayDeque<Sample>()
    private var base = 0.0; private var low = 1e9; private var peak = 0.0
    private var start = 0.0; private var last = 0.0; private var grew = 0.0; private var lost = 0.0; private var asked = false

    private fun again(s: String) { step = Step.CUP; why = s; low = 1e9; hist.clear(); rate.clear(); samples.clear(); peak = 0.0; kept = 0.0; time = 0.0; weight = 0.0 }
    /** 컵이 이미 올라가 있을 때: 지금 무게를 0으로 */
    fun zero() { if (step == Step.CUP || step == Step.READY) asked = true }

    fun tick(t: Double, raw: Double, live: Boolean, at: Double) {
        val dt = if (last > 0) min(.2, t - last) else 0.0; last = t
        if (step == Step.END) return
        if (!live) { lost += dt; hist.clear(); if (lost > 2 && step == Step.RUN) again("저울 신호가 끊겨서 처음부터 해요"); return }
        lost = 0.0
        hist.addLast(Sample(t, raw)); while (t - hist.first().t > .7) hist.removeFirst()
        val q = hist.filter { t - it.t < .4 }.map { it.w }
        val still = q.size >= 3 && t - hist.first().t > .35 && q.max() - q.min() < .3
        rate.tick(t, dt, at, raw - base)
        when (step) {
            Step.CUP -> { weight = 0.0; low = min(low, raw); if (still && (asked || raw - low > 5 || why.isEmpty() && raw > 5)) { base = raw; asked = false; step = Step.READY; rate.clear() } }
            Step.READY -> {
                if (asked && still) { base = raw; asked = false; rate.clear() }
                weight = raw - base
                if (weight < -5) { again("컵을 다시 올려 주세요"); return }
                val jump = hist.zipWithNext().maxOfOrNull { (a, b) -> b.w - a.w } ?: 0.0
                if (jump > 15) { if (still) { base = raw; rate.clear() } }   // 붓는 게 아니라 무언가를 올림
                else if (weight >= 1) { step = Step.RUN; asked = false; start = t; grew = t; peak = weight; samples += Sample(0.0, weight) }
            }
            Step.RUN -> run(t, dt, raw - base)
            Step.END -> {}
        }
    }

    private fun run(t: Double, dt: Double, w: Double) {
        if (w < peak - 15) { again("컵을 들어서 처음부터 해요"); return }
        weight = w; time = t - start
        if (w > peak + .3) { peak = w; grew = t }
        if (samples.isEmpty() || time - samples.last().t >= .2) samples += Sample(time, w)
        when (game) {
            Game.BLIND -> if (t - grew > 1.5 && w >= 5 || w > 150) { weight = median(hist.map { it.w - base }); end(max(0, (100 - abs(weight - GOAL) * 5).roundToInt())) }
            Game.FLOW -> { if (time > WARM && abs(rate.value - RATE) <= BAND) kept += dt; if (time >= LONG) end(min(100, (kept / (LONG - WARM) * 100).roundToInt())) }
            Game.LINE -> if (asked || time >= target!!.t + 1) end(followScore(samples, time, target!!) ?: 0)
        }
    }
    /** 그래프 연습을 여기서 끝내기 */
    fun finish() { if (step == Step.RUN && game == Game.LINE) asked = true }
    private fun end(s: Int) { score = s; step = Step.END }

    /** 결과 한 줄 */
    val said: String get() = when (game) {
        Game.BLIND -> { val e = Math.round((weight - GOAL) * 10) / 10.0; "${"%.1f".format(java.util.Locale.US, weight)}g에서 멈췄어요. " + if (abs(e) < .5) "거의 딱 맞았어요." else "${"%.1f".format(java.util.Locale.US, abs(e))}g ${if (e > 0) "많아요" else "적어요"}." }
        Game.FLOW -> "13초 가운데 ${"%.1f".format(java.util.Locale.US, kept)}초를 지켰어요."
        Game.LINE -> "고른 그래프와 비슷한 정도예요."
    }

    companion object {
        const val GOAL = 50.0; const val HIDE = 25.0; const val RATE = 5.0; const val BAND = .5; const val LONG = 15.0; const val WARM = 2.0
        /** 체험 저울: 빈 컵을 올리고 붓는 무게 */
        fun demo(g: Game, x: Double, ghost: Ghost?): Double {
            if (x < 1) return 0.0; val t = x - 3; if (t <= 0) return 120.0
            return 120 + when (g) { Game.BLIND -> min(51.2, t * 6); Game.FLOW -> 5 * t + .35 * kotlin.math.sin(t * 1.3); Game.LINE -> ghost?.poured()?.at(max(0.0, t - .6)) ?: 0.0 }
        }
    }
}

/** 물이 빠지는 시간은 빼고 다 부은 때까지만 */
fun Ghost.poured(): Ghost { val top = s.maxOfOrNull { it.w } ?: 0.0; val i = s.indexOfFirst { it.w >= top - 1 }; return if (i < 2) this else copy(t = s[i].t, w = top, s = s.subList(0, i) + Sample(s[i].t, top)) }

/** 실력: 연습마다 최근 다섯 번의 가운데 점수를 평균. 레시피로 내린 최근 점수도 하나로 침. 횟수는 넣지 않음 */
class Skill(val games: Map<Game, List<Int>>, brews: List<Int>, top: Int = 0) {
    val score: Double? = (games.values + listOf(brews)).filter { it.isNotEmpty() }.map { l -> median(l.takeLast(5).map(Int::toDouble)) }.takeIf { it.isNotEmpty() }?.average()
    private val now = score?.let { ((it - 40) / 10).toInt().coerceIn(0, NAMES.lastIndex).takeIf { _ -> it >= 40 } } ?: 0
    /** 한번 오른 단계는 내려가지 않음 */
    val level = max(now, top); val name = NAMES[level]
    val next = if (level >= NAMES.lastIndex) null else 40 + (level + 1) * 10
    val part = if (next == null) 1f else (((score ?: 0.0) - (next - 10)) / 10).toFloat().coerceIn(0f, 1f)
    companion object { val NAMES = listOf("씨앗", "새싹", "꽃", "체리", "생두", "원두") }
}
