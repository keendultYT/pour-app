package com.keendult.pour.test.ui

import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.*
import com.keendult.pour.test.data.*
import com.keendult.pour.test.roasting.RoastingLabActivity
import com.keendult.pour.test.scale.*
import kotlin.math.max
import kotlin.math.roundToInt

/** 저울 메뉴의 게임 칸 */
@Composable
fun PracticeTab(vm: PracticeViewModel, records: List<Record>, scale: ScaleState, count: Int, onPart: (Int) -> Unit, onScale: () -> Unit) = Column(Modifier.fillMaxSize().background(pour.bg)) {
    ScaleBar(2, count, onPart) { ScaleChip(scale, onScale, Modifier.widthIn(max = 190.dp)) }
    val k = vm.skill(records); val last = remember(records) { vm.last(records) }
    fun go(g: Game, from: androidx.compose.ui.geometry.Rect?) { if (scale.link != com.keendult.pour.test.scale.Link.ON) onScale() else vm.start(g) }
    Sheet2(Modifier.weight(1f).onePage()) {
        Surface(Modifier.fillMaxWidth().padding(top = 4.dp), RoundedCornerShape(14.dp), pour.card, pour.txt, border = BorderStroke(1.dp, pour.line)) {
            Row(Modifier.padding(16.dp).semantics(true) {}, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Glyph(Ico.levels[k.level], null, 64.dp, pour.acc)
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    Text(k.name, style = MaterialTheme.typography.titleLarge)
                    Bar(if (k.score == null) 0f else max(.04f, k.part))
                    Text(if (k.score == null) "첫 연습을 하면 실력이 나와요" else if (k.next == null) "가장 높은 단계예요" else "평균 ${k.score!!.roundToInt()}점 · ${k.next}점이면 ${Skill.NAMES[k.level + 1]}", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Head(if (scale.link == com.keendult.pour.test.scale.Link.ON) "물만으로 · 빈 컵이나 서버를 올리면 시작해요" else "물만으로 · 저울을 연결하면 할 수 있어요")
        val train = Game.entries.filter { it.train }.mapNotNull(vm::best).maxOrNull()
        GameLine("유량 연습", "목표 유량에 맞춰 붓기 · 단계 변속, 펄스", train?.toString() ?: "처음", if (train == null) "" else "점") { vm.show("train", it) }
        listOf(Game.BLIND, Game.FLOW).forEach { g -> val best = vm.best(g); GameLine(g.title, g.sub, best?.toString() ?: "처음", if (best == null) "" else "점") { go(g, it) } }
        Head("맛으로")
        val n = remember(records) { records.count { it.flavors.isNotEmpty() } }
        GameLine("노트 맞히기", last?.let { "${ago(it.date)} 내린 ${it.bean ?: it.name}" } ?: "한 잔 내린 뒤에 할 수 있어요", if (n == 0) "처음" else "$n", if (n == 0) "" else "잔") { if (last == null) vm.show("none", it) else vm.tasting(last) }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        if (remember { RoastingLabActivity.ready(ctx) }) {
            Head("볶기")
            GameLine("고독한 로스터", "생두를 볶아 손님에게 파는 작은 매장", "", "") { ctx.startActivity(RoastingLabActivity.intent(ctx, Looks.dark)) }
            GameLine("실제 로스팅", "Buu 4.0을 연결해 내 생두를 볶아요", "", "") { ctx.startActivity(RoastingLabActivity.real(ctx)) }
        }
    }
}
private fun ago(ms: Long): String { val f = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.KOREAN); val now = System.currentTimeMillis()
    return when (f.format(java.util.Date(ms))) { f.format(java.util.Date(now)) -> "오늘"; f.format(java.util.Date(now - 86_400_000)) -> "어제"; else -> java.text.SimpleDateFormat("M월 d일에", java.util.Locale.KOREAN).format(java.util.Date(ms)) } }
@Composable
private fun Bar(v: Float) = Box(Modifier.fillMaxWidth().height(8.dp).background(pour.well, CircleShape)) { Box(Modifier.fillMaxWidth(v.coerceIn(0f, 1f)).fillMaxHeight().background(pour.btn, CircleShape)) }
@Composable
private fun GameLine(a: String, b: String, v: String, unit: String, f: (androidx.compose.ui.geometry.Rect?) -> Unit) = PopLine(f) {
    Column(Modifier.weight(1f).padding(vertical = 4.dp)) { Text(a, color = pour.txt, style = MaterialTheme.typography.titleMedium); Text(b, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    Row { Text(v, Modifier.alignByBaseline(), color = if (unit.isEmpty()) pour.sub else pour.txt, style = if (unit.isEmpty()) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM)); if (unit.isNotEmpty()) Text(unit, Modifier.alignByBaseline(), color = pour.sub, style = MaterialTheme.typography.bodySmall) }
    Glyph(Ico.next, null, 18.dp, pour.sub)
}

/** 화면을 덮는 연습 */
@Composable
fun PracticeScreens(vm: PracticeViewModel, records: List<Record>, onScale: () -> Unit) {
    if (!vm.open) return
    BackHandler { vm.close() }
    Cover(vm.play.let { it == null || it.step == Practice.Step.END }) { vm.play?.let { if (it.step == Practice.Step.END) End(vm, it, records) else Play(vm, it, onScale) } ?: vm.taste?.let { Tasting(vm, it, records) } ?: vm.past?.let { Past(vm, it) } }
}

private fun words(p: PlayUi): Pair<String, String> = when {
    !p.live -> "저울을 연결해 주세요" to "연결되면 이어서 해요"
    p.step == Practice.Step.CUP -> p.why.ifEmpty { if (p.game.train) "빈 서버를 올려 주세요" else "빈 컵을 올려 주세요" } to if (p.why.isEmpty()) (if (p.game.train) "물 ${Train.water(p.game, 99.0).roundToInt()}g쯤 들어가요. 올리면 저절로 0이 돼요" else "올리면 저절로 0이 돼요") else "빈 컵을 올리면 저절로 0이 돼요"
    p.game == Game.BLIND -> if (p.hidden) "50g에서 멈춰요" to "느낌으로 세어 보세요" else (if (p.step == Practice.Step.RUN) "${(Practice.HIDE - p.weight).coerceAtLeast(0.0).roundToInt()}g 뒤에 숨어요" else "50g을 부어요") to "25g이 넘으면 숫자가 사라져요"
    p.game == Game.FLOW -> if (p.step == Practice.Step.READY) "5g/s를 지켜요" to "주황 칸 안에 머문 시간이 점수예요" else (if (p.time < Practice.WARM) "물줄기를 맞춰요" else if (kotlin.math.abs(p.flow - Practice.RATE) <= Practice.BAND) "좋아요, 그대로" else if (p.flow < Practice.RATE) "조금 더 세게" else "조금 더 가늘게") to "지킨 시간 ${p.kept.g()}초"
    p.step == Practice.Step.READY -> "부으면 바로 시작해요" to if (p.game == Game.STEP) "8초마다 물줄기가 바뀌어요" else "5초 붓고 5초 쉬기를 여섯 번 해요"
    else -> { val now = Train.at(p.game, p.time); val next = Train.at(p.game, p.time + 3); val left = Train.long(p.game) - p.time
        (if (left > 3 && next != now) (if (next == 0.0) "곧 멈춰요" else if (now == 0.0) "곧 부어요" else "곧 ${next.roundToInt()}g/s로 ${if (next > now) "올려요" else "줄여요"}")
        else if (kotlin.math.abs(p.flow - now) <= Train.NEAR) (if (now == 0.0) "좋아요, 쉬어요" else "좋아요, 그대로") else if (p.flow < now) "조금 더 세게" else if (now == 0.0) "멈춰요" else "조금 더 가늘게") to "남은 시간 ${left.coerceAtLeast(0.0).roundToInt()}초" }
}

@Composable
private fun ColumnScope.Play(vm: PracticeViewModel, p: PlayUi, onScale: () -> Unit) {
    val (a, b) = words(p); val best = vm.best(p.game)
    val head = @Composable { StageHead(p.game.title, if (best == null) "처음 해 봐요" else "내 최고 ${best}점", vm::close) }
    val tip = @Composable { Box(Modifier.fillMaxWidth().height(STAGE_LINE), Alignment.Center) { Text(when (p.game) { Game.BLIND -> "천천히 부어도 괜찮아요"; Game.FLOW -> "처음 2초는 세지 않아요"; Game.STEP -> "단계 변속 · 2에서 10까지 갔다가 다시 2g/s"; Game.PULSE -> "펄스 · 6g/s로 붓고 쉬기" }, color = pour.sub, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    val dial = @Composable { d: Modifier ->
        when (p.game) {
            Game.BLIND -> NumberDial("부은 물(g)", if (p.hidden) "?" else shown(p.weight), "", "", if (p.hidden) .5 else (p.weight / 50).coerceIn(0.0, 1.0), p.live, d, says = if (p.hidden) "숫자를 가렸어요" else null)
            Game.FLOW -> NumberDial("유량(g/s)", p.flow.g(), "", "남은 시간 ${(Practice.LONG - p.time).coerceAtLeast(0.0).roundToInt()}초", (p.flow / 10).coerceIn(0.0, 1.0), p.live, d, band = .445..(.555), says = "유량 초당 ${p.flow.g()}그램")
            Game.STEP, Game.PULSE -> { val on = p.step == Practice.Step.RUN; val goal = Train.at(p.game, if (on) p.time else 0.0)
                NumberDial("유량(g/s)", p.flow.g(), "", "목표 ${goal.roundToInt()}g/s", (p.flow / 12).coerceIn(0.0, 1.0), p.live, d, band = (goal - Train.NEAR - .05) / 12..(goal + Train.NEAR + .05) / 12, says = "유량 초당 ${p.flow.g()}그램, 목표 ${goal.roundToInt()}그램") }
        }
    }
    val say = @Composable { Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Text(a, color = pour.txt, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.Center); Text(b, color = pour.sub, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.Center) } }
    val line = @Composable { m: Modifier -> if (p.game.train) FlowCurve(p.game, p.samples, m.fillMaxWidth(), if (p.step == Practice.Step.RUN) p.time else null) }
    val keys: @Composable RowScope.() -> Unit = {
        if (!p.live) MainButton("저울 연결", onScale, Modifier.weight(1f))
        else if (p.step == Practice.Step.CUP) LineButton("이미 올렸어요 · 0으로", vm::zero, Modifier.weight(1f))
        else if (p.step == Practice.Step.READY) LineButton("다시 0으로", vm::zero, Modifier.weight(1f))
        else LineButton("그만하기", vm::close, Modifier.weight(1f))
    }
    val foot = @Composable { Foot(keys) }
    val train = p.game.train
    StageFrame(
        head, tip, dial, { t -> if (train || t) say() }, { Row(Modifier.widthIn(max = 520.dp), content = keys) },
        { m, t -> if (train) Box(m.background(pour.card, RoundedCornerShape(16.dp)).border(1.dp, pour.line, RoundedCornerShape(16.dp)).padding(12.dp)) { line(Modifier.fillMaxHeight()) } else Box(m, Alignment.Center) { if (!t) say() } },
        Modifier.weight(1f), sayMin = if (train) 64.dp else 0.dp,
    ) {
        if (maxWidth > maxHeight && maxWidth >= 560.dp) Row(Modifier.fillMaxSize().padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            dial(Modifier.fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) { head(); Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { say(); if (train) line(Modifier.weight(1f, fill = false).height(200.dp)) }; foot() }
        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(horizontal = EDGE)) { head() }; tip(); Stand {
            Spacer(Modifier.height(STAGE_GAP)); dial(Modifier.size(stageDial()))
            if (train) { Spacer(Modifier.height(12.dp)); say(); line(Modifier.weight(1f).padding(horizontal = EDGE, vertical = 8.dp)) } else Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = EDGE).padding(top = 36.dp), Alignment.TopCenter) { say() }
            foot()
        } }
    }
}

@Composable
private fun ColumnScope.End(vm: PracticeViewModel, p: PlayUi, records: List<Record>) {
    val all = vm.scores[p.game].orEmpty(); val a = all.takeLast(6)
    Box(Modifier.padding(horizontal = EDGE)) { StageHead(p.game.title, if (p.game.train) "${p.game.sub} · 방금 결과" else "방금 결과", vm::close) }
    Sheet2(Modifier.weight(1f)) {
        Column(Modifier.fillMaxWidth().padding(top = 28.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Row { Text("${p.score}", Modifier.alignByBaseline(), color = pour.txt, style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = TNUM)); Text("점", Modifier.alignByBaseline(), color = pour.sub, style = MaterialTheme.typography.titleMedium) }
            Text(if (p.saved && all.size > 1 && p.score >= (vm.best(p.game) ?: 0)) "내 최고 점수예요" else if (p.score >= 80) "손이 아주 정확해요" else if (p.score >= 50) "감이 잡히고 있어요" else "한 번 더 해 볼까요?", color = pour.acc, style = MaterialTheme.typography.titleMedium)
            Text(p.said, Modifier.padding(top = 8.dp), color = pour.t2, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
        if (p.game.train) { FlowCurve(p.game, p.samples, Modifier.fillMaxWidth().padding(top = 14.dp).height(200.dp)); Key() ; Words("다시 하기 전에 서버를 비워 주세요.", Modifier.padding(top = 10.dp)) }
        if (!p.saved) Words("체험 저울로 해 본 점수는 남기지 않아요.", Modifier.padding(top = 16.dp)) else if (a.isNotEmpty()) {
            Head("최근 점수")
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(96.dp).semantics { contentDescription = "최근 점수 ${a.joinToString(", ")}" }, Arrangement.spacedBy(8.dp), Alignment.Bottom) {
                a.forEachIndexed { i, v -> val on = i == a.lastIndex
                    Column(Modifier.weight(1f).clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) { Text("$v", color = if (on) pour.acc else pour.txt, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TNUM)); Box(Modifier.padding(top = 4.dp).fillMaxWidth().height((v * .66f).coerceAtLeast(3f).dp).background(if (on) pour.btn else pour.line, RoundedCornerShape(6.dp))) } }
                repeat(6 - a.size) { Spacer(Modifier.weight(1f)) }
            }
            Words("최근 다섯 번의 가운데 점수 ${median(all.takeLast(5).map(Int::toDouble)).roundToInt()}점이 실력에 들어가요.", Modifier.padding(top = 14.dp))
            val k = vm.skill(records); if (k.next != null) Words("지금은 ${k.name}, ${k.next}점이면 ${Skill.NAMES[k.level + 1]}이에요.", Modifier.padding(top = 2.dp))
        }
    }
    Foot { LineButton("그만하기", vm::close, Modifier.weight(1f)); MainButton("다시 하기", vm::again, Modifier.weight(1f)) }
}

@Composable
private fun Key() = Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
    listOf("내 유량" to pour.flow, "목표" to pour.sub).forEachIndexed { i, (t, c) -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { if (i == 0) Box(Modifier.size(16.dp, 3.dp).background(c, CircleShape)) else Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(2) { Box(Modifier.size(6.dp, 2.dp).background(c)) } }; Text(t, color = pour.sub, style = MaterialTheme.typography.bodySmall) } }
}

