package com.keendult.pour.wear

import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Phase
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

enum class Kind { PLAIN, STOP, OVER, COUNT }
enum class Ink { MAIN, SUB, ACC, GOOD, WARN }

/** 원 안에 보일 것. 폰이 보낸 것이든 워치가 직접 잰 것이든 같은 모양. 네 줄까지만 */
data class Look(
    val top: String = "", val big: String = "", val unit: String = "", val line: String = "", val ink: Ink = Ink.ACC, val small: String = "",
    val ring: Float = 0f, val lead: Boolean = false, val kind: Kind = Kind.PLAIN, val topInk: Ink = Ink.SUB,
)

/** 다음 푸어를 큰 숫자로 세기 시작하는 때(초) */
private const val SOON = 3

private fun whole(w: Double) = floor(max(0.0, w) + .05).toInt().toString()
private fun pouring(i: Int, n: Int, w: Double, goal: Double, top: Double, t: Double, ring: Float, wait: Boolean, flow: Double): Look = when {
    w > top + 2 -> Look("넘었어요", whole(w), "g", "+${(w - top).toInt()}g", Ink.WARN, clock(t), 1f, kind = Kind.OVER, topInk = Ink.WARN)
    w + max(0.0, flow) * .15 >= goal - 2 -> Look("${i + 1}/$n 붓기", "멈춰요", "", "${whole(w)}g", Ink.GOOD, clock(t), 1f, kind = Kind.STOP)
    else -> Look(if (wait) "지금 부어요" else "${i + 1}/$n 붓기", whole(w), "", "${ceil(goal - w).toInt()}g 더", Ink.ACC, clock(t), ring, true)
}
private fun waiting(left: Int, add: Int?, t: Double, ring: Float) =
    if (left <= SOON) Look("", "$left", "", add?.let { "+${it}g 준비" } ?: "준비해요", Ink.MAIN, "", ring, true, Kind.COUNT)
    else Look("기다려요", "$left", "초", add?.let { "다음 +${it}g" }.orEmpty(), Ink.ACC, clock(t), ring, true)

/** 워치가 저울에 바로 붙어 레시피로 내릴 때 */
fun lookOf(b: Brew, live: Boolean): Look {
    val r = b.recipe; val t = b.time(); val w = b.weight; val g = b.guide(live); val i = b.index; val n = r.pours.size; val ring = g.ring.toFloat()
    if (b.paused) return Look("일시정지", clock(t), "", "눌러서 이어 가요", Ink.WARN, "", ring)
    if (b.active && !live) return Look("저울 신호가 없어요", clock(t), "", "다시 찾는 중", Ink.SUB, "시간은 계속 가요", ring, topInk = Ink.WARN)
    return when (b.phase) {
        Phase.PREP -> if (r.water != null) Look("드리퍼를 올려요", w.g(), "g", "", ring = 0f)
            else if (b.dosed) Look("원두 담기", w.g(), "g", "목표 ${r.dose.g().removeSuffix(".0")}g", Ink.ACC, ring = ring, lead = true)
            else if (b.tared == 0.0) Look("서버와 드리퍼를", w.g(), "g", "올리고 영점", Ink.SUB)
            else Look("원두 담기", w.g(), "g", "목표 ${r.dose.g().removeSuffix(".0")}g", Ink.SUB, ring = ring)
        Phase.READY -> Look("첫 푸어 ${r.pours[0].goal}", w.g(), "g", "물을 부으면 시작", Ink.GOOD)
        Phase.POUR -> { val p = r.pours[i]; pouring(i, n, w, p.target, p.top, t, ring, i > 0 && b.steps[i].startT == null, b.flow) }
        Phase.WAIT -> {
            val nx = r.pours[i + 1]; val add = Math.round(nx.target - (b.steps[i].endW ?: r.pours[i].target)).toInt()
            if (nx.at == null) Look("물이 빠지면 부어요", clock(t), "", "다음 +${add}g", Ink.ACC, "", 1f) else waiting(ceil(b.left ?: 0.0).toInt(), add, t, ring)
        }
        Phase.DRAW -> Look("내려가는 중", clock(t), "", if (r.end.isEmpty()) "" else "목표 ${r.end}", if (g.tone == com.keendult.pour.test.scale.Tone.WARN) Ink.WARN else Ink.GOOD, "드리퍼를 들면 끝", ring, true)
        Phase.BYPASS -> Look("서버에 물 더하기", whole(b.shownWeight), "g", g.sub, if (g.over) Ink.WARN else Ink.ACC, "", ring, true)
        Phase.DONE -> Look("완성", clock(t), ring = 1f)
    }
}

/** 폰이 보내 준 것 */
fun lookOf(s: Told): Look = when (s.phase) {
    Told.POUR -> if (s.target <= 0) Look(s.name, whole(s.weight), "g", s.sub, small = clock(s.time), ring = s.ring, lead = true)
        else pouring(s.step, s.steps, s.weight, s.target.toDouble(), if (s.over) s.target.toDouble() - 3 else 1e9, s.time, s.ring, s.name == com.keendult.pour.test.watch.Tell.NOW, s.flow).let { if (it.kind == Kind.OVER) it.copy(line = s.sub.ifEmpty { "멈춰요" }) else it }
    Told.WAIT, Told.COUNT -> s.left?.let { waiting(it, s.add, s.time, s.ring) } ?: Look(s.name.ifEmpty { "기다려요" }, clock(s.time), "", s.sub.ifEmpty { s.hint }, ring = s.ring, lead = true)
    Told.DRAW -> Look("내려가는 중", clock(s.time), "", s.sub, if (s.tone == "warn") Ink.WARN else Ink.GOOD, "드리퍼를 들면 끝", s.ring, true)
    Told.DONE -> Look("완성", clock(s.time), "", "${whole(s.weight)}g", Ink.MAIN, "", 1f)
    Told.READY -> Look(s.name.ifEmpty { "준비됐어요" }, s.weight.g(), "g", s.sub.ifEmpty { "물을 부으면 시작" }, Ink.GOOD)
    else -> Look(s.name.ifEmpty { "준비" }, s.weight.g(), "g", s.sub.ifEmpty { s.hint }, Ink.ACC, ring = s.ring)
}

/** 화면이 이렇게 바뀔 때 울릴 진동 */
class Cues {
    private var last: Look? = null; private var step = -1; private var live = true; private var told = HashSet<String>()
    fun reset() { last = null; step = -1; live = true; told.clear() }
    /** [i] 푸어 번호, [pour] 붓는 단계인지. 같은 푸어에서 같은 진동은 한 번만 (저울 숫자가 흔들려도) */
    fun next(l: Look, i: Int, pour: Boolean, done: Boolean, on: Boolean): Cue? {
        val was = last; last = l; val wasLive = live; live = on
        fun once(k: String, c: Cue) = if (told.add(k)) c else null
        return when {
            done -> once("done", Cue.DONE)
            !on -> if (wasLive) Cue.LOST else null
            was == null -> { step = if (pour) i else -1; null }
            pour && step != i -> { step = i; once("go$i", Cue.GO) }
            l.kind == Kind.OVER -> once("over$i", Cue.OVER)
            l.kind == Kind.STOP -> once("stop$i", Cue.STOP)
            l.kind == Kind.COUNT && l.big != "0" -> once("c$i-${l.big}", Cue.COUNT)
            else -> null
        }
    }
}

/** 체험 저울로 내린 기록 */
val com.keendult.pour.test.data.Record.demo get() = more.isNotEmpty() && org.json.JSONObject(more).optBoolean("demo")
