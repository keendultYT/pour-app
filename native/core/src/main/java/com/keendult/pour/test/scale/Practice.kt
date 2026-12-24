package com.keendult.pour.test.scale

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Game(val key: String, val title: String, val sub: String) {
    BLIND("blind", "눈 감고 50g", "25g부터 숫자가 사라져요"), FLOW("flow", "물줄기 지키기", "15초 동안 5g/s"),
    /** 웹의 유량 연습 두 가지. 기록도 웹과 같은 자리(train)에 */
    STEP("step", "유량 연습", "단계 변속"), PULSE("pulse", "유량 연습", "펄스");
    val train get() = this == STEP || this == PULSE
}

/** 유량 연습의 목표 (웹 TR_STEP): 단계 변속은 8초마다 2→10→2g/s, 펄스는 6g/s로 5초 붓고 5초 쉬기를 여섯 번 */
object Train {
    /** (시작, 끝, 목표 g/s) */
    fun parts(g: Game): List<Triple<Double, Double, Double>> = if (g == Game.STEP) listOf(2, 4, 6, 8, 10, 8, 6, 4, 2).mapIndexed { i, v -> Triple(i * 8.0, i * 8.0 + 8, v.toDouble()) } else (0..11).map { Triple(it * 5.0, it * 5.0 + 5, if (it % 2 == 0) 6.0 else 0.0) }
    private val step = parts(Game.STEP); private val pulse = parts(Game.PULSE)
    fun of(g: Game) = if (g == Game.STEP) step else pulse
    fun long(g: Game) = of(g).last().second
    fun at(g: Game, t: Double) = of(g).firstOrNull { t >= it.first && t < it.second }?.third ?: 0.0
    fun levels(g: Game) = (listOf(0.0) + of(g).map { it.third }).distinct().sorted()
    /** 목표대로 부었을 때 그때까지의 물 */
    fun water(g: Game, t: Double) = of(g).sumOf { (a, b, v) -> (min(t, b) - a).coerceAtLeast(0.0) * v }
    const val NEAR = .8
    /** 처음 2초는 빼고, 0.8g/s 안이면 만점, 4.8g/s 벗어나면 0점 */
    fun score(g: Game, l: List<Sample>): Int { val v = l.filter { it.t >= 2 }; return if (v.isEmpty()) 0 else (v.sumOf { max(0.0, 1 - max(0.0, abs(it.w - at(g, it.t)) - NEAR) / 4) } / v.size * 100).roundToInt() }
    fun off(g: Game, l: List<Sample>) = l.filter { it.t >= 2 }.map { abs(it.w - at(g, it.t)) }.ifEmpty { listOf(0.0) }.average()
}

/**
 * 물만으로 하는 연습. 빈 컵을 올리면 0을 잡고, 붓기 시작하면 시간이 감. 시간은 초, 무게는 저울 그대로 넣어 줌.
 */
class Practice(val game: Game) {
    enum class Step { CUP, READY, RUN, END }
    var step = Step.CUP; private set
    /** 컵을 들었거나 신호가 끊겨 처음으로 돌아온 이유 */
    var why = ""; private set
    var weight = 0.0; private set
    var time = 0.0; private set
    var score = 0; private set
    val flow get() = max(0.0, rate.value); val flowShown get() = rate.shown
    /** 물줄기를 지킨 시간 */
    var kept = 0.0; private set
    val samples = ArrayList<Sample>()
    /** 유량 연습: 0.1초마다의 유량 */
    val flows = ArrayList<Sample>()
    val hidden get() = game == Game.BLIND && step == Step.RUN && peak >= HIDE
    private val rate = Flow()
    private val hist = ArrayDeque<Sample>()
    private var base = 0.0; private var low = 1e9; private var peak = 0.0
    private var start = 0.0; private var last = 0.0; private var grew = 0.0; private var lost = 0.0; private var asked = false

    private fun again(s: String) { step = Step.CUP; why = s; low = 1e9; hist.clear(); rate.clear(); samples.clear(); flows.clear(); peak = 0.0; kept = 0.0; time = 0.0; weight = 0.0 }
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
            Game.STEP, Game.PULSE -> { if (flows.isEmpty() || time - flows.last().t >= .1) flows += Sample(time, flow); if (time >= Train.long(game)) end(Train.score(game, flows)) }
        }
    }
    private fun end(s: Int) { score = s; step = Step.END }

    /** 결과 한 줄 */
    val said: String get() = when (game) {
        Game.BLIND -> { val e = Math.round((weight - GOAL) * 10) / 10.0; "${"%.1f".format(java.util.Locale.US, weight)}g에서 멈췄어요. " + if (abs(e) < .5) "거의 딱 맞았어요." else "${"%.1f".format(java.util.Locale.US, abs(e))}g ${if (e > 0) "많아요" else "적어요"}." }
        Game.FLOW -> "13초 가운데 ${"%.1f".format(java.util.Locale.US, kept)}초를 지켰어요."
        Game.STEP, Game.PULSE -> "목표와 평균 ${"%.1f".format(java.util.Locale.US, Train.off(game, flows))}g/s 차이였어요."
    }

    companion object {
        const val GOAL = 50.0; const val HIDE = 25.0; const val RATE = 5.0; const val BAND = .5; const val LONG = 15.0; const val WARM = 2.0
        /** 체험 저울: 빈 컵을 올리고 붓는 무게 */
        fun demo(g: Game, x: Double): Double {
            if (x < 1) return 0.0; val t = x - 3; if (t <= 0) return 120.0
            return 120 + when (g) { Game.BLIND -> min(51.2, t * 6); Game.FLOW -> 5 * t + .35 * kotlin.math.sin(t * 1.3); Game.STEP, Game.PULSE -> Train.water(g, max(0.0, t - .3)) + .3 * kotlin.math.sin(t * 1.3) }
        }
    }
}

/** 실력: 연습마다 최근 다섯 번의 가운데 점수를 평균. 레시피로 내린 최근 점수도 하나로 침. 횟수는 넣지 않음 */
class Skill(val games: Map<Game, List<Int>>, brews: List<Int>, top: Int = 0, /** 화면에 보일 단계. 점수가 넘었어도 레벨업을 보기 전까지는 그대로 */ at: Int? = null) {
    val score: Double? = (games.values + listOf(brews)).filter { it.isNotEmpty() }.map { l -> median(l.takeLast(5).map(Int::toDouble)) }.takeIf { it.isNotEmpty() }?.average()
    private val now = score?.let { ((it - 40) / 10).toInt().coerceIn(0, NAMES.lastIndex).takeIf { _ -> it >= 40 } } ?: 0
    /** 한번 오른 단계는 내려가지 않음 */
    val level = at ?: max(now, top); val name = NAMES[level]
    val next = if (level >= NAMES.lastIndex) null else 40 + (level + 1) * 10
    val part = if (next == null) 1f else (((score ?: 0.0) - (next - 10)) / 10).toFloat().coerceIn(0f, 1f)
    /** 다음 단계까지 남은 점수 */
    val left = if (next == null) 0 else max(0, kotlin.math.ceil(next - (score ?: 0.0) - .01).toInt())
    val word get() = if (next == null) "마지막 단계" else if (left == 0) "다음은 ${NAMES[level + 1]}" else "${NAMES[level + 1]}까지 ${left}점"
    companion object { val NAMES = listOf("씨앗", "새싹", "꽃", "체리", "생두", "원두") }
}
