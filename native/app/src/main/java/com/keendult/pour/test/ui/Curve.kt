package com.keendult.pour.test.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keendult.pour.test.data.clock
import androidx.compose.ui.graphics.PathEffect
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.Duo
import com.keendult.pour.test.scale.Game
import com.keendult.pour.test.scale.Train
import com.keendult.pour.test.scale.Ghost
import com.keendult.pour.test.scale.Sample
import com.keendult.pour.test.scale.weightAt
import com.keendult.pour.test.scale.flows
import com.keendult.pour.test.scale.smooth
import kotlin.math.ceil
import kotlin.math.max

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.input.pointer.pointerInput

/** 무게(파랑)·유량(청록) 곡선. 축이 바뀔 때 뚝 끊기지 않고 부드럽게 늘어남 */
@Composable
fun Curve(samples: List<Sample>, modifier: Modifier = Modifier, empty: String = "타이머가 돌면 곡선이 그려져요", recipe: Recipe? = null, duo: Duo? = null, ghost: Ghost? = null, /** 짚은 시각과, 끌 때 부를 것 */ at: Double? = null, /** 지난 추출: 회색 점선 */ gaps: List<com.keendult.pour.test.scale.Gap> = emptyList(), past: Boolean = false, onAt: ((Double) -> Unit)? = null) {
    val c = pour.let { if (past) it.copy(water = it.sub, flow = it.sub.copy(alpha = .6f)) else it }
    val s = remember(samples) { smooth(samples) }
    val f = remember(samples, gaps) { flows(s, gaps) }
    val last = s.lastOrNull()?.t ?: 0.0
    val plan = remember(recipe?.pours) { recipe?.let(::planOf).orEmpty() }
    // 고인 물 = 부은 물 - 커피액 - 가루가 머금은 물
    val held = remember(s, duo) { if (duo == null || duo.cs.size < 2) null else s.map { val w = max(0.0, it.w - duo.beans); max(0.0, w - weightAt(duo.cs, it.t) - minOf(duo.hold, w * .9)) } }
    val planEnd = if (plan.isEmpty()) 0.0 else recipe?.endMax ?: plan.last().last().t
    val planTop = recipe?.pours?.last()?.top ?: 0.0
    val tTo = max(30.0, ceil((max(max(last, ghost?.t ?: 0.0), planEnd - 5) + 5) / 30) * 30).toFloat()
    val wTo = max(50.0, ceil(max(max(planTop, max(ghost?.w ?: 0.0, duo?.band?.second ?: 0.0)), s.maxOfOrNull { it.w } ?: 0.0) * 1.1 / 50) * 50).toFloat()
    val fTo = max(6.0, ceil((f.maxOrNull() ?: 0.0) * 1.15 / 2) * 2).toFloat()
    val soft = spring<Float>(stiffness = 180f)
    val tMax by animateFloatAsState(tTo, soft, label = "t")
    val wMax by animateFloatAsState(wTo, soft, label = "w")
    val fMax by animateFloatAsState(fTo, soft, label = "f")
    val tm = rememberTextMeasurer()
    val st = TextStyle(fontFamily = Pretendard, fontSize = 11.sp, color = c.sub, fontFeatureSettings = TNUM)

    Box(modifier, contentAlignment = Alignment.Center) {
        if (s.size < 2 && recipe == null && ghost == null) { Text(empty, color = c.sub, style = MaterialTheme.typography.bodySmall); return@Box }
        val touch = if (onAt == null) Modifier else Modifier.pointerInput(tTo) {
            fun go(px: Float) { val l = 34.dp.toPx(); onAt(((px - l) / (size.width - l - 26.dp.toPx()) * tTo).toDouble().coerceIn(0.0, last)) }
            awaitEachGesture { val d = awaitFirstDown(); go(d.position.x); val m = awaitHorizontalTouchSlopOrCancellation(d.id) { x, _ -> x.consume(); go(x.position.x) }; if (m != null) horizontalDrag(m.id) { go(it.position.x); it.consume() } }
        }
        // 방금 끝난 결과에서는 원의 점들이 선으로 바뀐 다음에 선이 나타남
        val land = LocalLanding.current; val den = LocalDensity.current
        val spot = land?.second?.let { x -> Modifier.onGloballyPositioned { val q = it.boundsInWindow(); x.tTo = tTo; x.wTo = wTo; x.line = s; x.plot = with(den) { Rect(q.left + 34.dp.toPx(), q.top + 8.dp.toPx(), q.right - 26.dp.toPx(), q.bottom - 20.dp.toPx()) } } } ?: Modifier
        Canvas(Modifier.fillMaxSize().then(touch).then(spot)) {
            val lineOn = land?.first?.let { part01(it.t, .72f, .95f) } ?: 1f; val flowUp = land?.first?.let { part01(it.t, .6f, 1f, ::easeOut) } ?: 1f
            val l = 34.dp.toPx(); val r = 26.dp.toPx(); val top = 8.dp.toPx(); val b = 20.dp.toPx()
            val pw = size.width - l - r; val ph = size.height - top - b
            if (pw <= 0 || ph <= 0) return@Canvas
            fun x(t: Double) = l + (t / tMax).toFloat() * pw
            fun y(w: Double) = top + ph - (w / wMax).toFloat() * ph
            fun yf(v: Double) = top + ph - (v / fMax).toFloat() * ph * flowUp
            for (i in 0..2) {
                val gy = top + ph * i / 2
                drawLine(c.line, Offset(l, gy), Offset(l + pw, gy), 1.dp.toPx())
                val a = tm.measure("${Math.round(wTo * (1 - i / 2f))}", st)
                drawText(a, topLeft = Offset(l - 5.dp.toPx() - a.size.width, gy - a.size.height / 2))
                if (held != null) continue
                val z = tm.measure("${Math.round(fTo * (1 - i / 2f))}", st)
                drawText(z, c.flow, Offset(l + pw + 5.dp.toPx(), gy - z.size.height / 2))
            }
            val gap = if (tTo > 240) 60 else if (tTo > 120 && pw < 420.dp.toPx()) 60 else 30
            var t = 0
            while (t <= tMax + 0.5f) {
                val a = tm.measure(clock(t.toDouble()), st)
                drawText(a, topLeft = Offset(x(t.toDouble()) - a.size.width / 2, size.height - a.size.height))
                t += gap
            }
            // 레시피 목표: 점선 (정한 시각이 없는 푸어는 목표 높이만)
            val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
            if (plan.isNotEmpty()) plan.forEach { l -> drawPath(Path().apply { l.forEachIndexed { i, p -> if (i == 0) moveTo(x(p.t), y(p.w)) else lineTo(x(p.t), y(p.w)) } }, c.sub.copy(alpha = .75f), style = Stroke(1.5.dp.toPx(), pathEffect = dash)) }
            else recipe?.pours?.forEach { drawLine(c.sub.copy(alpha = .5f), Offset(l, y(it.target)), Offset(l + pw, y(it.target)), 1.dp.toPx(), pathEffect = dash) }
            // 앱이 꺼져 재지 못한 구간은 이어 그리지 않고 점선으로
            fun cut(l: List<Sample>, i: Int) = i > 0 && gaps.any { q -> val m = (q.from + q.to) / 2; l[i - 1].t <= m && m < l[i].t }
            gaps.forEach { q -> drawRect(c.sub.copy(alpha = .13f), Offset(x(q.from), top), androidx.compose.ui.geometry.Size(x(q.to) - x(q.from), ph)) }
            fun path(l: List<Sample>) = Path().apply { l.forEachIndexed { i, p -> if (i == 0 || cut(l, i)) moveTo(x(p.t), y(p.w)) else lineTo(x(p.t), y(p.w)) } }
            ghost?.let { drawPath(path(it.s), c.sub.copy(alpha = .8f), style = Stroke(2.dp.toPx(), pathEffect = dash)) }
            duo?.band?.let { (lo, hi) ->
                if (hi > lo) drawRect(c.amber.copy(alpha = .15f), Offset(l, y(hi)), androidx.compose.ui.geometry.Size(pw, y(lo) - y(hi)))
                drawLine(c.amber, Offset(l, y(lo)), Offset(l + pw, y(lo)), 1.2.dp.toPx(), pathEffect = dash)
            }
            duo?.openT?.let { drawLine(c.amber, Offset(x(it), top), Offset(x(it), top + ph), 1.dp.toPx(), pathEffect = dash); drawText(tm.measure("열기", st), c.amber, Offset(x(it) + 3.dp.toPx(), top)) }
            if (s.size < 2) return@Canvas
            for (i in 1 until s.size) if (cut(s, i)) drawLine(c.water, Offset(x(s[i - 1].t), y(s[i - 1].w)), Offset(x(s[i].t), y(s[i].w)), 2.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())))
            if (held != null) {
                drawPath(Path().apply { moveTo(x(s[0].t), y(0.0)); s.forEachIndexed { i, p -> lineTo(x(p.t), y(held[i])) }; lineTo(x(last), y(0.0)); close() }, c.txt.copy(alpha = .2f))
                drawPath(path(s), c.water, lineOn, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path(duo!!.cs), c.amber, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                return@Canvas
            }
            val area = Path().apply { moveTo(x(s[0].t), yf(0.0)); s.forEachIndexed { i, p -> if (cut(s, i)) { lineTo(x(s[i - 1].t), yf(0.0)); lineTo(x(p.t), yf(0.0)) } else lineTo(x(p.t), yf(f[i])) }; lineTo(x(last), yf(0.0)); close() }
            drawPath(area, c.flow.copy(alpha = .15f))
            fun line(col: Color, w: Float, a: Float = 1f, v: (Int) -> Float) =
                drawPath(Path().apply { s.forEachIndexed { i, p -> if (i == 0 || cut(s, i)) moveTo(x(p.t), v(i)) else lineTo(x(p.t), v(i)) } }, col, a, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
            line(c.flow, 1.5.dp.toPx()) { yf(f[it]) }
            line(c.water, 2.4.dp.toPx(), lineOn) { y(s[it].w) }
            if (at != null) { drawLine(c.txt, Offset(x(at), top), Offset(x(at), top + ph), 1.dp.toPx()); drawCircle(c.txt, 4.5.dp.toPx(), Offset(x(at), y(weightAt(s, at)))) }
        }
    }
}

