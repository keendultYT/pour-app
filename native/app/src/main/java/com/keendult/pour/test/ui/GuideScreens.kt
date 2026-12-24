package com.keendult.pour.test.ui

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import android.content.Context
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keendult.pour.test.Capped
import com.keendult.pour.test.RecipeSheet
import com.keendult.pour.test.RecipeViewModel
import com.keendult.pour.test.data.BookTimer
import com.keendult.pour.test.data.Pour
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.Tone
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.tempOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val COUNT = listOf("", "한 번에", "두 번에", "세 번에", "네 번에", "다섯 번에", "여섯 번에", "일곱 번에", "여덟 번에", "아홉 번에", "열 번에")
private fun times(n: Int) = COUNT.getOrNull(n) ?: "${n}번에"
private const val DRAWDOWN = "물이 다 빠질 때까지 기다려요. 목표보다 많이 빠르면 한 단계 곱게, 많이 늦으면 한 단계 굵게 맞춰요."
private fun plus(r: Recipe, i: Int): String { val p = r.pours[i]; val prev = if (i > 0) r.pours[i - 1].target else 0.0; return "+${(p.target - prev).n()}" + (p.targetMax?.let { "~${(it - prev).n()}" } ?: "") + "g 붓기" }
private fun Pour.title(i: Int) = name.ifEmpty { "${i + 1}차 푸어" }

