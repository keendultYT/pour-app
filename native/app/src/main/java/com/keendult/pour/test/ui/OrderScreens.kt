package com.keendult.pour.test.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.keendult.pour.test.Cap
import com.keendult.pour.test.OrderAsk
import com.keendult.pour.test.OrderDesk
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.LEVELS
import com.keendult.pour.test.data.OrderItem
import com.keendult.pour.test.data.md
import com.keendult.pour.test.data.today0
import com.keendult.pour.test.data.undated

/** 주황 테두리의 들어가는 칸 */
@Composable
internal fun WayIn(icon: ImageVector, t: String, sub: String, onClick: () -> Unit, modifier: Modifier = Modifier) = PressBox(
    onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.5.dp, pour.acc),
) {
    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Glyph(icon, null, tint = pour.acc)
        Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.titleSmall); Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
        Glyph(Ico.next, null, tint = pour.acc)
    }
}

/** 구매내역 캡처: 자르기 → 읽기 → 원두 고르기 */
@Composable
fun OrderScreen(d: OrderDesk) {
    val at = d.at ?: return
    if (at == OrderDesk.At.LIST) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { Head("등록할 원두 고르기", d::back); Picks(d) }
        return
    }
    val c = d.caps.getOrNull(d.page) ?: return; val busy = at == OrderDesk.At.READ; val n = d.caps.size
    val head = @Composable { Head(if (busy) "읽는 중" else "캡처 확인", d::back) {
        if (n > 1) {
            IconButton({ d.page-- }, enabled = d.page > 0) { Glyph(Ico.back, "앞 캡처", tint = if (d.page > 0) pour.t2 else pour.line) }
            Text("${d.page + 1}/$n", color = pour.t2, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
            IconButton({ d.page++ }, enabled = d.page < n - 1) { Glyph(Ico.next, "다음 캡처", tint = if (d.page < n - 1) pour.t2 else pour.line) }
        }
    } }
    val foot = @Composable { m: Modifier ->
        Column(m, Arrangement.spacedBy(12.dp)) {
            Text(
                d.error.ifEmpty { if (busy) "원두 이름과 무게, 가격을 찾고 있어요." else "AI(클로드)에 보내 읽어요. 저희 서버에는 저장하지 않아요. 내 이름이나 주소가 보이면 위아래 손잡이를 끌어 잘라 주세요." },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = if (d.error.isNotEmpty()) pour.red else pour.sub, style = MaterialTheme.typography.bodyMedium,
            )
            if (busy) LineButton("그만두기", d::back, Modifier.fillMaxWidth()) else MainButton(if (n > 1) "캡처 ${n}장 읽기" else "읽기", d::read, Modifier.fillMaxWidth())
        }
    }
    var here by remember { mutableStateOf(Offset.Zero) }; val hinge = LocalHinge.current; val two = twoUp()
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).onGloballyPositioned { here = it.positionInWindow() }) {
        val table = table(hinge, here)
        when {
            table != null -> Column(Modifier.fillMaxSize()) {
                Column(Modifier.height(table.at - 12.dp)) { head(); Picture(c, busy, Modifier.weight(1f)) }
                Spacer(Modifier.height(24.dp + table.gap)); Column(Modifier.weight(1f).fillMaxWidth().scrolls().padding(horizontal = EDGE), horizontalAlignment = Alignment.CenterHorizontally) { foot(Modifier.widthIn(max = 640.dp).fillMaxWidth()) }
            }
            two || maxWidth >= 560.dp && maxHeight < 480.dp -> TwoPage(Modifier.fillMaxSize(), { head(); Picture(c, busy, Modifier.weight(1f)) }) {
                Column(Modifier.fillMaxSize().scrolls().padding(vertical = 16.dp), Arrangement.Center) { foot(Modifier.fillMaxWidth()) }
            }
            else -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                head(); Picture(c, busy, Modifier.weight(1f)); HorizontalDivider(color = pour.line); foot(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = EDGE, vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun Head(t: String, onBack: () -> Unit, end: (@Composable () -> Unit)? = null) = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onBack) { Glyph(Ico.back, "뒤로", tint = pour.txt) }
    Text(t, (if (end != null) Modifier.weight(1f) else Modifier).padding(start = 4.dp), color = pour.txt, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); end?.invoke()
}

/** 캡처와 위아래 손잡이. 어둡게 덮인 곳은 보내지 않음 */
@Composable
private fun Picture(c: Cap, busy: Boolean, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 24.dp), Alignment.Center) {
    val k = c.view.width.toFloat() / c.view.height; val w = min(maxWidth, maxHeight * k); val h = w / k
    Box(Modifier.size(w, h)) {
        Image(remember(c) { c.view.asImageBitmap() }, "고른 캡처", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Shade(h * c.top, w, Modifier.align(Alignment.TopCenter)); Shade(h * (1 - c.end), w, Modifier.align(Alignment.BottomCenter))
        if (busy) {
            val y by rememberInfiniteTransition(label = "scan").animateFloat(0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "scan")
            Box(Modifier.offset(y = h * (c.top + (c.end - c.top) * y)).fillMaxWidth().height(3.dp).background(pour.btn))
        } else { Grip(c, true, h); Grip(c, false, h) }
    }
}
@Composable
private fun Shade(h: Dp, w: Dp, modifier: Modifier) = Box(modifier.fillMaxWidth().height(h).background(Color(0xC2080A0E)).clipToBounds(), Alignment.Center) {
    if (h > 56.dp && w > 130.dp * LocalDensity.current.fontScale) Text("보내지 않아요", color = Color.White, style = MaterialTheme.typography.bodySmall, maxLines = 1)
}
@Composable
private fun Grip(c: Cap, upper: Boolean, h: Dp) {
    val v = if (upper) c.top else c.end; val px = with(LocalDensity.current) { h.toPx() }
    Box(
        Modifier.offset(y = h * v - 24.dp).fillMaxWidth().height(48.dp)
            .pointerInput(c, px) { detectVerticalDragGestures { e, dy -> e.consume(); c.cut(upper, (if (upper) c.top else c.end) + dy / px) } }
            .semantics { contentDescription = if (upper) "위 자르기" else "아래 자르기"; progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f, 49); setProgress { c.cut(upper, it); true } },
        Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(2.5.dp).background(pour.btn))
        Box(Modifier.size(54.dp, 24.dp).background(pour.btn, CircleShape), Alignment.Center) { Glyph(Ico.updown, null, 18.dp, pour.btnInk) }
    }
}

