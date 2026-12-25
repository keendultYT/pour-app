package com.keendult.pour.test.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.keendult.pour.test.Sheet
import com.keendult.pour.test.ShelfViewModel
import com.keendult.pour.test.data.url
import com.keendult.pour.test.data.Art
import com.keendult.pour.test.data.Mm
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.SAMPLE
import com.keendult.pour.test.data.labelItems
import com.keendult.pour.test.data.md
import com.keendult.pour.test.data.sharable

/** 모든 화면을 덮는 화면 */
@Composable
fun FullPanel(open: Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    TopBack(open, onBack)
    AnimatedVisibility(open, Modifier.fillMaxSize(), enter = fadeIn() + slideInVertically { it / 14 }, exit = fadeOut() + slideOutVertically { it / 14 }) {
        Surface(Modifier.fillMaxSize(), color = pour.bg, contentColor = pour.txt) { content() }
    }
}

/**
 * 라벨: 미리보기와 버튼은 무엇을 골라도 같은 자리, 고르는 칸만 바뀜 (2026-12-24 사용자). 시안 mock/bean-plus
 *  - 폰 · 세로 태블릿: 위에서부터 미리보기 → 고르기 → 버튼
 *  - 펼친 폴드 · 가로: 왼쪽 미리보기, 오른쪽 고르기. 책처럼 꺾으면 접힌 줄에서 나눔
 *  - 접어 세움: 위 = 미리보기, 아래 = 고르기와 버튼
 */
