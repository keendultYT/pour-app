package com.keendult.pour.test.data

/** 원두 도감: 산지와 가공. 기록마다 어떤 칸을 채웠는지 적어 두고, 칸의 잔 수는 그것을 셈 */

val AREAS = listOf(
    "아프리카" to listOf("에티오피아", "케냐", "르완다", "부룬디", "탄자니아", "우간다"),
    "중남미" to listOf("콜롬비아", "브라질", "과테말라", "코스타리카", "파나마", "엘살바도르", "온두라스", "니카라과", "멕시코", "페루", "볼리비아", "에콰도르"),
    "아시아" to listOf("인도네시아", "베트남", "태국", "예멘", "중국"),
)
val PROCESS_BOOK = listOf("워시드", "내추럴", "허니", "세미워시드", "무산소", "카보닉 마세레이션", "더블 퍼먼테이션", "인퓨즈드", "써모쇼크", "웻헐")
/** 가득 차는 잔 수 */
const val FULL = 10

/** 칸에 적는 이름. 중국은 커피가 나는 윈난성 */
fun placeLabel(k: String) = when (k) { "중국" -> "중국 윈난"; "카보닉 마세레이션" -> "카보닉"; else -> k }
/** 받침에 맞춰 을/를 */
fun eul(s: String) = s + if (s.isNotEmpty() && s.last() in '가'..'힣' && (s.last() - '가') % 28 != 0) "을" else "를"

/** 이 원두의 산지. 산지 칸을 먼저 보고, 비었거나 블렌드면 이름과 지역에서도 찾음 */
fun Bean.lands(): List<String> = landsIn(origin).let { l -> if (l.isEmpty() || Regex("블렌드|blend", RegexOption.IGNORE_CASE).containsMatchIn(name)) (l + landsIn(name) + landsOf(region.ifEmpty { name })).distinct() else l }
fun Bean.ways(): List<String> = processesIn(process.ifEmpty { name }).filter { it in PROCESS_BOOK }

/** 기록 하나가 채운 칸 */
data class Stamp(val lands: List<String>, val ways: List<String>, /** 직접 볶아서 내린 산지 */ val own: List<String> = emptyList()) {
    val text get() = lands.joinToString(",") + "|" + ways.joinToString(",") + if (own.isEmpty()) "" else "|" + own.joinToString(",")
    companion object {
        private fun list(s: String) = s.split(",").filter { it.isNotEmpty() }
        fun of(s: String) = s.split("|").let { p -> Stamp(list(p[0]), list(p.getOrElse(1) { "" }), list(p.getOrElse(2) { "" })) }
    }
}

/** [kept] = 전에 적어 둔 것. 지운 기록과 지운 원두로 마신 잔은 전에 적은 대로 남음 */
fun dexOf(records: List<Record>, beans: List<Bean>, kept: Map<String, Stamp>): Map<String, Stamp> {
    val by = beans.associateBy { it.id }; val out = LinkedHashMap<String, Stamp>()
    for ((id, m) in kept) out[id] = m
    for (r in records) {
        if (r.demo || r.beanId == SAMPLE) { out -= r.id; continue }
        val ids = (listOfNotNull(r.beanId) + r.uses.map { it.id }).distinct(); val bs = ids.mapNotNull { by[it] }; val name = r.bean
        val m = if (bs.isNotEmpty()) Stamp(bs.flatMap { it.lands() }.distinct(), bs.flatMap { it.ways() }.distinct(), bs.filter { it.own }.flatMap { it.lands() }.distinct()) else if (ids.isNotEmpty() && r.id in kept) kept[r.id]!! else if (name != null) Bean("", name).let { Stamp(it.lands(), it.ways()) } else null
        if (m == null || m.lands.isEmpty() && m.ways.isEmpty()) out -= r.id else out[r.id] = m
    }
    return out
}

class Dex(val marks: Map<String, Stamp>) {
    val lands: Map<String, Int> = marks.values.flatMap { it.lands }.groupingBy { it }.eachCount()
    val ways: Map<String, Int> = marks.values.flatMap { it.ways }.groupingBy { it }.eachCount()
    val total get() = marks.size
    /** 직접 볶아서 내려 본 산지 */
    val own: Set<String> = marks.values.flatMap { it.own }.toSet()
    /** 이 칸을 채운 기록 */
    fun of(k: String, all: List<Record>) = all.filter { r -> marks[r.id]?.let { k in it.lands || k in it.ways } == true }.sortedByDescending { it.date }
    /** 갖고 있는데 아직 안 열린 산지: 원두와 산지. 마시기 좋은 것부터 */
    fun next(beans: List<Bean>): List<Pair<Bean, String>> = beans.filter { it.left > 0 && it.frozenAt == null && it.id != SAMPLE }.byReady().flatMap { b -> b.lands().filter { it !in lands }.map { b to it } }.distinctBy { it.second }
}
/** 한 잔이면 바닥에 조금, 열 잔이면 가득 */
fun fillOf(n: Int) = if (n <= 0) 0f else if (n >= FULL) 1f else .22f + .68f * (n - 1) / (FULL - 2)
