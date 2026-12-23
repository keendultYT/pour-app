package com.keendult.pour.test.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.*
import com.keendult.pour.test.R
import com.keendult.pour.test.data.*
import com.keendult.pour.test.scale.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

private val WIDE = 640.dp

// ---------- 같이 쓰는 줄 (연습 화면도 씀) ----------
@Composable internal fun Thin() = Box(Modifier.fillMaxWidth().height(1.dp).background(pour.line))
/** 누르면 그 자리에서 창이 커지는 줄 */
@Composable
internal fun PopLine(f: (Rect?) -> Unit, last: Boolean = false, content: @Composable RowScope.() -> Unit) {
    var at by remember { mutableStateOf<Rect?>(null) }
    Column(Modifier.onGloballyPositioned { at = it.boundsInWindow() }) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { f(at) }.heightIn(min = 52.dp).padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically, content)
        if (!last) Thin()
    }
}
@Composable internal fun GoLine(s: String, last: Boolean = false, f: (Rect?) -> Unit) = PopLine(f, last) { Text(s, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall); Glyph(Ico.next, null, 18.dp, pour.sub) }
@Composable
internal fun Pair2(k: String, v: String, last: Boolean = false) = Column {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(k, Modifier.width(84.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
        Text(v, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM))
    }
    if (!last) Thin()
}
@Composable internal fun Head(s: String) = Text(s, Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() }, color = pour.sub, style = MaterialTheme.typography.labelLarge)
@Composable internal fun Words(s: String, modifier: Modifier = Modifier) = Text(s, modifier, color = pour.t2, style = MaterialTheme.typography.bodyMedium)
@Composable
internal fun Sheet2(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().scrolls().padding(horizontal = EDGE).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = WIDE).fillMaxWidth(), content = content) }
@Composable
internal fun Foot(content: @Composable RowScope.() -> Unit) = Box(Modifier.fillMaxWidth(), Alignment.Center) { Row(Modifier.padding(horizontal = EDGE, vertical = 10.dp).widthIn(max = WIDE).fillMaxWidth(), Arrangement.spacedBy(10.dp), content = content) }
/** 화면을 덮는 바탕 */
@Composable
internal fun Cover(/** 접힌 줄을 스스로 피하면 false */ page: Boolean = true, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().background(pour.bg).windowInsetsPadding(WindowInsets.safeDrawing).then(if (page) Modifier.onePage() else Modifier), content = content)
/** 창 안의 설명과 버튼 */
@Composable
internal fun ColumnScope.PanelBody(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.weight(1f, fill = false).scrolls().padding(horizontal = 18.dp, vertical = 12.dp), content = content)
@Composable internal fun PanelFoot(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp), content = content)
/** 고르거나 보기만 하는 맛 */
@Composable
internal fun Taste(w: String, fl: Flavors?, on: Boolean = false, onClick: (() -> Unit)? = null) {
    val c = fl?.color(w)?.let { Color(it) } ?: pour.well; val ink = if (fl?.color(w) == null) pour.txt else if (c.luminance() > .3f) Color(0xFF1A1A1A) else Color.White
    val b = BorderStroke(if (on) 2.5.dp else 1.dp, if (on) pour.acc else pour.line)
    val text = @Composable { Text(w, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge) }
    if (onClick == null) Surface(shape = CircleShape, color = c, contentColor = ink, border = b) { text() } else Surface(onClick, Modifier.semantics { selected = on }, shape = CircleShape, color = c, contentColor = ink, border = b) { text() }
}
@Composable private fun num() = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM)
private fun mmss(t: Double) = t.toInt().let { "%d:%02d".format(it / 60, it % 60) }
private fun ago(ms: Long): String { val f = SimpleDateFormat("yyyyMMdd", Locale.KOREAN); val now = System.currentTimeMillis()
    return when (f.format(Date(ms))) { f.format(Date(now)) -> "오늘 " + SimpleDateFormat("H:mm", Locale.KOREAN).format(Date(ms)); f.format(Date(now - 86_400_000)) -> "어제"; else -> SimpleDateFormat("M월 d일", Locale.KOREAN).format(Date(ms)) } }

