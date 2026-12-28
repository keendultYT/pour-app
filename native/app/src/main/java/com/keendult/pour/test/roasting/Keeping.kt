package com.keendult.pour.test.roasting

import android.annotation.SuppressLint
import android.content.res.AssetManager
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.keendult.pour.test.PourApp
import com.keendult.pour.test.data.Green
import java.io.File
import java.io.IOException

internal const val DIR = "roasting"
/** 구글이 앱 안의 파일용으로 비워 둔 주소. 바꾸면 저장된 가게가 모두 사라짐 */
internal const val ORIGIN = "https://appassets.androidplatform.net/roasting"

/** 웹 화면이 생두와 실제 로스팅을 앱에 두고 읽음 (kept.js). 화면 스레드가 아닌 곳에서 불림 */
open class Keeping(private val green: Green) {
    @JavascriptInterface
    fun kept(k: String): String = green.kept(k)
    @JavascriptInterface
    fun keep(k: String, json: String): Boolean = green.keep(k, json)
    @JavascriptInterface
    fun moved(): Boolean = green.moved()
    @JavascriptInterface
    fun move(beans: String, real: String) = green.move(beans, real)
}

/** 정해 둔 주소로 assets/roasting만 내줌 */
internal open class GameFiles(private val assets: AssetManager) : WebViewClient() {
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
}

/** 0.95까지 웹뷰 안에만 있던 생두와 로스팅 기록을 게임을 열지 않아도 한 번 옮겨 옴. 보이지 않는 웹뷰로 move.html을 엶 */
object GreenMove {
    private var web: WebView? = null
    /** 화면 스레드에서만 */
    @SuppressLint("SetJavaScriptEnabled")
    fun run(app: PourApp) {
        if (web != null) return
        // 다 옮겼어도, 옮기기 전에 게임부터 열었으면 계획의 요약이 비어 있어서 move.html이 채움
        if (app.green.moved()) { if (app.green.book.value.let { b -> b.plans.all { it.sum != null } && b.roasts.all { it.sum != null || b.plan(it.plan) == null } }) return }
        else if (!File(app.dataDir, "app_webview").exists()) { app.green.move("", ""); return }   // 게임을 연 적이 없음
        if (!RoastingLabActivity.ready(app)) return
        val w = try { WebView(app) } catch (_: RuntimeException) { return }   // 웹뷰를 갱신하는 중이면 다음에
        web = w; val main = Handler(Looper.getMainLooper())
        val close = Runnable { if (web === w) { web = null; w.destroy() } }
        w.settings.javaScriptEnabled = true; w.settings.domStorageEnabled = true; w.settings.allowFileAccess = false
        w.webViewClient = object : GameFiles(app.assets) { override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean { main.post(close); return true } }
        w.addJavascriptInterface(object : Keeping(app.green) { @JavascriptInterface fun done() { main.removeCallbacks(close); main.post(close) } }, "RoastHost")
        w.loadUrl("$ORIGIN/move.html"); main.postDelayed(close, 15_000)
    }
}
