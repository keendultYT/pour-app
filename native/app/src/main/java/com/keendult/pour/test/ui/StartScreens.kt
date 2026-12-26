package com.keendult.pour.test.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.BrewViewModel
import com.keendult.pour.test.data.Mill
import com.keendult.pour.test.data.Mills
import com.keendult.pour.test.data.Start
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 시작 분쇄도 (시안: pour-guide mock/start-grind). 그라인더를 고르면 다이얼의 어디서 시작할지 짚어 줌 */
@Composable
fun StartPanel(vm: BrewViewModel) {
    val now = vm.mill; var kept by remember { mutableStateOf("") }; if (now != null) kept = now
    BottomPanel(now != null, vm::startOff, onBack = { if (Mills.find(vm.mill) != null) vm.startAt("") else vm.startOff() }) {
        val m = Mills.find(kept)
        if (m == null) Pick(vm::startAt) { vm.startOff(); vm.write = true }
        else key(m.name) { Turn(m, vm.dial, { vm.startAt("") }) { vm.grind(m.name, m.text(it)); vm.startOff() } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Pick(onPick: (String) -> Unit, onNone: () -> Unit) {
    PanelTitle("어떤 그라인더를 쓰나요?")
    val sets = remember { Mills.all.groupBy { it.brand } }
    for ((brand, l) in sets) {
        Text(brand, Modifier.padding(top = 16.dp, bottom = 6.dp), color = pour.t2, style = MaterialTheme.typography.labelLarge)
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            for (m in l) PressBox({ onPick(m.name) }, Modifier.semantics { contentDescription = m.name }, shape = RoundedCornerShape(12.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) {
                Text(m.name.substringAfter(' '), Modifier.padding(horizontal = 14.dp, vertical = 13.dp), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
    LineButton("내 그라인더가 없어요", onNone, Modifier.fillMaxWidth().padding(top = 18.dp))
}

@Composable
private fun ColumnScope.Turn(m: Mill, first: Double?, onOther: () -> Unit, onDone: (Double) -> Unit) {
    var src by rememberSaveable { mutableIntStateOf(0) }; val s = m.starts[src.coerceIn(m.starts.indices)]
    var v by rememberSaveable { mutableDoubleStateOf(first ?: s.at) }
    PanelTitle(m.name)
    Dial(m, s, v, Modifier.align(Alignment.CenterHorizontally))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Round(false, v > m.low) { v = m.move(v, -1) }; Text("한 칸씩", color = pour.t2, style = MaterialTheme.typography.titleSmall); Round(true, v < m.high) { v = m.move(v, 1) }
    }
    val (a, b) = say(m, s, v)
    Column(Modifier.fillMaxWidth().padding(top = 14.dp).semantics(true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
        Text(a, color = pour.txt, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center); Text(whole(b), color = pour.t2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, minLines = 2)
    }
    if (m.starts.size > 1) {
        Text(whole("자료마다 값이 조금 달라요. 눌러서 골라 보세요."), Modifier.padding(top = 12.dp, bottom = 8.dp), color = pour.t2, style = MaterialTheme.typography.bodySmall)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { m.starts.forEachIndexed { i, x -> Source(m, x, i == src) { src = i; v = x.at } } }
    } else Text("${s.from} · ${m.span(s)}", Modifier.padding(top = 12.dp), color = pour.t2, style = MaterialTheme.typography.bodySmall)
    Text("같은 그라인더도 영점과 원두에 따라 달라요.", Modifier.padding(top = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { LineButton("그라인더 바꾸기", onOther, Modifier.weight(1f)); MainButton("${m.say(v)}부터 시작", { onDone(v) }, Modifier.weight(1.3f)) }
}

@Composable
private fun Source(m: Mill, s: Start, on: Boolean, f: () -> Unit) = androidx.compose.material3.Surface(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).selectable(on, role = Role.RadioButton, onClick = f), shape = RoundedCornerShape(12.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line),
) {
    Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(s.from, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Column(horizontalAlignment = Alignment.End) { Text(m.say(s.at), style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM)); Text("범위 " + m.span(s), color = pour.sub, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM)) }
    }
}

private fun say(m: Mill, s: Start, v: Double) = when {
    v == s.at -> "${m.say(v)}부터 시작해요" to if (s.lo == s.hi) "핸드드립에 알맞다고 나온 곳이에요. 맛을 보고 한 칸씩 옮겨 가요." else "핸드드립은 ${m.span(s)} 사이에서 맞춰 가요."
    v < s.lo -> "시작 범위보다 고와요" to "물이 천천히 빠지고 쓴맛이 날 수 있어요."
    v > s.hi -> "시작 범위보다 굵어요" to "물이 빨리 빠지고 신맛이 날 수 있어요."
    else -> "${m.say(v)}도 괜찮아요" to "핸드드립 시작 범위 ${m.span(s)} 안이에요."
}

@Composable
private fun Round(more: Boolean, on: Boolean, f: () -> Unit) = PressBox(f, Modifier.size(52.dp), on, shape = CircleShape, color = pour.card, contentColor = if (on) pour.txt else pour.sub, border = BorderStroke(1.dp, pour.line)) {
    Box(contentAlignment = Alignment.Center) { Glyph(if (more) Ico.plus else Ico.minus, if (more) "한 칸 굵게" else "한 칸 곱게", 22.dp) }
}

/** 다이얼: 띠가 핸드드립 범위, 동그라미가 지금 숫자 */
@Composable
private fun Dial(m: Mill, s: Start, v: Double, modifier: Modifier) {
    val c = pour; fun at(x: Double) = (-125 + 250 * ((x - m.low) / (m.high - m.low))).toFloat()
    val knob = remember { Animatable(-125f) }; LaunchedEffect(v) { knob.animateTo(at(v), spring(.62f, 130f)) }
    val lo by animateFloatAsState(at(s.lo), spring(1f, 200f), label = "lo"); val hi by animateFloatAsState(at(s.hi), spring(1f, 200f), label = "hi")
    val n = Math.round((m.high - m.low) / m.step).toInt()
    Box(modifier.padding(top = 10.dp).size(272.dp, 236.dp).semantics(true) { contentDescription = "분쇄도 ${m.say(v)}" }) {
        Canvas(Modifier.fillMaxSize()) {
            val o = Offset(size.width / 2, 126.dp.toPx()); val r = 108.dp.toPx(); val w = 12.dp.toPx()
            fun pt(a: Float, d: Float): Offset { val t = a * PI.toFloat() / 180; return Offset(o.x + d * sin(t), o.y - d * cos(t)) }
            fun arc(a: Float, b: Float, k: androidx.compose.ui.graphics.Color) = drawArc(k, a - 90, b - a, false, Offset(o.x - r, o.y - r), Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
            drawCircle(c.well, 95.dp.toPx(), o); arc(-125f, 125f, c.line); arc(lo, hi.coerceAtLeast(lo + .1f), c.btn.copy(alpha = .5f))
            if (n in 1..60) for (i in 0..n) { val x = m.low + i * m.step; val a = at(x); val on = x >= s.lo - 1e-6 && x <= s.hi + 1e-6; drawLine(if (on) c.txt else c.sub.copy(alpha = .6f), pt(a, 90.dp.toPx()), pt(a, (if (on) 80 else 84).dp.toPx()), 2.dp.toPx(), StrokeCap.Round) }
            val k = pt(knob.value, r); drawCircle(c.card, 13.dp.toPx(), k); drawCircle(c.acc, 10.dp.toPx(), k)
        }
        Column(Modifier.align(Alignment.TopCenter).padding(top = 88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            com.keendult.pour.test.Capped { Text(m.text(v), color = pour.txt, style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = TNUM), maxLines = 1); Text(m.unit.ifEmpty { "다이얼" }, color = pour.t2, style = MaterialTheme.typography.labelLarge) }
        }
        com.keendult.pour.test.Capped { Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp), Arrangement.SpaceBetween) { Text("고움", color = pour.t2, style = MaterialTheme.typography.labelLarge); Text("굵음", color = pour.t2, style = MaterialTheme.typography.labelLarge) } }
    }
}
