package com.keendult.pour.test.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keendult.pour.test.Capped
import com.keendult.pour.test.LinkPage
import com.keendult.pour.test.LinkViewModel
import com.keendult.pour.test.ailink.Knock
import com.keendult.pour.test.ailink.LinkState
import com.keendult.pour.test.ailink.MyAi
import com.keendult.pour.test.ailink.Offer
import com.keendult.pour.test.ailink.beans
import com.keendult.pour.test.ailink.recipe
import com.keendult.pour.test.ailink.why
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.md
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.today0
import com.keendult.pour.test.data.won
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 'AI가 보낸 제안 N개' */
@Composable
internal fun OfferBox(n: Int, onClick: () -> Unit, modifier: Modifier = Modifier) = PressBox(
    onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.5.dp, pour.acc),
) {
    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Glyph(Ico.inbox, null, tint = pour.acc)
        Column(Modifier.weight(1f)) { Text("AI가 보낸 제안 ${n}개", style = MaterialTheme.typography.titleSmall); Text("확인하고 저장해야 들어가요", color = pour.sub, style = MaterialTheme.typography.bodySmall) }
        Glyph(Ico.next, null, tint = pour.acc)
    }
}

@Composable
internal fun Plate(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Surface(
    modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line),
) { Column(Modifier.padding(horizontal = 16.dp), content = content) }

@Composable
internal fun SwitchLine(t: String, sub: String, on: Boolean, f: ((Boolean) -> Unit)?) = Row(
    Modifier.fillMaxWidth().then(if (f != null) Modifier.toggleable(on, role = Role.Switch, onValueChange = f) else Modifier).heightIn(min = 56.dp).padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.titleSmall); Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
    if (f != null) Knob(on) else Text("늘 허용", color = pour.sub, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun Title2(t: String) = Text(t, Modifier.padding(start = 2.dp, top = 8.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall)
@Composable
private fun Small(t: String, modifier: Modifier = Modifier) = Text(t, modifier, color = pour.sub, style = MaterialTheme.typography.bodySmall)

internal fun ago(t: Long, now: Long) = when { now - t < 60_000 -> "방금"; now - t < 3_600_000 -> "${(now - t) / 60_000}분 전"; t >= today0(now) -> SimpleDateFormat("H:mm", Locale.US).format(Date(t)); else -> md(t) }

@Composable
fun LinkScreens(vm: LinkViewModel, /** 앱에서 바로 답하는 AI */ mine: MyAi?, onPick: () -> Unit, beans: List<Bean>, onRecipe: (Recipe) -> Unit, newId: () -> String) {
    val p = vm.page; val s = vm.state
    TopBack(p != null, vm::back)
    if (p != null) {
        val o = (p as? LinkPage.One)?.let { x -> s.offers.find { it.id == x.id } }
        Column(Modifier.fillMaxSize().background(pour.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(vm::back) { Glyph(Ico.back, "뒤로", tint = pour.txt) }
                Capped { Text(when { p is LinkPage.One && o?.kind == "beans" -> "새 원두"; p is LinkPage.One -> "새 레시피"; p == LinkPage.Box -> "AI가 보낸 제안"; p == LinkPage.Home -> "PC의 AI와 함께 보기"; else -> "AI 연결" }, Modifier.padding(start = 4.dp), color = pour.txt, style = MaterialTheme.typography.titleMedium, maxLines = 1) }
            }
            when {
                p == LinkPage.Hub -> Hub(vm, s, mine, onPick)
                p == LinkPage.Home -> Home(vm, s)
                o == null -> Offers(vm, s)
                o.kind == "beans" -> Beans(o, beans, Modifier.weight(1f)).also { Foot("원두 저장하기", { vm.drop(o) }) { vm.keepBeans(o) } }
                else -> Rec(o, Modifier.weight(1f)).also { Foot("내 레시피로 저장", { vm.drop(o) }) { o.recipe(newId())?.let { onRecipe(it); vm.keptRecipe(o) } } }
            }
        }
    }
    Knocking(s.knock, vm.link::answer)
}

/** 한 칸 또는 두 칸 */
@Composable
internal fun Pages(modifier: Modifier, left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    if (twoUp()) TwoPage(modifier, { Column(Modifier.fillMaxSize().scrolls().padding(bottom = 16.dp), Arrangement.spacedBy(12.dp), content = left) }) { Column(Modifier.fillMaxSize().scrolls().padding(bottom = 16.dp), Arrangement.spacedBy(12.dp), content = right) }
    else BoxWithConstraints(modifier.fillMaxWidth(), Alignment.TopCenter) { Column(Modifier.widthIn(max = 640.dp).fillMaxSize().scrolls().padding(horizontal = EDGE).padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) { left(); right() } }
}

/** 할 일 하나: 제목과 설명, 지금 상태, 단추 */
@Composable
private fun Job(t: String, sub: String, now: String, more: String, button: String, first: Boolean, f: () -> Unit) = Plate {
    Column(Modifier.padding(vertical = 14.dp)) {
        Text(t, style = MaterialTheme.typography.titleMedium); Small(sub, Modifier.padding(top = 4.dp))
        HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 12.dp), color = pour.line)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(now, style = MaterialTheme.typography.titleSmall); if (more.isNotEmpty()) Small(more) }
            LineButton(button, f, color = if (first) pour.acc else pour.txt)
        }
    }
}

