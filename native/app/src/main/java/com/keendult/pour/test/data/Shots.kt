package com.keendult.pour.test.data

import com.keendult.pour.test.scale.Shot
import org.json.JSONArray
import org.json.JSONObject

/** 에스프레소 기록. 핸드드립 기록과 섞이지 않게 백업 파일의 따로 둔 칸에 저장 → 백업과 복원에 같이 담김 */
private const val KEY = "espresso"

fun shotsIn(o: JSONObject): List<Shot> = (o.optJSONArray(KEY) ?: JSONArray()).let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let(Shot::from) } }.sortedByDescending { it.date }
suspend fun Backup.addShot(s: Shot) = edit { b -> val a = b.optJSONArray(KEY) ?: JSONArray(); b.put(KEY, JSONArray().apply { put(s.json()); for (i in 0 until a.length()) put(a.get(i)) }) }
suspend fun Backup.dropShot(id: String) = edit { b -> val a = b.optJSONArray(KEY) ?: JSONArray(); b.put(KEY, JSONArray((0 until a.length()).map { a.get(it) }.filter { (it as? JSONObject)?.optString("id") != id })) }
suspend fun Backup.putShot(s: Shot) = edit { b -> val a = b.optJSONArray(KEY) ?: JSONArray(); b.put(KEY, JSONArray((0 until a.length()).map { a.get(it) }.map { if ((it as? JSONObject)?.optString("id") == s.id) s.json() else it })) }
