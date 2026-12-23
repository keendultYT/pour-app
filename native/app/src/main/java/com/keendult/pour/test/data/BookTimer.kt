package com.keendult.pour.test.data

import kotlin.math.ceil

enum class Tone { PLAIN, GO, GOOD, LATE }

/** 책 보기 타이머가 할 말과 넘길 때 (웹 4.20 bkTmSay · bkTmTick과 같은 규칙). page: 0 준비, 1..n 푸어, n+1 기다리기 */
class BookTimer(private val r: Recipe) {
    private val p = r.pours

    fun say(page: Int, t: Double, used: Boolean, running: Boolean): Pair<String, Tone> {
        if (!used) return (if (page <= 1) "첫 물을 부을 때 눌러요" else "타이머 없이 봐도 돼요") to Tone.PLAIN
        if (!running) return "멈췄어요" to Tone.PLAIN
        val j = page - 1
        if (j >= p.size) {
            val a = r.endMin; val b = r.endMax; if (a == null || b == null) return "다 빠지면 아래 버튼을 눌러요" to Tone.PLAIN
            return if (t < a) "좋은 시간까지 ${clock(ceil(a - t))}" to Tone.PLAIN else if (t <= b) "지금 끝나면 딱 좋아요" to Tone.GOOD else "조금 오래 걸려요" to Tone.LATE
        }
        p.getOrNull(j)?.at?.let { if (t < it) return "${ceil(it - t).toInt()}초 뒤에 부어요" to Tone.GO }
        val nx = p.getOrNull(j + 1) ?: return "다 부으면 다음 장으로 넘겨요" to Tone.PLAIN
        val at = nx.at ?: return "물이 거의 빠지면 넘겨요" to Tone.PLAIN
        return if (t < at) "다음 푸어까지 ${clock(ceil(at - t))}" to (if (at - t <= 5) Tone.GO else Tone.PLAIN) else "다음 장으로 넘겨요" to Tone.GO
    }

    /** 지난번(from초)과 지금(t초) 사이에 다음 푸어 시각을 지났으면 넘길 장. '물이 거의 빠지면' 붓는 푸어부터는 손으로 */
    fun turn(page: Int, from: Double, t: Double): Int? {
        var j = page - 1; if (j !in p.indices) return null
        while (true) { val at = p.getOrNull(j + 1)?.at ?: break; if (from < at && t >= at) j++ else break }
        return (j + 1).takeIf { it != page }
    }

    /** 부을 때가 됐음: 길게 (2), 3초 전: 짧게 (1), 아니면 0 */
    fun buzz(page: Int, from: Double, t: Double): Int {
        if (turn(page, from, t) != null) return 2
        val j = page - 1; if (j !in p.indices) return 0
        fun hit(x: Double) = from < x && t >= x
        val me = p[j].at?.takeIf { it > 0 }; val nx = p.getOrNull(j + 1)?.at
        return if (me != null && hit(me)) 2 else if (listOfNotNull(me, nx).any { it > 3 && hit(it - 3) }) 1 else 0
    }
}
