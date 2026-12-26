package com.keendult.pour.test.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 로스터리가 이 원두에 권한 레시피. 모르는 칸은 비워 둠.
 * [pic] = 이 폰에만 있는 원본 사진의 이름(파일은 filesDir/cards). 숫자와 링크는 원두와 함께 백업됨. [pours] = 시작 시각(없으면 물이 빠지면)과 그때까지 부은 g
 */
data class RoastCard(
    val url: String = "", val pic: String = "", val dose: Double? = null, val water: Double? = null, val temp: String = "", val grind: String = "", val drip: String = "",
    val end: Double? = null, /** 끝나는 시간이 2:00~3:00처럼 범위일 때 뒤쪽 */ val till: Double? = null, val pours: List<Pair<Double?, Double>> = emptyList(),
) {
    val total get() = pours.lastOrNull()?.second ?: water
    val empty get() = url.isEmpty() && pic.isEmpty() && !numbers
    /** 숫자를 하나라도 적었는지 */
    val numbers get() = dose != null || water != null || temp.isNotEmpty() || grind.isNotEmpty() || drip.isNotEmpty() || end != null || pours.isNotEmpty()
    /** 2:40 또는 2:00~3:00 */
    val ends get() = end?.let { clock(it) + till?.let { b -> "~" + clock(b) }.orEmpty() }.orEmpty()
    val host get() = url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.")
    /** 15g · 240g · 93℃ */
    val line get() = listOfNotNull(dose?.let { "원두 ${it.n()}g" }, total?.let { "물 ${it.n()}g" }, temp.ifEmpty { null }).joinToString(" · ")

    /** 저울이 따라갈 수 있는 레시피로. 원두 양이나 붓는 순서가 없으면 null */
    fun recipe(b: Bean): Recipe? {
        val d = dose ?: return null; if (pours.isEmpty()) return null
        return Recipe(
            "roast:${b.id}", nameOf(b), b.roaster.ifEmpty { "로스터리" } + " 권장", "로스터리", drip.ifEmpty { "드리퍼 미기재" }, d, temp.ifEmpty { "온도 미기재" },
            if (grind.isEmpty()) "" else "분쇄도 $grind", "", end, till ?: end, pours.mapIndexed { i, (t, g) -> Pour(if (i == 0) "뜸" else "${i + 1}차", g, if (i == 0) 0.0 else t) },
        ).takeIf { it.problem() == null }
    }
    fun json(): JSONObject = JSONObject().apply {
        if (url.isNotEmpty()) put("url", url); if (pic.isNotEmpty()) put("pic", pic); dose?.let { put("dose", it) }; water?.let { put("water", it) }; if (temp.isNotEmpty()) put("temp", temp); if (grind.isNotEmpty()) put("grind", grind); if (drip.isNotEmpty()) put("drip", drip); end?.let { put("end", it) }; till?.let { put("till", it) }
        if (pours.isNotEmpty()) put("pours", JSONArray().apply { pours.forEach { (t, g) -> put(JSONObject().put("g", g).apply { t?.let { put("at", it) } }) } })
    }
    companion object {
        fun nameOf(b: Bean) = "로스터리 권장 · ${b.label}"
        fun from(o: JSONObject?): RoastCard? {
            if (o == null) return null
            fun num(x: JSONObject, k: String) = if (x.isNull(k)) null else x.optDouble(k).takeIf { it.isFinite() && it >= 0 }
            val a = o.optJSONArray("pours") ?: JSONArray()
            return RoastCard(webUrl(o.optString("url")).orEmpty(), o.optString("pic").takeIf { it.matches(Regex("[a-z0-9]{1,24}")) }.orEmpty(), num(o, "dose"), num(o, "water"), o.optString("temp"), o.optString("grind"), o.optString("drip"), num(o, "end"), num(o, "till")?.takeIf { it > (num(o, "end") ?: it) },
                (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { x -> num(x, "g")?.let { num(x, "at") to it } } }).takeIf { !it.empty }
        }
    }
}

/** 붙여 넣은 글에서 웹 주소만. 앱이 여는 것은 http와 https뿐 */
fun webUrl(s: String): String? {
    Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE).find(s)?.let { return it.value.takeIf { u -> u.substringAfter("://").substringBefore('/').contains('.') } }
    return s.trim().takeIf { it.matches(Regex("[A-Za-z0-9가-힣-]+(\\.[A-Za-z0-9가-힣-]+)+([/?#]\\S*)?")) }?.let { "https://$it" }
}
/** 같은 원두를 전에 등록할 때 넣어 둔 레시피. 이름이 같고, 로스터리는 같거나 한쪽이 비어 있을 때 */
fun lastCard(beans: List<Bean>, name: String, roaster: String, except: String? = null): RoastCard? = beans.filter { it.id != except && it.card != null && it.sameAs(name, roaster) }.maxByOrNull { it.created }?.card
