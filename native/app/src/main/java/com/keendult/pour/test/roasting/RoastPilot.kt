package com.keendult.pour.test.roasting

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.exp

/** 화면이 짠 계획. [curve] 크랙까지 1초마다의 원두 온도, [heat]·[fan] 1초마다의 예상 값 */
class RoastPlan(
    val id: String, val name: String, val g: Double, val curve: DoubleArray, val heat: IntArray, val fan: IntArray,
    /** 이 생두의 크랙 온도 */ val crack: Double, /** 크랙 뒤 1분에 몇 ℃ */ val pace: Double, /** 크랙 뒤 몇 ℃ */ val rise: Double,
    /** 라이트: 크랙 뒤가 전체의 8%가 되기 전에는 배출하지 않음 */ val light: Boolean, val spec: HeatSpec,
) {
    companion object {
        /** 이상한 계획은 시작하지 않게 여기서 막음 */
        fun from(o: JSONObject): RoastPlan {
            fun nums(k: String) = o.getJSONArray(k).let { a -> DoubleArray(a.length()) { a.getDouble(it) } }
            val p = RoastPlan(o.optString("id"), o.optString("name").take(60), o.getDouble("g"), nums("curve"), nums("heat").map { Math.round(it).toInt() }.toIntArray(), nums("fan").map { Math.round(it).toInt() }.toIntArray(),
                o.getDouble("crack"), o.getDouble("pace"), o.getDouble("rise"), o.optBoolean("light"), HeatSpec.from(o.getJSONObject("spec")))
            require(p.g in 40.0..130.0) { "양" }; require(p.curve.size in 150..600 && p.curve.all { it in 0.0..205.0 }) { "곡선" }
            require(p.heat.isNotEmpty() && p.heat.all { it in 0..RoastPilot.HEAT_MAX }) { "화력" }; require(p.fan.isNotEmpty() && p.fan.all { it in RoastPilot.FAN_MIN..100 }) { "팬" }
            require(p.crack in 165.0..195.0 && p.pace in 1.0..15.0 && p.rise in 1.0..24.0) { "크랙" }
            return p
        }
    }
}

/**
 * 1초마다 도는 조절기. 화면(웹뷰)이나 AI와 떨어져 있어서, 둘 다 멈춰도 안전 규칙은 그대로 돎.
 * 로스터를 모르고 [heat]·[fan]으로만 말함. 시각은 모두 초이고 밖에서 넣어 줌 → 시험에서 빨리 돌림
 */
class RoastPilot(val plan: RoastPlan, private val heat: (Int) -> Unit, private val fan: (Int) -> Unit) {
    enum class Phase { FAN, ROAST, HOLD, DROP, COOL, DONE, STOP }
    enum class Why { NONE, LOST, DIAL, WEAK, SENSOR, USER, COLD, FANLESS, HOT, LONG, TARGET }
    data class Row(val t: Int, val bt: Double, val et: Double, val ror: Double, val heat: Int, val fan: Int, val toHeat: Int, val toFan: Int, val goal: Double)
    data class Mark(val t: Int, val bt: Double, val byUser: Boolean = false)

    var phase = Phase.FAN; private set
    var why = Why.NONE; private set
    val rows = ArrayList<Row>()
    var crack: Mark? = null; private set
    var drop: Mark? = null; private set
    /** 신호가 끊겨 있음 */
    var lost = false; private set
    /** 이어서 볶아도 되는지: 식기 전이고 신호가 있음 */
    val canResume get() = phase == Phase.HOLD && !lost && (why == Why.DIAL || now - holdAt <= 45) && (last?.fan ?: 0) >= FAN_MIN && (last?.bt ?: 0.0) > (heldBt - 45) && (last?.bt ?: 999.0) < HOT - 4
    val busy get() = phase != Phase.DONE && phase != Phase.STOP
    var toHeat = 0; private set
    var toFan = plan.fan[0]; private set
    var last: Reading? = null; private set

