package com.keendult.pour.test.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.ScaleUi
import com.keendult.pour.test.data.g
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

private const val N = 72

fun clock2(t: Double): String = t.toInt().coerceAtLeast(0).let { "%02d:%02d".format(it / 60, it % 60) }
fun shown(w: Double): String = (if (abs(w) < 0.05) 0.0 else w).g()

/** 원형 계기판: 바깥 점 72개(1분에 한 바퀴), 안은 숫자만. 글자는 원 크기에 맞춰 커지고 폰 글자 크기 설정에 깨지지 않음 */
@Composable
fun Dial(ui: ScaleUi, time: () -> Double, modifier: Modifier = Modifier) {
    val c = pour
    val now by rememberUpdatedState(time)
    var t by remember { mutableDoubleStateOf(ui.seconds) }
    LaunchedEffect(ui.running) { while (ui.running) withFrameNanos { t = now() } }
    if (!ui.running) t = ui.seconds
    val ink by animateFloatAsState(if (ui.connected) 1f else .38f, tween(300), label = "ink")

    val guide = ui.guide
    val ring by animateFloatAsState((guide?.ring ?: 0.0).toFloat(), spring(stiffness = 300f), label = "ring")
    BoxWithConstraints(
        modifier.aspectRatio(1f).clearAndSetSemantics {
            contentDescription = "무게 ${shown(ui.weight)}그램, 시간 ${clock2(ui.seconds)}, 유량 초당 ${max(0.0, ui.flow).g()}그램" + (guide?.let { ", ${it.lab} ${it.sub}" } ?: "") + (ui.dual?.let { ", 커피액 ${shown(it.cup)}그램" } ?: "")
        },
        contentAlignment = Alignment.Center,
    ) {
        val d = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / 300f
            val o = center
            drawCircle(c.ring, 149 * k)
            val turn = guide?.let { if (it.phase == com.keendult.pour.test.scale.Phase.READY) 0.0 else ring.toDouble() } ?: if (ui.idle) 0.0 else t % 60 / 60
            val lit = floor(turn * N).toInt()
            for (i in 0 until N) {
                val a = i.toDouble() / N * 2 * PI - PI / 2
                val p = o + Offset((137 * k * cos(a)).toFloat(), (137 * k * sin(a)).toFloat())
                val r = (if (i % 6 == 0) 2.6f else 1.7f) * k
                drawCircle(c.dotOff, r, p)
                val on = if (i < lit) 1f else if (i == lit && (guide != null || !ui.idle)) (turn * N - lit).toFloat() else 0f
                if (on > 0.02f) drawCircle(c.dotOn, r, p, alpha = on)
            }
            if (turn > 0.003) {
                val a = turn * 2 * PI - PI / 2
                drawCircle(if (guide?.over == true) c.red else c.acc, 6.5f * k, o + Offset((137 * k * cos(a)).toFloat(), (137 * k * sin(a)).toFloat()))
            }
            drawCircle(c.disc, 122 * k)
            drawCircle(c.dialLine, 122 * k, style = Stroke(k))
        }
        val dual = ui.dual
        if (dual != null) DualFace(ui, dual, d, ink) else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (guide != null) DialText(guide.lab, d * .05f, c.dialText2, FontWeight.SemiBold)
            DialText(if (ui.count > 0) "${ui.count}" else shown(ui.weight), d * .205f, if (ui.count > 0) c.acc else c.dialText.copy(alpha = ink), FontWeight.SemiBold)
            DialText(if (ui.count > 0) "초 뒤에 부어요" else guide?.unit ?: "무게(g)", d * .044f, c.dialText2)
            if (guide != null) DialText(guide.sub.ifEmpty { " " }, d * .062f, if (guide.over) c.red else c.acc, FontWeight.SemiBold)
            Spacer(Modifier.height(d * if (guide != null) .015f else .045f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d * .05f)) {
                Column(Modifier.size(d * .25f, d * .15f), Arrangement.Center, Alignment.CenterHorizontally) {
                    DialText(clock2(ui.seconds), d * .085f, c.dialText.copy(alpha = ink))
                    DialText("시간", d * .042f, c.dialText2)
                }
                Box(Modifier.size(1.dp, d * .09f).background(c.dialLine))
                Column(Modifier.size(d * .25f, d * .15f), Arrangement.Center, Alignment.CenterHorizontally) {
                    DialText(max(0.0, ui.flow).g(), d * .085f, c.water.copy(alpha = ink))
                    DialText("유량(g/s)", d * .042f, c.dialText2)
                }
            }
        }
    }
}

