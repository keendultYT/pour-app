package com.keendult.pour

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.view.WindowManager
import android.webkit.*
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var ble: Ble
    private lateinit var upd: Updater
    private var reply: JavaScriptReplyProxy? = null
    private var splash: SplashView? = null
    private var fileCb: ValueCallback<Array<Uri>>? = null
    private var camUri: Uri? = null
    private val permWait = ArrayList<(Boolean) -> Unit>()
    private var geoWait: Pair<String, GeolocationPermissions.Callback>? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        cur = this
        window.statusBarColor = 0xff0b0d10.toInt()
        window.navigationBarColor = 0xff0b0d10.toInt()
        WebView.setWebContentsDebuggingEnabled(true)
        web = WebView(this)
        val root = android.widget.FrameLayout(this)
        root.addView(web)
        if (saved == null) {   // 0.12 앱 시작 화면 (페이지가 뜰 때까지 덮음)
            val sp = SplashView(this) { splash?.let { v -> (v.parent as? android.view.ViewGroup)?.removeView(v) }; splash = null }
            splash = sp; root.addView(sp)
        }
        setContentView(root)
        web.setBackgroundColor(0xff0b0d10.toInt())
        ble = Ble(this)
        upd = Updater(this, "phone")

        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION") databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            setGeolocationEnabled(true)
            val v = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
            userAgentString = "$userAgentString PourApp/$v"
        }

        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) ||
            !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            toast("Android System WebView를 업데이트해 주세요 · 저울 연결이 안 돼요")
        } else {
            WebViewCompat.addWebMessageListener(web, "PourNative", ORIGINS) { _, msg, _, isMain, proxy ->
                if (isMain) { reply = proxy; onMessage(msg) }
            }
            val js = assets.open("bridge.js").bufferedReader().use { it.readText() }
            WebViewCompat.addDocumentStartJavaScript(web, js, ORIGINS)
        }

        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView, url: String) { splash?.let { sp -> v.postDelayed({ sp.done() }, 150) } }
            override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                val u = req.url
                if ((u.scheme == "https" || u.scheme == "http") && u.host in HOSTS) return false
                openOutside(u); return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean =
                chooseFile(cb, p)

            override fun onGeolocationPermissionsShowPrompt(origin: String, cb: GeolocationPermissions.Callback) {
                if (Uri.parse(origin).host !in HOSTS) { cb.invoke(origin, false, false); return }
                if (has(Manifest.permission.ACCESS_COARSE_LOCATION)) cb.invoke(origin, true, false)
                else {
                    geoWait = origin to cb
                    requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_GEO)
                }
            }
        }
        web.setDownloadListener { url, _, cd, mime, _ ->
            if (url.startsWith("http")) openOutside(Uri.parse(url)) else toast("이 파일은 받을 수 없어요")
        }

        withBlePerms { }
        if (saved != null) web.restoreState(saved) else web.loadUrl(intent?.data?.takeIf { it.host in HOSTS }?.toString() ?: START_URL)
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); web.saveState(out) }
    override fun onResume() { super.onResume(); web.onResume(); ble.resume(); resumed = true; upd.pending?.let { if (upd.canInstall()) { upd.pending = null; getUpdate(it) } } ?: web.postDelayed({ upd.check(false) { it?.let { i -> offered = i.code; offerUpdate(i) } } }, 2500); send(JSONObject().put("ev", "vis").put("v", true)); web.removeCallbacks(tickUpd); web.postDelayed(tickUpd, 600_000L) }
    /** 0.9: 켜 둔 채로도 10분마다 확인 · 추출 중(웹 __pourBusy)이면 다음 번에 · 이번에 이미 물어본 버전은 다시 안 띄움 */
    private var offered = 0L
    private val tickUpd: Runnable = object : Runnable { override fun run() {
        if (!resumed) return
        web.postDelayed(this, 600_000L)
        web.evaluateJavascript("(window.__pourBusy&&window.__pourBusy())?1:0") { v ->
            if (v == "1") return@evaluateJavascript
            upd.check(false) { i -> if (i != null && i.code != offered && resumed) { offered = i.code; offerUpdate(i) } }
        }
    } }
    override fun onPause() { resumed = false; web.removeCallbacks(tickUpd); send(JSONObject().put("ev", "vis").put("v", false)); web.onPause(); ble.pause(); super.onPause() }
    var resumed = false
    override fun onDestroy() { if (cur === this) cur = null; ble.closeAll(); web.destroy(); super.onDestroy() }

    @Deprecated("뒤로가기는 웹 화면 기록을 따름")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    // ---------- 웹 ↔ 앱 메시지 ----------
    private fun onMessage(msg: WebMessageCompat) {
        val j = try { JSONObject(msg.data ?: return) } catch (_: Exception) { return }
        val id = j.optInt("id")
        val m = j.optString("m")
        val a = j.optJSONObject("a") ?: JSONObject()
        try {
            if (ble.handle(id, m, a)) return
            when (m) {
                "hello" -> { ok(id); if (!resumed) send(JSONObject().put("ev", "vis").put("v", false)) }
                "keep" -> {
                    if (a.optBoolean("on")) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    ok(id)
                }
                "save" -> { saveDownload(a.getString("name"), a.optString("mime"), Base64.decode(a.getString("b"), Base64.DEFAULT)); ok(id) }
                "share" -> { share(a); ok(id) }
                "gd" -> gdAuth(id, a.optBoolean("ui", true))
                "ver" -> ok(id, try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" })
                "upd" -> upd.check(true) { i -> if (i != null) { offered = i.code; offerUpdate(i); ok(id, "new") } else ok(id, if (upd.lastOk) "latest" else "fail") }
                else -> fail(id, "NotSupportedError", "모르는 요청 $m")
            }
        } catch (e: Exception) {
            fail(id, "NetworkError", e.message ?: e.toString())
        }
    }

    fun send(o: JSONObject) {
        runOnUiThread { try { reply?.postMessage(o.toString()) } catch (_: Exception) {} }
    }
    fun ok(id: Int, v: Any? = null) = send(JSONObject().put("id", id).put("ok", true).put("v", v ?: JSONObject.NULL))
    fun fail(id: Int, name: String, msg: String) = send(JSONObject().put("id", id).put("ok", false).put("e", name).put("msg", msg))

    // ---------- 권한 ----------
    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    private val blePerms: Array<String>
        get() = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun withBlePerms(f: (Boolean) -> Unit) {
        if (blePerms.all { has(it) }) { f(true); return }
        permWait.add(f)
        if (permWait.size == 1) requestPermissions(blePerms, REQ_BLE)
    }

    fun askBtOn() {
        try { startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } catch (_: Exception) {}
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        val granted = res.isNotEmpty() && res.all { it == PackageManager.PERMISSION_GRANTED }
        when (code) {
            REQ_BLE -> {
                val l = ArrayList(permWait); permWait.clear(); l.forEach { it(granted) }
                if (!granted) toast("블루투스 권한이 있어야 저울에 연결돼요")
            }
            REQ_GEO -> geoWait?.let { (o, cb) -> cb.invoke(o, granted, false) }.also { geoWait = null }
        }
    }

    // ---------- 파일 고르기 · 사진 찍기 ----------
    private fun chooseFile(cb: ValueCallback<Array<Uri>>, p: WebChromeClient.FileChooserParams): Boolean {
        fileCb?.onReceiveValue(null)
        fileCb = cb
        camUri = null
        val image = p.acceptTypes.any { it.startsWith("image") }
        val it = if (p.isCaptureEnabled && image) {
            val dir = File(cacheDir, "cam").apply { mkdirs() }
            val f = File(dir, "photo_${System.currentTimeMillis()}.jpg")
            camUri = FileProvider.getUriForFile(this, "$packageName.files", f)
            Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, camUri)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else p.createIntent()
        return try { startActivityForResult(it, REQ_FILE); true } catch (_: ActivityNotFoundException) {
            fileCb = null; camUri = null; cb.onReceiveValue(null); toast("파일을 열 앱이 없어요"); true
        }
    }

    @Deprecated("간단한 파일 고르기")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(code, result, data)
        if (code == REQ_GD) { gdResult(result, data); return }
        if (code != REQ_FILE) return
        val cb = fileCb ?: return
        fileCb = null
        val cam = camUri; camUri = null
        if (cam != null) cb.onReceiveValue(if (result == RESULT_OK) arrayOf(cam) else null)
        else cb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data))
    }

    // ---------- 0.13 구글 드라이브 권한 (웹 GDB가 씀) ----------
    private var gdWait = 0
    private fun gdAuth(id: Int, ui: Boolean) {
        val req = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(GD_SCOPE))).build()
        Identity.getAuthorizationClient(this).authorize(req)
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) {
                    if (!ui) { fail(id, "NeedUi", "로그인 창이 필요해요"); return@addOnSuccessListener }
                    if (gdWait != 0) fail(gdWait, "AuthError", "cancel")
                    gdWait = id
                    try { startIntentSenderForResult(pi.intentSender, REQ_GD, null, 0, 0, 0) }
                    catch (e: Exception) { gdWait = 0; fail(id, "AuthError", e.message ?: e.toString()) }
                } else if (r.accessToken != null) ok(id, JSONObject().put("t", r.accessToken))
                else fail(id, "AuthError", "토큰 없음")
            }
            .addOnFailureListener { e -> fail(id, "AuthError", e.message ?: e.toString()) }
    }
    private fun gdResult(result: Int, data: Intent?) {
        val id = gdWait; gdWait = 0
        if (id == 0) return
        if (result != RESULT_OK) { fail(id, "AuthError", "cancel"); return }
        try {
            val r = Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data)
            if (r.accessToken != null) ok(id, JSONObject().put("t", r.accessToken)) else fail(id, "AuthError", "토큰 없음")
        } catch (e: Exception) { fail(id, "AuthError", e.message ?: e.toString()) }
    }

    // ---------- 파일 저장 · 공유 ----------
    private fun saveDownload(name: String, mime: String, bytes: ByteArray) {
        val cv = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime.ifEmpty { "application/octet-stream" })
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/Pour")
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: throw Exception("저장 실패")
        contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
        toast("다운로드/Pour 폴더에 저장했어요 · $name")
    }

    private fun share(a: JSONObject) {
        val files = a.optJSONArray("files") ?: JSONArray()
        val dir = File(cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val uris = ArrayList<Uri>()
        var mime = ""
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            val name = f.getString("name").replace(Regex("[/\\\\:*?\"<>|]"), "_")
            val file = File(dir, name)
            file.writeBytes(Base64.decode(f.getString("b"), Base64.DEFAULT))
            uris.add(FileProvider.getUriForFile(this, "$packageName.files", file))
            val m = f.optString("mime")
            mime = if (mime.isEmpty() || mime == m) m else "*/*"
        }
        val text = a.optString("text")
        val it = when {
            uris.size > 1 -> Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            uris.size == 1 -> Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
            else -> Intent(Intent.ACTION_SEND)
        }
        it.type = if (uris.isEmpty()) "text/plain" else mime.ifEmpty { "*/*" }
        if (text.isNotEmpty()) it.putExtra(Intent.EXTRA_TEXT, text)
        it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(it, a.optString("title").ifEmpty { "공유" }))
    }

    private fun openOutside(u: Uri) {
        try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) { toast("열 수 없는 주소예요") }
    }

    /** 0.5: 블루투스 상태 알림([BT] …)은 끔 (원인 찾기용이었음) */
    @Suppress("UNUSED_PARAMETER") fun dbg(s: String) {}

    // ---------- 자동 업데이트 (0.5) ----------
    private fun offerUpdate(i: Updater.Info) {
        if (isFinishing) return
        val cur = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
        android.app.AlertDialog.Builder(this)
            .setTitle("새 버전 ${i.name}")
            .setMessage((if (i.notes.isNotEmpty()) i.notes + "\n\n" else "") + "지금 버전 $cur · 데이터와 저울 기억은 그대로예요" +
                (if (isSamsung) "\n\n설치가 안 되면 설정 → 보안 및 개인정보 보호 → 자동 차단을 잠시 꺼 주세요" else ""))
            .setPositiveButton("업데이트 받기") { _, _ -> getUpdate(i) }
            .setNegativeButton("나중에", null).show()
    }
    private fun getUpdate(i: Updater.Info) {
        if (!upd.canInstall()) {
            android.app.AlertDialog.Builder(this).setTitle("설치 허용이 필요해요")
                .setMessage("처음 한 번만 · 다음 화면에서 이 앱의 '이 출처 허용'을 켜고 뒤로 돌아오면 이어서 받아요")
                .setPositiveButton("설정 열기") { _, _ -> upd.askPermission(i) }.setNegativeButton("취소", null).show()
            return
        }
        val d = android.app.AlertDialog.Builder(this).setTitle("새 버전 ${i.name} 받는 중").setMessage("0%").setCancelable(false).show()
        upd.download(i, { p -> d.setMessage("$p%") }) { err ->
            d.dismiss()
            if (err == Updater.BLOCKED) installBlocked("")
            else if (err != null) android.app.AlertDialog.Builder(this).setTitle("업데이트").setMessage(err).setPositiveButton("확인", null).show()
        }
    }

    // 0.11 설치가 막혔을 때 (삼성 '자동 차단' 등): 안내 + 보안 설정 열기 + 다시 받기
    private val isSamsung get() = Build.MANUFACTURER.equals("samsung", true)
    fun installBlocked(msg: String) = runOnUiThread {
        if (isFinishing) return@runOnUiThread
        val again = upd.last
        val body = (if (isSamsung) "폰 보안 설정이 설치를 막았어요.\n설정 → 보안 및 개인정보 보호 → 자동 차단을 끄고 다시 받아 주세요. 설치가 끝나면 다시 켜도 돼요."
                    else "폰 보안 설정이 설치를 막았어요.\n설정 → 보안에서 앱 설치를 막는 기능을 잠시 끄고 다시 받아 주세요.") +
                   (if (msg.isNotBlank()) "\n\n($msg)" else "")
        val b = android.app.AlertDialog.Builder(this).setTitle("설치하지 못했어요").setMessage(body)
            .setPositiveButton("보안 설정 열기") { _, _ -> openSecurity() }
            .setNeutralButton("닫기", null)
        if (again != null) b.setNegativeButton("다시 받기") { _, _ -> getUpdate(again) }
        b.show()
    }
    private fun openSecurity() {
        for (a in listOf(Settings.ACTION_SECURITY_SETTINGS, Settings.ACTION_SETTINGS)) {
            try { startActivity(Intent(a)); return } catch (_: Exception) {}
        }
    }

    fun toast(s: String) = runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }

    companion object {
        @JvmStatic var cur: MainActivity? = null
        val START_URL = BuildConfig.START_URL
        val HOSTS = setOf("beta.keendult.com", "pour.keendult.com")
        val ORIGINS = setOf("https://beta.keendult.com", "https://pour.keendult.com")
        const val REQ_BLE = 1
        const val REQ_GEO = 2
        const val REQ_FILE = 3
        const val REQ_GD = 4
        const val GD_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}
