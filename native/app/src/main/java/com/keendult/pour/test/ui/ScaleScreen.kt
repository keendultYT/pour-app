package com.keendult.pour.test.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.keendult.pour.test.ScaleUi
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Step
import com.keendult.pour.test.data.Water
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.g
import com.keendult.pour.test.scale.Finished
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.Tone
import com.keendult.pour.test.scale.ScaleState

class ScaleActions(
    val startStop: () -> Unit = {}, val tare: () -> Unit = {}, val reset: () -> Unit = {},
    val auto: (Boolean) -> Unit = {}, val openScale: () -> Unit = {}, val recipe: () -> Unit = {},
)

/** 반쯤 접어 세운 폴드의 접힌 줄 위치(창 기준 px). 펼쳐져 있거나 폴드가 아니면 null */
data class Hinge(val top: Float, val bottom: Float)

/**
 * 창 크기로만 배치를 정함 (기기 이름을 보지 않음):
 *  - 반 접어 세운 폴드: 위 = 원 + 곡선, 아래 = 버튼
 *  - 가로로 넓음: 왼쪽 원·버튼, 오른쪽 큰 곡선
 *  - 세로: 위 원·버튼, 아래 남는 자리를 곡선이 다 씀
 */
@Composable
fun ScaleScreen(ui: ScaleUi, scale: ScaleState, time: () -> Double, act: ScaleActions, hinge: Hinge? = null, modifier: Modifier = Modifier) {
    var topPx by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(modifier.fillMaxSize().background(pour.bg).onGloballyPositioned { topPx = it.positionInWindow().y }) {
        val w = maxWidth; val h = maxHeight
        val den = LocalDensity.current
        val foldTop = hinge?.let { with(den) { (it.top - topPx).toDp() } }?.takeIf { it > 220.dp && it < h - 140.dp }
        val pad = if (w >= 600.dp) 24.dp else 16.dp
        when {
            foldTop != null -> Column(Modifier.fillMaxSize()) {
                Column(Modifier.height(foldTop).padding(horizontal = pad).padding(top = 12.dp, bottom = 12.dp)) {
                    Header(ui, scale, act)
                    Row(Modifier.weight(1f).padding(top = 8.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                        Dial(ui, time, Modifier.fillMaxHeight())
                        CurveCard(ui.samples, recipe = ui.recipe, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
                Spacer(Modifier.height(with(den) { (hinge!!.bottom - hinge.top).toDp() }))
                Column(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    Hint(ui, scale); Controls(ui, act); AutoRow(ui, act)
                }
            }
            w > h && w >= 560.dp -> Row(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 12.dp), Arrangement.spacedBy(20.dp)) {
                val short = h < 480.dp
                if (short) {
                    Dial(ui, time, Modifier.fillMaxHeight().align(Alignment.CenterVertically))
                    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                        Header(ui, scale, act)
                        CurveCard(ui.samples, recipe = ui.recipe, modifier = Modifier.fillMaxWidth().weight(1f))
                        Hint(ui, scale, Modifier.align(Alignment.CenterHorizontally))
                        Controls(ui, act, Modifier.align(Alignment.CenterHorizontally), labels = false)
                    }
                } else {
                    Column(Modifier.weight(.46f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Title(ui, act, Modifier.align(Alignment.Start))
                        Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                            Dial(ui, time, Modifier.size(min(w * .42f, h - 330.dp).coerceIn(200.dp, 440.dp)))
                            Hint(ui, scale); Controls(ui, act); AutoRow(ui, act)
                        }
                    }
                    Column(Modifier.weight(.54f).fillMaxHeight(), Arrangement.spacedBy(12.dp)) {
                        ScaleChip(scale, act.openScale, Modifier.align(Alignment.End))
                        CurveCard(ui.samples, recipe = ui.recipe, modifier = Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
            // 화면 분할처럼 아주 낮은 창: 원과 버튼을 나란히
            h < 460.dp && w >= 340.dp -> Column(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                Header(ui, scale, act)
                Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Dial(ui, time, Modifier.size(min(w - pad * 2 - 216.dp, h - 100.dp)))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { Hint(ui, scale); Controls(ui, act, labels = false, gap = 14.dp) }
                }
                if (h > 370.dp) CurveCard(ui.samples, recipe = ui.recipe, modifier = Modifier.fillMaxWidth().height(h - 275.dp))
            }
            else -> {
                // 작은 폰에서는 곡선 자리를 남기고 원을 줄임. 대기 중에는 자동 시작, 재는 중에는 그 자리까지 곡선이 씀
                val more = 130.dp * (den.fontScale - 1).coerceAtLeast(0f) + if (ui.guide != null) 36.dp else 16.dp
                val dial = min(min(w - pad * 2 - 24.dp, h * .4f), maxOf(180.dp, h - 400.dp - more)).coerceAtMost(460.dp)
                val room = h - dial - more - if (ui.idle && ui.recipe == null) 304.dp else 244.dp
                val fits = room >= if (ui.idle) 0.dp else 95.dp * den.fontScale
                Column(
                    Modifier.fillMaxSize().then(if (fits) Modifier else Modifier.verticalScroll(rememberScrollState()))
                        .padding(horizontal = pad).padding(top = 12.dp, bottom = 12.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally,
                ) {
                    Header(ui, scale, act)
                    Dial(ui, time, Modifier.size(dial))
                    Hint(ui, scale); Controls(ui, act)
                    if (ui.idle) AutoRow(ui, act)
                    if (!ui.idle || room >= 120.dp * den.fontScale) CurveCard(ui.samples, recipe = ui.recipe, modifier = Modifier.fillMaxWidth().then(if (fits) Modifier.weight(1f) else Modifier.height(180.dp)))
                }
            }
        }
    }
}

@Composable
private fun Name(modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(8.dp)) {
    Text("POUR", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = pour.txt, modifier = Modifier.alignByBaseline())
    Text("베타테스트", style = MaterialTheme.typography.bodySmall, color = pour.sub, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.alignByBaseline())
}

/** 고른 레시피. 누르면 고르는 창 */
@Composable
private fun RecipeLine(ui: ScaleUi, act: ScaleActions) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !ui.running, onClickLabel = "레시피 고르기", role = Role.Button, onClick = act.recipe).heightIn(min = 32.dp),
    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    Text(ui.recipe?.name ?: "레시피 없이", Modifier.weight(1f, fill = false), color = pour.t2, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (!ui.running) Glyph(Ico.down, null, 18.dp, pour.sub)
}

@Composable
private fun Title(ui: ScaleUi, act: ScaleActions, modifier: Modifier = Modifier) = Column(modifier) { Name(); RecipeLine(ui, act) }

@Composable
private fun Header(ui: ScaleUi, scale: ScaleState, act: ScaleActions) = Column(Modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Name(Modifier.weight(1f)); ScaleChip(scale, act.openScale) }
    RecipeLine(ui, act)
}

@Composable
fun ScaleChip(s: ScaleState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = pour
    val on = s.link == Link.ON
    val edge by animateColorAsState(if (on) c.line else c.acc, label = "edge")
    Surface(onClick, modifier.heightIn(min = 40.dp), shape = CircleShape, color = c.card, border = BorderStroke(1.dp, edge)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            when (s.link) {
                Link.ON -> Box(Modifier.size(8.dp).background(c.green, CircleShape))
                Link.CONNECTING -> CircularProgressIndicator(Modifier.size(14.dp), c.acc, 2.dp)
                Link.OFF -> {}
            }
            val t = when (s.link) {
                Link.ON -> s.label + (s.battery?.let { " · $it%" } ?: "")
                Link.CONNECTING -> "연결 중"
                Link.OFF -> "저울 연결"
            }
            Text(t, color = if (on) c.t2 else c.acc, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Hint(ui: ScaleUi, s: ScaleState, modifier: Modifier = Modifier) {
    val t = when {
        s.link == Link.CONNECTING -> "저울에 연결하고 있어요"
        s.link == Link.OFF -> if (s.searching) "저울을 켜면 저절로 연결돼요" else "오른쪽 위에서 저울을 연결해요"
        ui.guide != null -> ui.guide.hint
        ui.signalLost -> "저울 신호가 잠깐 끊겼어요"
        ui.idle -> if (ui.autoStart) "물이 닿으면 시작해요" else "도징과 린싱이 끝나면 시작을 눌러요"
        ui.running -> "다 내리면 드리퍼를 들어요"
        else -> "멈췄어요"
    }
    val g = ui.guide?.takeIf { s.link == Link.ON }
    val col = when (g?.tone) { null, Tone.PLAIN -> pour.t2; Tone.GO, Tone.AMBER -> pour.acc; Tone.GOOD -> pour.green; Tone.WARN -> pour.red }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Crossfade(t, Modifier.heightIn(min = 22.dp), label = "hint") {
            Text(it, color = if (ui.signalLost) pour.red else col, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
        if (g != null && ui.running) Text(g.next.ifEmpty { " " }, color = pour.sub, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.Center)
    }
}

@Composable
private fun Controls(ui: ScaleUi, act: ScaleActions, modifier: Modifier = Modifier, labels: Boolean = true, gap: Dp = 26.dp) {
    val hap = LocalHapticFeedback.current
    fun tap(f: () -> Unit) = { hap.performHapticFeedback(HapticFeedbackType.LongPress); f() }
    Row(modifier, Arrangement.spacedBy(gap), if (labels) Alignment.Bottom else Alignment.CenterVertically) {
        RoundButton(Ico.tare, "영점", 52.dp, ui.connected && ui.canTare, labels, tap(act.tare))
        val src = remember { MutableInteractionSource() }
        val corner by animateDpAsState(if (ui.running) 22.dp else 36.dp, spring(dampingRatio = .6f, stiffness = 350f), label = "corner")
        val ph = ui.guide?.phase
        val name = if (ph != null) (if (ui.running) "끝내기" else if (ph == Phase.PREP) "준비 끝" else "물 부으면") else if (ui.running) "정지" else "시작"
        val can = ph == null || ui.running || ph == Phase.PREP && ui.connected
        Labeled(name, labels) {
            Surface(
                tap(act.startStop), Modifier.size(if (labels) 72.dp else 60.dp).pressScale(src).alpha(if (can) 1f else .45f), enabled = can, interactionSource = src,
                shape = RoundedCornerShape(corner), color = pour.btn, contentColor = pour.btnInk, shadowElevation = 3.dp,
            ) { Box(contentAlignment = Alignment.Center) { Crossfade(ui.running, label = "go") { Glyph(if (it) Ico.stop else Ico.play, name, 34.dp) } } }
        }
        RoundButton(Ico.reset, if (ph != null) "다시" else "리셋", 52.dp, !ui.idle || ph == Phase.READY, labels, tap(act.reset))
    }
}

@Composable
private fun Labeled(s: String, show: Boolean, f: @Composable () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    f()
    if (show) Text(s, Modifier.padding(top = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
}

@Composable
fun RoundButton(i: ImageVector, s: String, size: Dp, on: Boolean, label: Boolean, f: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Labeled(s, label) {
        Surface(
            f, Modifier.size(size).pressScale(src).alpha(if (on) 1f else .45f), enabled = on, interactionSource = src,
            shape = CircleShape, color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line),
        ) { Box(contentAlignment = Alignment.Center) { Glyph(i, s, 24.dp) } }
    }
}

@Composable
private fun AutoRow(ui: ScaleUi, act: ScaleActions) = if (ui.recipe != null) Unit else Row(
    Modifier.clip(RoundedCornerShape(12.dp)).toggleable(ui.autoStart, enabled = !ui.running, role = Role.Switch, onValueChange = act.auto)
        .alpha(if (ui.running) 0f else 1f).padding(horizontal = 10.dp).heightIn(min = 48.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Text("붓기 시작하면 자동 시작", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
    Switch(ui.autoStart, null, colors = SwitchDefaults.colors(checkedTrackColor = pour.btn, checkedThumbColor = pour.btnInk, uncheckedTrackColor = pour.well, uncheckedThumbColor = pour.sub, uncheckedBorderColor = pour.line))
}

// ---------- 결과 ----------
@Composable
fun ResultPanel(
    f: Finished?, bean: Bean? = null, pack: Int = 0, water: Water? = null, hasWater: Boolean = false, onBean: () -> Unit = {}, onWater: () -> Unit = {},
    onSave: (Double?) -> Unit, onDiscard: () -> Unit,
) {
    var kept by remember { mutableStateOf(f) }
    if (f != null) kept = f
    BottomPanel(f != null, onDismiss = null) {
        val r = kept ?: return@BottomPanel
        val re = r.recipe
        var dose by rememberSaveable(r.seconds, r.water) { mutableStateOf((r.grounds ?: r.dose)?.n().orEmpty()) }
        val d = dose.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 200 }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(re?.name ?: "저울 추출", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            r.score?.let { Score(it) }
        }
        if (re != null && re.endMin != null && re.endMax != null) EndNote(r.seconds, re.endMin, re.endMax)
        Stats(r.seconds, r.poured, d, Modifier.padding(top = 14.dp))
        if (LocalConfiguration.current.screenHeightDp >= 480) Curve(r.samples, Modifier.fillMaxWidth().height(150.dp).padding(top = 12.dp), recipe = re)
        if (r.steps.isNotEmpty()) StepTable(r.steps, Modifier.padding(top = 12.dp))
        if (r.bypass > 0) Note("서버에 더한 물 ${r.bypass.n()}g")
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp).heightIn(min = 50.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Text("원두 양", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
            BasicTextField(
                dose, { v -> if (v.length <= 5) dose = v.filter { it.isDigit() || it == '.' || it == ',' } }, Modifier.weight(1f),
                textStyle = MaterialTheme.typography.titleMedium.copy(color = pour.txt, textAlign = TextAlign.End),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, cursorBrush = SolidColor(pour.acc),
            )
            Text("g", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            if (re != null && r.grounds == null) "레시피 양으로 채웠어요. 다르면 고쳐 주세요." else if (r.dose != null) "영점을 누르기 전 가루 무게로 채웠어요. 다르면 고쳐 주세요." else "적으면 비율이 나와요.",
            Modifier.padding(top = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall,
        )
        val x = bean?.pack(pack)
        PickRow(
            bean?.label ?: "원두 고르기", when { bean == null -> "고르면 쓴 만큼 남은 양에서 빠져요"; x != null -> "얼린 봉지 ${x.no}번 · ${x.g.n()}g · 저장하면 이 봉지가 빠져요"
                d == null -> "원두 양을 적으면 남은 ${bean.left.n()}g에서 빠져요"; d > bean.left -> "${bean.left.n()}g 남아서 ${(d - bean.left).n()}g 모자라요 · 있는 만큼만 빠져요"; else -> "저장하면 ${bean.left.n()}g에서 ${d.n()}g 빠져요" },
            bean == null, onBean, Modifier.padding(top = 10.dp),
        )
        if (hasWater) PickRow(water?.name ?: "물 고르기", "", water == null, onWater, Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
            LineButton("버리기", onDiscard, Modifier.weight(1f)); MainButton("기록 저장", { onSave(d) }, Modifier.weight(1.6f))
        }
    }
}

/** 점수는 숫자만 */
@Composable
fun Score(v: Int) = Row(verticalAlignment = Alignment.Bottom) {
    Text("$v", Modifier.alignByBaseline(), color = pour.txt, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = TNUM))
    Text("점", Modifier.alignByBaseline().padding(start = 2.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun EndNote(t: Double, lo: Double, hi: Double, modifier: Modifier = Modifier) {
    val w = "${clock(lo)}~${clock(hi)}"
    val (s, ok) = if (t < lo - 10) "목표($w)보다 빨리 끝났어요 · 싱거울 수 있어요" to false else if (t > hi + 10) "목표($w)보다 늦었어요 · 떫을 수 있어요" to false else "목표 시간($w) 안에 끝났어요" to true
    Text(s, modifier.padding(top = 4.dp), color = if (ok) pour.green else pour.red, style = MaterialTheme.typography.bodyMedium)
}

/** 푸어마다 목표와 실제. 맞으면 초록, 벗어나면 빨강 */
@Composable
fun StepTable(l: List<Step>, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) {
    val num = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM)
    @Composable fun line(a: String, b: String, bc: androidx.compose.ui.graphics.Color, c: String, cc: androidx.compose.ui.graphics.Color, head: Boolean = false, sub: String = "") = Row(Modifier.fillMaxWidth().padding(vertical = if (head) 3.dp else 5.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val st = if (head) MaterialTheme.typography.bodySmall else num
        Column(Modifier.weight(1.1f)) { Text(a, color = if (head) pour.sub else pour.txt, style = if (head) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM)) }
        Text(b, Modifier.weight(1f), color = bc, style = st, textAlign = TextAlign.End); Text(c, Modifier.weight(1f), color = cc, style = st, textAlign = TextAlign.End)
    }
    line("푸어", "무게", pour.sub, "시작", pour.sub, true)
    l.forEachIndexed { i, s ->
        val late = s.late; val prev = if (i > 0) l[i - 1].endW else 0.0
        val rate = if (s.endW != null && prev != null && s.startT != null && s.endT != null && s.endT > s.startT + .5) "${((s.endW - prev) / (s.endT - s.startT)).coerceAtLeast(0.0).g()}g/s" else ""
        line(
            s.name.ifEmpty { "${i + 1}차" }, (s.endW?.let { "${it.g()} / " } ?: "- / ") + (if (s.targetMax != null) "${s.target.n()}~${s.targetMax.n()}" else s.target.n()), when (s.hit) { true -> pour.green; false -> pour.red; null -> pour.sub },
            (s.startT?.let(::clock) ?: "-") + (s.at?.let { " / ${clock(it)}" } ?: ""), if (late == null || i == 0) pour.txt else if (kotlin.math.abs(late) <= 3) pour.green else pour.red, sub = rate,
        )
    }
}

@Composable
fun Stats(seconds: Double, water: Double, dose: Double?, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(vertical = 12.dp),
) {
    val items = listOf(
        "시간" to if (seconds > 0) clock(seconds) else "-", "부은 물" to "${water.g()}g",
        "평균 유량" to if (seconds > 0) "${(water / seconds).g()}g/s" else "-", "비율" to (dose?.let { "1:${(water / it).g()}" } ?: "-"),
    )
    items.forEach { (k, v) ->
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(k, color = pour.sub, style = MaterialTheme.typography.bodySmall)
            Text(v, color = pour.txt, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
        }
    }
}

// ---------- 저울 고르기 ----------
@Composable
fun ScalePanel(
    open: Boolean, s: ScaleState, known: Map<String, String>, onDismiss: () -> Unit,
    onPick: (String, String) -> Unit, onDisconnect: () -> Unit, onForget: (String) -> Unit, onDemo: () -> Unit,
) = BottomPanel(open, onDismiss) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(if (s.link == Link.ON) "연결된 저울" else "저울 고르기", style = MaterialTheme.typography.titleMedium)
        if (s.searching && s.link == Link.OFF) CircularProgressIndicator(Modifier.size(18.dp), pour.acc, 2.dp)
    }
    if (s.link == Link.ON) {
        Text(s.label + (s.battery?.let { " · 배터리 $it%" } ?: ""), Modifier.padding(vertical = 14.dp), color = pour.t2, style = MaterialTheme.typography.bodyLarge)
        LineButton(if (s.demo) "체험 끝내기" else "연결 끊기", { onDisconnect(); onDismiss() }, Modifier.fillMaxWidth())
        return@BottomPanel
    }
    Text("저울을 켜면 여기에 나타나요. 한 번 연결한 저울은 다음부터 저절로 연결돼요.", Modifier.padding(top = 6.dp, bottom = 10.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
    val near = s.found.sortedWith(compareByDescending<com.keendult.pour.test.scale.Found> { it.known }.thenBy { it.name })
    near.forEach { f -> ScaleRow(f.name, if (f.known) "연결했던 저울" else "새 저울", true) { onPick(f.address, f.name) } }
    known.filterKeys { a -> near.none { it.address == a } }.forEach { (a, n) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ScaleRow(n.ifEmpty { a }, "꺼져 있거나 멀리 있어요", false) {} }
            TextButton({ onForget(a) }) { Text("지우기", color = pour.sub) }
        }
    }
    LineButton("저울 없이 체험하기", { onDemo(); onDismiss() }, Modifier.fillMaxWidth().padding(top = 12.dp))
}

@Composable
private fun ScaleRow(name: String, sub: String, on: Boolean, f: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = on, onClick = f).padding(vertical = 10.dp, horizontal = 4.dp).alpha(if (on) 1f else .55f),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Glyph(Ico.scale, null, 24.dp, if (on) pour.acc else pour.sub)
    Column(Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall)
    }
}
