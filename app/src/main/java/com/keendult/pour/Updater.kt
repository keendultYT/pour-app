package com.keendult.pour

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** 자동 업데이트: 베타 사이트의 app/version.json을 읽어 새 버전이 있으면 받아서 설치 화면을 띄움.
 *  version.json = {"phone":{code,name,url,sha256,size,notes}, "watch":{…}} · url은 version.json 기준 상대 주소도 됨 */
class Updater(private val act: Activity, private val key: String) {
    data class Info(val code: Long, val name: String, val url: String, val sha: String, val size: Long, val notes: String)

    private val ui = Handler(Looper.getMainLooper())
    private val prefs = act.getSharedPreferences("upd", Context.MODE_PRIVATE)
    var last: Info? = null             // 0.11 '다시 받기'용
    var pending: Info? = null          // '설치 허용' 설정에서 돌아오면 이어 받기

    fun myCode(): Long = try {
        val p = act.packageManager.getPackageInfo(act.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()
    } catch (_: Exception) { 0 }

    /** 마지막 확인이 서버에 닿았는지 (cb(null)이 "최신"인지 "실패"인지 가르기) */
    var lastOk = false

    /** 새 버전이 있으면 cb(Info), 없거나 실패면 cb(null). force=false면 1분에 한 번만 (앱 열 때마다) */
    fun check(force: Boolean, cb: (Info?) -> Unit) {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("at", 0) < 60_000L) { ui.post { cb(null) }; return }
        lastOk = false
        Thread {
            var res: Info? = null
            try {
                val c = URL("$VERSION_URL?t=${now / 60000}").openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000; c.useCaches = false
                val txt = c.inputStream.bufferedReader().use { it.readText() }
                val o = JSONObject(txt).optJSONObject(key)
                if (o != null) {
                    val i = Info(o.optLong("code"), o.optString("name"), URL(URL(VERSION_URL), o.optString("url")).toString(),
                        o.optString("sha256"), o.optLong("size"), o.optString("notes"))
                    if (i.code > myCode()) res = i
                }
                prefs.edit().putLong("at", now).apply()
                lastOk = true
            } catch (_: Exception) {}
            ui.post { cb(res) }
        }.start()
    }

    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || act.packageManager.canRequestPackageInstalls()

    /** '이 앱에서 설치 허용' 설정 화면 */
    fun askPermission(i: Info) {
        pending = i
        try { act.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${act.packageName}"))) }
        catch (_: Exception) { try { act.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } catch (_: Exception) {} }
    }

    /** 받기 → 확인 → 설치 화면. progress(0~100), done(오류 글자 또는 null) */
    fun download(i: Info, progress: (Int) -> Unit, done: (String?) -> Unit) {
        last = i
        Thread {
            val f = File(act.cacheDir, "update-$key.apk")
            var err: String? = null
            try {
                val c = URL(i.url).openConnection() as HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 20000
                val total = if (i.size > 0) i.size else c.contentLengthLong
                val md = MessageDigest.getInstance("SHA-256")
                var got = 0L; var last = -1
                c.inputStream.use { inp -> f.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n); md.update(buf, 0, n); got += n
                        val p = if (total > 0) (got * 100 / total).toInt() else 0
                        if (p != last) { last = p; ui.post { progress(p) } } }
                } }
                val hex = md.digest().joinToString("") { "%02x".format(it) }
                if (i.sha.isNotEmpty() && !hex.equals(i.sha, true)) err = "받은 파일이 달라요 · 다시 시도해 주세요"
                else try { install(f) } catch (e: SecurityException) { err = BLOCKED }
            } catch (e: Exception) { err = "받지 못했어요 (${e.javaClass.simpleName})" }
            ui.post { done(err) }
        }.start()
    }

    private fun install(f: File) {
        val pi = act.packageManager.packageInstaller
        val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        p.setAppPackageName(act.packageName)
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = pi.createSession(p)
        pi.openSession(id).use { s ->
            s.openWrite("app.apk", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val intent = Intent(act, UpdateReceiver::class.java).setPackage(act.packageName)
            s.commit(PendingIntent.getBroadcast(act, id, intent, flags).intentSender)
        }
    }

    companion object {
        const val VERSION_URL = "https://beta.keendult.com/app/version.json"
        const val BLOCKED = "__blocked"
    }
}

/** 설치 결과: 사용자 확인이 필요하면 시스템 설치 화면을 띄움 */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, it: Intent) {
        when (it.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val a = it.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                a.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); try { ctx.startActivity(a) } catch (_: Exception) {}
            }
            PackageInstaller.STATUS_SUCCESS -> {}
            PackageInstaller.STATUS_FAILURE_ABORTED -> android.widget.Toast.makeText(ctx, "설치를 마치지 못했어요 · 자동 차단이 켜져 있으면 보안 설정에서 잠시 꺼 주세요", android.widget.Toast.LENGTH_LONG).show()
            else -> {   // 0.11 막힘·실패: 앱이 열려 있으면 안내 창, 아니면 토스트
                val m = it.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
                MainActivity.cur?.installBlocked(m)
                    ?: android.widget.Toast.makeText(ctx, "설치하지 못했어요 · 보안 설정의 자동 차단을 꺼 주세요 · $m", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
}