@Composable
fun CurveCard(samples: List<Sample>, modifier: Modifier = Modifier, recipe: Recipe? = null, duo: Duo? = null, ghost: Ghost? = null, gaps: List<com.keendult.pour.test.scale.Gap> = emptyList()) {
    val c = pour
    // 아주 낮으면 색 이름 줄을 빼고 곡선에 다 줌
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) { val names = maxHeight >= 92.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale; Column(
        Modifier.fillMaxWidth().then(if (constraints.hasBoundedHeight) Modifier.fillMaxHeight() else Modifier).background(c.card, RoundedCornerShape(16.dp)).border(1.dp, c.line, RoundedCornerShape(16.dp)).padding(if (names) 12.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Curve(samples, Modifier.fillMaxWidth().weight(1f), recipe = recipe, duo = duo, ghost = ghost, gaps = gaps)
        if (names) Row(Modifier.align(Alignment.CenterHorizontally), Arrangement.spacedBy(16.dp)) { Key("무게", c.water); if (duo != null) { Key("고인 물", c.txt.copy(alpha = .35f)); Key("커피액", c.amber) } else Key("유량", c.flow); if (recipe != null) Key("목표", c.sub); if (ghost != null) Key("따라갈 기록", c.sub) }
    } }
}

@Composable
private fun Key(s: String, col: Color) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Box(Modifier.size(12.dp, 3.dp).background(col, RoundedCornerShape(2.dp)))
    Text(s, color = pour.t2, style = MaterialTheme.typography.bodySmall)
}

