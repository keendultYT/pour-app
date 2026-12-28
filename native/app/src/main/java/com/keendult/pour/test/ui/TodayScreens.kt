package com.keendult.pour.test.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.Guide
import com.keendult.pour.test.TodayViewModel
import com.keendult.pour.test.data.*
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.ScaleState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// 처음 쓰는 날의 카드 · 안내 창과 오늘의 한 장 (시안: pour-guide mock/today-card)

/** 카드 겉면. [cta] = 주황 버튼 글, [nudge] = 손가락이 세 번 눌러 보임 */
internal class Face(val label: String, val title: String, val sub: String, val cells: List<Boolean>, val say: String, val tip: Boolean = false, val cta: String? = null, val play: Boolean = false, val nudge: Boolean = false, val link: String = "", val go: () -> Unit) {
    /** 보이는 것이 같으면 같은 카드: 다른 화면이 바뀔 때마다 다시 나타나지 않게 */
    private val key get() = listOf(label, title, sub, cells, say, tip, cta, play, nudge, link)
    override fun equals(other: Any?) = other is Face && other.key == key; override fun hashCode() = key.hashCode()
}

/** 눌러 보라고 퍼지는 테두리. [go]가 바뀔 때마다 세 번 하고 멈춤 */
@Composable
private fun rememberNudge(go: Any?, on: Boolean): State<Float> {
    val p = remember { Animatable(0f) }
    LaunchedEffect(go, on) { p.snapTo(0f); if (!on || coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect; delay(600); repeat(3) { p.snapTo(0f); p.animateTo(1f, tween(1900, easing = LinearEasing)) }; p.snapTo(0f) }
    return p.asState()
}
private fun Modifier.ringOut(p: State<Float>, r: Dp, col: Color) = graphicsLayer { val v = p.value; val k = 1 - .035f * at(v, .2f, .32f) * (1 - at(v, .34f, .48f)); scaleX = k; scaleY = k }.drawBehind {
    val u = (p.value - .32f) / .5f; if (u <= 0 || u >= 1) return@drawBehind; val o = 11.dp.toPx() * u
    drawRoundRect(col, Offset(-o, -o), Size(size.width + o * 2, size.height + o * 2), CornerRadius(r.toPx() + o), Stroke(3.dp.toPx() * (1 - u) + 1), .75f * (1 - u))
}
/** 안내가 빨려 들어간 뒤 그 카드가 부름 */
@Composable internal fun Modifier.calls(n: Int): Modifier { val p = rememberNudge(n, n > 0); return ringOut(p, 12.dp, pour.btn) }

/** 네모 칸들. 새로 채워지는 칸은 통통 */
@Composable
internal fun Cells(l: List<Boolean>, say: String, modifier: Modifier = Modifier) = Row(modifier.clearAndSetSemantics { contentDescription = say }, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
    val c = pour
    l.forEach { on ->
        val a = remember { Animatable(if (on) 1f else 0f) }; LaunchedEffect(on) { if (on) a.animateTo(1f, spring(dampingRatio = .4f, stiffness = 320f)) else a.snapTo(0f) }
        Canvas(Modifier.size(12.dp, 16.dp)) { val r = CornerRadius(3.5.dp.toPx()); val w = 1.5.dp.toPx(); drawRoundRect(c.dotOff, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), r, Stroke(w)); val k = a.value; val up = -10.dp.toPx() * (1 - k.coerceAtMost(1f)); if (k > 0) withTransform({ translate(0f, up); scale(k, k) }) { drawRoundRect(c.btn, cornerRadius = r) } }
    }
}