@Composable
private fun ColumnScope.Hub(vm: LinkViewModel, s: LinkState, mine: MyAi?, onPick: () -> Unit) {
    val now = remember(s) { System.currentTimeMillis() }; val pal = s.pals.maxByOrNull { it.at }
    Pages(Modifier.weight(1f), {
        if (s.offers.isNotEmpty()) OfferBox(s.offers.size, { vm.page = LinkPage.Box })
        Job("앱에서 조언 받기", "추출 기록에서 누르면 답이 앱에 바로 나와요.", mine?.kind?.who ?: "아직 안 정했어요", mine?.model?.removePrefix("models/").orEmpty(), if (mine == null) "AI 정하기" else "바꾸기", mine == null, onPick)
    }) {
        Job("PC의 AI와 함께 보기", "PC에서 물어보면 그 AI가 내 기록을 읽고 답해요. 새 레시피와 원두도 보내 줘요.", if (pal == null) "아직 연결 안 했어요" else vm.pals,
            if (pal == null) "" else if (!s.on) "지금은 꺼져 있어요" else "${pal.place} · ${ago(pal.at, now)}", if (pal == null) "PC 연결하기" else "관리", pal == null) { vm.page = LinkPage.Home }
    }
}

@Composable
private fun ColumnScope.Home(vm: LinkViewModel, s: LinkState) {
    val now = remember(s) { System.currentTimeMillis() }
    Pages(Modifier.weight(1f), {
        if (s.offers.isNotEmpty()) OfferBox(s.offers.size, { vm.page = LinkPage.Box })
        Plate { SwitchLine("같은 와이파이의 AI 허용", "더블블룸이 화면에 보이는 동안만 열려요", s.on) { vm.link.turn(it) } }
        Plate {
            Column(Modifier.padding(vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                if (!s.on) {
                    Text("PC에서 쓰는 AI가 내 원두와 추출 기록을 읽고, 새 원두나 레시피를 제안할 수 있어요.", style = MaterialTheme.typography.bodyMedium)
                    Small("연결한 AI가 읽은 내용은 그 AI를 만든 회사로 전송돼요. 믿을 수 있는 집 와이파이에서만 켜 주세요.", Modifier.padding(top = 8.dp))
                } else if (!s.wifi) Text("와이파이에 연결하면 PC에 넣을 주소가 나와요.", style = MaterialTheme.typography.bodyMedium)
                else if (s.failed) Text("지금은 열 수 없어요. 껐다가 다시 켜 주세요.", style = MaterialTheme.typography.bodyMedium)
                else {
                    Small(if (s.pals.isEmpty()) "PC 브라우저 주소창에 넣어 주세요" else "다른 PC를 연결할 때 넣는 주소")
                    Text(s.addr.orEmpty(), Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
                    Small("PC와 폰이 같은 와이파이에 있어야 해요. 연결할 때는 이 화면을 켜 두세요.")
                }
            }
        }
    }) {
        if (s.pals.isNotEmpty()) {
            Title2("연결된 AI")
            s.pals.forEach { a ->
                Plate {
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(a.name, style = MaterialTheme.typography.titleSmall); Small("${a.place} · ${ago(a.at, now)}") }
                        LineButton("연결 끊기", { vm.link.cut(a.id) })
                    }
                    if (s.addr != null && a.addr != s.addr) Small("폰의 와이파이 주소가 바뀌어 지금은 이 AI가 찾지 못해요. 연결을 끊고 PC에서 다시 연결해 주세요.", Modifier.padding(bottom = 12.dp))
                    HorizontalDivider(color = pour.line)
                    SwitchLine("제안 받기", "원두와 레시피를 보낼 수 있어요. 저장은 내가 해요", a.propose) { vm.link.propose(a.id, it) }
                }
            }
        }
        if (s.on || s.did.isNotEmpty()) {
            Title2("최근에 한 일")
            Plate { Column(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(6.dp)) { if (s.did.isEmpty()) Small("아직 없어요.") else s.did.take(8).forEach { Small("${ago(it.at, now)} · ${it.text}") } } }
        }
        Title2("AI가 못 하는 것")
        Plate { Small("기록을 지우거나 고치기, 확인 없이 저장하기, 저울과 프린터 움직이기", Modifier.padding(vertical = 12.dp)) }
    }
}

