package com.keendult.pour.test.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keendult.pour.test.GreenDesk
import com.keendult.pour.test.GreenDraft
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.CUP_G
import com.keendult.pour.test.data.GreenBean
import com.keendult.pour.test.data.GreenBook
import com.keendult.pour.test.data.PROCESSES
import com.keendult.pour.test.data.ROAST_TASTES
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.Roast
import com.keendult.pour.test.data.RoastDay
import com.keendult.pour.test.data.Sip
import com.keendult.pour.test.data.St
import com.keendult.pour.test.data.cupWord
import com.keendult.pour.test.data.demo
import com.keendult.pour.test.data.lands
import com.keendult.pour.test.data.of
import com.keendult.pour.test.data.sip
import com.keendult.pour.test.data.greenClean
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.won
import com.keendult.pour.test.f1
import com.keendult.pour.test.mmss
import com.keendult.pour.test.roasting.RoastingLabActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/** 1,400g */
private fun gram(v: Double) = "%,.1f".format(Locale.US, v).removeSuffix(".0") + "g"
private fun monthDay(t: Long): String = SimpleDateFormat("M월 d일", Locale.KOREAN).format(Date(t))
/** 원두와 같은 사진 칸 */
private fun face(b: GreenBean) = Bean("g" + b.id, b.name, origin = greenClean(b.region).substringBefore(" "), photo = b.photo)
/** 한 번에 볶는 g */
private fun GreenBook.batch(b: GreenBean) = next(b.id)?.g?.takeIf { it > 0 } ?: 100.0
private fun GreenBook.times(b: GreenBean) = floor((b.stock ?: 0.0) / batch(b) + .001).toInt()
/** 목록에 보이는 순서: 남은 것 먼저 */
fun greenOrder(k: GreenBook) = k.beans.sortedBy { it.stock != null && it.stock <= 0 }

// ---------- 목록 ----------
@Composable
fun GreenList(d: GreenDesk, k: GreenBook, selected: String?, say: (String) -> Unit, onOpen: (String) -> Unit) {
    val caps = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { d.capture(it) }
    val pick = { d.wakeEyes(); caps.open(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) { say(NO_ALBUM) } }
    if (k.beans.isEmpty()) {
        Column(Modifier.fillMaxSize().scrolls().padding(28.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Text("볶기 전의 생두를 등록해 두면 남은 양과 로스팅 계획, 볶은 기록을 한곳에서 볼 수 있어요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            MainButton("생두 등록", { d.form() }); LineButton("캡처로 등록", pick)
        }
        return
    }
    HintList(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("acts") { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { MainButton("생두 등록", { d.form() }, Modifier.weight(1f)); LineButton("캡처로 등록", pick, Modifier.weight(1f)) } }
        val sum = k.beans.sumOf { it.stock ?: 0.0 }; val n = k.beans.sumOf { k.times(it) }
        if (sum > 0) item("sum") { Text("남은 생두 ${gram(sum)}" + if (n > 0) " · 약 ${n}번 볶을 양" else "", Modifier.padding(vertical = 4.dp), color = pour.t2, style = MaterialTheme.typography.bodySmall) }
        items(greenOrder(k), key = { it.id }) { b -> GreenCard(k, b, b.id == selected, { onOpen(b.id) }, Modifier.animateItem()) }
    }
}

@Composable
private fun GreenCard(k: GreenBook, b: GreenBean, on: Boolean, onClick: () -> Unit, modifier: Modifier) = PressBox(
    onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line),
) {
    val cup = k.roastsOf(b.id).firstOrNull { it.ripe() }?.let { k.plan(it.plan) }; val base = k.base(b.id); val times = k.times(b); val low = com.keendult.pour.test.tight()
    val left = if (b.stock == null) "" else if (b.stock <= 0) "다 볶음" else gram(b.stock); val small = MaterialTheme.typography.bodySmall; val num = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM)
    Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Thumb(face(b))
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(b.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(b.process, if (base != null) "기준 계획 ${base.no}번" else if (k.roastsOf(b.id).isEmpty()) "아직 안 볶음" else "").filter { it.isNotEmpty() }.joinToString(" · "), color = pour.sub, style = small)
            if (cup != null) Text("${cup.no}번 계획 커핑할 때예요", color = pour.acc, style = MaterialTheme.typography.labelMedium)
            if (low && left.isNotEmpty()) Text(left + if (times > 0) " · 약 ${times}번" else "", style = num)
        }
        if (!low && left.isNotEmpty()) Column(horizontalAlignment = Alignment.End) { Text(left, style = num, maxLines = 1); if (times > 0) Text("약 ${times}번", color = pour.sub, style = small, maxLines = 1) }
    }
}

