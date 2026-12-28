package com.keendult.pour.test.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keendult.pour.test.Cue
import com.keendult.pour.test.ScaleViewModel
import com.keendult.pour.test.ShotSet
import com.keendult.pour.test.ShotUi
import com.keendult.pour.test.Sounds
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.n
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.MACHINES
import com.keendult.pour.test.scale.Shot
import com.keendult.pour.test.scale.ShotPoint
import com.keendult.pour.test.scale.shotName
import com.keendult.pour.test.scale.shotTds
import kotlin.math.abs
import kotlin.math.ceil

/** 저울 칩 옆의 압력센서. 붙으면 톡 나옴 */
@Composable
internal fun GaugeChip(on: Boolean, onClick: () -> Unit) = AnimatedVisibility(
    on, enter = expandHorizontally(spring(dampingRatio = .8f, stiffness = 320f), Alignment.End) + fadeIn() + scaleIn(spring(dampingRatio = .5f, stiffness = 380f), .5f), exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut() + scaleOut(targetScale = .8f),
) {
    PressBox(onClick, Modifier.heightIn(min = 32.dp).semantics { contentDescription = "압력센서 연결됨" }, shape = CircleShape, color = pour.card, border = BorderStroke(1.dp, pour.line)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 5.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(pour.green, CircleShape)); Text("압력", color = pour.t2, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        }
    }
}

