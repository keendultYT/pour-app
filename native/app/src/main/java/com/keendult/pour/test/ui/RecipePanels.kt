package com.keendult.pour.test.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.RecipeSheet
import com.keendult.pour.test.RecipeViewModel
import com.keendult.pour.test.data.Pour
import com.keendult.pour.test.data.Ratio
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.problem

/** 고르는 창에 더 필요한 것. [cup] = 컵 저울 연결됨 */
class PickMore(val records: List<Record> = emptyList(), val cup: Boolean = false, val follow: (Record) -> Unit = {}, /** 지금 고른 레시피 */ val now: String? = null, val attach: (Recipe?) -> Unit = {})

/** 레시피 창들. [onBrew] = 저울 화면에서 이 레시피로 (null이면 레시피 없이) */
@Composable
fun RecipePanels(vm: RecipeViewModel, more: PickMore = PickMore(), onBrew: (Recipe?) -> Unit) {
    val s = vm.sheet
    val kept = remember { arrayOfNulls<RecipeSheet>(1) }; if (s != null) kept[0] = s
    BottomPanel(s != null, { vm.sheet = null }, outside = s !is RecipeSheet.Form, from = vm.pickAt.takeIf { kept[0] == RecipeSheet.Pick }) {
        when (val x = kept[0]) {
            RecipeSheet.Drippers -> {
                PanelTitle("드리퍼")
                val c = vm.book.shown.groupingBy { it.group }.eachCount()
                Chips(Recipe.GROUPS.filter { it in c }.map { it to "$it ${c[it]}" }, vm.drip, { vm.drip = it; vm.sheet = null }, Modifier.padding(top = 14.dp))
            }
            RecipeSheet.Dose -> DosePanel(vm)
            RecipeSheet.Ratio -> RatioPanel(vm, onBrew)
            RecipeSheet.Hidden -> {
                PanelTitle("숨긴 레시피")
                vm.book.away.forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); LineButton("다시 보기", { vm.unhide(r); if (vm.book.away.size <= 1) vm.sheet = null })
                    }
                }
            }
            is RecipeSheet.Form -> FormPanel(vm, x)
            RecipeSheet.Pick -> PickPanel(vm, more, false, onBrew)
            RecipeSheet.Attach -> PickPanel(vm, more, true) { more.attach(it); vm.sheet = null }
            is RecipeSheet.Spin -> SpinPanel(x.pool, { vm.sheet = null; onBrew(it.of(vm.dose ?: it.dose)) })
            null -> {}
        }
    }
}

@Composable
private fun DosePanel(vm: RecipeViewModel) {
    var v by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(vm.dose ?: 15.0) }
    PanelTitle("원두 몇 g 쓰세요?")
    Stepper("${v.n()}g", "원두", { v = (v - 1).coerceAtLeast(5.0) }, { v = (v + 1).coerceAtMost(60.0) }, Modifier.fillMaxWidth().padding(top = 14.dp))
    Note("목록의 원두와 물이 이 양으로 바뀌어요. 비율은 그대로예요.")
    MainButton("${v.n()}g으로 보기", { vm.dose = v; vm.sheet = null }, Modifier.fillMaxWidth().padding(top = 14.dp))
}

