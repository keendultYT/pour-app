package com.keendult.pour.test.ailink

import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.LEVELS
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.problem
import com.keendult.pour.test.data.recipeFrom
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** AI에게 보여 줄 것과 받을 것. 사진 · 닉네임 · 커뮤니티 · 앱 사용 로그는 내보내지 않음 */
class Desk(private val beans: () -> List<Bean>, private val records: () -> List<Record>, private val mine: () -> List<Recipe>, private val now: () -> Long = System::currentTimeMillis) {
    private fun day(t: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(t))
    private fun JSONObject.some(k: String, v: Any?) = apply { if (v != null && v != "" && !(v is JSONArray && v.length() == 0)) put(k, if (v is Double && v == Math.floor(v)) v.toLong() else v) }
    private fun num(o: JSONObject, k: String): Double? = if (o.isNull(k)) null else (o.opt(k) as? Number ?: o.optString(k).toDoubleOrNull())?.toDouble()?.takeIf { it.isFinite() } ?: throw Refuse("$k 는 숫자여야 해요")
    private fun num(o: JSONObject, k: String, r: ClosedFloatingPointRange<Double>) = num(o, k)?.also { if (it !in r) throw Refuse("$k 는 ${r.start.n()}~${r.endInclusive.n()} 사이여야 해요") }
    /** 줄바꿈과 보이지 않는 글자를 빼고 길이를 자름 */
    private fun str(o: JSONObject, k: String, max: Int) = if (o.isNull(k)) "" else o.optString(k).replace(Regex("[\\p{Cc}\\p{Cf}\\s]+"), " ").trim().take(max)
    private fun limit(a: JSONObject, first: Int, most: Int) = (num(a, "limit") ?: first.toDouble()).toInt().coerceIn(1, most)

    fun beans(a: JSONObject): JSONObject = JSONObject().put("today", day(now())).put("beans", JSONArray(beans().filter { a.optBoolean("include_finished") || it.left > 0 || it.live().isNotEmpty() }.take(200).map { b ->
        JSONObject().put("id", b.id).put("name", b.label).some("roaster", b.roaster).some("origin", b.origin).some("region", b.region).some("variety", b.variety).some("process", b.process).some("notes", b.notes)
            .some("roast_level", b.levelName).some("roast_date", b.roast?.let(::day)).put("state", b.days()).some("left_g", b.left).some("bought_g", b.total).some("price_krw", b.price)
    }))

    fun records(a: JSONObject): JSONObject {
        val bean = str(a, "bean_id", 80); val q = str(a, "query", 80); val n = limit(a, 30, 100)
        val l = records().filter { r -> (bean.isEmpty() || r.beanId == bean) && (q.isEmpty() || listOfNotNull(r.name, r.bean, r.memo).any { it.contains(q, true) }) }.sortedByDescending { it.date }
        return JSONObject().put("total", l.size).put("records", JSONArray(l.take(n).map { r ->
            JSONObject().put("id", r.id).put("date", day(r.date)).put("recipe", r.name).some("bean", r.bean).some("bean_id", r.beanId).some("dose_g", r.dose).some("water_g", r.poured).some("time_s", r.seconds.takeIf { it > 0 }).some("temp_c", r.tempC)
                .some("grinder", r.grinder).some("grind_setting", r.setting).some("rating_of_5", r.rating.takeIf { it > 0 }).some("acidity", r.acid).some("body", r.body).some("flavors", JSONArray(r.flavors)).some("tds", r.tds).some("beverage_g", r.bev)
                .some("water", r.waterName).some("memo", r.memo?.take(500))
                .some("pours", JSONArray(r.steps.map { s -> JSONObject().put("name", s.name).some("at_s", s.at).some("target_g", s.target).some("real_start_s", s.startT).some("real_g", s.endW) }))
        }))
    }

    fun recipes(a: JSONObject): JSONObject {
        val q = str(a, "query", 80); val l = mine().filter { q.isEmpty() || it.matches(q) }
        return JSONObject().put("total", l.size).put("recipes", JSONArray(l.take(limit(a, 20, 60)).map { r ->
            JSONObject().put("name", r.name).some("by", r.by).some("dripper", r.dripperText).some("dose_g", r.dose).some("water_g", r.pourWater).some("temp", r.tempText).some("grind", r.grindNote).some("ice_g", r.ice.takeIf { it > 0 }).some("end", r.end).put("own", r.own)
                .put("pours", JSONArray(r.pours.map { p -> JSONObject().put("name", p.name).some("at_s", p.at).some("total_g", p.target).some("tip", p.tip) }))
        }))
    }

