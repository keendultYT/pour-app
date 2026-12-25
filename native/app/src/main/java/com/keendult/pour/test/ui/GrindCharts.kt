package com.keendult.pour.test.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keendult.pour.test.data.coarseness
import com.keendult.pour.test.data.n
import com.keendult.pour.test.grind.GrindCore
import com.keendult.pour.test.grind.GrindStats
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10

fun um(v: Double): String = "%,d".format(Locale.US, Math.round(v))
private const val LO = 150.0
private const val HI = 2600.0
private const val BINS = 30

/** 크기 분포 (부피 기준). 세모 = 가운데 크기 */
@Composable
fun GrindCurve(l: List<Pair<DoubleArray, GrindStats>>, colors: List<Color>, modifier: Modifier = Modifier) {
    val c = pour; val tm = rememberTextMeasurer(); val st = TextStyle(fontFamily = Pretendard, fontSize = 12.sp, color = c.sub, fontFeatureSettings = TNUM)
    val y = remember(l) { l.map { (d, _) -> var h = GrindCore.histogram(d, LO, HI, BINS); repeat(2) { val f = h; h = DoubleArray(BINS) { i -> ((f.getOrElse(i - 1) { 0.0 }) + 2 * f[i] + (f.getOrElse(i + 1) { 0.0 })) / 4 } }; h } }
    Canvas(modifier.clearAndSetSemantics { contentDescription = "크기 분포 그래프. " + l.joinToString { "가운데 크기 ${um(it.second.d50)}마이크로미터" } }) {
        val foot = tm.measure("0", st).size.height + 6.dp.toPx(); val h = size.height - foot; val mx = y.maxOfOrNull { it.max() }?.takeIf { it > 0 } ?: return@Canvas
        fun x(v: Double) = ((log10(v) - log10(LO)) / (log10(HI) - log10(LO)) * size.width).toFloat()
        fun yy(v: Double) = (h - v / mx * (h - 10.dp.toPx())).toFloat()
        for (v in listOf(200.0, 500.0, 1000.0, 2000.0)) { drawLine(c.line, Offset(x(v), 0f), Offset(x(v), h), 1.dp.toPx()); val t = tm.measure(um(v), st); drawText(t, topLeft = Offset(x(v) - t.size.width / 2, size.height - t.size.height)) }
        drawLine(c.line, Offset(0f, h), Offset(size.width, h), 1.dp.toPx())
        y.forEachIndexed { k, b ->
            val col = colors[k % colors.size]; val p = Path().apply { b.forEachIndexed { i, v -> val a = (i + .5f) / BINS * size.width; if (i == 0) moveTo(a, yy(v)) else lineTo(a, yy(v)) } }
            if (l.size == 1) drawPath(Path().apply { addPath(p); lineTo(size.width, h); lineTo(0f, h); close() }, col.copy(alpha = .18f))
            drawPath(p, col, style = Stroke(2.4.dp.toPx(), join = StrokeJoin.Round, pathEffect = if (k == 1) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 4.dp.toPx())) else null))
            val m = x(l[k].second.d50.coerceIn(LO, HI)); val r = 5.dp.toPx(); drawPath(Path().apply { moveTo(m, h); lineTo(m - r, h + r * 1.4f); lineTo(m + r, h + r * 1.4f); close() }, col)
        }
    }
}

/** 200~2000µm 가운데 어디쯤인지 */
@Composable
fun GrindBar(v: Double, modifier: Modifier = Modifier) {
    fun at(u: Double) = log10(u / 200).toFloat().coerceIn(0f, 1f)
    BoxWithConstraints(modifier.fillMaxWidth().height(18.dp).clearAndSetSemantics { contentDescription = coarseness(v) }) {
        Box(Modifier.offset(y = 5.dp).fillMaxWidth().height(8.dp).background(pour.line, CircleShape))
        Box(Modifier.offset(x = (maxWidth - 18.dp) * at(v)).size(18.dp).background(pour.card, CircleShape)) { Box(Modifier.offset(3.dp, 3.dp).size(12.dp).background(pour.btn, CircleShape)) }
    }
    Layout({ for (t in listOf("에스프레소", "핸드드립", "프레스")) Text(t, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false) }, Modifier.fillMaxWidth()) { m, k ->
        val p = m.map { it.measure(k.copy(minWidth = 0)) }; val w = k.maxWidth
        layout(w, p.maxOf { it.height }) { listOf(at(400.0), at(1050.0), 1f).forEachIndexed { i, a -> p[i].place((w * a - p[i].width / 2f).toInt().coerceIn(0, (w - p[i].width).coerceAtLeast(0)), 0) } }
    }
}

/** 분쇄도 숫자(가로)와 크기(세로). 점선 = 맞추고 싶은 크기 */
@Composable
fun MillGraph(pts: List<Pair<Double, Double>>, target: Double, at: Double?, modifier: Modifier = Modifier) {
    val c = pour; val tm = rememberTextMeasurer(); val st = TextStyle(fontFamily = Pretendard, fontSize = 12.sp, color = c.sub, fontFeatureSettings = TNUM)
    Canvas(modifier.clearAndSetSemantics { contentDescription = "분쇄도와 크기 그래프. " + pts.joinToString { "${it.first.n()}번 ${um(it.second)}" } }) {
        if (pts.isEmpty()) return@Canvas
        val foot = tm.measure("0", st).size.height + 8.dp.toPx(); val left = tm.measure("2,000", st).size.width + 8.dp.toPx(); val h = size.height - foot
        val xs = pts.map { it.first } + listOfNotNull(at); val gap = ((xs.max() - xs.min()) * .12).coerceAtLeast(.5); val x0 = xs.min() - gap; val x1 = xs.max() + gap
        val ys = pts.map { it.second } + target; val y0 = floor((ys.min() - 60) / 200) * 200; val y1 = ceil((ys.max() + 60) / 200) * 200
        fun x(v: Double) = (left + (v - x0) / (x1 - x0) * (size.width - left - 8.dp.toPx())).toFloat()
        fun y(v: Double) = (h - (v - y0) / (y1 - y0) * (h - 8.dp.toPx())).toFloat()
        val step = if (y1 - y0 > 1000) 400 else 200; var v = y0
        while (v <= y1) { drawLine(c.line, Offset(left, y(v)), Offset(size.width, y(v)), 1.dp.toPx()); val t = tm.measure(um(v), st); drawText(t, topLeft = Offset(left - 6.dp.toPx() - t.size.width, y(v) - t.size.height / 2)); v += step }
        drawPath(Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(x(p.first), y(p.second)) else lineTo(x(p.first), y(p.second)) } }, c.txt, style = Stroke(2.dp.toPx()))
        var end = -1f
        pts.forEach { p -> drawCircle(c.txt, 4.5.dp.toPx(), Offset(x(p.first), y(p.second))); val t = tm.measure(p.first.n(), st); val a = x(p.first) - t.size.width / 2; if (a > end) { drawText(t, topLeft = Offset(a, size.height - t.size.height)); end = a + t.size.width + 4.dp.toPx() } }
        if (at != null) { drawPath(Path().apply { moveTo(left, y(target)); lineTo(x(at), y(target)); lineTo(x(at), h) }, c.acc, style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))); drawCircle(c.btn, 6.dp.toPx(), Offset(x(at), y(target))) }
    }
}