// ---------- 생두 하나 ----------
@Composable
fun GreenDetail(d: GreenDesk, k: GreenBook, b: GreenBean?, shelf: List<Bean>, records: List<Record>, onBack: (() -> Unit)?, onGone: () -> Unit, onRoast: (String) -> Unit, onBean: (String) -> Unit) {
    if (b == null) { Empty("지운 생두예요"); return }
    val ctx = LocalContext.current; val lab = remember { RoastingLabActivity.ready(ctx) }; var ask by rememberSaveable(b.id) { mutableStateOf(false) }; var grams by rememberSaveable(b.id) { mutableStateOf(false) }
    val list = k.roastsOf(b.id); val small = MaterialTheme.typography.bodySmall
    fun roast(plan: String? = null) = ctx.startActivity(RoastingLabActivity.real(ctx, b.id, plan))
    Column(Modifier.fillMaxSize().background(pour.bg).scrolls().padding(start = EDGE, end = EDGE, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        StageHead(b.name, listOf(b.process, b.variety, b.alt).filter { it.isNotEmpty() }.joinToString(" · "), onBack, true, 2) { Thumb(face(b), 48.dp) }
        Section("남은 생두", "볶으면 넣은 만큼 빠져요") {
            if (b.stock == null) Text("양을 적으면 몇 번 더 볶을 수 있는지 알려 줘요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
            else {
                val c = pour; val whole = k.whole(b)
                Canvas(Modifier.fillMaxWidth().height(6.dp)) { val r = CornerRadius(size.height / 2); drawRoundRect(c.well, cornerRadius = r); if (whole > 0) drawRoundRect(c.t2, size = Size(size.width * (b.stock / whole).coerceIn(0.0, 1.0).toFloat(), size.height), cornerRadius = r) }
                Big(gram(b.stock), " · ${k.batch(b).n()}g씩 약 ${k.times(b)}번", Modifier.padding(top = 8.dp))
            }
            LineButton(if (b.stock == null) "양 적기" else "양 고치기", { grams = true }, Modifier.fillMaxWidth().padding(top = 10.dp))
        }
        val p = k.next(b.id)
        if (p != null) {
            val last = k.last(p); val t = last?.taste
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.5.dp, pour.acc)) { Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Text(if (p.base) "기준 계획 ${p.no}번" else "${p.no}번 계획", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text(if (last == null) "아직 안 볶음" else if (t != null) ROAST_TASTES[t.coerceIn(0, 2)] else if (last.waits()) "${monthDay(last.due)} 커핑" else "커핑할 때예요", color = if (t == 1) pour.green else pour.sub, style = small)
                }
                Text(listOfNotNull(p.sum?.name, "${p.g.n()}g", p.sum?.let { "모두 ${mmss(it.all)}" }).joinToString(" · "), Modifier.padding(top = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
                val fresh = k.plansOf(b.id).firstOrNull { it.no > p.no && k.last(it) == null }
                if (fresh != null) Text("고쳐 둔 ${fresh.no}번 계획도 있어요", Modifier.padding(top = 4.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
                if (lab) { MainButton(if (p.base) "그대로 볶기" else "이 계획으로 볶기", { roast(p.id) }, Modifier.fillMaxWidth().padding(top = 12.dp)); LineButton("계획 모두 보기", { roast() }, Modifier.fillMaxWidth().padding(top = 8.dp)) }
            } }
        } else if (lab) Section("로스팅 계획") {
            Text("배전도와 양을 고르면 이 생두에 맞는 계획을 짜요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
            MainButton("첫 계획 짜기", { roast() }, Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        Section("실제 로스팅 기록", if (list.isEmpty()) "" else "${list.size}번") {
            if (list.isEmpty()) Text("Buu 4.0을 연결해 볶으면 여기에 쌓여요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
            list.forEachIndexed { i, r -> val q = k.plan(r.plan)
                Line(i > 0, listOfNotNull(monthDay(r.at), q?.let { "${it.no}번 계획" }).joinToString(" · "), listOfNotNull(r.sum?.name ?: q?.sum?.name, q?.let { "${it.g.n()}g" + (r.out?.let { o -> " → ${o.n()}g" } ?: "") }).joinToString(" · "),
                    r.taste?.let { ROAST_TASTES[it.coerceIn(0, 2)] } ?: if (r.waits()) "${monthDay(r.due)} 커핑" else "커핑할 때예요", if (r.taste == 1) pour.green else if (r.ripe()) pour.acc else pour.t2) { onRoast(r.id) }
            }
        }
        val from = list.mapNotNull { r -> shelf.find { it.id == r.shelf } }
        if (from.isNotEmpty()) Section("여기서 나온 원두", "남은 원두 ${gram(from.sumOf { it.left })}") {
            from.forEachIndexed { i, x -> val n = records.count { r -> r.beanId == x.id || r.uses.any { it.id == x.id } }
                Line(i > 0, x.label, listOf(x.days().replace("\n", " · "), if (n > 0) "${n}잔 내림" else "").filter { it.isNotEmpty() }.joinToString(" · "), if (x.status() == St.DONE) "" else "${x.left.n()}g", pour.txt) { onBean(x.id) }
            }
        }
        Section("한 잔에 얼마", b.price?.let { "1kg ${won(it)}" }.orEmpty()) {
            val per = k.perG(b)
            if (per != null) Big("약 ${won(per * CUP_G)}", " · ${CUP_G}g 한 잔, 볶으며 줄어든 무게까지 계산")
            else Text(if (b.price == null) "생두 1kg 가격을 적으면 한 잔에 얼마인지 알려 줘요." else "볶은 뒤 무게를 적으면 줄어든 무게까지 계산해 줘요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
            if (b.price == null) LineButton("가격 적기", { d.form(b) }, Modifier.fillMaxWidth().padding(top = 10.dp))
        }
        if (lab) Section("게임에서 연습") {
            Text("같은 생두로 먼저 연습해 볼 수 있어요. 생두는 줄지 않고, 연습 기록은 위의 실제 기록과 섞이지 않아요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
            LineButton("고독한 로스터 열기", { ctx.startActivity(RoastingLabActivity.practice(ctx, b.id)) }, Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        val kv = listOf("산지" to b.region, "품종" to b.variety, "가공" to b.process, "재배 고도" to b.alt, "밀도" to (b.density?.let { "${it.n()}g/L" } ?: ""), "수분" to (b.moisture?.let { "${it.n()}%" } ?: ""), "수확" to b.harvest, "향미" to b.notes).filter { it.second.isNotEmpty() }
        if (kv.isNotEmpty()) Facts(kv)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LineButton("수정", { d.form(b) }, Modifier.weight(1f)); LineButton("지우기", { ask = true }, Modifier.weight(1f), pour.red) }
    }
    if (grams) NumberDialog("남은 생두", b.stock?.n().orEmpty(), "g", onClose = { grams = false }, onDone = { v -> if (v != null && v in 0.0..100000.0) d.stock(b, v) })
    if (ask) { val n = k.plansOf(b.id).size; AskDialog("이 생두를 지울까요?", (if (n > 0 || list.isNotEmpty()) "로스팅 계획 ${n}개와 실제 로스팅 기록 ${list.size}개도 함께 지워져요. " else "") + "내 원두에 넣은 것은 남아요.", "지우기", { onGone(); d.remove(b) }) { ask = false } }
}

/** 큰 숫자와 이어지는 설명 */
@Composable
private fun Big(a: String, rest: String, modifier: Modifier = Modifier) { val big = MaterialTheme.typography.titleMedium.toSpanStyle().copy(color = pour.txt); Text(buildAnnotatedString { withStyle(big) { append(a) }; append(rest) }, modifier, color = pour.sub, style = MaterialTheme.typography.bodySmall) }

/** 카드 안의 누르는 줄 */
@Composable
private fun Line(rule: Boolean, t: String, sub: String, side: String, col: Color, onClick: () -> Unit) {
    if (rule) Box(Modifier.fillMaxWidth().height(1.dp).background(pour.line))
    PressBox(onClick, color = Color.Transparent, contentColor = pour.txt) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis); if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
            if (side.isNotEmpty()) Text(side, color = col, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 116.dp))
            Glyph(Ico.next, null, 18.dp, pour.sub)
        }
    }
}

// ---------- 로스팅 기록 ----------
/** 로스팅 화면(웹 real.html)과 같은 색. 곡선이 여럿이라 색으로 나눔 */
private class Hues(val bean: Color, val ror: Color, val heat: Color, val fan: Color, val plan: Color, val old: Color, val dry: Color, val brown: Color, val dev: Color, val ink: Color)
private val DAY_HUES = Hues(Color(0xFFC8382C), Color(0xFF1F5FD0), Color(0xFFB0500C), Color(0xFF4A5260), Color(0xFF5B6472), Color(0xFFE08E86), Color(0xFFE6DFAE), Color(0xFFE8C08E), Color(0xFFD99A6A), Color(0xFF14181D))
private val NIGHT_HUES = Hues(Color(0xFFF0737D), Color(0xFF7FB0FF), Color(0xFFFFA552), Color(0xFFAEB6C2), Color(0xFF9AA3B0), Color(0xFF8D4B50), Color(0xFF8B8450), Color(0xFF94683A), Color(0xFF8A4D28), Color.White)
private val hues @Composable get() = if (pour.bg.luminance() < .5f) NIGHT_HUES else DAY_HUES

@Composable
fun RoastDetail(d: GreenDesk, k: GreenBook, r: Roast?, shelf: List<Bean>, onBack: (() -> Unit)?, onGone: () -> Unit, onBean: (String) -> Unit) {
    if (r == null) { Empty("지운 기록이에요"); return }
    val ctx = LocalContext.current; val b = k.bean(r.bean); val p = k.plan(r.plan); val small = MaterialTheme.typography.bodySmall; val body = MaterialTheme.typography.bodyMedium
    val old = remember(k, r.id) { k.roastsOf(r.bean).firstOrNull { it.at < r.at } }
    var cmp by rememberSaveable(r.id) { mutableStateOf(false) }; var early by rememberSaveable(r.id) { mutableStateOf(false) }; var out by rememberSaveable(r.id) { mutableStateOf(false) }; var ask by rememberSaveable(r.id) { mutableStateOf(false) }
    var memo by rememberSaveable(r.id) { mutableStateOf(r.memo) }
    LaunchedEffect(Unit) { d.wake() }
    LaunchedEffect(memo) { if (memo != r.memo) { kotlinx.coroutines.delay(400); d.memo(r.id, memo) } }
    val late = androidx.compose.runtime.rememberUpdatedState(memo to r.memo); androidx.compose.runtime.DisposableEffect(r.id) { onDispose { late.value.let { (a, z) -> if (a != z) d.memo(r.id, a) } } }
    val mine = shelf.find { it.id == r.shelf }
    val left: @Composable ColumnScope.() -> Unit = {
        Nums(listOf(mmss(r.end) to "모두", (r.rise?.let { "+${f1(it)}℃" } ?: "–") to "크랙 뒤", (r.dtr?.let { "${f1(it)}%" } ?: "–") to "DTR"))
        if (r.crack != null) Phases(r.y, r.crack, r.end)
        if (r.rows.size > 1) RoastGraph(r, old.takeIf { cmp })
        if (old != null) {
            val a = r.dtr; val z = old.dtr
            if (cmp && a != null && z != null) { val g = r.crack!! - old.crack!!; Text("지난 기록보다 크랙은 ${if (g == 0) "같고" else "${abs(g)}초 ${if (g > 0) "늦고" else "빠르고"}"}, DTR은 ${f1(abs(a - z))}%p ${if (a > z) "길어요" else "짧아요"}", color = pour.sub, style = body) }
            LineButton(if (cmp) "비교 끄기" else "지난 기록과 비교", { cmp = !cmp }, Modifier.fillMaxWidth())
        }
    }
    val right: @Composable ColumnScope.() -> Unit = {
        Section("무게", p?.g?.let { g -> r.out?.let { "−${f1(100 - it / g * 100)}%" } }.orEmpty()) {
            Text("${p?.g?.n() ?: "?"}g → ${r.out?.let { "${it.n()}g" } ?: "볶은 뒤 무게를 안 적었어요"}", style = if (r.out == null) body else MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM))
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
                LineButton(if (r.out == null) "무게 적기" else "무게 고치기", { out = true }, Modifier.weight(1f))
                if (d.onScale != null) LineButton("저울에서 가져오기", { d.onScale?.let { d.out(r, it) } }, Modifier.weight(1f))
            }
        }
        Section(if (r.waits() && !early) "커핑" else "마셔 보니 어땠나요?") {
            if (r.waits() && !early) { Text("${monthDay(r.due)} 아침에 알려 드려요", color = pour.sub, style = body); LineButton("지금 남기기", { early = true }, Modifier.fillMaxWidth().padding(top = 10.dp)) }
            else Options(ROAST_TASTES.mapIndexed { i, t -> i to t }, r.taste, { d.taste(r, it) })
            if (r.taste == 1 && p != null && !p.base) LineButton("기준 계획으로 정하기", { d.base(p.id) }, Modifier.fillMaxWidth().padding(top = 8.dp))
            Field("", memo, { memo = it }, Modifier.padding(top = 10.dp), hint = "볶으면서 본 것이나 맛 메모", max = 500, lines = 4)
        }
        Section(if (r.review.isEmpty()) "이번 로스팅" else "AI 리뷰") {
            val s = r.sum; val rise = r.rise
            if (r.review.isNotEmpty()) Text(r.review, style = body)
            else {
                val g = if (s != null && r.crack != null) r.crack - s.c else 0
                Text("크랙은 " + if (r.crack == null) "표시되지 않았어요" else mmss(r.crack) + if (s == null) "" else if (abs(g) < 3) ", 계획과 거의 같아요" else ", 계획보다 ${abs(g)}초 ${if (g > 0) "늦었어요" else "빨랐어요"}", style = body)
                if (rise != null && s != null) Text("배출은 크랙 뒤 +${f1(rise)}℃, 목표는 +${f1(s.rise)}℃였어요", Modifier.padding(top = 6.dp), style = body)
            }
            d.error?.takeIf { it.first == r.id }?.let { Note(it.second, warn = true) }
            if (d.ai) LineButton(if (d.busy == r.id) "읽는 중" else if (r.review.isEmpty()) "AI 리뷰 받기" else "리뷰 다시 받기", { d.review(r.id) }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = d.busy == null)
            else Text("앱 설정에서 내 AI를 연결하면 리뷰를 받을 수 있어요.", Modifier.padding(top = 10.dp), color = pour.sub, style = small)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (p != null && b != null && remember { RoastingLabActivity.ready(ctx) }) LineButton("다음 계획 고치기", { ctx.startActivity(RoastingLabActivity.real(ctx, b.id, next = r.id)) }, Modifier.weight(1f))
            if (mine != null) MainButton("이 원두 보기", { onBean(mine.id) }, Modifier.weight(1f)) else MainButton("내 원두에 넣기", { d.shelve(r.id) }, Modifier.weight(1f))
        }
        LineButton("기록 지우기", { ask = true }, Modifier.fillMaxWidth(), pour.red)
    }
    Column(Modifier.fillMaxSize().background(pour.bg).scrolls().padding(start = EDGE, end = EDGE, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        StageHead(b?.name ?: "지운 생두", listOfNotNull(r.sum?.name ?: p?.sum?.name, p?.let { "${it.no}번 계획" }, monthDay(r.at)).joinToString(" · "), onBack, true, 2)
        left(); right()
    }
    if (out) NumberDialog("볶은 뒤 무게", r.out?.n().orEmpty(), "g", "비우면 지워요.", onClose = { out = false }, onDone = { d.out(r, it) })
    if (ask) AskDialog("이 로스팅 기록을 지울까요?", "내 원두에 넣은 것과 계획은 남아요.", "지우기", { onGone(); d.drop(r) }) { ask = false }
}

@Composable
private fun Nums(l: List<Pair<String, String>>) = Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
    l.forEachIndexed { i, (v, n) ->
        if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(pour.line))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(v, color = pour.txt, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false); Text(n, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
    }
}

/** 건조 · 갈변 · 크랙 뒤 */
@Composable
private fun Phases(y: Int, crack: Int, end: Int) { val h = hues; com.keendult.pour.test.Capped { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
    val all = max(1, end); val least = .19f
    listOf(Triple("건조", y, h.dry), Triple("갈변", crack - y, h.brown), Triple("크랙 뒤", end - crack, h.dev)).forEach { (n, s, c) ->
        Column(Modifier.weight(max(least, s / all.toFloat())).background(c, RoundedCornerShape(8.dp)).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(n, color = h.ink, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false); Text(mmss(max(0, s)), color = h.ink, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TNUM), maxLines = 1)
        }
    }
} } }

/** 밀어서 그때의 숫자를 보는 곡선. [old] 지난 기록은 연한 선 */
@Composable
private fun RoastGraph(r: Roast, old: Roast?) {
    val c = pour; val h = hues; val rows = r.rows; val tm = rememberTextMeasurer(); val st = TextStyle(fontFamily = Pretendard, fontSize = 11.sp, color = c.sub, fontFeatureSettings = TNUM)
    var at by rememberSaveable(r.id) { mutableIntStateOf(r.crack ?: r.end) }; val end = max(540, r.end + 15); val q = remember(at, rows) { rows.minBy { abs(it.t - at) } }
    val names = listOf(Triple(mmss(q.t), "시간", null), Triple("${f1(q.bt)}℃", "원두", h.bean), Triple(f1(q.ror), "ROR", h.ror), Triple("${q.heat}", "화력", h.heat), Triple("${q.fan}", "팬", h.fan))
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = c.card, contentColor = c.txt, border = BorderStroke(1.dp, c.line)) { Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
        com.keendult.pour.test.Capped { Row(Modifier.fillMaxWidth()) { names.forEachIndexed { i, (v, n, col) -> Column(Modifier.weight(if (i == 1) 1.35f else 1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(v, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) { if (col != null) Box(Modifier.size(7.dp).background(col, CircleShape)); Text(n, color = c.sub, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
        } } } }
        Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(236.dp).semantics { contentDescription = "로스팅 곡선. 밀면 그때의 숫자가 나와요" }.pointerInput(r.id, end) {
            val l = 30.dp.toPx(); val rr = 6.dp.toPx(); fun go(x: Float) { at = ((x - l) / (size.width - l - rr) * end).toInt().coerceIn(0, r.end) }
            awaitEachGesture { val f = awaitFirstDown(); go(f.position.x); val m = awaitHorizontalTouchSlopOrCancellation(f.id) { x, _ -> x.consume(); go(x.position.x) }; if (m != null) horizontalDrag(m.id) { go(it.position.x); it.consume() } }
        }) {
            val l = 30.dp.toPx(); val pw = size.width - l - 6.dp.toPx(); val foot = 18.dp.toPx(); val low = 48.dp.toPx(); val top = 6.dp.toPx(); val base = size.height - foot - low - 8.dp.toPx(); val ph = base - top; if (pw <= 0) return@Canvas
            fun x(t: Int) = l + t / end.toFloat() * pw
            fun y(v: Double) = base - ((max(15.0, v) - 15) / 195).toFloat() * ph
            fun ror(v: Double) = base - (v.coerceIn(0.0, 40.0) / 40).toFloat() * ph
            fun pct(v: Int) = size.height - foot - v.coerceIn(0, 100) / 100f * low
            if (r.crack != null) listOf(Triple(0, r.y, h.dry), Triple(r.y, r.crack, h.brown), Triple(r.crack, r.end, h.dev)).forEach { (a, b, col) -> if (b > a) drawRect(col.copy(alpha = .25f), Offset(x(a), top), Size(x(b) - x(a), ph)) }
            for (v in listOf(50, 100, 150, 200)) { val gy = y(v.toDouble()); drawLine(c.line, Offset(l, gy), Offset(l + pw, gy), 1.dp.toPx()); val m = tm.measure("$v", st); drawText(m, topLeft = Offset(l - 5.dp.toPx() - m.size.width, gy - m.size.height / 2)) }
            drawLine(c.line, Offset(l, base + 4.dp.toPx()), Offset(l + pw, base + 4.dp.toPx()), 1.dp.toPx())
            for (t in 0..end step 120) { val m = tm.measure(mmss(t), st); drawText(m, topLeft = Offset((x(t) - m.size.width / 2).coerceIn(0f, size.width - m.size.width), size.height - m.size.height)) }
            fun line(s: List<Roast.Row>, col: Color, w: Float, dash: PathEffect? = null, v: (Roast.Row) -> Float) { if (s.size < 2) return; drawPath(Path().apply { s.forEachIndexed { i, a -> if (i == 0) moveTo(x(a.t), v(a)) else lineTo(x(a.t), v(a)) } }, col, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash)) }
            old?.let { line(it.rows.filter { a -> a.t <= end }, h.old, 2.dp.toPx()) { a -> y(a.bt) } }
            line(rows.filter { it.goal != null }, h.plan, 1.6.dp.toPx(), PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))) { y(it.goal!!) }
            rows.indexOfFirst { it.t > 20 && it.ror < 40 }.let { if (it >= 0) line(rows.drop(it), h.ror, 2.dp.toPx()) { a -> ror(a.ror) } }
            line(rows, h.bean, 2.6.dp.toPx()) { y(it.bt) }; line(rows, h.heat, 2.dp.toPx()) { pct(it.heat) }; line(rows, h.fan, 2.dp.toPx()) { pct(it.fan) }
            drawLine(c.txt, Offset(x(q.t), top), Offset(x(q.t), size.height - foot), 1.2.dp.toPx()); drawCircle(c.txt, 4.dp.toPx(), Offset(x(q.t), y(q.bt)))
        }
        Text((if (old != null) "연한 선: 지난 기록 · " else "") + "점선: 계획", Modifier.padding(start = 6.dp, top = 6.dp), color = c.sub, style = MaterialTheme.typography.bodySmall)
    } }
}