// ---------- 고르기 ----------
/** 카드에서 바로 고르는 한 봉지 무게 */
private val GRAMS = listOf(100, 150, 200, 250, 500)
@Composable
private fun ColumnScope.Picks(d: OrderDesk) {
    val two = twoUp(); val l = d.items
    val one = @Composable { i: Int -> ItemCard(l[i], { d.flip(i) }, d, i) }
    Pages(Modifier.weight(1f), {
        Text("AI가 읽은 내용이라 틀릴 수 있어요. 맞는지 확인해 주세요. 로스팅 날짜는 봉투를 받은 뒤 적어도 돼요.", Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
        l.indices.filter { !two || it % 2 == 0 }.forEach { one(it) }
    }) { if (two) l.indices.filter { it % 2 == 1 }.forEach { one(it) } }
    HorizontalDivider(color = pour.line)
    val n = d.chosen.size; val lack = d.lack
    val go = @Composable { m: Modifier -> MainButton(if (lack > 0) "무게를 골라 주세요" else if (n > 0) "등록하기" else "등록할 원두를 골라 주세요", { if (lack > 0) d.ask = OrderAsk.Grams(l.indexOfFirst { it.on && it.g == 0 }) else d.save() }, m.fillMaxWidth(), n > 0) }
    if (two) TwoPage(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(with(LocalDensity.current) { 52.sp.toDp() }.coerceAtLeast(52.dp)), {}) { go(Modifier) }
    else Box(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).padding(horizontal = EDGE, vertical = 10.dp)) { go(Modifier) }
}

/** 칩에 넣는 긴 이름. 큰 글씨나 좁은 폰에서만 더 짧게 */
@Composable
private fun short(t: String) = (if (LocalDensity.current.fontScale > 1.2f || com.keendult.pour.test.tight(300)) 10 else 20).let { n -> if (t.length > n) t.take(n - 1) + "…" else t }

