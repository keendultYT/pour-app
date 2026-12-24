package com.keendult.pour.test.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.sin

/** 실력 단계 그림의 색 */
class PlantColors(val leaf: Color, val leaf2: Color, val soil: Color, val petal: Color, val petal2: Color, val cherry: Color, val green0: Color, val green2: Color, val roast: Color, val roast2: Color, val coffee: Color)
private val DAY = PlantColors(Color(0xFF2F9E5F), Color(0xFF1F7A47), Color(0xFF8A6A50), Color.White, Color(0xFFB9B3A6), Color(0xFFCF2F2F), Color(0xFFA9B77A), Color(0xFF6F7F45), Color(0xFF6B3F22), Color(0xFF3A2010), Color(0xFF6B3F22))
private val NIGHT = PlantColors(Color(0xFF3FBF77), Color(0xFF2B8F57), Color(0xFF6E5442), Color(0xFFFBF7EF), Color(0x00B9B3A6), Color(0xFFE5484D), Color(0xFFB3C184), Color(0xFF74854A), Color(0xFF8A552F), Color(0xFF4A2A15), Color(0xFFA5653A))
internal fun plantColors(c: PourColors) = if (c.bg.luminance() < .5f) NIGHT else DAY

private fun p(d: String) = lazy { PathParser().parsePathString(d).toPath() }
private val LEAF by p("M0 0C14 -16 40 -16 54 0C40 14 14 14 0 0Z")
private val SEAM by p("M4 -35C-14 -14 14 12 -3 35")
private val SHINE by p("M-17 -14C-16 -22 -12 -27 -8 -29")
private val SOIL by p("M-62 74C-46 50 46 50 62 74Z")
private val HALF_L by p("M0 -58A58 58 0 0 0 0 58Z")
private val HALF_R by p("M0 -58A58 58 0 0 1 0 58Z")
private val STALK by p("M0 -57C1 -70 8 -78 18 -82")
private val GLOW by p("M-38 -14C-34 -32 -20 -42 -6 -43")
private val DOT_GLOW by p("M-6 -4C-5 -8 -2 -9 0 -9")
private fun pen(w: Float) = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val FLOWERS = listOf(Triple(-18f, -24f, 0f), Triple(17f, -14f, .1f), Triple(-6f, -46f, .2f), Triple(21f, 8f, .3f), Triple(-23f, 24f, .4f))

private inline fun DrawScope.at(x: Float, y: Float, r: Float = 0f, zx: Float = 1f, zy: Float = zx, crossinline f: DrawScope.() -> Unit) = translate(x, y) { rotate(r, Offset.Zero) { scale(zx, zy, Offset.Zero) { f() } } }

private fun DrawScope.leaf(c: PlantColors, x: Float, y: Float, r: Float, z: Float, k: Float, a: Float) { val s = z * clamp(k).let { if (k > 1) k else it }; if (s > .01f) at(x, y, r, s) { drawPath(LEAF, c.leaf, a); drawLine(c.leaf2, Offset(4f, 0f), Offset(46f, 0f), 1.6f, StrokeCap.Round, alpha = a) } }

/** 콩 하나. [h] = 볶인 정도 */
internal fun DrawScope.coffeeBean(c: PlantColors, x: Float, y: Float, r: Float, z: Float, h: Float, shine: Float, a: Float = 1f) = at(x, y, r, z) {
    drawOval(lerp(c.green0, c.roast, h), Offset(-27f, -36f), Size(54f, 72f), a); drawPath(SEAM, lerp(c.green2, c.roast2, h), a, pen(4.5f)); drawPath(SHINE, Color.White, shine * a, pen(4f))
}

internal fun trim(p: Path, k: Float) = Path().also { val m = PathMeasure(); m.setPath(p, false); m.getSegment(0f, m.length * clamp(k), it, true) }

/** 김 세 줄기 */
internal fun DrawScope.steam(c: Color, xs: List<Float>, y: (Int) -> Float, k: Float, a: Float) { if (k > 0) xs.forEachIndexed { i, x -> val t = y(i); drawPath(trim(Path().apply { moveTo(x, t); relativeCubicTo(-9f, -11f, 9f, -17f, 0f, -29f) }, k), c, a, pen(4f)) } }