/** 1장: 어떻게 진행되는지 읽는 장. 고르는 칸과 큰 숫자는 두지 않음 (DESIGN.md 앱 화면 규칙 10-1) */
@Composable
fun RecipeDetail(vm: RecipeViewModel, r0: Recipe?, records: List<Record>, showBack: Boolean, onBack: () -> Unit, /** 저울이 붙어 있는지 */ scaleOn: Boolean = true, onRead: (Recipe) -> Unit = {}, onBrew: (Recipe) -> Unit) {
    if (r0 == null) { Empty(if (vm.ready) "지운 레시피예요" else ""); return }
    var ask by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable(r0.id) { mutableStateOf(false) }; var manage by rememberSaveable(r0.id) { mutableStateOf(false) }
    val r = if (r0.ratio) vm.book.ratio.recipe(r0.dose) else r0.of(vm.dose ?: r0.dose)
    val fav = r0.key in vm.book.fav; val c = pour; val type = MaterialTheme.typography
    Column(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.weight(1f).scrolls().padding(horizontal = EDGE)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                if (showBack) IconButton(onBack, Modifier.offset(x = (-10).dp)) { Glyph(Ico.back, "뒤로", tint = c.txt) }
                Column(Modifier.weight(1f)) {
                    Text(r.name, color = c.txt, style = type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(r.by, r.dripperText).filter { it.isNotEmpty() }.joinToString(" · "), color = c.sub, style = type.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton({ vm.fav(r0) }) { Glyph(if (fav) Ico.starOn else Ico.star, if (fav) "즐겨찾기 빼기" else "즐겨찾기에 넣기", tint = if (fav) c.acc else c.sub) }
            }
            Text("이렇게 진행돼요", Modifier.padding(top = 10.dp), color = c.t2, style = type.titleSmall)
            Text(times(r.pours.size) + "\n" + if (r.pours.size == 1) "부어요" else "나눠 부어요", Modifier.padding(top = 14.dp), color = c.txt, style = type.headlineMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 36.sp))
            Text(buildString {
                append("원두 ${r.dose.n()}g, 물 ${r.pourWater.n()}g"); if (r.ice > 0) append(", 얼음 ${r.ice.n()}g"); append("이에요."); if (r.end.isNotEmpty()) append(" ${r.end}쯤 끝나요."); if (r.tempText.isNotEmpty()) append(" 물 온도는 ${r.tempText.removeSuffix(" 유지")}예요.")
            }, Modifier.padding(top = 10.dp), color = c.t2, style = type.bodyLarge.copy(lineBreak = LineBreak.Paragraph))
            Spacer(Modifier.height(18.dp))
            Flow(1, "준비") { Text(if (r.water == null) "원두를 재고, 필터를 적시고, 가루를 넣어요." else "원두를 재고, 필터를 적셔요. 이 레시피는 물을 먼저 부어요.", color = c.t2, style = type.bodyMedium) }
            Flow(2, if (r.pours.size == 1) "붓기" else "${times(r.pours.size).removeSuffix("에")} 붓기") {
                r.pours.forEachIndexed { i, p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(10.dp)) {
                        Text((if (p.at == null) "물 빠지면 " else if (p.at!! > 0) "${clock(p.at!!)} " else "") + p.title(i), Modifier.weight(1f), color = c.t2, style = type.bodyMedium.copy(fontFeatureSettings = TNUM)); Text("${p.goal}까지", color = c.txt, style = type.titleSmall.copy(fontFeatureSettings = TNUM))
                    }
                }
            }
            Flow(3, "기다리기", r.bypass == null) { Text(if (r.end.isNotEmpty()) "${r.end}에 다 빠지면 분쇄도가 맞은 거예요." else "물이 다 빠질 때까지 기다려요.", color = c.t2, style = type.bodyMedium) }
            r.bypass?.let { b -> Flow(4, "물 더하기", true) { Text("드리퍼를 뺀 서버에 뜨거운 물을 ${b.text} 더 부어요.", color = c.t2, style = type.bodyMedium) } }

            val mine = records.filter { it.name == r.name && it.seconds > 0 && !it.halted }
            if (mine.isNotEmpty()) {
                val sc = mine.mapNotNull { it.score }
                Text("내 기록 ${mine.size}번 · 평균 ${clock(mine.map { it.seconds }.average())}" + if (sc.isEmpty()) "" else " · 최고 ${sc.max()}점", Modifier.padding(top = 14.dp), color = c.t2, style = type.bodyMedium)
            }
            if (r0.ratio) LineButton("배수와 시간 고치기", { vm.sheet = RecipeSheet.Ratio }, Modifier.fillMaxWidth().padding(top = 14.dp))
            Spacer(Modifier.height(10.dp))
            Fold("푸어마다 자세한 설명", more, { more = !more }) {
                if (r.scaled && !r0.ratio) Note("비율은 그대로예요. 설명 글 속의 g은 원래 양(${r0.dose.n()}g) 기준이에요.")
                Tip("준비", "", r.prep, listOfNotNull(Recipe.RINSE.takeIf { r.water == null }, r.grindNote.takeIf { it.isNotEmpty() }?.let { "분쇄도 · $it" }))
                r.pours.forEachIndexed { i, p -> Tip(p.title(i), "${p.at?.let(::clock) ?: "물이 빠지면"} · ${p.goal} (${plus(r, i)})", p.tip, listOfNotNull(p.after.takeIf { it.isNotEmpty() }?.let { "붓고 나서 · $it" })) }
                Tip("드로다운", r.end, r.drawNote.ifEmpty { DRAWDOWN }, emptyList())
            }
            Fold(if (r0.own) "고치기 · 순서 · 숨기기" else "순서 · 숨기기 · 복사", manage, { manage = !manage }) {
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                    LineButton("위로", { vm.move(r0, -1) }, Modifier.weight(1f), enabled = vm.beside(r0, -1) != null)
                    LineButton("아래로", { vm.move(r0, 1) }, Modifier.weight(1f), enabled = vm.beside(r0, 1) != null)
                    LineButton("숨기기", { onBack(); vm.hide(r0) }, Modifier.weight(1f))
                }
                if (!r0.ratio) Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                    if (r0.own) { LineButton("고치기", { vm.sheet = RecipeSheet.Form(r0, false) }, Modifier.weight(1f)); LineButton("지우기", { ask = true }, Modifier.weight(1f), c.red) }
                    LineButton(if (r0.own) "복사" else "복사해서 내 레시피로", { vm.sheet = RecipeSheet.Form(r, true) }, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
            val full = Modifier.fillMaxWidth()
            if (scaleOn) { MainButton("저울로 내리기", { onBrew(r) }, full); LineButton("저울 없이 책처럼 보기", { onRead(r) }, full) }
            else { MainButton("저울 없이 책처럼 보기", { onRead(r) }, full); LineButton("저울 연결하고 내리기", { onBrew(r) }, full) }
        }
    }
    if (ask) AskDialog("이 레시피를 지울까요?", "이 레시피로 내린 기록은 남아요.", "지우기", { onBack(); vm.delete(r0) }, { ask = false })
}

