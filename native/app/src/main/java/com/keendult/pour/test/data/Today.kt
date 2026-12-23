package com.keendult.pour.test.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 홈 화면 위젯이 보여 줄 것을 고름 */

/** 지금 마실 원두: 상온에 있고 한 잔은 남은 것 가운데 마시기 좋은 순 (원두 목록과 같은 순서). 모두 조금씩 남았으면 그중에서 */
fun todayBean(beans: List<Bean>): Bean? = beans.filter { it.left > 0 && it.frozenAt == null }.let { l -> l.filter { it.left >= 10 }.ifEmpty { l } }.byReady().firstOrNull()

/** 이 원두로 가장 맛있던 기록(평가 높은 것, 같으면 최근). 평가가 없으면 지난번 기록. 레시피 없이 저울로만 내린 것은 다시 내릴 수 없어 뺌 */
fun bestWay(b: Bean, all: List<Record>): Record? =
    all.filter { it.beanId == b.id && !it.fromBook && !it.demo && it.name != "저울 추출" }.maxWithOrNull(compareBy<Record> { it.rating }.thenBy { it.date })

fun nearDay(t: Long, now: Long = System.currentTimeMillis()): String = when {
    t >= today0(now) -> "오늘"; t >= today0(today0(now) - 1) -> "어제"; else -> SimpleDateFormat("M월 d일", Locale.KOREAN).format(Date(t))
}
