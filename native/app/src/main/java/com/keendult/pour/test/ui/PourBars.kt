package com.keendult.pour.test.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.data.Recipe

private val WIDE = 4.dp; private val GAP = 2.dp; private const val MOST = 10
private val POP = CubicBezierEasing(.3f, 1.5f, .5f, 1f)

/** 푸어마다 붓는 양을 가장 큰 푸어에 견준 높이 (0~1) */
internal fun poursOf(r: Recipe): List<Float> {
    var last = 0.0; val each = r.pours.map { p -> (p.target - last).coerceAtLeast(0.0).also { last = p.target } }; val top = each.maxOrNull()?.takeIf { it > 0 } ?: return emptyList()
    return each.map { (it / top).toFloat() }
}
internal fun barsWidth(n: Int): Dp = WIDE * minOf(n, MOST) + GAP * (minOf(n, MOST) - 1).coerceAtLeast(0)

/**
 * 푸어 막대: 하나가 푸어 한 번, 높이가 붓는 양 (시안: pour-guide mock/recipe-button).
 * [r]이 없으면 회색 막대 셋이 두 번 튀고 멈춤. 레시피가 바뀌면 막대가 하나씩 솟음. [rise]를 주면 그 값(0~1)대로만 솟음(목록에서 한꺼번에)
 */
@Composable
internal fun PourBars(r: Recipe?, high: Dp, modifier: Modifier = Modifier, rise: (() -> Float)? = null) {
    val v = remember(r) { r?.let(::poursOf) ?: listOf(.28f, .43f, .62f) }; if (v.isEmpty()) return
    val k = remember(r) { Animatable(0f) }; val col = if (r == null) pour.sub.copy(alpha = .5f) else pour.btn
    if (rise == null) LaunchedEffect(r) { if (r == null) k.animateTo(1f, tween(2200, 500, LinearEasing)) else k.animateTo(1f, tween(420 + 45 * v.size, easing = LinearEasing)) }
    Canvas(modifier.size(barsWidth(v.size), high)) {
        val step = (size.width + GAP.toPx()) / v.size; val w = step - minOf(GAP.toPx(), step * .34f); val t = rise?.invoke() ?: k.value
        v.forEachIndexed { i, x ->
            val full = (x * size.height).coerceAtLeast(5.dp.toPx())
            val h = if (r == null) { val u = (t * 2200 - i * 120) / 1000f; val q = if (u < 0 || u >= 2) 0f else (u % 1f) / .6f; full * (1 + .45f * if (q in 0f..1f) kotlin.math.sin(q * Math.PI).toFloat() else 0f) }
            else { val all = 420f + 45 * v.size; full * (.1f + .9f * POP.transform(((t * all - i * 45) / 420f).coerceIn(0f, 1f))).coerceAtMost(1.15f) }
            drawRoundRect(col, Offset(i * step, size.height - h), Size(w, h), CornerRadius(w / 2))
        }
    }
}
