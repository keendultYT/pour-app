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
        set(v) { if (v is LinkPage.Box && shown !is LinkPage.One) { said = ""; fromSettings = shown == null }; shown = v; link.watching = v == LinkPage.Home }
    /** 설정에서 바로 연 검토함은 뒤로 가면 닫힘 */
    private var fromSettings = false
    val awake get() = page == LinkPage.Home && state.on
    val word get() = if (!state.on) "꺼져 있어요 · PC의 AI가 기록을 읽고 제안하기" else if (state.pals.isEmpty()) "켜져 있어요 · 연결된 AI 없음" else "켜져 있어요 · " + state.pals.map { it.name }.distinct().joinToString(", ")

    init {
        viewModelScope.launch { link.state.collect { state = it } }
        viewModelScope.launch { pour.records.load(); pour.shelf.load() }
        pour.house.watch { link.home(it) }
        link.onOffer = { o -> viewModelScope.launch { if (page == null && !pour.brewing) pour.scale.say("AI가 ${if (o.kind == "beans") "원두를" else "레시피를"} 제안했어요 · 설정에서 확인해 주세요") } }
    }
    override fun onCleared() { link.watching = false; link.onOffer = {} }
    fun visible(v: Boolean) = link.visible(v)
    fun back() { page = when (page) { is LinkPage.One -> LinkPage.Box; LinkPage.Box -> if (fromSettings) null else LinkPage.Home; else -> null } }

    fun drop(o: Offer) { link.done(o, false); page = LinkPage.Box; said = "제안을 버렸어요" }
    fun keepBeans(o: Offer) { val l = o.beans(System.currentTimeMillis()); l.reversed().forEach(pour.shelf::put); link.done(o, true); page = LinkPage.Box; said = "원두 ${l.size}가지를 저장했어요" }
    fun keptRecipe(o: Offer) { link.done(o, true); page = LinkPage.Box; said = "내 레시피에 저장했어요" }
}