/** 단계 [n]의 그림. 가운데 (0, 0), 반지름 100쯤. [k] = 이전 단계에서 자란 정도 */
internal fun DrawScope.plant(n: Int, k: Float, c: PlantColors, steam: Color, alpha: Float = 1f) {
    fun u(a: Float, b: Float, f: (Float) -> Float = ::easeOut) = part01(k, a, b, f)
    val line: (Float) -> Float = { it }
    val tall = when (n) { 0 -> 0f; 1 -> .5f * u(0f, .6f); 2 -> mix(.5f, 1f, u(0f, .5f)); else -> 1f }
    val here = alpha * if (n < 4) 1f else if (n == 4) 1 - u(0f, .25f) else 0f
    if (here > .01f) {
        drawPath(SOIL, c.soil, here)
        val seed = if (n == 0) 1f else if (n == 1) 1 - u(.3f, .6f) else 0f
        if (seed > 0) coffeeBean(c, 0f, 46f, 62f, .72f, .12f, .35f, seed * here)
        if (tall > 0) {
            val h = 128 * tall; val y = 60 - h
            drawPath(Path().apply { moveTo(0f, 60f); cubicTo(-6 * tall, 60 - h * .4f, 6 * tall, 60 - h * .7f, 0f, y) }, c.leaf2, here, pen(5f))
            val a = if (n == 1) popUp(u(.4f, .9f, line)) else 1f; val z = mix(.95f, .8f, clamp(tall * 2 - 1))
            leaf(c, 0f, y + 4, -28f, z, a, here); at(0f, 0f, 0f, -1f, 1f) { leaf(c, 0f, y + 4, -28f, z, a, here) }
            if (n > 1) { val b = if (n == 2) popUp(u(.2f, .6f, line)) else 1f; leaf(c, 1f, 26f, -8f, 1.05f, b, here); at(0f, 0f, 0f, -1f, 1f) { leaf(c, 1f, 4f, -10f, 1.05f, b, here) } }
            if (n > 1) for ((x, yy, d) in FLOWERS) {
                val f = if (n == 2) popUp(clamp((k - .45f - d * .6f) / .3f)) else 1 - clamp((k - d * .5f) / .3f); val ch = if (n == 3) popUp(clamp((k - .25f - d * .6f) / .35f)) else 0f
                if (f > 0) at(x, yy + if (n == 3) (1 - f) * 46 else 0f, (1 - f) * 80, f) {
                    for (i in 0 until 5) rotate(i * 72f, Offset.Zero) { drawOval(c.petal, Offset(-4.6f, -16f), Size(9.2f, 16f), here); drawOval(c.petal2, Offset(-4.6f, -16f), Size(9.2f, 16f), here * c.petal2.alpha, Stroke(.8f)) }
                    drawCircle(Color(0xFFF0B44A), 3.4f, Offset.Zero, here)
                }
                if (ch > 0) at(x, yy, 0f, ch) { drawCircle(c.cherry, 12.5f, Offset.Zero, here); drawPath(DOT_GLOW, Color.White, .6f * here, pen(2.4f)) }
            }
        }
    }
    if (n == 4) {
        val z = mix(.2f, 1f, u(0f, .4f)); val open = u(.45f, .75f); val op = (1 - u(.6f, .9f)) * clamp(k * 6) * alpha
        if (op > 0) {
            listOf(HALF_L to -1f, HALF_R to 1f).forEach { (q, d) -> at(d * open * 52, open * 14, d * open * 28, z) { drawPath(q, c.cherry, op) } }
            val g = (1 - u(.4f, .55f)) * clamp(k * 6) * alpha; if (g > 0) at(0f, 0f, 0f, z) { drawPath(STALK, c.leaf2, g, pen(5f)); drawPath(GLOW, Color.White, .55f * g, pen(7f)) }
        }
        val q = u(.4f, .75f); if (q > 0) { coffeeBean(c, -31 * q, 2f, -14 * q, 1.25f * q, 0f, .35f, alpha); coffeeBean(c, 31 * q, 6f, 16 * q, 1.25f * q, 0f, .35f, alpha) }
    }
    if (n == 5) {
        val h = u(.1f, .75f, ::easeIo); val j = sin(k * 70) * 3 * sin(PI.toFloat() * clamp(k / .8f))
        coffeeBean(c, -31 + j, 14f, -14 + j, 1.25f, h, .35f + .2f * h, alpha); coffeeBean(c, 31 - j, 18f, 16 - j, 1.25f, h, .35f + .2f * h, alpha)
        val m = u(.7f, 1f); steam(steam, listOf(-24f, 2f, 28f), { -52f - it % 2 * 8 }, m, m * .6f * alpha)
    }
}