@Composable
private fun PickPanel(vm: RecipeViewModel, more: PickMore, attach: Boolean, onBrew: (Recipe?) -> Unit) {
    var q by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }; var past by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(end = 40.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (attach) "무슨 레시피로 내렸나요" else "무엇으로 내릴까요", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (!attach) IconButton({ vm.spin(more.cup) }) { Glyph(Ico.shuffle, "오늘의 레시피 뽑기", tint = pour.t2) }
    }
    Field("", q, { q = it }, Modifier.padding(top = 6.dp, bottom = 8.dp), hint = "레시피 · 드리퍼 · 사람 이름 찾기")
    val book = vm.book
    val all = remember(book) { book.grouped(book.shown).flatten() }
    // 최근에 내린 것 먼저, 그다음 즐겨찾기 (웹과 같음)
    val top = remember(book, more.records) { (more.records.asSequence().map { it.name }.distinct().mapNotNull { n -> all.find { it.name == n } }.take(4).toList() + all.filter { it.key in book.fav }).distinctBy { it.key }.take(7) }
    val dual = remember(book) { all.filter { it.cut } }
    val curves = remember(more.records) { more.records.filter { !it.halted && it.samples.size > 5 && it.water > 20 && it.seconds > 20 }.take(6) }
    val hits = remember(book, q) { all.filter { it.matches(q) } }
    // 창이 열릴 때 막대가 위 줄부터 솟음. 밀어서 새로 보이는 줄은 이미 솟은 모습
    val rise = remember { Animatable(0f) }; LaunchedEffect(Unit) { rise.animateTo(1f, tween(1100, 160, androidx.compose.animation.core.LinearEasing)) }
    HintList(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * .5f).dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var at = 0
        fun line(r0: Recipe, k: String) = item(k + r0.key) {
            val r = if (r0.ratio || attach) r0 else r0.of(vm.dose ?: r0.dose)
            val n = at++; val goal = if (r0.cut) book.band(r0)?.let { (a, b) -> "커피액 ${a.n()}${if (b > a) "~${b.n()}" else ""}g 빼기" } else null
            PickLine(r.name, listOf("${r.dose.n()} → ${r.pourWater.n()}g", r.tempText, goal ?: r.end).filter { it.isNotEmpty() }.joinToString(" · "), r.key in book.fav, on = !attach && r.name == more.now, lead = { PourBars(r, 28.dp, rise = { ((rise.value * 1100 - minOf(n, 7) * 60) / 680f).coerceIn(0f, 1f) }) }) { onBrew(r) }
        }
        fun head(t: String, sub: String = "") = item("h$t") {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp), Arrangement.spacedBy(8.dp)) { Text(t, Modifier.alignByBaseline(), color = pour.t2, style = MaterialTheme.typography.labelLarge); if (sub.isNotEmpty()) Text(sub, Modifier.alignByBaseline(), color = pour.sub, style = MaterialTheme.typography.bodySmall) }
        }
        if (q.isNotBlank()) { hits.forEach { line(it, "s") }; if (hits.isEmpty()) item { Note("찾는 레시피가 없어요") }; return@HintList }
        item("none") { PickLine(if (attach) "레시피 붙이지 않기" else "저울만 쓰기", if (attach) "" else "무게 · 시간 · 유량만 측정해요", false, on = !attach && more.now == null, lead = if (attach) null else ({ Glyph(Ico.scale, null, 24.dp, pour.t2) })) { onBrew(null) } }
        if (!attach && curves.isNotEmpty()) {
            item("follow") { Unfold(past, head = { PickLine("내 기록 따라 내리기", "그 곡선을 따라 부으면 비슷한 정도를 점수로 알려 줘요", false, if (past) Ico.up else Ico.down, lead = { Glyph(Ico.curves, null, 24.dp, pour.t2) }) { past = !past } }) { curves.forEach { r -> Box(Modifier.padding(start = 14.dp, top = 8.dp)) { PickLine(r.name, listOfNotNull(day(r.date), amount(r), r.score?.let { "${it}점" }, r.follow?.let { "따라 ${it.second}점" }).joinToString(" · "), false) { more.follow(r) } } } } }
        }
        if (!attach && more.cup && dual.isNotEmpty()) { head("듀얼 모드 레시피"); dual.forEach { line(it, "d") } }
        if (top.isNotEmpty()) { head("최근 · 즐겨찾기"); top.forEach { line(it, "t") } }
        if (!attach && !more.cup && dual.isNotEmpty()) { head("듀얼 모드 레시피", "컵 저울을 연결하면 목표 커피액을 알려 줘요"); dual.forEach { line(it, "d") } }
        head("전체"); all.forEach { line(it, "a") }
    }
}

