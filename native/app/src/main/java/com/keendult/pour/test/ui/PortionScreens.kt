package com.keendult.pour.test.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.keendult.pour.test.PackKey
import com.keendult.pour.test.PortionUi
import com.keendult.pour.test.Sheet
import com.keendult.pour.test.ShelfViewModel
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.PLACES
import com.keendult.pour.test.data.Pack
import com.keendult.pour.test.data.placeName
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.St
import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.md
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.r1
import com.keendult.pour.test.scale.Portioner.Phase
import com.keendult.pour.test.scale.ScaleState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

private fun kindName(k: String) = placeName(k)
/** 며칠째인지, 냉동이면 멈춘 날. 로스팅 날짜가 없으면 담거나 얼린 날 */
private fun aged(b: Bean, x: Pack) = b.ageOf(x)?.let { if (x.k == "f") "로스팅 ${it}일째에 멈춤" else "로스팅 ${it}일째" } ?: if (x.k == "f") "${md(x.frozenOn)} 얼림" else "${md(x.at)} 담음"
private fun mood(st: St?) = when (st) { St.RESTING -> "디개싱 중"; St.READY -> "마시기 좋음"; St.OLD -> "향이 줄어드는 중"; else -> "" }

// ---------- 소분 탭 ----------
@Composable
fun PackList(vm: ShelfViewModel, beans: List<Bean>, selected: PackKey?, onOpen: (PackKey) -> Unit) {
    val ctx = LocalContext.current
    val any = beans.any { it.live().isNotEmpty() }
    HintList(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("go") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton("소분하기", { vm.startPortion() }, Modifier.weight(1f), beans.any { it.left > 0 })
                if (any || com.keendult.pour.test.data.showSample(beans)) LineButton("소분 QR 촬영", { vm.scan(ctx, true) { b, x -> vm.goTo = PackKey(b.id, x.k, x.no) } }, Modifier.weight(1f))
            }
        }
        if (!any) item("empty") {
            Text(
                whole("디개싱이 끝난 원두를 한 번 쓸 만큼 나눠 상온이나 냉동에 두거나 선물할 때 써요. 트레이에 담아 재고 소분 비닐이나 용기에 옮기면 하나마다 무게가 기록돼요." + if (beans.none { it.left > 0 }) "\n\n먼저 원두를 등록해 주세요." else ""),
                Modifier.fillMaxWidth().padding(20.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            )
        }
        if (com.keendult.pour.test.data.showSample(beans)) item("sample") {
            val b = vm.labelBean(com.keendult.pour.test.data.SAMPLE)!!; val x = b.packs[0]
            Section("예시 소분", "첫 소분을 기록하면 사라져요") {
                Text(b.label, style = MaterialTheme.typography.bodyLarge); Text("${x.g.n()}g · ${md(x.at)} 얼림", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                Text(whole("라벨이 어떻게 나오는지 보고, 님봇 프린터로 한 장 뽑아 볼 수 있어요."), Modifier.padding(top = 10.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
                LineButton("라벨 프린트", { vm.labels(b.id, listOf(x.no)) }, Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        }
        val spots = PLACES.map { (k, n) -> Triple(k, n, beans.sumOf { it.live(k).size }) }; val at = vm.place?.takeIf { p -> spots.any { it.first == p && it.third > 0 } }
        if (any) item("place") {
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp), Arrangement.spacedBy(8.dp)) {
                Pick("전체 ${spots.sumOf { it.third }}", at == null, { vm.place = null }, side = 14.dp)
                spots.filter { it.third > 0 }.forEach { (k, n, c) -> Pick("$n $c", at == k, { vm.place = k }, side = 14.dp) }
            }
        }
        for (k in PLACES.map { it.first }.filter { at == null || it == at }) {
            val l = beans.filter { it.live(k).isNotEmpty() }; if (l.isEmpty()) continue
            val all = l.flatMap { it.live(k) }
            item(k) {
                Section(placeName(k), "${all.size}개 · ${all.sumOf { it.g }.n()}g") {
                    l.forEach { b ->
                        val ps = b.live(k); val lo = ps.minOf { it.g }; val hi = ps.maxOf { it.g }
                        val on = selected?.bean == b.id && selected.k == k
                        PressBox({ onOpen(PackKey(b.id, k)) }, color = Color.Transparent, contentColor = if (on) pour.acc else pour.txt) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(b.label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val g = "${if (lo == hi) lo.n() else "${lo.n()}~${hi.n()}"}g"
                                    val days = if (k == "g" || b.roast == null) ps.map { md(if (k == "f") it.frozenOn else it.at) }.distinct().let { if (it.size > 1) "${it.first()}~${it.last()}" else it[0] } + if (k == "f") " 얼림" else " 담음"
                                        else "로스팅 " + ps.mapNotNull { b.ageOf(it) }.distinct().sorted().let { if (it.size > 1) "${it.first()}~${it.last()}" else "${it[0]}" } + if (k == "f") "일째에 멈춤" else "일째"
                                    val st = if (k == "r") ps.first().let(b::readyOf) else null
                                    Text("$g · $days", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                                    if (st != null) Text(mood(st), color = if (st == St.READY) pour.green else pour.sub, style = MaterialTheme.typography.bodySmall)
                                }
                                Text("${ps.size}개", style = MaterialTheme.typography.titleSmall); Glyph(Ico.next, null, 18.dp, pour.sub)
                            }
                        }
                    }
                }
            }
        }
        if (beans.any { it.live("f").isNotEmpty() || it.live("r").isNotEmpty() }) item("note") { Text("소분은 추출을 저장할 때 원두 고르기에서 고르거나 라벨 QR을 찍으면 그 소분이 빠져요.", color = pour.sub, style = MaterialTheme.typography.bodySmall) }
    }
}

/** 원두 하나의 봉지들. 목록에서 누른 곳이 맨 위 */
@Composable
fun PackDetail(vm: ShelfViewModel, b: Bean?, key: PackKey, records: List<Record>, showBack: Boolean, onBack: () -> Unit) {
    if (b == null) { Empty("지운 원두예요"); return }
    val here = b.packs.find { it.no == key.no }?.k ?: key.k   // QR로 찾은 소분이 옮겨졌어도 지금 있는 곳
    val kinds = PLACES.map { it.first }.sortedBy { if (it == here) 0 else 1 }.filter { b.live(it).isNotEmpty() }
    val used = b.packs.filter { it.used != null }.sortedWith(compareByDescending<Pack> { it.no == key.no }.thenByDescending { it.used }).take(3)
    Column(Modifier.fillMaxSize().background(pour.bg).scrolls().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showBack) IconButton(onBack) { Glyph(Ico.back, "뒤로", tint = pour.txt) }
            Column {
                Text(b.label, color = pour.txt, style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull("덜어 둔 것 말고 ${b.left.n()}g 남음", b.top?.let { "고점 ${it}일째" }).joinToString(" · "), color = pour.sub, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (kinds.isEmpty()) Section("남은 소분", "") { Text("남은 소분이 없어요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium) }
        kinds.forEach { k ->
            val live = b.live(k).sortedByDescending { it.no == key.no }; val st = if (k == "r") live.first().let(b::readyOf) else null
            Section("${placeName(k)} ${live.size}개", mood(st)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (k == "r") LineButton("냉동으로 옮기기", { vm.startMove(b, false) }, Modifier.weight(1.4f))
                    if (k == "f") LineButton("상온으로 꺼내기", { vm.startMove(b, true) }, Modifier.weight(1.4f))
                    LineButton("라벨 프린트", { vm.labels(b.id, b.live(k).map { it.no }) }, Modifier.weight(1f))
                }
                live.forEach { x ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${x.no}번 · ${x.g.n()}g", color = if (x.no == key.no) pour.acc else pour.txt, style = MaterialTheme.typography.bodyLarge)
                            Text(if (k == "g") "${md(x.at)} 담음" else aged(b, x), color = pour.sub, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton({ vm.packUse(b.id, x.no, true) }) { Text(if (k == "g") "드렸어요" else "썼어요", color = pour.t2) }
                        TextButton({ vm.packBack(b.id, x.no) }) { Text("되돌리기", color = pour.t2) }
                    }
                }
            }
        }
        if (kinds.isNotEmpty()) Text("되돌리면 소분 무게만큼 남은 양에 다시 더해요.", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        if (used.isNotEmpty()) Section("최근에 쓴 소분") {
            used.forEach { x ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${x.no}번 · ${x.g.n()}g · ${md(x.used!!)}" + if (x.k == "g") " 드림" else "", Modifier.weight(1f), color = if (x.no == key.no) pour.acc else pour.t2, style = MaterialTheme.typography.bodyMedium)
                    if (records.any { r -> r.uses.any { it.id == b.id && it.pack == x.no } }) Text("추출 기록 있음", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                    else TextButton({ vm.packUse(b.id, x.no, false) }) { Text("되살리기", color = pour.t2) }
                }
            }
        }
    }
}

// ---------- 냉동으로 옮기기 · 상온으로 꺼내기 ----------
@Composable
fun MovePanel(vm: ShelfViewModel, s: Sheet.Move, b: Bean) {
    val l = b.live(if (s.out) "f" else "r"); val most = l.size; val n = s.count.coerceIn(1, max(1, most)); val first = l.firstOrNull(); val age = first?.let { b.ageOf(it) }
    PanelTitle(if (s.out) "상온으로 꺼내기" else "냉동으로 옮기기")
    Text(b.label, color = pour.sub, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Stepper("${n}개", "옮길 개수", { vm.sheet = s.copy(count = max(1, n - 1)) }, { vm.sheet = s.copy(count = minOf(most, n + 1)) }, Modifier.fillMaxWidth().padding(top = 14.dp))
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), Arrangement.spacedBy(6.dp)) {
        listOfNotNull(
            "상온" to "${b.live("r").size + if (s.out) n else -n}개", "냉동" to "${b.live("f").size + if (s.out) -n else n}개",
            age?.let { "날짜" to if (s.out) "${it}일째부터 다시 세요" else "${it}일째에서 멈춰요" },
        ).forEach { (k, v) -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(k, color = pour.sub, style = MaterialTheme.typography.bodyMedium); Text(v, color = pour.txt, style = MaterialTheme.typography.titleSmall) } }
    }
    if (!s.out && first != null && b.readyOf(first) == St.RESTING) Note("아직 디개싱 중이에요. 다 끝난 뒤에 얼리는 걸 권해요.")
    if (!s.out && age != null && age > 0) CheckLine("오늘을 고점으로 적기", if (b.top != null) "지금은 ${b.top}일째로 적혀 있어요" else "다음에 같은 원두를 사면 알려 줘요", s.top) { vm.sheet = s.copy(top = it) }
    MainButton("${n}개 ${if (s.out) "꺼내기" else "옮기기"}", { vm.move(s.copy(count = n)) }, Modifier.fillMaxWidth().padding(top = 12.dp), most > 0)
}

// ---------- 소분 정하기 ----------
@Composable
fun SetupPanel(vm: ShelfViewModel, s: Sheet.Setup, b: Bean, onScale: () -> Unit) {
    var typing by rememberSaveable { mutableStateOf(false) }
    val most = vm.maxBags(b, s.each)
    fun each(v: Double) { val e = r1(v.coerceIn(5.0, 500.0)); val m = vm.maxBags(b, e); vm.sheet = s.copy(each = e, count = if (s.count == most || s.count > m) m else s.count) }
    PanelTitle("소분하기")
    PickRow(b.label, "${b.days()} · ${b.left.n()}g", false, { vm.choosePortion() }, Modifier.padding(top = 12.dp))
    Label("어디에 둘까요"); Chips(PLACES, s.kind, { vm.sheet = s.copy(kind = it) })
    Text(when (s.kind) { "r" -> "하나씩 꺼내 마셔요. 나중에 몇 개만 냉동으로 옮길 수 있어요."; "f" -> "담은 날에서 날짜 세기를 멈춰요."; else -> "라벨에 마시기 좋은 때를 적어요." }, Modifier.padding(top = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    if (s.kind == "f" && b.status() == St.RESTING) Note("디개싱이 ${b.rest - b.age()}일 남았어요. 다 끝난 뒤에 얼리는 걸 권해요.")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) { Label("한 개"); Stepper("${s.each.n()}g", "한 개", { each(s.each - 1) }, { each(s.each + 1) }) { typing = true } }
        Column(Modifier.weight(1f)) { Label("개수"); Stepper("${s.count}개", "개수", { vm.sheet = s.copy(count = max(1, s.count - 1)) }, { vm.sheet = s.copy(count = (s.count + 1).coerceAtMost(40)) }) }
    }
    val sum = r1(s.each * s.count); val rest = r1(b.left - sum); val short = rest < -.05
    Row(Modifier.fillMaxWidth().padding(top = 14.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), Arrangement.SpaceBetween) {
        Column { Text("소분할 양", color = pour.sub, style = MaterialTheme.typography.bodySmall); Text("${sum.n()}g", style = MaterialTheme.typography.titleMedium) }
        Column(horizontalAlignment = Alignment.End) { Text("소분하고 남는 양", color = pour.sub, style = MaterialTheme.typography.bodySmall); Text(if (short) "${(-rest).n()}g 모자라요" else "${max(0.0, rest).n()}g", color = if (short) pour.red else pour.txt, style = MaterialTheme.typography.titleMedium) }
    }
    MainButton("저울로 담기", onScale, Modifier.fillMaxWidth().padding(top = 16.dp), !short)
    LineButton("저울 없이 기록만", { vm.portionNoScale(s) }, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !short)
    if (typing) NumberDialog("한 개에 담을 양", s.each.n(), "g", onDone = { it?.let(::each) }, onClose = { typing = false })
}

// ---------- 소분 저울 ----------
private class Say(val big: String, val under: String, val top: String, val head: String, val sub: String, val main: String, val mainOn: Boolean, val turn: Double)

private fun saying(p: PortionUi): Say {
    val on = p.bags.size; val end = p.phase == Phase.END; val v = max(0.0, p.value); val rem = p.target - p.value
    val top = if (end) "모두" else "${minOf(p.count, if (p.phase == Phase.DONE) on else on + 1)} / ${p.count}개"
    if (end) return Say(p.bags.sumOf { it.g }.g(), "${on}개", top, "다 담았어요", "덜어 둔 것 말고 ${p.left.n()}g 남았어요", "닫기", true, 1.0)
    if (!p.alive) return Say("-", "목표 ${p.target.n()}g", top, if (p.connected) "저울에서 무게가 안 와요" else "저울을 연결해 주세요", if (p.connected) "저울이 켜져 있는지 봐 주세요" else if (on > 0) "지금까지 ${on}봉은 저장됐어요" else "", if (p.connected) "저울 확인" else "저울 연결", true, 0.0)
    return when (p.phase) {
        Phase.ZERO -> Say(shown(p.raw), "목표 ${p.target.n()}g", top, "빈 트레이를 올려요", "멈추면 저절로 0이 돼요", "영점", true, 0.0)
        Phase.OFF -> Say("0.0", "목표 ${p.target.n()}g", top, "트레이를 다시 올려요", "멈추면 저절로 0이 돼요", "이대로 기록", false, 0.0)
        Phase.DONE -> Say((p.bags.lastOrNull()?.g ?: 0.0).g(), "기록했어요", top, "비닐이나 용기에 담으세요", "트레이를 들었다 다시 올리면 다음 차례예요", "이대로 기록", false, 1.0)
        else -> Say(
            v.g(), if (rem > .3) "${rem.g()}g 더" else if (rem < -.5) "${(-rem).g()}g 넘음" else "멈추면 기록해요", top,
            if (rem < -.5) "조금 덜어 주세요" else "원두를 담으세요", if (rem < -.5) "그대로 담으려면 아래 버튼을 눌러요" else "목표에서 멈추면 저절로 기록돼요", "이대로 기록", v > 1, (v / p.target).coerceIn(0.0, 1.0),
        )
    }
}

class PortionActions(val main: () -> Unit = {}, val zero: () -> Unit = {}, val undo: () -> Unit = {}, val close: () -> Unit = {}, val scale: () -> Unit = {})

@Composable
fun PortionScreen(p: PortionUi, scale: ScaleState, act: PortionActions) {
    BackHandler { act.close() }
    val s = saying(p)
    val main = { if (!p.alive && p.phase != Phase.END) act.scale() else if (p.phase == Phase.END) act.close() else if (p.phase == Phase.ZERO) act.zero() else act.main() }
    val head = @Composable { StageHead(p.name, "${kindName(p.kind)} · ${p.target.n()}g씩 ${p.count}개", act.close) { ScaleChip(scale, act.scale, Modifier.widthIn(max = 170.dp)) } }
    val second = @Composable { Box(Modifier.fillMaxWidth().height(STAGE_LINE), Alignment.CenterStart) { Text(s.top, color = pour.t2, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), maxLines = 1) } }
    val todo = @Composable {
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(s.head, color = pour.txt, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(s.sub, color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
    val fix = @Composable { m: Modifier -> LineButton("소분 취소", act.undo, m, enabled = p.bags.isNotEmpty()); LineButton("다시 영점", act.zero, m, enabled = p.alive && p.phase in listOf(Phase.FILL, Phase.OFF)) }
    Box(Modifier.fillMaxSize().background(pour.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        StageFrame(
            head, second, { PortionDial(s, p, it) }, { todo() }, { Row(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(8.dp)) { fix(Modifier.weight(1f)) } },
            { m, _ -> Column(m, Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f).fillMaxWidth().scrolls(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) { Bags(p); Sums(p) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LineButton("나가기", act.close, Modifier.weight(1f)); MainButton(s.main, main, Modifier.weight(1.4f), s.mainOn) }
            } }, sayMin = 48.dp,
        ) {
            if (maxWidth > maxHeight && maxWidth >= 560.dp) Row(Modifier.fillMaxSize().padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                PortionDial(s, p, Modifier.fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                    head(); Column(Modifier.weight(1f).fillMaxWidth().scrolls(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { Text(s.top, color = pour.t2, style = MaterialTheme.typography.titleSmall); todo(); Bags(p) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { fix(Modifier.weight(1f)); MainButton(s.main, main, Modifier.weight(1.4f), s.mainOn) }
                }
            } else Column(Modifier.fillMaxSize().padding(horizontal = EDGE).padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                head(); second(); Stand {
            Spacer(Modifier.height(STAGE_GAP)); PortionDial(s, p, Modifier.size(stageDial()))
                Column(Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp).scrolls(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) { todo(); Bags(p) }
                Column(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LineButton("나가기", act.close, Modifier.weight(1f)); fix(Modifier.weight(1f)) }
                    MainButton(s.main, main, Modifier.fillMaxWidth(), s.mainOn)
                }
            } }
        }
    }
}

/** 지금까지 담은 것 */
@Composable
private fun Sums(p: PortionUi) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    listOf("담은 소분" to "${p.bags.size}개", "담은 양" to "${p.bags.sumOf { it.g }.g()}g", "남은 소분" to "${max(0, p.count - p.bags.size)}개").forEach { (k, v) -> Column(Modifier.weight(1f)) { Text(k, color = pour.sub, style = MaterialTheme.typography.bodySmall); Text(v, color = pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM)) } }
}

@Composable
private fun PortionDial(s: Say, p: PortionUi, modifier: Modifier) = NumberDial("", s.big, "무게(g)", s.under, s.turn, p.alive || p.phase == Phase.END, modifier)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bags(p: PortionUi) = FlowRow(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(6.dp)) {
    val now = if (p.phase == Phase.DONE || p.phase == Phase.END) -1 else p.bags.size
    for (i in 0 until p.count) Column(
        Modifier.widthIn(min = 52.dp).background(pour.card, RoundedCornerShape(10.dp)).border(BorderStroke(1.5.dp, if (i == now) pour.acc else pour.line), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${i + 1}", color = pour.sub, style = MaterialTheme.typography.labelSmall)
        Text(p.bags.getOrNull(i)?.g?.g() ?: " ", color = pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM))
    }
}