/**
 * 목표를 보여 주는 점선들. 붓는 빠르기는 레시피에 거의 안 적혀 있어서 지어내지 않고, 푸어마다 그 시간 동안의 목표 무게만 가로로 그음.
 * 글에 '초당 N g'이 적힌 푸어만 그 빠르기로 비스듬히 올라감. 정한 시각이 없는 푸어가 있으면 빈 목록(높이만 그림)
 */
internal fun planOf(r: Recipe): List<List<Sample>> {
    if (r.free) return emptyList()
    var prev = 0.0
    return r.pours.mapIndexed { i, p ->
        val a = p.at!!; val next = r.pours.getOrNull(i + 1)?.at ?: max(a + 20, r.endMax ?: 0.0)
        val up = p.rate?.let { a + (p.target - prev) / it }?.takeIf { it < next }
        (if (up != null) listOf(Sample(a, prev), Sample(up, p.target), Sample(next, p.target)) else listOf(Sample(a, p.target), Sample(next, p.target))).also { prev = p.target }
    }
}

/** 목록에 넣는 작은 곡선 */
@Composable
fun Spark(samples: List<Sample>, modifier: Modifier = Modifier) {
    val col = pour.water
    Canvas(modifier) {
        val tm = samples.lastOrNull()?.t ?: return@Canvas
        val wm = samples.maxOf { it.w }
        if (tm <= 0 || wm <= 0) return@Canvas
        val p = Path()
        samples.forEachIndexed { i, s ->
            val x = (s.t / tm).toFloat() * size.width; val y = size.height * (1 - (s.w / wm).toFloat() * .94f) - 1
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, col, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** 유량 연습 그래프: 점선이 목표, 청록이 내 유량. 세로 눈금은 목표에 쓰는 유량만 */
@Composable
fun FlowCurve(game: Game, flow: List<Sample>, modifier: Modifier = Modifier, /** 지금 시각 */ now: Double? = null, /** 구간마다 목표 숫자 */ marks: Boolean = true) {
    val c = pour; val tm = rememberTextMeasurer(); val st = TextStyle(fontFamily = Pretendard, fontSize = 11.sp, color = c.sub, fontFeatureSettings = TNUM)
    Canvas(modifier) {
        val l = 24.dp.toPx(); val r = 12.dp.toPx(); val top = (if (marks) 14 else 6).dp.toPx(); val b = 20.dp.toPx(); val pw = size.width - l - r; val ph = size.height - top - b
        if (pw <= 0 || ph <= 0) return@Canvas
        val long = Train.long(game); val lv = Train.levels(game); val hi = lv.last() + 2
        fun x(t: Double) = l + (t / long).toFloat().coerceIn(0f, 1f) * pw
        fun y(v: Double) = top + ph - (v.coerceIn(0.0, hi) / hi).toFloat() * ph
        lv.forEach { v -> drawLine(c.line, Offset(l, y(v)), Offset(l + pw, y(v)), 1.dp.toPx()); if (marks || v == 0.0 || v == lv.last()) { val a = tm.measure("${Math.round(v)}", st); drawText(a, topLeft = Offset(l - 6.dp.toPx() - a.size.width, y(v) - a.size.height / 2)) } }
        for (i in 0..4) { val t = long * i / 4; val a = tm.measure(if (i == 4) "${Math.round(t)}초" else "${Math.round(t)}", st); drawText(a, topLeft = Offset((x(t) - a.size.width / 2).coerceAtMost(size.width - a.size.width), size.height - a.size.height)) }
        val parts = Train.of(game)
        drawPath(Path().apply { parts.forEachIndexed { i, (a, z, v) -> if (i == 0) moveTo(x(a), y(v)) else lineTo(x(a), y(v)); lineTo(x(z), y(v)) } }, c.sub, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
        if (flow.size > 1) drawPath(Path().apply { flow.forEachIndexed { i, p -> if (i == 0) moveTo(x(p.t), y(p.w)) else lineTo(x(p.t), y(p.w)) } }, c.flow, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (now != null) drawLine(c.acc, Offset(x(now), top), Offset(x(now), top + ph), 1.5.dp.toPx())
        if (marks) parts.forEach { (a, z, v) -> if (v > 0) { val on = now != null && now >= a && now < z; val m = tm.measure("${Math.round(v)}", st.copy(fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = if (on) c.acc else c.txt)); drawText(m, topLeft = Offset(x((a + z) / 2) - m.size.width / 2, y(v) - m.size.height - 3.dp.toPx())) } }
    }
}