@Composable
fun LabelScreen(vm: ShelfViewModel, l: Sheet.Tag, record: Record?, onBack: () -> Unit, onShare: (Sheet.RecordLabel, Record) -> Unit) {
    val ctx = LocalContext.current; val b = (l as? Sheet.Label)?.let { vm.labelBean(it.bean) }
    val packs = (l as? Sheet.Label)?.let { x -> x.nos.mapNotNull { n -> b?.packs?.find { it.no == n } } }.orEmpty()
    val i = (l as? Sheet.Label)?.at?.coerceIn(0, (packs.size - 1).coerceAtLeast(0)) ?: 0; val pack = packs.getOrNull(i)
    val spec: Any? = if (l is Sheet.Label) pack?.let { vm.spec(l, it) } else vm.specs(l).firstOrNull()
    if (spec == null) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(EDGE), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Text(if (l is Sheet.Label) "소분 기록이 지워졌어요" else "기록이 지워졌어요", style = MaterialTheme.typography.bodyLarge); LineButton("돌아가기", onBack)
        }; return
    }
    var art by remember { mutableStateOf<Art?>(null) }; LaunchedEffect(spec) { art = vm.art(spec) }
    val part = vm.labelPart

    val head = @Composable { m: Modifier ->
        Row(m, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Glyph(Ico.back, "뒤로", tint = pour.txt) }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("라벨", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(if (l is Sheet.Label) "${b!!.label} · ${pack!!.no}번 소분" else "${record?.name.orEmpty()} · ${record?.let { md(it.date) }.orEmpty()}", color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (l is Sheet.Label && packs.size > 1) {
                fun go(d: Int) { vm.sheet = l.copy(at = (i + packs.size + d) % packs.size) }
                IconButton({ go(-1) }) { Glyph(Ico.back, "앞 소분", tint = pour.t2) }
                Text("${i + 1}/${packs.size}", color = pour.t2, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
                IconButton({ go(1) }) { Glyph(Ico.next, "다음 소분", tint = pour.t2) }
            }
        }
    }
    val stage = @Composable { m: Modifier ->
        BoxWithConstraints(m.background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), Alignment.Center) {
            val s = art?.size ?: l.size; val w = min(min(maxWidth, (s.w * 8).dp), maxHeight * (s.w.toFloat() / s.h)); val x = Modifier.size(w, w * (s.h.toFloat() / s.w))
            art?.let { Image(it.pic.asImageBitmap(), "라벨 미리보기", x) } ?: Box(x.background(Color.White))
        }
    }
    /** 늘 같은 높이: 말이 있든 없든 자리가 안 바뀜 */
    val lost = @Composable { m: Modifier, side: Boolean ->
        Box(m.height(44.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)).semantics { liveRegion = LiveRegionMode.Polite }, if (side) Alignment.BottomStart else Alignment.Center) {
            val no = art?.lost.orEmpty(); if (no.isNotEmpty()) Text("자리가 모자라 뺐어요: ${no.joinToString(", ")}", color = pour.sub, style = MaterialTheme.typography.bodySmall, textAlign = if (side) TextAlign.Start else TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    val tabs = @Composable { m: Modifier ->
        Row(m) {
            Tab("크기", "${l.size}mm", part == 0, Modifier.weight(1f)) { vm.labelPart = 0 }
            Tab("넣을 것", if (l is Sheet.RecordLabel) (if (l.size.h < 40 || record?.url == null || !l.qr) "QR 없음" else "QR 있음") else vm.items(l as Sheet.Label).size.let { if (it > 0) "이름, 무게 + $it" else "이름, 무게만" }, part == 1, Modifier.weight(1f)) { vm.labelPart = 1 }
        }
    }
    val opts = @Composable { m: Modifier ->
        key(part) { Column(m.scrolls().padding(top = 12.dp, bottom = 4.dp)) { if (part == 0) Sizes(l.size) { vm.resize(l, it) } else if (l is Sheet.Label) Items(vm, l, packs.size) else RecordItems(vm, l as Sheet.RecordLabel, record, onShare) } }
    }
    val foot = @Composable { m: Modifier ->
        Row(m, Arrangement.spacedBy(10.dp)) { LineButton("공유", { vm.shareLabels(ctx, l) }, Modifier.weight(1f)); LineButton("그림 저장", { vm.saveLabels(l) }, Modifier.weight(1.35f)); MainButton("인쇄", { vm.startPrint(l) }, Modifier.weight(1.35f)) }
    }

    var here by remember { mutableStateOf(Offset.Zero) }; val hinge = LocalHinge.current; val fs = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding().onGloballyPositioned { here = it.positionInWindow() }) {
        val w = maxWidth; val h = maxHeight; val table = table(hinge, here); val book = book(hinge, here); val low = h < 480.dp; val gap = if (low) 4.dp else 12.dp
        val top = Modifier.fillMaxWidth().padding(top = gap)
        when {
            table != null -> Column(Modifier.fillMaxSize().padding(horizontal = EDGE)) {
                // 플립처럼 좁으면 위쪽 반도 위아래로 쌓음
                if (w < 600.dp) Column(Modifier.height(table.at - 12.dp)) { head(top); stage(Modifier.weight(1f).fillMaxWidth().padding(top = gap)); lost(Modifier.fillMaxWidth(), false) }
                else Row(Modifier.height(table.at - 12.dp).padding(top = gap), Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.width(min(260.dp * fs, w * .4f)).fillMaxHeight()) { head(Modifier.fillMaxWidth()); Spacer(Modifier.weight(1f)); lost(Modifier.fillMaxWidth(), true) }
                    stage(Modifier.weight(1f).fillMaxHeight())
                }
                Spacer(Modifier.height(20.dp + table.gap)); tabs(Modifier.fillMaxWidth()); opts(Modifier.weight(1f).fillMaxWidth()); foot(Modifier.fillMaxWidth().padding(vertical = 10.dp))
            }
            book != null || w >= 600.dp && w.value / h.value > .75f && (w / fs >= 600.dp || low) -> Row(Modifier.fillMaxSize().padding(horizontal = EDGE)) {
                Column(Modifier.width(if (book != null) book.at - EDGE - 10.dp else (w - EDGE * 2 - 20.dp) * .46f).fillMaxHeight()) { head(top); stage(Modifier.weight(1f).fillMaxWidth().padding(top = gap)); lost(Modifier.fillMaxWidth(), false) }
                Spacer(Modifier.width(20.dp + (book?.gap ?: 0.dp)))
                Column(Modifier.weight(1f).fillMaxHeight()) { tabs(top); opts(Modifier.weight(1f).fillMaxWidth()); foot(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = if (low) 6.dp else 12.dp)) }
            }
            else -> Column(Modifier.fillMaxSize().padding(horizontal = EDGE), horizontalAlignment = Alignment.CenterHorizontally) {
                val m = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                head(top); stage(Modifier.weight(1f).fillMaxWidth().padding(top = gap)); lost(Modifier.fillMaxWidth(), false); tabs(m)
                opts(m.height(min(272.dp * fs, ((h - 250.dp * fs) * .5f).coerceAtLeast(96.dp)))); foot(m.padding(top = 6.dp, bottom = 12.dp))
            }
        }
    }
}

@Composable
private fun Tab(title: String, now: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) = PressBox(onClick, modifier.semantics { role = Role.Tab; selected = on }, color = Color.Transparent, contentColor = if (on) pour.acc else pour.t2) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.heightIn(min = 54.dp).padding(vertical = 6.dp), Arrangement.Center, Alignment.CenterHorizontally) { Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1); Text(now, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Box(Modifier.fillMaxWidth().height(2.dp).background(if (on) pour.acc else pour.line))
    }
}

