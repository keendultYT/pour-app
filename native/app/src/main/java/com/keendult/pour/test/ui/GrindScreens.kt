package com.keendult.pour.test.ui

import androidx.compose.ui.layout.layout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.GrindView
import com.keendult.pour.test.GrindViewModel
import com.keendult.pour.test.Work
import com.keendult.pour.test.data.*
import com.keendult.pour.test.grind.Grain
import com.keendult.pour.test.grind.GrindStats
import com.keendult.pour.test.grind.Method
import com.keendult.pour.test.grind.Tip
import com.keendult.pour.test.pct
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class GrindActs(val shoot: () -> Unit = {}, val album: () -> Unit = {}, val saveSheet: () -> Unit = {}, val shareSheet: () -> Unit = {}, val bean: () -> Unit = {}, val record: (Record) -> Unit = {})

private val WIDE = 640.dp
@Composable private fun num(big: Boolean = false) = (if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium).copy(fontFeatureSettings = TNUM)

/** 측정 · 기록 · 그라인더 */
@Composable
fun GrindTab(vm: GrindViewModel, records: List<Record>, acts: GrindActs, /** 그라인더 화면 아래: 다른 사람의 분쇄도 */ others: @Composable (String?, Double) -> Unit = { _, _ -> }) = Column(Modifier.fillMaxSize().background(pour.bg)) {
    val shown = Measured.shown
    BackHandler(vm.view != GrindView.MEASURE) { vm.view = GrindView.MEASURE }
    TopBar(if (LocalDensity.current.fontScale < 1.15f) "입자 분석" else null, { SubTabs(listOf(GrindView.MEASURE to "측정", GrindView.RECORDS to if (shown.isEmpty()) "기록" else "기록 ${shown.size}", GrindView.MILL to "그라인더"), vm.view) { vm.view = it } })
    if (!vm.ready) return@Column
    when (vm.view) { GrindView.MEASURE -> Measure(vm, acts); GrindView.RECORDS -> Kept(vm, shown, records, acts); GrindView.MILL -> Mill(vm, records, others) }
}

/** 화면을 덮는 결과 · 등록 · 저장 뒤 · 비교 */
@Composable
fun GrindScreen(vm: GrindViewModel, records: List<Record>, acts: GrindActs) {
    if (!vm.full) return
    BackHandler { vm.leave() }
    Box(Modifier.fillMaxSize().background(pour.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val w = vm.work
        when {
            w != null -> Result(vm, w, acts)
            vm.registered != null -> Registered(vm, vm.registered!!, acts)
            vm.done.isNotEmpty() -> Done(vm, acts)
            else -> Compare(vm, Measured.all.filter { it.id in vm.compare }.sortedBy { vm.compare.indexOf(it.id) }, records, acts)
        }
        if (vm.busy) Busy()
    }
}

// ---------- 같이 쓰는 줄 ----------
@Composable private fun Rule() = Box(Modifier.fillMaxWidth().height(1.dp).background(pour.line))
@Composable
private fun Pop(f: (Rect?) -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    var at by remember { mutableStateOf<Rect?>(null) }
    Column(Modifier.onGloballyPositioned { at = it.boundsInWindow() }) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { f(at) }.heightIn(min = 50.dp).then(modifier), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content)
        Rule()
    }
}
@Composable
private fun Setting(name: String, value: String, f: (Rect?) -> Unit) = Pop(f) {
    Text(name, Modifier.width(72.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    Text(value, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), maxLines = 3, overflow = TextOverflow.Ellipsis)
    Glyph(Ico.next, null, 18.dp, pour.sub)
}
@Composable
private fun Alert(title: String, text: String, onClick: (() -> Unit)? = null) {
    val m = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }; val shape = RoundedCornerShape(12.dp); val b = BorderStroke(1.5.dp, pour.acc)
    val body = @Composable { Column(Modifier.padding(14.dp, 12.dp), Arrangement.spacedBy(3.dp)) { Text(title, color = pour.acc, style = MaterialTheme.typography.titleSmall); Text(text, color = pour.t2, style = MaterialTheme.typography.bodyMedium) } }
    if (onClick != null) Surface(onClick, m, shape = shape, color = pour.card, border = b) { body() } else Surface(m, shape, pour.card, border = b) { body() }
}
@Composable private fun Two(a: String, onA: () -> Unit, b: String, onB: () -> Unit, enabled: Boolean = true) = Row(Modifier.padding(horizontal = EDGE, vertical = 10.dp).widthIn(max = WIDE).fillMaxWidth(), Arrangement.spacedBy(10.dp)) { LineButton(a, onA, Modifier.weight(1f), enabled = enabled); MainButton(b, onB, Modifier.weight(1f), enabled = enabled) }
@Composable
private fun Busy() = Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}, Alignment.Center) {
    Row(Modifier.background(pour.card, RoundedCornerShape(16.dp)).padding(20.dp, 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), pour.acc, 2.dp); Text("가루를 세고 있어요", color = pour.txt, style = MaterialTheme.typography.titleSmall) }
}
private fun date(ms: Long) = SimpleDateFormat("M월 d일", Locale.KOREAN).format(Date(ms))
@Composable private fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().scrolls().padding(horizontal = EDGE).padding(top = 4.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = WIDE).fillMaxWidth(), content = content) }

