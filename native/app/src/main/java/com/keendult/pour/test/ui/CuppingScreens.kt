package com.keendult.pour.test.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.CupSheet
import com.keendult.pour.test.CupWeight
import com.keendult.pour.test.CuppingViewModel
import com.keendult.pour.test.data.CUP_CHECKS
import com.keendult.pour.test.data.CUP_L
import com.keendult.pour.test.data.CUP_LANE
import com.keendult.pour.test.data.CUP_LIKES
import com.keendult.pour.test.data.CUP_SCORES
import com.keendult.pour.test.data.Calib
import com.keendult.pour.test.data.CupStage
import com.keendult.pour.test.data.Cupping
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.autoGap
import com.keendult.pour.test.data.cupDelay
import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.grinders
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.oddDose
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.ScaleState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

class CuppingActs(val scale: () -> Unit = {}, val start: () -> Unit = {}, val help: () -> Unit = {}, val bean: (Int) -> Unit = {})

private fun f2(v: Double) = "%.2f".format(Locale.US, v)
private fun mm(sec: Int) = "%d:%02d".format(sec / 60, sec % 60)
private fun soon(sec: Int) = if (sec >= 60) mm(sec) else "${sec}초"
private fun cupDay(ms: Long) = SimpleDateFormat("M월 d일", Locale.KOREAN).format(Date(ms))
private val Cupping.sub get() = "${cups}잔씩 · 원두 ${dose.g()}g · 물 ${water}g"
/** 이름을 안 정한 샘플은 "샘플 A"로만 */
private fun Cupping.called(i: Int, name: String) = if (samples[i].name.isEmpty() && samples[i].beanId == null) name else "${CUP_L[i]} $name"
private fun like(k: String) = CUP_LIKES.find { it.first == k }?.second

// ---------- 커핑 탭 ----------
@Composable
fun CuppingTab(vm: CuppingViewModel, scale: ScaleState, acts: CuppingActs) = Column(Modifier.fillMaxSize().background(pour.bg)) {
    val old = vm.view?.let { id -> vm.saved.find { it.id == id } }
    BackHandler(vm.history) { if (old != null) vm.view = null else vm.history = false }
    val two = twoUp()
    if (vm.history && old != null && !two) { CupResult(old, { vm.view = null }, { vm.delete(old.id) }); return@Column }
    TopBar("커핑", tabs = { MenuTabs(listOf(false to "준비", true to if (vm.saved.isEmpty()) "기록" else "기록 ${vm.saved.size}"), vm.history) { vm.history = it; vm.view = null } }) {
        Box(Modifier.weight(1f), Alignment.CenterEnd) { ScaleChip(scale, acts.scale, Modifier.widthIn(max = 170.dp)) }
    }
    val c = vm.now ?: return@Column
    if (vm.history && two && vm.saved.isNotEmpty()) {
        val x = old ?: vm.saved.first()
        TwoPage(Modifier.weight(1f), { CupHistory(vm.saved, x.id, 0.dp) { vm.view = it } }) { androidx.compose.runtime.key(x.id) { CupResult(x, null, { vm.delete(x.id) }) } }
    } else if (vm.history) CupHistory(vm.saved) { vm.view = it } else if (c.step != Cupping.SETUP) Resume(vm, c) else Setup(vm, c, scale, acts)
}

/** 나갔다 온 커핑 */
@Composable
private fun Resume(vm: CuppingViewModel, c: Cupping) = Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
    var ask by rememberSaveable { mutableStateOf(false) }
    val one = Modifier.widthIn(max = 640.dp).fillMaxWidth()
    Column(one.padding(bottom = 8.dp), Arrangement.spacedBy(4.dp)) {
        Text(if (c.step == Cupping.RESULT) "저장하지 않은 커핑이 있어요" else "하던 커핑이 있어요", color = pour.txt, style = MaterialTheme.typography.titleLarge)
        Text("${day(c.t0 ?: c.at)} 시작 · 샘플 ${c.samples.size}개", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
        Text(c.samples.indices.joinToString(" · ") { c.short(it) }, color = pour.sub, style = MaterialTheme.typography.bodyMedium)
    }
    MainButton(if (c.step == Cupping.RESULT) "결과 보기" else "이어서 하기", vm::resume, one)
    LineButton("버리고 새로 시작", { ask = true }, one)
    if (ask) AskDialog("이번 커핑을 버릴까요?", "적은 점수와 측정한 무게가 지워져요. 고른 원두는 남아요.", "버리기", vm::discard) { ask = false }
}