/** 고르는 창의 한 줄. [lead] = 왼쪽 그림(푸어 막대), [on] = 지금 고른 것 */
@Composable
private fun PickLine(a: String, b: String, fav: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, on: Boolean = false, lead: (@Composable () -> Unit)? = null, f: () -> Unit) = PressBox(f, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(if (on) 2.dp else 1.dp, if (on) pour.acc else pour.line)) {
    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (lead != null) Box(Modifier.width(58.dp), Alignment.CenterStart) { lead() }
        Column(Modifier.weight(1f)) {
            Text(a, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (b.isNotEmpty()) Text(b, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (icon != null) Glyph(icon, null, 20.dp, pour.sub)
        if (fav) Glyph(Ico.starOn, "즐겨찾기", 18.dp, pour.acc)
        if (on) Glyph(Ico.check, "지금 고른 것", 20.dp, pour.acc)
    }
}

// ---------- 오늘의 레시피 ----------
@Composable
fun ColumnScope.SpinPanel(pool: List<Recipe>, onGo: (Recipe) -> Unit, seed: kotlin.random.Random = kotlin.random.Random.Default) {
    var round by remember { mutableIntStateOf(0) }
    val reel = remember(round) { List((pool.size * 3).coerceIn(28, 46)) { pool.random(seed) } }
    val win = reel[reel.size - 2]
    val at = remember(round) { Animatable(0f) }
    var done by remember(round) { mutableStateOf(false) }
    val hap = LocalHapticFeedback.current
    val row = 60.dp
    LaunchedEffect(round) {
        at.animateTo((reel.size - 3).toFloat(), tween(3200, easing = CubicBezierEasing(.12f, .75f, .18f, 1f)))
        done = true; hap.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    PanelTitle("오늘의 레시피")
    Box(Modifier.fillMaxWidth().padding(top = 14.dp).height(row * 3).clipToBounds()) {
        Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset { IntOffset(0, -(at.value * row.toPx()).toInt()) }) {
            reel.forEachIndexed { i, r ->
                Column(Modifier.fillMaxWidth().height(row).padding(horizontal = 14.dp), Arrangement.Center) {
                    Text(r.name, color = if (done && i == reel.size - 2) pour.acc else pour.txt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf("${r.dose.n()}g", r.tempText, r.tag).filter { it.isNotEmpty() }.joinToString(" · "), color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(row).border(1.5.dp, pour.acc, RoundedCornerShape(12.dp)))
    }
    Note(if (done) "${win.name} 어때요?" else "${pool.size}개 중에서 고르는 중")
    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
        LineButton("다시 돌리기", { round++ }, Modifier.weight(1f), enabled = done); MainButton("이걸로 내리기", { onGo(win) }, Modifier.weight(1.4f), enabled = done)
    }
}

// ---------- 비율 레시피 ----------
@Composable
private fun Bar(v: Double, from: Float, to: Float, name: String, onChange: (Double) -> Unit, modifier: Modifier = Modifier) = Slider(
    v.toFloat(), { onChange(Math.round(it * 2) / 2.0) }, modifier.semantics { contentDescription = name }, valueRange = from..to,
    colors = SliderDefaults.colors(thumbColor = pour.btn, activeTrackColor = pour.btn, inactiveTrackColor = pour.line),
)

@Composable
private fun RatioPanel(vm: RecipeViewModel, onBrew: (Recipe?) -> Unit) {
    var c by remember { mutableStateOf(vm.book.ratio) }
    var open by remember { mutableIntStateOf(-1) }
    // 끄는 동안은 저장하지 않고 창을 닫을 때 한 번
    val last by rememberUpdatedState(c)
    DisposableEffect(Unit) { onDispose { vm.ratio(last) } }
    val num = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM)
    PanelTitle("비율 레시피")
    Note("푸어마다 원두 몇 배까지 부을지(누적) 적어 두면, 원두 g만 바꿔도 물이 따라가요.")
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.SpaceBetween) {
        Text("원두 ${c.dose.n()}g", style = num); Text("물 ${Math.round(c.dose * c.x.last())}g · 1:${c.x.last().n()}", color = pour.acc, style = num)
    }
    Bar(c.dose, 8f, 30f, "원두 g", { c = c.copy(dose = it) })
    Options(Ratio.STYLES.map { (k, v) -> k to "$k 1:${v.last().n()}" }, c.style, { c = c.styled(it) })
    c.x.forEachIndexed { i, x ->
        val name = if (i == 0) "뜸" else if (i == c.x.lastIndex) "마지막" else "${i}차"
        Unfold(open == i, head = { Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(name, Modifier.widthIn(min = 48.dp), color = pour.t2, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text("×${x.n()}", Modifier.widthIn(min = 48.dp), maxLines = 1, color = pour.sub, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM))
            Text("${Math.round(c.dose * x)}g", Modifier.weight(1f), style = num)
            Chip(c.at[i]?.let(::clock) ?: "물 빠지면", open == i, { if (i > 0) open = if (open == i) -1 else i })
        }
        Bar(x, .5f, maxOf(20f, c.x.last().toFloat() + 2), "$name 배수", { c = c.set(i, it) }) }) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            val base = c.at[i] ?: ((c.at.take(i).filterNotNull().lastOrNull() ?: 0.0) + 30)
            Stepper(c.at[i]?.let(::clock) ?: "-", "$name 시작", { c = c.time(i, if (c.at[i] == null) base else base - 5) }, { c = c.time(i, if (c.at[i] == null) base else base + 5) }, Modifier.weight(1f))
            Chip("물이 거의 빠지면", c.at[i] == null, { c = c.time(i, if (c.at[i] == null) base else null) })
        } }
    }
    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
        LineButton("푸어 더하기", { c = c.add() }, Modifier.weight(1f), enabled = c.x.last() < 30); LineButton("마지막 빼기", { c = c.drop(); open = -1 }, Modifier.weight(1f), enabled = c.x.size > 2)
    }
    Label("끝나는 시간")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stepper(clock(c.endMin), "끝 시간 앞", { c = c.copy(endMin = (c.endMin - 5).coerceAtLeast(30.0)) }, { c = c.copy(endMin = c.endMin + 5, endMax = maxOf(c.endMax, c.endMin + 5)) }, Modifier.weight(1f))
        Stepper(clock(c.endMax), "끝 시간 뒤", { val v = (c.endMax - 5).coerceAtLeast(30.0); c = c.copy(endMax = v, endMin = minOf(c.endMin, v)) }, { c = c.copy(endMax = c.endMax + 5) }, Modifier.weight(1f))
    }
    Label("물 온도")
    Stepper("${c.temp.n()}℃", "물 온도", { c = c.copy(temp = (c.temp - 1).coerceAtLeast(70.0)) }, { c = c.copy(temp = (c.temp + 1).coerceAtMost(100.0)) }, Modifier.fillMaxWidth())
    MainButton("${c.dose.n()}g으로 내리기", { vm.sheet = null; onBrew(c.recipe()) }, Modifier.fillMaxWidth().padding(top = 16.dp))
}