// ---------- 측정 ----------
@Composable
private fun Measure(vm: GrindViewModel, acts: GrindActs) = Box(Modifier.fillMaxSize()) {
    val by = vm.method; val first = by == Method.SHEET && vm.print == null
    val look = @Composable {
            Text(if (first) "처음 한 번만 준비해요" else "가루를 얇게 펴고 찍어요", color = pour.txt, style = MaterialTheme.typography.titleLarge)
            Text(if (first) "가루 크기를 재려면 종이 시트가 필요해요." else if (by == Method.SHEET) "검은 표식 네 개가 화면에 꽉 차게, 위에서 똑바로." else "코스터 원 전체가 화면에 꽉 차게, 위에서 똑바로.", Modifier.padding(top = 3.dp, bottom = 12.dp), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
            vm.fail?.let { Alert(it.title, it.how); Spacer(Modifier.height(12.dp)) }
            if (first) listOf("시트 인쇄" to "A4에 실제 크기(100%)로 뽑아요.", "인쇄 크기 등록" to "교통카드를 뒷면이 보이게 카드 자리에 놓고 시트 전체를 찍어요.", "가루 찍기" to "네모 안에 얇게 펴고 네모만 가까이 찍어요.").forEachIndexed { i, (a, b) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(26.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)).background(pour.txt, CircleShape), Alignment.Center) { Text("${i + 1}", color = pour.bg, style = MaterialTheme.typography.labelLarge) }
                    Column(Modifier.weight(1f)) { Text(a, color = pour.txt, style = MaterialTheme.typography.titleSmall); Text(b, color = pour.t2, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), Alignment.Center) { if (by == Method.SHEET) SheetPicture(first) else CoasterPicture() }
    }
    val how = @Composable {
            Label(if (first) "다른 방법" else "지난번과 같게")
            Setting("측정 방법", by.title) { vm.show("way", it) }
            if (by == Method.SHEET && !first) Setting("인쇄 크기", vm.print!!.let { "${pct(it.scale)} · ${date(it.ts)} 등록" }) { vm.show("cal", it) }
            Setting("찍는 법", "그림자 없이 · 1~2배 · 플래시 끄기") { vm.show("tip", it) }
            if (first) Text("시트가 이미 있으면 카드와 같이 찍기부터 하면 돼요. 앨범에 있는 사진은 아래 줄에서 골라요.", Modifier.padding(top = 10.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
            if (first) LineButton("앨범에서 사진 고르기", acts.album, Modifier.fillMaxWidth().padding(top = 10.dp))
    }
    val low = @Composable {
        if (first) Two("시트 받기", { vm.show("sheet") }, "카드와 같이 찍기", acts.shoot, !vm.busy) else Two("사진 고르기", acts.album, "찍기", acts.shoot, !vm.busy)
    }
    if (twoUp()) TwoPage(Modifier.fillMaxHeight(), { Column(Modifier.fillMaxSize().scrolls().padding(top = 4.dp, bottom = 14.dp)) { look() } }) {
        Column(Modifier.weight(1f).fillMaxWidth().scrolls().padding(top = 4.dp, bottom = 14.dp)) { how() }; Box(Modifier.layout { m, c -> val e = EDGE.roundToPx(); val q = m.measure(c.copy(minWidth = c.maxWidth + e * 2, maxWidth = c.maxWidth + e * 2)); layout(c.maxWidth, q.height) { q.place(-e, 0) } }) { low() }
    } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) { Page(Modifier.weight(1f)) { look(); how() }; low() }
    if (vm.busy) Busy()
}

private val SPECK = java.util.Random(3).let { r -> List(170) { val a = r.nextDouble() * 6.283; val d = Math.sqrt(r.nextDouble()); Triple((d * Math.cos(a)).toFloat(), (d * Math.sin(a)).toFloat(), .009f + r.nextFloat() * .014f) } }
private val PAPER = Color(0xFFFBFAF7); private val GROUND = Color(0xFF3A2618); private val INK = Color(0xFF15120E)
@Composable
private fun SheetPicture(card: Boolean) = Canvas(Modifier.size(180.dp, 206.dp).semantics { contentDescription = "인쇄 시트 모양" }) {
    val k = size.width / 210f; fun box(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(x * k, y * k), Size(w * k, h * k))
    box(0f, 0f, 210f, 240f, PAPER); for ((x, y) in listOf(45f to 25f, 165f to 25f, 165f to 145f, 45f to 145f)) box(x - 7, y - 7, 14f, 14f, INK); box(42f, 22f, 6f, 6f, PAPER)
    drawRect(INK, Offset(55 * k, 35 * k), Size(100 * k, 100 * k), style = Stroke(1.dp.toPx())); SPECK.forEach { (x, y, r) -> drawCircle(GROUND, r * 92 * k / 2 * 1.6f, Offset((105 + x * 44) * k, (85 + y * 44) * k)) }
    if (card) drawRoundRect(Color(0xFFFFD9B5), Offset(30 * k, 165 * k), Size(86 * k, 54 * k), androidx.compose.ui.geometry.CornerRadius(4 * k)); drawRoundRect(Color(0xFF6B6660), Offset(30 * k, 165 * k), Size(86 * k, 54 * k), androidx.compose.ui.geometry.CornerRadius(4 * k), Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
}
@Composable
private fun CoasterPicture() = Canvas(Modifier.size(190.dp).semantics { contentDescription = "코스터 모양" }) {
    val r = size.width / 2; drawCircle(Color(0xFFF1ECE2)); drawCircle(INK, r * .84f, style = Stroke(r * .04f)); SPECK.forEach { (x, y, d) -> drawCircle(GROUND, d * r * .8f, Offset(r + x * r * .74f, r + y * r * .74f)) }
}

@Composable
private fun Registered(vm: GrindViewModel, v: Double, acts: GrindActs) = Column(Modifier.onePage().fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.padding(horizontal = EDGE)) { StageHead("인쇄 크기", "카드로 잰 값", vm::leave) }
    Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text("등록했어요", color = pour.t2, style = MaterialTheme.typography.titleSmall)
        Text(pct(v), color = pour.txt, style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = TNUM), fontWeight = FontWeight.SemiBold)
        Text(if (abs(v - 1) < .003) "실제 크기로 인쇄됐어요" else if (v < 1) "조금 작게 인쇄됐어요" else "조금 크게 인쇄됐어요", color = pour.acc, style = MaterialTheme.typography.titleMedium)
        Text("앞으로 이 크기에 맞춰 계산해요.\n같은 종이를 쓰는 동안은 카드가 없어도 돼요.", Modifier.padding(top = 8.dp), color = pour.t2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
    MainButton("이제 가루 찍기", { vm.leave(); acts.shoot() }, Modifier.padding(horizontal = EDGE, vertical = 10.dp).widthIn(max = WIDE).fillMaxWidth())
}

// ---------- 결과 ----------
/** 사진에서 분석한 둥근 자리만 */
@Composable
private fun Disc(w: Work, modifier: Modifier, onClick: () -> Unit) {
    val c = w.r.circle; val r = c.r * 1.02
    Canvas(modifier.clip(CircleShape).background(pour.line).clickable(onClickLabel = "붙은 가루 골라내기", role = Role.Button, onClick = onClick).semantics { contentDescription = "가루 사진, 입자 ${w.stats.n}개" }) {
        drawImage(w.image, IntOffset((c.cx - r).roundToInt().coerceAtLeast(0), (c.cy - r).roundToInt().coerceAtLeast(0)), IntSize((2 * r).toInt().coerceAtMost(w.r.w), (2 * r).toInt().coerceAtMost(w.r.h)), IntOffset.Zero, IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.Medium)
        drawCircle(Color(0x33000000), style = Stroke(4.dp.toPx()))
    }
}
@Composable
private fun Both(s: GrindStats) = Row(Modifier.fillMaxWidth()) {
    for ((t, v) in listOf("부피 기준" to s.d50, "면적 기준" to s.d50a)) Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(t, color = pour.sub, style = MaterialTheme.typography.bodySmall); Text(um(v), color = pour.txt, style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = TNUM), fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}
@Composable
private fun Three(s: GrindStats) = Column {
    Rule()
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        for ((a, b) in listOf("${um(s.d10)}~${um(s.d90)}" to "대부분의 크기", (if (s.span < 1) "고른 편" else if (s.span < 1.4) "보통" else "넓게 퍼짐") to "고르기 ${"%.2f".format(Locale.US, s.span)}", "%.1f%%".format(Locale.US, s.fines) to "미분 (참고)"))
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) { Text(a, color = pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.Center); Text(b, color = pour.sub, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center) }
    }
    Rule()
}
private fun words(t: Tip, w: Work): Pair<String, String> = when (t) {
    Tip.CLUMPED -> "가루가 뭉쳐 있어요" to "붙은 가루를 하나로 읽어서 실제보다 크게 나왔을 수 있어요. 톡톡 털어 얇게 펴고 다시 찍어 주세요."
    Tip.BLUR -> "흐리게 찍힌 곳이 있어요" to "흐린 곳의 가루는 더 크게 읽혀요. 폰을 시트와 나란히 들고, 초점이 맞은 뒤 다시 찍어 주세요."
    Tip.TILT -> "비스듬히 찍혔어요" to "먼 쪽은 흐려지고 가까운 쪽은 커 보여요. 바로 위에서 다시 찍으면 더 정확해요."
    Tip.FEW -> "가루가 적어요" to "입자가 150개보다 적으면 값이 많이 흔들려요. 조금 더 뿌리고 찍어 주세요."
    Tip.FAR -> "멀리서 찍혔어요" to "사진 한 칸이 ${w.r.umPerPx.roundToInt()}µm라 가는 가루를 놓쳐요. 더 가까이, 화면 갈무리가 아닌 원본 사진으로 찍어 주세요."
    Tip.FAR_FINE -> "가는 가루는 덜 보여요" to "${(w.r.umPerPx * 2.5).roundToInt()}µm보다 작은 가루는 이 사진에서 재기 어려워요. 더 가까이 찍으면 나아져요."
    Tip.NO_SCALE -> "인쇄 크기를 아직 몰라요" to "지금은 100%로 보고 계산했어요. 카드와 같이 한 번 찍어 등록하면 정확해져요."
    Tip.COIN_ONLY -> "동전으로 크기를 쟀어요" to "동전은 덜 정확해요. 카드로 한 번 등록해 두세요."
    Tip.NO_TOP_MARK -> "왼쪽 위 표식이 또렷하지 않아요" to "카드 자리를 찾지 못해 인쇄 크기를 새로 재지 않았어요."
    Tip.SMALL -> "사진을 줄여서 쟀어요" to "사진이 아주 커서 1200만 화소로 줄였어요."
    Tip.NO_RING -> "코스터 안쪽 고리를 못 찾았어요" to "보통 크기로 보고 계산했어요. 코스터 전체가 나오게 찍으면 나아져요."
    Tip.SOFT_EDGE -> "코스터 가장자리가 또렷하지 않아요" to "코스터보다 어두운 바닥에서 찍으면 더 정확해요."
    Tip.NOT_ROUND -> "비스듬히 찍혔어요" to "코스터가 둥글지 않게 나왔어요. 바로 위에서 다시 찍어 주세요."
}

