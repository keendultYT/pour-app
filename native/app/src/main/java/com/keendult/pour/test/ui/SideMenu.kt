package com.keendult.pour.test.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 큰 메뉴 다섯. 폰은 아래, 넓은 화면은 왼쪽 판 */
internal val MENUS = listOf("저울" to Ico.scale, "레시피북" to Ico.recipes, "원두/도감" to Ico.beans, "입자 분석" to Ico.grind, "커핑" to Ico.cup)

/** 큰 메뉴가 왼쪽 판에 있는 화면인지. 제목은 판 맨 위에 있고 화면 안 첫 줄에는 소메뉴가 옴 */
val LocalSide = staticCompositionLocalOf { false }

/** 큰 메뉴를 왼쪽 판에 둘 만큼 넓은지 (폴드를 폈거나 태블릿. 눕힌 폰과 접어 세운 자세는 아래 메뉴) */
@Composable
internal fun sideMenu(): Boolean = when (NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfoV2())) {
    NavigationSuiteType.NavigationBar, NavigationSuiteType.ShortNavigationBarCompact, NavigationSuiteType.ShortNavigationBarMedium -> false
    else -> true
}

/** 메뉴 제목. 어느 기기든 저울은 BLOOM, 나머지는 메뉴 이름이고, 둘의 크기 비율(32 : 30)도 같음 */
@Composable
internal fun MenuTitle(name: String, size: Float = 1f) = Box(Modifier.height(28.dp * LocalDensity.current.fontScale).testTag("title"), Alignment.Center) {
    val logo = name == MENUS[0].first || name == APP
    BloomMark((if (logo) 32.dp else 30.dp) * size, Modifier.wrapContentHeight(unbounded = true), if (logo) "BLOOM" else name)
}

/** 넓은 화면의 큰 메뉴: 맨 위 제목, 그 밑에 다섯 메뉴. 폭 1000 이상은 그림 옆에 글자, 그보다 좁으면 그림 아래 글자 */
@Composable
fun SideMenu(tab: Int, onTab: (Int) -> Unit) = com.keendult.pour.test.Capped {
    val wide = LocalConfiguration.current.screenWidthDp >= 1000; val book = LocalHinge.current?.book == true
    val k = LocalDensity.current.fontScale.coerceAtLeast(1f); val edge: Dp = if (wide) 12.dp else if (book) 4.dp else 8.dp
    Row(Modifier.fillMaxHeight().background(pour.card)) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                .width((if (wide) 184.dp else if (book) 84.dp else 100.dp) * (if (book) 1f else k)).scrolls().padding(horizontal = edge).selectableGroup(),
            Arrangement.spacedBy(if (wide) 4.dp else 6.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(64.dp * k).padding(start = if (wide) 14.dp else 0.dp), if (wide) Alignment.CenterStart else Alignment.Center) { MenuTitle(MENUS[tab].first, if (wide) 1.15f else if (book) .84f else .92f) }
            MENUS.forEachIndexed { i, (t, ic) ->
                val on = i == tab; val col = if (on) pour.acc else pour.t2; val src = remember { MutableInteractionSource() }; val s = rememberTouch(src); val shape = RoundedCornerShape(14.dp)
                val m = Modifier.fillMaxWidth().touched(s, shape).clip(shape).background(s.fill(if (on) pour.acc.copy(alpha = .14f) else Color.Transparent)).selectable(on, src, null, role = Role.Tab) { onTab(i) }
                if (wide) Row(m.heightIn(min = 54.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Glyph(ic, null, 26.dp, col); Text(t, color = col, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false) }
                else Column(m.heightIn(min = 66.dp).padding(vertical = 8.dp), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Glyph(ic, null, 26.dp, col); Text(t, color = col, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false) }
            }
        }
        Box(Modifier.fillMaxHeight().width(1.dp).background(pour.line))
    }
}