// ---------- 내 레시피 ----------
/** '1:05'나 '65'(초), '210'(2:10)을 읽음. 빈칸이면 null, 못 읽으면 NaN */
fun seconds(s: String): Double? {
    val v = s.trim(); if (v.isEmpty()) return null
    Regex("^(\\d{1,2})[:.](\\d{1,2})$").find(v)?.let { m -> val (a, b) = m.destructured; if (b.toInt() < 60) return a.toInt() * 60.0 + b.toInt() }
    if (Regex("^\\d{3,4}$").matches(v) && v.takeLast(2).toInt() < 60) return v.dropLast(2).toInt() * 60.0 + v.takeLast(2).toInt()
    if (Regex("^\\d{1,2}$").matches(v)) return v.toDouble()
    return Double.NaN
}

internal data class Line(val from: Pour?, val name: String, val g: String, val at: String)

/** 레시피 추가 창에 적던 것. 창(시트)이 들고 있어서 화면을 돌리거나 접고 펴도 그대로 */
internal class FormDraft(f: RecipeSheet.Form) {
    private val r = f.from
    var name by mutableStateOf(r?.name?.let { if (f.copy) it.replace(Regex(" · [\\d.]+g$"), "") + " · 내 버전 ${r.dose.n()}g" else it }.orEmpty())
    var dose by mutableStateOf(r?.dose?.n().orEmpty())
    var temp by mutableStateOf(r?.tempText.orEmpty())
    var drip by mutableStateOf(r?.dripperText.orEmpty())
    var lo by mutableStateOf(r?.endMin?.let(::clock).orEmpty())
    var hi by mutableStateOf(r?.endMax?.let(::clock).orEmpty())
    var prep by mutableStateOf(r?.prep.orEmpty())
    var err by mutableStateOf("")
    val l = mutableStateListOf<Line>().apply {
        if (r == null) addAll(listOf(Line(null, "뜸", "", "0:00"), Line(null, "1차 푸어", "", "0:40"))) else addAll(r.pours.map { Line(it, it.name, it.target.n(), it.at?.let(::clock).orEmpty()) })
    }
}

