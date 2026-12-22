package com.keendult.pour.test.data

import android.content.Context
import org.json.JSONArray

/** 맛 이름과 색 (웹 FLAVORS와 같음, assets/flavors.json은 tools/recipes.js가 만듦) */
class Flavors(ctx: Context) {
    val groups: List<Pair<String, List<Pair<String, Long>>>> = JSONArray(ctx.assets.open("flavors.json").use { it.readBytes().decodeToString() }).let { a ->
        List(a.length()) { i -> val g = a.getJSONArray(i); val l = g.getJSONArray(1); g.getString(0) to List(l.length()) { j -> l.getJSONArray(j).let { it.getString(0) to (0xFF000000 or it.getString(1).drop(1).toLong(16)) } } }
    }
    val all = groups.flatMap { it.second }
    private val color = all.toMap()
    fun color(w: String) = color[w]
}