@Composable
private fun Flow(no: Int, title: String, last: Boolean = false, content: @Composable ColumnScope.() -> Unit) = Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(14.dp)) {
    Column(Modifier.width(20.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$no", color = pour.acc, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM))
        if (!last) Box(Modifier.padding(vertical = 4.dp).width(1.dp).weight(1f).background(pour.line))
    }
    Column(Modifier.weight(1f).padding(bottom = 16.dp), Arrangement.spacedBy(3.dp)) { Text(title, color = pour.txt, style = MaterialTheme.typography.titleSmall); content() }
}

@Composable
private fun Fold(title: String, open: Boolean, onTap: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth()) {
    HorizontalDivider(color = pour.line)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = if (open) "접기" else "펼치기", onClick = onTap).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall); Glyph(if (open) Ico.up else Ico.down, null, 20.dp, pour.sub)
    }
    AnimatedVisibility(open) { Column(Modifier.padding(bottom = 12.dp), content = content) }
}

@Composable
private fun Tip(title: String, sub: String, body: String, more: List<String>) = Column(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(2.dp)) {
    val t = MaterialTheme.typography
    Text(title, color = pour.txt, style = t.titleSmall); if (sub.isNotEmpty()) Text(sub, color = pour.acc, style = t.labelLarge.copy(fontFeatureSettings = TNUM))
    if (body.isNotEmpty()) Text(body, color = pour.t2, style = t.bodyMedium.copy(lineBreak = LineBreak.Paragraph)); more.forEach { Text(it, color = pour.sub, style = t.bodyMedium.copy(lineBreak = LineBreak.Paragraph)) }
}

/** '2:35' '2.35' '235' = 2분 35초, 한두 자리는 초. 못 읽으면 null */
fun parseClock(s: String): Double? {
    val t = s.trim(); Regex("(\\d{1,2})[:.](\\d{1,2})").matchEntire(t)?.let { m -> val b = m.groupValues[2].toInt(); return if (b < 60) m.groupValues[1].toInt() * 60.0 + b else null }
    val v = t.toIntOrNull() ?: return null
    return if (t.length <= 2) v.toDouble() else if (t.length <= 4 && v % 100 < 60) (v / 100) * 60.0 + v % 100 else null
}

/** 저울이 없으면 안 보이는 '(화면의 유량 숫자 …)'는 뺌 */
private val FLOW_HINT = Regex("\\s*\\([^)]*유량 숫자[^)]*\\)")

