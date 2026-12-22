package com.keendult.pour.test.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

private fun kindName(k: String) = if (k == "f") "냉동" else "선물"
private fun doneWord(k: String) = if (k == "f") "얼림" else "담음"

// ---------- 소분 탭 ----------
@Composable
fun PackList(vm: ShelfViewModel, beans: List<Bean>, selected: PackKey?, onOpen: (PackKey) -> Unit) {
    val ctx = LocalContext.current
    val any = beans.any { it.live().isNotEmpty() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("go") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton("소분하기", { vm.choosePortion() }, Modifier.weight(1f), beans.any { it.left > 0 })
                if (any) LineButton("소분 QR 촬영", { vm.scan(ctx, true) { b, x -> vm.goTo = PackKey(b.id, x.k, x.no) } }, Modifier.weight(1f))
            }
        }
        if (!any) item("empty") {
            Text(
                "디개싱이 끝난 원두를 한 번 쓸 만큼 나눠 얼리거나 선물할 때 써요. 트레이에 담아 재고 봉지에 옮기면 봉지마다 무게가 기록돼요." + if (beans.none { it.left > 0 }) "\n\n먼저 원두를 등록해 주세요." else "",
                Modifier.fillMaxWidth().padding(20.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            )
        }
        for (k in listOf("f", "g")) {
            val l = beans.filter { it.live(k).isNotEmpty() }; if (l.isEmpty()) continue
            val all = l.flatMap { it.live(k) }
            item(k) {
                Section(if (k == "f") "냉동실" else "선물", "${all.size}봉 · ${all.sumOf { it.g }.n()}g") {
                    l.forEach { b ->
                        val ps = b.live(k); val lo = ps.minOf { it.g }; val hi = ps.maxOf { it.g }
                        val on = selected?.bean == b.id && selected.k == k
                        Surface({ onOpen(PackKey(b.id, k)) }, color = Color.Transparent, contentColor = if (on) pour.acc else pour.txt) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(b.label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("${if (lo == hi) lo.n() else "${lo.n()}~${hi.n()}"}g · ${ps.map { md(it.at) }.distinct().let { if (it.size > 1) "${it.first()}~${it.last()}" else it[0] }} ${doneWord(k)}", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                                }
                                Text("${ps.size}봉", style = MaterialTheme.typography.titleSmall); Glyph(Ico.next, null, 18.dp, pour.sub)
                            }
                        }
                    }
                }
            }
        }
        if (beans.any { it.live("f").isNotEmpty() }) item("note") { Text("얼린 봉지는 추출을 저장할 때 원두 고르기에서 고르거나 라벨 QR을 찍으면 그 봉지가 빠져요.", color = pour.sub, style = MaterialTheme.typography.bodySmall) }
    }
}

/** 원두 하나의 봉지들 */
@Composable
fun PackDetail(vm: ShelfViewModel, b: Bean?, key: PackKey, records: List<Record>, showBack: Boolean, onBack: () -> Unit) {
    if (b == null) { Empty("지운 원두예요"); return }
    val k = key.k; val live = b.live(k).sortedByDescending { it.no == key.no }
    val used = b.packs.filter { it.used != null && it.k == k }.sortedWith(compareByDescending<com.keendult.pour.test.data.Pack> { it.no == key.no }.thenByDescending { it.used }).take(3)
    Column(Modifier.fillMaxSize().background(pour.bg).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showBack) IconButton(onBack) { Glyph(Ico.back, "뒤로", tint = pour.txt) }
            Column { Text(b.label, color = pour.txt, style = MaterialTheme.typography.titleMedium); Text("${kindName(k)} ${live.size}봉 · 상온에 ${b.left.n()}g", color = pour.sub, style = MaterialTheme.typography.bodySmall) }
        }
        if (live.isNotEmpty()) LineButton("라벨 ${live.size}장 보기", { vm.labels(b.id, b.live(k).map { it.no }) }, Modifier.fillMaxWidth())
        Section("남은 봉지", if (live.isEmpty()) "" else "되돌리면 남은 양에 다시 더해요") {
            if (live.isEmpty()) Text("남은 봉지가 없어요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
            live.forEach { x ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${x.no}번 · ${x.g.n()}g", color = if (x.no == key.no) pour.acc else pour.txt, style = MaterialTheme.typography.bodyLarge)
                        Text("${md(x.at)} ${doneWord(k)}" + if (b.roast != null) " · ${x.age}일째" else "", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton({ vm.packUse(b.id, x.no, true) }) { Text(if (k == "f") "썼어요" else "드렸어요", color = pour.t2) }
                    TextButton({ vm.packBack(b.id, x.no) }) { Text("되돌리기", color = pour.t2) }
                }
            }
        }
        if (used.isNotEmpty()) Section("최근에 ${if (k == "f") "쓴" else "드린"} 봉지") {
            used.forEach { x ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${x.no}번 · ${x.g.n()}g · ${md(x.used!!)}", Modifier.weight(1f), color = if (x.no == key.no) pour.acc else pour.t2, style = MaterialTheme.typography.bodyMedium)
                    if (records.any { r -> r.uses.any { it.id == b.id && it.pack == x.no } }) Text("추출 기록 있음", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                    else TextButton({ vm.packUse(b.id, x.no, false) }) { Text("되살리기", color = pour.t2) }
                }
            }
        }
    }
}

