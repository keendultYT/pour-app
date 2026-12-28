package com.keendult.pour.test.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import com.keendult.pour.test.data.Record
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.keendult.pour.test.Duo
import com.keendult.pour.test.ScaleUi
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Step
import com.keendult.pour.test.data.Water
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.g
import com.keendult.pour.test.scale.Finished
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.Tone
import com.keendult.pour.test.scale.ScaleState

class ScaleActions(
    val startStop: () -> Unit = {}, val tare: () -> Unit = {}, val reset: () -> Unit = {},
    val auto: (Boolean) -> Unit = {}, val openScale: () -> Unit = {}, val recipe: () -> Unit = {},
    /** 이 화면의 기록 보기. [count] = 기록 수 */ val part: (Int) -> Unit = {}, val count: Int = 0, /** 컵 저울 고르기 */ val cup: () -> Unit = {},
    /** 저울을 한 번도 연결한 적 없을 때만 */ val noScale: (() -> Unit)? = null, /** 설정 창 열기 */ val settings: (() -> Unit)? = null,
    /** 톱니의 자리와, 안내 창을 삼킨 횟수 */ val gearAt: (androidx.compose.ui.geometry.Rect) -> Unit = {}, val gulp: Int = 0,
    /** 레시피 고르기의 자리: 고르는 창이 여기서 커지며 나옴 */ val pickAt: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    /** 압력센서가 붙어 있음 */ val gauge: Boolean = false, /** 어떤 샷인지 고르기 */ val shot: () -> Unit = {}, /** 센서 없이 한 샷 */ val tryShot: () -> Unit = {}, /** 원 안의 선 켜고 끄기 */ val line: (Int) -> Unit = {}, /** 저울 0, 에쏘 3 */ val at: Int = 0,
)

/**
 * 창 크기로만 배치를 정함 (기기 이름을 보지 않음):
 *  - 접는 자세와 가로로 넓은 화면은 [StageFrame]
 *  - 세로: 위 원·버튼, 아래 남는 자리를 곡선이 다 씀
 */
@Composable
internal fun ScaleScreen(ui: ScaleUi, scale: ScaleState, time: () -> Double, act: ScaleActions, hinge: Hinge? = LocalHinge.current, modifier: Modifier = Modifier, /** 내리기 전 넓은 자리에 보여 줄 지난 추출 */ past: Record? = null, /** 내리기 전 곡선 자리의 카드 */ card: Face? = null) {
    val curve = @Composable { m: Modifier -> CurveSlot(ui, past, card, act.line, m) }
    val big = LocalDensity.current.fontScale >= 1.4f
    val side = LocalSide.current
    val low = !side && androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp && it.screenHeightDp < 820 } // 가로로 편 폴드와 낮은 태블릿: 버튼 이름을 빼고 할 일 글 자리를 남김
    val room = remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.CompositionLocalProvider(LocalShotRoom provides room) { StageFrame(
        { ScaleTop(ui, scale, act) }, { ScaleTabs(ui, scale, act) }, { Dial(ui, time, it) }, { Column(horizontalAlignment = Alignment.CenterHorizontally) { Below(ui, scale, act) } },
        { t -> Controls(ui, act, labels = (t || !low) && (!big || !t && LocalWindowInfo.current.containerSize.height / LocalDensity.current.density > 780)); AutoRow(ui, act) },
        { m, _ -> curve(m) },
        modifier.background(pour.bg), hinge = hinge,
    ) {
        val fill = LocalFill.current; val safe = safeHeight(); val w = maxWidth; val h = if (fill.on) safe else maxHeight   // 메뉴가 내려가는 동안에도 다 내려간 뒤의 높이로 정해서 배치가 중간에 안 바뀜
        val den = LocalDensity.current
        val pad = EDGE // 큰 화면에서도 제목 자리가 다른 탭과 같게
        when {
            w > h && w >= 560.dp && h < 480.dp -> Row(Modifier.fillMaxSize().padding(horizontal = pad).padding(bottom = 10.dp), Arrangement.spacedBy(20.dp)) {
                // 눕힌 폰: 높이가 모자라 원이 왼쪽을 다 쓰고 제목 줄은 오른쪽 칸 위에
                Dial(ui, time, Modifier.padding(top = 10.dp).then(if (canFill()) Modifier.height((safe - fill.menu - 20.dp).coerceAtLeast(120.dp)) else Modifier.fillMaxHeight()).align(if (canFill()) Alignment.Top else Alignment.CenterVertically))
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                    Header(ui, scale, act)
                    curve(Modifier.fillMaxWidth().weight(1f))
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Below(ui, scale, act) }; Controls(ui, act, labels = false, gap = 14.dp) }
                }
            }
            // 화면 분할처럼 아주 낮은 창: 원과 버튼을 나란히
            h < 460.dp && w >= 340.dp -> Column(Modifier.fillMaxSize().padding(horizontal = pad).padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
                Header(ui, scale, act)
                Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Dial(ui, time, Modifier.size(min(w - pad * 2 - 216.dp, h - 100.dp)))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { if (!side) RecipeLine(ui, scale, act); Hint(ui, scale); Controls(ui, act, labels = false, gap = 14.dp) }
                }
                if (h > 370.dp) curve(Modifier.fillMaxWidth().height(h - 275.dp))
            }
            else -> {
                // 작은 폰에서는 곡선 자리를 남기고 원을 줄임. 대기 중에는 자동 시작, 재는 중에는 그 자리까지 곡선이 씀
                val plain = ui.recipe == null && ui.shot == null   // 자동 시작 줄이 있는 화면
                val more = 130.dp * (den.fontScale - 1).coerceAtLeast(0f) + (if (ui.guide != null || ui.shot != null) 64.dp else 16.dp) + if (ui.dual != null) 20.dp else 0.dp
                val dial = stageDial()
                val names = (if (side) h else safe - 80.dp) >= 600.dp // 낮은 폰은 버튼 이름을 빼고 곡선 자리를 남김
                val room = h - dial - more - (if (side || fill.on) 0.dp else 42.dp) - (if (ui.idle && plain) 304.dp else 244.dp) + if (names) 0.dp else 34.dp
                val wait = card != null && ui.idle && plain && ui.ghost == null; val slim = 56.dp * den.fontScale.coerceAtLeast(1f)
                val fits = room >= if (wait) slim else if (ui.idle) 0.dp else if (fill.on) 24.dp else 95.dp * den.fontScale
                Column(
                    Modifier.fillMaxSize().then(if (fits) Modifier else Modifier.scrolls(stay = false))
                        .padding(horizontal = pad).padding(bottom = 12.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally,
                ) {
                    Header(ui, scale, act)
                    Dial(ui, time, Modifier.size(dial))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Below(ui, scale, act) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Controls(ui, act, labels = names)
                        // 시작하면 자동 시작 줄이 접히면서 곡선 자리가 부드럽게 넓어짐
                        AnimatedVisibility(ui.idle && ui.shot == null && (ui.recipe == null || act.noScale != null), enter = expandVertically(soft(fill.ms)) + fadeIn(soft(fill.ms)), exit = shrinkVertically(soft(fill.ms)) + fadeOut(soft(fill.ms))) { Box(Modifier.padding(top = 12.dp)) { AutoRow(ui, act) } }
                    }
                    if (fill.on || !ui.idle || wait || room >= (if (!plain) 40.dp else 120.dp) * den.fontScale) curve(Modifier.fillMaxWidth().then(if (fits) Modifier.weight(1f) else Modifier.height(if (wait) slim else 180.dp)))
                }
            }
        }
    } }
}