/** 저울 없이 한 장씩 넘겨 보는 책 (웹 bkPages). 마지막 장에서 기록을 남길 수 있음 */
@Composable
fun BookScreen(r: Recipe, records: List<Record>, onClose: () -> Unit, now: () -> Long = SystemClock::elapsedRealtime, onSave: (acid: String?, seconds: Double?, grinder: String, setting: String, temp: Double?) -> Unit) {
    val n = r.pours.size; val end = n + 2
    val st = rememberPagerState { end + 1 }; val go = rememberCoroutineScope(); val type = MaterialTheme.typography; val c = pour
    val last = remember(r.name) { records.filter { it.setting != null }.sortedByDescending { it.date }.let { l -> l.find { it.name == r.name } } }
    var acid by rememberSaveable { mutableStateOf<String?>(null) }; var time by rememberSaveable { mutableStateOf("") }; var temp by rememberSaveable { mutableStateOf((last?.tempC ?: tempOf(r.temp))?.n().orEmpty()) }
    var grinder by rememberSaveable { mutableStateOf(last?.grinder.orEmpty()) }; var setting by rememberSaveable { mutableStateOf(last?.setting.orEmpty()) }; var bad by rememberSaveable { mutableStateOf("") }
    fun to(i: Int) { go.launch { st.animateScrollToPage(i) } }
    // 타이머: 안 눌러도 됨. since = 켠 시각(0이면 멈춤), kept = 멈출 때까지 잰 초. 화면을 돌리거나 접어도 이어짐
    val tm = remember(r) { BookTimer(r) }; val ctx = LocalContext.current
    var used by rememberSaveable { mutableStateOf(false) }; var since by rememberSaveable { mutableLongStateOf(0L) }; var kept by rememberSaveable { mutableDoubleStateOf(0.0) }; var sec by rememberSaveable { mutableDoubleStateOf(0.0) }
    fun read() = kept + if (since > 0) (now() - since) / 1000.0 else 0.0
    fun stop() { if (since > 0) { kept = read(); sec = kept; since = 0 } }
    LaunchedEffect(since > 0) {
        while (since > 0) {
            val t = read(); val from = sec; val at = st.targetPage; sec = t
            when (tm.buzz(at, from, t)) { 2 -> ctx.buzz(0, 120, 60, 120); 1 -> ctx.buzz(0, 40) }
            tm.turn(at, from, t)?.let { to(it) }
            delay(100)
        }
    }
    LaunchedEffect(st.settledPage) { if (st.settledPage == end && since > 0) { stop(); if (kept >= 10) time = clock(kept) } }
    BackHandler { if (st.currentPage > 0) to(st.currentPage - 1) else onClose() }
    val head = @Composable { StageHead(r.name, "책처럼 보기", onClose) }
    val names = @Composable {
        StepBar(listOf("준비") + r.pours.mapIndexed { i, p -> p.title(i).removeSuffix("푸어").trim() } + "기다리기" + "기록", st.currentPage)
    }
    val pages = @Composable { m: Modifier ->
        HorizontalPager(st, m, pageSpacing = 24.dp) { i ->
            Column(Modifier.fillMaxSize().scrolls().padding(top = 24.dp, bottom = 16.dp).widthIn(max = 560.dp), Arrangement.spacedBy(10.dp)) {
                val head = type.headlineMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 36.sp); val body = type.bodyLarge.copy(lineBreak = LineBreak.Paragraph)
                @Composable fun lab(s: String) = Text(s, color = c.acc, style = type.titleMedium.copy(fontFeatureSettings = TNUM))
                @Composable fun fact(a: String, b: String) = Column { Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(12.dp)) { Text(a, Modifier.weight(1f), color = c.t2, style = type.bodyLarge); Text(b, color = c.txt, style = type.titleMedium.copy(fontFeatureSettings = TNUM), textAlign = TextAlign.End) }; HorizontalDivider(color = c.line) }
                when {
                    i == 0 -> {
                        lab("준비"); Text("물 끓이는 동안\n이것만 챙겨요", color = c.txt, style = head)
                        fact("원두", "${r.dose.n()}g"); fact("분쇄도", last?.let { listOfNotNull(it.grinder, it.setting).joinToString(" ") + " (지난번)" } ?: if (r.grindNote.isNotEmpty()) "상당히 굵게" else "굵은 설탕 정도")
                        fact("물", listOf(r.tempText, "${r.pourWater.n()}g").filter { it.isNotEmpty() }.joinToString(" · ")); if (r.ice > 0) fact("얼음", "${r.ice.n()}g"); if (r.dripperText.isNotEmpty()) fact("드리퍼", r.dripperText)
                        if (r.prep.isNotEmpty()) Text(r.prep, color = c.t2, style = body)
                        Text("온도계가 없으면 끓인 뒤 30초~1분 두면 약 92℃예요. 서버와 드리퍼를 저울에 올려 영점을 맞추고, 가루를 넣고 다시 영점을 맞춘 뒤 넘겨요.", color = c.sub, style = type.bodyMedium.copy(lineBreak = LineBreak.Paragraph))
                    }
                    i <= n -> {
                        val p = r.pours[i - 1]; val nx = r.pours.getOrNull(i)
                        lab(p.at?.let(::clock) ?: "물이 거의 빠지면"); Text(p.title(i - 1), color = c.txt, style = head)
                        Text(p.goal, color = c.txt, style = type.displayLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
                        Text("까지 · ${plus(r, i - 1)}", color = c.t2, style = type.titleMedium.copy(fontFeatureSettings = TNUM))
                        p.tip.replace(FLOW_HINT, "").let { if (it.isNotEmpty()) Text(it, color = c.t2, style = body) }
                        Text(p.after.ifEmpty { if (nx == null) "다 부으면 물이 빠지길 기다려요." else nx.at?.let { "다 부으면 ${clock(it)}까지 기다려요." } ?: "물이 거의 빠지면 다음 푸어예요." }, color = c.sub, style = type.bodyMedium)
                    }
                    i == n + 1 -> {
                        lab(r.end.ifEmpty { "드로다운" }); Text("물이 다 빠질 때까지\n기다려요", color = c.txt, style = head)
                        if (r.endMin != null && r.endMax != null) { fact("${clock(r.endMin!!)}보다 빨리 끝나면", "다음엔 곱게"); fact("${clock(r.endMax!!)}보다 늦으면", "다음엔 굵게") }
                        r.bypass?.let { Text("다 빠지면 드리퍼를 빼고, 서버에 뜨거운 물을 ${it.text} 더 부어요.", color = c.t2, style = body) }
                        if (r.drawNote.isNotEmpty()) Text(r.drawNote, color = c.t2, style = body)
                    }
                    else -> {
                        lab("기록 (선택)"); Text("맛은 어땠어요?", color = c.txt, style = head)
                        Chips(listOf("sour" to "시다", "bal" to "좋다", "bitter" to "쓰다"), acid, { acid = if (acid == it) null else it })
                        when (acid) { "sour" -> "다음엔 한 단계 곱게 갈거나 물을 1~2℃ 올려 보세요."; "bitter" -> "다음엔 한 단계 굵게 갈거나 물을 1~2℃ 낮춰 보세요."; "bal" -> "좋아요. 다음에도 그대로 내리면 돼요."; else -> null }?.let { Text(it, color = c.t2, style = type.bodyMedium) }
                        Field("총 시간", time, { time = it; bad = "" }, hint = "예: 2:35 또는 235", max = 5)
                        Field("그라인더", grinder, { grinder = it }, hint = "예: 코만단테 C40", max = 30); Field("분쇄도", setting, { setting = it }, hint = "예: 25", max = 12)
                        Field("물 온도", temp, { temp = it; bad = "" }, hint = "예: 93", unit = "℃", number = true)
                        if (bad.isNotEmpty()) Note(bad, warn = true) else Text("책 기록으로 남아요. 그래프와 점수는 없어요.", color = c.sub, style = type.bodySmall)
                    }
                }
            }
        }
    }
        val i = st.currentPage
        val low = LocalConfiguration.current.run { screenHeightDp < 480 && screenWidthDp >= 560 }
        @Composable fun Timer(m: Modifier) = BookTimerBar(sec, tm.say(i, sec, used, since > 0), used, since > 0, m, { used = false; since = 0; kept = 0.0; sec = 0.0 }) {
            if (since > 0) stop() else { since = now(); if (!used) { used = true; if (i == 0) to(1) } }
        }
    val keys = @Composable {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (low && i < end) Timer(Modifier.weight(3.4f))   // 눕힌 폰: 버튼 옆에
            LineButton(if (i == end) "닫기" else "이전", { if (i == end || i == 0) onClose() else to(i - 1) }, Modifier.weight(1f))
            MainButton(if (i < n + 1) "다음" else if (i == n + 1) "다 내렸어요" else "기록 남기기", {
                if (i < end) to(i + 1) else {
                    val t = parseClock(time); val d = temp.num()
                    if (time.isNotBlank() && t == null) bad = "총 시간은 2:35처럼 적어 주세요" else if (temp.isNotBlank() && (d == null || d !in 60.0..100.0)) bad = "물 온도는 60~100℃로 적어 주세요"
                    else onSave(acid, t, grinder, setting, d)
                }
            }, Modifier.weight(2f))
        }
    }
    val list = @Composable { m: Modifier -> BookList(r, i, m, ::to) }
    var here by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }; val hinge = LocalHinge.current; val two = twoUp()
    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.safeDrawing).onGloballyPositioned { here = it.positionInWindow() }) {
        val t = table(hinge, here); val b = book(hinge, here)
        when {
            // 접어 세움: 위는 읽기만, 아래에 버튼과 순서
            t != null -> Column(Modifier.fillMaxSize().padding(horizontal = EDGE)) {
                Column(Modifier.height(t.at).fillMaxWidth()) { head(); names(); pages(Modifier.weight(1f).fillMaxWidth()) }
                Spacer(Modifier.height(t.gap + 10.dp))
                if (i < end) Timer(Modifier.fillMaxWidth())
                keys(); list(Modifier.weight(1f).fillMaxWidth().padding(bottom = 10.dp))
            }
            two -> Column(Modifier.fillMaxSize()) {
                Column(Modifier.padding(horizontal = EDGE)) {
                    CompositionLocalProvider(LocalPage provides b?.let { it.at - EDGE - 10.dp }) { head() }
                    Box(if (b != null) Modifier.width(b.at - EDGE - 10.dp) else Modifier.fillMaxWidth()) { names() }
                }
                TwoPage(Modifier.weight(1f), { pages(Modifier.weight(1f).fillMaxWidth()); keys() }) { list(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp)); if (i < end) Timer(Modifier.fillMaxWidth().padding(vertical = 10.dp)) else Spacer(Modifier.height(10.dp)) }
            }
            else -> Column(Modifier.fillMaxSize().padding(horizontal = EDGE)) { head(); names(); pages(Modifier.weight(1f).fillMaxWidth()); if (!low && i < end) Timer(Modifier.fillMaxWidth()); keys() }
        }
    }
}

