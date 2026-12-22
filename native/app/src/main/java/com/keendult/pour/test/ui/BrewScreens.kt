package com.keendult.pour.test.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.keendult.pour.test.BrewViewModel
import com.keendult.pour.test.PrepUi
import com.keendult.pour.test.ScaleUi
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Book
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

class BrewPicks(val bean: () -> Unit = {}, val mix: (Double) -> Unit = {}, val water: () -> Unit = {}, val scale: () -> Unit = {}, /** 듀얼 목표 커피액 (null = 레시피 값) */ val coffee: (Double?) -> Unit = {})

/** 레시피북에서 내리기 전체 화면 */
@Composable
fun BrewScreen(vm: BrewViewModel, book: Book, scale: ScaleState, beans: List<Bean>, waters: List<Water>, records: List<Record>, picks: BrewPicks, hinge: Hinge? = null, result: @Composable (Record) -> Unit = {}) {
    val r = vm.recipe ?: return
    var quit by rememberSaveable { mutableStateOf(false) }
    val done = vm.result?.let { id -> records.find { it.id == id } }
    fun leave() { if (vm.result != null || vm.prepUi?.let { it.step == 0 } == true) vm.close() else quit = true }
    BackHandler { leave() }
    Box(Modifier.fillMaxSize().background(pour.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val p = vm.prepUi; val u = vm.ui
        if (done != null) result(done)
        else if (p != null) PrepScreen(vm, r, book, p, scale, beans, waters, records, picks, ::leave)
        else if (u != null) PourScreen(u, scale, vm.at, vm::time, PourActions(vm::zero, vm::pause, vm::stop, vm::back, ::leave, picks.scale), hinge)
    }
    if (quit) AskDialog("그만 내릴까요?", if (vm.active) "지금까지 부은 것은 기록하지 않아요." else "준비하면서 잰 무게는 지워져요.", "그만두기", vm::close) { quit = false }
}

@Composable
private fun Top(title: String, sub: String, scale: ScaleState, onScale: () -> Unit, onClose: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    IconButton(onClose) { Glyph(Ico.close, "그만두기", tint = pour.txt) }
    Column(Modifier.weight(1f).padding(end = 8.dp)) {
        Text(title, color = pour.txt, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    ScaleChip(scale, onScale, Modifier.widthIn(max = 170.dp))
}

// ---------- 준비 ----------
private class PrepSay(val text: String, val unit: String, val under: String, val turn: Double, val live: String)

private fun saying(p: PrepUi, r: Recipe): PrepSay {
    val w = p.weight; val fit = { d: Double -> val x = d - r.dose; if (abs(x) < .05) "목표 ${r.dose.n()}g 그대로" else "목표보다 ${abs(x).g()}g ${if (x > 0) "많아요" else "적어요"}" }
    return when (p.key) {
        Key.BEANS -> PrepSay("컵에 원두를 담으면 멈출 때 기록돼요. 컵을 내리고 그라인딩하면 넘어가요.", "원두(g)", "목표 ${r.dose.n()}g", (w / r.dose).coerceIn(0.0, 1.0), if (p.bean != null) "원두 ${p.bean.g()}g · 컵을 내리면 다음으로 가요" else "")
        Key.SERVER -> PrepSay((if (r.ice > 0) "얼음 ${r.ice.n()}g을 넣은 서버를 올려요. " else "빈 서버를 올려요. ") + "서버 무게를 알아 두면 끝나고 실제 커피 양을 계산할 수 있어요.", "무게(g)", "서버", 0.0, p.bean?.let { "원두 ${it.g()}g · ${fit(it)}" }.orEmpty())
        Key.DRIPPER -> PrepSay("필터를 끼운 드리퍼를 서버 위에 올려요.", "무게(g)", "드리퍼", 0.0, p.serverW?.let { "서버 ${it.g()}g" }.orEmpty())
        Key.RINSE -> PrepSay("뜨거운 물로 필터를 적시고 드리퍼도 데워요. 서버에 모인 물은 버리고 서버와 드리퍼를 저울에 다시 올리면, 0으로 맞추고 넘어가요.", "무게(g)", "린싱", 0.0, p.dripperW?.let { "드리퍼 ${it.g()}g" }.orEmpty())
        Key.DOSE -> PrepSay("갈린 가루를 드리퍼에 넣어요. 무게가 멈추면 기록하고 넘어가요.", "가루(g)", "목표 ${(p.bean ?: r.dose).n()}g", (w / (p.bean ?: r.dose)).coerceIn(0.0, 1.0), "")
        Key.WDT -> PrepSay("WDT로 저어 주고, 드리퍼를 살짝 들어 탁탁 쳐서 베드를 평평하게 만들어요. 다시 내려놓으면 넘어가요.", "무게(g)", "베드 정리", 0.0, p.grounds?.let { "가루 ${it.g()}g" + (p.bean?.let { b -> if (abs(b - it) >= .1) " · 원두보다 ${abs(b - it).g()}g ${if (it < b) "적어요" else "많아요"}" else "" } ?: "") }.orEmpty())
    }
}

@Composable
private fun PrepScreen(vm: BrewViewModel, r: Recipe, book: Book, p: PrepUi, scale: ScaleState, beans: List<Bean>, waters: List<Water>, records: List<Record>, picks: BrewPicks, leave: () -> Unit) {
    val s = saying(p, r); var guide by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight; val wide = w > h && w >= 560.dp; val pad = if (w >= 600.dp) 24.dp else 16.dp
        val first = p.key == Key.BEANS
        val dial = @Composable { m: Modifier ->
            NumberDial("준비 ${p.step + 1}/${p.count}", if (p.alive) shown(p.weight) else "-", s.unit, s.under, s.turn, p.alive, m)
        }
        val todo = @Composable {
            Column(Modifier.fillMaxWidth().widthIn(max = 520.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                Text(p.key.title, color = pour.txt, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(s.text, color = pour.t2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                val m = if (!p.connected) "저울이 없으면 아래 버튼으로 넘어가요" else if (!p.alive) "저울에서 무게가 안 와요" else s.live
                if (m.isNotEmpty()) Text(m, color = if (p.alive) pour.acc else pour.sub, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
        val low = @Composable {
            Column(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (p.step > 0) LineButton("이전", vm::back, Modifier.weight(1f))
                    LineButton("영점", vm::zero, Modifier.weight(1f), enabled = p.alive)
                    if (p.key == Key.DOSE || p.key == Key.SERVER || p.key == Key.DRIPPER) LineButton("건너뛰기", vm::next, Modifier.weight(1.6f))
                    else MainButton(when (p.key) { Key.BEANS -> "원두 ${p.dose.n()}g 확정"; Key.RINSE -> "린싱 끝"; else -> "다음" }, vm::next, Modifier.weight(1.6f))
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    TextButton({ guide = true }) { Text("레시피 보기", color = pour.t2) }
                    TextButton(vm::skipAll) { Text("준비 건너뛰기", color = pour.t2) }
                }
            }
        }
        val rinse = @Composable { if (p.key == Key.RINSE) Toggle("다음부터 린싱 단계 건너뛰기", "", vm.noRinse, vm::rinseOff) }
        val head = @Composable { Top(r.name, listOf(r.by, r.dripperText).filter { it.isNotEmpty() }.joinToString(" · "), scale, picks.scale, leave) }
        if (wide) Row(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 12.dp), Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(.46f).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                dial(Modifier.size(min(w * .38f, h - if (h < 480.dp) 24.dp else 260.dp).coerceIn(170.dp, 420.dp))); if (h >= 480.dp) todo()
            }
            Column(Modifier.weight(.54f).fillMaxHeight(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                head()
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp, if (first) Alignment.Top else Alignment.CenterVertically)) {
                    if (h < 480.dp) todo()
                    if (first) Choices(vm, r, book, p, beans, waters, records, picks, duo = scale.mug?.link == Link.ON) else rinse()
                }
                low()
            }
        } else Column(Modifier.fillMaxSize().padding(horizontal = pad).padding(top = 8.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            head()
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp, if (first) Alignment.Top else Alignment.CenterVertically), Alignment.CenterHorizontally) {
                dial(Modifier.size(min(w - pad * 2 - 24.dp, h * if (first) .3f else .42f).coerceIn(160.dp, 420.dp))); todo()
                if (first) Choices(vm, r, book, p, beans, waters, records, picks, Modifier.widthIn(max = 560.dp), scale.mug?.link == Link.ON) else rinse()
            }
            low()
        }
    }
    BottomPanel(guide, { guide = false }) {
        PanelTitle(r.name); cardsOf(r).forEach { StepCard(it, "", Modifier.padding(top = 14.dp)) }
        LineButton("닫기", { guide = false }, Modifier.fillMaxWidth().padding(top = 16.dp))
    }
}

@Composable
private fun Toggle(title: String, sub: String, on: Boolean, f: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().widthIn(max = 560.dp).clip(RoundedCornerShape(12.dp)).toggleable(on, role = Role.Switch, onValueChange = f).padding(horizontal = 4.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) { Text(title, color = pour.t2, style = MaterialTheme.typography.bodyMedium); if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
    Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = pour.btn, checkedThumbColor = pour.btnInk, uncheckedTrackColor = pour.well, uncheckedThumbColor = pour.sub, uncheckedBorderColor = pour.line))
}

/** 첫 단계에서 고르는 것: 원두 양 · 원두 · 분쇄도 · 물 · 온도 · 예상 농도 */
@Composable
private fun Choices(vm: BrewViewModel, r: Recipe, book: Book, p: PrepUi, beans: List<Bean>, waters: List<Water>, records: List<Record>, picks: BrewPicks, modifier: Modifier = Modifier, duo: Boolean = false) {
    val s = vm.setup; val b = beans.find { it.id == s.bean }; val x = b?.pack(s.pack)
    var typing by rememberSaveable { mutableIntStateOf(0) }; var grind by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) { Label("원두 양", Modifier); Stepper("${p.dose.n()}g", "원두 양", { vm.dose(-.5) }, { vm.dose(.5) }) { typing = 1 } }
            Column(Modifier.weight(1f)) { Label("물 온도", Modifier); Stepper(s.temp?.let { "${it.n()}℃" } ?: "적기", "물 온도", { vm.temp((s.temp ?: 93.0) - 1) }, { vm.temp((s.temp ?: 91.0) + 1) }) { typing = 2 } }
        }
        if (p.manual) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("직접 정한 양이에요 · 레시피는 ${r.baseDose.n()}g", Modifier.weight(1f), color = pour.sub, style = MaterialTheme.typography.bodySmall); TextButton(vm::doseByScale) { Text("저울 따라가기", color = pour.t2) }
        }
        if (abs(p.dose - r.dose) >= 1) Toggle("비율 유지 (1:${(r.total / r.dose).g()})", "켜면 원두 양에 맞춰 목표 물을 바꿔요", s.keepRatio, vm::keepRatio)
        if (duo) PickRow(vm.band?.let { (a, z) -> "목표 커피액 ${a.n()}${if (z > a) "~${z.n()}" else ""}g" } ?: "목표 커피액 정하기", if (vm.band == null) "정하면 그만큼 내려왔을 때 진동으로 알려 줘요" else "닿으면 진동으로 알려 줘요", vm.band == null, { typing = 3 })
        val short = if (b != null && x == null) vm.shortOf(b, p.dose) else 0.0
        PickRow(b?.label ?: "원두 고르기", when {
            b == null -> "고르면 그 원두 기록으로 분쇄도를 추천해요"; x != null -> "얼린 봉지 ${x.no}번 · ${x.g.n()}g · 끝나면 이 봉지가 빠져요"
            b.status() == St.RESTING -> "${b.left.n()}g 남음 · 디개싱 중이라 물이 조금 늦게 빠질 수 있어요"; else -> "${b.left.n()}g 남음 · ${b.days()}"
        }, b == null, picks.bean)
        if (short > 0) beans.find { it.id == s.mix }.let { m -> PickRow(m?.let { "섞을 원두 · ${it.label}" } ?: "섞을 원두 고르기", if (m == null) "${short.n()}g 모자라요 · 안 섞으면 있는 만큼만 빠져요" else "모자란 ${short.n()}g을 여기서 빼요", m == null, { picks.mix(short) }) }
        val rec = vm.advice(); val um = vm.um()
        PickRow(
            listOf(s.grinder, s.setting).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "분쇄도 적기" },
            when { rec == null -> if (r.grindNote.isNotEmpty()) "상당히 굵게" else "처음엔 D50 1000~1300µm 사이로"; rec.note -> "상당히 굵게"; rec.set != null -> "추천 ${rec.set}" + (rec.um?.let { " · 약 ${it}µm" } ?: ""); else -> "추천 ${rec.um}µm" } + if (um != null && rec?.um == null) " · 약 ${um}µm" else "",
            s.setting.isEmpty(), { grind = true },
        )
        val w = waters.find { it.id == s.water }
        PickRow(w?.let { "물 · ${it.name}" } ?: "물 고르기", "", w == null, picks.water)
        val miss = listOfNotNull("분쇄도".takeIf { s.grinder.isEmpty() || s.setting.isEmpty() }, "물 온도".takeIf { s.temp == null }, "물".takeIf { w == null })
        val e = remember(s, p.dose, records.size, beans, waters) { if (miss.isEmpty()) vm.forecast(p.dose)?.let { vm.model(book).est(it) } else null }
        if (miss.isNotEmpty()) Note("${miss.joinToString(" · ")}${if (miss.last() == "물") "을" else "를"} 넣으면 예상 농도를 보여 줘요.", Modifier)
        else if (e != null) Column(Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Text("예상 TDS", Modifier.alignByBaseline().weight(1f), color = pour.sub, style = MaterialTheme.typography.bodySmall)
                Text("약 ${e.tds.f2()}%", Modifier.alignByBaseline(), color = pour.txt, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM)); Text("${e.lo.f2()}~${e.hi.f2()}", Modifier.alignByBaseline(), color = pour.sub, style = MaterialTheme.typography.bodySmall)
            }
            Text((if (e.times > 0) "내 측정 ${e.times}번으로 보정" else "짐작") + (if (e.factors.isNotEmpty()) " · ${e.factors}" else "") + if (um == null) " · 분쇄도는 입자 분석 기록이 있어야 반영" else "", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (typing == 1) NumberDialog("원두 양", p.dose.n(), "g", onDone = { v -> if (v != null && v > 0) vm.doseSet(v) }, onClose = { typing = 0 })
    if (typing == 3) NumberDialog("목표 커피액", vm.band?.first?.n().orEmpty(), "g", if (r.cupTarget != null) "20~2000g. 비우면 레시피 값으로 돌아가요." else "20~2000g. 비우면 쓰지 않아요.", { v -> if (v == null || v in 20.0..2000.0) picks.coffee(v) }, { typing = 0 })
    if (typing == 2) NumberDialog("물 온도", s.temp?.n().orEmpty(), "℃", "60~100℃ 사이로 적어요. 비우면 안 적은 것으로 둬요.", { vm.temp(it) }, { typing = 0 })
    val rec = vm.advice(); val alt = vm.better()
    if (grind) GrindDialog(s.grinder, s.setting, grinders(records), listOfNotNull(
        rec?.let { (if (it.note) "상당히 굵게. " else if (it.set != null) "추천 ${it.set}${it.um?.let { u -> " · 약 ${u}µm" } ?: ""}. " else "추천 ${it.um}µm. ") + it.why } ?: if (r.grindNote.isNotEmpty()) "상당히 굵게. ${r.grindNote}" else "원두를 먼저 고르면 그 원두로 내린 기록을 보고 추천해요. 그냥 적어도 돼요.",
        alt?.let { "${it.grinder} ${it.setting}로 더 좋았던 기록이 있어요${if (it.rating > 0) " (평가 ${it.rating})" else ""}." },
    ), rec?.set, vm::grind) { grind = false }
}
fun Double.f2(): String = String.format(Locale.US, "%.2f", this)