@Composable
private fun FormPanel(vm: RecipeViewModel, f: RecipeSheet.Form) {
    val r = f.from; val d = remember(f) { f.draft ?: FormDraft(f).also { f.draft = it } }
    var name by d::name; var dose by d::dose; var temp by d::temp; var drip by d::drip; var lo by d::lo; var hi by d::hi; var prep by d::prep; var err by d::err; val l = d.l
    fun save() {
        val a = seconds(lo); val b = seconds(hi); val ts = l.mapIndexed { i, x -> if (i == 0) 0.0 else seconds(x.at) }
        if (listOfNotNull(a, b).any { it.isNaN() } || ts.any { it?.isNaN() == true }) { err = "시간은 1:05처럼 적어 주세요"; return }
        val pours = l.mapIndexed { i, x ->
            val g = x.g.num() ?: 0.0
            (x.from ?: Pour("", 0.0, 0.0)).let { p -> p.copy(name = x.name.ifBlank { "${i + 1}번째 푸어" }, target = g, at = ts[i], targetMax = p.targetMax.takeIf { g == p.target }) }
        }
        val base = r ?: Recipe("", "", "", "", "", 1.0, "", "", "", null, null, pours)
        val g0 = dose.num() ?: 0.0
        val o = base.copy(
            id = if (r != null && !f.copy) r.id else vm.newId(), name = name.trim(), by = if (r == null) "내가 추가한 레시피" else if (f.copy) "'${r.name}'에서 바꿈" else r.by, tag = if (f.copy || r == null) "" else r.tag,
            dripper = drip.trim().ifEmpty { "드리퍼 미기재" }, dose = g0, temp = temp.trim().ifEmpty { "온도 미기재" }, prep = prep.trim(), pours = pours, endMin = a.takeIf { b != null }, endMax = b.takeIf { a != null },
            raw = if (f.copy) org.json.JSONObject(r?.raw?.ifEmpty { "{}" } ?: "{}").apply { remove("tag"); remove("tagCls"); remove("cupTarget") }.toString() else r?.raw.orEmpty(),
        )
        err = o.problem() ?: run { vm.save(o); vm.sheet = null; "" }
    }
    PanelTitle(if (r == null) "레시피 추가" else if (f.copy) "복사해서 내 레시피로" else "레시피 고치기")
    Field("이름", name, { name = it }, Modifier.padding(top = 14.dp), hint = "예: 아침용 · 15g")
    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        Field("원두", dose, { dose = it }, Modifier.weight(1f), unit = "g", number = true); Field("물 온도", temp, { temp = it }, Modifier.weight(1.4f), hint = "예: 92℃")
    }
    Field("드리퍼", drip, { drip = it }, Modifier.padding(top = 12.dp), hint = "예: V60")
    Label("푸어 · 그때까지 부은 양과 시작 시간")
    l.forEachIndexed { i, x ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Field("", x.name, { l[i] = x.copy(name = it) }, Modifier.weight(1.3f), hint = "${i + 1}번째 이름")
            Field("", x.g, { l[i] = x.copy(g = it) }, Modifier.weight(1f), hint = "누적", unit = "g", number = true)
            if (i == 0) Text("0:00", Modifier.weight(.9f).padding(start = 14.dp), color = pour.sub, style = MaterialTheme.typography.bodyLarge)
            else Field("", x.at, { l[i] = x.copy(at = it) }, Modifier.weight(.9f), hint = "물 빠지면", max = 5)
            if (l.size > 1) IconButton({ l.removeAt(i) }, Modifier.width(36.dp)) { Glyph(Ico.close, "${i + 1}번째 푸어 빼기", 18.dp, pour.sub) }
        }
    }
    LineButton("푸어 더하기", { val z = l.last(); l.add(Line(null, "${l.size}차 푸어", z.g.num()?.let { (it + 50).n() }.orEmpty(), seconds(z.at)?.takeIf { !it.isNaN() }?.let { clock(it + 30) }.orEmpty())) }, Modifier.fillMaxWidth())
    Note("시작 시간을 비우면 '물이 거의 빠지면' 붓는 푸어가 돼요.")
    Label("끝나는 시간 (없으면 비워 두기)")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Field("", lo, { lo = it }, Modifier.weight(1f), hint = "2:30", max = 5); Text("~", color = pour.sub); Field("", hi, { hi = it }, Modifier.weight(1f), hint = "3:00", max = 5)
    }
    Field("메모", prep, { prep = it }, Modifier.padding(top = 12.dp), hint = "준비할 것 · 분쇄도", max = 600)
    if (err.isNotEmpty()) Note(err, warn = true)
    MainButton("저장", ::save, Modifier.fillMaxWidth().padding(top = 16.dp))
}