private fun <T> soft(ms: Int = 420) = tween<T>(ms)

/** 원 아래: 레시피 고르기와 할 일. 화면을 다 쓰면 레시피 이름은 소메뉴가 있던 원 위 줄로 올라가고 여기는 접힘 */
@Composable
private fun Below(ui: ScaleUi, scale: ScaleState, act: ScaleActions) {
    val f = LocalFill.current
    AnimatedVisibility(!LocalSide.current && !f.on, enter = expandVertically(soft(f.ms)) + fadeIn(soft(f.ms)), exit = shrinkVertically(soft(f.ms)) + fadeOut(soft(f.ms))) { Box(Modifier.padding(bottom = 6.dp)) { RecipeLine(ui, scale, act) } }
    Hint(ui, scale)
}

/** 곡선 자리. 내리기 전에는 카드(자리가 넓으면 그 밑에 지난 추출), 시작하면 카드가 살짝 내려가며 옅어지고 그 자리에 곡선이 나옴 */
@Composable
private fun CurveSlot(ui: ScaleUi, past: Record?, card: Face?, onLine: (Int) -> Unit, modifier: Modifier) {
    // 저울 ↔ 에쏘: 두 화면의 카드가 겹쳐 보이지 않게 앞의 것은 바로 빠지고 새것만 부드럽게 나옴. 처음 그릴 때는 바로
    val first = remember { booleanArrayOf(true) }
    androidx.compose.runtime.key(ui.shot != null) {
        val a = remember { androidx.compose.animation.core.Animatable(if (first[0]) 1f else 0f) }
        androidx.compose.runtime.LaunchedEffect(Unit) { first[0] = false; a.animateTo(1f, tween(240)) }
        SlotBody(ui, past, card, onLine, modifier.graphicsLayer { alpha = a.value })
    }
}