    private var now = 0.0; private var born = 0.0; private var t0 = 0.0; private var lastAt = 0.0; private var sentAt = 0.0; private var shift = 0.0; private var start = 0.0
    /** 최근에 보낸 (시각, 화력, 팬) */ private val told = ArrayDeque<Triple<Double, Int, Int>>()
    private var stepAt = -9; private var oddFrom = -1.0; private var weakFrom = -1.0; private var bad = 0; private var holdAt = 0.0; private var heldBt = 0.0; private var coolAt = 0.0; private var stillFrom = -1.0; private var graceTo = 0.0
    private var model: HeatState? = null; private var learned = 0.0; private var modelAt = 0.0; private var anchor: Mark? = null

    val t get() = if (phase == Phase.FAN) 0 else (now - t0).toInt()
    val ror get() = rows.lastOrNull()?.ror ?: 0.0
    val rise get() = crack?.let { c -> (drop?.bt ?: rows.lastOrNull()?.bt ?: c.bt) - c.bt } ?: 0.0

    /** 시작. 먼저 팬만 켜고, 로스터가 팬이 돈다고 알려 와야 화력을 켬 */
    fun begin(at: Double, r: Reading) { now = at; born = at; lastAt = at; last = r; set(0, plan.fan[0]) }

    private fun set(h: Int, f: Int) { sentAt = now; toHeat = h; toFan = f; told.addLast(Triple(now, h, f)); if (told.size > 12) told.removeFirst(); if (h == 0) { heat(0); fan(f) } else { fan(f); heat(h) } }
    private fun hold(w: Why, off: Boolean = true) { if (phase != Phase.HOLD) { holdAt = now; heldBt = last?.bt ?: 0.0 }; phase = Phase.HOLD; why = w; if (off) set(0, if (w == Why.WEAK) FAN_SAFE else maxOf(toFan, FAN_MIN + 10)) }   // 팬을 올리면 1초에 3℃씩 식어서 이어 볶을 수 없음
    private fun stop(w: Why) { set(0, FAN_SAFE); why = w; phase = Phase.STOP }

    // ---------- 사람이 누르는 것 ----------
    fun markCrack() { val r = rows.lastOrNull() ?: return; if (phase != Phase.ROAST && phase != Phase.HOLD || crack?.byUser == true || r.bt < plan.crack - 18) return; crack = Mark(r.t, r.bt, true); anchor = crack }
    fun heatOff() { if (phase == Phase.ROAST || phase == Phase.HOLD) hold(Why.USER) else if (phase == Phase.FAN) stop(Why.USER) }
    /** 다시 자동으로. 식은 만큼 곡선을 뒤로 밀어서 급하게 따라잡지 않음 */
    fun resume(): Boolean {
        if (!canResume) return false
        val bt = last!!.bt; if (crack != null) anchor = Mark(t, bt) else { val i = plan.curve.indexOfFirst { it >= bt }.let { if (it < 0) plan.curve.lastIndex else it }; shift = t - i.toDouble(); start = 0.0 }
        phase = Phase.ROAST; why = Why.NONE; stepAt = -9; graceTo = now + 5; oddFrom = -1.0; weakFrom = -1.0
        set(solve(), plannedFan(t)); return true
    }
    /** 화력을 끄고 팬을 끝까지. 센 배출은 사람이 기기 버튼으로 */
    fun dropNow(w: Why = Why.USER) { if (phase !in listOf(Phase.ROAST, Phase.HOLD, Phase.DROP)) return; if (drop == null) drop = Mark(rows.lastOrNull()?.t ?: 0, last?.bt ?: 0.0, w == Why.USER); phase = Phase.DROP; why = w; set(0, 100) }
    /** 배출했어요 */
    fun dropped() { if (phase == Phase.DROP) { phase = Phase.COOL; coolAt = now; set(0, FAN_SAFE) } }
    /** 앱이 닫힐 때: 무엇보다 화력부터 */
    fun abandon() { if (busy) { set(0, FAN_SAFE); if (phase != Phase.COOL) why = Why.USER; phase = Phase.STOP } }

