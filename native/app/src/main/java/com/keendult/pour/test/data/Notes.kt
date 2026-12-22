package com.keendult.pour.test.data

/** 노트 맞히기: 내가 느낀 맛과 로스터리 노트를 나란히 봄. 점수는 없음 */
class NoteMatch(val mine: List<String>, notes: String, fl: Flavors) {
    /** 봉투에 적힌 노트를 하나씩 */
    val theirs = notes.split(Regex("[,./·、|&\\n]+|\\s{2,}")).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8)
    private fun key(s: String) = s.replace(Regex("\\(.*?\\)"), "").filterNot(Char::isWhitespace).replace("릿", "렛").replace("캐러멜", "카라멜").lowercase()
    private val group = fl.groups.flatMap { (g, l) -> l.map { key(it.first) to g } }.toMap()
    private fun of(s: String) = group[key(s)]
    val same = mine.filter { m -> theirs.any { key(it) == key(m) } }
    val sameTheirs = theirs.filter { t -> mine.any { key(it) == key(t) } }
    /** 같은 묶음의 맛을 느낀 것 */
    val near = mine.firstOrNull { m -> m !in same && of(m) != null && theirs.any { it !in sameTheirs && of(it) == of(m) } }
    val head = when {
        theirs.isEmpty() -> "느낀 맛을 남겼어요"
        mine.size > 1 && same.size == mine.size -> if (same.size == 3) "셋 다 같이 느꼈어요" else "둘 다 같이 느꼈어요"
        same.isNotEmpty() -> "${same.joinToString(", ")}, 같이 느꼈어요"; near != null -> "비슷한 쪽을 느꼈어요"; else -> "서로 다르게 느꼈어요"
    }
    val sub = when {
        theirs.isEmpty() -> "원두에 로스터리 노트를 적어 두면 다음에는 견줘 볼 수 있어요."
        near != null -> "$near 맛은 로스터리 노트와 같은 ${of(near)} 묶음이라 가까워요."
        same.isNotEmpty() -> "물 온도나 분쇄도를 바꾸면 다른 맛이 나올 수도 있어요."
        else -> "틀린 게 아니에요. 물과 분쇄도, 식은 정도에 따라 달라져요."
    }
}
/** 기록에 적은 맛을 많이 적은 순서로 (맛, 잔 수) */
fun oftenFelt(l: List<Record>) = l.flatMap { it.flavors.distinct() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