/** 어떤 샷인지: 누르면 고르는 창. 레시피 고르기와 같은 자리와 모양 */
@Composable
internal fun ShotLine(s: ShotUi, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(
        Modifier.pressScale(src).clickable(src, null, enabled = !s.running, onClickLabel = "샷 정하기", role = Role.Button, onClick = onClick).heightIn(min = 36.dp).padding(horizontal = 8.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Glyph(Ico.gauge, null, 20.dp, pour.acc)
        Text(s.set.machine + " · " + s.set.dose.n() + "g" + if (s.weight != null) " → ${s.set.out.n()}g" else "", color = pour.txt, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 원 아래의 할 일: 크게 한 줄, 작게 한 줄 */
@Composable
internal fun ShotHint(s: ShotUi, modifier: Modifier = Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(s.todo, color = if (s.lost) pour.red else if (s.full) pour.green else pour.acc, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
    Text(s.say, Modifier.heightIn(min = 22.dp).fillMaxWidth(), color = pour.t2, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.Center)
}

private const val HIDE_P = 1; private const val HIDE_W = 2; private const val HIDE_F = 4
/**
 * 압력(주황, 왼쪽 눈금)과 커피(파랑, 오른쪽 눈금), 유량(청록, 압력 12가 6g/s). 지난 샷의 압력은 회색 점선.
 * 압력과 무게는 센서가 보낸 값 그대로, 유량만 다듬음([com.keendult.pour.test.scale.flowed]). 가로는 샷 길이에 맞춤. [at] = 눌러서 읽는 시각, [hide] = 숨긴 선
 */
@Composable
internal fun ShotCurve(points: List<ShotPoint>, target: Double, modifier: Modifier = Modifier, past: List<ShotPoint> = emptyList(), cup: Boolean = points.any { it.w != null }, at: Double? = null, hide: Int = 0, onAt: ((Double) -> Unit)? = null) {
    val c = pour; val tm = rememberTextMeasurer(); val st = TextStyle(fontFamily = Pretendard, fontSize = 11.sp, color = c.t2, fontFeatureSettings = TNUM)
    val soft = spring<Float>(stiffness = 180f); val top = maxOf(target, points.maxOfOrNull { it.w ?: 0.0 } ?: 0.0)
    val tTo = maxOf(20.0, ceil((maxOf(points.lastOrNull()?.t ?: 0.0, past.lastOrNull()?.t ?: 0.0) + .6) / 5) * 5); val bTo = if (maxOf(points.maxOfOrNull { it.bar } ?: 0.0, past.maxOfOrNull { it.bar } ?: 0.0) > 12) 16 else 12
    val gStep = when { top > 160 -> 50; top > 55 -> 20; else -> 10 }; val wTo = ceil(top * 1.08 / gStep).coerceAtLeast(1.0) * gStep; val fTo = if ((points.maxOfOrNull { it.f ?: 0.0 } ?: 0.0) > bTo / 2.0) bTo.toDouble() else bTo / 2.0
    val tMax by animateFloatAsState(tTo.toFloat(), soft, label = "t"); val bMax by animateFloatAsState(bTo.toFloat(), soft, label = "b"); val wMax by animateFloatAsState(wTo.toFloat(), soft, label = "w"); val fMax by animateFloatAsState(fTo.toFloat(), soft, label = "f")
    val den = LocalDensity.current; val l = with(den) { (8 + 16 * fontScale).dp.toPx() }; val r = with(den) { (if (cup) 8f + 22 * fontScale else 10f).dp.toPx() }
    val pick by androidx.compose.runtime.rememberUpdatedState(onAt); val end = tTo
    val touch = if (onAt == null) Modifier else Modifier.pointerInput(end, l, r) {
        fun go(x: Float) { val w = size.width - l - r; if (w > 0) pick?.invoke(((x - l) / w).coerceIn(0f, 1f) * end) }
        awaitEachGesture {   // 톡 누르거나 옆으로 끌면 읽고, 위아래로 밀면 화면이 움직임
            val d = awaitFirstDown(requireUnconsumed = false); go(d.position.x)
            val s = awaitHorizontalTouchSlopOrCancellation(d.id) { c, _ -> c.consume(); go(c.position.x) } ?: return@awaitEachGesture
            horizontalDrag(s.id) { it.consume(); go(it.position.x) }
        }
    }
    Canvas(modifier.then(touch).semantics { contentDescription = "압력 그래프" + if (cup) "와 커피 무게, 유량" else "" }) {
        val up = 8.dp.toPx(); val b = (6 + 14 * fontScale).dp.toPx(); val pw = size.width - l - r; val ph = size.height - up - b
        if (pw <= 0 || ph <= 0) return@Canvas
        fun x(t: Double) = l + (t / tMax).toFloat().coerceIn(0f, 1f) * pw
        fun y(v: Double) = up + ph - (v / bMax).toFloat() * ph
        fun yw(v: Double) = up + ph - (v / wMax).toFloat().coerceAtMost(1f) * ph
        fun yf(v: Double) = up + ph - (v / fMax).toFloat().coerceAtMost(1f) * ph
        // 글자끼리 겹치지 않게 눈금 숫자는 자리만큼만
        val row = tm.measure("0", st).size.height * 1.15f
        val say = listOf(2, 4, 6, 12).first { it == 12 || bTo % it == 0 && ph * it / bTo >= row }
        for (v in 0..bTo step 2) { val gy = y(v.toDouble()); drawLine(c.line.copy(alpha = c.line.alpha * if (v % 4 == 0) 1f else .5f), Offset(l, gy), Offset(l + pw, gy), 1.dp.toPx()); if (v % say == 0) { val a = tm.measure("$v", st); drawText(a, c.acc, Offset(l - 6.dp.toPx() - a.size.width, gy - a.size.height / 2)) } }
        val sec = if (tTo > 120) 30 else if (tTo > 50) 10 else 5; val wide = tm.measure("0:00", st).size.width * 1.35f; val each = if (pw * sec / tTo.toFloat() >= wide) sec else if (pw * sec * 2 / tTo.toFloat() >= wide) sec * 2 else sec * 4
        for (s in 0..tTo.toInt() step sec) { val gx = x(s.toDouble()); drawLine(c.line.copy(alpha = c.line.alpha * .5f), Offset(gx, up), Offset(gx, up + ph), 1.dp.toPx()); if (s % each == 0) { val a = tm.measure(clock(s.toDouble()), st); drawText(a, topLeft = Offset((gx - a.size.width / 2).coerceIn(0f, size.width - a.size.width), size.height - a.size.height)) } }
        val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())); val seeW = cup && hide and HIDE_W == 0
        if (cup) {
            var g = gStep; while (ph * g / wTo < row) g += gStep
            for (v in 0..wTo.toInt() step g) { val a = tm.measure("$v", st); drawText(a, c.water, Offset(l + pw + 5.dp.toPx(), yw(v.toDouble()) - a.size.height / 2)) }
            if (seeW) drawLine(c.water.copy(alpha = .6f), Offset(l, yw(target)), Offset(l + pw, yw(target)), 1.2.dp.toPx(), pathEffect = dash)
        }
        fun line(p: List<ShotPoint>, f: (ShotPoint) -> Float) = Path().apply { p.forEachIndexed { i, q -> if (i == 0) moveTo(x(q.t), f(q)) else lineTo(x(q.t), f(q)) } }
        fun pen(w: Float) = Stroke(w.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (past.size > 1) drawPath(line(past) { y(it.bar) }, c.sub.copy(alpha = .8f), style = Stroke(1.6.dp.toPx(), pathEffect = dash))
        if (points.size < 2) return@Canvas
        val seeP = hide and HIDE_P == 0; val w = points.filter { it.w != null }
        if (seeP) drawPath(line(points) { y(it.bar) }.apply { lineTo(x(points.last().t), y(0.0)); lineTo(x(points.first().t), y(0.0)); close() }, c.btn.copy(alpha = .12f))
        if (cup && hide and HIDE_F == 0 && w.size > 1) drawPath(line(w) { yf(it.f ?: 0.0) }, c.flow, style = pen(1.7f))
        if (seeW && w.size > 1) drawPath(line(w) { yw(it.w!!) }, c.water, style = pen(2.2f))
        if (seeP) drawPath(line(points) { y(it.bar) }, c.acc, style = pen(2.3f))
        val q = at?.let { t -> points.minByOrNull { abs(it.t - t) } } ?: return@Canvas; val qx = x(q.t)
        drawLine(c.txt, Offset(qx, up), Offset(qx, up + ph), 1.2.dp.toPx())
        fun dot(gy: Float, col: Color) { drawCircle(col, 5.5.dp.toPx(), Offset(qx, gy)); drawCircle(c.card, 3.dp.toPx(), Offset(qx, gy)) }
        if (cup) { if (hide and HIDE_F == 0) q.f?.let { dot(yf(it), c.flow) }; if (seeW) q.w?.let { dot(yw(it), c.water) } }; if (seeP) dot(y(q.bar), c.acc)
    }
}

/** 눌러서 그 순간의 값을 읽는 그래프. 아래 칸에 값이 나오고, 칸을 누르면 그 선을 숨김 */
@Composable
internal fun ShotReader(points: List<ShotPoint>, target: Double, past: List<ShotPoint>, cup: Boolean, height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(10.dp)) {
    var hide by rememberSaveable { mutableStateOf(0) }; var at by rememberSaveable { mutableStateOf(-1.0) }
    val t = if (at >= 0) at else points.maxByOrNull { it.bar }?.t ?: 0.0; val q = points.minByOrNull { abs(it.t - t) } ?: return@Column
    ShotCurve(points, target, Modifier.fillMaxWidth().height(height), past, cup, t, hide) { at = it.coerceAtMost(points.last().t) }
    com.keendult.pour.test.Capped(com.keendult.pour.test.tight(340)) { Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(6.dp)) {
        val m = Modifier.weight(1f).fillMaxHeight().heightIn(min = 52.dp)
        @Composable fun two(name: String, v: String, col: Color?) = Column(Modifier.fillMaxSize().padding(vertical = 6.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { if (col != null) Box(Modifier.size(9.dp, 3.dp).background(col, RoundedCornerShape(2.dp))); Text(name, color = pour.t2, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false) }
            Text(v, color = pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
        }
        Box(m.background(pour.well, RoundedCornerShape(12.dp))) { two("시간", "${q.t.g()}초", null) }
        @Composable fun key(name: String, v: String, col: Color, bit: Int) { val on = hide and bit == 0; PressBox({ hide = hide xor bit }, m.semantics { contentDescription = "$name $v, 선 ${if (on) "숨기기" else "보이기"}" }.alpha(if (on) 1f else .5f), shape = RoundedCornerShape(12.dp), color = pour.card, border = BorderStroke(1.dp, pour.line)) { two(name, v, col) } }
        key("압력", "${q.bar.g()}bar", pour.acc, HIDE_P)
        if (cup) { key("커피", "${(q.w ?: 0.0).g()}g", pour.water, HIDE_W); key("유량", "${(q.f ?: 0.0).g()}g/s", pour.flow, HIDE_F) }
    } }
}

/** 예상 TDS. 측정값을 적으면 다음부터 내 머신에 맞춰짐 */
@Composable
internal fun ShotTdsBox(dose: Double, out: Double, machine: String, tds: Double?, past: List<Shot>, id: String?, modifier: Modifier = Modifier, /** 저장하지 않은 샷의 측정값도 세어 줌 */ onMeasure: ((Double?) -> Unit)? = null) {
    val e = shotTds(dose, out, machine, past, id) ?: return; var edit by rememberSaveable(id) { mutableStateOf(false) }
    val at = if (machine == MACHINES.last()) "이 머신" else machine; val n = e.times + if (tds != null) 1 else 0
    fun span(a: Double, b: Double) = if (e.times == 0) { val x = Math.round(a); val y = Math.round(b); if (x == y) "$x" else "$x~$y" } else if (a.g() == b.g()) a.g() else "${a.g()}~${b.g()}"
    Column(modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp)) {
        Text(if (tds != null) "측정 TDS" else "예상 TDS", color = pour.t2, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (tds != null) "${tds.g()}%" else "약 ${span(e.lo, e.hi)}%", Modifier.alignByBaseline(), color = pour.txt, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
            Text(if (tds != null) "수율 ${(tds * out / dose).g()}%" else "수율 ${span(e.eyLo, e.eyHi)}%", Modifier.alignByBaseline(), color = pour.t2, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
        }
        // 4%(연함)부터 16%(진함) 사이의 자리
        val a by animateFloatAsState(((e.lo - 4) / 12).toFloat().coerceIn(0f, 1f), spring(stiffness = 200f), label = "lo"); val b by animateFloatAsState(((e.hi - 4) / 12).toFloat().coerceIn(0f, 1f), spring(stiffness = 200f), label = "hi")
        val c = pour; Canvas(Modifier.fillMaxWidth().padding(top = 10.dp).height(18.dp)) {
            val h = 10.dp.toPx(); val y = (size.height - h) / 2; val rd = androidx.compose.ui.geometry.CornerRadius(h / 2); fun bar(from: Float, to: Float, col: Color) { val w = maxOf((to - from) * size.width, h); drawRoundRect(col, Offset((from * size.width).coerceIn(0f, size.width - w), y), androidx.compose.ui.geometry.Size(w, h), rd) }
            bar(0f, 1f, c.line); bar(a, b, c.btn)
            if (tds != null) { val x = (((tds - 4) / 12).toFloat().coerceIn(0f, 1f) * size.width).coerceIn(9.dp.toPx(), size.width - 9.dp.toPx()); drawCircle(c.acc, 9.dp.toPx(), Offset(x, size.height / 2)); drawCircle(c.card, 5.dp.toPx(), Offset(x, size.height / 2)) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("연함", color = pour.t2, style = MaterialTheme.typography.bodySmall); Text("진함", color = pour.t2, style = MaterialTheme.typography.bodySmall) }
        if (tds != null) { val d = tds - e.tds; Text(whole(if (abs(d) < .15) "예상과 거의 같아요" else "예상 ${e.tds.g()}%보다 ${abs(d).g()} ${if (d > 0) "진해요" else "연해요"}"), Modifier.padding(top = 8.dp), color = pour.txt, style = MaterialTheme.typography.bodyMedium) }
        if (onMeasure == null) return@Column
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { for (i in 0..2) Box(Modifier.size(20.dp, 6.dp).background(if (i < n) pour.acc else pour.line, RoundedCornerShape(3.dp))) }
            Text(whole(if (n == 0) "측정값을 적으면 내 머신에 맞춰져요" else if (n < 3) "${n}번 측정, ${3 - n}번 더 하면 더 정확해요" else "${at}에 맞춰졌어요"), color = pour.txt, style = MaterialTheme.typography.bodySmall)
        }
        LineButton(if (tds != null) "측정값 고치기" else "TDS 측정값 적기", { edit = true }, Modifier.fillMaxWidth().padding(top = 12.dp))
    }
    if (edit) NumberDialog("TDS 측정값", tds?.g().orEmpty(), "%", "농도계에 나온 숫자를 적어요. 비우면 지워요.", { v -> if (v == null || v in 1.0..30.0) onMeasure?.invoke(v) }, { edit = false })
}

@Composable
private fun ShotKeys(cup: Boolean, past: Boolean, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(16.dp)) {
    @Composable fun key(s: String, col: Color) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Box(Modifier.size(12.dp, 3.dp).background(col, RoundedCornerShape(2.dp))); Text(s, color = pour.t2, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
    key("압력", pour.acc); if (cup) { key("커피", pour.water); key("유량", pour.flow) }; if (past) key("지난 샷", pour.sub)
}

/** 원 안 숫자 뒤의 옅은 선. 눈금 없이 모양만: 자세한 그래프는 결과 창과 기록에서. [k] = 지름 300 가운데 1 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.shotLines(s: ShotUi, c: PourColors, k: Float) {
    val p = s.points; val past = s.past?.points.orEmpty(); if (p.size < 2 && past.size < 2) return
    val end = maxOf(30.0, p.lastOrNull()?.t ?: 0.0, past.lastOrNull()?.t ?: 0.0); val l = center.x - 118 * k; val b = center.y + 96 * k
    val bar = maxOf(9.5, p.maxOfOrNull { it.bar } ?: 0.0, past.maxOfOrNull { it.bar } ?: 0.0); val top = maxOf(s.set.out, p.maxOfOrNull { it.w ?: 0.0 } ?: 0.0) * 1.05; val fast = maxOf(4.0, p.maxOfOrNull { it.f ?: 0.0 } ?: 0.0)
    fun x(t: Double) = l + (t / end).toFloat() * 236 * k
    fun line(q: List<ShotPoint>, max: Double, v: (ShotPoint) -> Double) = Path().apply { q.forEachIndexed { i, e -> val y = b - (v(e) / max).toFloat() * 178 * k; if (i == 0) moveTo(x(e.t), y) else lineTo(x(e.t), y) } }
    val round = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, 121.5f * k)) }; val pen = Stroke(3 * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
    clipPath(round) {
        if (s.hide and HIDE_P == 0) {
            if (past.size > 1) drawPath(line(past, bar) { it.bar }, c.sub.copy(alpha = .4f), style = Stroke(1.6f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.5f * k, 5 * k))))
            if (p.size > 1) { val a = line(p, bar) { it.bar }; drawPath(Path().apply { addPath(a); lineTo(x(p.last().t), size.height); lineTo(x(p.first().t), size.height); close() }, c.btn.copy(alpha = .15f)); drawPath(a, c.acc.copy(alpha = .5f), style = pen) }
        }
        val w = p.filter { it.w != null }; if (w.size < 2) return@clipPath
        if (s.hide and HIDE_F == 0) drawPath(line(w, fast) { it.f ?: 0.0 }, c.flow.copy(alpha = .5f), style = Stroke(2.2f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (s.hide and HIDE_W == 0) drawPath(line(w, top) { it.w!! }, c.water.copy(alpha = .55f), style = pen)
    }
}

/** 원 안의 선 켜고 끄기. 선 색을 알려 주는 이름표이기도 함 */
@Composable
internal fun ShotLines(hide: Int, onLine: (Int) -> Unit, modifier: Modifier = Modifier) = com.keendult.pour.test.Capped { Row(modifier, Arrangement.spacedBy(8.dp)) {
    for ((n, col, bit) in listOf(Triple("압력", pour.acc, HIDE_P), Triple("커피", pour.water, HIDE_W), Triple("유량", pour.flow, HIDE_F))) {
        val on = hide and bit == 0
        PressBox({ onLine(bit) }, Modifier.weight(1f).heightIn(min = 40.dp).semantics { contentDescription = "$n 선 ${if (on) "끄기" else "켜기"}" }, shape = RoundedCornerShape(12.dp), color = if (on) pour.card else pour.well, border = BorderStroke(1.dp, if (on) col else pour.line)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), Arrangement.Center, Alignment.CenterVertically) { Box(Modifier.size(12.dp, 3.dp).background(if (on) col else pour.line, RoundedCornerShape(2.dp))); Text(n, Modifier.padding(start = 6.dp), color = if (on) pour.txt else pour.sub, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false) }
        }
    }
} }

/** 내리는 동안의 예상 TDS: 커피가 나올수록 연해지는 쪽으로 점이 움직임. 가로는 커피(g) */
@Composable
private fun TdsCurve(s: ShotUi, modifier: Modifier) {
    val c = pour; val tm = rememberTextMeasurer(); val st = TextStyle(fontFamily = Pretendard, fontSize = 11.sp, color = c.t2, fontFeatureSettings = TNUM)
    val g = s.weight ?: 0.0; val e = s.est; val soft = spring<Float>(stiffness = 180f)
    val wide by animateFloatAsState((ceil(maxOf(s.set.out * 1.1, g + 1) / 10) * 10).toFloat(), soft, label = "g")
    if (e.size < 10) return
    val hi = ceil(e[1].hi / 4) * 4; val lo = kotlin.math.floor(e[(wide.toInt() - 1).coerceIn(0, e.size - 1)].lo / 4) * 4
    fun at(v: Double, f: (com.keendult.pour.test.scale.ShotTds) -> Double): Double { val i = (v - 1).coerceIn(0.0, e.size - 1.0); val a = i.toInt(); return f(e[a]) + (f(e[minOf(a + 1, e.size - 1)]) - f(e[a])) * (i - a) }
    Canvas(modifier.semantics { contentDescription = "예상 TDS 그래프" }) {
        val l = (8 + 16 * fontScale).dp.toPx(); val up = 6.dp.toPx(); val b = (6 + 14 * fontScale).dp.toPx(); val pw = size.width - l - 8.dp.toPx(); val ph = size.height - up - b; if (pw <= 0 || ph <= 0) return@Canvas
        fun x(v: Double) = l + (v / wide).toFloat().coerceIn(0f, 1f) * pw
        fun y(v: Double) = up + ph * ((hi - v) / (hi - lo)).toFloat().coerceIn(0f, 1f)
        val row = tm.measure("0", st).size.height * 1.15f; val n = ((hi - lo) / 4).toInt(); val each = (1..n).firstOrNull { n % it == 0 && ph * it / n >= row } ?: n
        for (i in 0..n) { val v = lo + 4 * i; drawLine(c.line.copy(alpha = c.line.alpha * if (i % each == 0) 1f else .4f), Offset(l, y(v)), Offset(l + pw, y(v)), 1.dp.toPx()); if (i % each == 0) { val a = tm.measure("${v.toInt()}", st); drawText(a, topLeft = Offset(l - 6.dp.toPx() - a.size.width, y(v) - a.size.height / 2)) } }
        for (v in 0..wide.toInt() step if (wide > 60) 20 else 10) { val a = tm.measure(if (v == 0) "0" else "${v}g", st); drawText(a, topLeft = Offset((x(v.toDouble()) - a.size.width / 2).coerceIn(0f, size.width - a.size.width), size.height - a.size.height)) }
        val last = wide.toInt(); val band = Path().apply { for (v in 1..last) { val p = Offset(x(v.toDouble()), y(at(v.toDouble()) { it.hi })); if (v == 1) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; for (v in last downTo 1) lineTo(x(v.toDouble()), y(at(v.toDouble()) { it.lo })); close() }
        drawPath(band, c.btn.copy(alpha = .16f)); val aim = x(s.set.out)
        drawLine(c.water.copy(alpha = .6f), Offset(aim, up), Offset(aim, up + ph), 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
        if (ph > row * 2.5f) { val a = tm.measure("목표 ${s.set.out.n()}g", st.copy(color = c.water)); drawText(a, topLeft = Offset(aim - a.size.width - 5.dp.toPx(), up)) }
        if (g < 1) return@Canvas
        val path = Path().apply { var v = 1.0; moveTo(x(v), y(at(v) { it.tds })); while (v < g) { v = minOf(v + .5, g); lineTo(x(v), y(at(v) { it.tds })) } }; val o = Offset(x(g), y(at(g) { it.tds }))
        drawPath(path, c.acc, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); drawCircle(c.acc, 7.dp.toPx(), o); drawCircle(c.card, 4.dp.toPx(), o)
    }
}

@Composable
private fun TdsCard(s: ShotUi, /** 없으면 선 스위치를 안 둠 */ onLine: ((Int) -> Unit)?, modifier: Modifier) = BoxWithConstraints(modifier) {
    val z = LocalDensity.current.fontScale.coerceAtLeast(1f); val graph = maxHeight >= 92.dp * z; val keys = onLine != null && maxHeight >= 190.dp * z; val g = s.weight ?: 0.0
    Column(Modifier.fillMaxSize().background(pour.card, RoundedCornerShape(16.dp)).border(1.dp, pour.line, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = if (graph) 10.dp else 6.dp), Arrangement.spacedBy(6.dp)) {
        val now = s.running && g >= 1; val e = s.est.getOrNull((if (now) Math.round(g).toInt() else Math.round(s.set.out).toInt()) - 1)
        com.keendult.pour.test.Capped { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Text(if (s.running && !now || e == null) "예상 TDS" else "약 ${Math.round(e.tds)}%", Modifier.alignByBaseline(), color = pour.txt, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
            Text(if (now) "지금 그만 내리면 예상 TDS" else if (s.running) "커피가 나오면 보여요" else "${s.set.out.n()}g까지 내리면 예상 TDS", Modifier.alignByBaseline(), color = pour.t2, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM), maxLines = 1, overflow = TextOverflow.Ellipsis)
        } }
        if (graph) TdsCurve(s, Modifier.fillMaxWidth().weight(1f))
        if (keys) ShotLines(s.hide, onLine!!, Modifier.fillMaxWidth())
    }
}

/** 넓은 화면이라 자세한 그래프가 따로 나와 있으면 참: 그때는 원 안에 선을 안 그림 */
internal val LocalShotRoom = androidx.compose.runtime.staticCompositionLocalOf { mutableStateOf(false) }

/** 곡선 자리. 태블릿이나 펼친 폴드처럼 넓으면 이번 샷 그래프와 예상 TDS를 둘 다, 아니면 [OneCard] 하나 (사용자: 큰 화면에서는 두 개 다 띄우고 원 안에는 안 둬도 됨) */
@Composable
internal fun ShotCard(s: ShotUi, onLine: (Int) -> Unit, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val z = LocalDensity.current.fontScale.coerceAtLeast(1f); val side = LocalSide.current; val room = LocalShotRoom.current
    val tall = side && maxWidth >= 280.dp && maxHeight >= 350.dp * z; val flat = side && !tall && maxWidth >= 500.dp * z && maxHeight >= 160.dp * z
    // 세로로 세운 태블릿은 아래 칸이 넓고 높음: 나란히 두면 홀쭉해져서 위아래로 쌓음
    val row = flat || tall && maxWidth >= 640.dp * z && maxWidth > maxHeight * 1.6f
    androidx.compose.runtime.SideEffect { room.value = tall || flat }
    val cup = s.weight != null || s.points.any { it.w != null }; val tds = cup || !s.running
    val a = @Composable { m: Modifier -> CurveBig(s, cup || !s.running, onLine, m) }; val b = @Composable { m: Modifier -> TdsCard(s, null, m) }
    if (row) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) { a(Modifier.weight(1f).fillMaxHeight()); if (tds) b(Modifier.weight(1f).fillMaxHeight()) }
    else if (tall) Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) { a(Modifier.fillMaxWidth().weight(1.25f)); if (tds) b(Modifier.fillMaxWidth().weight(1f)) }
    else OneCard(s, onLine, Modifier.fillMaxSize())
}

@Composable
private fun CurveBig(s: ShotUi, cup: Boolean, onLine: (Int) -> Unit, modifier: Modifier) = BoxWithConstraints(modifier) {
    val name = maxHeight >= 220.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(Modifier.fillMaxSize().background(pour.card, RoundedCornerShape(16.dp)).border(1.dp, pour.line, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp)) {
        if (name) com.keendult.pour.test.Capped { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Text("이번 샷", Modifier.alignByBaseline(), color = pour.txt, style = MaterialTheme.typography.titleLarge, maxLines = 1, softWrap = false)
            if (s.past != null) Text("점선은 지난 샷", Modifier.alignByBaseline(), color = pour.t2, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } }
        ShotCurve(s.points, s.set.out, Modifier.fillMaxWidth().weight(1f), s.past?.points.orEmpty(), cup, hide = s.hide)
        ShotLines(s.hide, onLine, Modifier.fillMaxWidth())
    }
}

/** 원 아래 칸: 저울이 있으면 실시간 예상 TDS, 저울 없이 내리면 압력 그래프 */
@Composable
private fun OneCard(s: ShotUi, onLine: (Int) -> Unit, modifier: Modifier = Modifier) = if (s.weight != null || !s.running || s.points.any { it.w != null }) TdsCard(s, onLine, modifier) else BoxWithConstraints(modifier) {
    val names = maxHeight >= 92.dp * LocalDensity.current.fontScale; val cup = false
    Column(Modifier.fillMaxSize().background(pour.card, RoundedCornerShape(16.dp)).border(1.dp, pour.line, RoundedCornerShape(16.dp)).padding(if (names) 12.dp else 8.dp), Arrangement.spacedBy(6.dp)) {
        ShotCurve(s.points, s.set.out, Modifier.fillMaxWidth().weight(1f), s.past?.points.orEmpty(), cup)
        if (names) ShotKeys(cup, s.past != null, Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun ShotStats(seconds: Double, peak: Double, out: Double?, first: Double?, dose: Double, modifier: Modifier = Modifier) = com.keendult.pour.test.Capped(com.keendult.pour.test.tight(300)) { Row(modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(vertical = 12.dp)) {
    val l = listOfNotNull("시간" to clock(seconds), "최고 압력" to "${peak.g()}bar", if (out != null) "첫 방울" to (first?.let(::clock) ?: "-") else null, if (out != null && dose > 0) "비율" to "1:${(out / dose).g()}" else null)
    l.forEach { (k, v) -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(k, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1); Text(v, color = pour.txt, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false) } }
} }

/** 지난 샷과 가장 다른 것 하나 */
internal fun versus(peak: Double, seconds: Double, last: Shot): String {
    val p = peak - last.peak; val t = Math.round(seconds) - Math.round(last.seconds)
    return if (abs(p) >= .3) "지난 샷보다 최고 압력이 ${abs(p).g()}bar ${if (p > 0) "높아요" else "낮아요"}" else if (abs(t) >= 2) "지난 샷과 압력이 비슷하고 ${abs(t)}초 ${if (t > 0) "길어요" else "짧아요"}" else "지난 샷과 거의 같아요"
}

private fun amount(dose: Double, out: Double?) = "원두 ${dose.n()}g" + (out?.let { ", 커피 ${it.g()}g" } ?: "")

/** 샷을 정하는 창과 결과 창 */
@Composable
internal fun ShotPanels(vm: ScaleViewModel) {
    val s = vm.ui.shot
    BottomPanel(vm.shotAsk && s != null, { vm.shotAsk = false }) {
        val x = vm.shotSet; fun set(f: ShotSet) = vm.setShot(f)
        PanelTitle("어떤 샷인가요"); Note("한 번 고르면 다음에도 그대로예요.", Modifier)
        Label("기기"); val pen = vm.shotPen
        Chips((MACHINES.dropLast(1) + vm.shotMine).map { it to it } + (MACHINES.last() to "직접 적기"), if (pen != null) MACHINES.last() else x.machine, vm::pickMachine)
        AnimatedVisibility(pen != null) { val kept = remember { arrayOf("") }; if (pen != null) kept[0] = pen; Field("", kept[0], vm::nameMachine, Modifier.padding(top = 8.dp), hint = "쓰는 기기 이름", max = 20) }
        Label("원두(g)"); Stepper(x.dose.n(), "원두", { set(x.copy(dose = (x.dose - .5).coerceAtLeast(5.0))) }, { set(x.copy(dose = (x.dose + .5).coerceAtMost(30.0))) })
        Label("목표 커피(g)"); Stepper(x.out.n(), "목표 커피", { set(x.copy(out = (x.out - 1).coerceAtLeast(10.0))) }, { set(x.copy(out = (x.out + 1).coerceAtMost(100.0))) })
        Note("비율 1:${x.ratio.g()}", Modifier.padding(top = 4.dp))
        if (s?.weight != null) ShotTdsBox(x.dose, x.out, x.machine, null, vm.shots, null, Modifier.padding(top = 10.dp))
        Label("그래프에 보일 선"); ShotLines(vm.shotHide, vm::shotLine, Modifier.fillMaxWidth())
        val gs by vm.gauge.state.collectAsStateWithLifecycle()
        if (gs.link == Link.ON) Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(pour.green, CircleShape))
            Text((if (gs.demo) "체험 압력센서" else "부쿠 압력센서") + (gs.battery?.let { " · 배터리 $it%" } ?: ""), Modifier.weight(1f), color = pour.t2, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (gs.demo) LineButton("체험 끝내기", { vm.shotAsk = false; vm.gaugeOff() })
        }
        MainButton("이대로 하기", { vm.shotAsk = false }, Modifier.fillMaxWidth().padding(top = 16.dp))
    }
    val done = s?.done; val kept = remember { arrayOfNulls<ShotUi>(1) }; if (done != null) kept[0] = s   // 닫히는 동안 내용을 그대로 둠
    LaunchedEffect(done != null) { if (done != null) Sounds.play(Cue.END) }
    BottomPanel(done != null, null) {
        val k = kept[0] ?: return@BottomPanel; val f = k.done ?: return@BottomPanel
        Column(Modifier.testTag("shot_end")) { PanelTitle(shotName(k.set.machine)); Note(amount(k.set.dose, f.out), Modifier)
        ShotReader(f.points, k.set.out, k.past?.points.orEmpty(), f.out != null, 200.dp, Modifier.padding(top = 12.dp))
        ShotStats(f.seconds, f.peak, f.out, f.first, k.set.dose, Modifier.padding(top = 14.dp))
        k.past?.let { Text(versus(f.peak, f.seconds, it), Modifier.fillMaxWidth().padding(top = 12.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall) }
        f.out?.let { ShotTdsBox(k.set.dose, it, k.set.machine, k.tds, vm.shots, null, Modifier.padding(top = 12.dp)) { v -> vm.measure(null, v) } }
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { LineButton("버리기", vm::dropShot, Modifier.weight(1f)); MainButton("기록하기", vm::saveShot, Modifier.weight(1.6f)) } }
    }
}

/** 기록 목록에 넣을 샷들 */
class ShotBook(val all: List<Shot> = emptyList(), val delete: (String) -> Unit = {}, val measure: (String, Double?) -> Unit = { _, _ -> })

@Composable
internal fun ShotRow(s: Shot, on: Boolean, modifier: Modifier = Modifier, f: () -> Unit) = PressBox(f, modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line)) {
    Row(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(s.name + if (s.demo) " (체험)" else "", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(s.out?.let { "${it.g()}g" }, clock(s.seconds), "최고 ${s.peak.g()}bar").joinToString(" · "), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(day(s.date) + " · 원두 ${s.dose.n()}g", color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val col = pour.acc
        if (s.points.size > 2) Canvas(Modifier.size(72.dp, 36.dp)) {
            val t = s.points.last().t; val m = s.points.maxOf { it.bar }; if (t <= 0 || m <= 0) return@Canvas
            drawPath(Path().apply { s.points.forEachIndexed { i, p -> val x = (p.t / t).toFloat() * size.width; val y = size.height - (p.bar / m).toFloat() * size.height * .94f - 1; if (i == 0) moveTo(x, y) else lineTo(x, y) } }, col, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun ShotDetail(s: Shot, book: ShotBook, showBack: Boolean, onBack: () -> Unit) {
    var ask by rememberSaveable(s.id) { mutableStateOf(false) }; val last = book.all.filter { it.machine == s.machine && it.date < s.date }.maxByOrNull { it.date }
    Column(Modifier.fillMaxSize().background(pour.bg).scrolls().padding(start = EDGE, end = EDGE, bottom = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
            StageHead(s.name + if (s.demo) " (체험)" else "", day(s.date), onBack.takeIf { showBack }, true, 2)
            ShotStats(s.seconds, s.peak, s.out, s.first, s.dose)
            Column(Modifier.fillMaxWidth().background(pour.card, RoundedCornerShape(16.dp)).border(1.dp, pour.line, RoundedCornerShape(16.dp)).padding(12.dp)) { ShotReader(s.points, s.target, last?.points.orEmpty(), s.out != null, 280.dp) }
            last?.let { Text(versus(s.peak, s.seconds, it), color = pour.txt, style = MaterialTheme.typography.titleSmall) }
            s.out?.let { o -> ShotTdsBox(s.dose, o, s.machine, s.tds, book.all.filter { it.date <= s.date }, s.id) { v -> book.measure(s.id, v) } }
            Facts(listOfNotNull("원두" to "${s.dose.n()}g", s.out?.let { "커피" to "${it.g()}g" }, "목표 커피" to "${s.target.n()}g"))
            LineButton("기록 지우기", { ask = true }, Modifier.fillMaxWidth(), pour.red)
        }
    }
    if (ask) AlertDialog(
        { ask = false }, containerColor = pour.card, title = { Text("이 샷 기록을 지울까요?") }, text = { Text("지우면 되돌릴 수 없어요.") },
        confirmButton = { TextButton({ ask = false; onBack(); book.delete(s.id) }) { Text("지우기", color = pour.red) } }, dismissButton = { TextButton({ ask = false }) { Text("취소", color = pour.t2) } },
    )
}
