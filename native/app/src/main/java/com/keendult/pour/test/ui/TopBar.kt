package com.keendult.pour.test.ui

import androidx.compose.foundation.layout.Arrangement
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
 * 모든 탭의 제목 줄 (DESIGN.md 앱 화면 규칙). 높이와 왼쪽 여백이 정해져 있어 옆에 무엇이 오든 제목이 움직이지 않음.
 * [start] = 부모가 이미 여백을 줬으면 0, [endPad] = 아이콘 버튼은 자기 여백이 있어 작게
 */
@Composable
fun TopBar(title: String?, /** 갈래가 없을 때: 자리가 남으니 늘 보임 */ keep: Boolean = false, tabs: @Composable () -> Unit = {}, start: Dp = EDGE, endPad: Dp = start, end: @Composable RowScope.() -> Unit = { Spacer(Modifier.weight(1f)) }) = com.keendult.pour.test.Capped { Row(
    Modifier.fillMaxWidth().height(56.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)).padding(start = start, end = endPad), Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
) {
    // 다섯 탭이 같은 규칙: 폭 ÷ 글자 배율이 360 아래면 제목을 줄이고, 334 아래면 모두 숨겨 갈래와 버튼에 자리를 줌. 책처럼 접었으면 왼쪽 면의 폭으로 봄
    val den = LocalDensity.current; val h = LocalHinge.current?.takeIf { it.book }; val x = LocalStageEdge.current.x.coerceAtLeast(0f)
    val room = (if (h != null) with(den) { (h.left - x).toDp().value } else androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat()) / den.fontScale.coerceAtLeast(1f)
    if (title != null && (keep || room >= 334f)) {
        val narrow = room < 360f; val logo = title == APP
        androidx.compose.foundation.layout.Box(Modifier.padding(end = 8.dp).height(28.dp * LocalDensity.current.fontScale).testTag("title"), Alignment.Center) { BloomMark((if (logo) 32.dp else 30.dp) * (if (narrow) .82f else 1f), Modifier.wrapContentHeight(unbounded = true), if (logo) "BLOOM" else title) }
    }
    tabs(); end()
} }

/** 제목 옆 갈래: 글자만, 고른 것은 주황. 둥근 칩은 목록을 거를 때만 */
@Composable
fun <T> SubTabs(items: List<Pair<T, String>>, on: T, onPick: (T) -> Unit) = items.forEach { (k, t) ->
    Text(
        t, Modifier.clip(RoundedCornerShape(8.dp)).selectable(k == on, role = Role.Tab) { onPick(k) }.heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 7.dp),
        color = if (k == on) pour.acc else pour.sub, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false,
    )
}