/** 저울 화면 아래 빈칸의 카드. 자리 높이에 맞춰 셋 가운데 하나로 */
@Composable
internal fun TodayCard(f: Face, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val k = LocalDensity.current.fontScale.coerceAtLeast(1f); val big = maxHeight >= 92.dp + 62.dp * k; val mid = maxHeight >= 34.dp + 58.dp * k; val c = pour
    PressBox(f.go, Modifier.fillMaxWidth().then(if (maxHeight < 190.dp * k) Modifier.fillMaxHeight() else Modifier.heightIn(min = 168.dp)), shape = RoundedCornerShape(16.dp), color = c.card, contentColor = c.txt, border = BorderStroke(1.dp, c.line)) {
        Crossfade(f, label = "face", animationSpec = tween(300)) { x ->
            val nudge = rememberNudge(x.title, x.nudge)
            @Composable fun head() = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (x.tip) Tip(); Text(x.label, Modifier.weight(1f), color = c.sub, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); if (x.cells.isNotEmpty()) Cells(x.cells, x.say) }
            @Composable fun title(top: Dp) = Text(x.title, Modifier.padding(top = top), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            @Composable fun sub() { if (x.sub.isNotEmpty()) Text(x.sub, Modifier.padding(top = 1.dp), color = c.t2, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (big) Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 13.dp)) {
                head(); title(6.dp); sub(); Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
                if (x.cta == null) Text(x.link, color = c.acc, style = MaterialTheme.typography.labelLarge)
                else Box(Modifier.fillMaxWidth().ringOut(nudge, 12.dp, c.btn).height(46.dp).background(c.btn, RoundedCornerShape(12.dp)), Alignment.Center) {
                    com.keendult.pour.test.Capped { Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { if (x.play) Glyph(Ico.play, null, 18.dp, c.btnInk); Text(x.cta, color = c.btnInk, style = MaterialTheme.typography.labelLarge, maxLines = 1) } }
                    Finger(nudge, Modifier.align(Alignment.CenterEnd).padding(end = 34.dp))
                }
            } else Row(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = if (mid) 10.dp else 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { if (mid) { head(); title(3.dp); sub() } else title(0.dp) }
                if (x.cta == null) Glyph(Ico.next, null, 18.dp, c.sub) else Box(Modifier.ringOut(nudge, 22.dp, c.btn).size(if (mid) 44.dp else 36.dp).background(c.btn, CircleShape), Alignment.Center) { Glyph(if (x.play) Ico.play else Ico.next, null, 20.dp, c.btnInk); Finger(nudge, Modifier) }
            }
        }
    }
}
@Composable private fun Tip() = Text("꿀팁", Modifier.background(pour.txt, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp), color = pour.bg, style = MaterialTheme.typography.labelMedium, maxLines = 1)
@Composable
private fun Finger(p: State<Float>, modifier: Modifier) = Canvas(modifier.size(28.dp)) { val v = p.value; val a = at(v, .02f, .18f) * (1 - at(v, .52f, .74f)); if (a > 0) drawCircle(Color.Black, size.minDimension / 2 * (1 - .22f * at(v, .2f, .32f) * (1 - at(v, .34f, .48f))), center + Offset(0f, 10.dp.toPx() * (1 - at(v, .02f, .18f))), .3f * a) }

