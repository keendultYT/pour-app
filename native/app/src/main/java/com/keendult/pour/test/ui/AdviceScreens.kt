package com.keendult.pour.test.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keendult.pour.test.AdvicePage
import com.keendult.pour.test.AdviceViewModel
import com.keendult.pour.test.Capped
import com.keendult.pour.test.ailink.AiKind
import com.keendult.pour.test.ailink.Change
import com.keendult.pour.test.ailink.Counsel
import com.keendult.pour.test.ailink.LinkState
import com.keendult.pour.test.ailink.base
import com.keendult.pour.test.ailink.brief
import com.keendult.pour.test.ailink.counsel
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.n

/** 추출 조언: 내 AI 정하기 → 묻기 → 답. [onTell] = 이상한 답을 의견 보내기에 채움 */
@Composable
fun AdviceScreens(vm: AdviceViewModel, /** PC의 AI 연결 */ link: LinkState, onOffers: () -> Unit, onTurn: () -> Unit, records: List<Record>, beans: List<Bean>, book: List<Recipe>, onRecipe: (Recipe) -> Unit, newId: () -> String, onTell: (String) -> Unit) {
    val p = vm.page; val r = records.find { it.id == vm.id }; val base = remember(r, book) { r?.base(book) }
    LaunchedEffect(p, vm.asking, r == null) { if (r == null && !vm.setting && (p != null || vm.asking)) vm.close() }   // 그 사이 기록을 지움
    TopBack(p != null, vm::back)
    if (p != null && (r != null || vm.setting)) Column(Modifier.fillMaxSize().background(pour.bg).windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::back) { Glyph(Ico.back, "뒤로", tint = pour.txt) }
            Capped { Text(when (p) { AdvicePage.Ways -> "AI 조언 받기"; AdvicePage.Pick -> "조언해 줄 AI"; is AdvicePage.Join -> if (p.kind == AiKind.PC) "내 PC에서 돌리는 AI" else p.kind.label; else -> "AI 조언" }, Modifier.padding(start = 4.dp), color = pour.txt, style = MaterialTheme.typography.titleMedium, maxLines = 1) }
        }
        when (p) {
            AdvicePage.Ways -> if (r != null) Ways(vm, r, link, onOffers, onTurn)
            AdvicePage.Pick -> PickAi(vm, link)
            is AdvicePage.Join -> JoinAi(vm, p.kind)
            AdvicePage.Wait -> Waiting(vm)
            AdvicePage.Show -> if (r != null) Answer(vm, r, base, { c -> c.recipe(r, base!!, newId(), book.map { it.name })?.let { onRecipe(it); vm.saved(r, it) } }, onTell)
        }
    }
    BottomPanel(vm.asking && r != null, vm::shut) { if (r != null) Ask(vm, r, base, remember(r, base, beans, records) { brief(r, base, beans.find { it.id == r.beanId }, records) }) }
}

@Composable
private fun Slab(pad: Int = 14, content: @Composable ColumnScope.() -> Unit) = Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) { Column(Modifier.padding(horizontal = 16.dp, vertical = pad.dp), content = content) }
@Composable
private fun Dim(t: String, modifier: Modifier = Modifier) = Text(t, modifier, color = pour.sub, style = MaterialTheme.typography.bodySmall)
@Composable
private fun Cap(t: String) = Text(t, Modifier.padding(start = 2.dp, top = 8.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall)
@Composable
private fun Tip(t: String) = Text(t, Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), color = pour.txt, style = MaterialTheme.typography.bodyMedium)

/** 아래 단추 한 개나 두 개 */
@Composable
private fun Under(yes: String?, onYes: () -> Unit, on: Boolean = true, no: String? = null, onNo: () -> Unit = {}) = Column {
    HorizontalDivider(color = pour.line)
    val a = @Composable { m: Modifier -> if (no != null) LineButton(no, onNo, m) }; val b = @Composable { m: Modifier -> if (yes != null) MainButton(yes, onYes, m, on) }
    if (twoUp()) TwoPage(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(with(androidx.compose.ui.platform.LocalDensity.current) { 52.sp.toDp() }.coerceAtLeast(52.dp)), { a(Modifier.fillMaxWidth()) }) { b(Modifier.fillMaxWidth()) }
    else Row(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(8.dp)) { if (no != null) a(Modifier.weight(1f)); if (yes != null) b(Modifier.weight(if (no == null) 1f else 1.4f)) }
}

