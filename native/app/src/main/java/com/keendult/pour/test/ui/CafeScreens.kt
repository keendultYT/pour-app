package com.keendult.pour.test.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.CafeDraft
import com.keendult.pour.test.CafeViewModel
import com.keendult.pour.test.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 카페 도장판 (시안: pour-guide mock/cafe-stamp) */
@Composable
internal fun Korea(on: Set<String>, modifier: Modifier) {
    val c = pour; val b = brown(c)
    Canvas(modifier.aspectRatio(160f / 220f).semantics { contentDescription = if (on.isEmpty()) "다녀온 지역 지도" else "다녀온 지역 지도, " + on.joinToString(", ") }) {
        val z = size.width / 160; withTransform({ scale(z, z, Offset.Zero) }) { KOREA.forEach { (k, p) -> val hit = k in on; drawPath(p, if (hit) b.coffee else c.well); drawPath(p, if (hit) c.card else c.sub.copy(alpha = .55f), style = Stroke(.9f)) } }
    }
}

@Composable
fun CafeTab(cf: CafeViewModel, selected: String?, head: @Composable () -> Unit, onPick: (String) -> Unit) {
    val l = cf.cafes; val st = rememberLazyListState()
    LaunchedEffect(cf.fly) { if (cf.fly != null) st.scrollToItem(if (l.isEmpty()) 0 else 3) }
    Column(Modifier.fillMaxSize()) { BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val n = ((maxWidth - 32.dp) / (150.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 5)
        LazyColumn(Modifier.fillMaxSize(), st, PaddingValues(16.dp, 4.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item("part") { head() }
            item("sum") { DexHead(if (l.isEmpty()) "첫 도장을 찍어 볼까요?" else "도장 ${l.size}개", if (l.isEmpty()) "" else "모두 ${l.sumOf { it.visits.size }}번 다녀왔어요", true) }
            item("map") {
                val by = l.filter { it.region.isNotEmpty() }.groupingBy { it.region }.eachCount().entries.sortedByDescending { it.value }
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) { Row(Modifier.padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Korea(by.map { it.key }.toSet(), Modifier.width(120.dp))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                        Text("다녀온 지역 ${by.size} / ${REGION_NAMES.size}", style = MaterialTheme.typography.titleSmall)
                        by.take(4).forEach { (k, v) -> Row { Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("${v}곳", color = pour.sub, style = MaterialTheme.typography.bodyMedium) } }
                        Text(if (by.isEmpty()) "스페셜티 카페와 로스터리를 다녀오면 지도가 채워져요." else if (by.size > 4) "그리고 ${by.size - 4}곳 더" else "안 가 본 지역의 카페를 다녀오면 지도가 채워져요.", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                    }
                } }
            }
            item("board") { DexHead("도장판", if (l.isEmpty()) "" else "최근 순") }
            items((l.map<Cafe, Cafe?> { it } + null).chunked(n), { r -> r.first()?.id ?: "blank" }) { r -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
                r.forEach { c -> if (c == null) Card("다음 도장", "어디로 가 볼까요?", false, cf::open, Modifier.weight(1f)) { StampBlank(it) } else Card(c.name, listOfNotNull(c.where.ifEmpty { null }, if (c.visits.size > 1) "${c.visits.size}번" else null).joinToString(", "), selected == c.id, { onPick(c.id) }, Modifier.weight(1f)) { Settle(cf, c.id, it) { m -> StampPic(remember(c) { c.ink() }, m) } } }
                repeat(n - r.size) { Spacer(Modifier.weight(1f)) }
            } }
        }
    }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Alignment.Center) { MainButton("도장 찍기", cf::open, Modifier.widthIn(max = 460.dp).fillMaxWidth()) }
    }
}
@Composable
private fun Card(name: String, sub: String, picked: Boolean, onClick: () -> Unit, modifier: Modifier, pic: @Composable (Modifier) -> Unit) = PressBox(
    onClick, modifier.fillMaxHeight().clearAndSetSemantics { contentDescription = if (sub.isEmpty()) name else "$name, $sub"; role = Role.Button; onClick { onClick(); true } }, shape = RoundedCornerShape(14.dp), color = if (picked) pour.well else pour.card, contentColor = pour.txt, border = BorderStroke(if (picked) 1.5.dp else 1.dp, if (picked) pour.acc else pour.line),
) { Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    pic(Modifier.size(124.dp)); Text(name, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 2)
} }
/** 날아오는 동안은 비워 두고, 닿으면 통통 */
@Composable
private fun Settle(cf: CafeViewModel, id: String, m: Modifier, pic: @Composable (Modifier) -> Unit) {
    val flying = cf.fly?.first == id; val z = remember { Animatable(1f) }; val ring = remember { Animatable(1f) }; val c = pour
    LaunchedEffect(cf.landed == id) { if (cf.landed == id) { z.snapTo(1.14f); launch { ring.snapTo(0f); ring.animateTo(1f, tween(700)) }; z.animateTo(1f, spring(.35f, 300f)) } }
    pic((if (flying) m.onGloballyPositioned { cf.spot = it.boundsInWindow() } else m).graphicsLayer { alpha = if (flying) 0f else 1f; scaleX = z.value; scaleY = z.value }.ringed({ ring.value }, c.btn))
}
/** 찍은 도장이 도장판의 제자리로 */
@Composable
fun CafeFlight(cf: CafeViewModel) {
    val (id, from) = cf.fly ?: return; val c = pour; val p = remember(cf.fly) { Animatable(0f) }; val me = remember { mutableStateOf(Offset.Zero) }; val f = stampFace(); val k = remember(cf.fly) { cf.cafes.find { it.id == id }?.ink() }
    LaunchedEffect(cf.fly) {
        val ok = k != null && withTimeoutOrNull(1500) { snapshotFlow { cf.spot }.first { it != null }; delay(120); true } == true
        if (ok) p.animateTo(1f, tween(760, easing = LinearEasing))
        cf.fly = null; cf.spot = null; cf.landed = id
    }
    val col = inkColor(c)
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { me.value = it.positionInWindow() }) {
        val t = easeIo(p.value); val end = cf.spot ?: from; val s = mix(from.width, end.width, t) / 124; val x = mix(from.center.x, end.center.x, t) - me.value.x; val y = mix(from.center.y, end.center.y, t) - me.value.y - 50.dp.toPx() * 4 * t * (1 - t)
        withTransform({ translate(x, y); scale(s, s, Offset.Zero) }) { k?.let { stamp(it, col, f) } }
    }
}