    // ---------- 신호 ----------
    fun read(at: Double, r: Reading) {
        now = maxOf(now, at)
        // 말이 안 되는 온도는 신호가 안 온 것으로 봄
        val was = last; if (r.bt !in -5.0..260.0 || was != null && now - lastAt < 4 && abs(r.bt - was.bt) > 15) { if (++bad >= 4 && phase == Phase.ROAST) hold(Why.SENSOR); if (bad < 8) return }
        bad = 0; val back = lost; lost = false; lastAt = now; last = r
        guard(r)
        if (back && phase == Phase.HOLD) { heat(0); fan(toFan) }
        when (phase) {
            Phase.FAN -> if (r.fan >= FAN_MIN) { phase = Phase.ROAST; t0 = now; modelAt = now; model = HeatState(plan.spec, r.bt.coerceIn(5.0, 40.0), plan.g, r.et.coerceAtLeast(r.bt), r.bt, r.bt); start = r.bt - plan.curve[0]; set(plan.heat[0], plan.fan[0]); row(r) }
            Phase.ROAST, Phase.HOLD -> { learn(r); if (row(r)) steer(r) }
            Phase.DROP -> { row(r); quiet(r) }
            Phase.COOL -> { quiet(r); if (phase == Phase.COOL && (r.et < 60 && r.bt < 60 || now - coolAt > 180)) { set(0, 0); phase = Phase.DONE } }
            else -> {}
        }
    }
    /** 기기의 배출이 끝나면 로스터가 스스로 팬을 끔 */
    private fun quiet(r: Reading) { if (r.fan > 5 || now - sentAt < 4) { stillFrom = -1.0; return }; if (stillFrom < 0) stillFrom = now; if (now - stillFrom >= 3) phase = Phase.DONE }

    /** 어느 단계에서든 지키는 것 */
    private fun guard(r: Reading) {
        if (phase == Phase.STOP || phase == Phase.DONE) return
        if ((phase == Phase.ROAST || phase == Phase.HOLD) && (r.bt >= HOT || r.et >= EXHAUST)) { dropNow(Why.HOT); return }
        // 끄라고 했는데 켜져 있으면 계속 끔 (직접 돌리는 중일 때만 빼고)
        if (toHeat == 0 && r.heat > 0 && !(phase == Phase.HOLD && why == Why.DIAL)) heat(0)
        // 팬이 약하면 화력을 켜 두지 않음
        if (r.heat > 0 && r.fan < FAN_MIN && (phase == Phase.ROAST || phase == Phase.HOLD)) { if (weakFrom < 0) weakFrom = now; if (now - weakFrom >= 2) hold(Why.WEAK) } else weakFrom = -1.0
    }

    /** 신호가 없어도 0.5초마다 부름 */
    fun beat(at: Double) {
        now = maxOf(now, at); if (!busy) return
        val gap = now - lastAt
        if (gap > 5 && !lost) { lost = true; if (phase == Phase.ROAST || phase == Phase.HOLD) hold(Why.LOST) else heat(0) }
        else if (lost && (now * 2).toInt() % 4 == 0) heat(0)
        if (phase == Phase.FAN && now - born > 10) stop(if (lost) Why.LOST else Why.FANLESS)
        if (phase == Phase.HOLD && why == Why.LOST && gap > 180) stop(Why.LOST)
    }

    private fun row(r: Reading): Boolean {
        val k = t; if (rows.isNotEmpty() && rows.last().t >= k) return false
        val a = rows.lastOrNull { it.t <= k - 15 } ?: rows.firstOrNull(); val ror = if (a == null || k - a.t < 6) 0.0 else (r.bt - a.bt) / (k - a.t) * 60
        rows += Row(k, r.bt, r.et, ror, r.heat, r.fan, toHeat, toFan, goal(k.toDouble())); return true
    }

    /** 이 시각에 있어야 할 온도 */
    fun goal(at: Double): Double {
        anchor?.let { return it.bt + (at - it.t) * plan.pace / 60 }
        val x = at - shift; val i = x.toInt().coerceAtLeast(0)
        return (if (i < plan.curve.size) plan.curve[i] else plan.curve.last() + (x - plan.curve.lastIndex) * plan.pace / 60) + start * exp(-x.coerceAtLeast(0.0) / 55)
    }
    private fun plannedFan(k: Int) = plan.fan[(k + 3 - shift.toInt()).coerceIn(0, plan.fan.lastIndex)]
    private fun solve(): Int { val m = model ?: return plan.heat[0]; val h = 20; return m.solve(plannedFan(t).toDouble(), goal(t + h.toDouble()), h, learned, HEAT_LOW, HEAT_MAX.toDouble()) }