// ---------- 볶은 원두에서 거꾸로 ----------
/** 생두 - 로스팅 - 커피를 한 줄로 */
@Composable
internal fun FromGreen(k: GreenBook, r: Roast, cups: Int, onGreen: (String) -> Unit, onRoast: (String) -> Unit, onCups: () -> Unit) = Section("생두에서 여기까지") {
    val b = k.bean(r.bean)
    com.keendult.pour.test.Capped { Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun step(t: String, s: String, go: (() -> Unit)?) {
            val inside = @Composable { Column(Modifier.fillMaxHeight().padding(horizontal = 6.dp, vertical = 10.dp), Arrangement.Center, Alignment.CenterHorizontally) { Text(t, style = MaterialTheme.typography.titleSmall, maxLines = 1); Text(s, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) } }
            val m = Modifier.weight(1f).fillMaxHeight().heightIn(min = 60.dp)
            if (go != null) PressBox(go, m, shape = RoundedCornerShape(12.dp), color = pour.well) { inside() } else Surface(m, shape = RoundedCornerShape(12.dp), color = pour.well, contentColor = pour.txt) { inside() }
        }
        val gap = @Composable { Box(Modifier.width(14.dp).height(2.dp).background(pour.ghost)) }
        step("생두", b?.name ?: "지운 생두", b?.let { { onGreen(it.id) } }); gap()
        step("로스팅", k.plan(r.plan)?.let { "${it.no}번 계획" } ?: monthDay(r.at)) { onRoast(r.id) }; gap()
        step("커피", "${cups}잔", onCups.takeIf { cups > 0 })
    } }
}

