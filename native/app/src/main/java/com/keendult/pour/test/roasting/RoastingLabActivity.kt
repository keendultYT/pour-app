package com.keendult.pour.test.roasting

import android.widget.Toast
import com.keendult.pour.test.ui.NO_FILES
import com.keendult.pour.test.ui.open
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import com.keendult.pour.test.PourApp
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.SAMPLE
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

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
        web.loadUrl("$ORIGIN/index.html?theme=$theme")
    }

    override fun onPause() {
        web.onPause() // 로스팅과 소리가 멈춤
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onDestroy() {
        pendingPick?.onReceiveValue(null)
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
        super.onDestroy()
    }

    private fun noFiles() = Toast.makeText(this, NO_FILES, Toast.LENGTH_LONG).show()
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
        private const val EXTRA_DARK = "dark"
        private const val DIR = "roasting"
        /** 구글이 앱 안의 파일용으로 비워 둔 주소. 바꾸면 저장된 가게가 모두 사라짐 */
        private const val ORIGIN = "https://appassets.androidplatform.net/roasting"

        fun intent(context: Context, dark: Boolean): Intent = Intent(context, RoastingLabActivity::class.java).putExtra(EXTRA_DARK, dark)

        /** 게임 파일 없이 빌드한 앱에서는 메뉴를 숨김 */
        fun ready(context: Context) = "index.html" in context.assets.list(DIR).orEmpty()
    }
}

/** 게임에 보낼 원두. 연습용 원두와 다 마신 원두는 뺌 */
internal fun gameBeans(all: List<Bean>): String = JSONArray().apply {
    all.filter { it.left > 0 && it.id != SAMPLE && it.name.isNotBlank() }.take(8).forEach { put(JSONObject().put("name", it.name).put("notes", it.notes).put("process", it.process).put("level", it.level ?: "")) }
}.toString()