// ---------- 어디서 물을지 ----------
/** PC의 AI에 할 말. 제안을 막아 둔 AI면 말로만 */
internal fun askLine(r: Record, propose: Boolean) = "Pour에서 ${java.text.SimpleDateFormat("M월 d일", java.util.Locale.KOREA).format(java.util.Date(r.date))}에 내린 '${r.name}' 기록을 보고, " + if (propose) "다음 레시피를 제안해 줘." else "다음에 무엇을 바꾸면 좋을지 알려 줘."

@Composable
private fun ColumnScope.Ways(vm: AdviceViewModel, r: Record, link: LinkState, onOffers: () -> Unit, onTurn: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current; var copied by remember(r.id) { mutableStateOf(false) }
    val who = link.pals.map { it.name }.distinct().joinToString(", "); val line = askLine(r, link.pals.any { it.propose })
    Pages(Modifier.weight(1f), {
        if (link.offers.isNotEmpty()) Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { OfferBox(link.offers.size, onOffers) }
        Slab(16) {
            Text("${who}에 물어보기", style = MaterialTheme.typography.titleMedium)
            Dim("PC에서 아래처럼 말해 주세요. 앱이 먼저 말을 걸 수는 없어서 PC에서 시작해요.", Modifier.padding(top = 4.dp))
            SelectionContainer(Modifier.padding(vertical = 12.dp).fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp)) { Text(line, style = MaterialTheme.typography.bodyLarge) }
            if (!link.on) { Dim("PC와의 연결이 꺼져 있어요.", Modifier.padding(bottom = 8.dp)); LineButton("연결 켜기", onTurn, Modifier.fillMaxWidth()) }
            else {
                LineButton(if (copied) "복사했어요" else "문장 복사", { ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("Pour", line)); copied = true }, Modifier.fillMaxWidth())
                Dim(if (!link.wifi) "폰을 PC와 같은 와이파이에 연결해 주세요." else if (link.pals.any { it.propose }) "물어보는 동안 이 화면을 켜 두세요. 제안이 오면 여기에 나와요." else "물어보는 동안 이 화면을 켜 두세요. 답은 PC에 나와요.", Modifier.padding(top = 12.dp))
            }
        }
    }) {
        Slab(16) {
            Text("앱에서 바로 답 받기", style = MaterialTheme.typography.titleMedium)
            Dim("조언해 줄 AI를 한 번 정하면 다음부터는 누르기만 하면 돼요.", Modifier.padding(top = 4.dp, bottom = 14.dp))
            LineButton("AI 정하기", vm::toPick, Modifier.fillMaxWidth())
        }
    }
}

// ---------- 내 AI 정하기 ----------
@Composable
private fun ColumnScope.PickAi(vm: AdviceViewModel, link: LinkState) {
    val one = @Composable { k: AiKind ->
        Surface({ vm.join(k) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) {
            Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Glyph(if (k == AiKind.PC) Ico.screen else Ico.key, null, tint = pour.acc)
                Column(Modifier.weight(1f)) { Text(k.label, style = MaterialTheme.typography.titleSmall); if (k.sub.isNotEmpty()) Dim(k.sub) }
                Glyph(Ico.next, null, tint = pour.sub)
            }
        }
    }
    Pages(Modifier.weight(1f), {
        Tip("내 추출 기록을 고른 AI에 바로 보내요. Pour 서버는 거치지 않아요.")
        vm.ai?.let { a ->
            Cap("지금 쓰는 AI")
            Slab(10) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(a.kind.label, style = MaterialTheme.typography.titleSmall); Dim(a.model.removePrefix("models/")) }; LineButton("연결 지우기", vm::forget) } }
        }
        Cap("API 키로"); Dim("어디서나 돼요. 쓴 만큼 그 회사에 요금을 내고, ChatGPT 같은 앱의 구독과는 별개예요.", Modifier.padding(horizontal = 2.dp))
        listOf(AiKind.GPT, AiKind.GEMINI, AiKind.CLAUDE).forEach { one(it) }
    }) {
        Cap("내 PC에서 돌리는 AI로"); Dim("Ollama나 LM Studio를 깔아 둔 PC가 같은 와이파이에 켜져 있을 때만 돼요. 요금은 없어요.", Modifier.padding(horizontal = 2.dp)); one(AiKind.PC)
        if (link.pals.isNotEmpty()) Tip("PC에 연결해 둔 AI(${link.pals.map { it.name }.distinct().joinToString(", ")})는 여기서 고를 수 없어요. PC에서 물어볼 때만 답해요.")
        Cap("그 밖에"); one(AiKind.OTHER)
    }
}

