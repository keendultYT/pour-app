package com.keendult.pour.test.label

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job as Work
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun Bitmap.raster(): Raster { val px = IntArray(width * height); getPixels(px, 0, width, 0, 0, width, height); return Raster(width, height, BooleanArray(px.size) { Color.red(px[it]) < 128 }) }

/** 인쇄 창의 상태: 프린터 고르기 → 연결 → 뽑기 → 멈춤 · 끝 */
class Desk(private val radio: Radio, private val prefs: SharedPreferences, private val scope: CoroutineScope, private val say: (String) -> Unit) {
    enum class At { PICK, READY, RUN, STOP, DONE }

    var at by mutableStateOf(At.PICK); private set
    var near by mutableStateOf<List<Near>>(emptyList()); private set
    var mine by mutableStateOf(prefs.getString("address", null)?.let { Near(it, prefs.getString("name", null).orEmpty()) }); private set
    var printer by mutableStateOf<Printer?>(null); private set
    var linking by mutableStateOf(false); private set
    /** 연결이 안 된 까닭 */
    var trouble by mutableStateOf(""); private set
    var done by mutableIntStateOf(0); private set
    var total by mutableIntStateOf(0); private set
    var why by mutableStateOf(""); private set
    /** 좁은 프린터에 끼운 라벨의 높이(mm) */
    var slim by mutableIntStateOf(prefs.getInt("slim", 15)); private set
    var dark by mutableIntStateOf(3); private set
    /** 창이 열려 있음. 닫혀 있을 때 끝나면 알림으로 */
    private var shown = false
    private var bot: Niimbot? = null
    private var link: Work? = null
    private var work: Work? = null
    private var art: suspend (Int) -> Bitmap? = { null }

    val name get() = printer?.model?.label ?: mine?.name?.substringBefore('-')?.replace('_', ' ')?.trim()?.ifEmpty { null } ?: "님봇"
    val narrow get() = printer?.slim == true
    val radioOn get() = radio.on

    fun open() {
        shown = true
        if (at == At.RUN) return
        done = 0; val m = mine
        if (m == null) pick() else { at = At.READY; if (printer == null && !linking) connect(m) }
    }
    fun pick() {
        if (at == At.RUN) return
        at = At.PICK; near = emptyList(); link?.cancel(); linking = false; trouble = ""
        radio.look({ n -> if (near.none { it.address == n.address }) near = near + n }, { trouble = it })
    }
    fun connect(n: Near) {
        radio.stop(); link?.cancel(); drop(); mine = n; at = At.READY; linking = true; trouble = ""
        link = scope.launch {
            try {
                val b = Niimbot(radio.open(n.address) ?: throw PrintFail("연결하지 못했어요. 프린터가 켜져 있는지 봐 주세요")); val p = b.hello()
                val m = p.model ?: throw PrintFail("아직 모르는 님봇이에요 (번호 ${p.id})")
                bot = b; printer = p; dark = prefs.getInt("dark:${m.name}", m.dark); prefs.edit { putString("address", n.address); putString("name", n.name) }
            } catch (e: PrintFail) { drop(); trouble = e.message.orEmpty() }
            linking = false
        }
    }
    fun darker(d: Int) { val m = printer?.model ?: return; dark = (dark + d).coerceIn(1, m.darkMax); prefs.edit { putInt("dark:${m.name}", dark) } }
    fun label(mm: Int) { slim = mm; prefs.edit { putInt("slim", mm) } }

    /** [draw] = 몇 번째 라벨을 프린터 해상도로 그림 */
    fun print(n: Int, draw: suspend (Int) -> Bitmap?) { art = draw; total = n; done = 0; go() }
    /** 멈춘 뒤 남은 것만 */
    fun rest() { if (bot == null) mine?.let { m -> connect(m); link?.invokeOnCompletion { scope.launch { if (printer != null) go() } } } else go() }
    private fun go() {
        val b = bot ?: return; val p = printer ?: return; if (at == At.RUN || total < 1) return
        at = At.RUN; why = ""; val from = done; val old = work
        work = scope.launch {
            old?.join()   // 멈춘 인쇄가 마무리 신호를 보내는 중이면 기다림
            try {
                val pages = (from until total).map { i -> art(i)?.let { withContext(Dispatchers.Default) { it.raster() } } ?: throw PrintFail("라벨을 그리지 못했어요") }
                b.print(p, pages, dark) { done = from + it }
                at = At.DONE; if (!shown) say("라벨 ${total}장을 뽑았어요")
            } catch (e: CancellationException) { throw e } catch (e: PrintFail) {
                why = e.message.orEmpty(); at = At.STOP; if (why == Niimbot.LOST) drop(); if (!shown) say("라벨 인쇄가 멈췄어요 · $why")
            }
            if (!shown) { delay(300); if (!shown) drop() }
        }
    }
    fun stop() { work?.cancel(); at = At.READY; done = 0 }
    /** 창을 닫음. 뽑는 중이면 끝까지 뽑고 끊음 */
    fun close() { shown = false; radio.stop(); if (at != At.RUN) { link?.cancel(); linking = false; drop() } }
    private fun drop() { bot = null; printer = null; radio.close() }
}