@Composable
private fun Result(vm: GrindViewModel, w: Work, acts: GrindActs) {
    val s = w.stats; val m = vm.meta; var quit by rememberSaveable { mutableStateOf(false) }; var grind by rememberSaveable { mutableStateOf(false) }; var memo by rememberSaveable { mutableStateOf(false) }
    BackHandler(vm.sheet == null) { quit = true }
    val head = @Composable { StageHead(listOf(m.grinder, m.setting).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "입자 분석" }, listOfNotNull(w.r.method.title, if (w.r.method == Method.SHEET) pct(w.r.scale) else null, "입자 ${s.n}개").joinToString(" · "), { quit = true }) }
    val line = @Composable { Box(Modifier.fillMaxWidth().height(STAGE_LINE), Alignment.Center) { Text("원을 누르면 붙은 가루를 골라낼 수 있어요", color = pour.t2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    val disc = @Composable { m: Modifier -> Disc(w, m) { vm.show("zoom") } }
    val body = @Composable {
        Both(s)
        Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(coarseness(s.d50), color = pour.acc, style = MaterialTheme.typography.titleMedium); Text("가운데 크기(µm) · 굵기 이름은 부피 기준", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        }
        w.r.tips.take(3).forEach { t -> words(t, w).let { (a, b) -> Alert(a, b, if (t == Tip.CLUMPED) ({ vm.show("which") }) else null) }; Spacer(Modifier.height(8.dp)) }
        Pop({ vm.show("which", it) }) { Text("어떤 값이 맞나요?", Modifier.weight(1f), color = pour.acc, style = MaterialTheme.typography.titleSmall); Glyph(Ico.next, null, 18.dp, pour.sub) }
        Spacer(Modifier.height(16.dp)); GrindBar(s.d50); Spacer(Modifier.height(12.dp)); Three(s)
        Label("크기 분포 (µm)"); GrindCurve(remember(w) { listOf(w.d to s) }, listOf(pour.btn), Modifier.fillMaxWidth().height(150.dp))
        Label("저장할 내용")
        Setting("분쇄도", listOf(m.grinder, m.setting).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "적지 않음" }) { grind = true }
        Setting("원두", m.bean.ifEmpty { "적지 않음" }) { acts.bean() }
        Setting("메모", m.note.ifEmpty { "없음" }) { memo = true }
    }
    val low = @Composable { Two("다시 찍기", acts.shoot, "저장", vm::save, !vm.busy) }
    StageFrame(head, line, disc, {}, {}, { m, _ -> Column(m) { Column(Modifier.weight(1f).fillMaxWidth().scrolls()) { body() }; Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(10.dp)) { LineButton("다시 찍기", acts.shoot, Modifier.weight(1f), enabled = !vm.busy); MainButton("저장", vm::save, Modifier.weight(1f), enabled = !vm.busy) } } }) {
        if (maxWidth > maxHeight && maxWidth >= 560.dp) Row(Modifier.fillMaxSize().padding(horizontal = EDGE), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(.46f), Alignment.Center) { disc(Modifier.size(stageDial())) }
            Column(Modifier.weight(.54f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) { head(); line(); Column(Modifier.weight(1f).fillMaxWidth().scrolls()) { body() }; low() }
        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.padding(horizontal = EDGE), horizontalAlignment = Alignment.CenterHorizontally) { head(); line() }
            Stand { Spacer(Modifier.height(STAGE_GAP)); disc(Modifier.size(stageDial())); Spacer(Modifier.height(10.dp)); Page(Modifier.weight(1f)) { body() }; low() }
        }
    }
    if (quit) AskDialog("이 결과를 버릴까요?", "저장하지 않은 값과 사진이 없어져요.", "버리기", vm::leave) { quit = false }
    if (grind) GrindDialog(m.grinder, m.setting, grinders(emptyList()), listOf("적어 두면 다음에 이 그라인더의 분쇄도를 추천할 수 있어요."), null, { g, x -> vm.meta = m.copy(grinder = g.trim(), setting = x.trim()) }) { grind = false }
    if (memo) MemoDialog(m.note, { vm.meta = m.copy(note = it) }) { memo = false }
}
@Composable
private fun MemoDialog(first: String, onDone: (String) -> Unit, onClose: () -> Unit) {
    var v by rememberSaveable { mutableStateOf(first) }
    androidx.compose.material3.AlertDialog(onClose, containerColor = pour.card, title = { Text("메모", style = MaterialTheme.typography.titleMedium) }, text = { Field("", v, { v = it }, hint = "예: 버 청소한 뒤", max = 120) },
        confirmButton = { androidx.compose.material3.TextButton({ onDone(v.trim()); onClose() }) { Text("확인", color = pour.acc) } }, dismissButton = { androidx.compose.material3.TextButton(onClose) { Text("취소", color = pour.t2) } })
}

