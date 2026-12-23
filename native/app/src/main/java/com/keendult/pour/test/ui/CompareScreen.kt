package com.keendult.pour.test.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.Sheet
import com.keendult.pour.test.ShelfViewModel
import com.keendult.pour.test.data.Diff
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.compare
import com.keendult.pour.test.data.md
import com.keendult.pour.test.data.sharable

/** 기록 라벨과 두 추출 비교. 시안 mock/record-label-compare.html */
@Composable
fun IconButtonLine(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) = OutlinedButton(
    onClick, modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, pour.line), contentPadding = PaddingValues(12.dp, 8.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = pour.txt),
) { Glyph(icon, null, 20.dp); Text(label, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge) }

@Composable
fun RecordLabelPanel(vm: ShelfViewModel, l: Sheet.RecordLabel, r: Record?, onShare: (Sheet.RecordLabel, Record) -> Unit) {
    val ctx = LocalContext.current
    PanelTitle("라벨"); if (r == null) { Note("기록이 지워졌어요."); return }
    var pic by remember { mutableStateOf<Bitmap?>(null) }; val spec = vm.specs(l).firstOrNull()
    LaunchedEffect(spec) { pic = spec?.let { vm.paint(it) } }
    Box(Modifier.fillMaxWidth().padding(top = 12.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(16.dp), Alignment.Center) {
        val m = Modifier.fillMaxWidth(if (l.tall) .62f else 1f).widthIn(max = if (l.tall) 230.dp else 360.dp).aspectRatio(if (l.tall) 50f / 80 else 50f / 30)
        pic?.let { Image(it.asImageBitmap(), "기록 라벨 미리보기", m) } ?: Box(m.background(Color.White))
    }
    Label("크기 (mm)"); Chips(listOf(false to "50 × 30", true to "50 × 80"), l.tall, { vm.sheet = l.copy(tall = it) })
    if (l.tall && r.url != null) { Label("QR"); Chips(listOf(true to "넣기", false to "빼기"), l.qr, { vm.sheet = l.copy(qr = it) }); Note("찍으면 누구나 이 기록을 볼 수 있어요.") }
    else if (l.tall && r.sharable) { Label("QR"); LineButton("이 기록을 공유하고 QR 넣기", { onShare(l, r) }, Modifier.fillMaxWidth()); Note("주소를 아는 사람만 볼 수 있고, 커뮤니티 목록에는 안 나와요.") }
    Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
        LineButton("공유", { vm.shareLabels(ctx, l) }, Modifier.weight(1f)); LineButton("그림 저장", { vm.saveLabels(l) }, Modifier.weight(1.35f)); MainButton("인쇄", { vm.sheet = Sheet.Print(l) }, Modifier.weight(1.35f))
    }
}

/** 비교할 기록 고르기: 같은 레시피가 먼저 */
@Composable
fun ComparePick(a: Record, all: List<Record>, now: String?, onClose: () -> Unit, onPick: (String) -> Unit) {
    PanelTitle("비교할 기록"); val rest = all.filter { it.id != a.id }; val (same, other) = rest.partition { it.name == a.name }
    @Composable fun part(title: String, l: List<Record>, first: Int) {
        if (l.isEmpty()) return
        var n by rememberSaveable(a.id, title) { mutableIntStateOf(first) }
        Label(title)
        l.take(n).forEach { r ->
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(r.id) }.heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.name, color = if (r.id == now) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(day(r.date), color = pour.sub, style = MaterialTheme.typography.bodySmall)
                    Text(listOf(if (r.seconds > 0) clock(r.seconds) else "시간 없음", listOfNotNull(r.grinder, r.setting).joinToString(" ").ifEmpty { "분쇄도 안 적음" }).joinToString(" · "), color = pour.sub, style = MaterialTheme.typography.bodySmall)
                }
                Glyph(Ico.next, null, 18.dp, pour.sub)
            }
            HorizontalDivider(color = pour.line)
        }
        if (l.size > n) LineButton("${l.size - n}개 더 보기", { n += 20 }, Modifier.fillMaxWidth().padding(top = 10.dp))
    }
    part("같은 레시피", same, 10); part("다른 기록", other, if (same.isEmpty()) 10 else 5)
    LineButton("돌아가기", onClose, Modifier.fillMaxWidth().padding(top = 18.dp))
}