/** 레시피북 맨 위의 안내 카드 */
@Composable
internal fun BookTip(modifier: Modifier = Modifier, go: () -> Unit) = TodayCard(Face("처음이면 이것부터", "40초만 보면 바로 내려요", "계량부터 붓기까지 한 단계씩 보여 줘요", emptyList(), "", tip = true, cta = "40초 안내 보기", play = true, nudge = true, go = go), modifier.fillMaxWidth().height((92 + 72 * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp))

/** 저울 화면 카드에 무엇을 보일지 */
internal fun face(t: TodayViewModel, records: List<Record>, beans: List<Bean>, chosen: String?, guide: () -> Unit, book: () -> Unit, bean: () -> Unit): Face {
    if (firstDays(records, t.now)) {
        val s = Steps(t.sawScale || records.any { !it.demo }, records.followed(), beans.isNotEmpty()); val say = "첫 걸음 세 개 중 ${s.all.count { it }}개 함"
        return when (s.next) {
            0 -> Face("처음이면 이것부터", "35초만 보면 저울이 쉬워요", "영점, 붓기, 레시피 고르기까지 보여 줘요", s.all, say, tip = true, cta = "35초 안내 보기", play = true, nudge = true, go = guide)
            1 -> Face("첫 걸음", "레시피 따라 한 잔 내려요", "한 단계씩 알려 주는 레시피북이 쉬워요", s.all, say, cta = "레시피북 가기", nudge = true, go = book)
            2 -> Face("첫 걸음", "마시는 원두 등록하기", "마시기 좋은 날을 알려 줘요", s.all, say, cta = "원두 등록하기", go = bean)
            else -> Face("첫 걸음", "첫 걸음을 다 뗐어요", "내일부터 오늘의 한 장이 와요", s.all, say, link = "안내 다시 보기", go = guide)
        }
    }
    val n = t.cards.week(t.now); val cells = List(7) { it < n }; val say = "이번 주에 모은 카드 ${n}장"; val b = todayBean(beans)
    if (t.cards.has(t.now)) return Face("오늘의 한 장", "오늘 카드를 모았어요", chosen?.let { "다음 커피: $it" } ?: "내일 새 카드가 와요", cells, say, link = "다시 보기", go = t::show)
    return Face("오늘의 한 장", b?.today() ?: t.cards.quiz(t.now).q, b?.label ?: "커피 알쓸신잡", cells, say, link = "카드 열기", go = t::show)
}

/** 오늘의 한 장 */
@Composable
internal fun TodayPanel(t: TodayViewModel, records: List<Record>, beans: List<Bean>, next: Goal?, wish: String?, onWish: (Aim?) -> Unit, book: () -> Unit, bean: () -> Unit) = BottomPanel(t.open, { t.open = false }) {
    val c = pour; val b = todayBean(beans); val q = t.cards.quiz(t.now); val ty = MaterialTheme.typography; val uri = LocalUriHandler.current
    PanelTitle("오늘의 한 장"); Text(dayName(t.now), color = c.sub, style = ty.bodySmall)
    @Composable fun line() = HorizontalDivider(Modifier.padding(vertical = 14.dp), color = c.line)
    line(); Text("내 원두", color = c.sub, style = ty.labelMedium)
    if (b != null) {
        Text(b.today(), style = ty.titleMedium); Text(listOfNotNull(b.label, if (b.roast != null) "로스팅 ${b.age()}일째" else null, "남은 양 ${b.left.n()}g").joinToString(" · "), color = c.t2, style = ty.bodyMedium)
        if (b.roast != null) AgeBar(b, Modifier.fillMaxWidth().padding(top = 10.dp).semantics { contentDescription = b.days() })
    } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("어떤 원두를 마시고 있나요?", style = ty.titleMedium); Text("등록하면 마시기 좋은 날을 알려 줘요", color = c.t2, style = ty.bodyMedium) }; LineButton("등록하기", bean) }
    line(); Text("커피 알쓸신잡", color = c.sub, style = ty.labelMedium); Text(whole(q.q), Modifier.semantics { contentDescription = q.q }, style = ty.titleMedium)
    Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { q.a.forEachIndexed { i, s -> Answer(s, t.pick?.let { p -> if (i == q.ok) 1 else if (i == p) -1 else 0 }) { t.pick = i } } }
    val was = remember(q) { t.pick != null }
    AnimatedVisibility(t.pick != null, enter = if (was) fadeIn(tween(0)) else expandVertically(tween(400)) + fadeIn(tween(400, 120))) {
        Column(Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(if (t.pick == q.ok) "맞혔어요" else "몰랐던 걸 하나 알았어요", style = ty.titleSmall); Text(q.why, color = c.t2, style = ty.bodyMedium)
            Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "출처 열기") { try { uri.openUri(q.url) } catch (_: Exception) { } }.heightIn(min = 44.dp), Alignment.CenterStart) { Text("출처: ${q.src}", color = c.sub, style = ty.bodySmall, textDecoration = TextDecoration.Underline) }
        }
    }
    line()
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text("다음 커피에서 해 볼 것", color = c.sub, style = ty.labelMedium); Text(next?.title ?: "레시피 하나 따라 내려 보기", style = ty.titleMedium); Text(next?.why ?: "랜스 더블블룸 15g부터가 쉬워요", color = c.t2, style = ty.bodyMedium) }
        if (next == null) LineButton("고르기", book) else { val on = wish == next.aim.name; LineButton(if (on) "정했어요" else "해 볼래요", { onWish(if (on) null else next.aim) }, Modifier.semantics { selected = on }, color = if (on) c.acc else c.txt) }
    }
    val got = t.cards.has(t.now)
    MainButton(if (got) "닫기" else if (t.pick == null) "퀴즈를 풀면 카드를 모아요" else "오늘 카드 모으기", { if (got) t.open = false else t.collect() }, Modifier.fillMaxWidth().padding(top = 18.dp), enabled = got || t.pick != null)
}

