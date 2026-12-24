package com.keendult.pour.test.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

// 더블블룸 로고 글자: 같은 낱말을 두 번 겹쳐 씀 (시안: pour-guide mock/logo/game.html)
const val APP = "더블블룸"

/** 글자의 뼈대와 너비. 높이 100, 획 20 */
private val LETTERS = mapOf(
    'A' to ("M10,90L46,10L82,90M25,66H67" to 92f), 'B' to ("M10,90V10H37A18.5,18.5 0 0 1 37,47H10M37,47H40A21.5,21.5 0 0 1 40,90H10" to 71.5f), 'C' to ("M76.8,20.3A40,40 0 1 0 76.8,79.7" to 88f),
    'E' to ("M50,10H10V90H50M10,50H44" to 60f), 'L' to ("M10,10V90H46" to 56f), 'M' to ("M10,90V10L50,64L90,10V90" to 100f), 'N' to ("M10,90V10L74,90V10" to 84f), 'O' to ("M10,50A40,40 0 1 1 90,50A40,40 0 1 1 10,50Z" to 100f),
    'P' to ("M10,90V10H37A21,21 0 0 1 37,52H10" to 68f), 'R' to ("M10,90V10H37A21,21 0 0 1 37,52H10M34,52L64,90" to 74f), 'U' to ("M10,10V56A34,34 0 0 0 78,56V10" to 88f), 'V' to ("M10,10L46,90L82,10" to 92f),
    '1' to ("M10,24L30,10V90" to 40f), '.' to ("M12,88h.1" to 24f),
).mapValues { (_, v) -> PathParser().parsePathString(v.first).toPath() to v.second }
private const val DROP = 54f; internal const val BLOOM_H = 100 + DROP
internal fun bloomWidth(s: String) = s.sumOf { (if (it == ' ') 20f else LETTERS.getValue(it).second + 10).toDouble() }.toFloat() - 10

/** [s]를 두 겹으로. ([x], [y])는 왼쪽 위, [z]는 한 칸의 크기, [t]는 시작한 뒤의 시각: 앞 글자가 하나씩 튀어나온 다음 뒤 글자가 내려옴 */
internal fun DrawScope.bloom(s: String, x: Float, y: Float, z: Float, front: Color, back: Color, bg: Color, t: Float = 9f, gap: Float = 6f) {
    if (t <= 0) return
    fun line(w: Float) = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun each(draw: DrawScope.(Int, Char) -> Unit) { var at = 0f; var i = 0; for (ch in s) { if (ch == ' ') { at += 20; continue }; val n = i++; val left = at; translate(left, 0f) { draw(n, ch) }; at += LETTERS.getValue(ch).second + 10 } }
    fun DrawScope.pop(i: Int, ch: Char, draw: DrawScope.() -> Unit) { val u = popUp((t - i * .06f) / .4f); if (t > i * .06f && u > .01f) scale(u, Offset(LETTERS.getValue(ch).second / 2, 100f), draw) }
    translate(x, y) { scale(z, Offset.Zero) {
        each { i, ch -> val v = (t - .5f - i * .06f) / .45f; if (v > 0) translate(0f, DROP * popUp(v)) { drawPath(LETTERS.getValue(ch).first, back, style = line(20f)) } }
        each { i, ch -> pop(i, ch) { drawPath(LETTERS.getValue(ch).first, bg, style = line(20 + gap * 2)) } }
        each { i, ch -> pop(i, ch) { drawPath(LETTERS.getValue(ch).first, front, style = line(20f)) } }
    } }
}

/** 앱 안의 로고. 작은 자리라 한 색이고 두 겹 사이를 더 벌림 */
@Composable
fun BloomMark(h: Dp, modifier: Modifier = Modifier, color: Color = pour.txt, bg: Color = pour.bg) = Canvas(modifier.size(h * (bloomWidth("BLOOM") / BLOOM_H), h).semantics { contentDescription = APP }) { bloom("BLOOM", 0f, 0f, size.height / BLOOM_H, color, color, bg, gap = 8f) }

/** 앱을 처음 열 때 잠깐. 누르면 바로 넘어가고, 폰에서 애니메이션을 끄면 안 나옴 */
@Composable
fun Opening(onDone: () -> Unit) {
    val c = pour; val s = rememberScene("open", 1.6f)
    LaunchedEffect(s.done) { if (s.done) onDone() }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - part01(s.t, 1.38f, 1.6f) }.background(c.bg).clickable(remember { MutableInteractionSource() }, null, onClick = onDone).clearAndSetSemantics {}) {
        Canvas(Modifier.fillMaxSize()) { val w = bloomWidth("BLOOM"); val z = min(min(size.width * .72f, 340.dp.toPx()) / w, size.height * .5f / BLOOM_H); bloom("BLOOM", center.x - w * z / 2, center.y - BLOOM_H * z / 2, z, c.txt, c.btn, c.bg, s.t + .02f) }
    }
}
