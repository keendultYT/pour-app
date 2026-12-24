package com.keendult.pour.test

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.Feat
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/** '해본 것': 기능마다 처음 해본 때. 백업에 같이 담김 */
class TriedViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    private val prefs = app.getSharedPreferences("ui", 0)
    var done by mutableStateOf<Map<Feat, Long>>(emptyMap()); private set
    /** 아직 알리지 않은 것 */
    var queue by mutableStateOf<List<Feat>>(emptyList()); private set
    /** 지금 떠 있는 알림 */
    var note by mutableStateOf<Feat?>(null)
    var page by mutableStateOf(false)
    /** 완주 카드 */
    var card by mutableStateOf(false); private set
    /** 첫 완주자를 찾는 중인지. 못 물어봤으면 아닌 것으로 */
    var hunt by mutableStateOf(false); private set
    val left get() = Feat.entries.filter { it !in done }
    val next get() = left.firstOrNull()
    val word get() = if (left.isEmpty()) "모두 해봤어요 · 완주 카드 보기" else "${Feat.entries.size}가지 중 ${done.size} · 다음은 ${next!!.title}"
    /** 알림에 보일 수: 뒤에 줄 선 것은 아직 안 셈 */
    fun count(f: Feat) = done.size - (queue - f).size

    init { viewModelScope.launch { pour.backup.load(); pour.backup.rev.collect { val m = pour.backup.book { o -> read(o) }; done = m + done.filterKeys { it in queue } } } }
    private fun read(o: JSONObject) = o.optJSONObject("tried")?.let { t -> Feat.entries.filter { t.optLong(it.name) > 0 }.associateWith { t.optLong(it.name) } }.orEmpty()

    /** 새로 해본 것을 적음. [quiet] = 이 기능이 생기기 전에 해본 것이나 불러온 것이라 알리지 않음 */
    suspend fun see(f: Set<Feat>, quiet: Boolean = false) {
        pour.backup.load(); val was = pour.backup.book { o -> read(o) }; val hush = quiet || !prefs.getBoolean("triedSeed", false); prefs.edit { putBoolean("triedSeed", true) }
        val new = Feat.entries.filter { it in f && it !in was && it !in done }; if (new.isEmpty()) return
        val t = System.currentTimeMillis(); done = done + new.associateWith { t }; if (!hush && pour.cheers) queue = queue + new
        pour.backup.edit { o -> val m = o.optJSONObject("tried") ?: JSONObject().also { o.put("tried", it) }; new.forEach { if (!m.has(it.name)) m.put(it.name, t) } }
    }
    fun told(f: Feat) { queue = queue - f; note = null }
    fun openCard() { note = null; card = true; viewModelScope.launch { hunt = pour.finisherOpen() } }
    fun closeCard() { card = false }
    fun picture(b: Bitmap): Uri = File(pour.cacheDir, "out").apply { mkdirs() }.let { File(it, "pour-finish.png") }.also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        .let { FileProvider.getUriForFile(pour, pour.packageName + ".files", it) }
}
