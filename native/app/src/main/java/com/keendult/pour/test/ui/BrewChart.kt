package com.keendult.pour.test.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keendult.pour.test.data.*
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

/** 수율(가로)과 TDS(세로). 측정 전은 비율선 위의 띠, 측정하면 점 */
@Composable
private fun BrewChart(at: Spot, band: Pair<Double, Double>?, past: List<Spot>, next: Spot?, modifier: Modifier) {
    val c = pour; val tm = rememberTextMeasurer(); val st = TextStyle(fontFamily = Pretendard, fontSize = 11.sp, color = c.t2, fontFeatureSettings = TNUM); val bold = st.copy(fontWeight = FontWeight.SemiBold)
    val all = past + at + listOfNotNull(band?.let { Spot(at.ey * it.first / at.tds, it.first) }, band?.let { Spot(at.ey * it.second / at.tds, it.second) })
    val x0 = minOf(14.0, floor((all.minOf { it.ey } - .5) / 2) * 2).coerceAtLeast(0.0); val x1 = maxOf(24.0, ceil((all.maxOf { it.ey } + .5) / 2) * 2).coerceAtMost(40.0)
    val y0 = minOf(.9, floor((all.minOf { it.tds } - .05) * 10) / 10).coerceAtLeast(0.0); val y1 = maxOf(1.7, ceil((all.maxOf { it.tds } + .05) * 10) / 10).coerceAtMost(6.0)
    val go by animateFloatAsState(if (next != null) 1f else 0f, spring(dampingRatio = .7f, stiffness = 260f), label = "go")
    val scale = LocalDensity.current.fontScale
    Canvas(modifier.semantics { contentDescription = "추출 차트, " + (if (band != null) "예상 " else "") + "TDS ${at.tds.f2()}%, 수율 ${at.ey.g()}%" + (next?.let { ". 바꾸면 TDS ${it.tds.f2()}%, 수율 ${it.ey.g()}%" } ?: "") }) {
        val l = (8 + 20 * scale).dp.toPx(); val up = (4 + 14 * scale).dp.toPx(); val low = (8 + 30 * scale).dp.toPx(); val pw = size.width - l; val ph = size.height - up - low; if (pw <= 0 || ph <= 0) return@Canvas
        fun x(e: Double) = l + ((e - x0) / (x1 - x0)).toFloat() * pw
        fun y(t: Double) = up + ((y1 - t) / (y1 - y0)).toFloat() * ph
        val r = CornerRadius(6.dp.toPx()); val row = tm.measure("0", st).size.height.toFloat()
        drawRoundRect(c.well, Offset(l, up), Size(pw, ph), r)
        val sx = listOf(2, 4, 8).first { pw * it / (x1 - x0) >= tm.measure("00", st).size.width * 1.5 || it == 8 }; val sy = listOf(.2, .4, 1.0, 2.0).first { ph * it / (y1 - y0) >= row * 1.3 || it == 2.0 }
        var e = ceil(x0 / sx) * sx; while (e <= x1 + .01) { if (e > x0 && e < x1) drawLine(c.line, Offset(x(e), up), Offset(x(e), up + ph), 1.dp.toPx()); val m = tm.measure("${e.toInt()}", st); drawText(m, topLeft = Offset((x(e) - m.size.width / 2).coerceIn(0f, size.width - m.size.width), up + ph + 4.dp.toPx())); e += sx }
        var t = ceil(y0 / sy - .001) * sy; while (t <= y1 + .001) { val gy = y(t); if (gy - row / 2 > up - 1 && t > y0 + .001) { drawLine(c.line, Offset(l, gy), Offset(size.width, gy), 1.dp.toPx()); val m = tm.measure(String.format(java.util.Locale.US, "%.1f", t), st); drawText(m, topLeft = Offset(l - m.size.width - 5.dp.toPx(), gy - m.size.height / 2)) }; t += sy }
        drawText(tm.measure("TDS %", st), topLeft = Offset(0f, 0f)); tm.measure("수율 %", st).let { drawText(it, topLeft = Offset(size.width - it.size.width, size.height - it.size.height)) }
        clipRect(l, up, size.width, up + ph) {
            // 두 기준: 겹치는 데만 살짝 진하게
            val xl = x(GOOD_EY.start); val bw = x(GOOD_EY.endInclusive) - xl
            fun box(s: ClosedFloatingPointRange<Double>, col: Color, fill: Boolean) { val o = Offset(xl, y(s.endInclusive)); val z = Size(bw, y(s.start) - o.y); if (fill) drawRoundRect(c.card, o, z, r) else drawRoundRect(col, o, z, r, style = Stroke(1.4.dp.toPx())) }
            box(GOOD_US, c.sub, true); box(GOOD_EU, c.water, true); drawRect(c.water.copy(alpha = .12f), Offset(xl, y(GOOD_US.endInclusive)), Size(bw, y(GOOD_EU.start) - y(GOOD_US.endInclusive))); box(GOOD_EU, c.water, false); box(GOOD_US, c.sub, false)
            val p = 6.dp.toPx()
            fun tag(s: String, col: Color, top: Boolean, on: ClosedFloatingPointRange<Double>) { val m = tm.measure(s, bold.copy(color = col)); if (y(on.start) - y(on.endInclusive) > m.size.height + p && bw > m.size.width + 2 * p) drawText(m, topLeft = Offset(xl + bw - m.size.width - p, if (top) y(on.endInclusive) + 3.dp.toPx() else y(on.start) - m.size.height - 3.dp.toPx())) }
            tag("유럽", c.water, true, GOOD_EU); tag("북미", c.t2, false, GOOD_US)
            val k = at.ey / at.tds; drawLine(c.sub, Offset(x(y0 * k), y(y0)), Offset(x(y1 * k), y(y1)), 1.3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
            // 구석의 맛 풀이. 좁거나 글자가 커서 만나면 뺌
            val say = listOf("진하고 시기 쉬움", "진하고 쓰기 쉬움", "연하고 시기 쉬움", "연하고 쓰기 쉬움").map { tm.measure(it, st) }
            if (say.maxOf { it.size.width } * 2 + 5 * p < pw && ph > row * 9) say.forEachIndexed { i, m -> val o = Offset(if (i % 2 == 0) l + p else size.width - m.size.width - p, if (i < 2) up + p else up + ph - m.size.height - p); drawRoundRect(c.well, Offset(o.x - 3.dp.toPx(), o.y), Size(m.size.width + 6.dp.toPx(), m.size.height.toFloat()), r); drawText(m, topLeft = o) }
            past.forEach { q -> val o = Offset(x(q.ey), y(q.tds)); drawCircle(c.card, 5.dp.toPx(), o); drawCircle(c.sub, 5.dp.toPx(), o, style = Stroke(2.dp.toPx())) }
            val o = Offset(x(at.ey), y(at.tds))
            if (band != null) drawLine(c.btn.copy(alpha = .42f), Offset(x(band.first * k), y(band.first)), Offset(x(band.second * k), y(band.second)), 20.dp.toPx(), StrokeCap.Round)
            if (next != null) { val w = Offset(x(next.ey), y(next.tds)); val n = Offset(o.x + (w.x - o.x) * go, o.y + (w.y - o.y) * go); val d = hypot(n.x - o.x, n.y - o.y); if (d > 1) drawLine(c.acc, o, n, 2.4.dp.toPx()); drawCircle(c.card, 5.5.dp.toPx(), n); drawCircle(c.acc, 5.5.dp.toPx(), n, style = Stroke(2.4.dp.toPx())) }
            if (band == null) { drawCircle(c.card, 9.dp.toPx(), o); drawCircle(c.btn, 7.dp.toPx(), o) }
        }
    }
}

/** 기록의 TDS 칸. [past] = 같은 레시피로 전에 측정한 잔 */
@Composable
internal fun TdsBox(r: Record, e: Tds, past: List<Spot>, onEdit: () -> Unit) = Section(if (r.tds != null) "측정 TDS" else "예상 TDS") {
    val done = r.tds != null; val at = r.spot(e); val moves = r.moves(at); var pick by rememberSaveable(r.id, r.tds) { mutableStateOf(-1) }; val m = moves.getOrNull(pick)
    val style = MaterialTheme.typography
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        fun ey(t: Double) = Math.round(at.ey * t / at.tds)
        Text(if (done) "${at.tds.f2()}%" else "약 ${e.lo.f2()}~${e.hi.f2()}%", Modifier.alignByBaseline(), color = pour.txt, style = style.headlineSmall.copy(fontFeatureSettings = TNUM))
        Text(if (done) "수율 ${at.ey.g()}%" else "수율 ${ey(e.lo)}~${ey(e.hi)}%", Modifier.alignByBaseline(), color = pour.t2, style = style.bodyMedium.copy(fontFeatureSettings = TNUM))
    }
    val chart = @Composable { k: Modifier -> BrewChart(at, if (done) null else e.lo to e.hi, past, m?.to, k.aspectRatio(1.22f)) }
    val rest = @Composable { k: Modifier ->
        Column(k) {
            val say = if (done) at.words(past) else "이 띠 어딘가예요" to "측정하지 않아서 짐작한 자리예요. 같은 레시피끼리 비교할 때 보세요."
            Text(whole(say.first), color = pour.txt, style = style.titleMedium); Text(whole(say.second), Modifier.padding(top = 3.dp), color = pour.t2, style = style.bodyMedium)
            if (done) { val d = at.tds - e.plain; Text(whole(if (abs(d) < .03) "앱 예상 ${e.plain.f2()}%와 거의 같아요." else "앱 예상 ${e.plain.f2()}%보다 ${abs(d).f2()} ${if (d > 0) "진해요" else "연해요"}."), Modifier.padding(top = 3.dp), color = pour.t2, style = style.bodyMedium) }
            if (moves.isNotEmpty()) {
                Text("다음 잔을 바꿔 보면", Modifier.padding(top = 14.dp, bottom = 8.dp), color = pour.t2, style = style.labelLarge)
                moves.chunked(2).forEachIndexed { i, l -> Row(Modifier.fillMaxWidth().padding(top = if (i > 0) 8.dp else 0.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { l.forEachIndexed { j, v ->
                    val n = i * 2 + j; val on = pick == n
                    PressBox({ pick = if (on) -1 else n }, Modifier.weight(1f).fillMaxHeight().heightIn(min = 46.dp).semantics { selected = on }, shape = RoundedCornerShape(12.dp), contentColor = if (on) pour.acc else pour.txt, border = BorderStroke(if (on) 2.dp else 1.dp, if (on) pour.acc else pour.line)) {
                        Box(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp), Alignment.Center) { Text(whole(v.name), textAlign = TextAlign.Center, style = style.labelLarge) }
                    }
                } } }
                Text(whole(if (m == null) "하나를 누르면 어디로 움직일지 보여요." else if (done) "TDS ${at.tds.f2()} → 약 ${m.to.tds.f2()}%, 수율 ${at.ey.g()} → 약 ${m.to.ey.g()}%" else { val t = m.to.tds - at.tds; val y = m.to.ey - at.ey; "TDS는 약 ${abs(t).f2()} ${if (t > 0) "진해지고" else "연해지고"}, 수율은 " + if (abs(y) < .05) "거의 그대로예요." else "약 ${abs(y).g()} ${if (y > 0) "올라요" else "내려가요"}." }),
                    Modifier.padding(top = 10.dp), color = pour.txt, style = style.bodyMedium.copy(fontFeatureSettings = TNUM), minLines = 2)
            }
            LineButton(if (done) "측정값 고치기" else "TDS 측정값 적기", onEdit, Modifier.fillMaxWidth().padding(top = 8.dp))
            Note(whole((if (done) "이 측정은 다음 예상을 고치는 데 쓰여요. " else if (e.times > 0) "내 측정 ${e.times}번으로 보정했어요. " else "") + "두 칸은 SCA 문서에 나온 북미와 유럽 기준이고, 맛 풀이는 더블블룸이 붙인 말이에요."))
            if (e.factors.isNotEmpty()) Note(whole(e.factors))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        if (maxWidth >= 540.dp) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { chart(Modifier.weight(1.1f)); rest(Modifier.weight(1f)) }
        else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { chart(Modifier.fillMaxWidth()); rest(Modifier.fillMaxWidth()) }
    }
}
