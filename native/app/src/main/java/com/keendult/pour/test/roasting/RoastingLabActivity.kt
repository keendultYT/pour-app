package com.keendult.pour.test.roasting

import android.widget.Toast
import com.keendult.pour.test.ui.NO_FILES
import com.keendult.pour.test.ui.open
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.keendult.pour.test.MainActivity
import com.keendult.pour.test.PourApp
import com.keendult.pour.test.ailink.AiFail
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.LEVELS
import com.keendult.pour.test.data.SAMPLE
import com.keendult.pour.test.data.Shelf
import com.keendult.pour.test.data.cuppingFrom
import com.keendult.pour.test.data.today0
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * 로스팅 게임 "고독한 로스터". 앱 안에 든 웹페이지(assets/roasting)를 인터넷 없이 엶. 매장에서 뒤로 가면 스스로 닫힘.
 * 게임 파일은 이 저장소에 없고 빌드할 때 POUR_ROAST 폴더에서 들어옴. 게임과 주고받는 약속은 게임 쪽 HANDOFF.md
 */
class RoastingLabActivity : ComponentActivity() {
    private lateinit var web: WebView
    private var pendingName = ""
    private var pendingText: String? = null
    private var pendingPick: ValueCallback<Array<Uri>>? = null

    /** 폰의 저장 위치 고르기 화면. 저장 권한이 필요 없음 */
    private val createFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val text = pendingText
        pendingText = null
        val ok = uri != null && text != null && try {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
        } catch (e: IOException) {
            false
        }
        js("RoastLab.saved(${JSONObject.quote(pendingName)}, $ok)")
    }

    /** 고른 로스팅 기록과 생두 사진 */
    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        pendingPick?.onReceiveValue(uris.toTypedArray())
        pendingPick = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        val root = FrameLayout(this)
        root.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)
        // 상태 표시줄, 카메라 구멍, 내비게이션 바, 키보드를 피함
        ViewCompat.setOnApplyWindowInsetsListener(root) { v: View, insets: WindowInsetsCompat ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true // 가게와 등록한 생두가 여기 남음
        web.settings.allowFileAccess = false
        web.settings.textZoom = 100 // 크기는 게임이 스스로 맞춤
        web.webViewClient = GameFiles()
        web.webChromeClient = FilePicker()
        web.addJavascriptInterface(Host(), "RoastHost") // 앱 안의 파일만 열리므로 안전함. 외부 주소를 열게 바꾸면 안 됨

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("window.RoastLab ? RoastLab.back() : false") { used -> if (used != "true") finish() }
            }
        })
        val theme = if (intent.getBooleanExtra(EXTRA_DARK, false)) "dark" else "light"
        web.loadUrl(page(intent, theme))
    }
    private var theme0 = "light"
    private fun page(i: Intent, theme: String): String { theme0 = theme; return if (i.getBooleanExtra(EXTRA_REAL, false)) "$ORIGIN/real.html?app=1&theme=$theme" + (i.getStringExtra(EXTRA_BEAN)?.let { "&bean=" + Uri.encode(it) } ?: "") else "$ORIGIN/index.html?theme=$theme" }

    /** 알림을 눌러 다시 옴 */
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); if (intent.getBooleanExtra(EXTRA_REAL, false) && !(desk.roasting && web.url.orEmpty().contains("/real.html"))) web.loadUrl(page(intent, theme0)) }

    private val desk get() = (application as PourApp).roast
    /** 로스터에 연결할 때만 묻는 권한 */
    private val askBlue = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { m -> if (m.values.all { it }) desk.connect(false) else js("ROAST_REAL.denied()") }
    private val askNote = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private fun need() = (if (Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else listOf(Manifest.permission.ACCESS_FINE_LOCATION)).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    override fun onPause() {
        web.onPause() // 게임과 소리가 멈춤. 실제 로스팅은 RoastDesk에서 이어짐
        desk.watching = false
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        desk.watching = true
    }

    override fun onDestroy() {
        pendingPick?.onReceiveValue(null)
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
        super.onDestroy()
    }

    private fun noFiles() = Toast.makeText(this, NO_FILES, Toast.LENGTH_LONG).show()
    /** 화면 스레드에서 하고 답을 기다림. 웹뷰가 부르는 스레드는 화면 스레드가 아님 */
    private fun <T> main(f: () -> T): T? { val t = FutureTask { f() }; runOnUiThread(t); return try { t.get(2, TimeUnit.SECONDS) } catch (_: TimeoutException) { null } catch (_: ExecutionException) { null } }
    private fun js(code: String) = web.evaluateJavascript(code, null)

    /** 게임이 앱에 부탁하는 것. 화면 스레드가 아닌 곳에서 불림 */
    private inner class Host {
        @JavascriptInterface
        fun saveFile(name: String, mime: String, text: String) = runOnUiThread {
            pendingName = name
            pendingText = text
            createFile.open(name) { pendingText = null; noFiles(); js("RoastLab.saved(${JSONObject.quote(name)}, false)") }
        }

        /** 핸드드립 손님에게 고를 '내 원두': 앱에 등록하고 아직 남은 원두의 이름, 향미, 가공, 볶은 정도만. 게임은 읽기만 함 */
        @JavascriptInterface
        fun beans(): String = gameBeans((application as? PourApp)?.shelf?.beans?.value.orEmpty())

        /** 게임 안에서 바꾼 밝기는 게임에만 남김 */
        @JavascriptInterface
        fun themeChanged(theme: String) = Unit

        /** 볶는 동안 화면이 어두워지지 않게 */
        @JavascriptInterface
        fun awake(on: Boolean) = runOnUiThread { web.keepScreenOn = on }

        // ---------- 실제 로스터 (real.html) ----------
        /** 앱에서 바로 연 화면의 뒤로 */
        @JavascriptInterface
        fun leave() = runOnUiThread { finish() }
        /** 로스터와 볶기의 지금. [from] = 이미 받은 줄 수 */
        @JavascriptInterface
        fun roaster(from: Int): String = main { desk.state(from) } ?: "{}"
        @JavascriptInterface
        fun roasterConnect(demo: Boolean) = runOnUiThread { if (demo) desk.connect(true) else need().let { if (it.isEmpty()) desk.connect(false) else askBlue.launch(it.toTypedArray()) } }
        @JavascriptInterface
        fun roasterClose() = runOnUiThread { desk.close() }
        /** 빈 글자 = 시작함 */
        @JavascriptInterface
        fun roastStart(plan: String): String = main { desk.start(plan).orEmpty() } ?: "다시 눌러 주세요"
        @JavascriptInterface
        fun roastDo(what: String) = runOnUiThread { desk.pilot?.let { p -> when (what) { "crack" -> p.markCrack(); "off" -> p.heatOff(); "resume" -> p.resume(); "drop" -> p.dropNow(); "dropped" -> p.dropped(); "clear" -> desk.clear() } } }
        /** 연결된 저울의 지금 무게. 없으면 -1 */
        @JavascriptInterface
        fun weight(): Double = main { (application as PourApp).scale.let { if (it.live && it.isConnected) it.raw else null } } ?: -1.0

        /** 연결해 둔 내 AI의 이름. 없으면 빈 글자 */
        @JavascriptInterface
        fun ai(): String = (application as PourApp).myAi.read()?.kind?.who.orEmpty()
        /** 답은 ROAST_REAL.answer(id, 됐는지, 글)로. 추출 조언처럼 폰에서 그 AI로 바로 감 */
        @JavascriptInterface
        fun ask(id: Int, system: String, user: String) {
            val app = application as PourApp
            lifecycleScope.launch {
                val r = try { val a = withContext(Dispatchers.IO) { app.myAi.read() } ?: throw AiFail("연결된 AI가 없어요"); true to app.caller.ask(a, system.take(8000), user.take(20000)) } catch (e: AiFail) { false to e.message.orEmpty() }
                js("ROAST_REAL.answer($id, ${r.first}, ${JSONObject.quote(r.second)})")
            }
        }

        /** 커핑할 날 아침 알림 */
        @JavascriptInterface
        fun cupAlert(roast: String, bean: String, name: String, at: Double) = runOnUiThread {
            if (at <= 0) CupAlert.cancel(this@RoastingLabActivity, roast) else { if (Build.VERSION.SDK_INT >= 33 && !CupAlert.allowed(this@RoastingLabActivity)) askNote.launch(Manifest.permission.POST_NOTIFICATIONS); CupAlert.plan(this@RoastingLabActivity, roast, bean, name, at.toLong()) }
        }
        /** 볶은 원두를 '내 원두'에 넣음. 이미 있으면 무게와 이름만 고침 */
        @JavascriptInterface
        fun shelve(json: String): String = (application as PourApp).shelf.let { s -> runBlocking { s.load() }; main { shelve(s, json) }.orEmpty() }   // 목록을 읽기 전에 넣으면 있던 원두가 지워짐
        /** 앱의 커핑을 열어 나란히 맛봄. [ids] = 내 원두 번호들 */
        @JavascriptInterface
        fun cupping(ids: String) = runOnUiThread { startActivity(Intent(this@RoastingLabActivity, MainActivity::class.java).putExtra("go", "cup").putExtra("goId", ids).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        /** 저장한 커핑에서 원두마다 가장 최근 평가: {원두: {like, total, at, memo}} */
        @JavascriptInterface
        fun cupped(ids: String): String = runBlocking { val b = (application as PourApp).backup; b.load(); b.book { tasted(it, ids.split(',').toSet()) } }.toString()
    }

    /** 정해 둔 주소로 assets/roasting만 내줌 */
    private inner class GameFiles : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
            val url = request.url.toString().substringBefore('?').substringBefore('#')
            val path = url.removePrefix("$ORIGIN/")
            val type = when (path.substringAfterLast('.')) {
                "html" -> "text/html"
                "js" -> "text/javascript"
                else -> "application/octet-stream"
            }
            return try {
                if (path == url || ".." in path) throw IOException("not a game file")
                WebResourceResponse(type, "utf-8", assets.open("$DIR/$path"))
            } catch (e: IOException) {
                WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), "".byteInputStream())
            }
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = !request.url.toString().startsWith("$ORIGIN/")

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            finish() // 메모리가 모자라면 앱이 아니라 게임만 닫음
            return true
        }
    }

    private inner class FilePicker : WebChromeClient() {
        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            pendingPick?.onReceiveValue(null)
            pendingPick = callback
            val photo = params.acceptTypes.any { it.startsWith("image/") }
            pickFiles.open(arrayOf(if (photo) "image/*" else "*/*")) { pendingPick = null; callback.onReceiveValue(null); noFiles() } // .klog와 .kpro는 정해진 종류가 없음
            return true
        }
    }

    companion object {
        private const val EXTRA_DARK = "dark"; private const val EXTRA_REAL = "real"; private const val EXTRA_BEAN = "bean"
        private const val DIR = "roasting"
        /** 구글이 앱 안의 파일용으로 비워 둔 주소. 바꾸면 저장된 가게가 모두 사라짐 */
        private const val ORIGIN = "https://appassets.androidplatform.net/roasting"

        fun intent(context: Context, dark: Boolean): Intent = Intent(context, RoastingLabActivity::class.java).putExtra(EXTRA_DARK, dark)

        /** 실제 로스터 화면. [bean] = 열어 볼 생두 */
        fun real(context: Context, bean: String? = null): Intent = Intent(context, RoastingLabActivity::class.java).putExtra(EXTRA_REAL, true).putExtra(EXTRA_BEAN, bean).putExtra(EXTRA_DARK, com.keendult.pour.test.Looks.dark)

        /** 게임 파일 없이 빌드한 앱에서는 메뉴를 숨김 */
        fun ready(context: Context) = "index.html" in context.assets.list(DIR).orEmpty()
    }
}

