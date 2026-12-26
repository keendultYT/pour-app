package com.keendult.pour.test.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

/*
 * 저울 탭 · 준비 · 붓기가 같이 쓰는 뼈대 (DESIGN.md 앱 화면 규칙 10).
 * 제목 줄 56 → 둘째 줄 40 → 사이 12 → 원. 원의 크기는 창 크기로만 정해서 화면이 바뀌어도 움직이지 않음.
 */
val STAGE_LINE = 40.dp
val STAGE_GAP = 12.dp

/** 추출 화면이 메뉴 자리까지 다 쓰는 중인지와 바뀌는 데 걸리는 시간 */
data class Fill(val on: Boolean = false, val ms: Int = 420, /** 아래 메뉴의 높이 (시스템 바 빼고) */ val menu: Dp = 80.dp)
val LocalFill = androidx.compose.runtime.compositionLocalOf { Fill() }

/** 메뉴가 아래에 있는 폰에서만 (아주 작게 나눈 창은 빼고). 눕힌 폰의 원은 메뉴가 있을 때의 크기로 묶어 둠. 왼쪽 판이 있는 화면은 곡선이 안 잘려 그대로 둠 */
@Composable
internal fun canFill(): Boolean = !sideMenu() && LocalWindowInfo.current.containerSize.let { val d = LocalDensity.current.density; val w = it.width / d; val h = it.height / d; if (h > w) h >= 560 else w >= 560 && h in 340f..480f }

/** 레시피로 내릴 때는 부드럽게, 레시피 없이 물줄기가 잡혔을 때는 빠르게. 돌아올 때는 늘 부드럽게 */
@Composable
internal fun fillMs(on: Boolean, quick: Boolean) = if (on && quick) 180 else 420

/** 시스템 바를 뺀 창 높이 */
@Composable
internal fun safeHeight(): Dp { val den = LocalDensity.current; val b = WindowInsets.systemBars.union(WindowInsets.displayCutout); return with(den) { (LocalWindowInfo.current.containerSize.height - b.getTop(den) - b.getBottom(den)).toDp() } }

/** 모든 화면이 같이 쓰는 원의 지름. 아래에 계량 화면의 줄들이 다 들어가는 만큼만 */
@Composable
fun stageDial(): Dp {
    val den = LocalDensity.current; val win = LocalWindowInfo.current.containerSize
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    return with(den) {
        val w = win.width.toDp(); val h = win.height.toDp(); val safe = h - (bars.getTop(den) + bars.getBottom(den)).toDp()
        if (w > h && w >= 560.dp) min(w * .36f, safe - 360.dp).coerceIn(180.dp, 440.dp)
        else min(min(h * .32f, w - 56.dp), safe - 490.dp - 130.dp * (fontScale - 1).coerceAtLeast(0f)).coerceIn(180.dp, 440.dp)
    }
}

/** 원이 있는 화면의 제목 줄 */
@Composable
fun StageHead(title: String, sub: String, /** null = 오른쪽 칸에 놓인 자세히라 닫을 곳이 없음 */ onClose: (() -> Unit)?, back: Boolean = false, /** 이름이 길 수 있는 화면은 2 */ lines: Int = 1, end: @Composable () -> Unit = {}) = com.keendult.pour.test.Capped { Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)), Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
) {
    if (onClose != null) IconButton(onClose, Modifier.offset(x = (-10).dp)) { Glyph(if (back) Ico.back else Ico.close, if (back) "뒤로" else "그만두기", tint = pour.txt) }
    val page = LocalPage.current
    Column((if (page != null) Modifier.width(page - 48.dp) else Modifier.weight(1f)).padding(end = 8.dp)) {
        Text(title, color = pour.txt, style = MaterialTheme.typography.titleMedium, maxLines = lines, overflow = TextOverflow.Ellipsis)
        if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (page != null) Spacer(Modifier.weight(1f))
    end()
} }