@Composable
private fun Setup(vm: CuppingViewModel, c: Cupping, scale: ScaleState, acts: CuppingActs) {
    val what = @Composable {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text("무엇을 비교할까요?", Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleLarge); HelpButton("커핑 안내 보기", acts.help)
        }
        Text("샘플을 눌러 원두와 분쇄도를 정해요. 그냥 시작해도 돼요.", Modifier.padding(top = 3.dp), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
        Label("샘플")
        c.samples.forEachIndexed { i, x -> Row2("${CUP_L[i]}", x.name.ifEmpty { "원두 고르기" }, x.grind.ifEmpty { "분쇄도 안 적음" }, x.name.isEmpty()) { vm.show(CupSheet("smp", i), it) } }
        if (c.samples.size < CUP_L.length) TextButton(vm::add, Modifier.offset(x = (-12).dp)) { Text("샘플 더하기", color = pour.acc, style = MaterialTheme.typography.titleSmall) }
    }
    val same = @Composable {
        Label("지난번과 같게")
        SetLine("한 컵", c.sub) { vm.show(CupSheet("cup"), it) }
        if (c.samples.size > 1) SetLine("붓는 간격", gapText(c)) { vm.show(CupSheet("gap"), it) }
        SetLine("적는 방식", if (c.pro) "점수로 (SCA 100점)" else "간단히") { vm.show(CupSheet("how"), it) }
    }
    val go = @Composable { m: Modifier -> MainButton(if (scale.link == Link.ON) "저울로 가루 담기" else "마른 향부터 시작", acts.start, m) }
    if (twoUp()) TwoPage(Modifier.fillMaxHeight(), { Column(Modifier.fillMaxSize().scrolls().padding(top = 4.dp, bottom = 12.dp)) { what() } }) {
        Column(Modifier.weight(1f).fillMaxWidth().scrolls().padding(top = 4.dp, bottom = 12.dp)) { same() }; go(Modifier.fillMaxWidth().padding(vertical = 10.dp))
    } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).fillMaxWidth().scrolls().padding(horizontal = EDGE).padding(top = 4.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) { what(); same() } }
        go(Modifier.padding(horizontal = EDGE, vertical = 10.dp).widthIn(max = 640.dp).fillMaxWidth())
    }
}
private fun gapText(c: Cupping) = when (val s = c.gap) { null -> "직접 정함"; 0 -> "한꺼번에"; autoGap(c.samples.size, c.cups) -> "자동 · ${s}초씩 차례로"; else -> "${if (s == 60) "1분" else "${s}초"}씩 차례로" }