    // ---------- 제안: 모양과 범위를 여기서 다 확인하고, 아는 항목만 남김 ----------
    fun checkBeans(a: JSONObject): JSONObject {
        val l = a.optJSONArray("beans") ?: throw Refuse("beans 목록이 없어요"); if (l.length() !in 1..20) throw Refuse("한 번에 1~20가지를 보내 주세요")
        return JSONObject().put("beans", JSONArray((0 until l.length()).map { i ->
            val x = l.optJSONObject(i) ?: throw Refuse("beans[$i] 모양이 달라요"); val name = str(x, "name", 80).ifEmpty { throw Refuse("beans[$i] 이름이 없어요") }
            val g = num(x, "weight_g", 10.0..10000.0) ?: throw Refuse("'$name'의 봉투 무게(weight_g)를 몰라요. 사용자에게 물어봐 주세요"); val bags = (num(x, "bags", 1.0..50.0) ?: 1.0).toInt()
            val lv = str(x, "roast_level", 10); val level = LEVELS.find { it.first == lv || it.second == lv }?.first; if (lv.isNotEmpty() && level == null) throw Refuse("roast_level 은 ${LEVELS.joinToString(", ") { it.second }} 가운데 하나예요")
            val date = str(x, "roast_date", 10).ifEmpty { null }?.let { d -> dayOf(d) ?: throw Refuse("roast_date 는 2026-01-31 모양이에요") }; if (date != null && (date > now() || date < now() - 3 * 365 * 86_400_000L)) throw Refuse("'$name'의 로스팅 날짜 ${str(x, "roast_date", 10)}가 맞지 않아요")
            JSONObject().put("name", name).put("g", g).put("bags", bags).some("price", num(x, "price_krw", 1.0..10_000_000.0)?.toInt()).some("level", level).some("roast", date)
                .apply { listOf("roaster", "origin", "region", "variety", "process").forEach { some(it, str(x, it, 60)) }; some("notes", str(x, "notes", 120)) }
        }))
    }

    fun checkRecipe(a: JSONObject): JSONObject {
        val name = str(a, "name", 60).ifEmpty { throw Refuse("name 이 없어요") }; val dose = num(a, "dose_g", 3.0..150.0) ?: throw Refuse("dose_g 가 없어요")
        val ps = a.optJSONArray("pours") ?: throw Refuse("pours 가 없어요"); if (ps.length() !in 1..20) throw Refuse("pours 는 1~20개예요")
        val lo = num(a, "end_min_s", 10.0..3600.0); val hi = num(a, "end_max_s", 10.0..3600.0); if ((lo == null) != (hi == null)) throw Refuse("end_min_s 와 end_max_s 는 같이 보내 주세요")
        val o = JSONObject().put("id", "c0").put("name", name).put("dose", dose).put("tag", "내 레시피").put("dripper", str(a, "dripper", 40)).put("temp", num(a, "temp_c", 0.0..100.0)?.let { "${it.n()}℃" }.orEmpty()).put("grindNote", str(a, "grind", 60)).put("prep", str(a, "prep", 400))
            .put("endMin", lo ?: JSONObject.NULL).put("endMax", hi ?: JSONObject.NULL)
            .put("pours", JSONArray((0 until ps.length()).map { i ->
                val p = ps.optJSONObject(i) ?: throw Refuse("pours[$i] 모양이 달라요"); val g = num(p, "total_g", 1.0..5000.0) ?: throw Refuse("pours[$i].total_g 가 없어요")
                JSONObject().put("name", str(p, "name", 20).ifEmpty { if (i == 0) "뜸" else "${i}차 푸어" }).put("target", g).put("at", num(p, "at_s", 0.0..3600.0) ?: if (i == 0) 0.0 else throw Refuse("pours[$i].at_s 가 없어요")).put("tip", str(p, "tip", 200))
            }))
        val r = recipeFrom(o) ?: throw Refuse("레시피 모양이 맞지 않아요"); r.problem()?.let { throw Refuse(it) }
        if (r.total / dose !in 3.0..40.0) throw Refuse("물이 원두의 ${(r.total / dose).n()}배예요. dose_g 와 total_g(누적)를 다시 확인해 주세요")
        val why = a.optJSONArray("reasons")?.let { w -> (0 until minOf(w.length(), 6)).map { JSONObject().put("t", w.optString(it)) }.map { str(it, "t", 200) }.filter { it.isNotEmpty() } }.orEmpty()
        if (why.isEmpty()) throw Refuse("reasons 에 왜 이렇게 골랐는지 적어 주세요")
        return JSONObject().put("recipe", o).put("why", JSONArray(why))
    }

    companion object {
        fun dayOf(s: String): Long? = if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(s)) null else try { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(s)?.time } catch (_: java.text.ParseException) { null }
    }
}

/** 제안한 원두 → 저장할 원두 */
fun Offer.beans(now: Long): List<Bean> = body.optJSONArray("beans")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty().mapIndexed { i, x ->
    val g = x.optDouble("g") * x.optInt("bags", 1)
    Bean("b" + (now + i).toString(36), x.optString("name"), x.optString("roaster"), x.optString("notes"), x.optString("origin"), x.optString("region"), x.optString("variety"), x.optString("process"),
        x.optString("level").ifEmpty { null }, if (x.has("roast")) x.optLong("roast") else null, g, g, created = now + i, price = if (x.has("price")) x.optInt("price") else null, priceG = if (x.has("price")) g else 0.0)
}
fun Offer.recipe(id: String): Recipe? = body.optJSONObject("recipe")?.let { recipeFrom(JSONObject(it.toString()).put("id", id).put("by", "AI 제안 · $who")) }
val Offer.why: List<String> get() = body.optJSONArray("why")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
