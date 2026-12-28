package com.keendult.pour.test.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.CafeViewModel
import com.keendult.pour.test.DexViewModel
import com.keendult.pour.test.data.AREAS
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Dex
import com.keendult.pour.test.data.FULL
import com.keendult.pour.test.data.PROCESS_BOOK
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.fillOf
import com.keendult.pour.test.data.lands
import com.keendult.pour.test.data.nearDay
import com.keendult.pour.test.data.placeLabel
import com.keendult.pour.test.data.today
import com.keendult.pour.test.data.ways
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.drawBehind
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first

/** 원두 도감: 산지는 나라 모양에 커피가 차고, 가공은 그림 칸 (시안: pour-guide mock/bean-dex) */

internal class Brown(val body: Color, val coffee: Color, val edge: Color)
internal fun brown(c: PourColors) = if (c.bg.luminance() < .5f) Brown(Color(0xFF3A2C22), Color(0xFFB0703C), Color(0xFFE2BC96)) else Brown(Color(0xFFF0DFD0), Color(0xFF6B3A1A), Color(0xFF4A2610))

/** 100×100 안에 나라 하나. [fill] 0~1 커피 높이, [wave] 물결의 자리 0~1, [stream] = 줄기의 위와 아래 끝 */
internal fun DrawScope.land(l: Land, b: Brown, fill: Float, wave: Float = 0f, line: Float = 1.8f, stream: ClosedFloatingPointRange<Float>? = null) {
    drawPath(l.path, b.body)
    clipPath(l.path) {
        stream?.let { drawRect(b.coffee, Offset(l.sx - 1.35f, it.start), Size(2.7f, it.endInclusive - it.start)) }
        if (fill >= 1f) drawRect(b.coffee, Offset(-5f, -5f), Size(110f, 110f))
        else if (fill > 0f) { val y = l.y1 + 2 - (l.y1 + 2 - l.y0) * fill; drawPath(Path().apply { moveTo(-50f + 50 * wave, y); repeat(4) { relativeQuadraticTo(12.5f, -3.6f, 25f, 0f); relativeQuadraticTo(12.5f, 3.6f, 25f, 0f) }; lineTo(200f, 130f); lineTo(-50f, 130f); close() }, b.coffee) }
    }
    drawPath(l.path, b.edge, style = Stroke(line, join = StrokeJoin.Round))
}
/** 아직 안 연 나라: 점선. [up] = 갖고 있는 원두 */
internal fun DrawScope.locked(l: Land, c: PourColors, up: Boolean, line: Float = 1.5f) {
    drawPath(l.path, if (up) c.acc.copy(alpha = .12f) else c.well)
    drawPath(l.path, if (up) c.btn else c.sub.copy(alpha = .6f), style = Stroke(line, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.4f, 2.8f))))
}
/** 0~100 좌표로 그리기 */
internal inline fun DrawScope.hundred(crossinline f: DrawScope.() -> Unit) { val k = size.minDimension / 100; withTransform({ translate((size.width - 100 * k) / 2, (size.height - 100 * k) / 2); scale(k, k, Offset.Zero) }) { f() } }

@Composable
private fun LandPic(k: String, n: Int, up: Boolean, modifier: Modifier, big: Boolean = false) {
    val l = LANDS[k] ?: return; val c = pour; val b = brown(c)
    val w = if (big && n in 1 until FULL) rememberInfiniteTransition(label = "wave").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "wave") else null
    Canvas(modifier) { hundred { if (n > 0) land(l, b, fillOf(n), w?.value ?: 0f, if (big) 1.2f else 1.8f) else locked(l, c, up, if (big) 1f else 1.5f) } }
}

