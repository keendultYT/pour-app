package com.keendult.pour.test.ui

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import com.keendult.pour.test.Cue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.keendult.pour.test.Duo
import com.keendult.pour.test.data.ACID
import com.keendult.pour.test.data.BODY
import com.keendult.pour.test.data.Calib
import com.keendult.pour.test.data.Flavors
import com.keendult.pour.test.data.Tds
import com.keendult.pour.test.data.grinders
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.nextText
import kotlin.math.abs
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import com.keendult.pour.test.data.shared
import com.keendult.pour.test.data.sharable
import com.keendult.pour.test.ailink.askable
import com.keendult.pour.test.ailink.counsel

fun amount(r: Record) = "${r.poured.g()}g" + (if (r.seconds > 0) " · ${clock(r.seconds)}" else "") + (if (r.fromBook) " · 책 보기" else "")

fun day(ms: Long): String = SimpleDateFormat("M월 d일 (E) a h:mm", Locale.KOREAN).format(Date(ms))

@Composable
fun RecordList(list: List<Record>, selected: String?, onOpen: (String) -> Unit, onBackup: () -> Unit, modifier: Modifier = Modifier, /** 어디서 내린 기록만 볼지: s 저울, b 레시피북, 빈 값 모두 */ kind: String = "", onKind: (String) -> Unit = {}, shots: List<com.keendult.pour.test.scale.Shot> = emptyList()) = Column(modifier.fillMaxSize().background(pour.bg)) {
    Row(Modifier.fillMaxWidth().padding(start = EDGE, end = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ChipRow(listOfNotNull("s" to "저울", if (shots.isNotEmpty() || kind == "e") "e" to "에스프레소" else null, "b" to "레시피북", "" to "모두"), kind, onKind, Modifier.weight(1f))
        androidx.compose.material3.TextButton(onBackup) { Text("백업", color = pour.acc, style = MaterialTheme.typography.titleSmall) }
    }
    val espresso = if (kind == "e" || kind.isEmpty()) shots else emptyList()
    if (list.isEmpty() && espresso.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
            Text(when (kind) { "s" -> "아직 저울 화면에서 내린 기록이 없어요.\n측정하고 나서 기록 저장을 누르거나\n레시피를 골라 내리면 여기에 모여요."; "e" -> "아직 에스프레소 기록이 없어요.\n압력센서를 켜고 레버를 누르면\n한 샷씩 기록할 수 있어요."; "b" -> "아직 레시피북에서 내린 기록이 없어요.\n레시피를 골라 내리면 여기에 모여요."; else -> "아직 기록이 없어요.\n지금 쓰던 Pour 기록은 위의 백업에서 가져올 수 있어요." }, color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        return@Column
    }
    HintList(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val rows: List<Any> = if (espresso.isEmpty()) list else if (list.isEmpty()) espresso else (list + espresso).sortedByDescending { if (it is Record) it.date else (it as com.keendult.pour.test.scale.Shot).date }
        items(rows, key = { if (it is Record) it.id else (it as com.keendult.pour.test.scale.Shot).id }) { x ->
            if (x is com.keendult.pour.test.scale.Shot) { ShotRow(x, x.id == selected, Modifier.animateItem()) { onOpen(x.id) }; return@items }
            val r = x as Record
            val on = r.id == selected
            PressBox(
                { onOpen(r.id) }, Modifier.fillMaxWidth().animateItem(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt,
                border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line),
            ) {
                Row(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        if (r.more.isNotEmpty()) Text(r.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(amount(r), style = if (r.more.isNotEmpty()) MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM) else MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM))
                        Text((if (kind.isEmpty()) (if (r.fromScale) "저울 · " else "레시피북 · ") else "") + day(r.date) + (r.bean?.let { " · $it" } ?: r.dose?.let { " · 원두 ${it.g()}g" } ?: ""), color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (r.samples.size > 2) Spark(r.samples, Modifier.size(72.dp, 36.dp))
                }
            }
        }
    }
}

/** 기록에서 고치고 이어 갈 것들. [change]가 없으면 보기만 */
class RecordActs(
    val all: List<Record> = emptyList(), val change: ((Record, (Record) -> Record) -> Unit)? = null, val again: ((Record) -> Unit)? = null,
    val est: (Record) -> Tds? = { null }, val flavors: Flavors? = null, /** 결과 화면의 큰 버튼 */ val back: String = "저장하고 닫기", /** 커뮤니티에 등록하거나, 이미 등록했으면 열기 */ val share: ((Record) -> Unit)? = null,
    val label: ((Record) -> Unit)? = null, val compare: ((Record) -> Unit)? = null,
    /** 이번 추출로 바뀐 실력 (결과 화면에서만) */ val growth: ((Record) -> Growth?)? = null,
    /** 이번에 정했던 목표 (결과 화면에서만) */ val goal: ((Record) -> GoalEnd?)? = null,
    /** 내 AI에게 추출 조언 받기 (AI 이름) */ val advise: ((Record) -> Unit)? = null, val adviser: String = "", /** 연결된 PC의 AI */ val helper: String = "",
    /** 베드 사진 남기기 */ val bed: com.keendult.pour.test.BedDesk? = null, val say: (String) -> Unit = {},
)

/** 기록 하나. [fresh] = 방금 끝낸 추출의 결과 화면 */
@Composable
fun RecordDetail(
    r: Record?, showBack: Boolean, onBack: () -> Unit, onDelete: (String) -> Unit, onBean: (Record) -> Unit = {}, onWater: (Record) -> Unit = {}, modifier: Modifier = Modifier,
    acts: RecordActs = RecordActs(), fresh: Boolean = false,
) {
    if (r == null) { Empty("지운 기록이에요"); return }
    var ask by rememberSaveable(r.id) { mutableStateOf(false) }
    var edit by rememberSaveable(r.id) { mutableStateOf("") }
    val set = acts.change?.let { f -> { g: (Record) -> Record -> f(r, g) } }
    val two = fresh && twoUp()
    // 방금 끝난 결과: 원의 점이 그래프로, 숫자가 요약으로 옮겨 가고 나머지가 차례로 떠오름
    val flight = LocalFlight.current; val land = remember(r.id) { if (fresh) flight.take()?.let { Landing(it, r.poured.g() + "g", clock(r.seconds)) } else null }
    val scene = if (fresh) rememberScene("end ${r.id}", 2.3f, true, .3f to Cue.END, .82f to Cue.GRAPH, 2f to Cue.BAR) else null
    val grown = if (fresh) remember(r, acts.all) { acts.growth?.invoke(r) } else null
    val tall = if (two) with(androidx.compose.ui.platform.LocalDensity.current) { (androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() * .42f).coerceIn(200.dp, 420.dp) } else 260.dp
    val title = @Composable { m: Modifier ->
        Column(m) {
            if (fresh) Text(if (r.halted) "여기까지 저장했어요" else "추출 완료", color = pour.acc, style = MaterialTheme.typography.labelLarge)
            Text(r.name, style = MaterialTheme.typography.titleLarge, color = pour.txt)
            Text(day(r.date), color = pour.sub, style = MaterialTheme.typography.bodySmall)
        }
    }
    val score = @Composable {
                r.score?.let { sc ->
                    Column(horizontalAlignment = Alignment.End) {
                        if (scene == null) Score(sc) else { val v by remember(sc) { derivedStateOf { Math.round(sc * part01(scene.t, .4f, 1f, ::easeOut)) } }; Score(v) }
                        acts.all.filter { it.name == r.name && it.id != r.id }.mapNotNull { it.score }.maxOrNull()?.let { best -> Text(if (sc > best) "최고 기록" else "최고 ${best}점", color = pour.sub, style = MaterialTheme.typography.bodySmall) }
                    }
                }
    }
    val nums = @Composable {
        Stats(r.seconds, r.poured, r.dose, Modifier.rise(scene, .12f, .45f, 0f))
                r.span?.takeIf { r.seconds > 0 && !r.halted }?.let { (a, b) -> if (r.atCup) Text("목표 커피액에서 끝냈어요. 시간으로는 판단하지 않아요.", color = pour.t2, style = MaterialTheme.typography.bodyMedium) else EndNote(r.seconds, a, b) }
                if (r.samples.size > 2) CurveCard(r.samples, Modifier.fillMaxWidth().height(tall).rise(scene, .12f, .45f, 0f), duo = if (r.dual && r.cs.size > 1) Duo(r.cs, r.realDose * (r.ret ?: 2.0), r.beansIn, r.cupTg?.let { it to it }, r.openT) else null, gaps = r.gaps)
                if (fresh) acts.goal?.invoke(r)?.let { GoalResult(it, scene, Modifier.rise(scene, .5f, .85f)) }
                grown?.let { SkillCard(it, scene, Modifier.rise(scene, .5f, .85f)) }
                if (r.broken) BrokenCard(r)
                if (r.ending.isNotEmpty()) Text(r.ending, color = pour.sub, style = MaterialTheme.typography.bodyMedium)
                r.follow?.let { (n, v) -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Score(v); Text("기록과 비슷한 정도 · $n", color = pour.t2, style = MaterialTheme.typography.bodyMedium) } }
                if (acts.label != null && acts.compare != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    IconButtonLine(Ico.tag, "라벨", { acts.label!!(r) }, Modifier.weight(1f)); IconButtonLine(Ico.curves, "비교", { acts.compare!!(r) }, Modifier.weight(1f))
                }
                if (acts.share != null && (r.shared != null || r.sharable)) {
                    val done = r.shared
                    PressBox({ acts.share!!(r) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = if (done == null) pour.acc.copy(alpha = .1f) else pour.card, contentColor = if (done == null) pour.acc else pour.txt, border = BorderStroke(if (done == null) 1.5.dp else 1.dp, if (done == null) pour.acc else pour.line)) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                            Glyph(Ico.people, null, 22.dp)
                            Text(if (done == null) "커뮤니티 기록 등록" else if (done.listed) "커뮤니티에 등록한 기록 보기" else "주소로 공유한 기록 보기", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Glyph(Ico.next, null, 18.dp)
                        }
                    }
                }
    }
    val taste = @Composable {
                if (set != null) Section("맛 방향") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        for (i in 1..5) IconButton({ set { it.taste("rating", if (r.rating == i) null else i) } }, Modifier.size(40.dp)) { Glyph(if (r.rating >= i) Ico.starOn else Ico.star, "평가 $i", 24.dp, if (r.rating >= i) pour.acc else pour.sub) }
                    }
                    Options(ACID, r.acid, { k -> set { it.taste("acid", k.takeIf { r.acid != k }) } }, Modifier.padding(top = 8.dp))
                    Options(BODY, r.body, { k -> set { it.taste("body", k.takeIf { r.body != k }) } }, Modifier.padding(top = 8.dp))
                    val t = r.nextText(acts.all)
                    Text(t.ifEmpty { "고르면 다음에 어떻게 바꿀지 알려 드려요" }, Modifier.padding(top = 10.dp), color = if (t.isEmpty()) pour.sub else pour.txt, style = MaterialTheme.typography.bodyMedium)
                }
                if (set != null && !r.halted) acts.bed?.let { BedSection(it, r, acts.all, acts.say) }
                if (set != null && acts.advise != null && r.askable) { val c = remember(r) { r.counsel }
                    PickRow(if (c == null) "AI 조언 받기" else "AI 조언 보기", if (c != null) "${c.who} · ${c.head}" else if (acts.adviser.isEmpty()) (if (acts.helper.isEmpty()) "내 AI를 연결해 물어봐요" else "PC의 ${acts.helper}에 물어봐요") else "${acts.adviser}에 물어봐요", c == null, { acts.advise!!(r) })
                }
                if (set != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickRow(r.bean ?: "원두 고르기", if (r.bean == null) "" else "원두", r.bean == null, { onBean(r) })
                    PickRow(listOfNotNull(r.grinder, r.setting).joinToString(" ").ifEmpty { "분쇄도 적기" }, if (r.grinder == null && r.setting == null) "" else "분쇄도" + (r.grindUm?.let { " · 약 ${it.n()}µm" } ?: ""), r.grinder == null && r.setting == null, { edit = "grind" })
                    PickRow(r.waterName ?: "물 고르기", if (r.waterName == null) "" else "물", r.waterName == null, { onWater(r) })
                    PickRow(r.tempC?.let { "${it.n()}℃" } ?: "물 온도 적기", if (r.tempC == null) "" else "물 온도", r.tempC == null, { edit = "temp" })
                    PickRow(if (r.flavors.isEmpty() && r.memo == null) "맛 노트 적기" else r.flavors.joinToString(" · ").ifEmpty { r.memo!! }, if (r.flavors.isEmpty()) (if (r.memo == null) "" else "맛 노트") else r.memo ?: "맛 노트", r.flavors.isEmpty() && r.memo == null, { edit = "note" })
                }
    }
    val rest = @Composable {
                r.steps.takeIf { l -> l.any { it.endW != null } }?.let { StepTable(it) }
                val facts = buildList {
                    r.bev?.let { add("커피" to (if (r.bevGuess) "약 " else "") + "${(it + r.bypass).n()}g") }
                    if (r.realDose != (r.dose ?: 0.0)) add("넣은 가루" to "${r.realDose.n()}g")
                    if (set == null) addAll(r.facts) else if (r.bypass > 0) add("더한 물" to "${r.bypass.n()}g")
                    r.split?.let { add("산미·단맛" to "앞 ${it.g()} : 뒤 1") }
                }
                if (facts.isNotEmpty()) Column(Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 6.dp)) {
                    facts.forEach { (k, v) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(16.dp)) {
                            Text(k, Modifier.width(76.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
                            Text(v, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (set != null) acts.est(r)?.let { TdsBox(r, it) { edit = "tds" } }
                if (set == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineButton(if (r.bean == null) "원두 고르기" else "원두 바꾸기", { onBean(r) }, Modifier.weight(1f)); LineButton(if (r.waterName == null) "물 고르기" else "물 바꾸기", { onWater(r) }, Modifier.weight(1f))
                }
                if (!fresh && acts.again != null && r.span != null || !fresh && acts.again != null && r.steps.isNotEmpty()) LineButton("다시 내리기", { acts.again!!(r) }, Modifier.fillMaxWidth())
                LineButton("기록 지우기", { ask = true }, Modifier.fillMaxWidth(), pour.red)
    }
    val foot = @Composable { m: Modifier -> Row(m, Arrangement.spacedBy(10.dp)) { LineButton("다시 해보기", { acts.again?.invoke(r) }, Modifier.weight(1f)); MainButton(acts.back, onBack, Modifier.weight(1.4f)) } }
    CompositionLocalProvider(LocalLanding provides scene?.let { it to land }) { Box(Modifier.fillMaxSize()) {
    if (two) TwoPage(modifier.fillMaxSize().background(pour.bg), { Column(Modifier.fillMaxSize().scrolls().padding(vertical = 16.dp), Arrangement.spacedBy(14.dp)) { title(Modifier.fillMaxWidth().rise(scene, .15f, .5f, 8f)); nums() } }) {
        Column(Modifier.weight(1f).fillMaxWidth().scrolls().padding(vertical = 16.dp), Arrangement.spacedBy(14.dp)) { if (r.score != null) Row(Modifier.fillMaxWidth(), Arrangement.End) { score() }; Column(Modifier.fillMaxWidth().rise(scene, .48f, .88f), Arrangement.spacedBy(14.dp)) { taste() }; Column(Modifier.fillMaxWidth().rise(scene, .56f, .96f), Arrangement.spacedBy(14.dp)) { rest() } }
        foot(Modifier.fillMaxWidth().padding(vertical = 10.dp).rise(scene, .64f, 1.04f))
    } else Column(modifier.fillMaxSize().background(pour.bg)) {
        Column(Modifier.weight(1f).fillMaxWidth().scrolls().padding(start = EDGE, end = EDGE, top = if (fresh) 16.dp else 0.dp, bottom = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            val one = Modifier.widthIn(max = 640.dp).fillMaxWidth()
            if (!fresh) Box(one) { StageHead(r.name, day(r.date), onBack.takeIf { showBack }, true, 2) { score() } }
            else Row(one, verticalAlignment = Alignment.CenterVertically) {
                title(Modifier.weight(1f).rise(scene, .15f, .5f, 8f)); score()
            }
            Column(one, Arrangement.spacedBy(14.dp)) { nums(); if (scene == null) { taste(); rest() } else { Column(Modifier.rise(scene, .48f, .88f), Arrangement.spacedBy(14.dp)) { taste() }; Column(Modifier.rise(scene, .56f, .96f), Arrangement.spacedBy(14.dp)) { rest() } } }
        }
        if (fresh) foot(Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp, vertical = 10.dp).widthIn(max = 640.dp).rise(scene, .64f, 1.04f))
    }
    } }
    if (scene != null && land != null) FinishFlight(scene, land)
    if (ask) AlertDialog(
        { ask = false }, containerColor = pour.card, title = { Text("이 기록을 지울까요?") }, text = { Text("지우면 되돌릴 수 없어요." + (if (r.uses.isNotEmpty()) " 이 추출에 쓴 원두는 남은 양에 다시 더해요." else "") + if (r.shared != null) " 커뮤니티에 등록한 것은 그대로 남아 있어요." else "") },
        confirmButton = { TextButton({ ask = false; onDelete(r.id) }) { Text("지우기", color = pour.red) } },
        dismissButton = { TextButton({ ask = false }) { Text("취소", color = pour.t2) } },
    )
    if (set != null) when (edit) {
        "grind" -> GrindDialog(r.grinder.orEmpty(), r.setting.orEmpty(), grinders(acts.all), emptyList(), null, { g, s -> set { it.grind(g, s, Calib(acts.all.filter { x -> x.id != r.id }, g).um(s)) } }) { edit = "" }
        "temp" -> NumberDialog("물 온도", r.tempC?.n().orEmpty(), "℃", "60~100℃ 사이로 적어요. 비우면 지워요.", { v -> if (v == null || v in 60.0..100.0) set { it.temp(v) } }, { edit = "" })
        "tds" -> NumberDialog("측정 TDS", r.tds?.f2().orEmpty(), "%", "TDS 측정값이에요. 비우면 지워요.", { v -> if (v == null || v in .1..5.0) set { it.tds(v) } }, { edit = "" })
        "note" -> NoteDialog(r.flavors, r.memo.orEmpty(), acts.flavors, { f, m -> set { it.note(f, m) } }) { edit = "" }
    }
}

/** 앱이 꺼져 빠진 데가 있음 */
@Composable
private fun BrokenCard(r: Record) = Section(if (r.halted) "${clock(r.seconds)}까지만 저장했어요" else r.gaps.let { l -> "${clock(l[0].from)}부터 ${Math.round(l[0].to - l[0].from)}초는 재지 못했어요" + if (l.size > 1) " · 모두 ${l.size}번" else "" }) {
    Text(whole((if (r.halted) "내리던 중에 앱이 꺼졌어요." else "그동안 앱이 꺼져 있었어요.") + if (r.steps.isNotEmpty()) " 점수와 커뮤니티 등록은 빠지고, 원두와 맛은 똑같이 적을 수 있어요." else " 원두와 맛은 똑같이 적을 수 있어요."), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun TdsBox(r: Record, e: Tds, onEdit: () -> Unit) = Section(if (r.tds != null) "측정 TDS" else "예상 TDS", "수율 ${(e.measured ?: e.ey).g()}%") {
    Text("${(r.tds ?: e.tds).f2()}%", color = pour.txt, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = TNUM))
    val d = (r.tds ?: 0.0) - e.plain
    Note(
        if (r.tds != null) "앱 예상 ${e.plain.f2()}% · 차이 ${if (d >= 0) "+" else ""}${d.f2()}${if (abs(d) < .03) " (거의 같음)" else if (d > 0) " (진하게)" else " (연하게)"}. 이 측정은 다음 예상을 고치는 데 쓰여요."
        else if (e.times > 0) "내 측정 ${e.times}번으로 보정했어요 (×${e.k.f2()})." else "비율과 조건으로 짐작한 농도예요. 진하기를 비교할 때만 보세요.", Modifier,
    )
    if (e.factors.isNotEmpty()) Note(e.factors)
    LineButton(if (r.tds != null) "측정값 고치기" else "TDS 측정값 적기", onEdit, Modifier.fillMaxWidth().padding(top = 12.dp))
}

/** 맛 노트: 6개까지 고르고 메모 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteDialog(f0: List<String>, m0: String, fl: Flavors?, onDone: (List<String>, String) -> Unit, onClose: () -> Unit) {
    var sel by rememberSaveable { mutableStateOf(f0) }; var memo by rememberSaveable { mutableStateOf(m0) }
    var tab by rememberSaveable { mutableStateOf(0) }; var q by rememberSaveable { mutableStateOf("") }
    fun tap(w: String) { if (w in sel) sel = sel - w else if (sel.size < 6) sel = sel + w }
    @Composable fun chips(l: List<String>) = FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
        l.forEach { w ->
            val c = fl?.color(w)?.let { Color(it) } ?: pour.well; val ink = if (c.luminance() > .3f) Color(0xFF1A1A1A) else Color.White; val on = w in sel
            PressBox({ tap(w) }, Modifier.semantics { selected = on }, shape = CircleShape, color = c, contentColor = ink, border = BorderStroke(if (on) 2.5.dp else 1.dp, if (on) pour.acc else pour.line)) { Text(w, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge) }
        }
    }
    AlertDialog(
        onClose, containerColor = pour.card, title = { Text("맛 노트 ${sel.size}/6", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.scrolls(), Arrangement.spacedBy(12.dp)) {
                if (sel.isNotEmpty()) chips(sel)
                Field("메모", memo, { memo = it }, hint = "예: 식을수록 단맛이 올라옴", max = 200)
                Field("맛 찾기", q, { q = it }, hint = "예: 자몽, 초콜렛")
                if (fl != null) {
                    if (q.isBlank()) ChipRow(fl.groups.mapIndexed { i, g -> i to g.first }, tab, { tab = it })
                    val l = if (q.isBlank()) fl.groups[tab].second.map { it.first } else fl.all.map { it.first }.filter { q.filterNot(Char::isWhitespace) in it.filterNot(Char::isWhitespace) }.take(40)
                    if (l.isEmpty()) Note("찾는 맛이 없어요. 메모에 적어 주세요.", Modifier) else chips(l)
                }
            }
        },
        confirmButton = { TextButton({ onDone(sel, memo); onClose() }) { Text("저장", color = pour.acc) } }, dismissButton = { TextButton(onClose) { Text("취소", color = pour.t2) } },
    )
}

@Composable
fun Empty(s: String, modifier: Modifier = Modifier.fillMaxSize()) = Box(modifier.background(pour.bg).padding(24.dp), Alignment.Center) {
    Text(s, color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}
