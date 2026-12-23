package com.keendult.pour.test.scale

import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.recipeFrom
import com.keendult.pour.test.data.toJson
import org.json.JSONArray
import org.json.JSONObject

/** 앱이 멈춰 재지 못한 구간 (초). 그래프는 점선, 점수는 매기지 않음 */
data class Gap(val from: Double, val to: Double)

/** 이 시간(초)보다 오래 숨이 끊겼으면 재지 못한 것으로 봄 */
internal const val LOST = 5.0

// ---------- 내리던 것을 파일에 적고 되살리는 데 쓰는 것 ----------
internal fun List<Sample>.pack() = joinToString(";") { "${Math.round(it.t * 100) / 100.0},${Math.round(it.w * 100) / 100.0}" }
internal fun String.unpack(): List<Sample> = split(';').mapNotNull { p -> p.split(',').takeIf { it.size == 2 }?.let { (a, b) -> Sample(a.toDoubleOrNull() ?: return@mapNotNull null, b.toDoubleOrNull() ?: return@mapNotNull null) } }
internal fun List<Gap>.gapsJson() = JSONArray().also { a -> forEach { a.put(JSONArray().put(Math.round(it.from * 10) / 10.0).put(Math.round(it.to * 10) / 10.0)) } }
internal fun JSONArray?.gaps(): List<Gap> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONArray(it) }.filter { it.length() > 1 }.map { Gap(it.optDouble(0), it.optDouble(1)) }
internal fun JSONObject.n(k: String) = if (isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }
internal fun JSONObject.opt(k: String, v: Double?) = apply { if (v != null && v.isFinite()) put(k, v) }

/** 원래 양까지 그대로 (내 레시피 저장 모양에는 원래 양이 없음) */
fun Recipe.kept(): JSONObject = JSONObject().put("r", toJson()).put("tag", tag).put("ratio", ratio).put("baseDose", baseDose).put("baseTotal", baseTotal)
fun keptRecipe(o: JSONObject?): Recipe? = o?.optJSONObject("r")?.let(::recipeFrom)?.let { it.copy(tag = o.optString("tag"), ratio = o.optBoolean("ratio"), baseDose = o.n("baseDose") ?: it.dose, baseTotal = o.n("baseTotal") ?: it.total) }