@Composable
private fun ColumnScope.Offers(vm: LinkViewModel, s: LinkState) {
    val now = remember(s) { System.currentTimeMillis() }; val two = twoUp()
    val say = @Composable {
        val t = vm.said.ifEmpty { if (s.offers.isEmpty()) "확인할 제안이 없어요" else "" }
        if (t.isNotEmpty()) Text(t, Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = pour.txt, style = MaterialTheme.typography.bodyMedium)
    }
    val one = @Composable { o: Offer ->
        PressBox({ vm.page = LinkPage.One(o.id) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(title(o), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis); Small("${o.who} · ${ago(o.at, now)}") }
                Glyph(Ico.next, null, tint = pour.sub)
            }
        }
    }
    Pages(Modifier.weight(1f), { say(); s.offers.filterIndexed { i, _ -> !two || i % 2 == 0 }.forEach { one(it) } }) { if (two) s.offers.filterIndexed { i, _ -> i % 2 == 1 }.forEach { one(it) } }
}
private fun title(o: Offer) = if (o.kind == "beans") o.beans(0).let { l -> if (l.size == 1) "새 원두 · ${l[0].name}" else "새 원두 ${l.size}개 · ${l[0].name} 외" } else "새 레시피 · ${o.recipe("c0")?.name.orEmpty()}"

@Composable
private fun Foot(yes: String, onNo: () -> Unit, onYes: () -> Unit) = Column {
    HorizontalDivider(color = pour.line)
    if (twoUp()) TwoPage(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(with(androidx.compose.ui.platform.LocalDensity.current) { 52.sp.toDp() }.coerceAtLeast(52.dp)), { LineButton("버리기", onNo, Modifier.fillMaxWidth()) }) { MainButton(yes, onYes, Modifier.fillMaxWidth()) }
    else Row(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(8.dp)) { LineButton("버리기", onNo, Modifier.weight(1f)); MainButton(yes, onYes, Modifier.weight(2f)) }
}

