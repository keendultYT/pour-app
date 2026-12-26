package com.keendult.pour.test.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.keendult.pour.test.Cue
import com.keendult.pour.test.ScaleViewModel
import com.keendult.pour.test.ShotSet
import com.keendult.pour.test.ShotUi
import com.keendult.pour.test.Sounds
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.n
import com.keendult.pour.test.scale.GaugeState
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.MACHINES
import com.keendult.pour.test.scale.Shot
import com.keendult.pour.test.scale.ShotPoint
import com.keendult.pour.test.scale.shotName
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

/** 압력(주황, 왼쪽 눈금)과 커피(파랑, 오른쪽 눈금). 지난 샷의 압력은 회색 점선 */
@Composable
internal fun ShotCurve(points: List<ShotPoint>, target: Double, modifier: Modifier = Modifier, past: List<ShotPoint> = emptyList(), cup: Boolean = points.any { it.w != null }) {
    val c = pour; val tm = rememberTextMeasurer(); val st = TextStyle(fontFamily = Pretendard, fontSize = 11.sp, color = c.t2, fontFeatureSettings = TNUM)
    val soft = spring<Float>(stiffness = 180f); val top = maxOf(target, points.maxOfOrNull { it.w ?: 0.0 } ?: 0.0)
    val tTo = maxOf(40.0, ceil((maxOf(points.lastOrNull()?.t ?: 0.0, past.lastOrNull()?.t ?: 0.0) + 2) / 10) * 10); val bTo = if (maxOf(points.maxOfOrNull { it.bar } ?: 0.0, past.maxOfOrNull { it.bar } ?: 0.0) > 12) 16 else 12
    val tMax by animateFloatAsState(tTo.toFloat(), soft, label = "t"); val bMax by animateFloatAsState(bTo.toFloat(), soft, label = "b"); val wMax by animateFloatAsState((top * 1.25).coerceAtLeast(10.0).toFloat(), soft, label = "w")
    Canvas(modifier.semantics { contentDescription = "압력 그래프" + if (cup) "와 커피 무게" else "" }) {
        val l = 26.dp.toPx(); val r = (if (cup) 28 else 10).dp.toPx(); val up = 8.dp.toPx(); val b = (6 + 14 * fontScale).dp.toPx(); val pw = size.width - l - r; val ph = size.height - up - b
        if (pw <= 0 || ph <= 0) return@Canvas
        fun x(t: Double) = l + (t / tMax).toFloat().coerceIn(0f, 1f) * pw
        fun y(v: Double) = up + ph - (v / bMax).toFloat() * ph
        fun yw(v: Double) = up + ph - (v / wMax).toFloat().coerceAtMost(1f) * ph
        val tick = if (ph < 70.dp.toPx()) bTo / 2 else 4
        for (v in 0..bTo step tick) { val gy = y(v.toDouble()); drawLine(c.line, Offset(l, gy), Offset(l + pw, gy), 1.dp.toPx()); val a = tm.measure("$v", st); drawText(a, c.acc, Offset(l - 6.dp.toPx() - a.size.width, gy - a.size.height / 2)) }
        for (s in 0..tTo.toInt() step if (tTo > 60) 20 else 10) { val a = tm.measure(clock(s.toDouble()), st); drawText(a, topLeft = Offset((x(s.toDouble()) - a.size.width / 2).coerceIn(0f, size.width - a.size.width), size.height - a.size.height)) }
        val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
        if (cup) {
            for (v in listOf(0.0, target)) { val a = tm.measure(v.n(), st); drawText(a, c.water, Offset(l + pw + 5.dp.toPx(), (yw(v) - a.size.height / 2).coerceAtMost(size.height - b - a.size.height * .6f))) }
            drawLine(c.water.copy(alpha = .6f), Offset(l, yw(target)), Offset(l + pw, yw(target)), 1.2.dp.toPx(), pathEffect = dash)
        }
        fun line(p: List<ShotPoint>, f: (ShotPoint) -> Float) = Path().apply { p.forEachIndexed { i, q -> if (i == 0) moveTo(x(q.t), f(q)) else lineTo(x(q.t), f(q)) } }
        if (past.size > 1) drawPath(line(past) { y(it.bar) }, c.sub.copy(alpha = .8f), style = Stroke(2.dp.toPx(), pathEffect = dash))
        if (points.size < 2) return@Canvas
        drawPath(line(points) { y(it.bar) }.apply { lineTo(x(points.last().t), y(0.0)); lineTo(x(points.first().t), y(0.0)); close() }, c.btn.copy(alpha = .16f))
        val pen = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = points.filter { it.w != null }; if (w.size > 1) drawPath(line(w) { yw(it.w!!) }, c.water, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(line(points) { y(it.bar) }, c.acc, style = pen)
    }
}

@Composable
private fun ShotKeys(cup: Boolean, past: Boolean, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(16.dp)) {
    @Composable fun key(s: String, col: Color) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Box(Modifier.size(12.dp, 3.dp).background(col, RoundedCornerShape(2.dp))); Text(s, color = pour.t2, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
    key("압력", pour.acc); if (cup) key("커피", pour.water); if (past) key("지난 샷", pour.sub)
}

/** 추출 화면의 그래프 칸. [CurveCard]와 같은 틀 */
@Composable
internal fun ShotCard(s: ShotUi, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val names = maxHeight >= 92.dp * LocalDensity.current.fontScale; val cup = s.weight != null || s.points.any { it.w != null }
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
        Chips(MACHINES.map { it to it }, x.machine, { set(x.copy(machine = it)) }, Modifier.padding(top = 12.dp))
        Label("원두(g)"); Stepper(x.dose.n(), "원두", { set(x.copy(dose = (x.dose - .5).coerceAtLeast(5.0))) }, { set(x.copy(dose = (x.dose + .5).coerceAtMost(30.0))) })
        Label("목표 커피(g)"); Stepper(x.out.n(), "목표 커피", { set(x.copy(out = (x.out - 1).coerceAtLeast(10.0))) }, { set(x.copy(out = (x.out + 1).coerceAtMost(100.0))) })
        Note("비율 1:${x.ratio.g()}", Modifier.padding(top = 4.dp))
        MainButton("이대로 하기", { vm.shotAsk = false }, Modifier.fillMaxWidth().padding(top = 16.dp))
    }
    val done = s?.done; val kept = remember { arrayOfNulls<ShotUi>(1) }; if (done != null) kept[0] = s   // 닫히는 동안 내용을 그대로 둠
    LaunchedEffect(done != null) { if (done != null) Sounds.play(Cue.END) }
    BottomPanel(done != null, null) {
        val k = kept[0] ?: return@BottomPanel; val f = k.done ?: return@BottomPanel
        Column(Modifier.testTag("shot_end")) { PanelTitle(shotName(k.set.machine)); Note(amount(k.set.dose, f.out), Modifier)
        ShotCurve(f.points, k.set.out, Modifier.fillMaxWidth().height(170.dp).padding(top = 12.dp), k.past?.points.orEmpty(), f.out != null)
        ShotKeys(f.out != null, k.past != null, Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp))
        ShotStats(f.seconds, f.peak, f.out, f.first, k.set.dose, Modifier.padding(top = 14.dp))
        k.past?.let { Text(versus(f.peak, f.seconds, it), Modifier.fillMaxWidth().padding(top = 12.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall) }
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { LineButton("버리기", vm::dropShot, Modifier.weight(1f)); MainButton("기록하기", vm::saveShot, Modifier.weight(1.6f)) } }
    }
}

/** 저울 고르기 창 안의 압력센서 칸 */
class GaugeActs(val state: GaugeState = GaugeState(), /** 에스프레소 화면을 쓰는지 */ val espresso: Boolean = true, val turn: (Boolean) -> Unit = {}, val off: () -> Unit = {}, val demo: () -> Unit = {})
@Composable
internal fun GaugeRow(a: GaugeActs, close: () -> Unit) = Column(Modifier.fillMaxWidth().animateContentSize()) {
    Label("에스프레소 압력센서"); val on = a.state.link == Link.ON
    if (!on) {
        Text(if (a.state.link == Link.CONNECTING) "압력센서에 연결하고 있어요" else "부쿠 압력센서를 켜면 저절로 연결돼 에스프레소 화면으로 바뀌어요.", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
        LineButton("압력센서 없이 체험하기", { a.demo(); close() }, Modifier.fillMaxWidth().padding(top = 10.dp))
        return@Column
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(pour.green, CircleShape))
        Text(if (a.state.demo) "체험 압력센서" else "부쿠 압력센서" + (a.state.battery?.let { " · 배터리 $it%" } ?: ""), Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        LineButton(if (a.state.demo) "체험 끝내기" else "연결 끊기", { a.off(); close() })
    }
    Row(Modifier.fillMaxWidth().toggleable(a.espresso, role = Role.Switch, onValueChange = a.turn).padding(top = 4.dp).heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("에스프레소 화면으로 보기", color = pour.t2, style = MaterialTheme.typography.bodyMedium); Knob(a.espresso)
    }
}

/** 기록 목록에 넣을 샷들 */
class ShotBook(val all: List<Shot> = emptyList(), val delete: (String) -> Unit = {})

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
            Column(Modifier.fillMaxWidth().height(260.dp).background(pour.card, RoundedCornerShape(16.dp)).border(1.dp, pour.line, RoundedCornerShape(16.dp)).padding(12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { ShotCurve(s.points, s.target, Modifier.fillMaxWidth().weight(1f), last?.points.orEmpty(), s.out != null); ShotKeys(s.out != null, last != null) }
            last?.let { Text(versus(s.peak, s.seconds, it), color = pour.txt, style = MaterialTheme.typography.titleSmall) }
            Facts(listOfNotNull("원두" to "${s.dose.n()}g", s.out?.let { "커피" to "${it.g()}g" }, "목표 커피" to "${s.target.n()}g"))
            LineButton("기록 지우기", { ask = true }, Modifier.fillMaxWidth(), pour.red)
        }
    }
    if (ask) AlertDialog(
        { ask = false }, containerColor = pour.card, title = { Text("이 샷 기록을 지울까요?") }, text = { Text("지우면 되돌릴 수 없어요.") },
        confirmButton = { TextButton({ ask = false; onBack(); book.delete(s.id) }) { Text("지우기", color = pour.red) } }, dismissButton = { TextButton({ ask = false }) { Text("취소", color = pour.t2) } },
    )
}
