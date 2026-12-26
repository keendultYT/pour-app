package com.keendult.pour.test.ui

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 화면 왼쪽 여백. 제목·둘째 줄·카드가 모두 여기서 시작 */
val EDGE = 16.dp

/**
 * 모든 탭의 제목 줄 (DESIGN.md 앱 화면 규칙). 높이와 왼쪽 여백이 정해져 있어 옆에 무엇이 오든 제목과 소메뉴가 움직이지 않음.
 *  - 폰: 제목과 버튼 56, 바로 아래 소메뉴([tabs]) 40
 *  - 왼쪽 판이 있는 넓은 화면: 제목은 판에 있으니 소메뉴와 버튼이 한 줄 56
 * [start] = 부모가 이미 여백을 줬으면 0, [endPad] = 아이콘 버튼은 자기 여백이 있어 작게
 */
@Composable
fun TopBar(title: String?, tabs: (@Composable () -> Unit)? = null, start: Dp = EDGE, endPad: Dp = start, end: @Composable RowScope.() -> Unit = { Spacer(Modifier.weight(1f)) }) {
    val side = LocalSide.current
    Column {
        com.keendult.pour.test.Capped { Row(
            Modifier.fillMaxWidth().height(56.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)).padding(start = start, end = endPad), Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
        ) {
            if (side) tabs?.invoke() else if (title != null) Box(Modifier.padding(end = 8.dp)) { MenuTitle(title) }
            end()
        } }
        if (tabs != null && !side) { Box(Modifier.padding(horizontal = start)) { tabs() }; Spacer(Modifier.height(10.dp)) }
    }
}

/** 소메뉴의 폭. 메뉴마다 같음: 폰은 화면 폭(눕히거나 접어 세우면 328), 왼쪽 판이 있으면 280, 책처럼 꺾으면 왼쪽 면에 맞춤 */
@Composable
private fun tabsWidth(room: Dp): Dp {
    val c = androidx.compose.ui.platform.LocalConfiguration.current; val book = LocalHinge.current?.takeIf { it.book }
    return if (!LocalSide.current) { if (c.screenWidthDp >= 600) minOf(room, 328.dp) else room }
    else if (book != null) with(LocalDensity.current) { (book.left - LocalStageEdge.current.x.coerceAtLeast(0f)).toDp() - EDGE * 2 - 48.dp }.coerceIn(120.dp, 280.dp) else minOf(room, 280.dp)
}

/** 소메뉴마다 마지막에 있던 칸. 소메뉴를 누르면 화면이 새로 그려지므로, 고른 칸이 그 자리에서 미끄러져 오게 기억함 */
private val was = HashMap<String, Float>()

/**
 * 소메뉴: 각진 칸. 둥근 '저울 연결'과 헷갈리지 않게 바깥 12 · 안 9. 높이는 둘째 줄([STAGE_LINE])과 같아 원이 안 움직임.
 * 고른 칸은 미끄러져 옮겨 가고, 그 메뉴를 처음 열면 이름이 한 번만 차례로 통통 튐
 */
@Composable
fun <T> MenuTabs(items: List<Pair<T, String>>, on: T, onPick: (T) -> Unit) = com.keendult.pour.test.Capped { BoxWithConstraints(if (LocalSide.current) Modifier else Modifier.fillMaxWidth()) {
    val w = tabsWidth(maxWidth); val tight = w < 220.dp; val names = items.map { if (tight) it.second.substringBefore(" ") else it.second }
    val part = names.map { if (tight) it.length + 1.5f else 1f }; val sum = part.sum(); val from = part.runningFold(0f) { a, b -> a + b / sum }
    val key = items.last().second.substringBefore(" ") + items.size; val i = items.indexOfFirst { it.first == on }.coerceAtLeast(0)
    val at = remember(key) { Animatable(was[key] ?: i.toFloat()) }
    LaunchedEffect(key, i) { was[key] = i.toFloat(); at.animateTo(i.toFloat(), spring(dampingRatio = .72f, stiffness = 380f)) }
    val prefs = androidx.compose.ui.platform.LocalContext.current.applicationContext.getSharedPreferences("ui", 0); val hop = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { if (!prefs.getBoolean("tabs_$key", false)) { delay(500); prefs.edit().putBoolean("tabs_$key", true).apply(); hop.animateTo(1f, tween(900, easing = LinearEasing)); hop.snapTo(0f) } }
    Box(Modifier.width(w).height(STAGE_LINE).testTag("tabs").background(pour.line.copy(alpha = .7f), RoundedCornerShape(12.dp)).padding(3.dp)) {
        Box(Modifier.fillMaxHeight().layout { m, c ->
            val p = at.value.coerceIn(0f, items.lastIndex.toFloat()); val a = p.toInt(); val b = (a + 1).coerceAtMost(items.lastIndex); val f = p - a
            val wide = c.maxWidth * (part[a] + (part[b] - part[a]) * f) / sum; val x = c.maxWidth * (from[a] + (from[b] - from[a]) * f)
            val q = m.measure(c.copy(minWidth = wide.roundToInt(), maxWidth = wide.roundToInt())); layout(c.maxWidth, q.height) { q.place(x.roundToInt(), 0) }
        }.shadow(1.5.dp, RoundedCornerShape(9.dp)).background(if (pour.bg.luminance() < .5f) pour.txt.copy(alpha = .15f).compositeOver(pour.card) else pour.card, RoundedCornerShape(9.dp)))
        Row(Modifier.fillMaxSize().selectableGroup()) {
            items.forEachIndexed { n, (k, _) -> val me = n == i; val src = remember { MutableInteractionSource() }; val s = rememberTouch(src)
                val col by animateColorAsState(if (me) pour.acc else pour.t2, tween(220), label = "tab")
                Box(Modifier.weight(part[n]).fillMaxHeight().touched(s, RoundedCornerShape(9.dp)).clip(RoundedCornerShape(9.dp)).selectable(me, src, null, role = Role.Tab) { onPick(k) }, Alignment.Center) {
                    Text(names[n], Modifier.graphicsLayer { val v = ((hop.value * 1.5f - n * .16f) / .5f).coerceIn(0f, 1f); translationY = -7.dp.toPx() * sin(v * PI.toFloat()) }, color = col, style = MaterialTheme.typography.titleSmall.copy(fontSize = if (tight) 14.sp else 15.sp), maxLines = 1, softWrap = false)
                }
            }
        }
    }
} }

/** 두 칸 화면에서 왼쪽 칸의 폭 (메뉴 판을 뺀 자리의 .46). [StageFrame]의 왼쪽 칸과 같음 */
@Composable
internal fun twoColumns() = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp && it.screenWidthDp >= 640 && it.screenHeightDp >= 480 }
@Composable
internal fun columnWidth(): Dp { val x = with(LocalDensity.current) { LocalStageEdge.current.x.coerceAtLeast(0f).toDp() }; return (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - x - EDGE * 2 - 20.dp) * .46f }

/** 화면 안의 작은 갈래: 글자만, 고른 것은 주황 */
@Composable
fun <T> SubTabs(items: List<Pair<T, String>>, on: T, onPick: (T) -> Unit) = items.forEach { (k, t) ->
    Text(
        t, Modifier.clip(RoundedCornerShape(8.dp)).selectable(k == on, role = Role.Tab) { onPick(k) }.heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 7.dp),
        color = if (k == on) pour.acc else pour.sub, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false,
    )
}