/** 생두가 있는 산지와 그 생두 (번호, 이름) */
fun greenLands(k: GreenBook): Map<String, Pair<String, String>> { val m = LinkedHashMap<String, Pair<String, String>>(); k.beans.filter { it.stock == null || it.stock > 0 }.forEach { b -> Bean("", b.name, origin = b.region).lands().forEach { m.putIfAbsent(it, b.id to b.name) } }; return m }

/** 내린 맛 → 다음 로스팅 계획 */
@Composable
internal fun CupsToPlan(d: GreenDesk, k: GreenBook, r: Roast, brews: List<Record>) {
    val ctx = LocalContext.current; val w = remember(brews) { cupWord(brews) }; val p = k.plan(r.plan) ?: return; if (w.cups == 0) return
    val lab = remember { RoastingLabActivity.ready(ctx) } && k.bean(r.bean) != null; val fixed = k.fixed(p); val all = w.told
    fun some(n: Int) = if (n == all) "맛을 남긴 ${all}잔 모두" else "맛을 남긴 ${all}잔 중 ${n}잔"
    val text = when {
        all == 0 -> "내린 기록에 평가나 맛을 남기면 다음 계획에 이어 드려요."
        all == 1 -> "맛을 남긴 잔이 아직 하나예요. 한 잔 더 남기면 다음 계획을 권해 드려요."
        w.hint == 1 -> (if (w.good == all) "맛을 남긴 ${all}잔이 모두 맛있었어요." else "맛을 남긴 ${all}잔 중 ${w.good}잔이 맛있었어요.") + " ${p.no}번 계획을 그대로 두면 돼요."
        w.hint == 0 -> "${some(w.sour)}에서 신맛이 났어요. 먼저 더 곱게 갈아 보고, 그래도 시면 조금 더 익히는 계획으로 볶아 봐요."
        w.hint == 2 -> "${some(w.bitter)}에서 쓴맛이나 떫은맛이 났어요. 먼저 더 굵게 갈아 보고, 그래도 쓰면 조금 덜 익히는 계획으로 볶아 봐요."
        else -> "잔마다 맛이 달라요. 지금은 계획을 바꾸지 말고 몇 잔 더 내려 봐요."
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(if (all > 1) 1.5.dp else 1.dp, if (all > 1) pour.acc else pour.line)) { Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Text("다음에 볶을 때", style = MaterialTheme.typography.titleSmall); Text(text, color = pour.sub, style = MaterialTheme.typography.bodyMedium)
        if (w.hint == 1 && !p.base) LineButton("기준 계획으로 정하기", { d.base(p.id) }, Modifier.fillMaxWidth())
        if (lab && (w.hint == 0 || w.hint == 2)) { if (fixed != null) LineButton("고쳐 둔 ${fixed.no}번 계획 보기", { ctx.startActivity(RoastingLabActivity.real(ctx, r.bean, fixed.id)) }, Modifier.fillMaxWidth()) else LineButton("다음 계획 고치기", { ctx.startActivity(RoastingLabActivity.real(ctx, r.bean, next = r.id, hint = w.hint)) }, Modifier.fillMaxWidth()) }
        LineButton("내린 ${w.cups}잔 보기", { d.cups = r.shelf }, Modifier.fillMaxWidth())
    } }
}
/** 이 원두로 내린 잔들. 화면 맨 위에 겹쳐 뜸 */
@Composable
fun CupsPanel(d: GreenDesk, records: List<Record>, onRecord: (String) -> Unit) {
    val kept = remember { arrayOfNulls<String>(1) }; d.cups?.let { kept[0] = it }
    BottomPanel(d.cups != null, { d.cups = null }) {
        val l = remember(records, kept[0]) { records.of(kept[0].orEmpty()).filter { !it.demo } }; PanelTitle("이 원두로 내린 ${l.size}잔")
        l.sortedByDescending { it.date }.forEachIndexed { i, x -> Line(i > 0, monthDay(x.date), x.name, x.sip?.text ?: "맛 안 남김", if (x.sip == Sip.GOOD) pour.green else pour.t2) { d.cups = null; onRecord(x.id) } }
    }
}

