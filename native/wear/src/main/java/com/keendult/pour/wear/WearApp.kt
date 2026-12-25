package com.keendult.pour.wear

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.scale.keptRecipe
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import com.keendult.pour.test.data.Book
import com.keendult.pour.test.data.Records
import com.keendult.pour.test.scale.ScaleLink

/** 더블블룸 워치 앱. 저울 연결 · 추출 안내 · 레시피 · 기록은 폰 앱과 같은 코드(core)를 씀 */
open class WearApp : Application() {
    val scale by lazy { ScaleLink(this) }
    val records by lazy { Records(this) }
    private val lib by lazy { Book.library(this) }
    private val mineFile by lazy { File(filesDir, "mine.json") }
    /** 폰에서 받은 내 레시피와 그 묶음의 이름표 */
    private var mine by mutableStateOf<Pair<String, List<Recipe>>?>(null)
    private fun mine() = mine ?: read().also { mine = it }
    private fun read() = try { if (!mineFile.exists()) "" to emptyList() else of(JSONObject(mineFile.readText())) } catch (_: Exception) { "" to emptyList() }
    private fun of(o: JSONObject): Pair<String, List<Recipe>> { val a = o.optJSONArray("l") ?: JSONArray(); return o.optString("key") to (0 until a.length()).mapNotNull { keptRecipe(a.optJSONObject(it)) } }
    val mineKey get() = mine().first
    val own get() = mine().second
    fun keepMine(o: JSONObject) { mine = of(o); try { mineFile.writeText(o.toString()) } catch (_: Exception) {} }
    val book get() = Book(lib, own)
    val buzz by lazy { Buzz(this) }
    val phone by lazy { PhoneLink(this) }
    /** 지금 내리는 중인 것 (알림에 보일 말). null이면 알림 없음 */
    var now: String? = null
}