/** 주소와 키. 키는 가려서 보여 줌 */
@Composable
private fun Typed(label: String, v: String, f: (String) -> Unit, hint: String, secret: Boolean = false) = Column {
    Text(label, Modifier.padding(bottom = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    Box(Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).border(1.dp, pour.line, RoundedCornerShape(12.dp)).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp), Alignment.CenterStart) {
        if (v.isEmpty()) Text(hint, color = pour.ghost, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        BasicTextField(v, { f(it.take(if (secret) 400 else 200)) }, Modifier.fillMaxWidth().semantics { contentDescription = label }, textStyle = MaterialTheme.typography.bodyLarge.copy(color = pour.txt), singleLine = true, cursorBrush = SolidColor(pour.acc),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = if (secret) KeyboardType.Password else KeyboardType.Uri), visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
    }
}

@Composable
private fun ColumnScope.JoinAi(vm: AdviceViewModel, k: AiKind) {
    val pc = k == AiKind.PC
    Pages(Modifier.weight(1f), {
        if (pc) {
            Options(listOf(false to "Ollama", true to "LM Studio"), vm.lm, vm::program)
            Slab {
                Text("PC에서 한 번만", Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
                (if (vm.lm) listOf("LM Studio에서 모델을 받고 서버를 켜요.", "서버 설정(Server Settings)에서 Serve on Local Network를 켜요.") else listOf("Ollama에서 모델을 받고 설정(Settings)을 열어요.", "Expose Ollama to the network를 켜요."))
                    .plus("PC와 폰을 같은 와이파이에 연결해요.").forEachIndexed { i, t -> Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) { Text("${i + 1}", color = pour.sub, style = MaterialTheme.typography.titleSmall); Text(t, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium) } }
            }
            if (vm.manual) { Typed("PC의 와이파이 주소", vm.addr, vm::addr, "192.168.0.10"); Dim("윈도우는 설정의 네트워크 및 인터넷에서 연결된 Wi-Fi의 IPv4 주소예요.", Modifier.padding(horizontal = 2.dp)) }
            if (vm.locked) { Typed("API 키", vm.key, vm::key, "키 붙여 넣기", true); Dim("이 PC의 프로그램이 키를 확인하게 돼 있어요. 키는 이 폰에만 암호로 바꿔 저장해요.", Modifier.padding(horizontal = 2.dp)) }
        } else {
            if (k.typed) Typed("주소", vm.addr, vm::addr, "https://")
            Typed(if (k == AiKind.OTHER) "API 키 (없으면 비워 둬요)" else "API 키", vm.key, vm::key, "키 붙여 넣기", true)
            if (k.desk.isNotEmpty()) Dim("API 키는 ${k.desk}에서 만들어요. ${k.who} 앱 구독과는 별개라, 유료 모델은 거기서 따로 충전해야 해요.", Modifier.padding(horizontal = 2.dp))
            Dim("키는 이 폰에만 암호로 바꿔 저장해요. 백업 파일에는 넣지 않아요.", Modifier.padding(horizontal = 2.dp))
        }
        if (vm.error.isNotEmpty()) Text(vm.error, Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = pour.red, style = MaterialTheme.typography.bodyMedium)
    }) {
        if (vm.models.isEmpty() && vm.found.size > 1) { Cap("찾았어요. 내 PC를 골라 주세요"); vm.found.forEach { a -> LineButton(a.substringBefore(':'), { vm.take(a) }, Modifier.fillMaxWidth()) } }
        if (vm.models.isNotEmpty()) {
            Cap("연결됐어요. 모델을 골라 주세요")
            Slab(0) { vm.models.forEachIndexed { i, (_, name) ->
                if (i > 0) HorizontalDivider(color = pour.line)
                Row(Modifier.fillMaxWidth().selectable(vm.pick == i, role = Role.RadioButton) { vm.pick = i }.heightIn(min = 52.dp).padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); if (vm.pick == i) Glyph(Ico.check, null, tint = pour.acc) }
            } }
            Dim(if (pc) "작은 모델은 엉뚱한 답을 할 때가 더 많아요." else "모델마다 요금이 달라요.", Modifier.padding(horizontal = 2.dp))
        }
    }
    val seek = pc && !vm.manual && !(vm.locked && vm.addr.isNotEmpty())
    if (vm.models.isEmpty()) Under(if (vm.busy) (if (seek) "찾고 있어요" else "확인하고 있어요") else if (!seek) "연결 확인" else if (vm.error.isEmpty() && vm.found.isEmpty()) "내 PC 찾기" else "다시 찾기", if (seek) vm::find else vm::check, !vm.busy, if (seek) "주소 직접 넣기" else if (pc) "내 PC 찾기" else null, if (seek) vm::byHand else vm::find) else Under("이 AI로 정하기", vm::use)
}