// ---------- 가공 그림 ----------
private val SEAM = Color(0xFF4A2610); private val HULL = Color(0xFF8A5A34); private val WET = Color(0xFFA9C4F5); private val GOLD = Color(0xFFF2B23C); private val GLASS = Color(0xFF7D93A8)
private fun DrawScope.one(x: Float, y: Float, z: Float, r: Float = -30f, c: Color = HULL) = withTransform({ translate(x, y); rotate(r, Offset.Zero); scale(z, z, Offset.Zero) }) {
    drawOval(c, Offset(-22f, -15f), Size(44f, 30f)); drawPath(Path().apply { moveTo(-21f, 0f); quadraticTo(-8f, -7f, 0f, 0f); quadraticTo(8f, 7f, 21f, 0f) }, SEAM, style = Stroke(3f))
}
private fun DrawScope.jar(x: Float, w: Float) { val r = CornerRadius(9f); drawRoundRect(Color(0xFFE4EDF5), Offset(x, 24f), Size(w, 60f), r); drawRoundRect(GLASS, Offset(x, 24f), Size(w, 60f), r, Stroke(3f)); drawRoundRect(GLASS, Offset(x + 4, 14f), Size(w - 8, 11f), CornerRadius(3f)) }
private fun DrawScope.half(c: Color, from: Float, r: Float) = drawArc(c, from, 180f, true, Offset(50 - r, 50 - r), Size(r * 2, r * 2))
private fun DrawScope.waterDrop(x: Float, y: Float, z: Float) = withTransform({ translate(x, y); scale(z, z, Offset.Zero) }) { drawPath(Path().apply { moveTo(0f, -9f); cubicTo(5f, -2f, 7f, 1f, 7f, 4f); arcTo(Rect(-7f, -3f, 7f, 11f), 0f, 180f, false); cubicTo(-7f, 1f, -5f, -2f, 0f, -9f); close() }, Color(0xFF2563EB)) }
private fun poly(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }
private val HONEY by lazy { androidx.compose.ui.graphics.vector.PathParser().parsePathString("M16 44Q20 18 50 18T84 44Q86 62 78 66V80a5 5 0 0 1 -10 0V70H54V86a5 5 0 0 1 -10 0V70H30V76a5 5 0 0 1 -10 0V62Q14 56 16 44Z").toPath() }
internal fun DrawScope.way(k: String) { when (k) {
    "워시드" -> { drawPath(Path().apply { moveTo(8f, 66f); repeat(2) { relativeQuadraticTo(10.5f, -9f, 21f, 0f); relativeQuadraticTo(10.5f, 9f, 21f, 0f) }; lineTo(92f, 86f); lineTo(8f, 86f); close() }, WET); one(50f, 46f, 1.25f); waterDrop(20f, 30f, 1f); waterDrop(80f, 28f, .8f) }
    "내추럴" -> { drawCircle(Color(0xFFC23A2B), 34f, Offset(50f, 54f)); drawCircle(Color(0xFFF3C9B4), 24f, Offset(50f, 54f)); one(50f, 54f, .92f); drawPath(Path().apply { moveTo(50f, 20f); quadraticTo(52f, 10f, 62f, 8f) }, Color(0xFF3C7A3F), style = Stroke(4f, cap = StrokeCap.Round)) }
    "허니" -> { drawPath(HONEY, GOLD); one(50f, 44f, 1.05f) }
    "세미워시드" -> { half(GOLD, 90f, 36f); half(WET, 270f, 36f); one(50f, 50f, 1.05f) }
    "무산소" -> { jar(20f, 60f); one(42f, 68f, .62f); one(60f, 56f, .62f, 20f); one(42f, 44f, .62f, 10f) }
    "카보닉 마세레이션" -> { jar(20f, 60f); one(44f, 70f, .62f); one(58f, 58f, .62f, 20f); for ((x, y, r) in listOf(Triple(36f, 48f, 4f), Triple(50f, 40f, 5f), Triple(63f, 42f, 3.5f), Triple(42f, 34f, 3f))) { drawCircle(Color.White, r, Offset(x, y)); drawCircle(GLASS, r, Offset(x, y), style = Stroke(2f)) } }
    "더블 퍼먼테이션" -> { jar(8f, 38f); one(27f, 62f, .55f); jar(54f, 38f); one(73f, 62f, .55f); one(73f, 44f, .45f, 20f) }
    "인퓨즈드" -> { val o = Offset(60f, 42f); drawCircle(Color(0xFFFF8A1F), 28f, o); drawCircle(Color(0xFFFFD9A8), 22f, o); for (r in listOf(0f, 60f, 120f)) withTransform({ rotate(r, o) }) { drawLine(Color(0xFFFF8A1F), Offset(60f, 20f), Offset(60f, 64f), 3f) }; one(38f, 66f, 1.05f) }
    "써모쇼크" -> { half(Color(0xFFF0A08E), 180f, 40f); half(WET, 0f, 40f); one(50f, 50f, 1.15f) }
    else -> { one(50f, 54f, 1.25f, c = Color(0xFF6F8F7D)); for (p in listOf(poly(20f, 34f, 30f, 26f, 34f, 36f), poly(72f, 20f, 84f, 24f, 76f, 33f), poly(74f, 74f, 86f, 72f, 81f, 83f), poly(18f, 76f, 28f, 78f, 20f, 86f))) { drawPath(p, Color(0xFFE6D9B8)); drawPath(p, Color(0xFFB7A67C), style = Stroke(2f, join = StrokeJoin.Round)) } }
} }
private val GREY = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }); alpha = .3f }
@Composable
private fun WayPic(k: String, on: Boolean, modifier: Modifier) = Canvas(modifier) {
    if (on) hundred { way(k) } else drawIntoCanvas { q -> q.saveLayer(Rect(Offset.Zero, size), GREY); hundred { way(k) }; q.restore() }
}

