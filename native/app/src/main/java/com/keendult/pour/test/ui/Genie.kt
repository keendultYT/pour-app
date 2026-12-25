package com.keendult.pour.test.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.pow
import kotlin.math.roundToInt

/** 창을 한 장으로 찍어 두었다가 어느 한 점으로 빨려 들어가게 함. 폰에서 애니메이션을 끄면 그냥 닫힘 */
internal class Genie(private val layer: GraphicsLayer) {
    var pic by mutableStateOf<ImageBitmap?>(null); private set
    val p = Animatable(0f); private var box: Rect? = null; internal var from = Rect.Zero; internal var to = Rect.Zero
    val on get() = pic != null
    fun mark(m: Modifier) = m.onGloballyPositioned { box = it.boundsInWindow() }.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
    /** [shut] = 창 닫기. 빨려 들어갔으면 true */
    suspend fun pull(into: Rect?, shut: () -> Unit): Boolean {
        val b = box; if (into == null || b == null || on || !ValueAnimator.areAnimatorsEnabled()) { shut(); return false }
        val shot = withTimeoutOrNull(400) { try { layer.toImageBitmap() } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
        if (shot == null) { shut(); return false }
        try { p.snapTo(0f); from = b; to = into; pic = shot; shut(); p.animateTo(1f, tween(720, easing = LinearEasing)) } finally { pic = null }
        return true
    }
}
@Composable internal fun rememberGenie(): Genie { val l = rememberGraphicsLayer(); return remember(l) { Genie(l) } }

/** 가로로 얇게 나눈 줄마다 좁아지면서 [Genie.to]로 */
@Composable
internal fun GenieView(g: Genie) {
    val pic = g.pic ?: return; val me = remember { arrayOf(Offset.Zero) }
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { me[0] = it.positionInWindow() }) {
        val f = g.from.translate(-me[0]); val gx = g.to.center.x - me[0].x; val gy = g.to.center.y - me[0].y; val t = g.p.value; val n = 220; val sh = f.height / n; val tip = 3f * density
        val a = ease(t / .5f); val b = ((t - .18f) / .82f).coerceAtLeast(0f).pow(1.7f)
        /** 그 높이의 줄이 지금 있는 곳: 점 아래 것은 올라오고 위 것은 내려옴 */
        fun at(s: Float) = if (s >= gy) maxOf(gy, s - b * (f.bottom - gy)) else minOf(gy, s + b * (gy - f.top))
        for (i in 0 until n) {
            val y0 = at(f.top + i * sh); val y1 = at(f.top + (i + 1) * sh); if (y1 - y0 < .05f) continue
            val far = if (y0 >= gy) f.bottom - gy else gy - f.top; val q = ease(kotlin.math.abs(y0 - gy) / far.coerceAtLeast(1f))
            val l = f.left + (gx - tip - f.left) * (1 - q) * a; val r = f.right + (gx + tip - f.right) * (1 - q) * a
            val sy = (pic.height * i / n); val hh = (pic.height * (i + 1) / n - sy).coerceAtLeast(1)
            withTransform({ translate(l, y0) }) { drawImage(pic, IntOffset(0, sy), IntSize(pic.width, hh), IntOffset.Zero, IntSize((r - l).roundToInt().coerceAtLeast(1), kotlin.math.ceil(y1 - y0 + .5f).toInt())) }
        }
    }
}