// ---------- 묻기 ----------
@Composable
private fun Ask(vm: AdviceViewModel, r: Record, base: Recipe?, lines: List<String>) {
    var all by rememberSaveable(r.id) { mutableStateOf(false) }
    PanelTitle("${vm.who}에 물어보기")
    if (r.acid == null && r.body == null) Text("맛을 아직 안 골랐어요. 맛 방향을 고르고 물으면 맛에 맞춰 답할 수 있어요.", Modifier.padding(top = 14.dp).fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), color = pour.txt, style = MaterialTheme.typography.bodyMedium)
    Field("더 묻고 싶은 것 (안 적어도 돼요)", vm.question, { vm.question = it }, Modifier.padding(top = 16.dp), "단맛을 더 내고 싶어요", max = 200)
    Row(Modifier.padding(top = 10.dp).fillMaxWidth().toggleable(all, role = Role.Button, onValueChange = { all = it }).heightIn(min = 52.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text("보내는 것", style = MaterialTheme.typography.titleSmall); val k = lines.count { it.startsWith("같은 원두 ") }; Dim("이번 추출과 레시피, 원두" + if (k > 0) ", 같은 원두 기록 ${k}개" else "") }
        Text(if (all) "접기" else "보기", color = pour.acc, style = MaterialTheme.typography.titleSmall)
    }
    if (all) Column(Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), Arrangement.spacedBy(6.dp)) { lines.forEach { Text(it, color = pour.t2, style = MaterialTheme.typography.bodySmall) }; Dim("사진, 닉네임, 메모는 보내지 않아요.") }
    MainButton("조언 받기", { vm.send(r, base, lines) }, Modifier.fillMaxWidth().padding(top = 14.dp))
    TextButton(vm::change, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp).heightIn(min = 48.dp)) { Text("다른 AI로 바꾸기", color = pour.t2, style = MaterialTheme.typography.titleSmall) }
}
private fun Modifier.align(a: Alignment.Horizontal) = fillMaxWidth().wrapContentWidth(a)