/** 단계 줄: 지난 단계는 검정, 지금은 주황. 단계가 많거나 이름이 길면 지금 이름만 */
@Composable
fun StepBar(names: List<String>, now: Int, modifier: Modifier = Modifier, /** 눌러서 갈 수 있는 단계 */ onPick: ((Int) -> Unit)? = null, can: (Int) -> Boolean = { false }) {
    val i = now.coerceIn(names.indices)
    val say = "${names.size}단계 중 ${i + 1}, ${names[i]}"
    BoxWithConstraints(modifier.fillMaxWidth().height(STAGE_LINE).then(if (onPick == null) Modifier.clearAndSetSemantics { contentDescription = say } else Modifier.semantics { contentDescription = say })) {
        val size = 12.5.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.2f)
        val all = names.maxOf { it.length } * size.value * .95f <= (maxWidth.value - 4 * (names.size - 1)) / names.size
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { names.indices.forEach { k -> Box(Modifier.weight(1f).height(3.dp).background(if (k < i) pour.txt else if (k == i) pour.btn else pour.line, CircleShape)) } }
            if (all) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { names.forEachIndexed { k, n -> Box(Modifier.weight(1f), Alignment.Center) { StepName(n, size, k == i) } } }
            else StepName("${i + 1}/${names.size} · ${names[i]}", size, true)
        }
        if (onPick != null) Row(Modifier.fillMaxSize()) { names.forEachIndexed { k, n -> Box(Modifier.weight(1f).fillMaxHeight().then(if (can(k)) Modifier.clickable(onClickLabel = "$n 보기") { onPick(k) } else Modifier)) } }
    }
}
@Composable
private fun StepName(s: String, size: Dp, on: Boolean) {
    val sp = with(LocalDensity.current) { size.toSp() }
    Text(s, color = if (on) pour.acc else pour.t2, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Pretendard, fontSize = sp, lineHeight = sp * 1.25f, fontWeight = FontWeight.SemiBold))
}

/**
 * 누른 줄에서 커지며 나오고, 닫으면 그 줄로 들어가는 창. 화면보다 작게 띄우고 뒤를 어둡게 함.
 * [from] = 누른 줄의 자리(창 기준). 폰에서 애니메이션을 끄면 바로 뜸 (Compose가 폰 설정을 따름)
 */
@Composable
fun PopPanel(open: Boolean, from: Rect?, title: String, live: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val p = remember { Animatable(if (open) 1f else 0f) }
    LaunchedEffect(open) { if (open) p.animateTo(1f, spring(dampingRatio = .82f, stiffness = 340f)) else p.animateTo(0f, tween(250, easing = FastOutLinearInEasing)) }
    TopBack(open, onClose)
    if (!open && p.value <= .001f) return
    var box by remember { mutableStateOf<Rect?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val spot = panelSpot((maxHeight - 124.dp).coerceAtLeast(240.dp))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f * p.value.coerceIn(0f, 1f))).clickable(remember { MutableInteractionSource() }, null, enabled = open, onClick = onClose))
        Box(Modifier.align(spot.align).windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp).widthIn(max = spot.width).fillMaxWidth().heightIn(max = spot.height).onGloballyPositioned { box = it.boundsInWindow() }) {
            Surface(
                Modifier.fillMaxWidth().semantics { paneTitle = title }.graphicsLayer {
                    val k = p.value; val b = box
                    scaleX = .1f + .9f * k; scaleY = .06f + .94f * k; alpha = (k * 3).coerceIn(0f, 1f)
                    if (from != null && b != null && b.width > 0 && b.height > 0) transformOrigin = TransformOrigin((from.center.x - b.left) / b.width, (from.center.y - b.top) / b.height)
                }.clickable(remember { MutableInteractionSource() }, null) {},
                shape = RoundedCornerShape(20.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line),
            ) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(live, color = pour.acc, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
                        CloseButton(onClose)
                    }
                    content()
                }
            }
        }
    }
}