/** 퀴즈 답. [state] null 고르기 전 · 1 맞는 답 · -1 내가 고른 틀린 답 · 0 나머지. 맞는 답은 커피처럼 아래에서 차오름 */
@Composable
private fun Answer(s: String, state: Int?, f: () -> Unit) {
    val k = animateFloatAsState(if (state == 1) 1f else 0f, tween(700), label = "fill"); val c = pour; val col = c.acc.copy(alpha = .16f)
    PressBox(f, Modifier.fillMaxWidth(), enabled = state == null, shape = RoundedCornerShape(12.dp), color = c.card, contentColor = c.txt, border = BorderStroke(if (state == 1) 1.5.dp else 1.dp, if (state == 1) c.acc else if (state == -1) c.sub else c.line)) {
        Row(Modifier.fillMaxWidth().drawBehind { val h = size.height * k.value; drawRect(col, Offset(0f, size.height - h), Size(size.width, h)) }.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text(s, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (state == 1) Text("정답", color = c.acc, style = MaterialTheme.typography.labelMedium) else if (state == -1) Text("내가 고른 답", color = c.sub, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** 저울을 켜게 하는 데 필요한 폰 쪽 일 */
class PowerActs(val allowed: Boolean, val refused: Boolean, val blue: Boolean, val ask: () -> Unit, val turnOn: () -> Unit, val phone: () -> Unit, /** 폰의 위치 켜기 */ val place: () -> Unit = {})

/** 처음 쓰는 사람의 안내 창. [book] = 레시피북으로 옮기기 */
@Composable
internal fun FirstGuides(t: TodayViewModel, scale: ScaleState, atScale: Boolean, acts: PowerActs, book: () -> Unit) {
    val genie = rememberGenie(); val run = rememberCoroutineScope(); val kept = remember { arrayOf(Guide.SCALE) }; t.guide?.let { kept[0] = it }
    /** 다 본 창: 저울 안내는 톱니로, 레시피북 안내는 맨 위 카드로 */
    fun done(g: Guide) { t.saw(g); val gear = g == Guide.SCALE; run.launch { val ok = genie.pull(if (gear) t.gear.takeIf { atScale } else t.top.takeIf { !atScale }) { t.guide = null; t.power = false }; if (gear) { if (atScale) t.gulp++ } else { if (!ok) delay(250); t.call++ } } }
    /** 레시피를 고르러: 저울이 안 붙었으면 켜는 화면부터 */
    fun pick() { if (t.guide == Guide.FOLLOW && scale.link != Link.ON) t.power = true else done(kept[0]) }
    BottomPanel(t.guide != null, { t.guide = null; t.power = false }, outside = false, genie = genie) {
        Crossfade(t.power to (t.guide ?: kept[0]), label = "guide", animationSpec = tween(260)) { (power, g) -> Column {
            if (power) Power(scale, acts, { t.power = false; t.guide = Guide.BOOK }, { t.power = false }) { done(Guide.FOLLOW) }
            else {
                PanelTitle(g.title); Spacer(Modifier.height(18.dp))
                key(g) { MovingGuide(when (g) { Guide.SCALE -> ScaleStep.entries; Guide.BOOK -> BookStep.entries; else -> FollowStep.entries }) { end, next -> GuideFoot(end, next, g,
                    { if (g == Guide.SCALE) { t.saw(g); t.guide = null; book() } else pick() }, { if (g == Guide.SCALE) done(g) else pick() }, { done(g) }) {
                    if (g == Guide.SCALE) { t.saw(g); book(); t.guide = Guide.BOOK } else t.guide = if (g == Guide.BOOK) Guide.FOLLOW else Guide.BOOK
                } } }
            }
        } }
    }
    GenieView(genie)
}

/** 보는 동안은 흰 '다음 장면'만. 주황 버튼은 끝까지 본 뒤에 나오고, 바뀐 직후 잠깐은 안 눌림 */
@Composable
private fun GuideFoot(end: Boolean, next: () -> Unit, g: Guide, main: () -> Unit, skip: () -> Unit, here: () -> Unit, other: () -> Unit) {
    val was = remember { end }; var ready by remember { mutableStateOf(end) }; val pop = remember { Animatable(1f) }
    LaunchedEffect(end) { if (end && !was) { pop.snapTo(.94f); launch { pop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 400f)) }; delay(600); ready = true } }
    val p = rememberNudge(ready, ready)
    if (end) MainButton(if (g == Guide.SCALE) "레시피북 가기" else "레시피 고르기", { if (ready) main() }, Modifier.fillMaxWidth().padding(top = 6.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.ringOut(p, 12.dp, pour.btn))
    else LineButton("다음 장면", next, Modifier.fillMaxWidth().padding(top = 6.dp))
    @OptIn(ExperimentalLayoutApi::class) FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)) {
        if (!end) Quiet("건너뛰기", skip)
        if (end && g == Guide.SCALE) Quiet("여기서 해 볼래요", here) else Quiet(if (g == Guide.BOOK) "블루투스 저울이 있어요" else "블루투스 저울이 없다면?", other)
    }
}
@Composable
private fun Quiet(s: String, f: () -> Unit) = Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = f).heightIn(min = 48.dp).padding(horizontal = 4.dp), Alignment.Center) { Text(s, color = pour.t2, style = MaterialTheme.typography.labelLarge, textDecoration = TextDecoration.Underline, maxLines = 1) }