@Composable
private fun Tick(on: Boolean) = Box(Modifier.size(24.dp).then(if (on) Modifier.background(pour.btn, RoundedCornerShape(7.dp)) else Modifier.border(1.5.dp, pour.sub, RoundedCornerShape(7.dp))), Alignment.Center) { if (on) Glyph(Ico.check, null, 18.dp, pour.btnInk) }

@Composable
private fun ItemCard(x: OrderItem, onFlip: () -> Unit, d: OrderDesk, i: Int) = Surface(
    Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(if (x.on) 1.5.dp else 1.dp, if (x.on) pour.acc else pour.line),
) {
    Column {
        Row {
            Row(Modifier.weight(1f).toggleable(x.on, role = Role.Checkbox, onValueChange = { onFlip() }).padding(start = 14.dp, top = 14.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp)) {
                Tick(x.on)
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(x.name, style = MaterialTheme.typography.titleSmall)
                    Text(x.line, color = pour.sub, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM))
                    val say = if (!x.on) x.why else if (x.need && x.g == 0) "캡처에 무게가 안 보여요" else ""
                    if (say.isNotEmpty()) Text(say, color = pour.sub, style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton({ d.ask = OrderAsk.Fix(i) }, Modifier.padding(4.dp)) { Glyph(Ico.pen, "${x.name} 고치기", 20.dp, pour.t2) }
        }
        if (x.on && x.need) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp).fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(10.dp)) {
            val none = x.g == 0
            Text(if (none) "무게를 골라 주세요" else "한 봉지 무게", color = if (none) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val own = !none && x.g !in GRAMS
                GRAMS.forEach { g -> Chip("${g}g", x.g == g, { d.put(i, false) { it.copy(g = g) } }) }
                Chip(if (own) "${x.g}g" else "직접 적기", own, { d.ask = OrderAsk.Grams(i) })
            }
        }
        if (x.on) FlowRow(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            Chip(short(x.roaster.ifEmpty { "로스터리" }), x.roaster.isNotEmpty(), { d.ask = OrderAsk.Roaster(i) })
            Chip(x.roast?.let { "${md(it)} 로스팅" } ?: "로스팅 날짜", x.roast != null, { d.ask = OrderAsk.Roast(i) })
            Chip(x.levelName.ifEmpty { "로스팅 정도" }, x.level != null, { d.ask = OrderAsk.Level(i) })
        }
    }
}

// ---------- 작은 창 ----------
@Composable
internal fun CheckLine(t: String, sub: String, on: Boolean, f: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox, onValueChange = f).heightIn(min = 52.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Tick(on); Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.bodyLarge); if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
}

/** 오늘부터 엿새 전까지 바로 고르고, 더 앞은 달력에서 */
@Composable
private fun Days(now: Long?, enabled: Boolean = true, onNo: () -> Unit = {}, f: (Long) -> Unit) {
    var cal by remember { mutableStateOf(false) }
    val l = remember { val c = java.util.Calendar.getInstance().apply { timeInMillis = today0() }; List(7) { i -> (c.timeInMillis to if (i == 0) "오늘" else md(c.timeInMillis)).also { c.add(java.util.Calendar.DAY_OF_MONTH, -1) } } }
    Chips(l, now, { if (enabled) f(it) else onNo() }, Modifier.padding(top = 12.dp))
    LineButton("달력에서 고르기", { if (enabled) cal = true else onNo() }, Modifier.fillMaxWidth().padding(top = 12.dp))
    if (cal) DateDialog(now, f) { cal = false }
}