// ---------- 소분 정하기 ----------
@Composable
fun SetupPanel(vm: ShelfViewModel, s: Sheet.Setup, b: Bean, onScale: () -> Unit) {
    var typing by rememberSaveable { mutableStateOf(false) }
    val most = vm.maxBags(b, s.each)
    fun each(v: Double) { val e = r1(v.coerceIn(5.0, 500.0)); val m = vm.maxBags(b, e); vm.sheet = s.copy(each = e, count = if (s.count == most || s.count > m) m else s.count) }
    PanelTitle("소분하기")
    PickRow(b.label, "${b.days()} · ${b.left.n()}g", false, { vm.choosePortion() }, Modifier.padding(top = 12.dp))
    Label("용도"); Chips(listOf("f" to "냉동", "g" to "선물"), s.kind, { vm.sheet = s.copy(kind = it) })
    if (s.kind == "f" && b.status() == St.RESTING) Note("디개싱이 ${b.rest - b.age()}일 남았어요. 다 끝난 뒤에 얼리는 걸 권해요.")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) { Label("한 봉지"); Stepper("${s.each.n()}g", "한 봉지", { each(s.each - 1) }, { each(s.each + 1) }) { typing = true } }
        Column(Modifier.weight(1f)) { Label("개수"); Stepper("${s.count}봉", "개수", { vm.sheet = s.copy(count = max(1, s.count - 1)) }, { vm.sheet = s.copy(count = (s.count + 1).coerceAtMost(40)) }) }
    }
    val sum = r1(s.each * s.count); val rest = r1(b.left - sum); val short = rest < -.05
    Row(Modifier.fillMaxWidth().padding(top = 14.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), Arrangement.SpaceBetween) {
        Column { Text("소분할 양", color = pour.sub, style = MaterialTheme.typography.bodySmall); Text("${sum.n()}g", style = MaterialTheme.typography.titleMedium) }
        Column(horizontalAlignment = Alignment.End) { Text("상온에 남는 양", color = pour.sub, style = MaterialTheme.typography.bodySmall); Text(if (short) "${(-rest).n()}g 모자라요" else "${max(0.0, rest).n()}g", color = if (short) pour.red else pour.txt, style = MaterialTheme.typography.titleMedium) }
    }
    MainButton("저울로 담기", onScale, Modifier.fillMaxWidth().padding(top = 16.dp), !short)
    LineButton("저울 없이 기록만", { vm.portionNoScale(s) }, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !short)
    if (typing) NumberDialog("한 봉지에 담을 양", s.each.n(), "g", onDone = { it?.let(::each) }, onClose = { typing = false })
}

// ---------- 소분 저울 ----------
private class Say(val big: String, val under: String, val top: String, val head: String, val sub: String, val main: String, val mainOn: Boolean, val turn: Double)

