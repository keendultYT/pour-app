package com.keendult.pour.test

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.Book
import com.keendult.pour.test.data.Ratio
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.bookRecord
import com.keendult.pour.test.data.toJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** 레시피 창 */
sealed interface RecipeSheet {
    data object Drippers : RecipeSheet
    data object Dose : RecipeSheet
    data object Ratio : RecipeSheet
    data object Hidden : RecipeSheet
    data class Form(val from: Recipe?, val copy: Boolean) : RecipeSheet { internal var draft: com.keendult.pour.test.ui.FormDraft? = null }
    /** 저울 화면에서 레시피 고르기 */
    data object Pick : RecipeSheet
    /** 다 내린 뒤 기록에 붙일 레시피 고르기 */
    data object Attach : RecipeSheet
    data class Spin(val pool: List<Recipe>) : RecipeSheet
}

class RecipeViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    private val backup = pour.backup
    var book by mutableStateOf(Book()); private set
    var ready by mutableStateOf(false); private set
    var sheet by mutableStateOf<RecipeSheet?>(null)
    /** 저울 화면의 레시피 고르기 자리 (창 기준) */ var pickAt: androidx.compose.ui.geometry.Rect? = null

    /** 책처럼 보는 중인 레시피 */
    var reading by mutableStateOf<Recipe?>(null)
    fun keepBook(r: Recipe, acid: String?, seconds: Double?, grinder: String, setting: String, temp: Double?, done: (String) -> Unit) {
        val x = bookRecord(r, System.currentTimeMillis(), seconds, acid).grind(grinder, setting, null).temp(temp); reading = null
        viewModelScope.launch { pour.records.add(x); done(x.id) }
    }

    // 거르기
    var search by mutableStateOf<String?>(null)
    var drip by mutableStateOf<String?>(null)
    var dose by mutableStateOf<Double?>(null)
    var tag by mutableStateOf("")
    var favOnly by mutableStateOf(false)

    init {
        viewModelScope.launch {
            val lib = withContext(Dispatchers.IO) { Book.library(app) }
            backup.rev.collect { book = backup.book { Book.from(it, lib) }; pour.recipes = book.shown.filter { !it.ratio }; ready = true }
        }
    }

    fun listed(): List<Recipe> {
        search?.takeIf { it.isNotBlank() }?.let { q -> return book.shown.filter { it.matches(q) } }
        return book.shown.filter { r -> (!favOnly || r.key in book.fav) && (drip == null || r.group == drip) && when (tag) { "" -> true; "nocomp" -> r.tag != "대회"; "mine" -> r.mine; else -> r.tag == tag } }
    }

    private fun change(f: (JSONObject) -> Unit) = viewModelScope.launch { backup.change(System.currentTimeMillis(), f) }
    private fun JSONObject.flags() = optJSONObject("flags") ?: JSONObject().also { put("flags", it) }
    private fun JSONObject.gone() = (optJSONObject("gone") ?: JSONObject().also { put("gone", it) }).let { g -> g.optJSONArray("r") ?: JSONArray().also { g.put("r", it) } }

    fun fav(r: Recipe) {
        val n = if (r.key in book.fav) book.fav - r.key else book.fav + r.key
        if (n.isEmpty()) favOnly = false
        change { it.flags().put("fav", JSONArray(n.toList())) }
    }
    fun hide(r: Recipe) { change { it.put("hidden", JSONArray((book.hidden + r.key).toList())) }; pour.scale.say("숨겼어요 · 목록 맨 아래에서 다시 볼 수 있어요") }
    fun unhide(r: Recipe) = change { it.put("hidden", JSONArray((book.hidden - r.key).toList())) }
    /** 같은 묶음 안에서 한 칸 위([by] −1)나 아래로 */
    fun beside(r: Recipe, by: Int): Recipe? { val g = book.shown.filter { it.group == r.group }; return g.getOrNull(g.indexOfFirst { it.key == r.key } + by) }
    fun move(r: Recipe, by: Int) {
        val to = beside(r, by) ?: return
        val l = book.shown.map { it.key }.toMutableList(); val a = l.indexOf(r.key); val b = l.indexOf(to.key)
        l[a] = to.key; l[b] = r.key
        change { it.put("order", JSONArray(l)) }
    }
    fun resetOrder() = change { it.put("order", JSONArray()) }
    fun ratio(r: Ratio) { if (r != book.ratio) change { it.flags().put("ratioR", r.toJson()) } }

    /** 듀얼 목표 커피액. null이면 레시피에 적힌 값으로 */
    fun coffee(r: Recipe, v: Double?) = change { o -> val f = o.flags(); val t = f.optJSONObject("cupTg") ?: JSONObject().also { f.put("cupTg", it) }; if (v == null) t.remove(r.key) else t.put(r.key, Math.round(v)) }

    /** 저장. 새로 만든 것이면 목록 맨 위 */
    fun save(r: Recipe) = change { o ->
        val a = o.optJSONArray("recipes") ?: JSONArray(); val j = r.toJson()
        val l = (0 until a.length()).map { a.get(it) }
        val i = l.indexOfFirst { (it as? JSONObject)?.optString("id") == r.id }
        o.put("recipes", JSONArray(if (i >= 0) l.toMutableList().also { it[i] = j } else listOf(j) + l))
    }
    fun delete(r: Recipe) = change { o ->
        val a = o.optJSONArray("recipes") ?: return@change
        o.put("recipes", JSONArray((0 until a.length()).map { a.get(it) }.filter { (it as? JSONObject)?.optString("id") != r.id })); o.gone().put(r.id)
    }
    fun newId() = "c${System.currentTimeMillis()}"

    /** 오늘의 레시피: 지금 거른 목록에서. 비율 레시피와 저울 둘을 쓰는 것은 뺌 */
    fun spin(dual: Boolean = false) {
        val pool = listed().filter { !it.ratio && (dual || !it.cut) }
        if (pool.size < 2) pour.scale.say(if (pool.isEmpty()) "이 조건의 레시피가 없어요" else "고를 레시피가 하나뿐이에요") else sheet = RecipeSheet.Spin(pool)
    }
}