    /** 실제로 온 온도와 견주어 로스터 안의 열을 다시 짐작함 */
    private fun learn(r: Reading) {
        val m = model ?: return; val dt = (now - modelAt).coerceAtMost(20.0); if (dt < .2) return; modelAt = now
        repeat(Math.round(dt * 4).toInt()) { m.step(r.heat.toDouble(), r.fan.toDouble(), learned) }
        val e = (r.bt - m.probe).coerceIn(-8.0, 8.0); val k = dt.coerceAtMost(2.0)
        m.probe += .35 * k * e; m.bean += .25 * k * e; m.air += .8 * k * e; learned = (learned + .2 * k * e * plan.g / 100).coerceIn(-150.0, 150.0)
    }

    private fun steer(r: Reading) {
        val k = t; if (crack == null && r.bt >= plan.crack && k > 60) { crack = Mark(k, r.bt); anchor = crack }
        if (phase != Phase.ROAST) return
        crack?.let { c ->
            val up = r.bt - c.bt
            if (up >= plan.rise && (!plan.light || (k - c.t).toDouble() / k >= .08) || up >= plan.rise + 2.5) { dropNow(Why.TARGET); return }
        }
        if (k >= LONGEST) { dropNow(Why.LONG); return }
        if (k in 75..80 && r.bt - rows[0].bt < 12) { hold(Why.COLD); return }
        // 다이얼을 돌렸는지: 지난 4초 사이에 보낸 어떤 값과도 다른 것이 3초 넘게 이어짐
        val fresh = told.filterIndexed { i, x -> i == told.lastIndex || now - x.first < 4 || now - told[i + 1].first < 4 }
        val odd = now - t0 > 4 && now > graceTo && fresh.none { abs(r.heat - it.second) <= 4 && abs(r.fan - it.third) <= 4 }
        if (!odd) oddFrom = -1.0 else if (oddFrom < 0) { oddFrom = now; heat(toHeat); fan(toFan) } else if (now - oddFrom >= 3) { hold(Why.DIAL, off = false); toHeat = r.heat; toFan = r.fan; return }
        if (k < 20 || k - stepAt < 6) return
        stepAt = k; val max = if (k < 120) 4 else 3; val h = toHeat + (solve() - toHeat).coerceIn(-max, max)
        val f = plannedFan(k); if (h != toHeat || f != toFan) set(h, f)
    }

    fun json(from: Int): JSONObject = JSONObject().put("phase", phase.name).put("why", why.name).put("lost", lost).put("resume", canResume).put("fell", if (phase == Phase.HOLD) r2(heldBt - (last?.bt ?: heldBt)) else 0).put("t", t).put("heat", toHeat).put("fan", toFan).put("id", plan.id)
        .put("crack", crack?.let { JSONArray(listOf(it.t, it.bt, if (it.byUser) 1 else 0)) } ?: JSONObject.NULL).put("drop", drop?.let { JSONArray(listOf(it.t, it.bt)) } ?: JSONObject.NULL)
        .put("n", rows.size).put("rows", JSONArray().apply { for (i in from.coerceAtLeast(0) until rows.size) rows[i].let { put(JSONArray(listOf(it.t, r2(it.bt), r2(it.ror), it.heat, it.fan, r2(it.goal), r2(it.et)))) } })

    companion object {
        /** 원두가 이 온도면 바로 끄고 배출 */ const val HOT = 200.0
        /** 배기 온도 상한. */ const val EXHAUST = 450.0
        const val HEAT_MAX = 88; private const val HEAT_LOW = 20.0
        /** 화력을 켜도 되는 가장 약한 팬 */ const val FAN_MIN = 30; private const val FAN_SAFE = 80
        private const val LONGEST = 720
        private fun r2(v: Double) = Math.round(v * 100) / 100.0
    }
}