/** 지난 유량 연습 */
@Composable
private fun ColumnScope.Past(vm: PracticeViewModel, g: Game) {
    Box(Modifier.padding(horizontal = EDGE)) { StageHead("유량 연습", "지난 기록", vm::close) }
    val l = vm.trains[g].orEmpty()
    Sheet2(Modifier.weight(1f)) {
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) { Game.entries.filter { it.train }.forEach { Chip(it.sub, it == g, { vm.past = it }) } }
        if (l.isEmpty()) Words("아직 ${g.sub} 기록이 없어요. 한 번 끝까지 하면 여기에 쌓여요.", Modifier.padding(top = 24.dp))
        else { Head("최근 ${l.size}번 · 평균 ${l.map { it.score }.average().roundToInt()}점 · 최고 ${vm.best(g)}점")
            l.forEach { r -> Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).background(pour.card, RoundedCornerShape(14.dp)).padding(12.dp)) {
                Row(Modifier.fillMaxWidth()) { Text("${r.score}", Modifier.alignByBaseline(), color = pour.txt, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TNUM)); Text("점", Modifier.alignByBaseline(), color = pour.sub, style = MaterialTheme.typography.bodySmall); Spacer(Modifier.weight(1f)); Text(java.text.SimpleDateFormat("M월 d일 HH:mm", java.util.Locale.KOREAN).format(java.util.Date(r.at)), Modifier.alignByBaseline(), color = pour.sub, style = MaterialTheme.typography.bodySmall) }
                if (r.s.size > 1) FlowCurve(g, r.s, Modifier.fillMaxWidth().padding(top = 6.dp).height(100.dp), marks = false)
            } }
        }
    }
}

