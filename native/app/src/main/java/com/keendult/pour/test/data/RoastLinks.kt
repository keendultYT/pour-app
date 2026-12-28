package com.keendult.pour.test.data

import kotlin.math.floor
import kotlin.math.max

// 볶은 원두와 내린 커피를 잇는 것: 내린 맛 → 다음 계획, 남은 잔 → 다음 볶을 날 (시안: pour-guide mock/green-beans)

/** 직접 볶은 원두로 내린 잔들이 말해 주는 것 */
class CupWord(val cups: Int, /** 맛을 남긴 잔 */ val told: Int, val good: Int, val sour: Int, val bitter: Int) {
    /** 다음 계획에 쓸 맛. 로스팅 기록의 맛과 같은 번호(0 덜 익음 · 1 좋음 · 2 많이 익음). 두 잔은 되어야 하고, 반을 넘어야 함 */
    val hint: Int? get() = if (told < 2) null else if (good * 2 > told) 1 else if (sour * 2 > told) 0 else if (bitter * 2 > told) 2 else null
    /** AI에게 보내는 한 줄 */
    val line get() = if (told == 0) "" else "${told}잔 중 맛있음 $good, 신맛 $sour, 쓴맛·떫음 $bitter"
}
enum class Sip(val text: String) { GOOD("맛있어요"), SOUR("신맛이 났어요"), BITTER("쓴맛·떫은맛이 났어요"), SO("보통이에요") }
/** 한 잔의 맛. 별 넷부터 맛있는 잔이고, 별이 없으면 '균형'을 맛있는 잔으로 봄. 아무것도 안 남겼으면 null */
val Record.sip: Sip? get() = when { rating >= 4 -> Sip.GOOD; acid == "sour" -> Sip.SOUR; acid == "bitter" -> Sip.BITTER; rating == 0 && acid == "bal" -> Sip.GOOD; rating > 0 || acid != null -> Sip.SO; else -> null }
fun cupWord(brews: List<Record>): CupWord { val l = brews.filter { !it.demo }; val s = l.mapNotNull { it.sip }; return CupWord(l.size, s.size, s.count { it == Sip.GOOD }, s.count { it == Sip.SOUR }, s.count { it == Sip.BITTER }) }
fun List<Record>.of(bean: String) = filter { r -> r.beanId == bean || r.uses.any { it.id == bean } }

/** 다음 볶을 날. [by]까지 볶으면 남은 원두를 다 마시는 [out]에 디개싱 [rest]일이 끝남 */
data class RoastDay(val cups: Int, /** 하루에 마시는 잔 */ val pace: Double, val out: Long, val rest: Int, val by: Long, /** 볶을 생두 */ val green: String?, val today: Long) {
    /** 지금 볶으면 마실 수 있는 날 */
    val from get() = shift(today, rest)
    val soon get() = by < shift(today, 15)
    val paceText get() = if (pace >= .95) "하루 ${r1(pace).n()}잔" else "일주일에 ${max(1, Math.round(pace * 7))}잔"
}
/** 며칠 뒤의 0시 (서머타임이 있어도 하루씩) */
internal fun shift(t: Long, days: Int): Long = java.util.Calendar.getInstance().run { timeInMillis = t; add(java.util.Calendar.DATE, days); timeInMillis }

/** 요즘 네 주 동안 마신 속도로 어림. 직접 볶은 적이 없거나, 기록이 일주일·네 잔이 안 되면 null */
fun roastDay(book: GreenBook, beans: List<Bean>, records: List<Record>, now: Long = System.currentTimeMillis()): RoastDay? {
    val done = book.roasts.filter { !it.demo }.maxByOrNull { it.at } ?: return null; val today = today0(now)
    val all = records.filter { !it.demo && it.beanId != SAMPLE && it.date <= now && (it.dose ?: 0.0) in 5.0..60.0 }; val first = all.minOfOrNull { today0(it.date) } ?: return null
    val days = Math.round((today - first) / DAY).toInt().plus(1).coerceAtMost(28); val since = shift(today, 1 - days); val l = all.filter { it.date >= since }
    if (days < 7 || l.size < 4) return null
    val one = l.sumOf { it.dose!! } / l.size; val pace = l.size / days.toDouble()
    val cups = floor((beans.filter { it.id != SAMPLE }.sumOf { b -> max(0.0, b.left) + b.live().sumOf { it.g } } + .05) / one).toInt(); val out = shift(today, floor(cups / pace + 1e-6).toInt())
    // 기준 계획이 있는 생두부터, 없으면 마지막에 볶은 것, 그것도 없으면 남은 것
    fun ok(b: GreenBean?) = b != null && (b.stock == null || b.stock >= (book.next(b.id)?.g ?: 50.0))
    val green = (listOfNotNull(book.bean(done.bean)) + book.beans.sortedByDescending { book.base(it.id) != null }).let { c -> c.firstOrNull { ok(it) && book.base(it.id) != null } ?: c.firstOrNull(::ok) }
    val rest = beans.find { it.id == done.shelf }?.restSet ?: restOf((green?.let { book.next(it.id) } ?: book.plan(done.plan))?.level)
    return RoastDay(cups, pace, out, rest, shift(out, -rest), green?.id, today)
}