/** 책 옆에 두는 순서. 누르면 그 장으로 */
@Composable
private fun BookList(r: Recipe, now: Int, modifier: Modifier, onPick: (Int) -> Unit) {
    val c = pour; val type = MaterialTheme.typography; val n = r.pours.size
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(c.card).border(1.dp, c.line, RoundedCornerShape(16.dp)).scrolls().padding(horizontal = 16.dp, vertical = 6.dp)) {
        @Composable fun line(i: Int, name: String, sub: String, at: String) {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(i) }.heightIn(min = 52.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(name, color = if (i == now) c.acc else c.txt, style = type.titleSmall); if (sub.isNotEmpty()) Text(sub, color = c.sub, style = type.bodySmall.copy(fontFeatureSettings = TNUM)) }
                Text(at, color = c.txt, style = type.titleSmall.copy(fontFeatureSettings = TNUM))
            }
            if (i <= n) HorizontalDivider(color = c.line)
        }
        r.pours.forEachIndexed { k, p -> line(k + 1, p.title(k), "${p.goal}까지", p.at?.let(::clock).orEmpty()) }
        line(n + 1, "기다리기", if (r.endMin != null && r.endMax != null) "${clock(r.endMin!!)}~${clock(r.endMax!!)}에 끝" else "물이 다 빠질 때까지", "")
    }
}

/** 책 보기 타이머 칸 (웹 #bkTm) */
@Composable
private fun BookTimerBar(sec: Double, say: Pair<String, Tone>, used: Boolean, running: Boolean, modifier: Modifier, onReset: () -> Unit, onTap: () -> Unit) = Capped {
    val c = pour; val type = MaterialTheme.typography
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(c.card).border(1.dp, c.line, RoundedCornerShape(16.dp)).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(clock(sec), Modifier.testTag("bookTimer"), color = c.txt, style = type.headlineLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
            Text(say.first, color = when (say.second) { Tone.GO -> c.acc; Tone.GOOD -> c.green; Tone.LATE -> c.amber; else -> c.t2 }, style = type.bodyMedium.copy(fontFeatureSettings = TNUM))
        }
        if (used && !running) LineButton("처음부터", onReset)
        LineButton(if (!used) "시작" else if (running) "정지" else "이어서", onTap, color = c.acc)
    }
}

/** 진동. 쉬고 울리는 길이(ms)를 번갈아 */
private fun Context.buzz(vararg ms: Long) = runCatching { getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(ms, -1)) }
