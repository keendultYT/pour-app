package com.keendult.pour.test.scale

import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Step
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.n
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class Phase { PREP, READY, POUR, WAIT, DRAW, BYPASS, DONE }
enum class Tone { PLAIN, GO, GOOD, WARN, AMBER }

/** 원 안팎의 글과 점 링. [lab] 단계 · [sub] 주황 한 줄(남은 것) · [hint] 원 아래 할 일 · [next] 그다음 */
data class Guide(
    val phase: Phase = Phase.PREP, val lab: String = "", val unit: String = "무게(g)", val sub: String = "",
    val hint: String = "", val tone: Tone = Tone.PLAIN, val next: String = "", val ring: Double = 0.0, val over: Boolean = false,
    /** 저울이 둘이면 원 안에 글자가 없어 원 아래 둘째 줄에 */ val duo: String = "",
)

/** 푸어 하나가 끝남. [id]가 바뀌면 새것 · [streak] = 이어서 딱 맞힌 수 (0이면 못 맞힘) */
data class Hit(val id: Int, val streak: Int, val over: Boolean)

/**
 * 레시피 따라 내리기 (웹 저울 화면의 레시피 모드와 같은 규칙). 시간은 밖에서 초로 넣어 줌 → 기기 없이 시험할 수 있음.
 * 준비(가루) → 붓기 준비 → 푸어 ↔ 대기 → 드로다운 → (가수) → 끝
 */