@Composable
private fun ColumnScope.Waiting(vm: AdviceViewModel) {
    Box(Modifier.weight(1f).fillMaxWidth()) { Column(Modifier.onePage().fillMaxSize().scrolls().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = pour.acc, trackColor = pour.line)
        Text("${vm.who}가 읽고 있어요", Modifier.padding(top = 20.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = pour.txt, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (vm.ai?.kind?.typed == true) Text("집에서 돌리는 AI는 1분 넘게 걸리기도 해요.", Modifier.padding(top = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    } }
    Under(null, {}, no = "그만두기", onNo = vm::back)
}

// ---------- 답 ----------
@Composable
private fun ColumnScope.Answer(vm: AdviceViewModel, r: Record, base: Recipe?, onSave: (Counsel) -> Unit, onTell: (String) -> Unit) {
    val f = vm.fail; val raw = vm.raw; val c = remember(r) { r.counsel }
    val report = @Composable { who: String, t: String -> TextButton({ onTell("AI 조언이 이상해요.\nAI: $who\n답: $t") }, Modifier.heightIn(min = 48.dp)) { Text("이상한 답 알리기", color = pour.t2, style = MaterialTheme.typography.titleSmall) } }
    if (f != null) {
        val pc = f.away && vm.ai?.kind == AiKind.PC
        Pages(Modifier.weight(1f), { Slab {
            Text(f.message.orEmpty(), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmall)
            if (pc) listOf("PC가 켜져 있고 AI 프로그램이 열려 있는지", "폰과 PC가 같은 와이파이인지", "PC 주소가 바뀌지 않았는지").forEach { Dim("· $it", Modifier.padding(top = 6.dp)) }
        } }) {}
        Under("다시 묻기", vm::begin, no = "연결 설정", onNo = vm::rejoin); return
    }
    if (raw != null) {
        Pages(Modifier.weight(1f), {
            Tip("답을 레시피로 바꾸지 못해서 글만 보여 드려요. 이 답은 레시피로 저장할 수 없어요.")
            Slab { SelectionContainer { Text(raw, style = MaterialTheme.typography.bodyMedium) } }
        }) { Dim("AI가 적은 내용이라 틀릴 수 있어요.", Modifier.padding(horizontal = 2.dp)); report(vm.who, raw) }
        Under("다시 묻기", vm::begin); return
    }
    if (c == null) return
    Pages(Modifier.weight(1f), {
        Text(c.head, Modifier.padding(horizontal = 2.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = pour.txt, style = MaterialTheme.typography.titleLarge)
        if (c.answer.isNotEmpty()) Slab { Text(c.answer, style = MaterialTheme.typography.bodyMedium) }
        if (c.changes.isNotEmpty()) { Cap("바꿀 것"); c.changes.forEach { Swap(it) } }
    }) {
        Keep(r, base, c)
        Dim("${c.who}가 적은 내용이라 틀릴 수 있어요.", Modifier.padding(horizontal = 2.dp))
        report(c.who, (listOf(c.head) + c.changes.map { "${it.label} ${it.from} → ${it.to}: ${it.why}" } + c.answer).filter { it.isNotEmpty() }.joinToString("\n"))
    }
    if (base != null && c.changes.isNotEmpty()) Under(if (c.saved != null) "저장했어요" else "다음 레시피로 저장", { onSave(c) }, c.saved == null, "다시 묻기", vm::begin) else Under(null, {}, no = "다시 묻기", onNo = vm::begin)
}

@Composable
private fun Swap(c: Change) = Slab {
    if (c.what == "pours") { Text(c.label, color = pour.sub, style = MaterialTheme.typography.bodyMedium); Steps(c.pours.map { (t, g) -> Triple(t, "", g) }) }
    else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(c.label, color = pour.sub, style = MaterialTheme.typography.bodyMedium)
        Text(androidx.compose.ui.text.buildAnnotatedString { if (c.from.isNotEmpty()) append("${c.from} → "); pushStyle(androidx.compose.ui.text.SpanStyle(color = pour.acc)); append(c.to) }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End)
    }
    Text(c.why, Modifier.padding(top = 8.dp), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Keep(r: Record, base: Recipe?, c: Counsel) {
    fun same(k: String) = c.changes.none { it.what == k }
    val l = listOfNotNull(r.setting?.takeIf { same("grind") }?.let { "분쇄도" to it }, r.tempC?.takeIf { same("temp") }?.let { "온도" to "${it.n()}℃" }, r.dose?.takeIf { same("dose") && it > 0 }?.let { "원두" to "${it.n()}g" })
    val p = base?.takeIf { same("pours") }?.pours; if (l.isEmpty() && p == null) return
    Cap(if (c.changes.isEmpty()) "지금 레시피" else "그대로 둘 것")
    Slab {
        l.forEach { (k, v) -> Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(12.dp)) { Text(k, color = pour.sub, style = MaterialTheme.typography.bodyMedium); Text(v, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End) } }
        if (p != null) Steps(p.map { Triple(it.at, it.name, it.target) })
    }
}

/** 시각 · 이름 · 누적 g */
@Composable
private fun Steps(l: List<Triple<Double?, String, Double>>) = Column(Modifier.padding(top = 4.dp)) {
    val num = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    l.forEach { (t, name, g) -> Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(12.dp)) { Text(t?.let(::clock) ?: "이어서", style = num); Text(name, Modifier.weight(1f), color = pour.sub, style = MaterialTheme.typography.bodyMedium); Text("${g.n()}g", style = num) } }
}