private fun saying(p: PortionUi): Say {
    val on = p.bags.size; val end = p.phase == Phase.END; val v = max(0.0, p.value); val rem = p.target - p.value
    val top = if (end) "모두" else "${minOf(p.count, if (p.phase == Phase.DONE) on else on + 1)} / ${p.count}봉"
    if (end) return Say(p.bags.sumOf { it.g }.g(), "${on}봉", top, "다 담았어요", "상온에 ${p.left.n()}g 남았어요", "닫기", true, 1.0)
    if (!p.alive) return Say("-", "목표 ${p.target.n()}g", top, if (p.connected) "저울에서 무게가 안 와요" else "저울을 연결해 주세요", if (p.connected) "저울이 켜져 있는지 봐 주세요" else if (on > 0) "지금까지 ${on}봉은 저장됐어요" else "", if (p.connected) "저울 확인" else "저울 연결", true, 0.0)
    return when (p.phase) {
        Phase.ZERO -> Say(shown(p.raw), "목표 ${p.target.n()}g", top, "빈 트레이를 올려요", "멈추면 저절로 0이 돼요", "영점", true, 0.0)
        Phase.OFF -> Say("0.0", "목표 ${p.target.n()}g", top, "트레이를 다시 올려요", "멈추면 저절로 0이 돼요", "이대로 기록", false, 0.0)
        Phase.DONE -> Say((p.bags.lastOrNull()?.g ?: 0.0).g(), "기록했어요", top, "봉지에 부으세요", "트레이를 들었다 다시 올리면 다음 봉지예요", "이대로 기록", false, 1.0)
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
    BoxWithConstraints(Modifier.fillMaxSize().background(pour.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val w = maxWidth; val h = maxHeight; val pad = if (w >= 600.dp) 24.dp else 16.dp
        val head = @Composable {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, color = pour.txt, style = MaterialTheme.typography.titleMedium, maxLines = if (h < 480.dp) 1 else 2, overflow = TextOverflow.Ellipsis)
                    Text("${kindName(p.kind)} · ${p.target.n()}g씩 ${p.count}봉", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                }
                ScaleChip(scale, act.scale, Modifier.widthIn(max = 190.dp))
            }
        }
        val todo = @Composable {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(s.head, color = pour.txt, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(s.sub, color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
        val low = @Composable {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineButton("나가기", act.close, Modifier.weight(1f))
                    LineButton("봉지 취소", act.undo, Modifier.weight(1f), enabled = p.bags.isNotEmpty())
                    LineButton("다시 영점", act.zero, Modifier.weight(1f), enabled = p.alive && p.phase in listOf(Phase.FILL, Phase.OFF))
                }
                MainButton(s.main, main, Modifier.fillMaxWidth(), s.mainOn)
            }
        }
        if (w > h && w >= 560.dp) Row(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 12.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            PortionDial(s, p, Modifier.size(min(h - 24.dp, w * .44f).coerceAtMost(460.dp)))
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(12.dp)) {
                head()
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { todo(); Bags(p) }
                low()
            }
        } else Column(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            head()
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                PortionDial(s, p, Modifier.size(min(w - pad * 2 - 24.dp, h * .42f).coerceIn(170.dp, 460.dp))); todo(); Bags(p)
            }
            Box(Modifier.widthIn(max = 520.dp)) { low() }
        }
    }
}

@Composable
private fun PortionDial(s: Say, p: PortionUi, modifier: Modifier) {
    val c = pour; val ink = if (p.alive || p.phase == Phase.END) 1f else .38f
    BoxWithConstraints(modifier.aspectRatio(1f).clearAndSetSemantics { contentDescription = "${s.top}, ${s.big}그램, ${s.under}" }, Alignment.Center) {
        val d = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / 300f; val n = 72; val lit = floor(s.turn * n).toInt()
            fun at(a: Double) = center + Offset((137 * k * cos(a)).toFloat(), (137 * k * sin(a)).toFloat())
            drawCircle(c.ring, 149 * k)
            for (i in 0 until n) drawCircle(if (i < lit) c.dotOn else c.dotOff, (if (i % 6 == 0) 2.6f else 1.7f) * k, at(i.toDouble() / n * 2 * PI - PI / 2))
            if (s.turn > .003) drawCircle(c.acc, 6.5f * k, at(s.turn * 2 * PI - PI / 2))
            drawCircle(c.disc, 122 * k); drawCircle(c.dialLine, 122 * k, style = Stroke(k))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d * .012f)) {
            DialText(s.top, d * .055f, c.dialText2)
            DialText(s.big, d * .205f, c.dialText.copy(alpha = ink), FontWeight.SemiBold)
            DialText("무게(g)", d * .044f, c.dialText2)
            DialText(s.under, d * .06f, c.acc, FontWeight.SemiBold)
        }
    }
}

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

