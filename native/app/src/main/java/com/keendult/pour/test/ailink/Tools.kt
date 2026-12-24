package com.keendult.pour.test.ailink

import org.json.JSONArray
import org.json.JSONObject

/** AI에게 알려 주는 도구 목록. 읽기 셋과 제안 둘이 전부 */
internal object Tools {
    private const val S = "string"; private const val N = "number"
    private fun p(type: String, d: String) = JSONObject().put("type", type).put("description", d)
    private fun obj(need: List<String>, vararg f: Pair<String, JSONObject>) = JSONObject().put("type", "object").put("properties", JSONObject().apply { f.forEach { put(it.first, it.second) } }).put("required", JSONArray(need)).put("additionalProperties", false)
    private fun list(of: JSONObject, max: Int, d: String) = JSONObject().put("type", "array").put("minItems", 1).put("maxItems", max).put("items", of).put("description", d)
    private fun tool(name: String, title: String, d: String, s: JSONObject, read: Boolean) = JSONObject().put("name", name).put("title", title).put("description", d).put("inputSchema", s)
        .put("annotations", JSONObject().put("title", title).put("readOnlyHint", read).put("destructiveHint", false).put("idempotentHint", read).put("openWorldHint", false))

    val list: JSONArray = JSONArray(listOf(
        tool("list_beans", "원두 보기", "Read the user's coffee beans: name, roaster, origin, process, roast level and date, grams left, price.", obj(emptyList(), "include_finished" to p("boolean", "Also list beans that are used up")), true),
        tool("list_records", "추출 기록 보기", "Read brew records, newest first: bean, dose, water, time, temperature, grinder setting, rating, taste, planned and real pours.",
            obj(emptyList(), "bean_id" to p(S, "Only this bean (id from list_beans)"), "query" to p(S, "Words in the recipe name, bean name or memo"), "limit" to p("integer", "1-100, default 30")), true),
        tool("list_recipes", "레시피 보기", "Read recipes in the user's recipe book. own=true are the user's own.", obj(emptyList(), "query" to p(S, "Name, person or dripper"), "limit" to p("integer", "1-60, default 20")), true),
        tool("propose_beans", "원두 제안", "Send new beans to the review box on the phone. The user must save them there. Check list_beans first to avoid duplicates.",
            obj(listOf("beans"), "beans" to list(obj(listOf("name", "weight_g"), "name" to p(S, "Product name of the coffee"), "weight_g" to p(N, "Grams in one bag"), "bags" to p("integer", "Number of bags, default 1"), "price_krw" to p(N, "Total paid for all bags, in won"),
                "roaster" to p(S, "Roastery"), "origin" to p(S, "Country"), "region" to p(S, "Region"), "variety" to p(S, "Variety"), "process" to p(S, "Process"), "notes" to p(S, "Cup notes"),
                "roast_level" to p(S, "Only if stated").put("enum", JSONArray(com.keendult.pour.test.data.LEVELS.map { it.second })), "roast_date" to p(S, "YYYY-MM-DD, only if the roast date itself is stated")), 20, "Coffee beans only")), false),
        tool("propose_recipe", "레시피 제안", "Send one hand-drip recipe to the review box on the phone, with reasons drawn from the user's records.",
            obj(listOf("name", "dose_g", "pours", "reasons"), "name" to p(S, "Recipe name"), "dose_g" to p(N, "Coffee in grams"), "temp_c" to p(N, "Water temperature"), "grind" to p(S, "Grinder and setting, e.g. C40 24클릭"), "dripper" to p(S, "Dripper"), "prep" to p(S, "What to prepare"),
                "end_min_s" to p(N, "Drawdown ends, earliest (seconds)"), "end_max_s" to p(N, "Drawdown ends, latest (seconds)"),
                "pours" to list(obj(listOf("at_s", "total_g"), "name" to p(S, "e.g. 뜸, 1차 푸어"), "at_s" to p(N, "Start time in seconds"), "total_g" to p(N, "Cumulative water on the scale when this pour ends"), "tip" to p(S, "How to pour")), 20, "In order; total_g must increase"),
                "reasons" to list(p(S, "One short sentence"), 6, "Why these numbers, from the user's records; say when it is a guess")), false),
    ))
}
