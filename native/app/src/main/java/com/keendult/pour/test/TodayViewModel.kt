package com.keendult.pour.test

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.Cards
import com.keendult.pour.test.data.dayKey
import kotlinx.coroutines.launch
import org.json.JSONObject

/** 처음 쓰는 날의 안내와 오늘의 한 장 (시안: pour-guide mock/today-card) */
class TodayViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    private val prefs = app.getSharedPreferences("today", 0)
    var now by mutableLongStateOf(System.currentTimeMillis())
    var cards by mutableStateOf(Cards(emptyMap())); private set
    /** 백업 파일에 적기 전인 것 */
    private var fresh: Pair<String, Int>? = null
    /** 오늘의 한 장이 열려 있는지 */
    var open by mutableStateOf(false)
    /** 오늘 고른 답 */
    var pick by mutableStateOf<Int?>(null)

    /** 열려 있는 안내. 설정에서 보는 안내는 [ShelfViewModel]이 따로 띄움 */
    var guide by mutableStateOf<Guide?>(null)
    /** '이제 저울을 켜 주세요' */
    var power by mutableStateOf(false)
    var sawScale by mutableStateOf(prefs.getBoolean("scale", false)); private set
    var sawBook by mutableStateOf(prefs.getBoolean("book", false)); private set
    fun saw(g: Guide) { if (g == Guide.SCALE) { sawScale = true; prefs.edit { putBoolean("scale", true) } } else { sawBook = true; prefs.edit { putBoolean("book", true) } } }

    /** 저울 없이 쓰기로 한 사람은 책으로 보는 안내부터 */
    val noScale get() = getApplication<PourApp>().getSharedPreferences("ui", 0).getBoolean("bookFirst", false)

    /** 빨려 들어갈 자리: 설정 톱니와 레시피북 맨 위 카드 */
    var gear by mutableStateOf<Rect?>(null); var top by mutableStateOf<Rect?>(null)
    /** 톱니가 꿀꺽한 횟수, 카드가 부르는 횟수 */
    var gulp by mutableIntStateOf(0); var call by mutableIntStateOf(0)

    init { viewModelScope.launch { pour.backup.load(); pour.backup.rev.collect { cards = Cards(pour.backup.book { o -> read(o) } + listOfNotNull(fresh)) } } }
    private fun read(o: JSONObject) = o.optJSONObject("daily")?.let { d -> d.keys().asSequence().associateWith { d.optInt(it) } }.orEmpty()
    /** 화면을 다시 볼 때마다: 날이 바뀌었으면 새 카드 */
    fun look(t: Long = System.currentTimeMillis()) { if (dayKey(t) != dayKey(now)) { pick = null; open = false }; now = t }
    fun show() { pick = cards.got[dayKey(now)]; open = true }
    /** 오늘 카드를 모음 */
    fun collect() {
        val p = pick ?: return; val d = dayKey(now); open = false; if (cards.has(now)) return
        fresh = d to p; cards = Cards(cards.got + (d to p))
        viewModelScope.launch { pour.backup.edit { o -> (o.optJSONObject("daily") ?: JSONObject().also { o.put("daily", it) }).put(d, p) }; if (fresh?.first == d) fresh = null }
    }
}