private val CUP by p("M-46 -62H46V-22C46 14 26 34 0 34C-26 34 -46 14 -46 -22Z")
private val CUP_LINE by p("M-46 -62H46V-22C46 14 26 34 0 34C-26 34 -46 14 -46 -22ZM-46 -48H-66C-72 -48 -74 -44 -74 -38C-74 -14 -60 0 -41 2M46 -48H66C72 -48 74 -44 74 -38C74 -14 60 0 41 2M0 36V62M-26 80H26M-17 62H17V80H-17Z")
private val CUP_GLOW by p("M-34 -50V-24C-34 -6 -28 6 -20 13")
/** 커피가 차는 트로피. [f] = 찬 정도, [pour] = 물줄기 */
internal fun DrawScope.trophy(f: Float, pour: Float, t: Float, c: PlantColors, line: Color, back: Color, a: Float) {
    val y = mix(34f, -54f, f); val w = sin(t * 9) * 2.2f * pour
    drawPath(CUP, back, a)
    clipPath(CUP) {
        if (pour > .02f) drawLine(c.coffee, Offset(0f, -70f), Offset(0f, y + 4), 5 * pour, alpha = a)
        if (f > .005f) drawPath(Path().apply { moveTo(-50f, y + w); quadraticTo(-25f, y - w * 2, 0f, y); quadraticTo(25f, y + w * 2, 50f, y - w); lineTo(50f, 40f); lineTo(-50f, 40f); close() }, c.coffee, a)
        drawPath(CUP_GLOW, Color.White, .28f * a, pen(7f))
    }
    drawPath(CUP_LINE, line, a, pen(7f)); if (pour > .02f) drawLine(c.coffee, Offset(0f, -118f), Offset(0f, -60f), 5 * pour, StrokeCap.Round, alpha = a)
}

/** 색종이. [u] = 0~1 */
internal fun DrawScope.confetti(o: Offset, u: Float, w: Float, cols: List<Color>, k: Float) {
    if (u <= 0 || u >= 1) return
    for (i in 0 until 46) {
        val a = i * 2.399f; val v = .45f + (i * 53 % 60) / 100f; val e = easeOut(u)
        val q = o + Offset(kotlin.math.cos(a) * v * w * .55f * e, (sin(a) * v * 170 * e - 60 * e + 260 * u * u) * k)
        translate(q.x, q.y) { rotate(i * 47 + u * 500, Offset.Zero) { scale(kotlin.math.cos(u * 14 + i) * k, k, Offset.Zero) { drawRect(cols[i % cols.size], Offset(-4f, -6f), Size(8f, 12f), clamp((1 - u) * 3)) } } }
    }
}

/** 아직 안 채운 콩 */
internal fun DrawScope.beanRing(r: Float, c: Color) = at(0f, 0f, r) { drawOval(c, Offset(-25f, -34f), Size(50f, 68f), style = pen(4.5f)); drawPath(SEAM, c, style = pen(4.5f)) }

// ---------- 목표의 콩 (시안: pour-guide mock/daily-goal) ----------
/** 병에 쌓이는 콩 열 알의 자리와 기울기 */
internal val BEANS = listOf(Triple(-20f, 70f, 40f), Triple(2f, 74f, -20f), Triple(23f, 69f, 70f), Triple(-11f, 55f, -50f), Triple(12f, 56f, 20f), Triple(-25f, 49f, 10f), Triple(26f, 48f, -30f), Triple(0f, 41f, 60f), Triple(-15f, 34f, -20f), Triple(16f, 33f, 35f))
private val JAR by p("M-38 8L-33 78Q-32 86 -24 86H24Q32 86 33 78L38 8")
private val JAR_MARK by p("M-34 46h10M-32 26h6")
/** 콩 [n]알이 든 병. [drop] = 마지막 콩이 떨어진 정도 */
internal fun DrawScope.jar(n: Int, drop: Float, c: PlantColors, line: Color, mark: Color) {
    BEANS.take(n).forEachIndexed { i, (x, y, r) -> val last = i == n - 1; val u = if (last) clamp(drop) else 1f; if (u > 0) coffeeBean(c, x, y - 90 * (1 - u * u), r - 120 * (1 - u), .3f, 1f, .4f, clamp(u * 5)) }
    drawPath(JAR_MARK, mark, style = pen(2.5f)); drawPath(JAR, line, style = pen(3f))
}
private val MUG by p("M-74 -36H74L64 62Q62 82 42 82H-42Q-62 82 -64 62Z")
private val MUG_EAR by p("M72 -16h16a26 26 0 0 1 0 52H67")
/** 커피가 [f]만큼 찬 잔 */
internal fun DrawScope.mug(f: Float, t: Float, c: PlantColors, line: Color, back: Color, steam: Color, hot: Float) {
    drawPath(MUG_EAR, line, style = pen(5f)); drawPath(MUG, back)
    if (f > 0) clipPath(MUG) { val y = mix(80f, -14f, f); val w = sin(t * 8) * 2.5f * (1 - hot); drawPath(Path().apply { moveTo(-80f, y + w); quadraticTo(-40f, y - w * 2, 0f, y); quadraticTo(40f, y + w * 2, 80f, y - w); lineTo(80f, 90f); lineTo(-80f, 90f); close() }, c.coffee) }
    drawPath(MUG, line, style = pen(5f)); drawLine(line, Offset(-90f, 104f), Offset(90f, 104f), 5f, StrokeCap.Round)
    steam(steam, listOf(-32f, 2f, 36f), { -62f - it % 2 * 6 }, hot, .7f * hot)
}
