package com.keendult.pour.test

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.ailink.LinkState
import com.keendult.pour.test.ailink.Offer
import com.keendult.pour.test.ailink.beans
import kotlinx.coroutines.launch

sealed interface LinkPage {
    /** 설정의 AI 연결: 앱에서 조언 받기 · PC의 AI와 함께 보기 */
    data object Hub : LinkPage
    /** PC의 AI와 함께 보기 */
    data object Home : LinkPage
    /** AI가 보낸 제안 */
    data object Box : LinkPage
    data class One(val id: String) : LinkPage
}

/** AI 연결 화면. 서버는 앱에 하나(PourApp.link) */
class LinkViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    val link = pour.link
    var state by mutableStateOf(LinkState()); private set
    /** 제안을 저장하거나 버린 뒤 검토함에 뜨는 말 */
    var said by mutableStateOf("")
    private var shown by mutableStateOf<LinkPage?>(null)
    var page: LinkPage?
        get() = shown
        set(v) { if (v is LinkPage.Box && shown !is LinkPage.One) { said = ""; boxFrom = shown }; shown = v; link.watching = v == LinkPage.Home }
    /** 검토함을 연 화면. 뒤로 가면 거기로 */
    private var boxFrom: LinkPage? = null
    /** 추출 기록의 조언 화면이 제안을 기다리는 중이라 알림 대신 그 화면에 보여 줌 */
    var waited = false
    val awake get() = page == LinkPage.Home && state.on
    /** 연결된 PC의 AI 이름들 */
    val pals get() = state.pals.map { it.name }.distinct().joinToString(", ")

    init {
        viewModelScope.launch { link.state.collect { state = it } }
        viewModelScope.launch { pour.records.load(); pour.shelf.load() }
        pour.house.watch { pour.home = it; link.home(it) }
        link.onOffer = { o -> viewModelScope.launch { if (page == null && !waited && !pour.brewing) pour.scale.say("AI가 ${if (o.kind == "beans") "원두를" else "레시피를"} 제안했어요 · 설정에서 확인해 주세요") } }
    }
    override fun onCleared() { link.watching = false; link.onOffer = {} }
    fun visible(v: Boolean) = link.visible(v)
    fun back() { page = when (page) { is LinkPage.One -> LinkPage.Box; LinkPage.Box -> boxFrom; LinkPage.Home -> LinkPage.Hub; else -> null } }

    fun drop(o: Offer) { link.done(o, false); page = LinkPage.Box; said = "제안을 버렸어요" }
    fun keepBeans(o: Offer) { val l = o.beans(System.currentTimeMillis()); l.reversed().forEach(pour.shelf::put); link.done(o, true); page = LinkPage.Box; said = "원두를 저장했어요" }
    fun keptRecipe(o: Offer) { link.done(o, true); page = LinkPage.Box; said = "내 레시피에 저장했어요" }
}