@Composable
private fun SlotBody(ui: ScaleUi, past: Record?, card: Face?, onLine: (Int) -> Unit, modifier: Modifier) {
    val rest = ui.idle && ui.recipe == null && ui.ghost == null && ui.shot == null && (card != null || past != null)
    val k = animateFloatAsState(if (rest) 1f else 0f, soft(LocalFill.current.ms), label = "slot"); val line by remember { derivedStateOf { k.value < 1f } }; val front by remember { derivedStateOf { k.value > 0f } }
    val kept = remember { arrayOfNulls<Face>(1) }; if (card != null) kept[0] = card
    Box(modifier.testTag("slot")) {
        if (line || !rest) Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - k.value }) { if (ui.shot != null) ShotCard(ui.shot, onLine, Modifier.fillMaxSize()) else CurveCard(ui.samples, recipe = ui.recipe, duo = ui.dual?.duo, ghost = ui.ghost, gaps = ui.gaps, modifier = Modifier.fillMaxSize()) }
        if (front) BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = k.value; translationY = 24.dp.toPx() * (1 - k.value) }) {
            val x = card ?: kept[0]; val z = LocalDensity.current.fontScale.coerceAtLeast(1f); val tall = 106.dp + 62.dp * z
            if (x == null) past?.let { PastCard(it, Modifier.fillMaxSize()) }
            else if (past != null && maxHeight >= tall + 192.dp) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { TodayCard(x, Modifier.fillMaxWidth().height(tall)); PastCard(past, Modifier.fillMaxWidth().weight(1f)) }
            else TodayCard(x, Modifier.fillMaxWidth().height(minOf(maxHeight, 160.dp + 62.dp * z)))   // 큰 화면에서 길게 늘어나지 않게
        }
    }
}

/** 저울 탭 제목 줄: 이름과 '저울 · 기록 · 게임 · 에쏘' 갈래. 재는 중에는 갈래를 숨김 */
@Composable
fun ScaleBar(at: Int, count: Int, onPick: ((Int) -> Unit)?, start: Dp = EDGE, chip: (@Composable () -> Unit)? = null) = TopBar(
    APP, onPick?.let { { ScaleTabs(at, count, it) } }, start,
) { Box(Modifier.weight(1f), Alignment.CenterEnd) { chip?.invoke() } }

@Composable
private fun ScaleTabs(at: Int, count: Int, onPick: (Int) -> Unit) = MenuTabs(listOf(0 to "저울", 1 to if (count > 0) "기록 $count" else "기록", 2 to "게임", 3 to "에쏘"), at, onPick)
@Composable
private fun ScaleTabs(ui: ScaleUi, scale: ScaleState, act: ScaleActions) = Box(Modifier.fillMaxWidth().height(STAGE_LINE)) { if (LocalSide.current) Box(if (twoColumns()) Modifier.width(columnWidth()).fillMaxHeight() else Modifier.fillMaxSize(), Alignment.Center) { RecipeLine(ui, scale, act) } else LocalFill.current.let { f -> Crossfade(f.on, animationSpec = soft(f.ms), label = "line") { on -> Box(Modifier.fillMaxSize(), Alignment.Center) { if (on) RecipeLine(ui, scale, act) else if (!ui.running) ScaleTabs(act.at, act.count, act.part) } } } }

