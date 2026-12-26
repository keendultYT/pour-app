package com.keendult.pour.test.ui

import androidx.compose.ui.platform.LocalWindowInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.keendult.pour.test.BrewViewModel
import com.keendult.pour.test.PrepUi
import com.keendult.pour.test.ScaleUi
import com.keendult.pour.test.Setup
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Book
import com.keendult.pour.test.data.Tds
import com.keendult.pour.test.data.GrindRec
import com.keendult.pour.test.data.Pack
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.St
import com.keendult.pour.test.data.Water
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.grinders
import com.keendult.pour.test.data.n
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.Prep.Key
import com.keendult.pour.test.scale.ScaleState
import com.keendult.pour.test.scale.Tone
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** 레시피의 단계들 (웹 buildCards) */
data class Card(val tag: String, val title: String, val goal: String, val body: String, val after: String = "")

fun cardsOf(r: Recipe): List<Card> = buildList {
    add(Card("준비", "세팅", listOf("원두 ${r.dose.n()}g", "물 ${r.pourWater.n()}g", r.tempText).filter { it.isNotEmpty() }.joinToString(" · "), r.prep, if (r.water == null) Recipe.RINSE else ""))
    r.pours.forEachIndexed { i, p ->
        val prev = if (i > 0) r.pours[i - 1].target else 0.0
        add(Card("${i + 1}/${r.pours.size}", p.name.ifEmpty { "${i + 1}차 푸어" }, "${p.goal} (+${(p.target - prev).n()}${p.targetMax?.let { "~${(it - prev).n()}" } ?: ""}g) · ${p.at?.let(::clock) ?: "물이 거의 빠지면"}", p.tip, if (p.after.isEmpty()) "" else "붓고 나서 · ${p.after}"))
    }
    add(Card("마무리", "드로다운", (if (r.end.isNotEmpty()) "목표 ${r.end}" else "다 내려갈 때까지") + if (r.bypass != null) " · 다 빠지면 드리퍼를 빼요" else "", r.drawNote.ifEmpty { "물이 다 빠질 때까지 기다려요. 목표보다 많이 빠르면 한 단계 곱게, 많이 늦으면 한 단계 굵게 맞춰요." }))
    r.bypass?.let { add(Card("가수", "물 더하기", "${it.text} · 서버에 바로", "드리퍼를 뺀 서버에 뜨거운 물을 바로 부어요. 화면 숫자는 더한 물의 양이에요. 다 붓고 잠깐 멈추면 끝나요.")) }
}

class BrewPicks(val bean: () -> Unit = {}, val mix: (Double) -> Unit = {}, val water: () -> Unit = {}, val scale: () -> Unit = {}, /** 듀얼 목표 커피액 (null = 레시피 값) */ val coffee: (Double?) -> Unit = {}, /** 그 원두의 로스터리 권장 레시피로 */ val roast: (Bean) -> Unit = {})

/** 레시피북에서 내리기 전체 화면 */
@Composable
fun BrewScreen(vm: BrewViewModel, book: Book, scale: ScaleState, beans: List<Bean>, waters: List<Water>, records: List<Record>, picks: BrewPicks, hinge: Hinge? = LocalHinge.current, onSaved: () -> Unit = {}, result: @Composable (Record) -> Unit = {}) {
    val r = vm.recipe ?: return
    var quit by rememberSaveable { mutableStateOf(false) }
    val done = vm.result?.let { id -> records.find { it.id == id } }
    fun leave() { if (vm.result != null || vm.prepUi?.let { it.step == 0 } == true) vm.close() else quit = true }
    BackHandler { if (done != null) onSaved(); leave() }
    Box(Modifier.fillMaxSize().background(pour.bg)) {
        val p = vm.prepUi; val u = vm.ui
        if (done != null) Safe { result(done) }
        else if (p != null) PrepScreen(vm, r, book, p, scale, beans, waters, records, picks, hinge, ::leave)
        else if (u != null) Safe { PourScreen(u, scale, vm.at, vm::time, PourActions(vm::zero, vm::pause, vm::stop, vm::back, ::leave, picks.scale), hinge, vm.setup.temp, listOfNotNull(beans.find { it.id == vm.setup.bean }?.label, listOf(vm.setup.grinder, vm.setup.setting).filter { it.isNotEmpty() }.joinToString(" ").takeIf { vm.setup.setting.isNotEmpty() }, waters.find { it.id == vm.setup.water }?.name).joinToString(" · ").ifEmpty { "원두와 분쇄도는 끝나고 넣어도 돼요" }, vm.goal?.let { it to vm.filled }) }
    }
    vm.askDose?.let { d -> if (!quit) DoseDialog(r, d, vm::ratio) }
    if (quit) AskDialog("그만 내릴까요?", if (vm.active) "지금까지 부은 것은 기록하지 않아요." else "준비하면서 측정한 무게는 지워져요.", "그만두기", vm::close) { quit = false }
}

