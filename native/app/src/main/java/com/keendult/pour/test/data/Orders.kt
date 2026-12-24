package com.keendult.pour.test.data

import org.json.JSONObject

/** 구매내역 캡처에서 읽은 상품 하나 (서버 /bean-orders). 웹 odItem 과 같은 규칙 */
data class OrderItem(
    val name: String, /** 한 봉지 g. 0이면 못 읽음 */ val g: Int, val count: Int, /** 다 합해 낸 돈. 0이면 못 읽음 */ val paid: Int,
    val roaster: String = "", val origin: String = "", val region: String = "", val variety: String = "", val process: String = "", val level: String? = null, val roast: Long? = null,
    val on: Boolean = true, /** 처음에 뺀 까닭 */ val why: String = "", /** 캡처에서 무게를 못 읽어 사용자가 골라야 함 */ val need: Boolean = false,
) {
    val total get() = g * count
    val levelName get() = LEVELS.find { it.first == level }?.second.orEmpty()
    val line get() = listOf(if (g > 0) (if (count > 1) "${g}g × $count = ${total}g" else "${g}g") else if (count > 1) "${count}개" else "", if (paid > 0) won(paid.toDouble()) else "가격 못 읽음").filter { it.isNotEmpty() }.joinToString(" · ")
}

private fun key(s: String) = s.lowercase().replace(Regex("\\s+"), "")
fun orderItem(x: JSONObject): OrderItem? {
    fun t(k: String) = if (x.isNull(k)) "" else x.optString(k).replace(Regex("[\\u0000-\\u001f]+"), " ").trim().take(80)
    fun n(k: String, r: IntRange) = if (x.isNull(k)) 0 else x.optDouble(k).takeIf { !it.isNaN() }?.let { Math.round(it).coerceIn(-1, Int.MAX_VALUE.toLong()).toInt() }?.takeIf { it in r } ?: 0
    val raw = t("name").replace(Regex("[\\s,·/]*(수량\\s*)?\\d+\\s*개$"), "").replace(Regex("\\s*(…|\\.{3})$"), "")
    val d = parseTitle(raw); val name = d.name.ifEmpty { raw }; if (name.isEmpty()) return null
    val coffee = x.optBoolean("is_coffee_beans"); val g = n("weight_g", 10..5000).takeIf { it > 0 } ?: d.weight?.takeIf { it in 10..5000 } ?: 0
    return OrderItem(
        name, g, n("quantity", 1..50).coerceAtLeast(1), n("paid_won", 1..10_000_000), t("roaster").take(40), t("origin").ifEmpty { d.origin.orEmpty() }, t("region").ifEmpty { d.region.orEmpty() },
        t("variety").ifEmpty { d.variety.orEmpty() }, t("process").ifEmpty { d.process.orEmpty() }, t("roast_level").takeIf { l -> LEVELS.any { it.first == l } } ?: d.level,
        on = coffee, why = if (coffee) "" else "원두가 아닌 것 같아서 뺐어요", need = g == 0,
    )
}
/** 겹친 상품과 이미 있는 원두는 체크를 뺀 채로 */
fun orderItems(l: List<JSONObject>, have: List<Bean>): List<OrderItem> {
    val old = have.map { key(it.name) }.toSet(); val seen = HashSet<String>()
    return l.mapNotNull(::orderItem).map { x ->
        val k = listOf(key(x.name), x.g, x.count, x.paid).joinToString("|")
        when { !x.on -> x; !seen.add(k) -> x.copy(on = false, why = "위에 같은 것이 있어서 뺐어요"); key(x.name) in old -> x.copy(on = false, why = "같은 이름의 원두가 이미 있어서 뺐어요"); else -> x }
    }
}
fun orderBeans(l: List<OrderItem>, now: Long): List<Bean> = l.filter { it.on && it.g > 0 }.let { a -> a.mapIndexed { i, x ->
    val g = x.total.toDouble()
    Bean("b" + (now + i).toString(36), x.name, x.roaster, "", x.origin, x.region, x.variety, x.process, x.level, x.roast, g, g, created = now + a.size - i, price = x.paid.takeIf { it > 0 }, priceG = if (x.paid > 0) g else 0.0)
} }
/** 로스팅 날짜를 적어야 하는 원두 */
fun List<Bean>.undated() = filter { it.roast == null && (it.left > 0 || it.live().isNotEmpty()) }