// ---------- 다음 볶을 날 ----------
private fun RoastDay.title() = if (by > today) "${monthDay(by)}까지 볶으면 이어서 마셔요" else if (by == today) "오늘 볶으면 이어서 마셔요" else "지금 볶으면 ${monthDay(from)}부터 마실 수 있어요"

@Composable
internal fun RoastDayCard(x: RoastDay, onClick: () -> Unit, modifier: Modifier = Modifier) = PressBox(onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.5.dp, pour.acc)) {
    Row(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Text(x.title(), style = MaterialTheme.typography.titleSmall); Text("남은 원두는 약 ${x.cups}잔, 디개싱은 ${x.rest}일이에요", color = pour.sub, style = MaterialTheme.typography.bodySmall) }
        Glyph(Ico.next, null, 18.dp, pour.sub)
    }
}
@Composable
fun RoastDayPanel(d: GreenDesk, x: RoastDay?, onGreen: (String?) -> Unit) {
    val ctx = LocalContext.current; val kept = remember { arrayOfNulls<RoastDay>(1) }; if (x != null) kept[0] = x
    BottomPanel(d.day && x != null, { d.day = false }) { kept[0]?.let { q ->
        PanelTitle("다음 볶을 날")
        listOf("남은 원두" to "약 ${q.cups}잔", "요즘 마시는 양" to q.paceText, "다 마시는 날" to "${monthDay(q.out)}쯤", "디개싱" to "${q.rest}일").forEachIndexed { i, (a, b) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(pour.line))
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(12.dp)) { Text(a, Modifier.weight(1f), color = pour.sub, style = MaterialTheme.typography.bodyMedium); Text(b, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM)) }
        }
        Text((if (q.by >= q.today) "그래서 ${if (q.by == q.today) "오늘" else monthDay(q.by)}까지 볶아 두면 끊기지 않아요." else "지금 볶아도 디개싱이 끝나는 ${monthDay(q.from)}까지는 잠깐 비어요.") + " 날짜는 요즘 마시는 속도로 어림한 거예요.", Modifier.padding(top = 4.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.padding(top = 8.dp)) { AlertSwitch("볶을 날 아침에 알림 받기", "마시는 속도가 바뀌면 날짜도 따라 바뀌어요", { com.keendult.pour.test.roasting.RoastAlert.wanted(ctx) }, { com.keendult.pour.test.roasting.RoastAlert.allowed(ctx) }, d::alarm) }
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { LineButton("닫기", { d.day = false }, Modifier.weight(1f)); MainButton(whole(if (q.green == null) "생두 보기" else "볶을 생두 보기"), { onGreen(q.green) }, Modifier.weight(1.4f)) }
    } }
}

