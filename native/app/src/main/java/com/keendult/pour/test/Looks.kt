package com.keendult.pour.test

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.core.content.edit
import com.keendult.pour.test.ui.PourTheme
import kotlin.math.abs

/** 앱 안에서만 쓰는 보기 설정. 폰의 글자 크기와 '글씨 굵게'는 앱에 적용하지 않음 */
object Looks {
    val SIZES = listOf(1f to "보통", 1.15f to "크게", 1.3f to "더 크게", 1.5f to "아주 크게")
    /** 글씨 배율 */
    var text by mutableFloatStateOf(1f); private set
    /** "" 폰 설정대로 · "light" · "dark" */
    var light by mutableStateOf(""); private set
    private var systemDark by mutableStateOf(false)
    val dark get() = if (light.isEmpty()) systemDark else light == "dark"

    private fun prefs(c: Context) = c.getSharedPreferences("looks", 0)

    /** [base] = 폰 설정이 그대로 든 컨텍스트. 처음 한 번만 폰 글자 크기에 가장 가까운 단계로 */
    fun load(base: Context) {
        val now = base.resources.configuration; val p = prefs(base)
        if (!p.contains("text")) p.edit { putFloat("text", nearest(now.fontScale)) }
        text = p.getFloat("text", 1f); light = p.getString("light", "").orEmpty()
        systemDark = now.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
    fun nearest(f: Float) = SIZES.minBy { abs(it.first - f) }.first
    fun size(c: Context, f: Float) { text = f; prefs(c).edit { putFloat("text", f) } }
    fun light(c: Context, k: String) { light = k; prefs(c).edit { putString("light", k) } }

    /** 폰의 '글씨 굵게'만 뺀 설정 (안드로이드 12부터 있는 값) */
    fun plain() = Configuration().apply { if (Build.VERSION.SDK_INT >= 31) fontWeightAdjustment = 0 }
    fun mine() = plain().apply { fontScale = text }
}

/** 화면의 뿌리: 앱에서 고른 글씨 크기와 밝기 */
@Composable
fun ComponentActivity.Own(content: @Composable () -> Unit) {
    val dark = Looks.dark
    LaunchedEffect(dark) {
        val clear = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.auto(clear, clear) { dark }, SystemBarStyle.auto(clear, clear) { dark })
    }
    val density = remember(Looks.text) {
        // 새로 뜨는 알림창과 목록은 화면(Activity)의 설정을 읽으므로 같이 바꿈
        @Suppress("DEPRECATION") resources.updateConfiguration(Configuration(resources.configuration).apply { fontScale = Looks.text }, resources.displayMetrics)
        Density(this)
    }
    CompositionLocalProvider(LocalDensity provides density) { PourTheme(dark, content) }
}

/** 큰 글씨에 견주어 창이 좁음 (한 줄에 다 놓을 수 없음) */
@Composable
fun tight(dp: Int = 262) = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp().value / fontScale } < dp

/** 자리가 좁은 곳(제목 줄 · 메뉴 · 좁은 폰의 숫자 표)은 글씨를 1.2배까지만 */
@Composable
fun Capped(on: Boolean = true, content: @Composable () -> Unit) {
    val c = LocalContext.current
    if (!on || LocalDensity.current.fontScale <= CAP) content()
    else {
        val d = remember(c) { Density(c.createConfigurationContext(Configuration().apply { fontScale = CAP })) }
        CompositionLocalProvider(LocalDensity provides d, content = content)
    }
}
private const val CAP = 1.2f