/** 상태 줄과 아래 막대를 피한 자리. 떠오르는 창은 이 밖에 둬야 뒤가 끝까지 어두워짐 */
@Composable
private fun Safe(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { content() }

// ---------- 준비 ----------
private class PrepSay(val text: String, val unit: String, val under: String, val turn: Double, val live: String)

private fun saying(p: PrepUi, r: Recipe): PrepSay {
    val w = p.weight; val got = p.bean?.let { "원두 ${it.g()}g" }.orEmpty()
    return when (p.key) {
        Key.BEANS -> PrepSay("다 담고 컵을 내리면 넘어가요", "원두(g)", "목표 ${p.goal.n()}g", (w / p.goal).coerceIn(0.0, 1.0), "")
        Key.SERVER -> PrepSay(if (r.ice > 0) "얼음 ${r.ice.n()}g을 넣은 서버를 올려요." else "빈 서버를 올려요.", "무게(g)", "서버", 0.0, got)
        Key.DRIPPER -> PrepSay("필터를 끼운 드리퍼를 서버 위에 올려요.", "무게(g)", "드리퍼", 0.0, p.serverW?.let { "서버 ${it.g()}g" }.orEmpty())
        Key.RINSE -> PrepSay("뜨거운 물로 필터를 적시고 물은 버려요. 다시 올리면 0으로 맞춰요.", "무게(g)", "린싱", 0.0, p.dripperW?.let { "드리퍼 ${it.g()}g" }.orEmpty())
        Key.DOSE -> PrepSay("갈린 가루를 드리퍼에 넣어요. 무게가 멈추면 넘어가요.", "가루(g)", "목표 ${(p.bean ?: p.goal).n()}g", (w / (p.bean ?: p.goal)).coerceIn(0.0, 1.0), "")
        Key.WDT -> PrepSay("저은 뒤 드리퍼를 살짝 들어 탁탁 쳐요. 내려놓으면 넘어가요.", "무게(g)", "베드 정리", 0.0, p.grounds?.let { "가루 ${it.g()}g" + (p.bean?.let { b -> if (abs(b - it) >= .1) " · 원두보다 ${abs(b - it).g()}g ${if (it < b) "적어요" else "많아요"}" else "" } ?: "") }.orEmpty())
    }
}

/** 이번에 고른 것과 거기서 나온 값 */
private class Look(val b: Bean?, val x: Pack?, val w: Water?, val set: Setup, val rec: GrindRec?, val um: Int?, val est: Tds?, val short: Double, val mix: Bean?) {
    val grind = listOf(set.grinder, set.setting).filter { it.isNotEmpty() }.joinToString(" ")
    val none get() = b == null && w == null && set.setting.isEmpty()
}

@Composable
private fun look(vm: BrewViewModel, r: Recipe, book: Book, p: PrepUi, beans: List<Bean>, waters: List<Water>, records: List<Record>): Look {
    val s = vm.setup; val b = beans.find { it.id == s.bean }; val x = b?.pack(s.pack); val w = waters.find { it.id == s.water }; val um = vm.um()
    val full = s.grinder.isNotEmpty() && s.setting.isNotEmpty() && s.temp != null && w != null
    val e = remember(s, p.dose, r, records.size, beans, waters) { if (full) vm.forecast(p.dose)?.let { vm.model(book).est(it) } else null }
    return Look(b, x, w, s, vm.advice(), um, e, if (b != null && x == null) vm.shortOf(b, p.dose) else 0.0, beans.find { it.id == s.mix })
}

@Composable
private fun PrepScreen(vm: BrewViewModel, r: Recipe, book: Book, p: PrepUi, scale: ScaleState, beans: List<Bean>, waters: List<Water>, records: List<Record>, picks: BrewPicks, hinge: Hinge?, leave: () -> Unit) {
    val s = saying(p, r); val k = look(vm, r, book, p, beans, waters, records); val first = p.key == Key.BEANS
    var guide by rememberSaveable { mutableStateOf(false) }; var typing by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }; var part by rememberSaveable { mutableStateOf("bean") }; var from by remember { mutableStateOf<Rect?>(null) }
    fun open(a: String, at: Rect?) { part = a; from = at; sheet = a }
    val carry = LocalCarry.current; SideEffect { carry.weight = if (p.alive) p.weight.toFloat() else 0f; carry.turn = s.turn.toFloat(); carry.at = android.os.SystemClock.uptimeMillis() }
    val duo = scale.mug?.link == Link.ON
    val dial = @Composable { m: Modifier -> NumberDial("", if (p.alive) shown(p.weight) else "-", s.unit, s.under, s.turn, p.alive, m) }
    val say = @Composable {
        Column(Modifier.fillMaxWidth().widthIn(max = 520.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
            val m = if (!p.connected) "저울이 없으면 아래 버튼으로 넘어가요" else if (!p.alive) "저울에서 무게가 안 와요" else s.live
            if (first) {
                if (k.short > 0 && k.mix == null) Alert("원두가 ${k.short.n()}g 모자라요", "섞을 원두 고르기") { picks.mix(k.short) }
                else Text(m.ifEmpty { s.text }, color = pour.txt, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            } else {
                Text(p.key.title, color = pour.txt, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(s.text, color = pour.t2, style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Paragraph), textAlign = TextAlign.Center)
                if (m.isNotEmpty()) Text(m, color = if (p.alive) pour.acc else pour.sub, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
    val amount = @Composable { m: Modifier -> Stepper("원두 양 ${p.goal.n()}g", "원두 양", { vm.goal(ceil(p.goal) - 1) }, { vm.goal(floor(p.goal) + 1) }, m.fillMaxWidth().widthIn(max = 520.dp), card = true) { typing = true } }
    val low = @Composable {
        Column(Modifier.fillMaxWidth().widthIn(max = 520.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton("이전", { if (p.step > 0) vm.back() else leave() }, Modifier.weight(1f))
                LineButton("영점", vm::zero, Modifier.weight(1f), enabled = p.alive)
                if (p.key == Key.DOSE || p.key == Key.SERVER || p.key == Key.DRIPPER) LineButton("건너뛰기", vm::next, Modifier.weight(1.6f))
                else MainButton(when (p.key) { Key.RINSE -> "린싱 끝"; else -> if (p.step == p.count - 1) "붓기로" else "다음" }, vm::next, Modifier.weight(1.6f))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                TextButton({ guide = true }) { Text("레시피 보기", color = pour.t2) }
                TextButton(vm::skipAll) { Text("준비 건너뛰기", color = pour.t2) }
            }
        }
    }
    var aims by rememberSaveable { mutableStateOf(false) }
    val aim = @Composable { m: Modifier -> if (first && vm.offers.isNotEmpty()) GoalCard(vm.goal, m) { aims = true } }
    val head = @Composable { StageHead(r.name, vm.plan(p.dose).let { q -> listOf("원두 ${(p.grounds ?: p.goal).n()}g", "물 ${(q ?: r).pourWater.n()}g", vm.setup.temp?.let { "${it.n()}℃" }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ") }, leave) { ScaleChip(scale, picks.scale, Modifier.widthIn(max = 170.dp)) } }
    val bar = @Composable { StepBar(p.keys.map { it.short }, p.step) }
    val details = @Composable { Details(vm, r, p, k, records, beans, picks, duo) }
    Safe { StageFrame(
        head, bar, { dial(it) }, { t -> say(); if (first && !t) amount(Modifier) }, { t -> if (first && t) amount(Modifier); low() },
        { m, t -> Surface(m, shape = RoundedCornerShape(16.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) { Column(Modifier.scrolls().padding(horizontal = 18.dp, vertical = if (t) 6.dp else 0.dp)) { aim(Modifier.padding(top = if (t) 6.dp else 16.dp)); if (t) Lines(k, true, Modifier, ::open) else details() } } },
        sayMin = 96.dp, hinge = hinge,
    ) {
        val w = maxWidth; val h = maxHeight
        when {
            w > h && w >= 560.dp && h < 480.dp -> Row(Modifier.fillMaxSize().padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(20.dp)) {
                dial(Modifier.fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(6.dp)) {
                    head(); bar()
                    Column(Modifier.weight(1f).fillMaxWidth().scrolls(), Arrangement.spacedBy(10.dp)) { say(); if (first) amount(Modifier); aim(Modifier); details() }
                    low()
                }
            }
            else -> Column(Modifier.fillMaxSize().padding(horizontal = EDGE).padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                head(); bar(); Stand {
            Spacer(Modifier.height(STAGE_GAP)); dial(Modifier.size(stageDial()))
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp)) {
                    Column(Modifier.fillMaxWidth().scrolls().heightIn(min = maxHeight), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { say(); if (first) amount(Modifier.padding(top = 8.dp)) }
                        aim(Modifier.widthIn(max = 520.dp).padding(top = 12.dp))
                        Lines(k, first, Modifier.widthIn(max = 520.dp).padding(top = 8.dp, bottom = 6.dp), ::open)
                    }
                }
                low()
            } }
        }
    }
    }
    PopPanel(sheet != null, from, "이번 추출", "${if (p.alive) shown(p.weight) else "-"}g", { sheet = null }) {
        val st = rememberScrollState(); val tops = remember { mutableStateMapOf<String, Int>() }
        LaunchedEffect(sheet) { if (sheet != null) { withFrameNanos { }; st.scrollTo(tops[part] ?: 0) } }
        Column(Modifier.weight(1f, fill = false).scrolls(st).padding(horizontal = 20.dp)) { Details(vm, r, p, k, records, beans, picks, duo) { a, y -> tops[a] = y } }
        MainButton("확인", { sheet = null }, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp))
    }
    BottomPanel(aims, { aims = false }) { GoalPicker(vm.offers, vm.goal) { vm.aim(it); aims = false } }
    BottomPanel(guide, { guide = false }) {
        PanelTitle(r.name); cardsOf(r).forEach { StepCard(it, "", Modifier.padding(top = 14.dp)) }
        LineButton("닫기", { guide = false }, Modifier.fillMaxWidth().padding(top = 16.dp))
    }
    if (typing) NumberDialog("원두 양", p.goal.n(), "g", "물은 레시피대로예요. 가루를 넣고 1g 넘게 다르면 물을 어떻게 할지 물어봐요.", { v -> if (v != null && v > 0) vm.goal(v) }, { typing = false })
}

/** 확정된 원두 양이 레시피와 다를 때. 물을 정해야 붓기로 넘어가서 바깥을 눌러도 안 닫힘 */
@Composable
private fun DoseDialog(r: Recipe, d: Double, f: (Boolean) -> Unit) = androidx.compose.material3.AlertDialog(
    {}, containerColor = pour.card, title = { Text("원두가 ${d.n()}g이에요", style = MaterialTheme.typography.titleMedium) },
    text = { Text("레시피보다 ${abs(d - r.dose).n()}g ${if (d > r.dose) "많아요" else "적어요"}. 물을 어떻게 할까요?", color = pour.t2, style = MaterialTheme.typography.bodyLarge) },
    confirmButton = {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            MainButton("레시피대로 ${r.pourWater.n()}g", { f(false) }, Modifier.fillMaxWidth()); LineButton("비율에 맞춰 ${r.of(d).pourWater.n()}g", { f(true) }, Modifier.fillMaxWidth())
        }
    },
)

@Composable
private fun Alert(text: String, label: String, f: () -> Unit) = Row(
    Modifier.fillMaxWidth().border(1.dp, pour.acc, RoundedCornerShape(12.dp)).padding(start = 14.dp, end = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall)
    TextButton(f) { Text(label, color = pour.acc, style = MaterialTheme.typography.titleSmall) }
}

/** 고른 것 네 줄. 준비 내내 버튼 바로 위 같은 자리. 아무것도 안 골랐으면 계량에서만 세 줄, 그 뒤는 한 줄 */
@Composable
private fun Lines(k: Look, first: Boolean, modifier: Modifier, open: (String, Rect?) -> Unit) = Column(modifier.fillMaxWidth()) {
    if (k.none && !first) { Line("", "원두 · 분쇄도 · 물 고르기", "", false, true) { open("bean", it) }; return@Column }
    Line("원두", k.b?.let { it.label + (k.mix?.let { m -> " + ${m.label}" } ?: "") } ?: "고르기", k.b?.let { b -> k.x?.let { "${packName(it)} ${it.no}번 · ${it.g.n()}g" } ?: "${b.days()} · ${b.left.n()}g 남음" }.orEmpty(), k.b == null) { open("bean", it) }
    Line("분쇄도", if (k.set.setting.isEmpty()) "적기" else k.grind, if (k.set.setting.isNotEmpty() && k.set.setting == k.rec?.set) "추천" else if (k.set.setting.isEmpty() && k.rec == null) "" else k.um?.let { "약 ${it}µm" }.orEmpty(), k.set.setting.isEmpty()) { open("grind", it) }
    Line("물", listOfNotNull(k.w?.name ?: "고르기", k.set.temp?.takeIf { k.w != null }?.let { "${it.n()}℃" }).joinToString(" · "), k.set.temp?.takeIf { k.w == null }?.let { "${it.n()}℃" }.orEmpty(), k.w == null, !k.none) { open("water", it) }
    if (k.none) Text("안 골라도 돼요. 기록에서 나중에 넣을 수 있어요", Modifier.fillMaxWidth().padding(vertical = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    else Line("농도", k.est?.let { "${it.tds.f2()}%" } ?: "-", if (k.est != null) "예상" else if (com.keendult.pour.test.tight()) "" else "분쇄도와 물을 넣으면 나와요", false, false) { open("cup", it) }
}

@Composable
private fun Line(name: String, value: String, note: String, empty: Boolean, rule: Boolean = true, f: (Rect?) -> Unit) {
    var at by remember { mutableStateOf<Rect?>(null) }
    Column(Modifier.onGloballyPositioned { at = it.boundsInWindow() }) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { f(at) }.heightIn(min = 41.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (name.isNotEmpty()) Text(name, Modifier.width(48.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)), color = pour.sub, style = MaterialTheme.typography.bodySmall)
            val main = @Composable { m: Modifier -> Text(value, m, color = if (empty) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            // 글자가 크고 덧붙임이 길면 두 줄로 (이름이 '…'만 남지 않게)
            if (note.length > 9 && LocalDensity.current.fontScale > 1.2f) Column(Modifier.weight(1f).padding(vertical = 6.dp)) { main(Modifier); Text(note, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            else Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                main(Modifier.weight(1f, fill = false))
                if (note.isNotEmpty()) Text(note, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
            }
            Glyph(Ico.next, null, 18.dp, pour.sub)
        }
        if (rule) Box(Modifier.fillMaxWidth().height(1.dp).background(pour.line))
    }
}

/** 고르고 자세히 보는 칸들. 폰에서는 떠오르는 창, 넓은 화면에서는 오른쪽 칸에 늘 보임 */
@Composable
private fun Details(vm: BrewViewModel, r: Recipe, p: PrepUi, k: Look, records: List<Record>, beans: List<Bean>, picks: BrewPicks, duo: Boolean, top: (String, Int) -> Unit = { _, _ -> }) {
    val s = k.set; val b = k.b; val bold = MaterialTheme.typography.titleSmall; val small = MaterialTheme.typography.bodySmall
    var typing by rememberSaveable { mutableIntStateOf(0) }; var grind by rememberSaveable { mutableStateOf(false) }
    val last = remember(s.bean, s.grinder, records) { if (s.bean == null) null else records.filter { it.beanId == s.bean && it.setting != null && (s.grinder.isEmpty() || it.grinder == s.grinder) }.maxByOrNull { it.date } }
    Column(Modifier.fillMaxWidth()) {
        Part("원두", if (b == null) "전체 보기" else "바꾸기", picks.bean, { top("bean", it) }) {
            if (b == null) {
                val seen = remember(records, beans) { records.sortedByDescending { it.date }.mapNotNull { it.beanId }.distinct().mapNotNull { i -> beans.find { it.id == i && it.left > 0 } }.ifEmpty { beans.filter { it.left > 0 } }.take(3) }
                if (seen.isEmpty()) Text("고르면 그 원두 기록으로 분쇄도를 추천해요.", color = pour.sub, style = small)
                else { Text("눌러서 바로 고르기", color = pour.sub, style = small); seen.forEach { x -> Line("", x.label, "${x.days()} · ${x.left.n()}g", false) { vm.pickBean(x.id, 0) } } }
            } else {
                Text(b.label, style = bold); if (b.sub.isNotEmpty()) Text(b.sub, color = pour.t2, style = small)
                if (k.x == null && b.left > 0) AgeBar(b, Modifier.fillMaxWidth().padding(vertical = 4.dp))
                Text(k.x?.let { "${packName(it)} ${it.no}번 · ${it.g.n()}g · 끝나면 이 소분이 빠져요" } ?: ("${b.days()} · ${b.left.n()}g 남음" + if (b.status() == St.RESTING) " · 디개싱 중이라 물이 조금 늦게 빠질 수 있어요" else ""), color = pour.sub, style = small)
                val mine = listOf("r", "f").map { com.keendult.pour.test.data.placeName(it) to b.live(it).size }.filter { it.second > 0 }
                if (k.x == null && mine.isNotEmpty()) LineButton("소분에서 고르기 · " + mine.joinToString(" · ") { "${it.first} ${it.second}개" }, picks.bean, Modifier.fillMaxWidth().padding(top = 8.dp))
                if (r.id != "roast:${b.id}" && b.card?.recipe(b) != null) LineButton("로스터리 권장 레시피로 바꾸기", { picks.roast(b) }, Modifier.fillMaxWidth().padding(top = 8.dp))
                if (k.short > 0) PickRow(k.mix?.let { "섞을 원두 · ${it.label}" } ?: "섞을 원두 고르기", if (k.mix == null) "${k.short.n()}g 모자라요 · 안 섞으면 있는 만큼만 빠져요" else "모자란 ${k.short.n()}g을 여기서 빼요", k.mix == null, { picks.mix(k.short) }, Modifier.padding(top = 8.dp))
            }
        }
        Part("분쇄도", if (s.setting.isEmpty()) "적기" else "바꾸기", { grind = true }, { top("grind", it) }) {
            if (k.grind.isNotEmpty()) Text(k.grind, style = bold)
            Text(when { k.rec != null -> (if (k.rec.note) "상당히 굵게. " else if (k.rec.set != null) "추천 ${k.rec.set}. " else "추천 ${k.rec.um}µm. ") + k.rec.why; r.grindNote.isNotEmpty() -> "상당히 굵게. ${r.grindNote}"; else -> "어디에 맞출지 모르겠다면 그라인더를 골라 보세요. 시작할 곳을 알려 줘요." }, color = pour.t2, style = small)
            Three(listOfNotNull(k.um?.let { "입자(D50)" to "약 ${it}µm" }, last?.setting?.let { "지난번" to it }, when (last?.acid) { "sour" -> "시었어요"; "bal" -> "좋았어요"; "bitter" -> "썼어요"; else -> null }?.let { "지난번 맛" to it }))
            val m = com.keendult.pour.test.data.Mills.find(s.grinder)
            if (r.grindNote.isEmpty() && (m != null || s.setting.isEmpty())) LineButton(if (m != null) "다이얼로 맞추기" else if (s.grinder.isEmpty()) "그라인더 고르기" else "시작 분쇄도 찾기", { vm.startAt() }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        Part("물", if (k.w == null) "고르기" else "바꾸기", picks.water, { top("water", it) }) {
            k.w?.let { Text(it.name, style = bold) }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text("물 온도" + if (r.tempText.isNotEmpty()) "\n레시피 ${r.tempText}" else "", Modifier.weight(1f), color = pour.t2, style = small)
                Stepper(s.temp?.let { "${it.n()}℃" } ?: "적기", "물 온도", { vm.temp((s.temp ?: 93.0) - 1) }, { vm.temp((s.temp ?: 91.0) + 1) }, Modifier.weight(1.3f)) { typing = 2 }
            }
        }
        Part("예상", "", {}, { top("cup", it) }) {
            val e = k.est; val cup = vm.forecast(p.dose)?.let { it.water - it.dose * com.keendult.pour.test.data.absorbOf(records) + it.bypass }
            Three(listOfNotNull(e?.let { "농도" to "${it.tds.f2()}%" }, e?.let { "수율" to "${it.ey.g()}%" }, cup?.takeIf { it > 0 }?.let { "커피 양" to "약 ${Math.round(it)}g" }))
            Text(if (e == null) "분쇄도, 물, 물 온도를 넣으면 농도를 미리 보여 줘요." else "농도 ${e.lo.f2()}~${e.hi.f2()}% 사이 · " + (if (e.times > 0) "내 측정 ${e.times}번으로 보정" else "짐작") + if (k.um == null) " · 분쇄도는 입자 분석 기록이 있어야 반영" else "", Modifier.padding(top = 4.dp), color = pour.sub, style = small)
        }
        if (duo || vm.band != null) PickRow(vm.band?.let { (a, z) -> "목표 커피액 ${a.n()}${if (z > a) "~${z.n()}" else ""}g" } ?: "목표 커피액 정하기", "컵 저울에 닿으면 진동으로 알려 줘요", vm.band == null, { typing = 3 }, Modifier.padding(vertical = 6.dp))
        Toggle("다음부터 린싱 건너뛰기", "필터를 미리 적셔 두는 경우에 켜요", vm.noRinse, vm::rinseOff)
        Spacer(Modifier.height(10.dp))
    }
    if (typing == 3) NumberDialog("목표 커피액", vm.band?.first?.n().orEmpty(), "g", if (r.cupTarget != null) "20~2000g. 비우면 레시피 값으로 돌아가요." else "20~2000g. 비우면 쓰지 않아요.", { v -> if (v == null || v in 20.0..2000.0) picks.coffee(v) }, { typing = 0 })
    if (typing == 2) NumberDialog("물 온도", s.temp?.n().orEmpty(), "℃", "60~100℃ 사이로 적어요. 비우면 안 적은 것으로 둬요.", { vm.temp(it) }, { typing = 0 })
    val rec = k.rec; val alt = vm.better()
    if (grind || vm.write) GrindDialog(s.grinder, s.setting, grinders(records), listOfNotNull(
        rec?.let { (if (it.note) "상당히 굵게. " else if (it.set != null) "추천 ${it.set}${it.um?.let { u -> " · 약 ${u}µm" } ?: ""}. " else "추천 ${it.um}µm. ") + it.why } ?: if (r.grindNote.isNotEmpty()) "상당히 굵게. ${r.grindNote}" else "원두를 먼저 고르면 그 원두로 내린 기록을 보고 추천해요. 그냥 적어도 돼요.",
        alt?.let { "${it.grinder} ${it.setting}로 더 좋았던 기록이 있어요${if (it.rating > 0) " (평가 ${it.rating})" else ""}." },
    ), rec?.set, vm::grind) { grind = false; vm.write = false }
}

@Composable
private fun Part(name: String, act: String, f: () -> Unit, top: (Int) -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().onGloballyPositioned { top(it.positionInParent().y.toInt()) }) {
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), color = pour.t2, style = MaterialTheme.typography.labelLarge)
        if (act.isNotEmpty()) Text(act, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "$name $act", role = Role.Button, onClick = f).padding(horizontal = 6.dp, vertical = 12.dp), color = pour.acc, style = MaterialTheme.typography.labelLarge)
    }
    content(); Spacer(Modifier.height(14.dp)); Box(Modifier.fillMaxWidth().height(1.dp).background(pour.line))
}

/** 작은 이름 위, 값 아래로 나란히 */
@Composable
internal fun Three(l: List<Pair<String, String>>) = if (l.isEmpty()) Unit else Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(8.dp)) {
    l.forEach { (a, v) -> Column(Modifier.weight(1f)) { Text(a, color = pour.sub, style = MaterialTheme.typography.bodySmall); Text(v, color = pour.txt, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM)) } }
}

@Composable
private fun Toggle(title: String, sub: String, on: Boolean, f: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(on, role = Role.Switch, onValueChange = f).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) { Text(title, color = pour.txt, style = MaterialTheme.typography.titleSmall); if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
    Knob(on)
}
fun Double.f2(): String = String.format(Locale.US, "%.2f", this)

/** 그라인더와 분쇄도 적기. 쓰던 그라인더는 눌러서 */
@Composable
fun GrindDialog(g0: String, s0: String, known: List<String>, notes: List<String>, tip: String?, onDone: (String, String) -> Unit, onClose: () -> Unit) {
    var g by rememberSaveable { mutableStateOf(g0) }; var s by rememberSaveable { mutableStateOf(s0) }
    androidx.compose.material3.AlertDialog(
        onClose, containerColor = pour.card, title = { Text("분쇄도", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.scrolls(), Arrangement.spacedBy(12.dp)) {
                if (known.isNotEmpty()) Chips(known.take(6).map { it to it }, g, { g = it })
                Field("그라인더", g, { g = it }, hint = "예: 코만단테 C40", max = 30)
                Field("분쇄도", s, { s = it }, hint = tip?.let { "추천 $it" } ?: "예: 25", max = 12)
                notes.forEach { Text(it, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton({ onDone(g, s); onClose() }) { Text("확인", color = pour.acc) } }, dismissButton = { TextButton(onClose) { Text("취소", color = pour.t2) } },
    )
}

// ---------- 붓기 ----------
class PourActions(val zero: () -> Unit = {}, val pause: () -> Unit = {}, val stop: () -> Unit = {}, val back: () -> Unit = {}, val close: () -> Unit = {}, val scale: () -> Unit = {})

/** 단계 설명. 지금 단계를 위쪽으로 저절로 올리고, 손으로 밀면 3초 뒤 돌아옴 */
@Composable
fun StepList(cards: List<Card>, at: Pair<Int, String>, modifier: Modifier = Modifier) {
    val st = rememberLazyListState(); val drag by st.interactionSource.collectIsDraggedAsState()
    var hand by remember { mutableStateOf(false) }
    val now = at.first.coerceIn(cards.indices)
    LaunchedEffect(now, drag) {
        if (drag) { hand = true; return@LaunchedEffect }
        if (hand) { delay(3000); hand = false }
        st.animateScrollToItem(now)
    }
    BoxWithConstraints(modifier.background(pour.card, RoundedCornerShape(16.dp)).border(1.dp, pour.line, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))) {
        LazyColumn(Modifier.fillMaxSize().melts { st.canScrollForward }.scrollHint(st, stay = false, key = now) {
            // 지금 단계 설명이 칸 아래로 잘렸을 때만
            st.layoutInfo.let { l -> l.visibleItemsInfo.firstOrNull { it.index == now }?.let { it.offset + it.size > l.viewportEndOffset - 8.dp.toPx() } ?: false }
        }, st, PaddingValues(16.dp, 14.dp, 16.dp, (maxHeight - 90.dp).coerceAtLeast(14.dp)), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            itemsIndexed(cards) { i, c -> StepCard(c, if (i == now) at.second else if (i < now) "지난 단계" else "다음", Modifier, i == now) }
        }
    }
}

@Composable
private fun StepCard(c: Card, badge: String, modifier: Modifier = Modifier, on: Boolean = true) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (badge.isNotEmpty()) Text(badge, color = if (on) pour.acc else pour.sub, style = MaterialTheme.typography.labelLarge)
        Text(c.tag, color = pour.sub, style = MaterialTheme.typography.labelLarge)
    }
    Text(c.title, color = pour.txt, style = MaterialTheme.typography.titleSmall)
    Text(c.goal, color = pour.txt, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TNUM, fontWeight = FontWeight.SemiBold))
    if (c.body.isNotEmpty()) Text(c.body, color = pour.t2, style = MaterialTheme.typography.bodyMedium)
    if (c.after.isNotEmpty()) Text(c.after, color = pour.sub, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun PourScreen(ui: ScaleUi, scale: ScaleState, at: Pair<Int, String>, time: () -> Double, act: PourActions, hinge: Hinge? = LocalHinge.current, temp: Double? = null, /** 고른 것 한 줄 */ line: String = "", /** 오늘의 목표와 채운 콩 */ pips: Pair<com.keendult.pour.test.data.Goal, Int>? = null) {
    val r = ui.recipe ?: return; val cards = remember(r) { cardsOf(r) }
    var graph by rememberSaveable { mutableStateOf(false) }
    // 준비에서 넘어오면 원은 그대로 있고 아래가 차례로 떠오름
    val come = rememberScene("come", 1f, ui.guide?.phase == Phase.READY)
    val head = @Composable { StageHead(r.name, listOf("원두 ${r.dose.n()}g", "물 ${r.pourWater.n()}g", temp?.let { "${it.n()}℃" }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "), act.close) { ScaleChip(scale, act.scale, Modifier.widthIn(max = 170.dp)) } }
    val bar = @Composable { StepBar(r.pours.mapIndexed { i, p -> p.name.removeSuffix("푸어").trim().ifEmpty { "${i + 1}차" } } + "드로다운" + listOfNotNull("가수".takeIf { r.bypass != null }), at.first - 1) }
    // 탭 줄이 없는 넓은 화면에서는 단계 설명 바로 위에
    val steps = @Composable { m: Modifier -> if (pips == null) StepList(cards, at, m) else Column(m, Arrangement.spacedBy(6.dp)) { GoalPips(pips.first, pips.second, Modifier.fillMaxWidth()); StepList(cards, at, Modifier.fillMaxWidth().weight(1f)) } }
    val swap = @Composable { m: Modifier ->
        Column(m.rise(come, .35f, .9f, 18f)) {
            Row(verticalAlignment = Alignment.CenterVertically) { SubTabs(listOf(false to "단계 설명", true to "그래프"), graph) { graph = it }; pips?.let { GoalPips(it.first, it.second, Modifier.weight(1f)) } }
            if (graph) CurveCard(ui.samples, Modifier.fillMaxWidth().weight(1f), r, ui.dual?.duo, gaps = ui.gaps) else StepList(cards, at, Modifier.fillMaxWidth().weight(1f))
        }
    }
    val den = LocalDensity.current; val tall = LocalWindowInfo.current.containerSize.height / den.density
    StageFrame(
        head, bar, { Dial(ui, time, it) }, { Hint(ui, scale, Modifier.rise(come, .15f, .55f, 14f)) },
        { t -> PourControls(ui, act, come, if (t) den.fontScale < 1.2f else den.fontScale < 1.2f || tall > 880); if (!t && line.isNotEmpty() && (den.fontScale < 1.4f || tall > 780)) Text(line, color = pour.sub, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        { m, t -> if (t) steps(m) else if (tall >= 700) Column(m, Arrangement.spacedBy(12.dp)) { steps(Modifier.fillMaxWidth().weight(1.1f)); CurveCard(ui.samples, Modifier.fillMaxWidth().weight(1f), r, ui.dual?.duo, gaps = ui.gaps) } else swap(m) },
        hinge = hinge,
    ) {
        val w = maxWidth; val h = maxHeight; val pad = EDGE
        when {
            w > h && w >= 560.dp && h < 480.dp -> Row(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 10.dp), Arrangement.spacedBy(20.dp)) {
                        Dial(ui, time, Modifier.fillMaxHeight().align(Alignment.CenterVertically))
                        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                            head(); steps(Modifier.fillMaxWidth().weight(1f))
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Hint(ui, scale, Modifier.weight(1f).rise(come, .15f, .55f, 14f)); PourControls(ui, act, come, false) }
                        }
            }
            h < 460.dp && w >= 340.dp -> Column(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                head()
                Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Dial(ui, time, Modifier.size(min(w * .46f, h - 80.dp))); Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { Hint(ui, scale, Modifier.rise(come, .15f, .55f, 14f)); PourControls(ui, act, come, false) }
                }
                if (h > 370.dp) steps(Modifier.fillMaxWidth().height(h - 270.dp))
            }
            else -> Column(Modifier.fillMaxSize().padding(horizontal = pad).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                head(); bar(); Stand {
            Spacer(Modifier.height(STAGE_GAP)); Dial(ui, time, Modifier.size(stageDial())); Spacer(Modifier.height(10.dp))
                Hint(ui, scale, Modifier.rise(come, .15f, .55f, 14f)); Spacer(Modifier.height(10.dp)); PourControls(ui, act, come, h > 700.dp && den.fontScale < 1.4f); Spacer(Modifier.height(4.dp))
                if (h > 820.dp && w >= 600.dp) Column(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp), Arrangement.spacedBy(12.dp)) { steps(Modifier.fillMaxWidth().weight(1f)); CurveCard(ui.samples, Modifier.fillMaxWidth().weight(1f), r, ui.dual?.duo, gaps = ui.gaps) }
                else swap(Modifier.fillMaxWidth().weight(1f))
                if (line.isNotEmpty() && h > 620.dp) Text(line, Modifier.padding(top = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } }
        }
    }
}

@Composable
private fun PourControls(ui: ScaleUi, act: PourActions, come: Reel, labels: Boolean = true) = Row(Modifier.rise(come, .25f, .7f, 14f), horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = if (labels) Alignment.Bottom else Alignment.CenterVertically) {
    val ph = ui.guide?.phase
    if (ph == Phase.READY) { RoundButton(Ico.back, "준비로", 52.dp, true, labels, act.back); RoundButton(Ico.tare, "영점", 60.dp, ui.connected, labels, act.zero) }
    else { RoundButton(if (ui.paused) Ico.play else Ico.pause, if (ui.paused) "이어서" else "일시정지", 60.dp, ph != Phase.BYPASS && ph != Phase.DONE, labels, act.pause); RoundButton(Ico.stop, "끝내기", 60.dp, ph != Phase.DONE, labels, act.stop) }
}