// ---------- 도장 하나 ----------
@Composable
fun ColumnScope.CafeOne(cf: CafeViewModel, id: String) {
    val c = cf.cafes.find { it.id == id }; var drop by remember(id) { mutableStateOf<Visit?>(null) }
    if (c == null) { PanelTitle("카페 도장"); StampBlank(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 20.dp).size(180.dp)); Text("도장을 찍으면 여기에 나와요", Modifier.fillMaxWidth(), color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center); return }
    PanelTitle(c.name); StampPic(remember(c) { c.ink() }, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp).size(190.dp))
    Text(if (c.visits.size > 1) "${c.visits.size}번 다녀왔어요" else "한 번 다녀왔어요", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    Text(listOfNotNull(c.where.ifEmpty { null }, if (c.roastery) "로스터리" else "카페").joinToString(", "), Modifier.fillMaxWidth().padding(top = 2.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
        Section("다녀온 날") { c.visits.forEachIndexed { i, v ->
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp), color = pour.line)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                v.pic?.let { q -> val b = remember(q) { try { Base64.decode(q, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() } catch (_: Exception) { null } }; if (b != null) Image(b, "커피 사진", Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) }
                Column(Modifier.weight(1f)) { Text(fullDay(v.t), style = MaterialTheme.typography.bodyMedium); if (v.menu.isNotEmpty()) Text(v.menu, color = pour.sub, style = MaterialTheme.typography.bodyMedium); if (v.memo.isNotEmpty()) Text(v.memo, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
                if (c.visits.size > 1) androidx.compose.material3.IconButton({ drop = v }) { Glyph(Ico.close, "${fullDay(v.t)} 빼기", 18.dp, pour.sub) }
            }
        } }
        LineButton("이름과 도장 고치기", { cf.edit(c) }, Modifier.fillMaxWidth())
    }
    drop?.let { v -> AskDialog("이날을 뺄까요?", "${fullDay(v.t)}에 다녀온 기록만 빠져요.", "빼기", { cf.dropVisit(id, v.t) }) { drop = null } }
}

// ---------- 찍기 ----------
@Composable
fun CafePanels(cf: CafeViewModel, say: (String) -> Unit) {
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { if (it) cf.receipt(cf.shotUri(), true) }
    val slip = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { u -> cf.receipt(u, false) } }
    val cup = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(cf::photo) }
    val one = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    BottomPanel(cf.ask, { cf.ask = false }) {
        PanelTitle("도장 찍기")
        Column(Modifier.padding(top = 8.dp)) {
            Way(Ico.receipt, "영수증 찍기", "가게와 날짜, 마신 것을 읽어요") { try { cam.launch(cf.shotUri()) } catch (_: Exception) { say("카메라 앱을 열지 못했어요") } }
            Way(Ico.receipt, "앨범에서 영수증 고르기", "찍어 둔 영수증이나 결제 화면 캡처") { slip.open(one) { say(NO_ALBUM) } }
            Way(Ico.cup, "커피 사진 고르기", "사진을 찍은 날짜를 써요") { cup.open(one) { say(NO_ALBUM) } }
            Way(Ico.pen, "직접 적기", "가게 이름만 있으면 돼요", false) { cf.hand() }
        }
        Note("영수증은 폰 안에서만 읽어요. 영수증 사진과 카드 번호는 남기지 않아요.")
    }
    val kept = remember { arrayOfNulls<Any>(2) }; if (cf.at != null) { kept[0] = cf.at; kept[1] = cf.draft }
    FullPanel(cf.at != null, cf::back) { Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val d = kept[1] as? CafeDraft
        Box(Modifier.padding(horizontal = EDGE)) { StageHead(if (d?.old != null) "도장 고치기" else if (kept[0] == CafeViewModel.At.READ) "영수증 읽는 중" else "도장 찍기", "", cf::back, true) {} }
        when (kept[0]) { CafeViewModel.At.READ -> cf.shot?.let { ReadingPhoto(it, "영수증 사진", cf::back) }; CafeViewModel.At.CHAIN -> Chain(cf, d); else -> if (d != null) Form(cf, d) }
    } }
}
@Composable
private fun Way(icon: androidx.compose.ui.graphics.vector.ImageVector, t: String, sub: String, line: Boolean = true, onClick: () -> Unit) {
    PressBox(onClick, Modifier.fillMaxWidth(), color = Color.Transparent, contentColor = pour.txt) { Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Glyph(icon, null, 26.dp, pour.acc); Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.titleSmall); Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall) }; Glyph(Ico.next, null, 18.dp, pour.sub)
    } }
    if (line) HorizontalDivider(color = pour.line)
}
/** 글자를 읽는 동안: 사진 위로 줄이 오르내리고, 숫자를 찾으면 그 자리를 하나씩 짚음 */
@Composable
internal fun ColumnScope.ReadingPhoto(b: android.graphics.Bitmap, name: String, onStop: () -> Unit, hits: List<Glimpse> = emptyList()) {
    val n by androidx.compose.animation.core.animateFloatAsState(hits.size.toFloat(), tween(140 * hits.size.coerceIn(1, 12), easing = LinearEasing), label = "hits"); val hot = pour.btn
    val y by rememberInfiniteTransition(label = "scan").animateFloat(0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "scan")
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(16.dp), Alignment.Center) { val k = b.width.toFloat() / b.height; val w = minOf(maxWidth, maxHeight * k)
        Box(Modifier.size(w, w / k).clip(RoundedCornerShape(14.dp))) { Image(remember(b) { b.asImageBitmap() }, name, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            if (hits.isNotEmpty()) Canvas(Modifier.fillMaxSize()) { val s = size.width / b.width; hits.forEachIndexed { i, g -> val a = (n - i).coerceIn(0f, 1f); if (a > 0) { val m = g.h * .2f; val at = Offset((g.x - m) * s, (g.y - m) * s); val z = androidx.compose.ui.geometry.Size((g.w + m * 2) * s, (g.h + m * 2) * s); val r = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()); drawRoundRect(hot, at, z, r, alpha = .28f * a); drawRoundRect(hot, at, z, r, Stroke(2.dp.toPx()), alpha = a) } } }
            else Box(Modifier.offset(y = w / k * y).fillMaxWidth().height(3.dp).background(pour.btn)) } }
    Bottom { LineButton("그만두기", onStop, Modifier.weight(1f)) }
}
/** 아래 단추. 책처럼 꺾으면 접힌 줄에 걸치지 않게 오른쪽 면에만 */
@Composable internal fun ColumnScope.Bottom(content: @Composable RowScope.() -> Unit) {
    HorizontalDivider(color = pour.line)
    if (LocalHinge.current?.book == true) TwoPage(Modifier.height(72.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)), {}) { Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(10.dp), content = content) }
    else Row(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(10.dp), content = content)
}
@Composable
private fun ColumnScope.Chain(cf: CafeViewModel, d: CafeDraft?) {
    Column(Modifier.weight(1f).align(Alignment.CenterHorizontally).widthIn(max = 460.dp).fillMaxWidth().scrolls().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        StampBlank(Modifier.size(140.dp)); Text("체인점은 도장판에 모으지 않아요", Modifier.padding(top = 20.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text("${d?.name.orEmpty()}. 이름에 스페셜티가 있어도 체인점은 빠져요. 스페셜티 카페와 로스터리에서 다시 만나요.", Modifier.padding(top = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
    Bottom { LineButton("체인점이 아니에요", cf::notChain, Modifier.weight(1f)); MainButton("알겠어요", cf::close, Modifier.weight(1f)) }
}
@Composable
private fun ColumnScope.Form(cf: CafeViewModel, d: CafeDraft) {
    var date by rememberSaveable { mutableStateOf(false) }; var gone by remember { mutableStateOf(false) }
    Pages(Modifier.weight(1f), {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            StampPic(d.preview().ink(d.day), Modifier.size(150.dp).semantics { contentDescription = "찍힐 도장" })
            cf.shot?.let { b -> Image(remember(b) { b.asImageBitmap() }, if (d.by == By.RECEIPT) "읽은 영수증" else "커피 사진", Modifier.size(96.dp, 128.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter) }
        }
        if (cf.note.isNotEmpty()) Text(cf.note, Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), color = pour.txt, style = MaterialTheme.typography.bodyMedium)
        Field("가게 이름", d.name, { d.name = it }, hint = "예: 모퉁이 커피", max = 30)
        if (d.old == null) Column { Label("다녀온 날", Modifier.offset(y = (-6).dp)); PickRow(fullDay(d.day), if (d.picked) "" else d.from, false, { date = true }) }
        if (d.old == null) Field("마신 것 (안 적어도 돼요)", d.menu, { d.menu = it }, hint = "예: 케냐 필터", max = 80)
        if (d.beans.isNotEmpty()) Text("산 원두 " + d.beans.joinToString(", ") + ". 도장을 찍고 나면 바로 등록할 수 있어요.", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        if (d.old == null) Field("메모 (안 적어도 돼요)", d.memo, { d.memo = it }, max = 100)
    }) {
        Label("지역" + d.place.let { if (it.isEmpty()) "" else " · $it" }); Chips(REGION_NAMES.map { it to it }, d.region.ifEmpty { null }, d::put)
        Label("어떤 곳인가요"); Chips(listOf(false to "카페", true to "로스터리"), d.roastery, { d.roastery = it })
        Label("도장 그림"); Arts(d.art) { d.art = it }
        Text("이름에 맞춰 골라 뒀어요. 바꿔도 돼요.", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        if (d.old != null) LineButton("이 도장 지우기", { gone = true }, Modifier.fillMaxWidth().padding(top = 8.dp), pour.red)
    }
    Bottom { MainButton(if (d.old != null) "고치기" else "도장 찍기", cf::stamp, Modifier.weight(1f), d.name.isNotBlank()) }
    if (date) DateDialog(d.day, { d.day = it + 12 * 3_600_000L; if (d.day > System.currentTimeMillis()) d.day = System.currentTimeMillis(); d.picked = true }) { date = false }
    if (gone) AskDialog("이 도장을 지울까요?", "다녀온 날 ${d.old?.visits?.size}번이 모두 지워져요.", "지우기", { cf.remove(d.old!!.id) }) { gone = false }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Arts(on: String, onPick: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    ARTS.forEach { k -> val hit = k == on; PressBox({ onPick(k) }, Modifier.size(52.dp).semantics { contentDescription = ART_NAMES[k].orEmpty(); selected = hit; role = Role.Button }, shape = RoundedCornerShape(12.dp), color = if (hit) pour.acc.copy(alpha = .1f) else pour.card, contentColor = pour.txt, border = BorderStroke(if (hit) 1.5.dp else 1.dp, if (hit) pour.acc else pour.line)) { Box(Modifier.fillMaxSize(), Alignment.Center) { ArtPic(k, Modifier.size(32.dp), if (hit) pour.acc else pour.txt) } } }
}
private val ART_NAMES = mapOf("cup" to "컵", "drip" to "드리퍼", "kettle" to "주전자", "bean" to "원두", "drum" to "로스터기", "hill" to "언덕", "wave" to "파도", "moon" to "달", "sun" to "해", "star" to "별", "flower" to "꽃", "tree" to "나무", "leaf" to "잎", "house" to "집", "clock" to "시계", "book" to "책", "cat" to "고양이")
