package com.keendult.pour.test.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.ShelfViewModel
import com.keendult.pour.test.WaterDraft
import com.keendult.pour.test.data.BOTTLED
import com.keendult.pour.test.data.CONCS
import com.keendult.pour.test.data.DKH
import com.keendult.pour.test.data.DROP_G
import com.keendult.pour.test.data.Filter
import com.keendult.pour.test.data.IDEAL
import com.keendult.pour.test.data.Mix
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.Water
import com.keendult.pour.test.data.WATER_DATE
import com.keendult.pour.test.data.WaterInfo
import com.keendult.pour.test.data.Z_MAX
import com.keendult.pour.test.data.Z_MIN
import com.keendult.pour.test.data.bestParts
import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.info
import com.keendult.pour.test.data.md
import com.keendult.pour.test.data.measured
import com.keendult.pour.test.data.mixText
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.today0
import kotlin.math.max
import kotlin.math.roundToInt

/** 경도 막대 0~300: 가운데 칸이 권장 50~175, 세로선이 목표 68, 파란 칸이 이 물 */
@Composable
fun HardBar(i: WaterInfo, modifier: Modifier = Modifier) {
    val c = pour; val r = i.bar
    Canvas(modifier.fillMaxWidth().height(12.dp)) {
        val h = 6.dp.toPx(); val y = (size.height - h) / 2; val cr = CornerRadius(h / 2)
        fun x(v: Double) = size.width * (v / 300).coerceIn(0.0, 1.0).toFloat()
        drawRoundRect(c.well, Offset(0f, y), Size(size.width, h), cr)
        drawRect(c.green.copy(alpha = .28f), Offset(x(Z_MIN), y), Size(x(Z_MAX) - x(Z_MIN), h))
        drawRect(c.sub, Offset(x(IDEAL), 0f), Size(1.5.dp.toPx(), size.height))
        r?.let { drawRoundRect(c.water, Offset(x(it.lo).coerceAtMost(size.width - h), y), Size(max(h, x(it.hi) - x(it.lo)), h), cr) }
    }
}

@Composable
private fun HardLine(i: WaterInfo) = Text(
    listOfNotNull(i.hardText, i.hardNote.ifEmpty { null }, i.verdict).joinToString(" · ").replace(" · + ", " + "), color = pour.txt, style = MaterialTheme.typography.bodyMedium,
)

