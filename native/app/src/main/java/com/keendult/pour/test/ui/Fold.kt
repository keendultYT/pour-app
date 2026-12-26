package com.keendult.pour.test.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirectiveWithTwoPanesOnMediumWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

/*
 * 넓은 화면과 접는 폰 (DESIGN.md 앱 화면 규칙 10-5).
 * 접히는 자리는 안드로이드가 알려 주는 값(창 기준 px)만 씀. 가운데라고 짐작하지 않음.
 */

/** 반쯤 접은 폰의 접힌 줄. 가로줄이면 [top]~[bottom](접어 세움), 세로줄이면 [left]~[right](책처럼 꺾음). 다 펼쳤거나 폴드가 아니면 null */
data class Hinge(val top: Float, val bottom: Float, val left: Float = 0f, val right: Float = 0f, val book: Boolean = false)

val LocalHinge = compositionLocalOf<Hinge?> { null }

/** 창의 접힌 정보에서 지금 꺾인 줄 */
fun hingeOf(info: WindowAdaptiveInfo): Hinge? = info.windowPosture.hingeList.firstOrNull { !it.isFlat || it.isSeparating }?.let { h -> Hinge(h.bounds.top, h.bounds.bottom, h.bounds.left, h.bounds.right, h.isVertical) }

/** 메뉴 옆 화면이 시작하는 자리(창 기준 px). 메뉴를 덮는 화면도 원을 이 자리에 맞춤 */
class StageEdge { var x by mutableFloatStateOf(-1f); var y = 0f }
/** 메뉴 옆(또는 위) 화면 안: 자리를 이미 알고 있어서 첫 프레임부터 제자리에 그림 */
internal val LocalInPage = staticCompositionLocalOf { false }
val LocalStageEdge = staticCompositionLocalOf { StageEdge() }

/** 책처럼 꺾었을 때 왼쪽 면의 폭. 제목이 접힌 줄을 넘지 않게 함 */
val LocalPage = compositionLocalOf<Dp?> { null }

/** 목록-상세 화면: 책처럼 꺾으면 좁아도 두 칸. 칸은 접힌 줄에서 나뉨 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun paneDirective(): PaneScaffoldDirective {
    val info = currentWindowAdaptiveInfoV2(); val h = LocalHinge.current?.takeIf { it.book } ?: return calculatePaneScaffoldDirective(info).copy(horizontalPartitionSpacerSize = 0.dp)
    val x = LocalStageEdge.current.x.coerceAtLeast(0f); val den = LocalDensity.current
    return with(den) { calculatePaneScaffoldDirectiveWithTwoPanesOnMediumWidth(info).copy(horizontalPartitionSpacerSize = (h.right - h.left).toDp(), defaultPanePreferredWidth = (h.left - x).toDp().coerceAtLeast(200.dp), excludedBounds = emptyList()) }
}

/** 한 줄로 읽는 화면: 책처럼 꺾으면 접힌 줄에 글자가 걸치지 않게 왼쪽 면에만 */
@Composable
fun Modifier.onePage(): Modifier {
    val h = LocalHinge.current?.takeIf { it.book } ?: return this
    var x by remember { mutableFloatStateOf(0f) }; val w = with(LocalDensity.current) { (h.left - x).toDp() }.coerceAtLeast(200.dp)
    return fillMaxSize().onGloballyPositioned { x = it.positionInWindow().x }.wrapContentWidth(Alignment.Start).width(w)
}

/** 접힌 줄을 이 칸의 자리로 바꾼 것. 한쪽이 너무 좁으면 안 나눔 */
internal class Bend(val at: Dp, val gap: Dp)
@Composable
internal fun BoxWithConstraintsScope.table(h: Hinge?, here: Offset): Bend? = with(LocalDensity.current) { h?.takeIf { !it.book }?.let { Bend((it.top - here.y).toDp(), (it.bottom - it.top).toDp()) }?.takeIf { it.at > 220.dp && it.at < maxHeight - 140.dp } }
@Composable
internal fun BoxWithConstraintsScope.book(h: Hinge?, here: Offset): Bend? = with(LocalDensity.current) { h?.takeIf { it.book }?.let { Bend((it.left - here.x).toDp(), (it.right - it.left).toDp()) }?.takeIf { it.at > 220.dp && it.at < maxWidth - 220.dp } }