// ---------- 목록 ----------
private fun say(n: Int, up: Boolean) = if (n >= FULL) "가득 채웠어요" else if (n > 0) "${n}잔" else if (up) "한 잔이면 열려요" else "아직"

@Composable
private fun Cell(name: String, note: String, on: Boolean, up: Boolean, picked: Boolean, onClick: () -> Unit, modifier: Modifier, own: Boolean = false, pic: @Composable (Modifier) -> Unit) = PressBox(
    onClick, modifier.clearAndSetSemantics { contentDescription = "$name, $note" + if (own) ", 직접 볶음" else ""; role = Role.Button; onClick { onClick(); true } }, shape = RoundedCornerShape(12.dp), color = if (picked) pour.well else Color.Transparent, contentColor = pour.txt,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        pic(Modifier.size(64.dp))
        Text(name, Modifier.padding(top = 6.dp), color = if (on || up) pour.txt else pour.sub, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), textAlign = TextAlign.Center, maxLines = 2)
        Text(note, color = if (up && !on) pour.acc else pour.sub, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
    }
}
@Composable
private fun <T> Grid(items: List<T>, cell: @Composable (T, Modifier) -> Unit) = Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) {
    BoxWithConstraints(Modifier.padding(6.dp)) {
        val n = (maxWidth / (100.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))).toInt().coerceIn(2, 6)
        Column { items.chunked(n).forEach { l -> Row(Modifier.fillMaxWidth()) { l.forEach { cell(it, Modifier.weight(1f)) }; repeat(n - l.size) { Spacer(Modifier.weight(1f)) } } } }
    }
}
@Composable
internal fun DexHead(a: String, b: String, big: Boolean = false) = Row(Modifier.fillMaxWidth().padding(top = if (big) 4.dp else 8.dp), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
    Text(a, Modifier.weight(1f), color = pour.txt, style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall); if (b.isNotEmpty()) Text(b, color = pour.sub, style = MaterialTheme.typography.bodySmall)
}