/** 그라인더와 분쇄도 적기. 쓰던 그라인더는 눌러서 */
@Composable
fun GrindDialog(g0: String, s0: String, known: List<String>, notes: List<String>, tip: String?, onDone: (String, String) -> Unit, onClose: () -> Unit) {
    var g by rememberSaveable { mutableStateOf(g0) }; var s by rememberSaveable { mutableStateOf(s0) }
    androidx.compose.material3.AlertDialog(
        onClose, containerColor = pour.card, title = { Text("분쇄도", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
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
        LazyColumn(Modifier.fillMaxSize(), st, PaddingValues(16.dp, 14.dp, 16.dp, (maxHeight - 90.dp).coerceAtLeast(14.dp)), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            itemsIndexed(cards) { i, c -> StepCard(c, if (i == now) at.second else if (i < now) "지난 단계" else "다음", Modifier.alpha(if (i == now) 1f else .5f), i == now) }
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
fun PourScreen(ui: ScaleUi, scale: ScaleState, at: Pair<Int, String>, time: () -> Double, act: PourActions, hinge: Hinge? = null) {
    val r = ui.recipe ?: return; val cards = remember(r) { cardsOf(r) }
    var graph by rememberSaveable { mutableStateOf(false) }; var topPx by remember { mutableFloatStateOf(0f) }
    val head = @Composable { Top(r.name, "원두 ${r.dose.n()}g · 물 ${r.pourWater.n()}g" + if (r.end.isNotEmpty()) " · ${r.end}" else "", scale, act.scale, act.close) }
    val swap = @Composable { m: Modifier ->
        Column(m, Arrangement.spacedBy(8.dp)) {
            Chips(listOf(false to "단계 설명", true to "그래프"), graph, { graph = it })
            if (graph) CurveCard(ui.samples, Modifier.fillMaxWidth().weight(1f), r, ui.dual?.duo) else StepList(cards, at, Modifier.fillMaxWidth().weight(1f))
        }
    }
    val den = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { topPx = it.positionInWindow().y }) {
        val w = maxWidth; val h = maxHeight; val pad = if (w >= 600.dp) 24.dp else 16.dp
        val fold = hinge?.let { with(den) { (it.top - topPx).toDp() } }?.takeIf { it > 220.dp && it < h - 140.dp }
        when {
            fold != null -> Column(Modifier.fillMaxSize().padding(horizontal = pad)) {
                Column(Modifier.height(fold).padding(vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                    head(); Row(Modifier.weight(1f), Arrangement.spacedBy(20.dp)) { Dial(ui, time, Modifier.fillMaxHeight()); StepList(cards, at, Modifier.weight(1f).fillMaxHeight()) }
                }
                Spacer(Modifier.height(with(den) { (hinge!!.bottom - hinge.top).toDp() }))
                Column(Modifier.fillMaxWidth().weight(1f).padding(vertical = 10.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    Hint(ui, scale); PourControls(ui, act); if (h - fold > 330.dp) CurveCard(ui.samples, Modifier.fillMaxWidth().weight(1f), r, ui.dual?.duo)
                }
            }
            w > h && w >= 560.dp -> {
                val short = h < 480.dp
                Row(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 10.dp), Arrangement.spacedBy(20.dp)) {
                    if (short) {
                        Dial(ui, time, Modifier.fillMaxHeight().align(Alignment.CenterVertically))
                        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                            head(); StepList(cards, at, Modifier.fillMaxWidth().weight(1f))
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Hint(ui, scale, Modifier.weight(1f)); PourControls(ui, act, false) }
                        }
                    } else {
                        Column(Modifier.weight(.46f).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                            Dial(ui, time, Modifier.size(min(w * .42f, h - 230.dp).coerceIn(200.dp, 440.dp))); Hint(ui, scale); PourControls(ui, act)
                        }
                        Column(Modifier.weight(.54f).fillMaxHeight(), Arrangement.spacedBy(12.dp)) {
                            head()
                            if (h >= 620.dp) { StepList(cards, at, Modifier.fillMaxWidth().weight(1.1f)); CurveCard(ui.samples, Modifier.fillMaxWidth().weight(1f), r, ui.dual?.duo) } else swap(Modifier.fillMaxWidth().weight(1f))
                        }
                    }
                }
            }
            h < 460.dp && w >= 340.dp -> Column(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                head()
                Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Dial(ui, time, Modifier.size(min(w * .46f, h - 80.dp))); Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { Hint(ui, scale); PourControls(ui, act, false) }
                }
                if (h > 370.dp) StepList(cards, at, Modifier.fillMaxWidth().height(h - 270.dp))
            }
            else -> {
                val big = 90.dp * (den.fontScale - 1).coerceAtLeast(0f)
                val dial = min(min(w - pad * 2 - 24.dp, h * .4f), maxOf(170.dp, h - 440.dp - big)).coerceAtMost(460.dp)
                Column(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                    head(); Dial(ui, time, Modifier.size(dial)); Hint(ui, scale); PourControls(ui, act, h > 600.dp && den.fontScale < 1.4f)
                    if (h > 820.dp && w >= 600.dp) { StepList(cards, at, Modifier.fillMaxWidth().weight(1f)); CurveCard(ui.samples, Modifier.fillMaxWidth().weight(1f), r, ui.dual?.duo) } else swap(Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PourControls(ui: ScaleUi, act: PourActions, labels: Boolean = true) = Row(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = if (labels) Alignment.Bottom else Alignment.CenterVertically) {
    val ph = ui.guide?.phase
    if (ph == Phase.READY) { RoundButton(Ico.back, "준비로", 52.dp, true, labels, act.back); RoundButton(Ico.tare, "영점", 60.dp, ui.connected, labels, act.zero) }
    else { RoundButton(if (ui.paused) Ico.play else Ico.pause, if (ui.paused) "이어서" else "일시정지", 60.dp, ph != Phase.BYPASS && ph != Phase.DONE, labels, act.pause); RoundButton(Ico.stop, "끝내기", 60.dp, ph != Phase.DONE, labels, act.stop) }
}