/** 저울이 둘일 때: 숫자만 (DESIGN.md). 위에서부터 시간 · 컵 유량과 커피액(노랑) · 드리퍼 안의 물 · 붓는 유량과 부은 물 */
@Composable
private fun DualFace(ui: ScaleUi, u: com.keendult.pour.test.DualUi, d: Dp, ink: Float) {
    val c = pour
    @Composable fun line(small: String, sc: Color, big: String, bc: Color) = Row(Modifier.fillMaxWidth(.66f), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(.36f), Alignment.CenterStart) { DialText(small, d * .07f, sc.copy(alpha = ink)) }
        Box(Modifier.weight(.64f), Alignment.CenterEnd) { DialText(big, d * .125f, bc.copy(alpha = ink), FontWeight.SemiBold) }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        DialText(if (ui.count > 0) "${ui.count}" else clock2(ui.seconds), d * .085f, if (ui.count > 0) c.acc else c.dialText.copy(alpha = ink))
        Spacer(Modifier.height(d * .03f))
        line(max(0.0, u.flow).g(), c.flow, shown(u.cup), c.amber)
        Box(Modifier.height(d * .13f), Alignment.Center) { DialText(u.inside?.let { shown(it) } ?: " ", d * .085f, c.dialText2) }
        line(max(0.0, ui.flow).g(), c.water, shown(ui.weight), c.dialText)
        Spacer(Modifier.height(d * .07f))
    }
}

/** 숫자 하나만 크게 보여 주는 원 (준비·소분) */
@Composable
fun NumberDial(top: String, big: String, unit: String, under: String, turn: Double, alive: Boolean, modifier: Modifier = Modifier) {
    val c = pour; val ink = if (alive) 1f else .38f
    BoxWithConstraints(modifier.aspectRatio(1f).clearAndSetSemantics { contentDescription = "$top, ${big}그램, $under" }, Alignment.Center) {
        val d = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / 300f; val lit = floor(turn * N).toInt()
            fun at(a: Double) = center + Offset((137 * k * cos(a)).toFloat(), (137 * k * sin(a)).toFloat())
            drawCircle(c.ring, 149 * k)
            for (i in 0 until N) drawCircle(if (i < lit) c.dotOn else c.dotOff, (if (i % 6 == 0) 2.6f else 1.7f) * k, at(i.toDouble() / N * 2 * PI - PI / 2))
            if (turn > .003) drawCircle(c.acc, 6.5f * k, at(turn * 2 * PI - PI / 2))
            drawCircle(c.disc, 122 * k); drawCircle(c.dialLine, 122 * k, style = Stroke(k))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d * .012f)) {
            DialText(top, d * .055f, c.dialText2)
            DialText(big, d * .205f, c.dialText.copy(alpha = ink), FontWeight.SemiBold)
            DialText(unit, d * .044f, c.dialText2)
            DialText(under, d * .06f, c.acc, FontWeight.SemiBold)
        }
    }
}

@Composable
fun DialText(s: String, size: Dp, color: Color, w: FontWeight = FontWeight.Medium) {
    val sp = with(LocalDensity.current) { size.toSp() }
    Text(s, color = color, maxLines = 1, softWrap = false, style = TextStyle(fontFamily = Pretendard, fontSize = sp, lineHeight = sp * 1.15f, fontWeight = w, fontFeatureSettings = TNUM))
}