@Composable
private fun FilterLine(w: Water) {
    val d = w.filterDay() ?: return; val all = w.filter!!.days; val c = pour; val old = d > all
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text("필터", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        Canvas(Modifier.weight(1f).height(4.dp)) {
            drawRoundRect(c.well, cornerRadius = CornerRadius(size.height)); drawRoundRect(if (old) c.red else c.t2, size = Size(size.width * (d / all.toFloat()).coerceIn(0f, 1f), size.height), cornerRadius = CornerRadius(size.height))
        }
        Text(if (old) "${d}일째 · 교체할 때" else "${d}일째 / ${all}일", color = if (old) pour.red else pour.sub, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun WaterList(vm: ShelfViewModel, waters: List<Water>, records: List<Record>, selected: String?, onOpen: (String) -> Unit) = LazyColumn(
    Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    item("acts") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { MainButton("물 추가", { vm.sheet = com.keendult.pour.test.Sheet.AddWater }, Modifier.weight(1f)); LineButton("조합 만들기", { vm.waterForm(null) }, Modifier.weight(1f)) }
    }
    if (waters.isEmpty()) item("empty") {
        Text("자주 쓰는 물을 저장해 두면 추출을 저장할 때 골라 기록에 남길 수 있어요. 생수는 수원지별로 고르고, 섞어 쓰거나 농축액을 넣으면 조합으로 만들어요.", Modifier.padding(16.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
    }
    items(waters, key = { it.id }) { w ->
        val i = w.info(waters); val used = records.filter { it.waterId == w.id }; val rated = used.filter { it.rating > 0 }
        Surface({ onOpen(w.id) }, Modifier.fillMaxWidth().animateItem(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(if (w.id == selected) 1.5.dp else 1.dp, if (w.id == selected) pour.acc else pour.line)) {
            Column(Modifier.padding(14.dp), Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(w.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (used.isNotEmpty()) Text("${used.size}번" + if (rated.isNotEmpty()) " · 평가 ${rated.map { it.rating }.average().g()}" else "", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                }
                w.mixText(i).ifEmpty { null }?.let { Text(it, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (i.bar != null) HardBar(i)
                HardLine(i)
                i.filterOf?.let { FilterLine(it) }
            }
        }
    }
    item("note") { Text("SCA 권장 경도는 50~175, 목표는 68이에요. 원두에 따라 약배전·워시드는 50~90, 중강배전·내추럴은 80~130에서 시작해 취향대로 바꿔요.", color = pour.sub, style = MaterialTheme.typography.bodySmall) }
}

@Composable
fun WaterDetail(vm: ShelfViewModel, w: Water?, waters: List<Water>, records: List<Record>, showBack: Boolean, onBack: () -> Unit) {
    if (w == null) { Empty("지운 물이에요"); return }
    val i = w.info(waters); var ask by rememberSaveable(w.id) { mutableStateOf(false) }
    val mg = vm.inMg
    // 정수기·수돗물은 오늘 잰 값, 나머지는 재 둔 값 하나
    val m = if (w.isTap) w.meas.find { today0(it.at) == today0() }.let { Triple(it?.gh, it?.kh, it?.tds) } else Triple(w.gh, w.kh, null)
    fun show(v: Double?) = v?.let { if (mg) it.roundToInt().toString() else (it / DKH).g() }.orEmpty()
    var gh by rememberSaveable(w.id, mg) { mutableStateOf(show(m.first)) }; var kh by rememberSaveable(w.id, mg) { mutableStateOf(show(m.second)) }
    var tds by rememberSaveable(w.id) { mutableStateOf(m.third?.roundToInt()?.toString().orEmpty()) }
    fun back(s: String, old: Double?) = if (s == show(old)) old else s.num()?.takeIf { it > 0 }?.let { if (mg) it else it * DKH }
    Column(Modifier.fillMaxSize().background(pour.bg).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showBack) IconButton(onBack) { Glyph(Ico.back, "뒤로", tint = pour.txt) }
            Column { Text(w.name, color = pour.txt, style = MaterialTheme.typography.titleMedium); Text(w.mixText(i), color = pour.sub, style = MaterialTheme.typography.bodySmall) }
        }
        Section("경도", i.verdict.orEmpty()) {
            if (i.bar != null) HardBar(i)
            Box(Modifier.padding(top = 6.dp)) { HardLine(i.also { }) }
            i.khText?.let { Text(it, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
            if (i.concs.isNotEmpty()) Text("농축액 미네랄 +${i.add.roundToInt()} ppm (공식 1 g/L = 30 ppm)" + if (!i.soft) " · 바탕 물이 연하지 않아요" else "", color = pour.sub, style = MaterialTheme.typography.bodySmall)
            i.filterOf?.let { FilterLine(it) }
        }
        if (w.isTap) LineButton("필터를 오늘 바꿨어요", { vm.shelf.put(w.copy(filter = Filter(today0(), w.filter?.days ?: 28))); vm.say("필터를 오늘 바꾼 것으로 적었어요") }, Modifier.fillMaxWidth())
        Section(if (w.isTap) "오늘 잰 값" else "측정값") {
            Chips(listOf(false to "dH", true to "mg/L"), mg, { vm.unit(it) })
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
                Field("경도 GH", gh, { gh = it }, Modifier.weight(1f), number = true); Field("알칼리도 KH", kh, { kh = it }, Modifier.weight(1f), number = true)
                if (w.isTap) Field("TDS ppm", tds, { tds = it }, Modifier.weight(1f), number = true)
            }
            LineButton("측정값 저장", { vm.shelf.put(w.measured(back(gh, m.first), back(kh, m.second), tds.num()?.takeIf { it > 0 })); vm.say("측정값을 저장했어요") }, Modifier.fillMaxWidth().padding(top = 12.dp))
            Text("GH·KH 키트로 잰 값이에요. 비우고 저장하면 지워져요.", Modifier.padding(top = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
        }
        if (w.meas.size > 1) Facts(w.meas.take(8).map { q -> (md(q.at) + (q.fd?.let { " · ${it}일째" } ?: "")) to listOfNotNull(q.gh?.let { "GH ${show(it)}" }, q.kh?.let { "KH ${show(it)}" }, q.tds?.let { "TDS ${it.roundToInt()}" }).joinToString(" · ") })
        val used = records.filter { it.waterId == w.id }
        if (used.isNotEmpty()) { val best = used.filter { it.rating > 0 }.maxByOrNull { it.rating }
            Facts(listOfNotNull("이 물로 추출" to "${used.size}번", best?.let { "좋았던 것" to "${it.name} · 평가 ${it.rating}/5" })) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LineButton(if (w.isTap) "고치기" else "조합 고치기", { vm.waterForm(w.id) }, Modifier.weight(1f)); LineButton("지우기", { ask = true }, Modifier.weight(1f), pour.red) }
    }
    if (ask) AskDialog("이 물을 지울까요?", "추출 기록에는 그대로 남아요.", "지우기", { onBack(); vm.removeWater(w.id) }) { ask = false }
}

@Composable
fun AddWaterPanel(vm: ShelfViewModel) {
    var q by rememberSaveable { mutableStateOf("") }
    PanelTitle("물 추가")
    LineButton("정수기·수돗물", { vm.waterForm(null, tap = true) }, Modifier.fillMaxWidth().padding(top = 12.dp))
    Field("생수", q, { q = it }, Modifier.padding(top = 16.dp), "브랜드, 수원지 찾기")
    Text("한 줄이 수원지(공장) 하나예요. 병 라벨의 제조원과 수원지를 보고 골라요.", Modifier.padding(vertical = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    BOTTLED.filter { (it.brand + it.source).contains(q.trim(), true) }.forEach { b ->
        val i = Water("", b.brand, parts = listOf(b.id to 100.0)).info(emptyList())
        Surface({ vm.addBottled(b.id, b.brand) }, color = androidx.compose.ui.graphics.Color.Transparent, contentColor = pour.txt) {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text(b.brand, style = MaterialTheme.typography.bodyLarge); Text(b.source, color = pour.sub, style = MaterialTheme.typography.bodySmall); HardBar(i); HardLine(i) }
        }
    }
    Note("값은 제조사와 공식 판매처 라벨 범위 그대로예요 ($WATER_DATE 확인).")
}

@Composable
private fun <T> Menu(items: List<Pair<T, String>>, on: T, onPick: (T) -> Unit, modifier: Modifier = Modifier) = Box(modifier) {
    var open by remember { mutableStateOf(false) }
    PickRow(items.find { it.first == on }?.second ?: "고르기", "", false, { open = true })
    DropdownMenu(open, { open = false }, containerColor = pour.card) { items.forEach { (k, l) -> DropdownMenuItem({ Text(l, color = if (k == on) pour.acc else pour.txt) }, { open = false; onPick(k) }) } }
}

@Composable
fun WaterFormPanel(vm: ShelfViewModel, d: WaterDraft, waters: List<Water>) {
    val w = d.water(); val i = w.info(waters); var date by rememberSaveable { mutableStateOf(false) }
    val opts = waters.filter { it.isTap }.map { "t:${it.id}" to "${it.name} · 정수기·수돗물" } + BOTTLED.map { it.id to "${it.brand} · ${it.source.substringBefore(" · ")}" }
    PanelTitle(if (d.tap) "정수기·수돗물" else if (d.old == null) "조합 만들기" else "조합 고치기")
    Field("이름", d.name, { d.name = it }, Modifier.padding(top = 12.dp), if (d.tap) "예: 브리타 (우리 집)" else "예: 아침 물", max = 30)
    if (d.tap) {
        Label("필터 바꾼 날"); PickRow(fullDay(d.filterAt), "", false, { date = true })
        Field("교체 주기", d.filterDays, { d.filterDays = it }, Modifier.padding(top = 12.dp), unit = "일", number = true)
        Note("브리타는 보통 4주예요. 경도는 저장한 뒤 잰 값으로 적어요.")
    } else {
        Label("물")
        d.parts.forEachIndexed { j, (id, pc) ->
            Row(Modifier.padding(top = if (j > 0) 8.dp else 0.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Menu(opts, id, { n -> d.parts = d.parts.mapIndexed { q, p -> if (q == j) n to p.second else p } }, Modifier.weight(1f))
                Text("${pc.roundToInt()}%", Modifier.width(48.dp), color = pour.t2, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                if (d.parts.size > 1) IconButton({ d.dropPart(j) }) { Glyph(Ico.close, "이 물 빼기", 20.dp, pour.sub) }
            }
            if (d.parts.size > 1) Slider(
                pc.toFloat(), { d.setPart(j, it.roundToInt().toDouble()) }, Modifier.semantics { contentDescription = "비율" }, valueRange = 0f..100f,
                colors = SliderDefaults.colors(thumbColor = pour.acc, activeTrackColor = pour.acc, inactiveTrackColor = pour.well),
            )
        }
        if (d.parts.size < 3) LineButton("물 더하기", { d.addPart(opts.firstOrNull { o -> d.parts.none { it.first == o.first } && !o.first.startsWith("t:") }?.first ?: "ev") }, Modifier.fillMaxWidth().padding(top = 8.dp))
    }
    Label("농축액 (1L에)")
    d.cz.forEachIndexed { j, m ->
        Menu(CONCS.map { it.id to it.name }, m.conc, { n -> d.cz = d.cz.mapIndexed { q, x -> if (q == j) x.copy(conc = n) else x } }, Modifier.padding(top = if (j > 0) 10.dp else 0.dp))
        fun step(k: Int) { val u: Double = if (m.unit == "g") .1 else DROP_G.toDouble(); d.cz = d.cz.mapIndexed { q, x -> if (q == j) x.copy(gl = max(0, (m.gl / u).roundToInt() + k) * u) else x } }
        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Stepper(if (m.unit == "g") "${m.gl.g()}g" else "${(m.gl / DROP_G.toDouble()).roundToInt()}방울", "농축액", { step(-1) }, { step(1) }, Modifier.weight(1f))
            LineButton(if (m.unit == "g") "방울로" else "g으로", { d.cz = d.cz.mapIndexed { q, x -> if (q == j) x.copy(unit = if (m.unit == "g") "d" else "g") else x } })
            IconButton({ d.cz = d.cz.filterIndexed { q, _ -> q != j } }) { Glyph(Ico.close, "농축액 빼기", 20.dp, pour.sub) }
        }
    }
    if (d.cz.size < 3) LineButton("농축액 넣기", { d.cz = d.cz + Mix(CONCS[0].id, 1.0, "d") }, Modifier.fillMaxWidth().padding(top = 8.dp))
    if (!d.tap) Column(Modifier.fillMaxWidth().padding(top = 16.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp)) {
        if (i.bar != null) HardBar(i); HardLine(i)
        if (i.concs.isNotEmpty()) Text("농축액 미네랄 +${i.add.roundToInt()} ppm · 경도는 저장한 뒤 측정값으로" + if (!i.soft) "\n바탕 물 성분 합이 ${i.ions.text()} mg/L예요. APAX는 30 아래의 연한 물을 권해요." else "", Modifier.padding(top = 4.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    }
    if (!d.tap && d.parts.size > 1 && d.cz.isEmpty()) LineButton("목표 68에 맞추기", { val b = bestParts(d.parts.map { it.first }, waters); d.parts = d.parts.mapIndexed { q, p -> p.first to b[q] } }, Modifier.fillMaxWidth().padding(top = 8.dp))
    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
        LineButton("취소", { vm.sheet = null }, Modifier.weight(1f))
        MainButton("저장", { vm.saveWater(d, (i.partNames.filter { it.second > 0 }.map { it.first } + i.concs.map { it.first.short }).joinToString(" + ")) }, Modifier.weight(1.6f), d.tap || d.parts.isNotEmpty())
    }
    if (date) DateDialog(d.filterAt, { d.filterAt = it }) { date = false }
}