/** 한 줄짜리 화면을 두 칸으로 볼 만큼 넓은지 (글씨를 키우면 더 넓어야 함) */
@Composable
fun twoUp(): Boolean {
    if (LocalHinge.current?.book == true) return true
    val den = LocalDensity.current; val s = LocalWindowInfo.current.containerSize
    return with(den) { val w = s.width.toDp(); val h = s.height.toDp(); w > h && w >= 840.dp && h >= 480.dp && w / fontScale >= 700.dp }
}

/** 두 칸. 책처럼 꺾었으면 접힌 줄에서, 아니면 .46 : .54로 나눔. 여백은 여기서 줌 */
@Composable
fun TwoPage(modifier: Modifier = Modifier, left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    var here by remember { mutableStateOf(Offset.Zero) }; val hinge = LocalHinge.current
    BoxWithConstraints(modifier.fillMaxWidth().onGloballyPositioned { here = it.positionInWindow() }) {
        val b = book(hinge, here)
        val l = if (b != null) b.at - EDGE - 10.dp else (maxWidth - EDGE * 2 - 20.dp) * .46f
        Row(Modifier.fillMaxSize().padding(horizontal = EDGE)) {
            Column(Modifier.width(l).fillMaxHeight(), content = left)
            Spacer(Modifier.width(20.dp + (b?.gap ?: 0.dp)))
            Column(Modifier.weight(1f).fillMaxHeight(), content = right)
        }
    }
}

/**
 * 원이 있는 화면의 뼈대. 저울 · 준비 · 붓기 · 커핑 · 소분 · 연습 · 입자 분석 결과가 모두 이걸 써서 원이 한자리에 있음.
 *  - 접어 세움: 위 = 원과 할 일([say]), 아래 = 버튼([act])과 설명([side])
 *  - 책처럼 꺾음 · 가로로 넓음: 왼쪽 = 원 · 할 일 · 버튼, 오른쪽 = 설명
 *  - 나머지(폰 · 세로)는 [other]
 * [head] 56 → [second] 40 → 사이 12 → 원. 불 값은 접어 세웠는지
 */