/** 저장한 뒤: 같은 분쇄도를 세 장까지 모으기 */
@Composable
private fun Done(vm: GrindViewModel, acts: GrindActs) {
    val l = vm.done; val odd = vm.odd; val end = { vm.leave(); vm.view = GrindView.RECORDS }
    Column(Modifier.onePage().fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(horizontal = EDGE)) { StageHead(l.last().title, "저장했어요", { end() }) }
        Page(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.Bottom) { Text("${l.size}", color = pour.txt, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.SemiBold); Text("/ 3장", Modifier.padding(bottom = 8.dp), color = pour.sub, style = MaterialTheme.typography.titleSmall) }
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp).clearAndSetSemantics {}, Arrangement.spacedBy(6.dp)) { repeat(3) { Box(Modifier.weight(1f).height(6.dp).background(if (it < l.size) pour.btn else pour.line, CircleShape)) } }
            l.forEachIndexed { i, g -> Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) { Text("${i + 1}번째 장", Modifier.weight(1f), color = if (odd?.first == i) pour.acc else pour.txt, style = MaterialTheme.typography.bodyMedium); Text("${um(g.stats.d50)}µm", color = if (odd?.first == i) pour.acc else pour.txt, style = num()) }; Rule() }
            Text(
                when { odd != null -> "${odd.first + 1}번째 장만 ${abs(odd.second).roundToInt()}% ${if (odd.second > 0) "크게" else "작게"} 나왔어요. 가루가 덜 섞였거나 초점이 달랐을 수 있어요. 빼고 합칠 수 있어요."; l.size >= 3 -> "세 장이 비슷하게 나왔어요. 합치면 입자가 많아져 결과가 덜 흔들려요. 원본 세 장도 남아요."
                    l.last().let { it.grinder.isEmpty() || it.setting.isEmpty() } -> "그라인더와 분쇄도를 적으면 같은 분쇄도의 사진을 모아 합칠 수 있어요."; else -> "가루를 다시 섞어 펴고 한 장 더 찍어요. 세 장을 모으면 더 정확해요. 여기서 끝내도 돼요." },
                Modifier.fillMaxWidth().padding(top = 14.dp), color = pour.t2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            if (odd != null) LineButton("세 장 다 합치기", { vm.join() }, Modifier.fillMaxWidth().padding(top = 14.dp))
        }
        if (l.size < 3) Two("끝내기", { end() }, "한 장 더 찍기", acts.shoot, !vm.busy) else Two("따로 두기", { end() }, if (odd != null) "빼고 합치기" else "하나로 합치기", { vm.join(odd?.first) })
    }
}