/** 이제 저울을 켜 주세요: 붙으면 잠깐 보여 주고 저절로 넘어감 */
@Composable
private fun Power(s: ScaleState, acts: PowerActs, none: () -> Unit, back: () -> Unit, go: () -> Unit) {
    val on = s.link == Link.ON; val dark = s.link == Link.OFF && s.placeOff; val now by rememberUpdatedState(go); LaunchedEffect(on) { if (on) { delay(1500); now() } }
    val (title, text) = when { on -> "연결됐어요" to "이제 레시피를 골라 내려요."; !acts.allowed -> "저울을 찾게 해 주세요" to "저울을 찾을 때만 써요. 허용하고 저울을 켜면 저절로 연결돼요."; !acts.blue -> "폰의 블루투스를 켜 주세요" to "저울은 블루투스로 무게를 보내요."; dark -> "폰의 위치를 켜 주세요" to "이 폰은 위치가 켜져 있어야 저울이 보여요. 어디 있는지는 저장하지 않아요."; else -> "이제 저울을 켜 주세요" to "켜면 저절로 연결돼요. 폰에서 찾거나 고르지 않아도 돼요." }
    PanelTitle("한 단계씩 따라 내리기"); Spacer(Modifier.height(18.dp))
    val k = animateFloatAsState(if (on) 1f else 0f, tween(600), label = "on"); val p = remember { mutableFloatStateOf(.6f) }; val c = pour; val tm = rememberTextMeasurer(16); val label = MaterialTheme.typography.titleSmall
    LaunchedEffect(on) { if (on || coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect; p.floatValue = 0f; var last = 0L; while (true) withFrameMillis { if (last != 0L) p.floatValue = (p.floatValue + (it - last).coerceAtMost(60) / 2600f) % 1f; last = it } }
    val most = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * .5f * 380 / 292).toDp() }.coerceIn(200.dp, 640.dp); val desk = androidx.compose.ui.graphics.lerp(c.bg, c.txt, .08f)
    Canvas(Modifier.widthIn(max = most).fillMaxWidth().aspectRatio(380f / 292).clip(RoundedCornerShape(16.dp)).background(desk).semantics { contentDescription = "안내 그림, 저울 켜기" }) { val z = size.width / 380; withTransform({ scale(z, z, Offset.Zero) }) { clipRect(0f, 0f, 380f, 292f) { Rig(Art(this, tm, label, c)).power(p.floatValue, k.value) } } }
    Column(Modifier.padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }) { Text(title, style = MaterialTheme.typography.titleLarge); Text(whole(text), Modifier.padding(top = 3.dp, bottom = 8.dp).semantics { contentDescription = text }, color = c.t2, style = MaterialTheme.typography.bodyMedium, minLines = 2) }
    if (!on && !acts.allowed) MainButton(if (acts.refused) "폰 설정 열기" else "허용하기", if (acts.refused) acts.phone else acts.ask, Modifier.fillMaxWidth().padding(bottom = 8.dp)) else if (!on && !acts.blue) MainButton("블루투스 켜기", acts.turnOn, Modifier.fillMaxWidth().padding(bottom = 8.dp)) else if (dark) MainButton("위치 켜기", acts.place, Modifier.fillMaxWidth().padding(bottom = 8.dp))
    LineButton("블루투스 저울이 없어요", none, Modifier.fillMaxWidth(), enabled = !on)
    Row(Modifier.fillMaxWidth(), Arrangement.Center) { Quiet("안내 다시 보기", back) }
}