@Composable
fun DexTab(vm: DexViewModel, cf: CafeViewModel, beans: List<Bean>, /** 생두가 있는 산지 */ greens: Set<String>, selected: String?) {
    val d = vm.dex; val next = remember(d, beans) { d.next(beans) }; val st = rememberLazyListState(); val top = if (next.isEmpty()) 2 else 3
    // 날아올 칸이 보이게
    LaunchedEffect(vm.fly) { val k = vm.fly?.first ?: return@LaunchedEffect; val i = AREAS.indexOfFirst { k in it.second }; if (i > 0) st.scrollToItem(top + i) else st.scrollToItem(0) }
    val head = @Composable { Row(Modifier.slides(), Arrangement.spacedBy(8.dp)) { listOf("산지 ${d.lands.size}", "가공 ${d.ways.size}", "카페 ${cf.cafes.size}").forEachIndexed { i, x -> Chip(x, vm.part == i, { vm.part = i; vm.at = null }) } } }
    if (vm.part == 2) { CafeTab(cf, selected?.removePrefix("@"), head) { vm.at = "@$it" }; return }
    LazyColumn(Modifier.fillMaxSize(), st, PaddingValues(16.dp, 4.dp, 16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("part") { head() }
        if (vm.part == 0) {
            val all = AREAS.sumOf { it.second.size }
            item("sum") { DexHead(if (d.lands.isEmpty()) "첫 산지를 열어 볼까요?" else whole("산지 ${all}곳 중 ${d.lands.size}곳"), listOfNotNull("모두 ${d.total}잔".takeIf { d.total > 0 }, "직접 볶음 ${d.own.size}곳".takeIf { d.own.isNotEmpty() }).joinToString(" · "), true) }
            next.firstOrNull()?.let { (b, k) -> item("next") {
                PressBox({ vm.at = k }, Modifier.fillMaxWidth().animateItem(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.5.dp, pour.btn)) {
                    Row(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        LandPic(k, 0, true, Modifier.size(52.dp))
                        Column(Modifier.weight(1f)) { Text("다음은 ${placeLabel(k)}", style = MaterialTheme.typography.titleSmall); Text("${b.label}, 한 잔 내리면 열려요", color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                        Glyph(Ico.next, null, 20.dp, pour.acc)
                    }
                }
            } }
            AREAS.forEach { (area, l) -> item(area) {
                val n = l.count { it in d.lands }
                Column(Modifier.animateItem(), Arrangement.spacedBy(8.dp)) {
                    DexHead(area, if (n == l.size) "모두 열었어요" else "$n / ${l.size}")
                    Grid(l) { k, m -> val c = d.lands[k] ?: 0; val up = next.any { it.second == k }; val raw = c == 0 && !up && k in greens; val own = k in d.own
                        Cell(placeLabel(k), if (raw) "생두 있음" else say(c, up), c > 0, up || raw, selected == k, { vm.at = k }, m, own) { q -> Landing(vm, k, q) { z -> Box(z) { LandPic(k, c, up || raw, Modifier.fillMaxSize()); if (own) Flame(Modifier.align(Alignment.BottomEnd)) } } }
                    }
                }
            } }
            item("note") { Text("원두에 적은 산지로 열려요. 비었으면 이름과 지역에서 찾아요. 한 번 채운 것은 며칠 쉬어도 줄지 않아요." + if (d.own.isNotEmpty()) " 불꽃이 있는 산지는 직접 볶아서 내려 본 곳이에요." else "", color = pour.sub, style = MaterialTheme.typography.bodySmall) }
        } else {
            item("ways") { DexHead(if (d.ways.isEmpty()) "첫 가공을 열어 볼까요?" else "연 가공", if (d.ways.isEmpty()) "" else "${d.ways.size} / ${PROCESS_BOOK.size}", true) }
            item("way grid") { Grid(PROCESS_BOOK) { k, m -> val c = d.ways[k] ?: 0; Cell(placeLabel(k), if (c > 0) "${c}잔" else "아직", c > 0, false, selected == k, { vm.at = k }, m) { q -> WayPic(k, c > 0, q) } } }
            item("way note") { Text("원두에 적은 가공 방식으로 열려요.", color = pour.sub, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/** 날아오는 동안은 비워 두고, 닿으면 통통 */
@Composable
private fun Landing(vm: DexViewModel, k: String, m: Modifier, pic: @Composable (Modifier) -> Unit) {
    val flying = vm.fly?.first == k; val z = remember { Animatable(1f) }; val ring = remember { Animatable(1f) }; val c = pour
    LaunchedEffect(vm.landed == k) { if (vm.landed == k) { z.snapTo(1.18f); launch { ring.snapTo(0f); ring.animateTo(1f, tween(700)) }; z.animateTo(1f, androidx.compose.animation.core.spring(.35f, 300f)) } }
    pic((if (flying) m.onGloballyPositioned { vm.spot = it.boundsInWindow() } else m).graphicsLayer { alpha = if (flying) 0f else 1f; scaleX = z.value; scaleY = z.value }.ringed({ ring.value }, c.btn))
}
internal fun Modifier.ringed(v: () -> Float, col: Color) = drawBehind { val p = v(); if (p < 1f) drawCircle(col, size.minDimension * (.5f + .3f * easeOut(p)), alpha = (1 - p) * .8f, style = Stroke((1 - p) * 5.dp.toPx() + .5f)) }

/** 새 산지 장면에서 도감 칸으로 날아가는 나라. 폰에서 애니메이션을 끄면 바로 닿음 */
@Composable
fun DexFlight(vm: DexViewModel) {
    val (k, from) = vm.fly ?: return; val l = LANDS[k] ?: return; val c = pour; val p = remember(vm.fly) { Animatable(0f) }; val me = remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(vm.fly) {
        val ok = withTimeoutOrNull(1500) { snapshotFlow { vm.spot }.first { it != null }; delay(120); true }
        if (ok == true) p.animateTo(1f, tween(760, easing = LinearEasing))
        vm.fly = null; vm.spot = null; vm.landed = k
    }
    val to = vm.spot
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { me.value = it.positionInWindow() }) {
        val t = easeIo(p.value); val end = to ?: from; val s = mix(from.width, end.width, t) / 100; val x = mix(from.center.x, end.center.x, t) - me.value.x; val y = mix(from.center.y, end.center.y, t) - me.value.y - 60.dp.toPx() * 4 * t * (1 - t)
        withTransform({ translate(x - 50 * s, y - 50 * s); scale(s, s, Offset.Zero) }) { land(l, brown(c), fillOf(vm.dex.lands[k] ?: 1), line = mix(1.2f, 1.8f, t)) }
    }
}

// ---------- 칸 하나 ----------
class DexActs(val record: (String) -> Unit, val again: (Record) -> Unit, val brew: (Bean) -> Unit, val add: () -> Unit, /** 이 산지의 생두 (번호와 이름) */ val raw: (String) -> Pair<String, String>? = { null }, val green: (String) -> Unit = {})

/** 창(폰) 또는 오른쪽 칸(넓은 화면)의 내용 */
@Composable
fun ColumnScope.DexOne(vm: DexViewModel, cf: CafeViewModel, k: String, records: List<Record>, beans: List<Bean>, acts: DexActs) {
    if (k.startsWith("@")) { CafeOne(cf, k.drop(1)); return }
    val way = k in PROCESS_BOOK; val n = (if (way) vm.dex.ways else vm.dex.lands)[k] ?: 0; val name = placeLabel(k)
    val own = beans.filter { b -> b.left > 0 && b.frozenAt == null && k in (if (way) b.ways() else b.lands()) }.let { l -> l.firstOrNull { it.age() >= it.rest || it.roast == null } ?: l.firstOrNull() }
    val raw = if (way || n > 0 || own != null) null else acts.raw(k)
    PanelTitle(name)
    if (way) WayPic(k, n > 0, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp).size(140.dp)) else LandPic(k, n, own != null || raw != null, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp).widthIn(max = 200.dp).fillMaxWidth(.6f).aspectRatio(1f), true)
    val (a, b) = when {
        n >= FULL && !way -> "가득 채웠어요" to "모두 ${n}잔 마셨어요"
        n > 0 -> "${n}잔 마셨어요" to if (way) "" else "${FULL - n}잔 더 내리면 가득 차요"
        own != null -> "한 잔이면 열려요" to "${own.label}, ${own.today()}"
        raw != null -> "생두가 있어요" to "${raw.second}, 볶아서 한 잔 내리면 열려요"
        else -> "아직 만나지 못했어요" to "$name 원두를 등록하고 한 잔 내리면 열려요"
    }
    Text(a, Modifier.fillMaxWidth(), color = pour.txt, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    if (b.isNotEmpty()) Text(b, Modifier.fillMaxWidth().padding(top = 2.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    if (n == 0) { Spacer(Modifier.size(16.dp)); if (own != null) MainButton("이 원두로 내리기", { acts.brew(own) }, Modifier.fillMaxWidth()) else if (raw != null) MainButton("생두 보기", { acts.green(raw.first) }, Modifier.fillMaxWidth()) else LineButton("원두 등록하기", acts.add, Modifier.fillMaxWidth()); return }
    val mine = remember(vm.dex, records, k) { vm.dex.of(k, records) }; if (mine.isEmpty()) return
    val by = beans.associateBy { it.id }
    val names = mine.groupingBy { r -> r.beanId?.let { by[it]?.label } ?: r.bean ?: "이름 없는 원두" }.eachCount().entries.sortedByDescending { it.value }
    val where = if (way) emptyList() else mine.mapNotNull { by[it.beanId]?.takeIf { b -> b.lands().size == 1 }?.region?.trim()?.ifEmpty { null } }.distinct()
    Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
        Section("마신 원두") {
            names.take(6).forEach { (x, c) -> Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(12.dp)) { Text(x, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${c}잔", color = pour.sub, style = MaterialTheme.typography.bodyMedium) } }
            if (names.size > 6) Text("그리고 ${names.size - 6}개 더", color = pour.sub, style = MaterialTheme.typography.bodySmall)
            if (where.isNotEmpty()) Text("지역 · " + where.take(4).joinToString(", "), Modifier.padding(top = 4.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
        }
        val best = mine.filter { it.rating > 0 }.maxWithOrNull(compareBy<Record> { it.rating }.thenBy { it.date }); val r = best ?: mine.first()
        Section(if (best != null) "가장 맛있었던 한 잔" else "지난 한 잔", nearDay(r.date)) {
            PressBox({ acts.record(r.id) }, color = Color.Transparent, contentColor = pour.txt) { Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(r.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(listOfNotNull(r.bean, r.tempC?.let { "${it.n1()}℃" }, if (r.rating > 0) "평가 ${r.rating}/5" else null).joinToString(" · "), color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Glyph(Ico.next, null, 18.dp, pour.sub)
            } }
            if (!r.fromBook && r.name != "저울 추출") LineButton("이 레시피로 또 내리기", { acts.again(r) }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
}
private fun Double.n1() = if (this % 1.0 == 0.0) toInt().toString() else toString()

/** 폰에서는 칸 하나를 창으로. 넓은 화면은 오른쪽 칸([DexSide])에 나옴 */
@Composable
fun DexPanel(vm: DexViewModel, cf: CafeViewModel, here: Boolean, records: List<Record>, beans: List<Bean>, acts: DexActs) {
    val pick = vm.at.takeIf { here && paneDirective().maxHorizontalPartitions == 1 }; val was = remember { arrayOfNulls<String>(1) }; if (pick != null) was[0] = pick
    BottomPanel(pick != null, { vm.at = null }) { was[0]?.let { DexOne(vm, cf, it, records, beans, acts) } }
}

/** 넓은 화면의 오른쪽 칸 */
@Composable
fun DexSide(vm: DexViewModel, cf: CafeViewModel, k: String?, records: List<Record>, beans: List<Bean>, acts: DexActs) {
    if (k == null) { Empty("고르면 여기에 자세히 나와요"); return }
    Column(Modifier.fillMaxSize().background(pour.bg).scrolls().padding(start = EDGE, end = EDGE, top = 16.dp, bottom = 16.dp)) { DexOne(vm, cf, k, records, beans, acts) }
}