// ---------- 기록 ----------
@Composable
private fun Kept(vm: GrindViewModel, all: List<Grind>, records: List<Record>, acts: GrindActs) {
    if (all.isEmpty()) { Empty("아직 잰 기록이 없어요.\n측정에서 찍고 저장하면 여기에 모여요."); return }
    val gs = all.map { it.grinder }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }; val only = vm.only.takeIf { it in gs }.orEmpty(); val l = all.filter { only.isEmpty() || it.grinder.equals(only, true) }
    val two = twoUp(); var side by rememberSaveable { mutableStateOf("") }; val shown = if (two) l.find { it.id == side } ?: l.firstOrNull() else null
    val list = @Composable { Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (gs.size > 1) ChipRow(listOf("" to "모두") + gs.map { it to it }, only, { vm.only = it }, Modifier.padding(horizontal = EDGE).padding(bottom = 4.dp))
        HintList(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth(), PaddingValues(start = 8.dp, end = EDGE, bottom = 16.dp)) {
            items(l.size, { l[it].id }) { i -> val g = l[i]; val on = g.id in vm.picked
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).toggleable(on, role = Role.Checkbox) { vm.pick(g.id) }.semantics { contentDescription = "${g.title} 고르기" }, Alignment.Center) {
                        Box(Modifier.size(22.dp).background(if (on) pour.btn else pour.card, RoundedCornerShape(6.dp)).border(1.5.dp, if (on) pour.btn else pour.sub, RoundedCornerShape(6.dp)), Alignment.Center) { if (on) Glyph(Ico.check, null, 16.dp, pour.btnInk) }
                    }
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { if (two) side = g.id else vm.compare = listOf(g.id) }.heightIn(min = 66.dp).padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.title + if (g.merged > 1) " · ${g.merged}장 합침" else "", color = if (g.id == shown?.id) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOf(day(g.ts), g.beans).filter { it.isNotEmpty() }.joinToString(" · "), color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End) { Text(um(g.stats.d50), color = pour.txt, style = num()); Text("면적 ${um(g.stats.d50a)}", color = pour.sub, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM)) }
                    }
                }
                Rule()
            }
            item { Text("큰 숫자는 부피 기준 가운데 크기(µm)예요", Modifier.fillMaxWidth().padding(12.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center) }
        }
        val n = vm.picked.size; if (n > 0) MainButton(if (n > 1) "${n}개 비교" else "1개 보기", { vm.compare = all.filter { it.id in vm.picked }.map { it.id } }, Modifier.padding(horizontal = EDGE, vertical = 10.dp).widthIn(max = WIDE).fillMaxWidth())
    } }
    if (two) TwoPage(Modifier.fillMaxHeight(), { list() }) { if (shown != null) androidx.compose.runtime.key(shown.id) { Compare(vm, listOf(shown), records, acts, side = true) } } else list()
}