@Composable
fun StageFrame(
    head: @Composable () -> Unit, second: @Composable () -> Unit, dial: @Composable (Modifier) -> Unit, say: @Composable (Boolean) -> Unit, act: @Composable (Boolean) -> Unit,
    side: @Composable (Modifier, Boolean) -> Unit, modifier: Modifier = Modifier, /** 할 일이 짧아져도 버튼이 안 움직이게 비워 둘 높이 */ sayMin: Dp = 0.dp,
    hinge: Hinge? = LocalHinge.current, other: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val den = LocalDensity.current; val edge = LocalStageEdge.current; val page = LocalInPage.current
    var here by remember { mutableStateOf(if (page && edge.x >= 0) Offset(edge.x, edge.y) else Offset.Zero) }
    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { here = it.positionInWindow() }) {
        val w = maxWidth; val h = maxHeight; val t = table(hinge, here); val b = book(hinge, here)
        val rail = with(den) { (edge.x - here.x).toDp() }.takeIf { edge.x >= 0 && it < w / 3 }?.coerceAtLeast(0.dp) ?: 0.dp
        val left = if (b != null) b.at - EDGE - rail - 10.dp else (w - EDGE * 2 - rail - 20.dp) * .46f
        when {
            t != null -> Column(Modifier.fillMaxSize().padding(horizontal = EDGE)) {
                val wide = w >= 560.dp
                Column(Modifier.height(t.at).fillMaxWidth()) {
                    head(); second()
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = if (wide) STAGE_GAP else 6.dp, bottom = 8.dp)) {
                        val mh = maxHeight; val mw = maxWidth
                        if (wide) Row(Modifier.fillMaxSize().padding(start = rail), Arrangement.spacedBy(20.dp)) {
                            Box(Modifier.width(left).fillMaxHeight(), Alignment.TopCenter) { dial(Modifier.size(min(mh, left).coerceIn(100.dp, 440.dp))) }
                            Column(Modifier.weight(1f).fillMaxHeight().scrolls().heightIn(min = mh), Arrangement.Center, Alignment.CenterHorizontally) { say(true) }
                        } else {
                            val room = 120.dp * den.fontScale.coerceAtLeast(1f)
                            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                                dial(Modifier.size(min(mh - room, mw).coerceIn(100.dp, 440.dp)))
                                Column(Modifier.weight(1f).fillMaxWidth().scrolls(), horizontalAlignment = Alignment.CenterHorizontally) { say(true) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(t.gap))
                if (wide) Row(Modifier.weight(1f).fillMaxWidth().padding(top = 14.dp, bottom = 10.dp, start = rail), Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.width(left).fillMaxHeight().scrolls(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) { act(true) }
                    side(Modifier.weight(1f).fillMaxHeight(), true)
                } else Column(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                    act(true); side(Modifier.weight(1f).fillMaxWidth(), true)
                }
            }
            b != null || w > h && w >= 560.dp && h >= 480.dp -> Column(Modifier.fillMaxSize().padding(horizontal = EDGE).padding(bottom = 12.dp)) {
                CompositionLocalProvider(LocalPage provides b?.let { it.at - EDGE - 10.dp }) { head() }
                Box(if (b != null) Modifier.width(b.at - EDGE - 10.dp) else Modifier.fillMaxWidth()) { second() }
                Row(Modifier.weight(1f).padding(top = STAGE_GAP, start = rail)) {
                    Column(Modifier.width(left).fillMaxHeight(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                        dial(Modifier.size(min(stageDial(), left)))
                        Column(Modifier.weight(1f, fill = false).fillMaxWidth().scrolls().heightIn(min = sayMin), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { say(false) }
                        act(false)
                    }
                    Spacer(Modifier.width(20.dp + (b?.gap ?: 0.dp)))
                    side(Modifier.weight(1f).fillMaxHeight(), false)
                }
            }
            else -> CompositionLocalProvider(LocalRail provides rail) { other() }
        }
    }
}

/** 옆 메뉴를 덮는 화면에서 비워 둘 메뉴 폭 (메뉴 옆 화면과 폰은 0) */
private val LocalRail = compositionLocalOf { 0.dp }
/** 세로 화면에서 제목 · 둘째 줄 아래 전부. 메뉴 폭만큼 비켜서 원이 저울 탭과 같은 자리에 옴 */
@Composable
fun ColumnScope.Stand(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.weight(1f).fillMaxWidth().padding(start = LocalRail.current), horizontalAlignment = Alignment.CenterHorizontally, content = content)

/** 떠오르는 창의 자리. 폰은 아래, 태블릿과 펼친 폴드는 가운데(2026-12-24 사용자), 접어 세우면 아래쪽 반, 책처럼 꺾으면 오른쪽 면 */
class PanelSpot(val align: Alignment, val width: Dp, val height: Dp) { val mid get() = align == Alignment.Center }
@Composable
fun panelSpot(most: Dp): PanelSpot {
    val h = LocalHinge.current; val s = LocalWindowInfo.current.containerSize; val bars = WindowInsets.safeDrawing
    val den = LocalDensity.current; val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
    return with(den) {
        val down = if (h != null && !h.book) (s.height - h.bottom - WindowInsets.systemBars.getBottom(den)).toDp() - 28.dp else most
        val side = if (h != null && h.book) (s.width - h.right - bars.getRight(den, dir)).toDp() - 28.dp else 520.dp
        PanelSpot(if (h?.book == true) Alignment.BottomEnd else if (h == null && s.width.toDp() >= 600.dp && s.height.toDp() >= 480.dp) Alignment.Center else Alignment.BottomCenter, min(520.dp, side).coerceAtLeast(220.dp), min(most, down).coerceAtLeast(140.dp))
    }
}