@Composable
internal fun Pick(label: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, side: Dp = 2.dp) = PressBox(
    onClick, modifier.heightIn(min = 40.dp).semantics { selected = on }, shape = CircleShape, color = if (on) pour.acc.copy(alpha = .1f) else pour.card, contentColor = if (on) pour.acc else pour.t2, border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line),
) {
    Row(Modifier.padding(horizontal = side, vertical = 8.dp), Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (icon != null) Box(Modifier.size(16.dp), Alignment.Center) { if (on) Glyph(icon, null, 16.dp) else Box(Modifier.size(12.dp).background(pour.line, CircleShape).padding(1.5.dp).background(pour.card, CircleShape)) }
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun Sizes(now: Mm, onPick: (Mm) -> Unit) = BoxWithConstraints {
    var own by rememberSaveable { mutableStateOf(now !in Mm.ALL) }
    var a by rememberSaveable { mutableStateOf("${now.w}") }; var b by rememberSaveable { mutableStateOf("${now.h}") }
    val room = maxWidth / LocalDensity.current.fontScale.coerceAtLeast(1f); val n = if (room >= 520.dp) 6 else if (room >= 300.dp) 4 else 3
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 마지막 칸 '직접 적기'는 두 자리
        val cells = Mm.ALL.map<Mm, Mm?> { it } + null; val rows = mutableListOf<List<Mm?>>(); var row = listOf<Mm?>()
        cells.forEach { c -> if (row.size + (if (c == null) 2 else 1) > n) { rows += row; row = emptyList() }; row = row + c }; rows += row
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                r.forEach { m -> if (m != null) Pick("$m", !own && m == now, { own = false; a = "${m.w}"; b = "${m.h}"; onPick(m) }, Modifier.weight(1f)) else Pick("직접 적기", own, { own = true }, Modifier.weight(2f)) }
                val left = n - r.size - if (null in r) 1 else 0; if (left > 0) Spacer(Modifier.weight(left.toFloat()))
            }
        }
        if (own) {
            val ok = Mm.of("${a}x$b") != null
            fun put() { Mm.of("${a}x$b")?.let(onPick) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("", a, { a = it.filter(Char::isDigit).take(2); put() }, Modifier.weight(1f), "가로", "가로 mm", true)
                Field("", b, { b = it.filter(Char::isDigit).take(3); put() }, Modifier.weight(1f), "세로", "세로 mm", true)
            }
            Text("가로 ${Mm.W.first}~${Mm.W.last}, 세로 ${Mm.H.first}~${Mm.H.last}mm까지 돼요.", color = if (ok) pour.sub else pour.red, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Items(vm: ShelfViewModel, l: Sheet.Label, count: Int) {
    val packs = vm.labelBean(l.bean)?.let { b -> l.nos.mapNotNull { n -> b.packs.find { it.no == n } } }.orEmpty(); val kind = packs.firstOrNull()?.k ?: "f"; val ice = kind != "g"
    val best = vm.bestFor(l.bean); val rec = best.find { it.id == l.record }; val on = vm.items(l)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labelItems(kind).filter { it.first != "q" || ice || l.size.long && rec?.url != null }.forEach { (k, n) -> Pick(n, k in on, { vm.item(l, k) }, icon = Ico.check, side = 12.dp) }
    }
    if (count > 1) { Label("뽑을 라벨"); Chips(listOf(true to "모두 ${count}장", false to "보이는 1장"), l.all, { vm.sheet = l.copy(all = it) }) }
    if (l.size.long && best.isNotEmpty()) {
        var open by remember { mutableStateOf(false) }
        Label("추출 기록")
        Box {
            PickRow(rec?.name ?: "넣지 않기", rec?.let { "${md(it.date)} · ${amount(it)}" }.orEmpty(), rec == null, { open = true })
            DropdownMenu(open, { open = false }, containerColor = pour.card) {
                DropdownMenuItem({ Text("넣지 않기") }, { open = false; vm.sheet = l.copy(record = null) })
                best.forEach { r -> DropdownMenuItem({ Text("${r.name} · ${md(r.date)}" + if (r.rating > 0) " · 평가 ${r.rating}/5" else "") }, { open = false; vm.sheet = l.copy(record = r.id) }) }
            }
        }
    }
    if (packs.any { it.g != it.t }) { Label("무게 표시"); Chips(listOf(true to "잰 무게", false to "정한 무게"), l.real, { vm.sheet = l.copy(real = it) }) }
    if (l.size.long && !ice) Field("한마디", vm.message, { vm.labelMessage(it) }, Modifier.padding(top = 16.dp), max = 20)
    if (ice) Note(if (l.bean == SAMPLE) "예시라서 QR을 찍어도 소분이 골라지지는 않아요. 소분 QR 촬영으로 잘 읽히는지만 볼 수 있어요." else "QR은 소분마다 달라요. 추출을 저장할 때 원두 고르기에서 찍으면 이 소분이 골라져요.")
    else if (l.size.long && rec?.url != null) Note("QR을 찍으면 누구나 이 기록을 볼 수 있어요.")
}

@Composable
private fun RecordItems(vm: ShelfViewModel, l: Sheet.RecordLabel, r: Record?, onShare: (Sheet.RecordLabel, Record) -> Unit) {
    if (l.size.h < 40) { Text("QR은 세로 40mm 이상인 라벨에 넣을 수 있어요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium); return }
    if (r?.url != null) { Text("QR", Modifier.padding(bottom = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall); Chips(listOf(true to "넣기", false to "빼기"), l.qr, { vm.sheet = l.copy(qr = it) }); Note("찍으면 누구나 이 기록을 볼 수 있어요.") }
    else if (r?.sharable == true) { LineButton("이 기록을 공유하고 QR 넣기", { onShare(l, r) }, Modifier.fillMaxWidth()); Note("주소를 아는 사람만 볼 수 있고, 커뮤니티 목록에는 안 나와요.") }
    else Text("이 기록에는 넣을 QR이 없어요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
}