/** 하나 자세히 보기 또는 여러 개 겹쳐 비교 */
@Composable
private fun Compare(vm: GrindViewModel, l: List<Grind>, records: List<Record>, acts: GrindActs, /** 목록 옆 칸에 놓임 */ side: Boolean = false) {
    if (l.isEmpty()) return
    val col = listOf(pour.btn, pour.water, pour.green, pour.amber, pour.red); val one = l.singleOrNull(); var ask by rememberSaveable { mutableStateOf(false) }; var grind by rememberSaveable { mutableStateOf(false) }
    val two = !side && twoUp()
    val graph = @Composable {
            if (one != null) { Both(one.stats); Text(coarseness(one.stats.d50), Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), color = pour.acc, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center); Three(one.stats); Spacer(Modifier.height(14.dp)) }
            GrindCurve(remember(l) { l.map { it.d to it.stats } }, col, Modifier.fillMaxWidth().height(if (two) 300.dp else 190.dp))
            Text("세모는 가운데 크기 자리예요", Modifier.padding(top = 6.dp, bottom = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    }
    val facts = @Composable {
            if (one == null) {
                Cells(null, "", listOf("D10", "D50", "면적", "D90", "미분"), true)
                l.forEachIndexed { i, g -> Cells(col[i % col.size], g.title, g.stats.let { listOf(um(it.d10), um(it.d50), um(it.d50a), um(it.d90), "%.1f%%".format(Locale.US, it.fines)) }) }
                val (a, b) = l; val d = b.stats.d50 - a.stats.d50
                Text("${a.title}보다 ${b.title}의 가운데 크기가 " + if (abs(d) < 5) "거의 같아요." else "${um(abs(d))}µm ${if (d < 0) "고와요" else "굵어요"}.", Modifier.padding(top = 14.dp), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
            } else {
                Label("적은 내용")
                Setting("분쇄도", one.title) { grind = true }
                if (one.beans.isNotEmpty()) Facts2("원두", one.beans); if (one.note.isNotEmpty()) Facts2("메모", one.note)
                Facts2("입자", "${one.stats.n}개" + if (one.merged > 1) " · ${one.merged}장 합침" else ""); if (one.method.isNotEmpty()) Facts2("측정 방법", Method.entries.find { it.key == one.method }?.title ?: one.method)
                val brews = records.filter { r -> r.grindId == one.id || one.number != null && r.grinder?.trim().equals(one.grinder, true) && one.grinder.isNotEmpty() && num(r.setting) == one.number }
                if (brews.isNotEmpty()) { Label("이 분쇄도로 내린 추출"); brews.take(8).forEach { r -> Pop({ acts.record(r) }, Modifier.padding(vertical = 6.dp)) { Column(Modifier.weight(1f)) { Text(r.name, color = pour.txt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${day(r.date)} · ${amount(r)}", color = pour.sub, style = MaterialTheme.typography.bodySmall) }; Glyph(Ico.next, null, 18.dp, pour.sub) } } }
                LineButton("기록 지우기", { ask = true }, Modifier.fillMaxWidth().padding(top = 18.dp), color = pour.red)
            }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(horizontal = if (side) 0.dp else EDGE)) { StageHead(one?.title ?: "${l.size}개 비교", if (one != null) day(one.ts) else "µm · 곡선은 부피 기준", if (side) null else vm::leave, back = true) }
        if (side) Column(Modifier.weight(1f).fillMaxWidth().scrolls().padding(bottom = 14.dp)) { graph(); facts() }
        else if (two) TwoPage(Modifier.weight(1f), { Column(Modifier.fillMaxSize().scrolls()) { graph() } }) { Column(Modifier.weight(1f).fillMaxWidth().scrolls()) { facts() }; LineButton("다른 기록 고르기", vm::leave, Modifier.fillMaxWidth().padding(vertical = 10.dp)) }
        else Page(Modifier.weight(1f)) { graph(); facts() }
        if (!side && !two) LineButton("다른 기록 고르기", vm::leave, Modifier.padding(horizontal = EDGE, vertical = 10.dp).widthIn(max = WIDE).fillMaxWidth())
    }
    if (one != null && ask) AskDialog("이 기록을 지울까요?", if (one.merged > 1) "합친 기록만 지워지고 원본 ${one.merged}장은 다시 목록에 나와요." else "그라인더 추천에서도 빠져요.", "지우기", { vm.leave(); vm.delete(one) }) { ask = false }
    if (one != null && grind) GrindDialog(one.grinder, one.setting, grinders(records), emptyList(), null, { g, s -> vm.edit(one) { it.grind(g, s) } }) { grind = false }
}
@Composable
private fun Facts2(k: String, v: String) { Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text(k, Modifier.width(72.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)), color = pour.sub, style = MaterialTheme.typography.bodySmall); Text(v, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyMedium) }; Rule() }
@Composable
private fun Cells(dot: Color?, name: String, l: List<String>, head: Boolean = false) = Column {
    if (name.isNotEmpty()) Row(Modifier.padding(top = 9.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { if (dot != null) Box(Modifier.size(10.dp).background(dot, CircleShape)); Text(name, color = pour.txt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    com.keendult.pour.test.Capped(com.keendult.pour.test.tight(230)) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) { l.forEach { Text(it, Modifier.weight(1f), color = if (head) pour.sub else pour.txt, style = (if (head) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium).copy(fontFeatureSettings = TNUM), textAlign = TextAlign.Center, maxLines = 1) } }
    }
    Rule()
}

// ---------- 그라인더 ----------
@Composable
private fun Mill(vm: GrindViewModel, records: List<Record>, others: @Composable (String?, Double) -> Unit) {
    val gs = Measured.shown.filter { it.grinder.isNotEmpty() && it.number != null }.map { it.grinder }.distinctBy { it.lowercase() }
    if (gs.isEmpty()) { Page(Modifier.fillMaxSize()) { Empty("아직 잰 그라인더가 없어요.\n그라인더와 분쇄도를 적어 저장하면\n원하는 크기의 분쇄도를 알려 줘요.", Modifier.fillMaxWidth().heightIn(min = 220.dp)); others(null, vm.target.toDouble()) }; return }
    val g = vm.mill?.takeIf { it in gs } ?: gs[0]; val k = remember(g, Measured.all) { Calib(records, g) }; val t = vm.target.toDouble(); val at = k.set(t)?.takeIf { it > 0 }; val inside = k.pts.size > 1 && t in k.pts.minOf { it.second }..k.pts.maxOf { it.second }
    val two = twoUp()
    val pickSize = @Composable {
        if (gs.size > 1) ChipRow(gs.map { it to it }, g, { vm.mill = it }, Modifier.padding(bottom = 8.dp))
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text(at?.let(::setText) ?: "-", color = pour.txt, style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = TNUM), fontWeight = FontWeight.SemiBold); if (at != null) Text("번쯤", Modifier.padding(bottom = 8.dp), color = pour.sub, style = MaterialTheme.typography.titleSmall) }
            Text("$g · ${um(t)}µm", color = pour.acc, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center); Text("${coarseness(t)} · 부피 기준", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Text("맞추고 싶은 크기", Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall); Stepper(um(t), "크기", { vm.aim(vm.target - 50) }, { vm.aim(vm.target + 50) }, Modifier.width(180.dp), card = true) }
    }
    val graph = @Composable {
        MillGraph(k.pts, t, at, Modifier.fillMaxWidth().padding(top = 8.dp).height(if (two) 300.dp else 200.dp))
    }
    val about = @Composable {
        Text(if (k.pts.size < 2) "한 가지 분쇄도만 쟀어요. 다른 분쇄도로 한 번 더 재면 숫자를 알려 줄 수 있어요." else if (at == null) "잰 값이 서로 비슷해서 숫자를 구하지 못했어요." else if (!inside) "잰 적 없는 범위라 대략이에요. 한 번 재면 정확해져요." else "잰 분쇄도 ${k.pts.size}가지 사이를 이어서 구했어요.", Modifier.padding(top = 12.dp), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
        Text("이 숫자는 레시피 준비와 커핑의 분쇄도 추천에도 쓰여요.", Modifier.padding(top = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    }
    if (two) TwoPage(Modifier.fillMaxHeight(), { Column(Modifier.fillMaxSize().scrolls().padding(bottom = 14.dp)) { pickSize(); about() } }) { Column(Modifier.fillMaxSize().scrolls().padding(bottom = 14.dp)) { graph(); others(g, t) } }
    else Page(Modifier.fillMaxSize()) { pickSize(); graph(); about(); others(g, t) }
}

// ---------- 떠오르는 창 ----------
@Composable
fun GrindPanels(vm: GrindViewModel, acts: GrindActs) {
    val kept = remember { arrayOfNulls<String>(1) }; vm.sheet?.let { kept[0] = it }; val k = kept[0] ?: return; val w = vm.work
    val title = when (k) { "zoom" -> "붙은 가루 골라내기"; "which" -> "어떤 값이 맞나요?"; "way" -> "측정 방법"; "cal" -> "인쇄 크기"; "sheet" -> "시트 받기"; else -> "정확하게 찍는 법" }
    PopPanel(vm.sheet != null, vm.from, title, if (k == "zoom" && w != null) "${w.stats.n}개" else "", vm::close, inset = true) {
        Column(Modifier.weight(1f, fill = false).scrolls().padding(horizontal = 18.dp, vertical = 14.dp)) {
            when (k) {
                "zoom" -> if (w != null) Zoom(vm, w)
                "which" -> if (w != null) Which(w) { vm.show("zoom") }
                "way" -> Method.entries.forEach { m -> Column(Modifier.fillMaxWidth().selectable(vm.method == m, role = Role.RadioButton) { vm.by(m); vm.close() }.padding(vertical = 12.dp)) { Text(m.title, color = if (vm.method == m) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall); Text(if (m == Method.SHEET) "A4에 뽑은 종이" else "지름 104mm", color = pour.sub, style = MaterialTheme.typography.bodySmall) } }
                "cal" -> { vm.print?.let { Facts2("등록한 크기", "${pct(it.scale)} · ${date(it.ts)}") }; Pop({ vm.close(); acts.shoot() }) { Text("카드로 다시 등록", Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall); Glyph(Ico.next, null, 18.dp, pour.sub) }; Pop({ vm.show("sheet") }) { Text("시트 PDF 받기", Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall); Glyph(Ico.next, null, 18.dp, pour.sub) }; Note("종이를 새로 뽑았으면 카드 자리에 카드를 놓고 시트 전체를 다시 한 번 찍어요.") }
                "sheet" -> { Text("A4 용지에 실제 크기(100%)로 인쇄해 주세요. '페이지에 맞춤'으로 뽑으면 작아져요.", color = pour.t2, style = MaterialTheme.typography.bodyMedium); MainButton("PDF 파일로 저장", acts.saveSheet, Modifier.fillMaxWidth().padding(top = 14.dp)); LineButton("프린터 앱이나 PC로 보내기", acts.shareSheet, Modifier.fillMaxWidth().padding(top = 8.dp)) }
                else -> listOf("위에서 똑바로" to "기울면 가까운 쪽이 크게 찍히고 먼 쪽은 흐려져요", "1배나 2배로" to "광각(0.5배)은 가장자리가 휘어요", "그림자 없이" to "창가처럼 옆에서 오는 빛이 좋아요", "얇게 펴기" to "가루가 붙으면 한 덩어리로 읽혀요", "원본 사진으로" to "화면 갈무리나 메신저로 받은 사진은 작아져 있어요").forEach { (a, b) -> Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) { Text(a, color = pour.txt, style = MaterialTheme.typography.titleSmall); Text(b, color = pour.sub, style = MaterialTheme.typography.bodySmall) }; Rule() }
            }
        }
        if (k != "sheet" && !(k == "zoom" && flat())) MainButton("확인", vm::close, Modifier.fillMaxWidth().padding(14.dp))
    }
}

@Composable
private fun Which(w: Work, onZoom: () -> Unit) = Column {
    val s = w.stats; val m = maxOf(s.d50, s.d50a)
    Text("둘 다 맞아요. 재는 기준이 다를 뿐이에요.", color = pour.txt, style = MaterialTheme.typography.titleSmall)
    for ((t, v, x) in listOf(Triple("부피 기준", s.d50, "굵은 가루가 더 크게 반영돼요"), Triple("면적 기준", s.d50a, "DiFluid 옴니와 비교할 때 봐요"))) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 5.dp)) { Text(t, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyMedium); Text("${um(v)}µm", color = pour.txt, style = num()) }
        Box(Modifier.fillMaxWidth().height(8.dp).background(pour.line, CircleShape)) { Box(Modifier.fillMaxWidth((v / m).toFloat()).fillMaxHeight().background(if (t == "부피 기준") pour.btn else pour.sub, CircleShape)) }
        Text(x, Modifier.padding(top = 3.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    }
    Note("분석 기계와 앱마다 기준이 달라서 같은 가루도 숫자가 다르게 나와요.")
    Text("나에게 맞는 값을 찾아요", Modifier.padding(top = 18.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall); Note("숫자를 남과 똑같이 맞추지 않아도 돼요. 맛있게 내린 날의 값을 저장해 두고, 다음에도 같은 방법으로 찍어 그 값에 맞춰 보세요.")
    Text("가루가 붙으면 크게 나와요", Modifier.padding(top = 18.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall)
    if (Tip.CLUMPED in w.r.tips) Text("이 사진은 많이 붙어 있어요.", Modifier.padding(top = 8.dp), color = pour.acc, style = MaterialTheme.typography.titleSmall)
    Note("붙은 가루는 한 알로 읽혀요. 서로 떨어지게 얇게 펴서 찍고, 그래도 붙은 것은 사진에서 눌러 빼세요.")
    LineButton("붙은 가루 골라내기", onZoom, Modifier.fillMaxWidth().padding(top = 12.dp))
}

/** 세로가 낮은 화면(폰 가로) */
@Composable private fun flat() = with(LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp

/** 두 손가락으로 키우고, 눌러서 빼거나 넣음 */
@Composable
private fun Zoom(vm: GrindViewModel, w: Work) {
    var z by rememberSaveable { mutableFloatStateOf(2.5f) }; var cx by rememberSaveable { mutableFloatStateOf(.5f) }; var cy by rememberSaveable { mutableFloatStateOf(.5f) }
    fun keep() { z = z.coerceIn(1f, 12f); val h = .5f / z; cx = cx.coerceIn(h, 1 - h); cy = cy.coerceIn(h, 1 - h) }
    val c = w.r.circle; val x0 = c.cx - c.r; val y0 = c.cy - c.r; val span = c.r * 2; val now by rememberUpdatedState(w)
    val tall = with(LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() }
    val photo = @Composable { BoxWithConstraints(Modifier, Alignment.Center) {
        val side = minOf(maxWidth, if (flat()) (tall - 230.dp).coerceAtLeast(150.dp) else tall * .5f)
        Canvas(Modifier.size(side).clip(RoundedCornerShape(14.dp)).background(pour.line).semantics { contentDescription = "크게 본 가루 사진" }
            .pointerInput(Unit) { detectTransformGestures { at, pan, zoom, _ ->
                val fx = cx + (at.x / size.width - .5f) / z; val fy = cy + (at.y / size.height - .5f) / z; z = (z * zoom).coerceIn(1f, 12f)
                cx = fx - (at.x / size.width - .5f) / z - pan.x / size.width / z; cy = fy - (at.y / size.height - .5f) / z - pan.y / size.height / z; keep()
            } }
            .pointerInput(Unit) { detectTapGestures { p -> val r = now.r.circle; vm.tap(r.cx - r.r + (cx + (p.x / size.width - .5f) / z) * r.r * 2, r.cy - r.r + (cy + (p.y / size.height - .5f) / z) * r.r * 2, 14.dp.toPx() / size.width / z * r.r * 2) } }) {
            val s = span / z; val sx = (x0 + cx * span - s / 2).roundToInt().coerceAtLeast(0); val sy = (y0 + cy * span - s / 2).roundToInt().coerceAtLeast(0)
            drawImage(w.image, IntOffset(sx, sy), IntSize(s.toInt().coerceIn(1, w.r.w - sx), s.toInt().coerceIn(1, w.r.h - sy)), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Low)
        }
    } }
    val rest = @Composable {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { LineButton("작게 보기", { z /= 1.6f; keep() }, Modifier.weight(1f), enabled = z > 1f); LineButton("크게 보기", { z *= 1.6f; keep() }, Modifier.weight(1f), enabled = z < 12f) }
    val out = w.r.found.grains.indices.count { !w.r.found.grains[it].edge && w.out(it) }
    Note("주황은 계산에서 뺀 가루예요 (지금 ${out}개). 붙어 있는 가루를 누르면 빠지고, 다시 누르면 들어가요. 두 손가락으로 키우고 옮길 수 있어요.")
    Text("부피 ${um(w.stats.d50)} · 면적 ${um(w.stats.d50a)}µm", Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = pour.acc, style = num())
    }
    // 가로로 누운 폰에서는 사진 옆에 버튼을 두어 스크롤 없이 같이 보이게
    if (flat()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { photo(); Column(Modifier.weight(1f)) { rest() } }
    else Column(horizontalAlignment = Alignment.CenterHorizontally) { photo(); Column { rest() } }
}