// ---------- 커뮤니티 탭 ----------
@Composable
fun CommunityTab(vm: CommunityViewModel, recipe: Recipe?, count: Int, onPart: (Int) -> Unit, records: List<Record> = emptyList(), book: List<Recipe> = emptyList(), fl: Flavors? = null, onCook: (Recipe) -> Unit) = Column(Modifier.fillMaxSize().background(pour.bg)) {
    BookBar(2, count, onPart)
    LaunchedEffect(Unit) { vm.refresh() }
    val w = vm.week; val ranks = remember(w, vm.me) { vm.seenBy(w?.ranks.orEmpty()) }; val free = remember(w, vm.me) { vm.seenBy(w?.free.orEmpty()) }; val my = remember(w, vm.me) { vm.my }
    val two = twoUp(); var side by rememberSaveable { mutableStateOf("") }
    val shown = if (!two || w == null || vm.failed) null else (when (vm.tab) { "rank" -> if (w.recipe == null) emptyList() else ranks; "free" -> free; else -> my }).let { l -> l.find { it.id == side } ?: l.firstOrNull() }
    fun open(e: Entry) { if (two) side = e.id else vm.open(e) }
    val list = @Composable {
    HintList(Modifier.fillMaxSize(), contentPadding = PaddingValues(if (two) 0.dp else EDGE, 4.dp, if (two) 0.dp else EDGE, 20.dp)) {
        fun line(key: String, f: @Composable () -> Unit) = item(key) { Box(Modifier.fillMaxWidth().animateItem(), Alignment.Center) { Box(Modifier.widthIn(max = WIDE).fillMaxWidth()) { f() } } }
        if (w != null) line("challenge") { ChallengeCard(vm, w, recipe, onCook) }
        if (vm.failed) { line("off") { Quiet("커뮤니티를 불러오지 못했어요", "인터넷 연결을 확인해 주세요.\n내리기와 기록은 인터넷 없이도 돼요.") { LineButton("다시 불러오기", { vm.refresh(true) }, enabled = !vm.busy) } }; return@HintList }
        if (w == null || vm.busy && w.entries.isEmpty()) { line("wait") { Box(Modifier.fillMaxWidth().height(180.dp).semantics { contentDescription = "불러오는 중" }, Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), pour.acc, 3.dp) } }; return@HintList }
        line("chips") { ChipRow(listOf("rank" to "순위", "free" to "자유 기록", "mine" to "내 기록"), vm.tab, { vm.tab = it }, Modifier.padding(top = 14.dp, bottom = 4.dp)) }
        when (vm.tab) {
            "rank" -> if (w.recipe == null) line("late") { Quiet("", "이번 주 레시피가 정해지면 순위가 시작돼요.\n그동안 올린 기록은 자유 기록에 모여요.") } else {
                if (ranks.isEmpty()) line("none") { Quiet("", "아직 순위에 오른 기록이 없어요.\n첫 번째로 올려 보세요.") }
                ranks.forEach { e -> line(e.id) { EntryRow(vm, e, vm.rankOf(e), e.id == shown?.id, ::open) } }
                line("foot") { Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(6.dp)) { w.winner?.takeIf { it.who !in vm.me.hidden }?.let { Words("지난주 1위는 ${it.who}, ${it.score}점이에요.") }; Words("저울로 잰 이번 주 레시피만 순위에 들어가요. 매주 월요일 0시에 새로 시작해요.") } }
            }
            "free" -> { if (free.isEmpty()) line("none") { Quiet("", "이번 주에 올라온 자유 기록이 아직 없어요.") }; free.forEach { e -> line(e.id) { EntryRow(vm, e, null, e.id == shown?.id, ::open) } } }
            else -> {
                if (my.isEmpty()) line("none") { Quiet("", "아직 올린 기록이 없어요.\n추출을 마친 뒤 결과 화면에서 등록할 수 있어요.") }
                my.forEach { e -> line(e.id) { EntryRow(vm, e, null, e.id == shown?.id, ::open) } }
                if (vm.me.fixed) line("name") { Pair2("내 이름", vm.me.who) }
                line("restore") { GoLine("예전 이름으로 기록 되찾기", vm.me.hidden.isEmpty()) { vm.show(CmSheet.RESTORE, it) } }
                if (vm.me.hidden.isNotEmpty()) line("hidden") { GoLine("숨긴 사람 ${vm.me.hidden.size}명 다시 보기", true) { vm.unhide() } }
                if (my.isNotEmpty()) line("foot") { Words("이번 주에 ${my.size}개 올렸어요. 한 주에 10개까지 올릴 수 있어요.", Modifier.padding(top = 14.dp)) }
            }
        }
    }
    }
    if (shown != null) TwoPage(Modifier.weight(1f), { list() }) { androidx.compose.runtime.key(shown.id) { One(vm, shown, records, book, fl, side = true) } } else Box(Modifier.weight(1f)) { list() }
}

