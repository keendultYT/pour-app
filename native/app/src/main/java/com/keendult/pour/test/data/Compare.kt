package com.keendult.pour.test.data

import kotlin.math.abs
import kotlin.math.roundToInt

/** 비교 한 줄. 값이 null이면 안 적은 것. [gap] = 두 번째가 첫 번째보다 얼마나 큰지 */
data class Diff(val name: String, val a: String?, val b: String?, val gap: String = "") { val same get() = a == b }

/** 두 추출을 항목마다 견줌. 둘 다 안 적은 항목은 뺌. 화면에 적는 글이 같으면 같은 것으로 봄 */
fun compare(a: Record, b: Record): List<Diff> = buildList {
    fun gap(d: Double, unit: String): String = if (d == 0.0) "" else (if (d > 0) "+" else "−") + java.math.BigDecimal.valueOf(abs(d)).stripTrailingZeros().toPlainString() + unit
    fun add(name: String, f: (Record) -> String?, d: ((Record) -> Double?)? = null, unit: String = "") {
        val x = f(a); val y = f(b); if (x == null && y == null) return
        val p = d?.invoke(a); val q = d?.invoke(b)
        add(Diff(name, x, y, if (x != y && p != null && q != null) gap(Math.round((q - p) * 100) / 100.0, unit) else ""))
    }
    add("레시피", { it.name })
    add("시간", { it.seconds.takeIf { s -> s > 0 }?.let(::clock) }, { it.seconds.takeIf { s -> s > 0 }?.toInt()?.toDouble() }, "초")
    val mill = a.grinder != null && a.grinder == b.grinder   // 그라인더가 다르면 숫자끼리 빼도 뜻이 없음
    add("분쇄도", { listOfNotNull(it.grinder, it.setting).joinToString(" ").ifEmpty { null } }, if (mill) ({ it.setting?.toDoubleOrNull() }) else null)
    add("부은 물", { "${it.poured.roundToInt()}g" }, { it.poured.roundToInt().toDouble() }, "g")
    add("원두", { it.bean })
    add("원두 양", { it.dose?.let { d -> "${d.g().removeSuffix(".0")}g" } }, { it.dose?.let { d -> Math.round(d * 10) / 10.0 } }, "g")
    add("물 온도", { it.tempC?.let { t -> "${t.n()}℃" } }, { it.tempC }, "℃")
    add("물", { it.waterName })
    add("커피액", { r -> r.bev?.takeIf { !r.bevGuess }?.let { "${it.roundToInt()}g" } }, { r -> r.bev?.takeIf { !r.bevGuess }?.roundToInt()?.toDouble() }, "g")
    add("산미·단맛", { it.split?.let { s -> "앞 ${s.g()} : 뒤 1" } })
    add("TDS", { it.tds?.let { t -> "%.2f%%".format(java.util.Locale.US, t) } }, { it.tds }, "%")
    add("맛", { r -> listOfNotNull(ACID.find { it.first == r.acid }?.second, BODY.find { it.first == r.body }?.second).joinToString(" · ").ifEmpty { null } })
    add("맛 노트", { it.flavors.joinToString(" · ").ifEmpty { null } })
    add("평가", { r -> r.rating.takeIf { it > 0 }?.let { "$it/5" } })
    add("점수", { r -> r.score?.let { "${it}점" } }, { it.score?.toDouble() }, "점")
}