@Composable
private fun Row2(k: String, v: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    Text(k, Modifier.width(with(androidx.compose.ui.platform.LocalDensity.current) { MaterialTheme.typography.bodyMedium.fontSize.toDp() } * 5.8f), color = pour.sub, style = MaterialTheme.typography.bodyMedium); Text(v, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Beans(o: Offer, have: List<Bean>, modifier: Modifier) {
    val l = remember(o) { o.beans(0) }; val raw = remember(o) { o.body.getJSONArray("beans") }
    val one = @Composable { i: Int ->
        val b = l[i]; val x = raw.getJSONObject(i); val bags = x.optInt("bags", 1)
        Plate {
            Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(8.dp)) {
                Text(b.name, style = MaterialTheme.typography.titleSmall)
                if (have.any { it.name.equals(b.name, true) }) Small("같은 이름의 원두가 이미 있어요. 저장하면 하나 더 생겨요.")
                Row2("무게", if (bags > 1) "${x.optDouble("g").n()}g × $bags = ${b.total.n()}g" else "${b.total.n()}g"); Row2("가격", b.price?.let { won(it.toDouble()) } ?: "없음")
                Row2("로스팅 날짜", b.roast?.let { SimpleDateFormat("yyyy.M.d", Locale.US).format(Date(it)) } ?: "없음"); Row2("로스팅 정도", b.levelName.ifEmpty { "없음" })
                listOf("로스터리" to b.roaster, "산지" to listOf(b.origin, b.region).filter { it.isNotEmpty() }.joinToString(" "), "품종" to b.variety, "가공" to b.process, "노트" to b.notes).filter { it.second.isNotEmpty() }.forEach { Row2(it.first, it.second) }
            }
        }
    }
    Pages(modifier, {
        Text(if (l.any { it.roast == null }) "로스팅 날짜가 없는 원두는 저장한 뒤 원두 칸에서 적을 수 있어요." else "내용이 맞는지 확인해 주세요.", Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), color = pour.txt, style = MaterialTheme.typography.bodyMedium)
        l.indices.filter { it % 2 == 0 || !twoUp() }.forEach { one(it) }
    }) { if (twoUp()) l.indices.filter { it % 2 == 1 }.forEach { one(it) } }
}

@Composable
private fun Rec(o: Offer, modifier: Modifier) {
    val r = remember(o) { o.recipe("c0") } ?: return
    Pages(modifier, {
        Plate {
            Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(8.dp)) {
                Text(r.name, style = MaterialTheme.typography.titleSmall)
                Row2("원두 → 물", "${r.dose.n()}g → ${r.pourWater.n()}g")
                listOf("온도" to r.tempText, "분쇄도" to r.grindNote, "드리퍼" to r.dripperText, "끝나는 시간" to r.end, "준비" to r.prep).filter { it.second.isNotEmpty() }.forEach { Row2(it.first, it.second) }
            }
        }
        Plate {
            Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
                r.pours.forEach { p ->
                    Column {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                            val t = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum")
                            Text(clock(p.at ?: 0.0), style = t); Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(p.goal, style = t)
                        }
                        if (p.tip.isNotEmpty()) Small(p.tip, Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }) {
        Title2("이렇게 고른 이유")
        Plate { Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(8.dp)) { o.why.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) } } }
        Small("AI가 적은 내용이라 틀릴 수 있어요. 내리기 전에 한 번 확인해 주세요.", Modifier.padding(horizontal = 2.dp))
    }
}

/** 연결 요청. 무엇이 어디로 가는지 알리고, 눌러서 동의해야만 연결됨 (바깥이나 뒤로가기는 거절) */
@Composable
private fun Knocking(k: Knock?, answer: (Boolean?) -> Unit) {
    var last by remember { mutableStateOf<Knock?>(null) }; if (k != null) last = k
    var propose by remember(last?.id) { mutableStateOf(true) }
    BottomPanel(k != null, { answer(null) }, outside = false) {
        val x = last ?: return@BottomPanel
        PanelTitle("연결할까요?")
        Text("${x.place}에서 연결하려고 해요. PC 화면의 번호와 같은지 확인해 주세요.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        Text("${x.code.take(3)} ${x.code.drop(3)}", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum", letterSpacing = 3.sp), maxLines = 1, softWrap = false)
        HorizontalDivider(color = pour.line)
        SwitchLine("읽기", "원두, 추출 기록, 레시피", true, null)
        HorizontalDivider(color = pour.line)
        SwitchLine("제안하기", "보낸 것은 내가 저장해야 들어가요", propose) { propose = it }
        Text("동의하면 이 AI가 내 원두, 추출 기록과 메모, 레시피를 읽고, 그 내용이 AI를 만든 회사로 전송돼요. 언제든 연결을 끊을 수 있어요.", Modifier.fillMaxWidth().padding(top = 8.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(12.dp), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { LineButton("거절", { answer(null) }, Modifier.weight(1f).fillMaxHeight()); MainButton("동의하고 연결", { answer(propose) }, Modifier.weight(2f).fillMaxHeight()) }
    }
}
