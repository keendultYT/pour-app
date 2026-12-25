package com.keendult.pour.test

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Dex
import com.keendult.pour.test.data.Stamp
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.dexOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** 원두 도감 (시안: pour-guide mock/bean-dex). 기록마다 채운 칸을 백업 파일의 dex에 적어 둠 */
class DexViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    private val prefs = app.getSharedPreferences("ui", 0)
    private val lock = Mutex()
    var dex by mutableStateOf(Dex(emptyMap())); private set
    var ready by mutableStateOf(false); private set
    /** 산지(0), 가공(1), 카페(2) */
    var part by mutableStateOf(0)
    /** 열어 본 칸 */
    var at by mutableStateOf<String?>(null)
    /** 처음 만났는데 아직 안 보여 준 산지 */
    var fresh by mutableStateOf<List<String>>(emptyList()); private set
    /** 지금 새 산지 장면이 떠 있는지 */
    var born by mutableStateOf<List<String>?>(null)

    /** 도감으로 날아가는 중인 산지와 떠난 자리, 닿을 자리, 막 닿은 산지 */
    var fly by mutableStateOf<Pair<String, Rect>?>(null)
    var spot by mutableStateOf<Rect?>(null)
    var landed by mutableStateOf<String?>(null)

    private fun read(o: JSONObject): Map<String, Stamp> = o.optJSONObject("dex")?.let { d -> val m = LinkedHashMap<String, Stamp>(); for (k in d.keys()) m[k] = Stamp.of(d.optString(k)); m }.orEmpty()
    /** 기록과 원두가 바뀔 때마다. [quiet] = 백업을 불러온 참이라 알리지 않음. 처음 한 번도 알리지 않음(전에 마신 것) */
    fun see(records: List<Record>, beans: List<Bean>, quiet: Boolean) {
        viewModelScope.launch { lock.withLock {
            pour.backup.load(); val was = pour.backup.book { read(it) }; val now = dexOf(records, beans, was); val old = Dex(was); val hush = quiet || !prefs.getBoolean("dexSeed", false)
            dex = Dex(now); ready = true
            if (now != was) { val j = JSONObject(); for ((k, m) in now) j.put(k, m.text); pour.backup.edit { o -> o.put("dex", j) } }
            prefs.edit { putBoolean("dexSeed", true) }
            fresh = (fresh + if (hush || !pour.cheers) emptyList() else dex.lands.keys - old.lands.keys).filter { it in dex.lands }.distinct()
        } }
    }
    fun show() { born = fresh.ifEmpty { null } }
    fun told() { fresh = emptyList(); born = null }
    /** 도감에 넣기 */
    fun put(from: Rect) { val k = born?.firstOrNull(); told(); at = null; part = 0; spot = null; landed = null; fly = k?.let { it to from } }
}