/** 누른 자리를 알려 주는 줄 */
@Composable
private fun Tap(f: (Rect?) -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    var at by remember { mutableStateOf<Rect?>(null) }
    Column(Modifier.onGloballyPositioned { at = it.boundsInWindow() }) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { f(at) }.then(modifier), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content)
        Rule()
    }
}
@Composable private fun Rule() = Box(Modifier.fillMaxWidth().height(1.dp).background(pour.line))
@Composable
private fun Row2(key: String, title: String, sub: String, empty: Boolean, f: (Rect?) -> Unit) = Tap(f, Modifier.heightIn(min = 56.dp).padding(vertical = 6.dp)) {
    Key(key)
    Column(Modifier.weight(1f)) {
        Text(title, color = if (empty) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Glyph(Ico.next, null, 18.dp, pour.sub)
}
@Composable private fun Key(s: String) = Text(s, Modifier.widthIn(min = 18.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
@Composable
private fun SetLine(name: String, value: String, f: (Rect?) -> Unit) = Tap(f, Modifier.heightIn(min = 48.dp)) {
    Text(name, Modifier.width(64.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    Text(value, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), maxLines = 2, overflow = TextOverflow.Ellipsis)
    Glyph(Ico.next, null, 18.dp, pour.sub)
}

@Composable
private fun CupHistory(l: List<Cupping>, on: String? = null, edge: Dp = EDGE, onOpen: (String) -> Unit) {
    if (l.isEmpty()) { Empty("아직 커핑 기록이 없어요.\n커핑을 끝내고 기록 저장을 누르면 여기에 모여요.", if (LocalHinge.current?.book == false) Modifier.fillMaxWidth().padding(top = 48.dp) else Modifier.fillMaxSize().onePage()); return }   // 접어 세우면 위 면에
    HintList(Modifier.fillMaxSize(), PaddingValues(edge, 4.dp, edge, 20.dp), Arrangement.spacedBy(10.dp)) {
        items(l.size, { l[it].id }) { j ->
            val c = l[j]; val top = c.rank().first()
            PressBox({ onOpen(c.id) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = if (c.id == on) BorderStroke(1.5.dp, pour.acc) else BorderStroke(1.dp, pour.line)) {
                Row(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Text(c.short(top), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (!c.rated(top)) "샘플 ${c.samples.size}개 · ${if (c.pro) "점수" else "평가"} 안 적음" else if (c.samples.size > 1) "샘플 ${c.samples.size}개 가운데 1등" else "샘플 1개", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
                        Text(day(c.date), color = pour.sub, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(if (!c.rated(top)) "-" else if (c.pro) f2(c.samples[top].total(c.cups)) else like(c.samples[top].like) ?: "-", style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM))
                }
            }
        }
    }
}

// ---------- 진행 ----------
private val STEPS = listOf("가루", "마른 향", "붓기", "브레이크", "맛보기", "식으며")

/** 원과 그 아래에 보여 줄 말 */
private class Now(val turn: Double, val top: String, val big: String, val unit: String, val under: String, val two: List<Pair<String, String>>, val title: String, val sub: String, val note: String, val says: String? = null)

@Composable
fun CuppingScreen(vm: CuppingViewModel, scale: ScaleState, acts: CuppingActs) {
    val c = vm.now ?: return
    BackHandler { vm.leave() }
    Box(Modifier.fillMaxSize().background(pour.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        if (c.step == Cupping.RESULT) CupResult(c, vm::leave, null, vm::fix, vm::save) { vm.show(CupSheet("cell", it), null) } else Run(vm, c, scale, acts)
    }
}

/** 지금 단계 (단계 줄의 번호)와 고른 샘플 */
private fun place(vm: CuppingViewModel, c: Cupping, st: List<CupStage>): Pair<Int, Int> {
    if (c.sc == "dose") return 0 to c.slot.first
    if (c.t0 == null && c.step == Cupping.DRY) return (if (c.sc == "water" && vm.weight.filling) 2 else 1) to 0
    if (c.sc == "water") return 2 to c.slot.first
    val m = vm.minutes(c); val n = c.samples.size
    // 가장 최근에 단계가 바뀐 샘플
    val focus = (0 until n).filter { c.min(it, m) >= 0 }.minByOrNull { c.min(it, m) - st[it].from } ?: 0
    val sel = vm.picked.takeIf { it in 0 until n }
    vm.peek?.let { p -> return (if (p == CupStage.BREAK) 3 else if (p == CupStage.TASTE) 4 else 5) to (sel ?: focus) }
    if (st.any { it >= CupStage.TASTE }) { val s = sel ?: focus.takeIf { st[it] >= CupStage.TASTE } ?: st.indexOfLast { it >= CupStage.TASTE }; return (if (st[s] >= CupStage.COOL) 5 else 4) to s }
    return (if (st[focus] >= CupStage.BREAK) 3 else 2) to focus
}

private fun saying(vm: CuppingViewModel, c: Cupping, st: List<CupStage>, at: Int, sel: Int, w: CupWeight, on: Boolean): Now {
    val m = vm.minutes(c); val many = c.samples.size > 1; val L = { i: Int -> if (many) "${CUP_L[i]} " else "" }
    if (c.sc != null && !(c.sc == "water" && c.t0 == null && !w.filling)) {
        val dose = c.sc == "dose"; val (i, n) = c.slot; val tg = if (dose) Math.round(c.dose * 10) / 10.0 else c.water.toDouble(); val rest = tg - w.value; val near = abs(rest) <= if (dose) .1 else 2.0
        val who = "${CUP_L[i]}${if (c.cups > 1) " ${n + 1}번 컵" else ""} · ${c.short(i)}"
        val wait = if (!dose && n == 0 && c.t0 != null) ceil((c.off[i]) - m * 60).toInt() else 0
        val late = if (c.t0 != null) st.indexOfFirst { it >= CupStage.BREAK } else -1
        val title = when { !on -> "저울이 끊겼어요"; !w.alive -> "저울에서 무게가 안 와요"; !w.filling && wait > 0 -> "${soon(wait)} 뒤에 부어요"; !w.filling -> "컵을 올려요"; near -> "딱 맞아요"; rest > 0 -> "${rest.g()}g 더"; else -> "${(-rest).g()}g 넘었어요" }
        val note = when {
            !on -> "오른쪽 위에서 다시 연결하거나 저울 없이 해요"; late >= 0 -> "${CUP_L[late]} 브레이크 할 시간이에요 · 건너뛰어도 돼요"
            !w.filling -> "올리면 0으로 맞춰요"; dose -> "다 담고 컵을 내리면 넘어가요"; else -> "컵 가장자리까지 붓고, 컵을 내리면 넘어가요"
        }
        val v = if (w.alive) shown(w.value) else "-"
        return if (dose) Now((w.value / tg).coerceIn(0.0, 1.0), "", v, "가루(g)", "목표 ${tg.g()}g", emptyList(), title, who, note)
        else Now((w.value / tg).coerceIn(0.0, 1.0), "", v, "물(g)", "", listOf(clock2(maxOf(0.0, m * 60)) to "시간", c.water.toString() to "목표(g)"), title, who, note, "물 ${v}그램, 목표 ${c.water}그램, 시간 ${clock2(maxOf(0.0, m * 60))}")
    }
    if (c.t0 == null) {
        val s = ((vm.clock - (c.dry0 ?: vm.clock)) / 1000.0).coerceIn(0.0, 900.0)
        return Now(s / 900, "갈고 나서", clock2(s), "", if (s >= 900) "15분이 지났어요" else "15분 안에 물 붓기", emptyList(), "마른 향을 맡아요", if (c.sc != null) "${L(0)}컵을 저울에 올리고 부어요" else "${L(0).ifEmpty { "컵" }.trim()}부터 차례로 부어요", if (c.sc != null) "첫 물이 닿으면 시간이 시작돼요" else "", "갈고 나서 ${clock2(s)}")
    }
    val end = m >= c.endMin; val t = clock2(m * 60)
    val next = c.samples.indices.mapNotNull { i -> CupStage.entries.firstOrNull { it.from > c.min(i, m) }?.takeIf { it != CupStage.END }?.let { Triple(it.from - c.min(i, m), i, it) } }.minByOrNull { it.first }
    val under = if (end) "다 식었어요" else next?.let { (d, i, s) -> "다음 ${L(i)}${if (s == CupStage.CRUST) "붓기" else s.title} ${soon(ceil(d * 60).toInt())}" } ?: "천천히 맛봐요"
    val f = c.samples.indices.filter { c.min(it, m) >= 0 }.minByOrNull { c.min(it, m) - st[it].from } ?: 0
    val (a, b, n) = when {
        at == 2 && st[f] == CupStage.CRUST && c.min(f, m) * 60 < 20 * c.cups + 5 && c.pt.getOrNull(f)?.any { it != null } != true -> Triple("${L(f)}물 붓기", "컵 가장자리까지 ${c.water}g", "")
        at == 2 -> Triple("젖은 향을 맡아요", "그대로 두고 맡아요. 위에 뜬 가루는 건드리지 않아요", "")
        st[f] == CupStage.SKIM -> Triple("${L(f)}걷어내기", "위에 뜬 거품과 가루를 걷어내요", "숟가락은 매번 헹궈요")
        else -> Triple("${L(f)}브레이크", if (c.pro) "3번 젓고 향을 맡아 점수를 적어요" else "숟가락으로 3번 젓고 향을 맡아요", "")
    }
    return Now(m / 25, if (end) "끝" else "시간", t, "", under, emptyList(), a, b, n, "시간 $t, $under")
}

@Composable
private fun Run(vm: CuppingViewModel, c: Cupping, scale: ScaleState, acts: CuppingActs) {
    val on = scale.link == Link.ON; val w = vm.weight; val st = vm.stages(c); val (at, sel) = place(vm, c, st); val s = saying(vm, c, st, at, sel, w, on)
    val weighing = c.sc == "dose" || c.sc == "water" && (c.t0 != null || w.filling)
    val first = if (c.sc == "dose" || c.g.isNotEmpty()) 0 else 1; val names = STEPS.drop(first)
    val head = @Composable { StageHead(if (c.samples.size > 1) "커핑 · 샘플 ${c.samples.size}개" else "커핑", c.sub, vm::leave) { ScaleChip(scale, acts.scale, Modifier.widthIn(max = 150.dp)) } }
    // 다 부은 뒤에는 단계 이름을 눌러 먼저 적을 수 있음
    val free = c.t0 != null && c.sc == null
    val bar = @Composable { StepBar(names, at - first, onPick = { i -> vm.peek(when (i + first) { 3 -> CupStage.BREAK; 4 -> CupStage.TASTE; else -> CupStage.COOL }) }, can = { free && it + first >= 3 }) }
    val dial = @Composable { m: Modifier -> NumberDial(s.top, s.big, s.unit, s.under, s.turn.coerceIn(0.0, 1.0), true, m, s.two, s.says) }
    val words = @Composable {
        Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
            Text(if (at >= 4) STEPS[at] else s.title, color = pour.acc, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.Center)
            Text(if (at == 4) "뜨거울 때 떠서 후루룩 맛봐요" else if (at == 5) "식으면서 달라진 맛을 봐요" else s.sub, color = pour.txt, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (at < 4 && s.note.isNotEmpty()) Text(s.note, color = pour.sub, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
    val body = @Composable { alone: Boolean ->
        if (at >= 4) Score(vm, c, sel, at == 5, st)
        else {
            if (!alone) words()
            Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) { c.samples.indices.forEach { Slot(vm, c, it, at, st, weighing) } }
        }
    }
    val low = @Composable {
        Column(Modifier.fillMaxWidth().widthIn(max = 520.dp)) {
            if (weighing) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton(if (w.filling) "이 잔 다시" else "이전 잔", vm::previous, Modifier.weight(1f), enabled = w.filling || c.k > 0)
                LineButton("영점", vm::zero, Modifier.weight(1f), enabled = w.alive)
                LineButton(if (w.filling && w.value > 0) "다음 잔" else "건너뛰기", vm::next, Modifier.weight(1f))
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton("점수표 전체", { vm.show(CupSheet("full", sel), null) }, Modifier.weight(1f))
                if (c.t0 == null && c.sc == null) MainButton("물 붓기 시작", vm::pour, Modifier.weight(1.4f))
                else if (c.t0 != null) LineButton("결과 보기", vm::result, Modifier.weight(1f))
            }
            Box(Modifier.fillMaxWidth().height(48.dp), Alignment.Center) { if (c.sc != null) TextButton(vm::noScale) { Text("저울 없이 하기", color = pour.t2) } }
        }
    }
    StageFrame(head, bar, { dial(it) }, { words() }, {}, { m, _ -> Column(m, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Column(Modifier.weight(1f).fillMaxWidth().scrolls()) { body(true) }; low() } }) {
        if (maxWidth > maxHeight && maxWidth >= 560.dp) Row(Modifier.fillMaxSize().padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            dial(Modifier.fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                head(); bar(); Column(Modifier.weight(1f).fillMaxWidth().scrolls()) { body(false) }; low()
            }
        } else Column(Modifier.fillMaxSize().padding(horizontal = EDGE), horizontalAlignment = Alignment.CenterHorizontally) {
            head(); bar(); Stand {
            Spacer(Modifier.height(STAGE_GAP)); dial(Modifier.size(stageDial()))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().widthIn(max = 520.dp).padding(top = 10.dp)) {
                Column(Modifier.fillMaxWidth().scrolls().heightIn(min = maxHeight), if (at >= 4) Arrangement.Top else Arrangement.SpaceBetween) { body(false) }
            }
            low()
        } }
    }
}

/** 샘플 한 줄: 이름과 지금 상태, 오른쪽에 그 단계에서 적을 것 */
@Composable
private fun Slot(vm: CuppingViewModel, c: Cupping, i: Int, at: Int, st: List<CupStage>, weighing: Boolean) = Column {
    val f = if (at == 0) "g" else "wa"; val got = List(c.cups) { c.cell(f, i, it) }; val here = weighing && c.slot.first == i
    val m = vm.minutes(c); val left = { t: Double -> ceil((t - c.min(i, m)) * 60).toInt() }
    val (text, hot) = when {
        weighing -> {
            val l = got.filterNotNull(); val w = l.joinToString(" · ") { it.g() }
            if (here) (if (l.isEmpty()) "지금" else "${w}g · 지금") to true
            else if (l.isNotEmpty()) "${w}g" + (if (at == 2 && c.cups == 1) c.cell("pt", i, 0)?.let { " · ${mm(it.toInt())}" }.orEmpty() else "") to false
            else (if (i < c.slot.first) "안 잼" else if (at == 2 && c.t0 != null && (c.off[i]) > m * 60) "${mm(c.off[i])}에 부어요" else "") to false
        }
        at == 2 -> if (c.min(i, m) < 0) "${soon(left(0.0))} 뒤 붓기" to false else "${mm(c.off[i])}에 부음" to false
        at == 3 -> when { st[i] >= CupStage.TASTE -> "끝" to false; st[i] == CupStage.SKIM -> "걷어내기" to true; st[i] == CupStage.BREAK -> "지금" to true; else -> "${soon(left(3.0))} 뒤" to false }
        else -> "" to false
    }
    Row(Modifier.fillMaxWidth().then(if (weighing && got.any { it != null }) Modifier.clickable(onClickLabel = "측정값 고치기") { vm.show(CupSheet("cell", i), null) } else Modifier).heightIn(min = 44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Key("${CUP_L[i]}")
        Text(c.short(i), Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (text.isNotEmpty()) Text(text, color = if (hot) pour.acc else pour.t2, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
        if (!weighing && (at == 1 || at == 3) && c.pro) Mini(c.samples[i].scores["fa"], "${CUP_L[i]} 향") { up -> vm.set { it.edit(i) { x -> x.step("fa", up) } } }
        else if (!weighing) NoteLink(vm, c, i, Modifier.widthIn(max = 150.dp))
    }
    Rule()
}

@Composable
private fun NoteLink(vm: CuppingViewModel, c: Cupping, i: Int, modifier: Modifier = Modifier, empty: String = "맛 노트") = c.samples[i].let { x ->
    Text(
        x.flavors.joinToString(" · ").ifEmpty { x.memo.ifEmpty { empty } }, modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "${CUP_L[i]} 맛 노트 적기", role = Role.Button) { vm.show(CupSheet("note", i), null) }.heightIn(min = 44.dp).wrapContentHeight().padding(horizontal = 4.dp),
        color = pour.acc, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Mini(v: Double?, name: String, f: (Boolean) -> Unit) = MiniBox(v?.let(::f2) ?: "-", name, f)
@Composable
private fun MiniBox(v: String, name: String, f: (Boolean) -> Unit) = Row(Modifier.background(pour.card, RoundedCornerShape(10.dp)).border(1.dp, pour.line, RoundedCornerShape(10.dp)), verticalAlignment = Alignment.CenterVertically) {
    @Composable fun b(up: Boolean) = Box(Modifier.size(44.dp, 38.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { f(up) }, Alignment.Center) { Glyph(if (up) Ico.plus else Ico.minus, "$name ${if (up) "올리기" else "내리기"}", 20.dp, pour.t2) }
    b(false); Text(v, Modifier.widthIn(min = 46.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.Center, maxLines = 1, softWrap = false); b(true)
}

/** 맛보기 · 식으며: 샘플을 바꿔 가며 적음 */
@Composable
private fun Score(vm: CuppingViewModel, c: Cupping, i: Int, cool: Boolean, st: List<CupStage>) = Column(Modifier.fillMaxWidth()) {
    SampleTabs(c, i, st.mapIndexed { j, s -> if (s < CupStage.TASTE) ceil((8 - c.min(j, vm.minutes(c))) * 60).toInt() else 0 }, vm::pick)
    if (!c.pro) LikeRow(vm, c, i) else { if (cool) { Checks(vm, c, i); ScoreRow(vm, c, i, "overall"); DefRow(vm, c, i) } else listOf("flavor", "after", "acid", "body", "balance").forEach { ScoreRow(vm, c, i, it) } }
    Line2("맛 노트") { NoteLink(vm, c, i, Modifier.widthIn(max = 220.dp), "적기") }
    if (c.pro) Text(if (!c.rated(i)) "아직 적은 점수가 없어요" else "지금까지 ${f2(c.samples[i].total(c.cups))}점" + c.samples[i].left.let { if (it > 0) " · ${it}칸 남음" else "" }, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = pour.t2, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.End)
}
@Composable
private fun SampleTabs(c: Cupping, on: Int, wait: List<Int>, f: (Int) -> Unit) = Column {
    if (c.samples.size > 1) Row(Modifier.fillMaxWidth().slides(), Arrangement.spacedBy(18.dp)) {
        c.samples.indices.forEach { i ->
            Row(Modifier.selectable(i == on, role = Role.Tab) { f(i) }.heightIn(min = 44.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                Text(c.called(i, c.short(i).split(' ').let { w -> w.take(2).joinToString(" ").takeIf { it.length <= 9 } ?: w[0].take(9) }), color = if (i == on) pour.acc else pour.t2, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
                wait.getOrElse(i) { 0 }.let { if (it > 0) Text(soon(it), color = pour.sub, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false) }
            }
        }
    } else Text(c.short(0), Modifier.heightIn(min = 40.dp).wrapContentHeight(), color = pour.txt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Rule()
}
@Composable
private fun Line2(name: String, end: @Composable () -> Unit) = Column { Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text(name, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyMedium); end() }; Rule() }
@Composable
private fun ScoreRow(vm: CuppingViewModel, c: Cupping, i: Int, k: String) = Column {
    val name = CUP_SCORES.first { it.first == k }.second; val x = c.samples[i]; val sense = if (k == "acid") x.acidI else if (k == "body") x.bodyI else null
    var at by remember { mutableStateOf<Rect?>(null) }
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).onGloballyPositioned { at = it.boundsInWindow() }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).then(if (sense != null) Modifier.clickable(onClickLabel = "$name 세기 고르기", role = Role.Button) { vm.show(CupSheet(k, i), at) } else Modifier).heightIn(min = 44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(name, color = pour.txt, style = MaterialTheme.typography.bodyMedium)
            if (sense != null) Text(sense.ifEmpty { "세기" }, color = pour.acc, style = MaterialTheme.typography.labelLarge)
        }
        Mini(x.scores[k], name) { up -> vm.set { it.edit(i) { y -> y.step(k, up) } } }
    }
    Rule()
}
@Composable
private fun Checks(vm: CuppingViewModel, c: Cupping, i: Int) = CUP_CHECKS.forEach { (k, name) ->
    Line2(name) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(c.cups) { n ->
                val on = c.samples[i].check(k, n)
                Box(Modifier.size(42.dp, 38.dp).clip(RoundedCornerShape(10.dp)).background(pour.card).border(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line, RoundedCornerShape(10.dp)).toggleable(on, role = Role.Checkbox) { vm.set { it.edit(i) { x -> x.toggle(k, n, c.cups) } } }.semantics { contentDescription = "$name ${n + 1}번 컵" }, Alignment.Center) {
                    Glyph(if (on) Ico.check else Ico.close, null, 18.dp, if (on) pour.acc else pour.sub)
                }
            }
        }
    }
}
@Composable
private fun DefRow(vm: CuppingViewModel, c: Cupping, i: Int) = Line2("결점 빼기") { MiniBox(c.samples[i].def.let { if (it > 0) "−$it" else "0" }, "결점") { up -> vm.set { it.edit(i) { x -> x.copy(def = (x.def + if (up) 2 else -2).coerceIn(0, 40)) } } } }
@Composable
private fun LikeRow(vm: CuppingViewModel, c: Cupping, i: Int) = Column(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp)) { Text("어땠어요?", color = pour.txt, style = MaterialTheme.typography.bodyMedium); Options(CUP_LIKES, c.samples[i].like, { k -> vm.set { it.edit(i) { x -> x.copy(like = if (x.like == k) "" else k) } } }) }

// ---------- 결과 ----------
@Composable
fun CupResult(c: Cupping, /** null = 목록 옆 칸 */ onBack: (() -> Unit)?, onDelete: (() -> Unit)? = null, onFix: (() -> Unit)? = null, onSave: (() -> Unit)? = null, onCell: ((Int) -> Unit)? = null) = Column((if (onBack == null) Modifier else Modifier.onePage()).fillMaxSize().padding(horizontal = if (onBack == null) 0.dp else EDGE), horizontalAlignment = Alignment.CenterHorizontally) {
    var ask by rememberSaveable { mutableStateOf(false) }
    val rank = c.rank(); val small = MaterialTheme.typography.bodySmall; val one = Modifier.widthIn(max = 640.dp).fillMaxWidth()
    StageHead(if (onSave != null) "커핑 결과" else "커핑 기록", "${cupDay(c.date)} · 샘플 ${c.samples.size}개 · ${c.cups}잔씩", onBack, back = true)
    Column(Modifier.weight(1f).fillMaxWidth().scrolls().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(one) {
            Text(if (c.pro) "SCA 방식 100점" else "좋았던 순서", Modifier.padding(vertical = 6.dp), color = pour.sub, style = small)
            rank.forEach { i ->
                val x = c.samples[i]; val no = c.place(i)
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                    Text(no?.toString() ?: "-", Modifier.widthIn(min = 20.dp), color = pour.sub, style = MaterialTheme.typography.titleMedium)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Text(c.called(i, x.label(i)), color = pour.txt, style = MaterialTheme.typography.titleMedium)
                        listOf(x.grind, x.flavors.joinToString(" · ")).filter { it.isNotEmpty() }.let { if (it.isNotEmpty()) Text(it.joinToString("\n"), color = pour.t2, style = MaterialTheme.typography.bodyMedium) }
                        if (x.memo.isNotEmpty()) Text(x.memo, color = pour.sub, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(if (no == null) "-" else if (c.pro) f2(x.total(c.cups)) else like(x.like) ?: "-", color = if (no == 1) pour.acc else pour.txt, style = (if (c.pro) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium).copy(fontFeatureSettings = TNUM), fontWeight = FontWeight.SemiBold)
                }
                Rule()
            }
            if (c.pro) {
                if (rank.none(c::rated)) Note("점수를 적으면 순위가 나와요.") else if (rank.any { c.rated(it) && c.samples[it].left > 0 }) Note("안 적은 칸은 0점으로 더해져요.")
                Label("항목별" + if (rank.size > 1 && rank.any(c::rated)) " (가장 높은 점수는 주황)" else "")
                Cells(listOf("") + rank.map { "${CUP_L[it]}" }, true)
                CUP_SCORES.forEach { (k, n) -> val v = rank.map { c.samples[it].scores[k] }; val top = v.filterNotNull().maxOrNull(); Cells(listOf(n) + v.map { it?.let(::f2) ?: "-" }, hot = if (rank.size > 1) v.map { it != null && it == top } else emptyList()) }
                CUP_CHECKS.forEach { (k, n) -> Cells(listOf(n) + rank.map { if (c.rated(it)) c.samples[it].checkScore(k, c.cups).g() else "-" }) }
                Cells(listOf("결점") + rank.map { c.samples[it].def.let { d -> if (d > 0) "−$d" else if (c.rated(it)) "0" else "-" } })
            }
            if ((c.g + c.wa).any { r -> r.any { it != null } }) {
                Label("저울로 측정한 양"); Cells(listOf("", "가루(g)", "물(g)", "비율"), true)
                c.samples.indices.forEach { i ->
                    repeat(c.cups) { n ->
                        val a = c.cell("g", i, n); val b = c.cell("wa", i, n); val odd = c.oddDose(i, n)
                        Cells(listOf("${CUP_L[i]}${if (c.cups > 1) " ${n + 1}번" else ""}", a?.g() ?: "-", b?.g() ?: "-", if (a != null && b != null && a > 0) "1:${(b / a).g()}" else "-"), hot = listOf(odd != null), onClick = onCell?.let { { it(i) } })
                    }
                }
                if (c.samples.indices.any { i -> (0 until c.cups).any { c.oddDose(i, it) != null } }) Note("주황은 같은 샘플의 다른 잔과 가루가 0.3g 넘게 달라요.")
                if (onCell != null) Note("줄을 누르면 측정값을 고칠 수 있어요.")
            }
            if (onDelete != null) LineButton("기록 지우기", { ask = true }, Modifier.fillMaxWidth().padding(top = 22.dp), pour.red)
        }
    }
    if (onFix != null && onSave != null) Row(one.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp)) { LineButton("고치기", onFix, Modifier.weight(1f)); MainButton("기록 저장", onSave, Modifier.weight(1.6f)) }
    if (ask) AskDialog("이 커핑 기록을 지울까요?", "지우면 되돌릴 수 없어요.", "지우기", { onDelete?.invoke() }) { ask = false }
}
@Composable
private fun Cells(l: List<String>, head: Boolean = false, hot: List<Boolean> = emptyList(), onClick: (() -> Unit)? = null) = Column {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = if (onClick != null) 44.dp else 36.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        l.forEachIndexed { i, t -> Text(t, Modifier.weight(if (i == 0) 1.3f else 1f), color = if (hot.getOrElse(i - 1) { false }) pour.acc else if (i == 0 || head) pour.sub else pour.txt, style = (if (head) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium).copy(fontFeatureSettings = TNUM), textAlign = if (i == 0) TextAlign.Start else TextAlign.End, maxLines = 1, softWrap = false) }
    }
    Rule()
}

// ---------- 떠오르는 창 ----------
@Composable
fun CuppingPanels(vm: CuppingViewModel, records: List<Record>, acts: CuppingActs) {
    val c = vm.now ?: return
    val kept = remember { arrayOfNulls<CupSheet>(1) }; vm.sheet?.let { kept[0] = it }   // 닫히는 동안 내용이 먼저 사라지지 않게
    val s = kept[0] ?: return; val i = s.i.coerceIn(c.samples.indices)
    if (s.kind == "note") { if (vm.sheet != null) c.samples[i].let { x -> NoteDialog(x.flavors, x.memo, vm.flavors, { f, m -> vm.set { it.edit(i) { y -> y.copy(flavors = f, memo = m) } } }, vm::closeSheet) }; return }
    val L = CUP_L[i]
    val title = when (s.kind) { "smp" -> "샘플 $L"; "cup" -> "한 컵"; "gap" -> "붓는 간격"; "how" -> "적는 방식"; "acid" -> "산미 세기"; "body" -> "바디 세기"; "cell" -> "$L 측정값"; else -> "점수표 전체" }
    var full by remember(s) { mutableIntStateOf(i) }; val fi = full.coerceIn(c.samples.indices)
    PopPanel(vm.sheet != null, vm.from, title, if (s.kind == "full" && c.pro && c.rated(fi)) f2(c.samples[fi].total(c.cups)) else "", vm::closeSheet) {
        Column(Modifier.weight(1f, fill = false).scrolls().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp)) {
            when (s.kind) {
                "smp" -> SamplePanel(vm, c, i, records, acts)
                "cup" -> {
                    Line2("샘플마다 컵") { Stepper("${c.cups}잔", "컵 수", { vm.set { it.cups(it.cups - 1) } }, { vm.set { it.cups(it.cups + 1) } }, Modifier.width(170.dp)) }
                    Line2("물") { Stepper("${c.water}g", "물", { vm.set { it.copy(water = (it.water - 10).coerceAtLeast(100)) } }, { vm.set { it.copy(water = (it.water + 10).coerceAtMost(250)) } }, Modifier.width(170.dp)) }
                    Line2("원두") { Text("${f2(c.dose)}g", color = pour.txt, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM)) }
                    Note("물에 맞춰 원두가 정해져요. SCA 기준 1:18.2, 물은 93℃예요.")
                }
                "gap" -> GapPanel(vm, c)
                "how" -> listOf(Triple(true, "점수로", "SCA 방식 100점, 항목마다 0.25점씩"), Triple(false, "간단히", "좋아요 · 보통 · 별로와 맛 노트만")).forEach { (k, a, b) ->
                    Column(Modifier.fillMaxWidth().selectable(c.pro == k, role = Role.RadioButton) { vm.set { it.copy(pro = k) } }.padding(vertical = 12.dp)) { Text(a, color = if (c.pro == k) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall); Text(b, color = pour.sub, style = MaterialTheme.typography.bodySmall) }; Rule()
                }
                "acid", "body" -> {
                    val a = s.kind == "acid"; val x = c.samples[i]
                    Options((if (a) listOf("낮음", "보통", "높음") else listOf("가벼움", "보통", "무거움")).map { it to it }, if (a) x.acidI else x.bodyI, { v -> vm.set { it.edit(i) { y -> if (a) y.copy(acidI = if (y.acidI == v) "" else v) else y.copy(bodyI = if (y.bodyI == v) "" else v) } } })
                    Note("점수는 얼마나 좋았는지, 세기는 얼마나 강했는지예요.")
                }
                "cell" -> CellPanel(vm, c, i)
                "full" -> {
                    SampleTabs(c, fi, emptyList()) { full = it }
                    if (!c.pro) LikeRow(vm, c, fi) else { CUP_SCORES.forEach { (k, _) -> ScoreRow(vm, c, fi, k) }; Checks(vm, c, fi); DefRow(vm, c, fi); Note("결점은 잡맛이 난 컵마다 2점, 못 마실 컵마다 4점을 빼요.") }
                    if (c.samples[fi].let { it.flavors.isNotEmpty() || it.memo.isNotEmpty() }) Note(c.samples[fi].let { listOf(it.flavors.joinToString(" · "), it.memo).filter { t -> t.isNotEmpty() }.joinToString("\n") })
                }
            }
        }
        MainButton("확인", vm::closeSheet, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp))
    }
}

@Composable
private fun SamplePanel(vm: CuppingViewModel, c: Cupping, i: Int, records: List<Record>, acts: CuppingActs) {
    val x = c.samples[i]; var grind by rememberSaveable { mutableStateOf(false) }
    val tip = remember(records, x.grinder) { Calib(records, x.grinder).takeIf { it.pts.size > 1 }?.let { k -> k.set(1000.0)?.let { a -> k.set(1060.0)?.let { b -> if (a == b) a.n() else "${minOf(a, b).n()}~${maxOf(a, b).n()}" } } } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PickRow(if (x.beanId != null) x.name else "내 원두에서 고르기", if (x.beanId != null) "눌러서 바꾸기" else "", x.beanId == null, { acts.bean(i) })
        if (x.beanId == null) Field("또는 이름만 적기", x.name, { vm.name(i, it) }, hint = "예: 에티오피아 구지", max = 40)
        PickRow(x.grind.ifEmpty { "분쇄도 적기" }, "그라인더와 분쇄도", x.grind.isEmpty(), { grind = true })
        Text("커핑은 입자 1000~1060µm쯤이 기준이에요." + if (tip != null) " ${x.grinder} $tip 쯤이에요 (입자 분석 기록)." else "", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        if (c.samples.size > 1) LineButton("이 샘플 빼기", { vm.drop(i) }, Modifier.fillMaxWidth())
    }
    if (grind) GrindDialog(x.grinder, x.setting, grinders(records), listOf("같은 원두를 그라인더만 바꿔 비교해도 돼요."), tip, { g, s -> vm.grind(i, g, s) }) { grind = false }
}

@Composable
private fun GapPanel(vm: CuppingViewModel, c: Cupping) {
    val ag = autoGap(c.samples.size, c.cups); val (late, two) = cupDelay(c.off, c.cups)
    Options(listOf(0 to "한꺼번에", ag to "자동 · ${ag}초씩", 60 to "1분씩").distinctBy { it.first }, c.gap, { g -> vm.set { it.spread(g) } })
    Column(Modifier.padding(top = 10.dp)) {
        c.samples.indices.forEach { i ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Key("${CUP_L[i]}")
                Slider(c.off[i].toFloat(), { v -> vm.set { it.copy(off = it.off.mapIndexed { j, o -> if (j == i) Math.round(v / 5) * 5 else o }) } }, Modifier.weight(1f).semantics { contentDescription = "${CUP_L[i]} 붓는 시각" }, valueRange = 0f..CUP_LANE.toFloat(), colors = SliderDefaults.colors(thumbColor = pour.btn, activeTrackColor = pour.btn, inactiveTrackColor = pour.line))
                Text(mm(c.off[i]), Modifier.widthIn(min = 38.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.End)
            }
        }
    }
    if (late > 0) Note(two?.let { (a, b) -> "${CUP_L[a.i]} ${a.name}와 ${CUP_L[b.i]} ${b.name}가 겹쳐서 ${late}초쯤 밀려요." } ?: "${late}초쯤 밀려요.", warn = true)
    else Note("혼자서 해도 붓기와 브레이크가 겹치지 않아요.")
}

@Composable
private fun CellPanel(vm: CuppingViewModel, c: Cupping, i: Int) {
    var edit by rememberSaveable { mutableStateOf<String?>(null) }
    listOf("g" to "가루", "wa" to "물").forEach { (f, name) ->
        repeat(c.cups) { n -> Tap({ edit = "$f$n" }, Modifier.heightIn(min = 46.dp)) { Text(name + if (c.cups > 1) " ${n + 1}번 컵" else "", Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyMedium); Text(c.cell(f, i, n)?.let { "${it.g()}g" } ?: "적기", color = if (c.cell(f, i, n) == null) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM)) } }
    }
    edit?.let { e -> val f = e.dropLast(1); val n = e.last().digitToInt(); NumberDialog("${CUP_L[i]} ${n + 1}번 컵 ${if (f == "g") "가루" else "물"}", c.cell(f, i, n)?.g().orEmpty(), "g", "비우면 측정하지 않은 것으로 둬요.", { v -> vm.cell(f, i, n, v?.takeIf { it > 0 }?.let { com.keendult.pour.test.data.r1(it) }) }) { edit = null } }
}