@Composable
private fun Quiet(title: String, text: String, end: @Composable () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    if (title.isNotEmpty()) Text(title, color = pour.txt, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    Text(text, color = pour.t2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center); end()
}

@Composable
private fun ChallengeCard(vm: CommunityViewModel, w: Week, r: Recipe?, onCook: (Recipe) -> Unit) = Surface(Modifier.fillMaxWidth(), RoundedCornerShape(14.dp), pour.card, pour.txt, border = BorderStroke(1.5.dp, pour.acc)) {
    Column(Modifier.padding(16.dp, 14.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("이번 주 챌린지", color = pour.acc, style = MaterialTheme.typography.labelLarge); if (w.recipe != null) Text(w.left(System.currentTimeMillis()), color = pour.acc, style = MaterialTheme.typography.labelLarge) }
        Text(if (w.recipe == null) "레시피를 고르고 있어요" else w.recipe + (r?.takeIf { !Regex("\\d+g$").containsMatchIn(w.recipe) }?.let { " · ${it.dose.n()}g" } ?: ""), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleLarge)
        if (w.recipe == null) return@Column
        if (w.note.isNotEmpty()) Words(w.note, Modifier.padding(top = 4.dp))
        val me = vm.best
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(if (me != null) "내 최고 ${me.score}점\n지금 ${vm.rankOf(me)}위" else "저울로 내려서 등록하면\n순위에 들어가요", Modifier.weight(1f), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
            if (r != null) MainButton("내리기", { onCook(r) }) else Text("레시피북에서\n찾지 못했어요", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun EntryRow(vm: CommunityViewModel, e: Entry, rank: Int?, on: Boolean = false, onOpen: (Entry) -> Unit = vm::open) = Column(Modifier.background(if (vm.mine(e)) pour.acc.copy(alpha = .08f) else Color.Transparent)) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { onOpen(e) }.heightIn(min = 60.dp).padding(vertical = 9.dp, horizontal = if (vm.mine(e)) 6.dp else 0.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        if (rank != null) Text("$rank", Modifier.widthIn(min = 22.dp), color = if (rank == 1) pour.acc else pour.txt, style = num(), textAlign = TextAlign.Center)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(if (vm.mine(e)) "나 · ${e.nick}" else e.who, color = if (on) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text((if (rank != null) listOf(mmss(e.t), e.bean.ifEmpty { ago(e.at) }, e.grind) else listOf(e.name, mmss(e.t), e.bean.ifEmpty { ago(e.at) })).filter { it.isNotEmpty() }.joinToString(" · "), color = pour.sub, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (rank == null && e.samples.size > 2) Spark(e.samples, Modifier.size(56.dp, 30.dp))
        e.score?.let { Row(verticalAlignment = Alignment.Bottom) { Text("$it", Modifier.alignByBaseline(), color = pour.txt, style = num()); Text("점", Modifier.alignByBaseline().padding(start = 1.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall) } }
    }
    Thin()
}

// ---------- 화면을 덮는 단계 ----------
class CmActs(val follow: (Entry) -> Unit = {}, val say: (String) -> Unit = {}, val note: (Record) -> Unit = {})

@Composable
fun CommunityScreens(vm: CommunityViewModel, records: List<Record>, beans: List<Bean>, book: List<Recipe>, fl: Flavors?) {
    val s = vm.step ?: return
    BackHandler { vm.back() }
    Cover {
        when (s) {
            is CmStep.One -> One(vm, s.e, records, book, fl)
            is CmStep.Name -> NameStep(vm)
            is CmStep.Up -> records.find { it.id == s.record }?.let { r -> UpStep(vm, r, ShareInfo(r, beans.find { it.id == r.beanId }, book.find { it.name == r.name }?.dripperText.orEmpty())) } ?: LaunchedEffect(Unit) { vm.back() }
            is CmStep.Done -> DoneStep(vm, s)
        }
    }
    if (vm.busy && s !is CmStep.One) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .4f)).clickable(enabled = false) {}, Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp), pour.btn, 3.dp) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.One(vm: CommunityViewModel, e: Entry, records: List<Record>, book: List<Recipe>, fl: Flavors?, /** 목록 옆 칸에 놓임 */ side: Boolean = false) {
    val mine = vm.mine(e) || vm.canTake(e)
    Box(Modifier.padding(horizontal = EDGE)) { StageHead(if (mine) "나 · ${e.nick}" else e.who, listOf(e.name, ago(e.at)).joinToString(" · "), if (side) null else vm::back, true) {
        var at by remember { mutableStateOf<Rect?>(null) }
        IconButton({ vm.show(CmSheet.MORE, at, e) }, Modifier.offset(x = 10.dp).onGloballyPositioned { at = it.boundsInWindow() }) { Glyph(Ico.more, "더 보기", tint = pour.txt) }
    } }
    Sheet2(Modifier.weight(1f)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
            listOfNotNull(e.score?.let { "점수" to "$it" }, "시간" to mmss(e.t), "원두 → 물" to "${e.dose.n()} → ${Math.round(e.w)}").forEach { (k, v) -> Column(Modifier.weight(1f)) { Text(k, color = pour.sub, style = MaterialTheme.typography.bodySmall); Text(v, color = pour.txt, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TNUM)) } }
        }
        val my = remember(e.id, records) { if (mine) null else records.filter { it.name == e.name && it.samples.size > 2 && !it.demo && it.shared?.id != e.id }.maxByOrNull { it.score ?: 0 } }
        var at by remember(e.id) { mutableStateOf<Double?>(null) }; val s = remember(e.id) { monotone(smooth(e.samples)) }
        if (s.size > 2) {
            Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                val t = at; val st = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TNUM)
                if (t == null) Text("그래프를 옆으로 끌어 보세요", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                else listOf("시간 ${mmss(t)}", "부은 물 ${Math.round(weightAt(s, t))}g", "유량 ${max(0.0, (weightAt(s, t + .75) - weightAt(s, t - .75)) / 1.5).g()}g/s").forEach { Text(it, color = pour.txt, style = st) }
            }
            Curve(e.samples, Modifier.fillMaxWidth().height(220.dp).semantics { contentDescription = "추출 그래프" }, ghost = my?.takeIf { vm.mix }?.ghost(), at = at) { at = it }
        } else Words("이 기록에는 그래프가 없어요.", Modifier.padding(vertical = 10.dp))
        if (my != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).toggleable(vm.mix, role = Role.Switch) { vm.mix = it }.heightIn(min = 52.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("내 기록과 겹쳐 보기", color = pour.txt, style = MaterialTheme.typography.titleSmall); Text("점선이 나" + (my.score?.let { " · ${it}점" } ?: ""), color = pour.sub, style = MaterialTheme.typography.bodySmall) }; Knob(vm.mix)
        }
        Head("원두와 추출")
        val l = listOf("원두" to e.bean, "로스터리" to e.roaster, "산지" to listOf(e.origin, e.process).filter { it.isNotEmpty() }.joinToString(" · "), "노트" to e.rnotes, "분쇄도" to e.grind, "물 온도" to (e.temp?.let { "${it.n()}℃" } ?: ""), "드리퍼" to e.dripper, "물" to e.water).filter { it.second.isNotEmpty() }
        if (l.isEmpty()) Words("적어서 올린 내용이 없어요.", Modifier.padding(top = 6.dp)) else l.forEachIndexed { i, (k, v) -> Pair2(k, v, i == l.lastIndex) }
        if (e.flavors.isNotEmpty() || e.memo.isNotEmpty()) {
            Head("맛 노트")
            if (e.flavors.isNotEmpty()) FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { e.flavors.forEach { Taste(it, fl) } }
            if (e.memo.isNotEmpty()) Words(e.memo, Modifier.padding(top = 8.dp))
        }
    }
    Foot {
        var a by remember { mutableStateOf<Rect?>(null) }; var b by remember { mutableStateOf<Rect?>(null) }
        val m1 = Modifier.weight(1f).onGloballyPositioned { a = it.boundsInWindow() }; val m2 = Modifier.weight(1f).onGloballyPositioned { b = it.boundsInWindow() }
        if (mine) { if (vm.canTake(e)) LineButton("커뮤니티에서 내리기", { vm.show(CmSheet.DOWN, a, e) }, m1); MainButton("결과 공유하기", { vm.show(CmSheet.LINK, b, e) }, m2) }
        else { LineButton("공유하기", { vm.show(CmSheet.LINK, a, e) }, m1); MainButton("따라 내리기", { vm.loadGrinds(); vm.show(CmSheet.FOLLOW, b, e) }, m2, e.samples.size > 2) }
    }
}
@Composable
private fun ColumnScope.NameStep(vm: CommunityViewModel) {
    Box(Modifier.padding(horizontal = EDGE)) { StageHead("처음 등록하기", "한 번만 정해요", vm::back) }
    Sheet2(Modifier.weight(1f)) {
        Text("어떤 이름으로 보일까요?", Modifier.padding(top = 8.dp), color = pour.txt, style = MaterialTheme.typography.titleLarge)
        Words("진짜 이름은 쓰지 않는 게 좋아요. 한 번 등록하면 바꿀 수 없어요.", Modifier.padding(top = 4.dp, bottom = 12.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp), Alignment.CenterStart) { Text(vm.nick, color = pour.txt, style = MaterialTheme.typography.titleMedium) }
            LineButton("다른 이름", vm::another)
        }
        Words("다른 사람에게는 ${vm.nick}#${vm.shownTag}으로 보여요. 이름과 숫자를 기억해 두면 새 폰에서도 기록을 되찾아요.", Modifier.padding(top = 8.dp))
        GoLine("전에 쓰던 이름이 있어요", true) { vm.show(CmSheet.RESTORE, it) }
        Head("같이 지킬 것")
        listOf("내가 내린 기록만 올려요.", "욕설, 광고, 남의 개인정보는 적지 않아요.", "신고된 글은 운영자가 보고 지울 수 있어요.").forEachIndexed { i, t ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(26.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)).background(pour.txt, CircleShape), Alignment.Center) { Text("${i + 1}", color = pour.bg, style = MaterialTheme.typography.labelLarge) }; Text(t, color = pour.txt, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    Foot { MainButton("약속하고 계속", vm::named, Modifier.weight(1f)) }
}

