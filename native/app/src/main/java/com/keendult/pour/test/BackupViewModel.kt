package com.keendult.pour.test

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keendult.pour.test.data.BadBackup
import com.keendult.pour.test.data.Incoming
import com.keendult.pour.test.widget.updateWidgets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BackupViewModel(app: Application) : AndroidViewModel(app) {
    private val pour = app as PourApp
    val kept = pour.backup.kept
    /** 방금 불러왔으면 그 안의 것은 새로 해본 것으로 치지 않음 */
    var appliedAt by mutableStateOf(0L); private set
    var open by mutableStateOf(false)
    var busy by mutableStateOf(false); private set
    /** 읽은 파일. 확인을 누르면 합침 */
    var incoming by mutableStateOf<Incoming?>(null); private set

    /** 이 앱에서 고친 원두·물을 그대로 둘지 (겹칠 때만 물어봄) */
    var keepMine by mutableStateOf(true)

    init { viewModelScope.launch { pour.shelf.load(); pour.backup.load() } }

    fun fileName() = "pour-guide-backup-${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())}.json"
    fun close() { if (!busy) { open = false; incoming = null } }

    fun read(uri: Uri) = work("백업 파일을 읽지 못했어요") {
        val text = withContext(Dispatchers.IO) {
            pour.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: throw BadBackup("파일을 열지 못했어요")
        }
        keepMine = true; incoming = pour.backup.read(text)
    }

    fun apply() = work("불러오지 못했어요") {
        val n = incoming ?: return@work
        appliedAt = System.currentTimeMillis(); val fresh = pour.backup.apply(n, keepMine); appliedAt = System.currentTimeMillis()
        incoming = null; open = false
        pour.scale.say(if (fresh > 0) "기록 ${fresh}개를 새로 가져왔어요" else "모두 최신이에요 · 새 기록은 없어요")
        updateWidgets(pour)
    }

    fun write(uri: Uri) = work("백업 파일을 저장하지 못했어요") {
        val text = pour.backup.export(System.currentTimeMillis())
        withContext(Dispatchers.IO) { pour.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }
        open = false
        pour.scale.say("백업 파일을 저장했어요")
    }

    private fun work(fail: String, f: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { f() } catch (e: CancellationException) { throw e }
            catch (e: BadBackup) { pour.scale.say(e.message!!) }
            catch (_: OutOfMemoryError) { pour.scale.say("파일이 너무 커서 이 폰에서 읽지 못했어요") }
            catch (_: Exception) { pour.scale.say(fail) }
            finally { busy = false }
        }
    }
}
