package com.keendult.pour.test.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.sin

// 더블블룸 로고 글자 그리기: 물결로 겹친 두 낱말 (시안: pour-guide mock/logo-wavy). 폰 앱과 워치 앱이 같이 씀
internal class Wave(val w: Float, val h: Float, val amp: Float, val k: Float, front: String, back: String, plug: String) {
    val front = read(front); val back = read(back); val plug = read(plug); val frontStill = path(this.front); val backStill = path(this.back)
    private fun read(s: String): List<FloatArray> = if (s.isEmpty()) emptyList() else s.split('|').map { r -> r.split(' ', ',').let { n -> FloatArray(n.size) { n[it].toFloat() } } }
}
/** 점들을 이은 모양. [dy] = 그 자리의 물결이 얼마나 오르내렸는지 */
private inline fun path(rings: List<FloatArray>, dy: (Float) -> Float = { 0f }) = Path().apply { fillType = PathFillType.EvenOdd; for (r in rings) { for (i in r.indices step 2) if (i == 0) moveTo(r[0], r[1] + dy(r[0])) else lineTo(r[i], r[i + 1] + dy(r[i])); close() } }

fun bloomWidth(s: String) = WAVES.getValue(s).w
fun bloomHeight(s: String) = WAVES.getValue(s).h

private const val DROP = 62f; private const val FLOW = 1.3f
private fun ease(v: Float) = (1 - v.coerceIn(0f, 1f)).let { 1 - it * it * it }

/** [s]를 두 겹으로. ([x], [y])는 왼쪽 위, [z]는 한 칸의 크기, [t]는 시작한 뒤의 시각: 물결이 한 번 지나가는 동안 뒤 글자가 내려와 자리를 잡음 */
fun DrawScope.bloom(s: String, x: Float, y: Float, z: Float, front: Color, back: Color, bg: Color, t: Float = 9f) {
    if (t <= 0) return
    val q = WAVES.getValue(s)
    translate(x, y) { scale(z, Offset.Zero) {
        if (t >= FLOW) { drawPath(q.backStill, back); drawPath(q.frontStill, front); return@scale }
        val v = t / FLOW; val ph = ease(v) - 1; val amp = q.amp * (1 + .8f * (1 - v) * (1 - v)); val turn = 2 * PI.toFloat()
        fun wave(at: Float, a: Float, p: Float) = a * sin(turn * (at / q.w * q.k + .5f + p))
        val move = { at: Float -> wave(at, amp, ph) - wave(at, q.amp, 0f) }
        val f = path(q.front, move); val drop = DROP * ease(v * 1.5f); val u = popUp(t / .3f)
        scale(.8f + .2f * u, Offset(q.w / 2, q.h / 2)) {
            val a = (t / .12f).coerceAtMost(1f)
            drawPath(path(q.front) { drop + wave(it, amp, ph + .02f) - wave(it, q.amp, 0f) }, back, a)
            drawPath(f, bg, a, Stroke(14f, join = StrokeJoin.Round)); if (q.plug.isNotEmpty()) drawPath(path(q.plug, move), bg, a)
            drawPath(f, front, a)
        }
    } }
}

/** 살짝 넘쳤다가 돌아오는 튀어나옴 */
fun popUp(v: Float): Float { val x = v.coerceIn(0f, 1f) - 1; return if (v >= 1) 1f else 1 + 2.2f * x * x * x + 1.2f * x * x }