@Composable
private fun ColumnScope.UpStep(vm: CommunityViewModel, r: Record, info: ShareInfo) {
    var note by rememberSaveable { mutableStateOf(false) }; val hot = vm.week?.recipe == r.name
    Box(Modifier.padding(horizontal = EDGE)) { StageHead("커뮤니티 기록 등록", "${r.name} · ${mmss(r.seconds)}", vm::back) }
    Sheet2(Modifier.weight(1f)) {
        Head("어디에 보일까요?")
        listOf(Triple(true, "커뮤니티에 등록", if (hot) "누구나 봐요. 이번 주 챌린지라 순위에도 들어가요." else "누구나 봐요. 자유 기록에 모여요."), Triple(false, "주소로만 공유하기", "목록과 순위에는 안 나와요. 주소를 받은 사람만 열어요.")).forEach { (k, a, b) ->
            val on = vm.listed == k; val sh = RoundedCornerShape(12.dp)
            Surface(Modifier.fillMaxWidth().padding(top = 8.dp).clip(sh).selectable(on, role = Role.RadioButton) { vm.listed = k }, sh, if (on) pour.acc.copy(alpha = .1f) else pour.card, pour.txt, border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line)) {
                Column(Modifier.padding(14.dp, 12.dp)) { Text(a, color = if (on) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall); Text(b, color = pour.t2, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Head("늘 올라가는 것"); Words("${if (vm.me.fixed) vm.me.nick else vm.nick}#${vm.shownTag}, 레시피, 시간, 물 양, 점수, 그래프", Modifier.padding(top = 2.dp))
        Head("같이 올릴 것")
        if (info.beanText.isNotEmpty()) { Way("원두", info.beanText, vm.withBean) { vm.withBean = it }; Thin() }
        if (info.brewText.isNotEmpty()) { Way("추출 조건", info.brewText, vm.withBrew) { vm.withBrew = it }; Thin() }
        PopLine({ note = true }) { Column(Modifier.weight(1f)) { Text("맛 노트", color = pour.txt, style = MaterialTheme.typography.titleSmall); Text((r.flavors + listOfNotNull(r.memo)).joinToString(" · ").ifEmpty { "적지 않음" }, color = pour.sub, style = MaterialTheme.typography.bodySmall) }; Glyph(Ico.next, null, 18.dp, pour.sub) }
        Words("폰 정보나 연락처는 올라가지 않아요. 언제든 내릴 수 있어요.", Modifier.padding(top = 12.dp))
        if (BETA) Words("시험 앱에서 올린 기록은 시험용 자리에 따로 모여요.", Modifier.padding(top = 4.dp))
    }
    Foot { MainButton(if (vm.listed) "등록하기" else "주소 만들기", { vm.send(r, info) }, Modifier.weight(1f), !vm.busy) }
    if (note) NoteDialog(r.flavors, r.memo.orEmpty(), vm.flavors, { f, m -> vm.note(r, f, m) }) { note = false }
}
@Composable
private fun Way(a: String, b: String, on: Boolean, f: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).toggleable(on, role = Role.Switch, onValueChange = f).heightIn(min = 52.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(a, color = pour.txt, style = MaterialTheme.typography.titleSmall); Text(b, color = pour.sub, style = MaterialTheme.typography.bodySmall) }; Knob(on)
}

@Composable
private fun ColumnScope.DoneStep(vm: CommunityViewModel, s: CmStep.Done) {
    Box(Modifier.padding(horizontal = EDGE)) { StageHead("등록했어요", s.e.name, vm::close) }
    val ranks = vm.week?.ranks.orEmpty(); val top = ranks.firstOrNull()
    Sheet2(Modifier.weight(1f)) {
        Column(Modifier.fillMaxWidth().padding(top = 36.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            if (s.rank != null) {
                Text("이번 주 순위", color = pour.sub, style = MaterialTheme.typography.bodyMedium); Text("${s.rank}위", color = pour.txt, style = MaterialTheme.typography.displayMedium); Text("${s.e.score}점", color = pour.acc, style = MaterialTheme.typography.titleMedium)
                val up = ranks.getOrNull(s.rank - 2); val best = vm.best?.score
                Text(if (best != null && s.e.score != null && best > s.e.score) "순위에는 내 최고 점수 ${best}점이 들어가 있어요." else if (up == null) "지금 가장 높은 점수예요." else ((up.score!! - (s.e.score ?: 0)).let { if (it > 0) "${s.rank - 1}위와는 ${it}점 차이예요." else "${s.rank - 1}위와 점수가 같아요. 먼저 올린 사람이 앞이에요." }) + "\n1위 그래프를 따라 내려 볼 수도 있어요.", Modifier.padding(top = 10.dp), color = pour.t2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            } else {
                Text("자유 기록에 올라갔어요", color = pour.txt, style = MaterialTheme.typography.titleLarge); s.e.score?.let { Text("${it}점", color = pour.acc, style = MaterialTheme.typography.titleMedium) }
                Text(if (s.reason.isNotEmpty()) s.reason else "순위는 이번 주 챌린지 레시피만 매겨요.", color = pour.t2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
        if (s.rank != null && top != null && !vm.mine(top)) LineButton("1위 그래프 보기", { vm.close(); vm.open(top) }, Modifier.fillMaxWidth().padding(top = 20.dp))
        if (s.rank != null) Box(Modifier.padding(top = 16.dp).fillMaxWidth().background(pour.card, RoundedCornerShape(12.dp)).border(1.dp, pour.line, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp)) { AlertRow("다음 주 월요일 아침에 한 번 알려요", vm::plan) }
    }
    Foot {
        var a by remember { mutableStateOf<Rect?>(null) }
        LineButton("결과 공유하기", { vm.show(CmSheet.LINK, a, s.e) }, Modifier.weight(1f).onGloballyPositioned { a = it.boundsInWindow() }); MainButton(if (s.rank != null) "순위 보기" else "자유 기록 보기", { vm.close(); vm.onList++ }, Modifier.weight(1f))
    }
}

// ---------- 떠오르는 창 ----------
@Composable
fun CommunityPanels(vm: CommunityViewModel, records: List<Record>, acts: CmActs) {
    val ctx = LocalContext.current; val e = vm.on; val sh = vm.sheet
    fun send(i: Intent, what: String) = try { ctx.startActivity(Intent.createChooser(i, what)) } catch (_: Exception) { acts.say("보낼 앱을 열지 못했어요") }
    @Composable fun pop(k: CmSheet, title: String, live: String = "", body: @Composable ColumnScope.() -> Unit) = PopPanel(sh == k, vm.from, title, live, vm::closeSheet, true, body)
    if (e != null) {
        pop(CmSheet.MORE, "이 기록") {
            val mine = vm.mine(e) || vm.canTake(e)
            PanelBody { GoLine(if (mine) "결과 공유하기" else "공유하기", mine) { vm.show(CmSheet.LINK, it) }; if (!mine) { GoLine("신고하기") { vm.show(CmSheet.REPORT, it) }; GoLine("이 사람 기록 안 보기", true) { vm.hide() } } }
            PanelFoot { LineButton("닫기", vm::closeSheet, Modifier.weight(1f)) }
        }
        pop(CmSheet.REPORT, "왜 신고하나요?") {
            PanelBody { listOf("abuse" to "욕설이나 불쾌한 말", "ad" to "광고나 도배", "private" to "개인정보가 보여요", "fake" to "사실과 다른 기록 같아요").forEach { (k, t) -> GoLine(t) { vm.report(k) } }; Words("신고하면 내 화면에서는 바로 안 보이고, 운영자가 확인해요.", Modifier.padding(top = 10.dp)) }
            PanelFoot { LineButton("취소", vm::closeSheet, Modifier.weight(1f)) }
        }
        pop(CmSheet.LINK, if (vm.on?.let(vm::mine) == true) "결과 공유하기" else "공유하기") {
            val u = pageOf(e.id, e.beta)
            PanelBody { Text(u.removePrefix("https://"), color = pour.txt, style = MaterialTheme.typography.titleMedium); Words("앱이 없어도 누구나 열어 볼 수 있어요. 커뮤니티에서 내리면 주소도 닫혀요.", Modifier.padding(top = 6.dp)) }
            PanelFoot {
                LineButton("복사", { ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Pour", u)); vm.closeSheet(); acts.say("주소를 복사했어요") }, Modifier.weight(1f))
                MainButton("보내기", { vm.closeSheet(); send(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, u), "공유하기") }, Modifier.weight(1f))
            }
        }
        pop(CmSheet.FOLLOW, "이 그래프 따라 내리기") {
            PanelBody {
                Words("원 아래에 이 사람의 그래프가 먼저 그려져 있고, 내가 붓는 물이 그 위에 겹쳐요. 끝나면 얼마나 비슷한지 점수가 나와요."); Spacer(Modifier.height(6.dp))
                Pair2("원두 → 물", "${e.dose.n()} → ${Math.round(e.w)}g"); Pair2("분쇄도", e.grind.ifEmpty { "안 적음" }, true)
                grindHint(e, records, vm.shares)?.let { Words(it, Modifier.padding(top = 4.dp)) }
            }
            PanelFoot { MainButton("준비하기", { acts.follow(e) }, Modifier.weight(1f)) }
        }
        pop(CmSheet.DOWN, "커뮤니티에서 내릴까요?") {
            PanelBody { Words("순위에서 빠지고, 공유한 주소도 열리지 않아요. 내 폰의 기록은 그대로 남아요.") }
            PanelFoot { LineButton("취소", vm::closeSheet, Modifier.weight(1f)); MainButton("내리기", vm::takeDown, Modifier.weight(1f), !vm.busy) }
        }
    }
    if (sh == CmSheet.RESTORE) {
        var t by rememberSaveable { mutableStateOf("") }
        AlertDialog(vm::closeSheet, containerColor = pour.card, title = { Text("예전 이름으로 기록 되찾기", style = MaterialTheme.typography.titleMedium) },
            text = { Column(Modifier.scrolls()) { Field("이름과 숫자", t, { t = it }, hint = "예: 느긋한케틀#1234", max = 24); Note("올릴 때 쓰던 이름과 숫자 네 자리를 적으면 그 이름으로 올린 기록을 다시 불러오고, 앞으로도 그 이름을 써요.") } },
            confirmButton = { TextButton({ vm.restore(t) }, enabled = !vm.busy) { Text("되찾기", color = pour.acc) } }, dismissButton = { TextButton(vm::closeSheet) { Text("취소", color = pour.t2) } })
    }
    val won = vm.won
    var last by remember { mutableStateOf(won) }; if (won != null) last = won
    last?.let { w -> pop(CmSheet.WON, "지난주 챌린지") {
        PanelBody {
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                Confetti(sh == CmSheet.WON, Modifier.matchParentSize())
                Column(Modifier.padding(vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                    Glyph(Ico.trophy, null, 88.dp, pour.acc); Text("1위예요, 축하해요", color = pour.txt, style = MaterialTheme.typography.titleLarge); Text("${w.entry.score}점", color = pour.acc, style = MaterialTheme.typography.displaySmall)
                    Text(if (w.of > 1) "${w.recipe}\n${w.of}명 가운데 가장 높은 점수였어요." else "${w.recipe}\n지난주에 이 레시피를 내린 유일한 사람이에요.", Modifier.padding(top = 4.dp), color = pour.t2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            }
        }
        val ink = pour
        PanelFoot {
            LineButton("자랑하기", { send(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, vm.brag(bragPicture(ctx, w, ink))).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "그림 보내기") }, Modifier.weight(1f))
            MainButton("이번 주도 도전", { vm.closeSheet(); vm.tab = "rank"; vm.onList++ }, Modifier.weight(1f))
        }
    } }
    pop(CmSheet.GRIND, "내 분쇄도 기록 올리기") {
        val l = remember(Measured.all, vm.sent) { vm.uploads() }; val left = l.count { !vm.isSent(it) }
        PanelBody {
            l.forEachIndexed { i, g -> Column { Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text("${g.grinder} ${g.setting}", Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall); if (vm.isSent(g)) Text("올림", color = pour.acc, style = MaterialTheme.typography.labelLarge); Text("${um(g.stats.d50)}µm", color = pour.txt, style = num()) }; if (i < l.lastIndex) Thin() } }
            Words("그라인더, 분쇄도, 크기만 올라가요. 사진과 원두, 메모는 올라가지 않아요.", Modifier.padding(top = 8.dp))
        }
        PanelFoot { if (vm.sent.isNotEmpty()) LineButton("올린 것 내리기", vm::takeGrinds, Modifier.weight(1f), enabled = !vm.busy); MainButton(if (left == 0) "다 올렸어요" else "${left}개 올리기", vm::sendGrinds, Modifier.weight(1f), left > 0 && !vm.busy) }
    }
}

/** 남의 분쇄도를 내 그라인더 숫자로 */
internal fun grindHint(e: Entry, records: List<Record>, shares: List<GrindShare>?): String? {
    if (e.grinder.isEmpty()) return null
    val mine = grinders(records); val same = mine.find { grindKey(it) == grindKey(e.grinder) }
    if (same != null) return "나도 쓰는 그라인더예요. 영점이 달라서 조금 다를 수 있어요."
    val g = mine.firstOrNull() ?: return null; val um = sizeOf(shares.orEmpty(), e.grinder, e.setting)
    val at = um?.let { Calib(records, g).set(it) }?.takeIf { it > 0 }
    return if (at == null) "그라인더가 달라요. 내 ${g}에서는 평소 쓰는 분쇄도에서 시작해 보세요." else "그라인더가 달라요. 내 ${g}로는 ${setText(Math.round(at * 2) / 2.0)}번쯤부터 시작해 보세요."
}

/** 한 번 흩날리고 멈추는 종이 */
@Composable
private fun Confetti(on: Boolean, modifier: Modifier) {
    val p = remember { Animatable(0f) }; LaunchedEffect(on) { p.snapTo(0f); if (on) p.animateTo(1f, tween(2600, 250, LinearEasing)) }
    val cs = listOf(pour.btn, pour.green, pour.water, pour.amber)
    Canvas(modifier) { if (p.value > 0f && p.value < 1f) repeat(26) { i ->
        val x = ((i * 61) % 100) / 100f; val late = (i * 37 % 40) / 100f; val k = ((p.value - late) / (1 - late)).coerceIn(0f, 1f); if (k <= 0f || k >= 1f) return@repeat
        val o = Offset(x * size.width + 14.dp.toPx() * kotlin.math.sin(k * 9 + i), k * size.height)
        rotate(k * 540 + i * 40, o) { drawRect(cs[i % 4], o, Size(6.dp.toPx(), 10.dp.toPx()), alpha = if (k > .85f) (1 - k) / .15f else 1f) }
    } }
}

/** 1위 자랑 그림: 이름, 점수, 그래프 */
internal fun bragPicture(ctx: Context, w: Won, c: PourColors): Bitmap {
    val n = 1080; val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val cv = android.graphics.Canvas(b); cv.drawColor(c.bg.toArgb())
    fun face(w: Int) = Typeface.CustomFallbackBuilder(android.graphics.fonts.FontFamily.Builder(android.graphics.fonts.Font.Builder(ctx.resources, R.font.pretendard).setFontVariationSettings("'wght' $w").setWeight(w).build()).build()).build()
    fun text(s: String, y: Float, z: Float, col: Color, f: Int) { val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.toArgb(); textAlign = Paint.Align.CENTER; typeface = face(f); textSize = z }; while (p.measureText(s) > n - 140 && p.textSize > 20) p.textSize -= 2; cv.drawText(s, n / 2f, y, p) }
    text("이번 챌린지 1위", 150f, 54f, c.acc, 600); text(w.recipe, 235f, 60f, c.txt, 600)
    text("${w.entry.score}점", 440f, 170f, c.txt, 600)
    val s = w.entry.samples; val tm = s.lastOrNull()?.t ?: 0.0; val wm = s.maxOfOrNull { it.w } ?: 0.0
    if (tm > 0 && wm > 0) { val p = Path(); s.forEachIndexed { i, q -> val x = (120 + q.t / tm * (n - 240)).toFloat(); val y = (850 - q.w / wm * 320).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
        cv.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 9f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = c.water.toArgb() }) }
    text("${w.entry.who} · ${mmss(w.entry.t)} · ${Math.round(w.entry.w)}g", 940f, 40f, c.t2, 500); text("POUR", 1015f, 38f, c.sub, 600)
    return b
}

// ---------- 입자 분석 > 그라인더 아래 ----------
@Composable
fun MillOthers(vm: CommunityViewModel, mine: String?, um: Double) = Column(Modifier.fillMaxWidth()) {
    LaunchedEffect(Unit) { vm.loadGrinds() }
    val all = vm.shares; val l = remember(all, um, mine) { all?.let { millGroups(it, um) }.orEmpty().let { g -> val k = mine?.let(::grindKey); g.sortedByDescending { it.key == k } } }
    if (l.isNotEmpty()) {
        Head("다른 사람은 ${um(um)}µm를 몇 번으로 갈까요?")
        l.take(12).forEach { g -> Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                val my = mine != null && g.key == grindKey(mine)
                Column(Modifier.weight(1f)) { Text(g.name, color = pour.txt, style = MaterialTheme.typography.titleSmall); Text("${g.people}명 · ${g.count}개" + if (my) " · 내 그라인더" else "", color = pour.sub, style = MaterialTheme.typography.bodySmall) }
                Text(g.range, color = if (g.lo == null) pour.sub else if (my) pour.acc else pour.txt, style = if (g.lo == null) MaterialTheme.typography.bodyMedium else num())
            }
            Thin()
        } }
        Words("같은 그라인더라도 영점과 날에 따라 달라요. 시작점으로만 보세요.", Modifier.padding(top = 10.dp))
    }
    var at by remember { mutableStateOf<Rect?>(null) }
    if (vm.uploads().isNotEmpty()) LineButton("내 분쇄도 기록 올리기", { vm.show(CmSheet.GRIND, at) }, Modifier.fillMaxWidth().padding(top = 12.dp).onGloballyPositioned { at = it.boundsInWindow() })
}