// ---------- 등록 · 수정 ----------
@Composable
fun GreenFormPanel(d: GreenDesk, x: GreenDraft, say: (String) -> Unit) {
    val album = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { u -> d.photo(x, u) } }
    val caps = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { if (it.isNotEmpty()) { d.draft = null; d.capture(it) } }
    val image = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    PanelTitle(if (x.old == null) "생두 등록" else "생두 수정")
    if (x.note.isNotEmpty()) Note(x.note)
    if (x.old == null && x.note.isEmpty()) WayIn(Ico.cam, "캡처로 등록", "생두 판매 페이지 캡처면 돼요. 폰에서만 읽어요", { d.wakeEyes(); caps.open(image) { say(NO_ALBUM) } }, Modifier.padding(top = 12.dp))
    if (x.old == null) Field("판매 글 붙여 넣기", x.paste, { x.fill(it) }, Modifier.padding(top = 14.dp), "이름, 산지, 가공, 양을 알아서 채워요", max = 2000, lines = 3)
    Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
        Field("이름", x.name, { x.name = it }, hint = "예: 에티오피아 구지 G1", max = 40)
        Column { Text("가공", Modifier.padding(bottom = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall); Chips(PROCESSES.map { it to it }, x.process, { x.process = it }) }
        Two({ Field("양", x.stock, { x.stock = it }, it, "예: 1000", "g", true) }, { Field("1kg 가격", x.price, { x.price = it }, it, "예: 24000", "원", true, 8) })
        Two({ Field("산지", x.region, { x.region = it }, it, max = 50) }, { Field("품종", x.variety, { x.variety = it }, it, max = 40) })
        Two({ Field("재배 고도", x.alt, { x.alt = it }, it, "예: 2,100m", max = 20) }, { Field("수확", x.harvest, { x.harvest = it }, it, "예: 2026", max = 20) })
        Two({ Field("밀도", x.density, { x.density = it }, it, unit = "g/L", number = true) }, { Field("수분", x.moisture, { x.moisture = it }, it, unit = "%", number = true) })
        Field("향미", x.notes, { x.notes = it }, hint = "예: 자스민, 복숭아", max = 100)
    }
    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (x.photo != null) Thumb(Bean("x", x.name, photo = x.photo), 48.dp)
        LineButton(if (x.photo == null) "사진 넣기" else "사진 바꾸기", { album.open(image) { say(NO_ALBUM) } }, Modifier.weight(1f)); if (x.photo != null) LineButton("빼기", { x.photo = null })
    }
    val no = x.wrong; if (no != null) Note(no)
    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { LineButton("취소", { d.draft = null }, Modifier.weight(1f)); MainButton(if (x.old == null) "등록" else "저장", { d.save(x) }, Modifier.weight(1.6f), no == null) }
}
@Composable
private fun Two(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { a(Modifier.weight(1f)); b(Modifier.weight(1f)) }

/** 캡처를 읽는 화면과 등록 창 */
@Composable
fun GreenPanels(d: GreenDesk, say: (String) -> Unit) {
    val kept = remember { arrayOfNulls<Any>(2) }; d.shot?.let { kept[0] = it }; d.draft?.let { kept[1] = it }
    FullPanel(d.shot != null, d::stop) { Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.padding(horizontal = EDGE)) { StageHead("캡처 읽는 중", "", d::stop, true) }
        (kept[0] as? android.graphics.Bitmap)?.let { ReadingPhoto(it, "생두 판매 페이지 캡처", d::stop, d.hits) }
    } }
    BottomPanel(d.draft != null, { d.draft = null }, outside = false) { (kept[1] as? GreenDraft)?.let { GreenFormPanel(d, it, say) } }
}