@Composable
fun OrderAskPanel(d: OrderDesk, a: OrderAsk, beans: List<Bean>, say: (String) -> Unit) {
    var all by remember(a) { mutableStateOf(true) }; val many = d.chosen.size > 1
    val same = @Composable { if (many) CheckLine("고른 원두에 모두 똑같이", "", all) { all = it } }
    when (a) {
        is OrderAsk.Grams -> { val x = d.items.getOrNull(a.i) ?: return; var v by remember(a) { mutableStateOf("") }
            PanelTitle("한 봉지 무게"); Note(x.name); Chips((GRAMS + 1000).map { it to if (it >= 1000) "${it / 1000}kg" else "${it}g" }, x.g, { g -> d.put(a.i, false) { it.copy(g = g) } }, Modifier.padding(top = 12.dp))
            Field("", v, { v = it }, Modifier.padding(top = 12.dp), "직접 적기", "g", true)
            MainButton("넣기", { val g = v.num()?.toInt() ?: 0; if (g in 10..5000) d.put(a.i, false) { it.copy(g = g) } else say("10에서 5000 사이 숫자로 적어 주세요") }, Modifier.fillMaxWidth().padding(top = 12.dp), v.isNotEmpty())
        }
        is OrderAsk.Roaster -> { val x = d.items.getOrNull(a.i) ?: return; var v by remember(a) { mutableStateOf(x.roaster) }
            val seen = (d.items.map { it.roaster } + beans.map { it.roaster }).filter { it.isNotEmpty() }.distinct().take(12)
            fun put(s: String) = d.put(a.i, many && all) { it.copy(roaster = s) }
            PanelTitle("로스터리"); if (seen.isNotEmpty()) Chips(seen.map { it to short(it) }, x.roaster, { put(it) }, Modifier.padding(top = 12.dp))
            Field("", v, { v = it }, Modifier.padding(top = 12.dp), "로스터리 이름", max = 40); same()
            MainButton("넣기", { put(v.trim()) }, Modifier.fillMaxWidth().padding(top = 12.dp), v.isNotBlank())
        }
        is OrderAsk.Roast -> { val x = d.items.getOrNull(a.i) ?: return; PanelTitle("로스팅 날짜"); Days(x.roast) { t -> d.put(a.i, many && all) { it.copy(roast = t) } }; same() }
        is OrderAsk.Level -> { val x = d.items.getOrNull(a.i) ?: return; PanelTitle("로스팅 정도"); Chips(LEVELS, x.level, { l -> d.put(a.i, many && all) { it.copy(level = l) } }, Modifier.padding(top = 12.dp)); same() }
        is OrderAsk.Fix -> { val x = d.items.getOrNull(a.i) ?: return
            var name by remember(a) { mutableStateOf(x.name) }; var g by remember(a) { mutableStateOf(if (x.g > 0) x.g.toString() else "") }; var c by remember(a) { mutableStateOf(x.count.toString()) }; var p by remember(a) { mutableStateOf(if (x.paid > 0) x.paid.toString() else "") }
            PanelTitle("읽은 내용 고치기")
            Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(14.dp)) {
                Field("이름", name, { name = it }); Field("한 봉지 무게", g, { g = it.filter(Char::isDigit) }, unit = "g", number = true); Field("산 개수", c, { c = it.filter(Char::isDigit) }, unit = "개", number = true); Field("모두 합해 낸 가격", p, { p = it.filter(Char::isDigit) }, unit = "원", number = true)
                MainButton("저장", {
                    val w = g.toIntOrNull() ?: 0; val n = c.toIntOrNull() ?: 0
                    when { name.isBlank() -> say("이름을 적어 주세요"); w != 0 && w !in 10..5000 -> say("무게는 10에서 5000 사이예요"); n !in 1..50 -> say("개수는 1에서 50 사이예요")
                        else -> d.put(a.i, false) { it.copy(name = name.trim(), g = w, count = n, paid = p.toIntOrNull() ?: 0, need = it.need || w == 0) } }
                }, Modifier.fillMaxWidth())
            }
        }
        is OrderAsk.Dates -> if (a.bean != null) { PanelTitle("로스팅 날짜"); Days(beans.find { it.id == a.bean }?.roast) { t -> d.date(listOf(a.bean), t); d.ask = null } }
        else { val l = beans.undated(); var on by remember(a) { mutableStateOf(if (l.size == 1) setOf(l[0].id) else emptySet()) }
            PanelTitle("로스팅 날짜 적기"); Note("날짜가 같은 원두를 고르고 날짜를 누르면 돼요.")
            Column(Modifier.padding(top = 8.dp)) { l.forEach { b -> CheckLine(b.label, b.roaster, b.id in on) { on = if (it) on + b.id else on - b.id } } }
            val go = on.filter { id -> l.any { it.id == id } }
            Days(null, go.isNotEmpty(), { say("원두를 먼저 골라 주세요") }) { t -> d.date(go, t); on = emptySet(); if (go.size == l.size) d.ask = null }
        }
    }
}