@Composable
fun CompareScreen(a: Record, b: Record, onBack: () -> Unit, onOther: () -> Unit) {
    var open by rememberSaveable(a.id, b.id) { mutableStateOf(false) }
    val (same, diff) = remember(a, b) { compare(a, b).partition { it.same } }
    // 같은 날이면 시각으로 구별
    val (na, nb) = remember(a, b) { val t = java.text.SimpleDateFormat("H:mm", java.util.Locale.US); if (md(a.date) != md(b.date)) md(a.date) to md(b.date) else t.format(a.date) to t.format(b.date) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Glyph(Ico.back, "뒤로", tint = pour.txt) }; Text("두 추출 비교", color = pour.txt, style = MaterialTheme.typography.titleLarge)
        }
        val two = twoUp(); val high = if (two) 300.dp else 210.dp
        val who = @Composable {
                Who(na, a, false); Who(nb, b, true)
                if (a.samples.size > 2 || b.samples.size > 2) TwoCurves(a, b, Modifier.fillMaxWidth().padding(top = 10.dp).height(high).background(pour.card, RoundedCornerShape(16.dp)).border(1.dp, pour.line, RoundedCornerShape(16.dp)).padding(12.dp))
        }
        val what = @Composable {
                Label("다른 것")
                if (diff.isEmpty()) Note("적어 둔 항목이 모두 같아요.") else {
                    Line3("", na, nb, "", pour.water, pour.acc, MaterialTheme.typography.labelLarge); diff.forEach { DiffLine(it) }
                }
                if (same.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.heightIn(min = 52.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("같은 것 ${same.size}가지", color = pour.txt, style = MaterialTheme.typography.titleSmall); Glyph(if (open) Ico.up else Ico.down, if (open) "접기" else "펼치기", 20.dp, pour.sub)
                    }
                    if (open) same.forEach { d -> Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) { Text(d.name, Modifier.width(NAME), color = pour.sub, style = MaterialTheme.typography.bodyMedium); Text(d.a.orEmpty(), Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyLarge) }; HorizontalDivider(color = pour.line) }
                }
                LineButton("다른 기록과 비교", onOther, Modifier.fillMaxWidth().padding(vertical = 14.dp))
        }
        if (two) TwoPage(Modifier.weight(1f), { Column(Modifier.fillMaxSize().scrolls()) { who() } }) { Column(Modifier.fillMaxSize().scrolls()) { what() } }
        else Column(Modifier.weight(1f).fillMaxWidth().scrolls().padding(horizontal = EDGE), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) { who(); what() } }
    }
}

private val NAME = 80.dp

@Composable
private fun Who(n: String, r: Record, dash: Boolean) = Row(Modifier.padding(vertical = 2.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    val col = if (dash) pour.acc else pour.water
    Canvas(Modifier.size(22.dp, 3.dp)) { drawLine(col, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx(), pathEffect = if (dash) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 3.dp.toPx())) else null) }
    Text(n, color = pour.txt, style = MaterialTheme.typography.titleSmall); Text(r.name, color = pour.sub, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun DiffLine(d: Diff) { Line3(d.name, d.a, d.b, d.gap, pour.txt, pour.txt, MaterialTheme.typography.bodyLarge) }

@Composable
private fun Line3(name: String, a: String?, b: String?, gap: String, ca: Color, cb: Color, st: androidx.compose.ui.text.TextStyle) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp)) {
        Text(name, Modifier.width(NAME - 8.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
        Text(a ?: "안 적음", Modifier.weight(1f), color = if (a == null) pour.sub else ca, style = st)
        Column(Modifier.weight(1f)) { Text(b ?: "안 적음", color = if (b == null) pour.sub else cb, style = st); if (gap.isNotEmpty()) Text(gap, color = pour.acc, style = MaterialTheme.typography.labelLarge) }
    }
    HorizontalDivider(color = pour.line)
}

/** 두 무게 곡선. 색만으로 구별하지 않게 실선과 점선 */
@Composable
private fun TwoCurves(a: Record, b: Record, modifier: Modifier) {
    val c = pour; val tm = rememberTextMeasurer(); val st = MaterialTheme.typography.labelSmall.copy(color = c.sub, fontFeatureSettings = TNUM)
    Canvas(modifier.semantics { contentDescription = "두 추출의 무게 곡선" }) {
        val end = maxOf(30.0, a.samples.lastOrNull()?.t ?: 0.0, b.samples.lastOrNull()?.t ?: 0.0); val top = maxOf(50.0, a.samples.maxOfOrNull { it.w } ?: 0.0, b.samples.maxOfOrNull { it.w } ?: 0.0) * 1.05
        val step = listOf(20, 50, 100, 200, 500).first { top / it <= 5 || it == 500 }
        val left = tm.measure("${(top / step).toInt() * step}", st).size.width + 8.dp.toPx(); val low = size.height - tm.measure("0", st).size.height - 4.dp.toPx(); val head = 6.dp.toPx()
        fun x(t: Double) = left + (t / end * (size.width - left - 6.dp.toPx())).toFloat()
        fun y(w: Double) = low - (w.coerceAtLeast(0.0) / top * (low - head)).toFloat()
        for (w in 0..top.toInt() step step) { drawLine(c.line, Offset(left, y(w.toDouble())), Offset(size.width, y(w.toDouble())), 1.dp.toPx()); val m = tm.measure("$w", st); drawText(m, topLeft = Offset(left - 6.dp.toPx() - m.size.width, (y(w.toDouble()) - m.size.height / 2f).coerceAtLeast(0f))) }
        val every = if (end > 600) 180 else if (end > 300) 120 else if (end > 90) 60 else 30
        for (t in 0..end.toInt() step every) { val m = tm.measure(clock(t.toDouble()), st); drawText(m, topLeft = Offset((x(t.toDouble()) - m.size.width / 2f).coerceIn(0f, size.width - m.size.width), low + 4.dp.toPx())) }
        for ((r, col, dash) in listOf(Triple(a, c.water, false), Triple(b, c.acc, true))) if (r.samples.size > 2) {
            val p = Path(); r.samples.forEachIndexed { i, s -> if (i == 0) p.moveTo(x(s.t), y(s.w)) else p.lineTo(x(s.t), y(s.w)) }
            drawPath(p, col, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round, pathEffect = if (dash) PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 4.dp.toPx())) else null))
        }
    }
}