/** 톱니 아래 말풍선 */
@Composable
internal fun GearNote(t: TodayViewModel) {
    var on by remember { mutableStateOf(false) }; val was = remember { t.gulp }
    LaunchedEffect(t.gulp) { if (t.gulp != was) { on = true; delay(2800); on = false } }
    val k = animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = .7f, stiffness = 400f), label = "note"); val g = t.gear ?: return; if (!on && k.value < .01f) return
    val d = LocalDensity.current; val c = pour
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val end = with(d) { (constraints.maxWidth - g.right).toDp() }.coerceAtLeast(8.dp); val top = with(d) { g.bottom.toDp() }
        Column(Modifier.align(Alignment.TopEnd).padding(top = top, end = end).graphicsLayer { alpha = k.value.coerceIn(0f, 1f); translationY = -6.dp.toPx() * (1 - k.value) }, horizontalAlignment = Alignment.End) {
            Canvas(Modifier.padding(end = 6.dp).size(12.dp, 6.dp)) { drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(0f, size.height); lineTo(size.width / 2, 0f); lineTo(size.width, size.height); close() }, c.txt) }
            Text("설정에서 다시 볼 수 있어요", Modifier.semantics { liveRegion = LiveRegionMode.Polite }.background(c.txt, RoundedCornerShape(10.dp)).padding(horizontal = 13.dp, vertical = 9.dp), color = c.bg, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** 설정 톱니가 창을 꿀꺽 */
@Composable
internal fun Modifier.gulps(n: Int): Modifier {
    val p = remember { Animatable(1f) }; val was = remember { n }; LaunchedEffect(n) { if (n != was) { p.snapTo(0f); p.animateTo(1f, tween(700, easing = LinearEasing)) } }; val col = pour.btn
    return drawBehind { val u = p.value; if (u < 1) drawCircle(col, 12.dp.toPx() + 14.dp.toPx() * u, alpha = .8f * (1 - u), style = Stroke(3.dp.toPx())) }.graphicsLayer { val u = p.value; val k = 1 + .42f * at(u, 0f, .25f) * (1 - at(u, .25f, .7f)); scaleX = k; scaleY = k; rotationZ = 40 * at(u, 0f, .25f) * (1 - at(u, .25f, .7f)) }
}