// ---------- 라벨 ----------
@Composable
fun LabelPanel(vm: ShelfViewModel, l: Sheet.Label, b: Bean) {
    val ctx = LocalContext.current
    val packs = l.nos.mapNotNull { n -> b.packs.find { it.no == n } }
    if (packs.isEmpty()) { PanelTitle("라벨"); Note("봉지 기록이 지워졌어요."); return }
    val i = l.at.coerceIn(packs.indices); val x = packs[i]; val ice = x.k == "f"
    var pic by remember { mutableStateOf<Bitmap?>(null) }
    val spec = vm.spec(l, x)
    LaunchedEffect(spec) { pic = vm.draw(l, x) }
    fun set(n: Sheet.Label) { vm.sheet = n }
    PanelTitle("라벨")
    Box(Modifier.fillMaxWidth().padding(top = 12.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(16.dp), Alignment.Center) {
        val m = Modifier.fillMaxWidth(if (l.tall) .62f else 1f).widthIn(max = if (l.tall) 230.dp else 360.dp).aspectRatio(if (l.tall) 50f / 80 else 50f / 30)
        pic?.let { Image(it.asImageBitmap(), "라벨 미리보기", m) } ?: Box(m.background(Color.White))
    }
    if (packs.size > 1) Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
        IconButton({ set(l.copy(at = (i + packs.size - 1) % packs.size)) }) { Glyph(Ico.back, "앞 봉지", tint = pour.t2) }
        Text("${x.no}번 봉지 · ${i + 1}/${packs.size}", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
        IconButton({ set(l.copy(at = (i + 1) % packs.size)) }) { Glyph(Ico.next, "다음 봉지", tint = pour.t2) }
    }
    Label("크기 (mm)"); Chips(listOf(false to "50 × 30", true to "50 × 80"), l.tall, { set(l.copy(tall = it)) })
    if (packs.any { it.g != it.t }) { Label("무게 표시"); Chips(listOf(true to "잰 무게", false to "정한 무게"), l.real, { set(l.copy(real = it)) }) }
    val best = vm.bestFor(b.id); val rec = best.find { it.id == l.record }
    if (l.tall && best.isNotEmpty()) {
        var open by remember { mutableStateOf(false) }
        Label("추출 기록")
        Box {
            PickRow(rec?.name ?: "넣지 않기", rec?.let { "${md(it.date)} · ${amount(it)}" }.orEmpty(), rec == null, { open = true })
            DropdownMenu(open, { open = false }, containerColor = pour.card) {
                DropdownMenuItem({ Text("넣지 않기") }, { open = false; set(l.copy(record = null)) })
                best.forEach { r -> DropdownMenuItem({ Text("${r.name} · ${md(r.date)}" + if (r.rating > 0) " · 평가 ${r.rating}/5" else "") }, { open = false; set(l.copy(record = r.id)) }) }
            }
        }
    }
    if (l.tall && !ice) Field("한마디", vm.message, { vm.labelMessage(it) }, Modifier.padding(top = 16.dp), max = 20)
    if (ice || (l.tall && rec?.url != null)) {
        Label("QR"); Chips(listOf(true to "넣기", false to "빼기"), l.qr, { set(l.copy(qr = it)) })
        Note(if (ice) "봉지마다 다른 번호예요. 추출을 저장할 때 원두 고르기에서 찍으면 이 봉지가 골라져요." else "찍으면 누구나 이 기록을 볼 수 있어요.")
    }
    if (packs.size > 1) { Label("저장할 라벨"); Chips(listOf(true to "모두 ${packs.size}장", false to "보이는 1장"), l.all, { set(l.copy(all = it)) }) }
    Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
        LineButton("공유", { vm.shareLabels(ctx, l) }, Modifier.weight(1f)); MainButton("그림 저장", { vm.saveLabels(l) }, Modifier.weight(1.6f))
    }
}