/** 게임에 보낼 원두. 연습용 원두와 다 마신 원두는 뺌 */
internal fun gameBeans(all: List<Bean>): String = JSONArray().apply {
    all.filter { it.left > 0 && it.id != SAMPLE && it.name.isNotBlank() }.take(8).forEach { put(JSONObject().put("name", it.name).put("notes", it.notes).put("process", it.process).put("level", it.level ?: "")) }
}.toString()

/** 볶은 원두 한 봉을 내 원두로. 남은 양은 처음 넣을 때만 정하고, 그 뒤에는 마신 만큼을 지킴 */
internal fun shelve(shelf: Shelf, json: String): String {
    val o = JSONObject(json); val id = o.getString("id"); val g = o.optDouble("g", 0.0).takeIf { it.isFinite() }?.coerceIn(0.0, 1000.0) ?: 0.0; val old = shelf.bean(id)
    val b = old ?: Bean(id, created = System.currentTimeMillis())
    shelf.put(b.copy(name = o.optString("name").take(60), roaster = b.roaster.ifEmpty { "직접 볶음" }, region = o.optString("region").take(60), variety = o.optString("variety").take(60), process = o.optString("process").take(30), notes = b.notes.ifEmpty { o.optString("notes").take(120) },
        level = LEVELS.find { it.first == o.optString("level") }?.first, roast = today0(o.getLong("at")), total = if (g > 0) g else b.total, left = if (old == null) g else (b.left + (g - b.total).takeIf { g > 0 }.let { it ?: 0.0 }).coerceAtLeast(0.0)))
    return id
}

internal fun tasted(book: JSONObject, ids: Set<String>): JSONObject {
    val out = JSONObject(); val a = book.optJSONArray("cuppings") ?: return out
    (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::cuppingFrom) }.sortedBy { it.date }.forEach { c ->
        c.samples.forEachIndexed { i, x -> if (x.beanId in ids && c.rated(i)) out.put(x.beanId!!, JSONObject().put("like", x.like).put("at", c.date).put("memo", x.memo).apply { if (c.pro) put("total", x.total(c.cups)); if (c.samples.size > 1) put("place", c.place(i) ?: 0) }) }
    }
    return out
}