// ---------- 노트 맞히기 ----------
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Tasting(vm: PracticeViewModel, x: TasteUi, records: List<Record>) {
    val r = x.record; val note = x.bean?.notes.orEmpty().isNotEmpty(); val m = x.open
    Box(Modifier.padding(horizontal = EDGE)) { StageHead("노트 맞히기", listOf(x.bean?.label ?: r.bean ?: r.name, x.bean?.roaster.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "), vm::close) }
    if (m == null) {
        Sheet2(Modifier.weight(1f)) {
            Text("어떤 맛이 나요?", Modifier.padding(top = 8.dp), color = pour.txt, style = MaterialTheme.typography.titleLarge)
            Words((if (note) "로스터리 노트는 가려 뒀어요." else "이 원두에는 적어 둔 로스터리 노트가 없어요.") + " 세 개까지 골라요.", Modifier.padding(top = 2.dp))
            vm.flavors.groups.forEach { (g, l) -> Head(g); FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { l.forEach { (w, _) -> Taste(w, vm.flavors, w in x.picks) { vm.pick(w) } } } }
        }
        Column {
            if (x.picks.isNotEmpty()) Text(x.picks.joinToString(" · "), Modifier.fillMaxWidth().padding(horizontal = EDGE).padding(top = 8.dp), color = pour.acc, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            Foot { MainButton(if (x.picks.isEmpty()) "느낀 맛을 골라 주세요" else if (note) "로스터리 노트 열기" else "기록에 남기기", vm::reveal, Modifier.weight(1f), x.picks.isNotEmpty()) }
        }
        return
    }
    Sheet2(Modifier.weight(1f)) {
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { Text(m.head, Modifier.padding(top = 10.dp), color = pour.txt, style = MaterialTheme.typography.titleLarge); Words(m.sub, Modifier.padding(top = 4.dp, bottom = 10.dp)) }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
            listOfNotNull(Triple("내가 느낀 맛", m.mine, m.same), if (m.theirs.isEmpty()) null else Triple("로스터리 노트", m.theirs, m.sameTheirs)).forEach { (t, l, on) ->
                Column(Modifier.weight(1f).fillMaxHeight().background(pour.card, RoundedCornerShape(14.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) { Text(t, color = pour.sub, style = MaterialTheme.typography.bodySmall); l.forEach { Taste(it, vm.flavors, it in on) } }
            }
        }
        val felt = remember(records) { oftenFelt(records) }; val n = records.count { it.flavors.isNotEmpty() }
        if (felt.isNotEmpty()) { Head("내가 자주 느낀 맛 · ${n}잔"); felt.take(4).forEach { (w, k) -> Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Text(w, Modifier.width(84.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis); Box(Modifier.weight(1f)) { Bar(k / n.toFloat()) }; Text("${k}번", color = pour.t2, style = MaterialTheme.typography.bodyMedium) } } }
        Words("고른 맛은 이 추출 기록의 맛 노트에도 들어가요.", Modifier.padding(top = 10.dp))
    }
    Foot { MainButton("확인", vm::close, Modifier.weight(1f)) }
}

// ---------- 떠오르는 창 ----------
@Composable
fun PracticePanels(vm: PracticeViewModel, on: Boolean, onScale: () -> Unit) {
    PopPanel(vm.sheet == "none", vm.from, "노트 맞히기", "", { vm.show("") }) { PanelBody { Words("저울이나 레시피북에서 한 잔 내리고 오면, 그 커피로 바로 할 수 있어요.") }; PanelFoot { MainButton("확인", { vm.show("") }, Modifier.weight(1f)) } }
    PopPanel(vm.sheet == "train", vm.from, "유량 연습", "", { vm.show("") }) {
        PanelBody {
            Words("목표 유량에 맞춰 물을 부어요. 벌어진 만큼 점수가 깎여요."); Spacer(Modifier.height(6.dp))
            listOf(Game.STEP to "8초마다 2, 4, 6, 8, 10g/s로 올렸다가 내려와요", Game.PULSE to "6g/s로 5초 붓고 5초 쉬기를 여섯 번").forEach { (g, t) -> val b = vm.best(g)
                GameLine(g.sub, "$t · ${Train.long(g).roundToInt()}초", b?.toString() ?: "처음", if (b == null) "" else "점") { if (on) vm.start(g) else { vm.show(""); onScale() } } }
            if (vm.trains.values.any { it.isNotEmpty() }) PopLine({ val g = vm.trains.filterValues { it.isNotEmpty() }.maxBy { it.value[0].at }.key; vm.show(""); vm.past = g }, true) { Text("지난 기록 보기", Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleMedium); Glyph(Ico.next, null, 18.dp, pour.sub) }
        }
        PanelFoot { LineButton("닫기", { vm.show("") }, Modifier.weight(1f)) }
    }
}