class Brew(first: Recipe, zero: Double = 0.0, /** 준비에서 잰 것 */ grounds: Double? = null, private val serverW: Double? = null, tared: Double = 0.0,
    /** 듀얼: 가루 1g이 머금는 물 · 목표 커피액(부터, 까지) */ val absorb: Double = 2.0, val coffee: Pair<Double, Double>? = null) {
    var recipe = first; private set
    private val p get() = recipe.pours
    var phase = Phase.PREP; private set
    var weight = 0.0; private set
    private val rate = Flow()
    val flow get() = if (active) rate.value else 0.0
    val flowShown get() = if (active) rate.shown else 0.0
    val samples = ArrayList<Sample>()
    var finished: Finished? = null; private set
    /** 앱이 멈춰 재지 못한 구간 */
    val gaps = ArrayList<Gap>()
    private var gapFrom: Double? = null
    /** 앱이 꺼진 데까지만 저장하는 것 */
    private var halted = false
    var grounds: Double? = grounds; private set
    /** 진동으로 알릴 때마다 하나씩 늘어남 */
    var buzz = 0; private set

    val active get() = phase == Phase.POUR || phase == Phase.WAIT || phase == Phase.DRAW || phase == Phase.BYPASS

    // ---------- 컵 저울 ----------
    private var mug: CupNow? = null
    /** 커피액 곡선 */
    val cs = ArrayList<Sample>()
    private val mugs = ArrayDeque<Sample>()
    private val stood = HashMap<Int, Double>()
    private val drained = HashSet<String>()
    /** 목표 커피액에 닿은 시각 */
    var hitT: Double? = null; private set
    /** 목표 커피액에 닿으면 하나 늘어남 (길게 진동) */
    var alarm = 0; private set
    private var byCup = false
    private var ret: Double? = null
    private var openT: Double? = null
    private var openCup = 0.0
    private var openW = 0.0
    private val steeps = Regex("스위치|switch|클레버|clever|에어로|aeropress", RegexOption.IGNORE_CASE).containsMatchIn(first.dripper + " " + first.name)
    /** 드리퍼 안에 있는 물 */
    val inside get() = max(0.0, weight - recipe.beansIn - (mug?.w ?: 0.0))
    /** 지금(가수 중이면 끝낼 때) 커피액 */
    val coffeeNow get() = if (byCup && (phase == Phase.BYPASS || phase == Phase.DONE)) cup ?: 0.0 else mug?.w ?: 0.0
    private fun clearCup() { cs.clear(); mugs.clear(); stood.clear(); drained.clear(); hitT = null; byCup = false; ret = null; openT = null }

    /** 고인 물이 거의 빠졌는지 · 목표 커피액 · 침출식 밸브를 연 때 */
    private fun watchCup(m: CupNow) {
        mugs.addLast(Sample(t, m.w)); while (t - mugs.first().t > 6) mugs.removeFirst()
        if (steeps && openT == null && mugs.size > 2 && t - mugs.first().t >= 2) {
            val from = mugs.last { it.t <= t - 2 }
            if ((m.w - from.w) / 2 >= 1) { openT = (mugs.firstOrNull { it.t > from.t && it.w >= from.w + .3 } ?: mugs.last()).t; openCup = from.w; openW = peak - recipe.beansIn }
        }
        val goal = coffee?.first
        if (goal != null && hitT == null && m.w >= goal) { hitT = t; alarm++; flash = Triple("목표 커피액 ${goal.n()}g · 드리퍼를 들어도 돼요", Tone.GOOD, now + 5) }
        val dose = recipe.dose; val stand = inside - dose * absorb; val lim = max(2.5, dose * .15)
        val top = max(stood[pi] ?: 0.0, stand); stood[pi] = top
        if (phase == Phase.POUR) return
        val key = "$phase$pi"
        if (key !in drained && t - (if (phase == Phase.WAIT) waitFrom else drawFrom) > 3 && top > lim + 6 && stand <= lim && m.flow < 1.5) { drained.add(key); buzz++ }
    }

    // 가수: 컵 저울이 멈춘 값만 씀 (옮기며 오르내리는 동안은 안 셈)
    private val bypCup = ArrayDeque<Sample>()
    private var bypLast = 0.0
    private var bypMoving = false
    private val bypAdd get() = if (byCup) (if (bypLast >= bypBase - 5) max(0.0, bypLast - bypBase) else 0.0) else weight - bypBase

    /** 방금 끝낸 푸어 */
    var hit: Hit? = null; private set
    private val rung = HashSet<Int>()

    private class Log(var startT: Double? = null, var endT: Double? = null, var endW: Double? = null, var crossT: Double? = null, var crossW: Double = 0.0)
    private val log = ArrayList<Log>()
    private var pi = 0
    /** 이어받은 영점 (레시피를 골라도 저울을 건드리지 않음) */
    var offset = zero; private set
    private var zeroTo = 0.0
    /** 영점으로 지운 무게의 합 = 저울 위 도구들 */
    var tared = tared; private set
    var paused = false; private set
    /** 지금 푸어 번호(0부터) */
    val index get() = pi
    /** 다음 푸어까지 남은 초 (정한 시각이 있을 때만) */
    val left get() = if (phase == Phase.WAIT) p.getOrNull(pi + 1)?.at?.let { max(0.0, it - t) } else null
    private var t = 0.0
    private var lastTick = Double.NaN   // 폰을 다시 켠 뒤 이어 가면 0보다 작을 수 있음
    private var lastSample = -1.0
    private var graceTo = 0.0
    private val recent = ArrayDeque<Sample>()
    private val fast = ArrayDeque<Sample>()
    private var stable = 0.0
    private var startW = 0.0
    private var waitFrom = 0.0
    private var drawFrom = 0.0
    private var peak = 0.0
    private var armAt: Double? = null
    private var dropT: Double? = null
    private var dropHold = 0.0
    private var flash: Triple<String, Tone, Double>? = null
    private var now = 0.0

    private class Jump(val base: Double, var ref: Double, var since: Double)
    private var jump: Jump? = null

    private class Drop(val at: Double, val realT: Double)
    private var undo: Drop? = null
    private var endT = 0.0
    private var bypBase = 0.0
    private var bypStable = 0.0

    fun time() = if (phase == Phase.BYPASS || phase == Phase.DONE) endT else t

    /** 방금 끝낸 것을 이어 가게 되면 true */
    fun tick(now: Double, raw: Double, live: Boolean, at: Double = now, cup: CupNow? = null): Boolean {
        mug = cup.takeIf { phase != Phase.PREP }
        val away = if (lastTick.isNaN()) 0.0 else max(0.0, now - lastTick); lastTick = now; this.now = now
        val clockOn = phase == Phase.POUR || phase == Phase.WAIT || phase == Phase.DRAW
        // 앱이 멈췄거나 꺼졌다 돌아옴: 시계는 그만큼 가고, 그동안은 재지 못한 구간으로 남김
        val lost = clockOn && !paused && away > LOST
        val dt = if (lost) away else min(away, LOST)
        if (lost) { if (gapFrom == null) gapFrom = t; recent.clear(); fast.clear(); rate.clear(); stable = 0.0; jump = null; dropT = null; dropHold = 0.0 }
        // 신호가 없는 동안은 무게로 하는 판단을 멈추고 타이머만. 돌아오면 1초 쉬었다가
        if (!live) graceTo = now + 1
        if (live) {
            // 저울이 정말 0이 될 때까지(최대 2.5초) 0으로 둠. 끝내 안 되면 앱 안에서만 뺀 영점을 그대로 씀
            if (zeroTo > now) { if (abs(raw) < .4) { offset = raw; zeroTo = 0.0 } }
            weight = if (zeroTo > now) 0.0 else raw - offset
        }
        if (paused) { graceTo = now + .5; recent.clear(); fast.clear(); rate.clear(); stable = 0.0; return false }
        if (!live || now < graceTo) { recent.clear(); fast.clear(); rate.clear(); stable = 0.0; armAt = null; if (clockOn) t += dt; return false }
        val w = weight
        rate.tick(now, min(dt, .5), at, w)
        val f = rate.value
        recent.addLast(Sample(now, w)); while (recent.size > 2 && now - recent[1].t >= .8) recent.removeFirst()
        val sus = recent.minOf { it.w }
        if (clockOn) {
            t += dt
            gapFrom?.let { gaps.add(Gap(it, t)); gapFrom = null }
            if (t - lastSample >= .2) { samples.add(Sample(t, max(0.0, w))); mug?.let { cs.add(Sample(t, max(0.0, it.w))) }; lastSample = t }
            mug?.let(::watchCup)
        }
        trackJump(now, w)
        if (clockOn && jump == null) peak = max(peak, sus)
        when (phase) {
            Phase.PREP -> prep(now, w)
            Phase.READY -> ready(now, w)
            Phase.POUR -> pour(if (lost) 0.0 else dt, w, f)
            Phase.WAIT -> wait(sus)
            Phase.DRAW -> draw(if (lost) 0.0 else dt, w, f, sus)
            Phase.BYPASS -> return bypass(now, dt, w, f, sus)
            Phase.DONE -> undo?.let { u ->
                if (now - u.at > 6) undo = null
                else if (sus >= peak - 12) { resume(u, now); return true }
            }
        }
        return false
    }

    /** 스위치 레버를 누르거나 손으로 누른 것: 확 뛴 무게는 3초 그대로일 때만 물로 봄 */
    private fun trackJump(now: Double, w: Double) {
        fast.addLast(Sample(now, w)); while (fast.size > 2 && now - fast[1].t >= .25) fast.removeFirst()
        if ((phase == Phase.WAIT || phase == Phase.DRAW) && jump == null) {
            val a = fast.first(); val sp = now - a.t
            if (sp >= .1 && w - a.w > 5 && (w - a.w) / sp > 40) jump = Jump(peak, w, t)
        }
        jump?.let { j ->
            if (w <= j.base + 1 || phase == Phase.POUR) jump = null
            else { if (abs(w - j.ref) > .3) { j.ref = w; j.since = t }; if (t - j.since >= 3) jump = null }
        }
    }

    /** 앱이 아니라 저울의 영점 버튼을 눌러도: 가루 무게로 멈춰 있다가 바로 0이 되면 붓기 준비로 */
    private var still: Sample? = null
    private fun prep(now: Double, w: Double) {
        if (dosed && now - recent.first().t >= .6 && recent.maxOf { it.w } - recent.minOf { it.w } < .3) still = Sample(now, w)
        val s = still ?: return
        if (now - s.t > 2) still = null
        else if (abs(w) < .2) { dose(s.w); phase = Phase.READY; buzz++ }
    }
    private fun dose(w: Double) { grounds = Math.round(w * 10) / 10.0; recipe = recipe.copy(dose = grounds!!) }

    private fun ready(now: Double, w: Double) {
        // 0.8g 넘는 무게가 0.3초 이어지면 시작. 그릇을 올려 확 뛴 것은 물이 아님
        if (w > .8 && w < max(8.0, p[0].top) && !rate.settling && (armAt != null || abs(rate.slope) < 25)) {
            val a = armAt ?: now.also { armAt = it }
            if (now - a >= .3) {
                samples.clear(); gaps.clear(); samples.add(Sample(0.0, 0.0)); lastSample = 0.0; peak = 0.0; log.clear(); clearCup(); rung.clear(); hit = null
                begin(0); t = now - a; log[0].startT = 0.0; armAt = null
            }
        } else armAt = null
    }

    private fun begin(i: Int) {
        pi = i; stable = 0.0
        startW = if (i == 0) 0.0 else log[i - 1].endW ?: p[i - 1].target
        while (log.size > i) log.removeAt(log.lastIndex)
        log.add(Log()); phase = Phase.POUR; buzz++
    }

    private fun end(w: Double) {
        val l = log[pi]; l.endT = t; l.endW = w
        val d = p[pi].off(w); val hit = abs(d) <= 5
        val streak = log.indices.reversed().takeWhile { i -> log[i].endW?.let { abs(p[i].off(it)) <= 5 } == true }.size
        // 조금 더 부어 다시 끝난 푸어는 한 번만 축하
        if (hit && rung.add(pi) || !hit && d > 0) this.hit = Hit((this.hit?.id ?: 0) + 1, streak, !hit)
        flash = Triple(if (hit && streak >= 3) "${streak}번 연속 딱 맞아요" else if (hit) "딱 맞아요" else if (d > 0) "${d.g()}g 넘었어요" else "${(-d).g()}g 모자라요", if (hit) Tone.GOOD else Tone.WARN, now + 1.8)
        buzz++
        if (pi < p.lastIndex) { waitFrom = t; phase = Phase.WAIT } else { drawFrom = t; dropT = null; dropHold = 0.0; phase = Phase.DRAW }
    }

    private fun slack(): Double { val nx = p.getOrNull(pi + 1) ?: return 0.0; return ((nx.target - p[pi].target) * .5).coerceIn(8.0, 25.0) }
    private fun early(): Double { val a = p.getOrNull(pi + 1)?.at ?: return 0.0; return ((a - (p[pi].at ?: 0.0)) * .3).coerceIn(5.0, 10.0) }

    private fun pour(dt: Double, w: Double, f: Double) {
        val goal = p[pi].target; val l = log[pi]; val nx = p.getOrNull(pi + 1)
        if (l.startT == null && w > startW + 1) l.startT = t
        if (f < .5) stable += dt else stable = 0.0
        if (l.crossT == null && w >= goal) { l.crossT = t; l.crossW = w }
        // 목표를 넘겨도 물줄기가 멈출 때까지는 같은 푸어. 쉬지 않고 다음 푸어까지 이어 부은 때만 나눔
        val cross = l.crossT
        if (nx != null && cross != null && f >= .5 && ((w >= goal + slack() && (nx.at == null || t >= nx.at - early())) || w >= nx.target - 3)) {
            end(l.crossW); l.endT = cross; begin(pi + 1)
        } else if (l.startT != null && ((w >= goal - 3 && stable >= .5) || (w > startW + 3 && stable >= 3))) end(w)
    }

    private fun wait(sus: Double) {
        val endW = log[pi].endW ?: 0.0; val goal = p[pi].target; val nx = p[pi + 1]
        // 모자라게 멈췄다 더 붓거나, 다음 시각보다 한참 이른데 조금 더 부은 것은 같은 푸어
        val topUp = endW < goal - 2 && (nx.at == null || t < nx.at)
        val soon = nx.at != null && t < nx.at - early()
        if (jump == null && (topUp || soon) && sus > endW + 1.5 && sus <= max(goal, endW) + slack()) { stable = 0.0; phase = Phase.POUR }
        else if ((jump == null && sus > endW + 3) || (nx.at != null && t >= nx.at)) begin(pi + 1)
    }

    private fun draw(dt: Double, w: Double, f: Double, sus: Double) {
        if (jump == null && sus > (log[pi].endW ?: 0.0) + 3 && f > .5) { stable = 0.0; dropT = null; dropHold = 0.0; phase = Phase.POUR; return }
        // 드리퍼를 들어 무게가 크게 빠진 채 2초 → 끝
        if (w >= peak - 12) { dropT = null; dropHold = 0.0; return }
        val d = dropT ?: t.also { dropT = it }
        dropHold += dt
        if (p.last().swirl && d - drawFrom < 10) return
        if (dropHold >= 2 && (abs(f) < .8 || dropHold >= 4)) finish(d, if (tared > 50 && w + tared < 8) "all" else "auto", w)
    }

    private fun finish(at: Double, kind: String, w: Double) {
        gapFrom?.let { gaps.add(Gap(it, t)); gapFrom = null }
        val real = t; endT = at; this.kind = kind; extra = 0.0; buzz++; paused = false
        val poured = peak - recipe.beansIn; val on = w + tared
        val got = if (kind != "auto" || serverW == null || on <= serverW * .6) null else (on - serverW).takeIf { it > 0 && it <= poured + 3 }
        cupReal = got != null; cup = if (kind == "manual") null else got ?: (poured - recipe.dose * 2.1).takeIf { it > 0 }
        val m = mug; val e = if (m != null) cupEnd(mugs, m.w) else null; byCup = e != null; ret = null
        if (m != null && e != null) {
            if (kind != "manual") { this.kind = e.kind; e.t?.let { endT = min(endT, it) } }
            cup = Math.round(e.g * 10) / 10.0; cupReal = true
            // 다 빠진 뒤 드리퍼를 뺐으면 가루가 머금은 물을 앎 → 다음 '고인 물' 계산에
            if (kind != "manual" && e.kind == "dripper" && m.flow < .3 && hitT == null) ret = Math.round((poured - e.g) / recipe.dose * 100) / 100.0
        }
        undo = if (kind == "manual") null else Drop(now, real)
        // 서버째 들었으면 저울에 서버가 없어 가수를 잴 수 없음
        if (recipe.bypass != null && this.kind != "all" && phase == Phase.DRAW) { phase = Phase.BYPASS; bypBase = if (byCup) cup!! else w; bypLast = bypBase; bypCup.clear(); bypStable = 0.0 } else done()
    }
    private var kind = ""
    private var cup: Double? = null
    private var cupReal = false
    private var extra = 0.0

    /** 지금까지 부은 푸어 */
    val steps get() = p.mapIndexed { i, q -> val l = log.getOrNull(i); Step(q.name, q.target, q.targetMax, q.at, l?.startT, l?.endT, l?.endW) }

    private fun done() {
        phase = Phase.DONE
        val s = smooth(samples.filter { it.t < endT - .05 } + Sample(endT, peak))
        val r = recipe
        finished = Finished(endT, peak, s, r.dose, kind, r, steps, extra, cup, grounds, cupReal,
            if (byCup) Dual(
                smooth(cs.filter { it.t < endT - .05 } + Sample(endT, cup!!)), ret, coffee?.first, hitT, openT?.takeIf { it < endT },
                openT != null && openCup < 3 && openW >= (peak - r.beansIn) * .95 && r.bypass == null,
            ) else null,
            gaps = gaps.filter { it.from < endT }, halted = halted)
    }

    private fun resume(u: Drop, now: Double) {
        // 든 동안 빠진 무게는 들기 직전 무게로
        val from = endT - 1; val base = samples.lastOrNull { it.t < from }?.w
        if (base != null) for (i in samples.indices) if (samples[i].t >= from && samples[i].w < base - 1) samples[i] = samples[i].copy(w = base)
        val cb = cs.lastOrNull { it.t < from }?.w
        if (cb != null) for (i in cs.indices) if (cs[i].t >= from && cs[i].w < cb - 1) cs[i] = cs[i].copy(w = cb)
        byCup = false; ret = null; mugs.clear()
        t = u.realT + (now - u.at); undo = null; finished = null; dropT = null; dropHold = 0.0; phase = Phase.DRAW; buzz++
    }

    private fun bypass(now: Double, dt: Double, w: Double, f: Double, sus: Double): Boolean {
        val u = undo
        if (u != null && now - u.at < 6 && sus >= peak - 12 && (!byCup || abs((mug?.w ?: -99.0) - bypBase) < 5)) { resume(u, now); return true }
        if (byCup) mug?.let { m ->
            bypCup.addLast(Sample(now, m.w)); while (now - bypCup.first().t > 1.5) bypCup.removeFirst()
            val lo = bypCup.minOf { it.w }; val hi = bypCup.maxOf { it.w }
            bypMoving = now - bypCup.first().t <= 1.2 || hi - lo >= .6
            if (!bypMoving) bypLast = (lo + hi) / 2
        }
        val add = bypAdd
        if (if (byCup) !bypMoving else abs(f) < .3) bypStable += dt else bypStable = 0.0
        if (add >= bypMin() - 3 && bypStable >= 4) { extra = Math.round(add).toDouble(); done(); buzz++ }
        return false
    }
    private fun bypGoal(): Double {
        val b = recipe.bypass ?: return 0.0
        return if (b.total != null) max(5.0, Math.round(b.total - max(1.0, cup ?: (peak - recipe.beansIn - recipe.dose * 2.1))).toDouble()) else Math.round((b.min + b.max) / 2).toDouble()
    }
    private fun bypMin() = recipe.bypass?.let { if (it.total != null) bypGoal() else it.min } ?: 0.0

    // ---------- 버튼 ----------
    /** 지금 무게가 가루로 볼 만하면 */
    val dosed get() = recipe.water == null && weight >= max(3.0, recipe.dose * .4) && weight <= recipe.dose * 2.5
    val canTare get() = phase == Phase.PREP || phase == Phase.READY

    /** 영점. [raw] = 누르기 직전 저울 값. 준비 중에 가루가 올라가 있으면 그 무게를 적고 붓기 준비로 */
    fun tare(raw: Double, sentToScale: Boolean) {
        if (!canTare) return
        if (phase == Phase.PREP && dosed) { dose(weight); phase = Phase.READY }
        tared += weight; offset = raw; zeroTo = if (sentToScale) now + 2.5 else 0.0; weight = 0.0
        rate.clear(); recent.clear(); fast.clear(); armAt = null; buzz++
    }

    /** 준비 끝 (가루를 안 쟀어도) */
    fun prepared(raw: Double, sentToScale: Boolean) { if (phase != Phase.PREP) return; tare(raw, sentToScale); phase = Phase.READY }

    /** 준비 화면에서 다 재고 온 것: 재거나 묻지 않고 0으로만 맞추고 붓기를 기다림 */
    fun ready(raw: Double, sentToScale: Boolean) { phase = Phase.READY; tare(raw, sentToScale) }
    fun pause(on: Boolean) { if (phase == Phase.POUR || phase == Phase.WAIT || phase == Phase.DRAW) { paused = on; buzz++ } }

    /** 끝내기 */
    fun stop() {
        when (phase) {
            Phase.BYPASS -> { extra = max(0.0, Math.round(bypAdd).toDouble()); done() }
            Phase.POUR, Phase.WAIT, Phase.DRAW -> { if (phase == Phase.POUR && log[pi].startT != null) { log[pi].endT = t; log[pi].endW = weight }; phase = Phase.DRAW; finish(t, "manual", weight) }
            else -> {}
        }
    }

    // ---------- 앱이 꺼져도 이어 가게 ----------
    /** 지금 상태 통째로. [from]으로 되살림 */
    fun keep(): JSONObject = JSONObject().apply {
        put("recipe", recipe.kept()); put("phase", phase.name); put("pi", pi); put("t", t); put("endT", endT); put("offset", offset); put("tared", tared); put("weight", weight); put("paused", paused)
        opt("grounds", grounds); opt("serverW", serverW); put("absorb", absorb); coffee?.let { put("coffee", JSONArray().put(it.first).put(it.second)) }
        put("s", samples.pack()); put("cs", cs.pack()); put("gaps", gaps.gapsJson()); opt("gapFrom", gapFrom)
        put("startW", startW); put("waitFrom", waitFrom); put("drawFrom", drawFrom); put("peak", peak)
        put("log", JSONArray().also { a -> log.forEach { l -> a.put(JSONObject().opt("a", l.startT).opt("b", l.endT).opt("w", l.endW).opt("c", l.crossT).put("cw", l.crossW)) } })
        put("stood", JSONObject().also { o -> stood.forEach { (k, v) -> o.put("$k", v) } }); put("drained", JSONArray(drained.toList()))
        opt("hitT", hitT); opt("openT", openT); put("openCup", openCup); put("openW", openW); put("byCup", byCup); opt("ret", ret)
        put("kind", kind); opt("cup", cup); put("cupReal", cupReal); put("bypBase", bypBase); put("bypLast", bypLast)
    }
    /** 꺼졌을 때까지만으로 끝냄. 끝까지 내린 것이 아니라 점수는 없음 */
    fun halt() { halted = true; paused = false; stop(); if (phase == Phase.BYPASS) done() }

    // ---------- 화면 글 ----------
    /** 다른 앱을 볼 때 알림에 보일 할 일 */
    fun brief(live: Boolean): String {
        val nx = p.getOrNull(pi + 1)
        return when {
            paused -> "일시정지"
            !live -> "저울 신호가 끊겼어요 · 시간은 계속 가요"
            phase == Phase.POUR -> "${p[pi].goal}까지 부어요"
            phase == Phase.WAIT && nx != null -> if (nx.at == null) "물이 거의 빠지면 ${nx.goal}까지 부어요" else (nx.at - t).let { if (it <= 10) "${max(1, ceil(it).toInt())}초 뒤 ${nx.goal}까지 부어요" else "다음 ${clock(nx.at)}에 ${nx.goal}까지" }
            phase == Phase.BYPASS -> "서버에 뜨거운 물을 더 부어요"
            recipe.end.isEmpty() -> "물이 빠지는 중"
            else -> "${recipe.end}에 끝나면 좋아요"
        }
    }
    /** 다 내릴 때까지를 1로 */
    val far get() = (time() / (recipe.endMax ?: ((p.last().at ?: 120.0) + 60))).coerceIn(0.0, 1.0)
    /** '2/3 푸어' */
    val where get() = if (phase == Phase.DRAW) "드로다운" else if (phase == Phase.BYPASS) "물 더하기" else "${pi + 1}/${p.size} 푸어"
    /** 가수하는 동안은 드리퍼를 든 뒤의 뚝 떨어진 선을 안 보여 줌 */
    val shownSamples: List<Sample> get() = if (phase == Phase.BYPASS || phase == Phase.DONE) samples.filter { it.t < endT - .05 } else samples.toList()
    val shownWeight get() = if (phase == Phase.BYPASS) max(0.0, bypAdd) else weight

    fun guide(live: Boolean): Guide {
        val w = weight; val n = p.size; val nx = p.getOrNull(pi + 1)
        fun addN() = Math.round((nx?.target ?: 0.0) - (log.getOrNull(pi)?.endW ?: p[pi].target))
        if (paused) return Guide(phase, "일시정지", sub = " ", hint = "이어서를 누르면 타이머가 다시 가요", tone = Tone.AMBER)
        val msg = if (!live && active) "저울 신호가 끊겼어요 · 타이머는 계속 가요" to Tone.WARN else flash?.takeIf { it.third > now }?.let { it.first to it.second }
        val then = if (phase != Phase.POUR && phase != Phase.WAIT) "" else if (nx == null) (if (recipe.end.isEmpty()) "마지막 푸어" else "마지막 푸어 · 끝 ${recipe.end}")
            else if (nx.at == null) "다음 · 물이 거의 빠지면 ${nx.goal}까지" else if (phase == Phase.WAIT) "다음 ${clock(nx.at)} · +${addN()}g 부어 ${nx.goal}까지" else "다음 ${clock(nx.at)} · ${nx.goal}까지"
        val g = when (phase) {
            Phase.PREP -> {
                val d = recipe.dose
                if (recipe.water != null) Guide(phase, "준비", hint = "빈 드리퍼를 올리고 준비 끝을 눌러요")
                else Guide(phase, "준비", "가루(g)", "목표 ${d.n()}g", if (dosed) "영점을 누르면 가루 ${w.g()}g으로 시작해요" else "서버와 드리퍼를 올리고 영점 · 가루를 넣고 영점", if (dosed) Tone.GO else Tone.PLAIN, ring = (w / d).coerceIn(0.0, 1.0))
            }
            Phase.READY -> if ((w > 8 || w < -5) && armAt == null) Guide(phase, "붓기 준비", sub = "첫 푸어 ${p[0].goal}", hint = "영점을 눌러 0으로 맞춰요", tone = Tone.WARN)
                else Guide(phase, "붓기 준비", sub = "첫 푸어 ${p[0].goal}", hint = "물이 닿으면 시작해요", tone = Tone.GO)
            Phase.POUR -> {
                val q = p[pi]; val lab = "${pi + 1}/$n 푸어"
                val ring = ((w - startW) / max(1.0, q.target - startW)).coerceIn(0.0, 1.0)
                when {
                    log[pi].startT == null -> Guide(phase, lab, sub = "목표 ${q.goal}", hint = "지금 부어요", tone = Tone.GO)
                    w > q.top + 2 -> Guide(phase, lab, sub = "+${(w - q.top).g()}g", hint = "넘었어요 · 멈춰요", tone = Tone.WARN, over = true)
                    w >= q.target - 2 -> Guide(phase, lab, sub = q.goal, hint = if (q.targetMax != null && w < q.top - 2) "좋아요 · ${q.top.n()}g까지 더 부어도 돼요" else "딱 좋아요 · 멈춰요", tone = Tone.GOOD)
                    else -> Guide(phase, lab, sub = "${(q.target - w).g()}g 더", hint = "${q.goal}까지 부어요", tone = Tone.GO)
                }.copy(ring = ring)
            }
            Phase.WAIT -> {
                val lab = "${pi + 1}/$n 푸어 · 대기"
                val gone = "WAIT$pi" in drained
                if (nx!!.at == null) Guide(phase, lab, sub = "다음 +${addN()}g", hint = if (gone) "물이 거의 빠졌어요 · 부어요" else "물이 거의 빠지면 부어요", tone = if (gone) Tone.GOOD else Tone.AMBER, ring = 1.0)
                else {
                    val left = max(0.0, nx.at - t)
                    Guide(
                        phase, lab, sub = "다음 ${ceil(left).toInt()}초",
                        hint = (if (left <= nx.lead) "준비해요" else if (gone) "물이 거의 빠졌어요" else if (p[pi].swirl && t - waitFrom < 8) "가볍게 스월하고 기다려요" else "기다려요"),
                        tone = Tone.AMBER, ring = (left / max(1.0, nx.at - waitFrom)).coerceIn(0.0, 1.0),
                    )
                }
            }
            Phase.DRAW -> {
                val a = recipe.endMin; val b = recipe.endMax
                val ring = if (b == null) 1.0 else ((b - t) / max(1.0, b - drawFrom)).coerceIn(0.0, 1.0)
                val (h, c) = when {
                    dropT != null -> "끝났는지 보고 있어요" to Tone.AMBER
                    p.last().swirl && t - drawFrom < 8 -> "가볍게 스월해요" to Tone.AMBER
                    "DRAW$pi" in drained -> "물이 거의 빠졌어요 · 드리퍼를 들면 끝나요" to Tone.GOOD
                    hitT != null -> "목표 커피액 도달 · 드리퍼를 들면 끝나요" to Tone.GOOD
                    a == null || b == null || t < a -> "다 빠지면 드리퍼를 들어요" to Tone.PLAIN
                    t <= b -> "목표 시간 안 · 다 빠지면 드리퍼를 들어요" to Tone.GOOD
                    else -> "${clock(b)} 지났어요 · 드리퍼를 들어요" to Tone.WARN
                }
                Guide(phase, "드로다운", sub = recipe.end, hint = h, tone = c, ring = ring)
            }
            Phase.BYPASS -> {
                val add = max(0.0, bypAdd); val goal = bypGoal(); val top = recipe.bypass?.let { if (it.total != null) goal else it.max } ?: goal
                Guide(phase, "물 더하기", "더한 물(g)", if (recipe.bypass?.total == null && top > bypMin()) "목표 ${recipe.bypass!!.text}" else "목표 +${goal.n()}g",
                    if (byCup && bypMoving) "저울이 움직이는 중 · 멈추면 다시 측정해요" else if (add > top + 3) "넘었어요 · 멈춰요" else if (add >= bypMin() - 2) "딱 좋아요 · 멈추면 끝나요" else "서버에 뜨거운 물을 바로 부어요",
                    if (add > top + 3) Tone.WARN else if (add >= bypMin() - 2) Tone.GOOD else Tone.GO, ring = (add / goal).coerceIn(0.0, 1.0), over = add > top + 3)
            }
            Phase.DONE -> Guide(phase, "완료", ring = 1.0)
        }
        return g.copy(hint = if (msg != null && active) msg.first else g.hint, tone = if (msg != null && active) msg.second else g.tone, next = then,
            duo = when (phase) {
                Phase.PREP -> if (recipe.water != null) "" else "가루 · ${g.sub}"
                Phase.WAIT -> if (nx?.at == null) then else "${g.sub} · +${addN()}g 부어 ${nx.goal}까지"
                Phase.BYPASS -> "더한 물 · ${g.sub}"
                Phase.DRAW -> if (recipe.end.isEmpty()) "" else "목표 ${recipe.end}"
                else -> g.sub
            })
    }

    companion object {
        /** 적어 둔 것을 되살림. [ago] = 꺼진 뒤 흐른 초. 못 읽으면 null */
        fun from(o: JSONObject, now: Double, ago: Double): Brew? {
            val r = keptRecipe(o.optJSONObject("recipe")) ?: return null
            val at = Phase.entries.find { it.name == o.optString("phase") } ?: return null
            val i = o.optInt("pi"); if (i !in r.pours.indices) return null
            return Brew(r, o.n("offset") ?: 0.0, o.n("grounds"), o.n("serverW"), o.n("tared") ?: 0.0, o.n("absorb") ?: 2.0, o.optJSONArray("coffee")?.let { it.optDouble(0) to it.optDouble(1) }).apply {
                phase = at; pi = i; t = o.n("t") ?: 0.0; endT = o.n("endT") ?: 0.0; weight = o.n("weight") ?: 0.0; paused = o.optBoolean("paused"); this.now = now; lastTick = now - ago
                samples += o.optString("s").unpack(); cs += o.optString("cs").unpack(); gaps += o.optJSONArray("gaps").gaps(); gapFrom = o.n("gapFrom"); lastSample = samples.lastOrNull()?.t ?: -1.0
                startW = o.n("startW") ?: 0.0; waitFrom = o.n("waitFrom") ?: 0.0; drawFrom = o.n("drawFrom") ?: 0.0; peak = o.n("peak") ?: 0.0
                o.optJSONArray("log")?.let { a -> for (k in 0 until a.length()) a.getJSONObject(k).let { l -> log += Log(l.n("a"), l.n("b"), l.n("w"), l.n("c"), l.n("cw") ?: 0.0) } }
                while (log.size <= i) log += Log()
                o.optJSONObject("stood")?.let { s -> s.keys().forEach { k -> stood[k.toInt()] = s.optDouble(k) } }; o.optJSONArray("drained")?.let { a -> for (k in 0 until a.length()) drained += a.optString(k) }
                hitT = o.n("hitT"); openT = o.n("openT"); openCup = o.n("openCup") ?: 0.0; openW = o.n("openW") ?: 0.0; byCup = o.optBoolean("byCup"); ret = o.n("ret")
                kind = o.optString("kind"); cup = o.n("cup"); cupReal = o.optBoolean("cupReal"); bypBase = o.n("bypBase") ?: 0.0; bypLast = o.n("bypLast") ?: 0.0
                cs.lastOrNull()?.let { mug = CupNow(it.w, 0.0); mugs.addLast(it) }
            }
        }
        /** 체험 저울: 레시피대로 붓는 사람 흉내. [x] = 붓기 준비가 끝난 뒤 초 */
        fun demo(r: Recipe, x: Double, lift: Double = 130.0): Double {
            var t = x - 3; if (t < 0) return 0.0
            var w = 0.0; var prev = 0.0; var free = 0.0
            for (q in r.pours) {
                val at = q.at ?: (free + 20); val len = (q.target - prev) / 6
                if (t >= at) w = prev + (q.target - prev) * ((t - at) / len).coerceIn(0.0, 1.0)
                prev = q.target; free = at + len
            }
            val end = max(free + 15, if (r.endMin != null && r.endMax != null) (r.endMin + r.endMax) / 2 else free + 40)
            if (t < end) return w
            t -= end + 5
            val b = r.bypass ?: return w - lift
            val add = if (b.total != null) max(5.0, b.total - (r.total - r.beansIn - r.dose * 2.1)) else (b.min + b.max) / 2
            return w - lift + add * (t / 6).coerceIn(0.0, 1.0)
        }
        /** 체험 저울: 가루 넣기 */
        fun demoDose(r: Recipe, x: Double) = if (r.water != null) 0.0 else r.dose * ((x - 2) / 3).coerceIn(0.0, 1.0)
    }
}