/** 고른 레시피(누르면 고르는 창)와 컵 저울 더하기. 원 바로 아래 가운데 */
@Composable
private fun RecipeLine(ui: ScaleUi, scale: ScaleState, act: ScaleActions) = if (ui.shot != null) ShotLine(ui.shot, act.shot) else Row(Modifier.heightIn(min = 36.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    // 네모와 화살표 없이 푸어 막대와 이름만 (사용자: 네모 칸에 아래 화살표는 옛날 홈페이지 같음). 고르기 전에는 글자가 주황
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }; val none = ui.recipe == null && ui.ghost == null
    Row(
        Modifier.weight(1f, fill = false).onGloballyPositioned { act.pickAt(it.boundsInWindow()) }.pressScale(src).clickable(src, null, enabled = !ui.running, onClickLabel = "레시피 고르기", role = Role.Button, onClick = act.recipe).heightIn(min = 36.dp).padding(horizontal = 8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        if (ui.recipe != null || none && !ui.running) PourBars(ui.recipe, 20.dp)
        Text(
            listOfNotNull(if (ui.dual != null) "듀얼 모드" else null, ui.recipe?.name ?: ui.ghost?.let { "따라 내리기 · ${it.name}" } ?: if (ui.running) null else "레시피 고르기").joinToString(" · "),   // 고르지 않고 내리는 중이면 비워 둠
            Modifier.weight(1f, fill = false), color = if (none && !ui.running) pour.acc else pour.txt, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    if (!ui.running && !LocalFill.current.on && (ui.guide == null || ui.guide.phase == Phase.PREP) && scale.link == Link.ON && scale.mug?.link != Link.ON) {
        Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = act.cup).heightIn(min = 40.dp).padding(horizontal = 4.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
            Glyph(Ico.plus, null, 16.dp, pour.sub); Text(if (scale.mug?.link == Link.CONNECTING) "컵 저울 연결 중" else if (com.keendult.pour.test.tight()) "컵" else "컵 저울", color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
        }
    }
    }
@Composable
private fun Gear(ui: ScaleUi, act: ScaleActions) {
    if (!ui.running && !LocalFill.current.on) act.settings?.let { Box(Modifier.size(44.dp, 40.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = it), Alignment.CenterEnd) { Box(Modifier.onGloballyPositioned { p -> act.gearAt(p.boundsInWindow()) }.gulps(act.gulp)) { Glyph(Ico.gear, "설정", 22.dp, pour.t2) } } }
}

@Composable
private fun Header(ui: ScaleUi, scale: ScaleState, act: ScaleActions) = Column(Modifier.fillMaxWidth()) {
    ScaleTop(ui, scale, act)
    ScaleTabs(ui, scale, act)
}
@Composable
private fun ScaleTop(ui: ScaleUi, scale: ScaleState, act: ScaleActions) = ScaleBar(act.at, act.count, if (LocalSide.current && !ui.running) act.part else null, 0.dp) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Gear(ui, act); ScaleChip(scale, act.openScale, Modifier.weight(1f, fill = false).widthIn(max = 190.dp), call = true); GaugeChip(act.gauge && ui.shot != null, act.shot) } }

/** 재기 전에만 보이는 지난 추출. 지금 재는 그래프(파랑 · 청록 실선)와 헷갈리지 않게 이름표를 붙이고 회색 점선으로 그림 */
@Composable
fun PastCard(r: Record, modifier: Modifier = Modifier) { val line = pour.line; Column(
    modifier.semantics { contentDescription = "지난 추출 기록" }.background(pour.card, RoundedCornerShape(16.dp)).drawBehind { drawRoundRect(line, cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))) }.padding(14.dp),
    Arrangement.spacedBy(6.dp),
) {
    val small = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("지난 추출 기록", Modifier.background(pour.txt, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 3.dp), color = pour.bg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        Text(day(r.date), Modifier.weight(1f).padding(start = 10.dp), color = pour.sub, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(r.name, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${clock(r.seconds)} · 물 ${r.poured.n()}g", color = pour.sub, style = small, maxLines = 1, softWrap = false)
    }
    Curve(r.samples, Modifier.fillMaxWidth().weight(1f), past = true)
    Text("시작을 누르면 지금 추출 그래프로 바뀌어요", Modifier.fillMaxWidth(), color = pour.sub, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
} }

/** 저울 이름과 배터리. 자리가 모자라면 배터리를 빼고, 그래도 모자라면 짧은 이름으로 (배터리는 칩을 누르면 보임) */
@Composable
internal fun ScaleName(s: ScaleState, color: androidx.compose.ui.graphics.Color, style: androidx.compose.ui.text.TextStyle) = androidx.compose.foundation.layout.BoxWithConstraints {
    val m = androidx.compose.ui.text.rememberTextMeasurer(); val short = s.label.removeSuffix(" Link")
    val all = listOfNotNull(s.battery?.let { "${s.label} · $it%" }, s.battery?.let { "$short · $it%" }, s.label, short)
    Text(all.firstOrNull { m.measure(it, style, softWrap = false, maxLines = 1).size.width <= constraints.maxWidth } ?: short, color = color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Hint(ui: ScaleUi, s: ScaleState, modifier: Modifier = Modifier) {
    if (ui.shot != null) { ShotHint(ui.shot, modifier); return }
    val off = ui.ghost?.takeIf { ui.running }?.let { ui.weight - it.at(ui.seconds) }
    val near = off != null && kotlin.math.abs(off) <= 3
    val t = when {
        s.link == Link.CONNECTING -> "저울에 연결하고 있어요"
        s.link == Link.OFF -> if (s.searching && s.placeOff) "폰의 위치를 켜야 저울이 보여요" else if (s.searching) "저울을 켜면 저절로 연결돼요" else " "   // 연결 버튼이 이미 눈에 띄어서 말은 뺌. 줄 높이는 남겨 버튼이 안 움직임
        ui.guide != null -> ui.guide.hint
        ui.signalLost -> "저울 신호가 잠깐 끊겼어요"
        ui.idle -> (if (ui.autoStart) "물을 부으면 저절로 시작해요" else "도징과 린싱이 끝나면 시작을 눌러요") + (if (ui.ghost != null) " · 흐린 선을 따라 부어요" else "")
        off != null -> if (near) "기록과 딱 맞아요" else "기록보다 ${Math.round(kotlin.math.abs(off))}g ${if (off > 0) "많아요" else "적어요"}"
        ui.running -> "다 내리면 드리퍼를 들어요"
        else -> "멈췄어요"
    }
    val g = ui.guide?.takeIf { s.link == Link.ON }
    val col = if (near) pour.green else if (ui.waits) pour.acc else when (g?.tone) { null, Tone.PLAIN -> pour.t2; Tone.GO, Tone.AMBER -> pour.acc; Tone.GOOD -> pour.green; Tone.WARN -> pour.red }
    // 원 바로 아래 크게: 지금 할 일의 양. 그 밑에 할 일, 그다음 (저울이 하나든 둘이든 같은 자리)
    val todo = g?.let { if (it.phase == Phase.DRAW || ui.dual != null && (it.phase == Phase.PREP || it.phase == Phase.BYPASS)) it.duo else it.sub }
    val small = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (todo != null) Text(todo.ifBlank { " " }, color = if (g.over) pour.red else pour.acc, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
        Crossfade(t, Modifier.heightIn(min = 22.dp), label = "hint") {
            Text(it, Modifier.fillMaxWidth(), color = if (ui.signalLost) pour.red else col, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
        // 레시피 고르기 줄이 접히는 동안 같은 빠르기로 펼쳐져서 버튼이 한 방향으로만 움직임
        val f = LocalFill.current; AnimatedVisibility(g != null && (ui.running || f.on), enter = expandVertically(soft(f.ms)) + fadeIn(soft(f.ms)), exit = shrinkVertically(soft(f.ms)) + fadeOut(soft(f.ms))) { Text(g?.next.orEmpty().ifEmpty { " " }, color = pour.sub, style = small, textAlign = TextAlign.Center) }
        val est = LocalEst.current
        ui.dual?.let { u ->
            val line = listOfNotNull(u.inside?.let { "드리퍼 안의 물 ${shown(it)}g" }, u.now?.let { n -> est(n)?.let { nowText(n, it) } }).joinToString(" · ")
            if (ui.running || line.isNotEmpty()) Text(line.ifEmpty { " " }, color = pour.sub, style = small, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Controls(ui: ScaleUi, act: ScaleActions, modifier: Modifier = Modifier, labels: Boolean = true, gap: Dp = 26.dp) {
    if (ui.shot?.seek == true) { Box(modifier.heightIn(min = if (labels) 94.dp else 60.dp), Alignment.Center) { LineButton("압력센서 없이 체험하기", act.tryShot) }; return }
    val hap = LocalHapticFeedback.current
    fun tap(f: () -> Unit) = { hap.performHapticFeedback(HapticFeedbackType.LongPress); f() }
    Row(modifier, Arrangement.spacedBy(gap), if (labels) Alignment.Bottom else Alignment.CenterVertically) {
        RoundButton(Ico.tare, "영점", 52.dp, ui.connected && ui.canTare, labels, tap(act.tare))
        val src = remember { MutableInteractionSource() }
        val corner by animateDpAsState(if (ui.running) 22.dp else 36.dp, spring(dampingRatio = .6f, stiffness = 350f), label = "corner")
        val ph = ui.guide?.phase
        val name = if (ph != null) (if (ui.running) "끝내기" else if (ph == Phase.PREP) "준비 끝" else "물 부으면") else if (ui.running) "정지" else "시작"
        val can = ph == null || ui.running || ph == Phase.PREP && ui.connected
        Labeled(name, labels) {
            Surface(
                tap(act.startStop), Modifier.waitRing(ui.waits).size(if (labels) 72.dp else 60.dp).pressScale(src).alpha(if (can) 1f else .45f), enabled = can, interactionSource = src,
                shape = RoundedCornerShape(corner), color = pour.btn, contentColor = pour.btnInk, shadowElevation = 3.dp,
            ) { Box(contentAlignment = Alignment.Center) { Crossfade(ui.running, label = "go") { Glyph(if (it) Ico.stop else Ico.play, name, 34.dp) } } }
        }
        RoundButton(Ico.reset, if (ph != null) "다시" else "리셋", 52.dp, !ui.idle || ph == Phase.READY, labels, tap(act.reset))
    }
}

/** 자동 시작을 켜고 물을 기다리는 중 */
private val ScaleUi.waits get() = autoStart && idle && connected && recipe == null && guide == null

/** 기다리는 동안 시작 버튼 둘레에 도는 점. 폰에서 애니메이션을 끄면 점만 */
@Composable
private fun Modifier.waitRing(on: Boolean): Modifier {
    val show = androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, label = "ring")
    if (!on) return this
    val col = pour.acc; val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }
    val turn = if (moves) androidx.compose.animation.core.rememberInfiniteTransition(label = "ring").animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(9000, easing = androidx.compose.animation.core.LinearEasing)), label = "turn") else null
    return drawBehind {
        val r = size.minDimension / 2 + 4.5.dp.toPx(); val n = 40; val a = (turn?.value ?: 0f) * 2 * Math.PI
        for (i in 0 until n) { val t = a + i * 2 * Math.PI / n; drawCircle(col, 1.25.dp.toPx(), center + androidx.compose.ui.geometry.Offset((r * kotlin.math.cos(t)).toFloat(), (r * kotlin.math.sin(t)).toFloat()), alpha = show.value) }
    }
}

@Composable
private fun Labeled(s: String, show: Boolean, f: @Composable () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    f()
    if (show) Text(s, Modifier.padding(top = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
}

@Composable
fun RoundButton(i: ImageVector, s: String, size: Dp, on: Boolean, label: Boolean, f: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Labeled(s, label) {
        Surface(
            f, Modifier.size(size).pressScale(src).alpha(if (on) 1f else .45f), enabled = on, interactionSource = src,
            shape = CircleShape, color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line),
        ) { Box(contentAlignment = Alignment.Center) { Glyph(i, s, 24.dp) } }
    }
}

@Composable
private fun AutoRow(ui: ScaleUi, act: ScaleActions) { val gone = animateFloatAsState(if (ui.running) 0f else 1f, soft(), label = "auto"); if (act.noScale != null && ui.shot == null) TextButton(act.noScale) { Text("저울 없이 내리기", color = pour.t2) } else if (ui.recipe != null || ui.shot != null) Unit else Row(
    Modifier.clip(RoundedCornerShape(12.dp)).toggleable(ui.autoStart, enabled = !ui.running, role = Role.Switch, onValueChange = act.auto)
        .graphicsLayer { alpha = gone.value }.padding(horizontal = 10.dp).heightIn(min = 48.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Text("붓기 시작하면 자동 시작", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
    Knob(ui.autoStart, small = true)
} }

// ---------- 결과 ----------
@Composable
fun ResultPanel(
    f: Finished?, bean: Bean? = null, pack: Int = 0, water: Water? = null, hasWater: Boolean = false, onBean: () -> Unit = {}, onWater: () -> Unit = {},
    recipe: Recipe? = null, onRecipe: () -> Unit = {}, /** 지난번에 적은 원두 양 */ last: Double? = null,
    onSave: (Double?) -> Unit, onDiscard: () -> Unit,
) {
    var kept by remember { mutableStateOf(f) }
    if (f != null) kept = f
    BottomPanel(f != null, onDismiss = null) {
        val r = kept ?: return@BottomPanel
        val re = r.recipe
        var dose by rememberSaveable(r.seconds, r.water, recipe?.key) { mutableStateOf((recipe?.dose ?: r.grounds ?: r.dose ?: last)?.n().orEmpty()) }
        val d = dose.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 200 }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(re?.name ?: "저울 추출", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            r.score?.let { Score(it) }
        }
        r.follow?.let { n -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Score(n); Text("기록과 비슷한 정도 · ${r.ghost?.name.orEmpty()}", color = pour.t2, style = MaterialTheme.typography.bodyMedium, maxLines = 2) } }
        if (re != null && re.endMin != null && re.endMax != null) EndNote(r.seconds, re.endMin!!, re.endMax!!)
        Stats(r.seconds, r.poured, d, Modifier.padding(top = 14.dp))
        if (LocalConfiguration.current.screenHeightDp >= 480) Curve(r.samples, Modifier.fillMaxWidth().height(150.dp).padding(top = 12.dp), recipe = re, duo = r.dual?.let { u -> Duo(u.cs, (d ?: 0.0) * 2) }, ghost = r.ghost, gaps = r.gaps)
        r.cup?.takeIf { r.cupReal }?.let { Note("컵 저울로 측정한 커피 ${it.g()}g") }
        if (r.steps.isNotEmpty()) StepTable(r.steps, Modifier.padding(top = 12.dp))
        if (r.bypass > 0) Note("서버에 더한 물 ${r.bypass.n()}g")
        val pen = rememberPen()
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp).entry().then(pen.row).padding(horizontal = 14.dp).heightIn(min = 50.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Text("원두 양", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
            PenText(
                dose, { v -> if (v.length <= 5) dose = v.filter { it.isDigit() || it == '.' || it == ',' } }, Modifier.weight(1f).then(pen.field),
                textStyle = MaterialTheme.typography.titleMedium.copy(color = pour.txt, textAlign = TextAlign.End),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
            )
            Text("g", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            if (re != null && r.grounds == null) "레시피 양으로 채웠어요. 다르면 고쳐 주세요." else if (recipe != null) "붙인 레시피의 양으로 채웠어요. 다르면 고쳐 주세요." else if (r.dose == null && last != null) "지난번에 적은 양으로 채웠어요. 다르면 고쳐 주세요." else if (r.dose != null) "영점을 누르기 전 가루 무게로 채웠어요. 다르면 고쳐 주세요." else "적으면 비율이 나와요.",
            Modifier.padding(top = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall,
        )
        if (re == null) PickRow(recipe?.name ?: "레시피 붙이기", if (recipe == null) "무슨 레시피로 내렸는지 적어 두면 레시피별로 모여요" else "레시피", recipe == null, onRecipe, Modifier.padding(top = 10.dp))
        val x = bean?.pack(pack)
        PickRow(
            bean?.label ?: "원두 고르기", when { bean == null -> "고르면 쓴 만큼 남은 양에서 빠져요"; x != null -> "${packName(x)} ${x.no}번 · ${x.g.n()}g · 저장하면 이 소분이 빠져요"
                d == null -> "원두 양을 적으면 남은 ${bean.left.n()}g에서 빠져요"; d > bean.left -> "${bean.left.n()}g 남아서 ${(d - bean.left).n()}g 모자라요 · 있는 만큼만 빠져요"; else -> "저장하면 ${bean.left.n()}g에서 ${d.n()}g 빠져요" },
            bean == null, onBean, Modifier.padding(top = 10.dp),
        )
        if (hasWater) PickRow(water?.name ?: "물 고르기", "", water == null, onWater, Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
            LineButton("버리기", onDiscard, Modifier.weight(1f)); MainButton("기록 저장", { onSave(d) }, Modifier.weight(1.6f))
        }
    }
}

/** 점수는 숫자만 */
@Composable
fun Score(v: Int) = Row(verticalAlignment = Alignment.Bottom) {
    Text("$v", Modifier.alignByBaseline(), color = pour.txt, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = TNUM))
    Text("점", Modifier.alignByBaseline().padding(start = 2.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun EndNote(t: Double, lo: Double, hi: Double, modifier: Modifier = Modifier) {
    val w = if (lo == hi) clock(lo) else "${clock(lo)}~${clock(hi)}"
    val (s, ok) = if (t < lo - 10) "목표($w)보다 빨리 끝났어요 · 싱거울 수 있어요" to false else if (t > hi + 10) "목표($w)보다 늦었어요 · 떫을 수 있어요" to false else "목표 시간($w) 안에 끝났어요" to true
    Text(s, modifier.padding(top = 4.dp), color = if (ok) pour.green else pour.red, style = MaterialTheme.typography.bodyMedium)
}

/** 푸어마다 목표와 실제. 맞으면 초록, 벗어나면 빨강 */
@Composable
fun StepTable(l: List<Step>, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) {
    val num = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM)
    @Composable fun line(a: String, b: String, bc: androidx.compose.ui.graphics.Color, c: String, cc: androidx.compose.ui.graphics.Color, head: Boolean = false, sub: String = "") = Row(Modifier.fillMaxWidth().padding(vertical = if (head) 3.dp else 5.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val st = if (head) MaterialTheme.typography.bodySmall else num
        Column(Modifier.weight(1.1f)) { Text(a, color = if (head) pour.sub else pour.txt, style = if (head) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM)) }
        Text(b, Modifier.weight(1f), color = bc, style = st, textAlign = TextAlign.End); Text(c, Modifier.weight(1f), color = cc, style = st, textAlign = TextAlign.End)
    }
    line("푸어", "무게", pour.sub, "시작", pour.sub, true)
    l.forEachIndexed { i, s ->
        val late = s.late; val prev = if (i > 0) l[i - 1].endW else 0.0
        val rate = if (s.endW != null && prev != null && s.startT != null && s.endT != null && s.endT!! > s.startT!! + .5) "${((s.endW!! - prev) / (s.endT!! - s.startT!!)).coerceAtLeast(0.0).g()}g/s" else ""
        line(
            s.name.ifEmpty { "${i + 1}차" }, (s.endW?.let { "${it.g()} / " } ?: "- / ") + (if (s.targetMax != null) "${s.target.n()}~${s.targetMax!!.n()}" else s.target.n()), when (s.hit) { true -> pour.green; false -> pour.red; null -> pour.sub },
            (s.startT?.let(::clock) ?: "-") + (s.at?.let { " / ${clock(it)}" } ?: ""), if (late == null || i == 0) pour.txt else if (kotlin.math.abs(late) <= 3) pour.green else pour.red, sub = rate,
        )
    }
}

@Composable
fun Stats(seconds: Double, water: Double, dose: Double?, modifier: Modifier = Modifier) = com.keendult.pour.test.Capped(com.keendult.pour.test.tight(230)) { Row(
    modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(vertical = 12.dp),
) {
    val land = LocalLanding.current
    val items = listOf(
        "시간" to if (seconds > 0) clock(seconds) else "-", "부은 물" to "${water.g()}g",
        "평균 유량" to if (seconds > 0) "${(water / seconds).g()}g/s" else "-", "비율" to (dose?.let { "1:${(water / it).g()}" } ?: "-"),
    )
    items.forEach { (k, v) ->
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(k, color = pour.sub, style = MaterialTheme.typography.bodySmall)
            val i = items.indexOfFirst { it.first == k }; val on = i < 2 && land?.second != null
            Text(v, if (on) Modifier.onGloballyPositioned { land!!.second!!.cells[i] = it.boundsInWindow() }.graphicsLayer { alpha = if (land!!.first.t >= .65f) 1f else 0f } else Modifier, color = pour.txt, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
        }
    }
} }

// ---------- 저울 고르기 ----------
/** 컵 저울로 할 수 있는 것 */
class CupActs(val add: () -> Unit = {}, val check: () -> Unit = {}, val off: () -> Unit = {}, /** 두 대로 재는 안내 다시 보기 */ val help: () -> Unit = {})

/** [forCup] = 서버 밑에 둘 컵 저울을 고르는 중. [book] = 앱을 열면 레시피북부터 (켜 둔 사람에게만 보임) */
@Composable
fun ScalePanel(
    open: Boolean, s: ScaleState, known: Map<String, String>, onDismiss: () -> Unit,
    onPick: (String, String) -> Unit, onDisconnect: () -> Unit, onForget: (String) -> Unit, onDemo: () -> Unit,
    forCup: Boolean = false, cup: CupActs = CupActs(), book: Boolean = false, onBook: (Boolean) -> Unit = {}, /** 저울이 안 붙을 때 의견 보내기 */ onTell: (() -> Unit)? = null, /** 폰의 위치 켜기 */ onPlace: () -> Unit = {},
) = BottomPanel(open, onDismiss, help = if (forCup) cup.help else null) {
    Row(Modifier.fillMaxWidth().padding(end = if (forCup) 88.dp else 40.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(if (forCup) "컵 저울 고르기" else if (s.link == Link.ON) "연결된 저울" else "저울 고르기", style = MaterialTheme.typography.titleMedium)
        if (s.searching && s.link == Link.OFF) CircularProgressIndicator(Modifier.size(18.dp), pour.acc, 2.dp)
    }
    if (s.link == Link.ON && !forCup) {
        val m = s.mug?.takeIf { it.link == Link.ON }
        Linked(if (m != null) "아래 저울 · 부은 물" else "", s, pour.green, if (s.demo) "체험 끝내기" else "연결 끊기") { onDisconnect(); onDismiss() }
        if (m != null) {
            Linked("컵 저울 · 커피액", m, pour.amber, "컵 저울 끊기", cup.off)
            if (!m.demo) LineButton("컵 저울이 맞는지 확인", cup.check, Modifier.fillMaxWidth().padding(top = 12.dp))
        } else {
            Note("저울이 하나 더 있으면 서버 밑에 두세요. 부은 물과 커피액을 같이 보여 주고, 목표 커피액에 닿으면 알려 줘요.")
            LineButton(if (s.mug?.link == Link.CONNECTING) "컵 저울 연결 중" else "컵 저울 연결", { onDismiss(); cup.add() }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = s.mug?.link != Link.CONNECTING)
        }
        return@BottomPanel
    }
    Text(if (forCup) "서버 밑에 둘 저울을 켜고 골라요. 지금 연결된 저울은 맨 아래에 그대로 두세요." else "저울을 켜면 여기에 나타나요. 이 창을 닫으면 켜진 저울에 저절로 연결돼요.", Modifier.padding(top = 6.dp, bottom = 10.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
    if (s.placeOff && s.link == Link.OFF) { Text(whole("폰의 위치가 꺼져 있어요. 이 폰은 위치가 켜져 있어야 저울이 보여요. 어디 있는지는 저장하지 않아요."), color = pour.txt, style = MaterialTheme.typography.bodyMedium); LineButton("위치 켜기", onPlace, Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), pour.acc) }
    val near = s.found.sortedWith(compareByDescending<com.keendult.pour.test.scale.Found> { it.known }.thenBy { it.name })
    near.forEach { f -> ScaleRow(com.keendult.pour.test.scale.scaleShown(f.name), if (f.known) "연결했던 저울" else "새 저울", true) { onPick(f.address, f.name) } }
    known.filterKeys { a -> near.none { it.address == a } }.forEach { (a, n) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ScaleRow(com.keendult.pour.test.scale.scaleShown(n).ifEmpty { a }, "꺼져 있거나 멀리 있어요", false) {} }
            TextButton({ onForget(a) }) { Text("지우기", color = pour.sub) }
        }
    }
    if (onTell != null) LinkRow("저울이 안 붙나요?", "저울 이름을 알려 주시면 살펴볼게요", onTell)
    if (!forCup) LineButton("저울 없이 체험하기", { onDemo(); onDismiss() }, Modifier.fillMaxWidth().padding(top = 12.dp))
    var list by rememberSaveable { mutableStateOf(false) }
    Unfold(list, head = { TextButton({ list = !list }, Modifier.fillMaxWidth()) { Text(if (list) "지원 저울 접기" else "지원 저울 보기", color = pour.t2) } }) {
        Note(com.keendult.pour.test.scale.SUPPORTED.joinToString(" · "))
    }
    if (book && !forCup) Row(Modifier.fillMaxWidth().toggleable(true, role = Role.Switch, onValueChange = onBook).padding(top = 8.dp).heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("앱을 열면 레시피북부터", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
        Knob(true)
    }
}

@Composable
private fun Linked(role: String, s: ScaleState, dot: androidx.compose.ui.graphics.Color, off: String, f: () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).background(dot, CircleShape))
    Column(Modifier.weight(1f)) {
        if (role.isNotEmpty()) Text(role, color = pour.sub, style = MaterialTheme.typography.bodySmall)
        Text(s.label + (s.battery?.let { " · 배터리 $it%" } ?: ""), color = pour.txt, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    LineButton(off, f)
}

@Composable
private fun ScaleRow(name: String, sub: String, on: Boolean, f: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = on, onClick = f).padding(vertical = 10.dp, horizontal = 4.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Glyph(Ico.scale, null, 24.dp, if (on) pour.acc else pour.sub)
    Column(Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall)
    }
}
